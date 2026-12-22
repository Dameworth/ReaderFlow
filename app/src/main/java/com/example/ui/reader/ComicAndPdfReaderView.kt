package com.example.ui.reader

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.foldable.FoldableUiState
import com.example.model.ReaderSettings
import com.example.ui.theme.LocalReaderPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val InvertColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@Composable
fun ComicReaderView(
    imagePages: List<String>,
    currentPageIndex: Int,
    settings: ReaderSettings,
    foldableState: FoldableUiState,
    onPageChange: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
    isChromeVisible: Boolean = false
) {
    val palette = LocalReaderPalette.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(currentPageIndex) {
        scale = 1f
        offset = Offset.Zero
    }

    if (imagePages.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.pageBackground),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No comic pages available in this archive.",
                color = palette.pageMuted,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0908))
    ) {
        val useSpread = shouldUseTwoPageSpread(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            posture = foldableState.posture,
            allowSpread = settings.comicTwoPageSpread && imagePages.size > 1
        )
        val step = if (useSpread) 2 else 1
        val safeIdx = currentPageIndex.coerceIn(0, (imagePages.size - 1).coerceAtLeast(0))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeIdx, imagePages.size, step, settings.comicRtl) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.2f
                            }
                        },
                        onTap = { tapOffset ->
                            if (scale > 1.15f) {
                                onToggleChrome()
                            } else {
                                val w = size.width.toFloat()
                                val tappedLeft = tapOffset.x < w * 0.28f
                                val tappedRight = tapOffset.x > w * 0.72f
                                val goNext = if (settings.comicRtl) tappedLeft else tappedRight
                                val goPrev = if (settings.comicRtl) tappedRight else tappedLeft
                                when {
                                    goNext -> onPageChange((safeIdx + step).coerceAtMost(imagePages.size - 1))
                                    goPrev -> onPageChange((safeIdx - step).coerceAtLeast(0))
                                    else -> onToggleChrome()
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = newScale
                        if (newScale > 1.05f) {
                            val maxX = size.width * (newScale - 1f) / 2f
                            val maxY = size.height * (newScale - 1f) / 2f
                            offset = Offset(
                                x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        } else {
                            offset = Offset.Zero
                        }
                    }
                }
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentAlignment = Alignment.Center
        ) {
            if (useSpread) {
                val first = imagePages.getOrNull(safeIdx)
                val second = imagePages.getOrNull(safeIdx + 1)
                val left = if (settings.comicRtl) second else first
                val right = if (settings.comicRtl) first else second

                val leftFile = remember(left) { left?.let(::File)?.takeIf { it.exists() } }
                val rightFile = remember(right) { right?.let(::File)?.takeIf { it.exists() } }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 48.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
                        if (leftFile != null) {
                            AsyncImage(
                                model = leftFile,
                                contentDescription = "Comic page",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Box(modifier = Modifier.width(12.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                        if (rightFile != null) {
                            AsyncImage(
                                model = rightFile,
                                contentDescription = "Comic page",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                val singleFile = remember(imagePages, safeIdx) {
                    File(imagePages[safeIdx]).takeIf { it.exists() }
                }
                if (singleFile != null) {
                    AsyncImage(
                        model = singleFile,
                        contentDescription = "Comic page ${safeIdx + 1} of ${imagePages.size}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 48.dp)
                    )
                } else {
                    Text(
                        text = "Page image unavailable offline.",
                        color = palette.pageMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Ambient bottom reading progress bar (auto-hides when full reader chrome is open)
        val displayedEnd = if (useSpread) (safeIdx + 2).coerceAtMost(imagePages.size) else safeIdx + 1
        val targetFraction = (displayedEnd.toFloat() / imagePages.size.toFloat()).coerceIn(0f, 1f)
        val animatedFraction by animateFloatAsState(
            targetValue = targetFraction,
            label = "comic_progress_fraction"
        )
        val progressPercent = (targetFraction * 100f).toInt().coerceIn(0, 100)
        val pageLabel = if (useSpread && safeIdx + 1 < imagePages.size) {
            "${safeIdx + 1}–$displayedEnd / ${imagePages.size}"
        } else {
            "${safeIdx + 1} / ${imagePages.size}"
        }

        AnimatedVisibility(
            visible = !isChromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC12100E),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comic_progress_overlay")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = pageLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.testTag("comic_progress_text")
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedFraction)
                                .align(if (settings.comicRtl) Alignment.CenterEnd else Alignment.CenterStart)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.92f))
                        )
                    }
                    Text(
                        text = "$progressPercent%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.testTag("comic_progress_percent")
                    )
                }
            }
        }
    }
}

@Composable
fun PdfReaderView(
    pdfFilePath: String,
    currentPageIndex: Int,
    settings: ReaderSettings,
    foldableState: FoldableUiState,
    onPageChange: (Int, Int) -> Unit,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReaderPalette.current
    val file = remember(pdfFilePath) { File(pdfFilePath) }
    val pdfLock = remember(pdfFilePath) { Any() }
    var pageCount by remember(pdfFilePath) { mutableStateOf(1) }
    var renderer by remember(pdfFilePath) { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember(pdfFilePath) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pdfError by remember(pdfFilePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(pdfFilePath) {
        val opened = withContext(Dispatchers.IO) {
            synchronized(pdfLock) {
                try {
                    if (!file.exists()) {
                        Triple<ParcelFileDescriptor?, PdfRenderer?, String?>(null, null, "PDF file not found offline.")
                    } else {
                        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                        val r = PdfRenderer(descriptor)
                        Triple<ParcelFileDescriptor?, PdfRenderer?, String?>(descriptor, r, null)
                    }
                } catch (_: Throwable) {
                    Triple<ParcelFileDescriptor?, PdfRenderer?, String?>(null, null, "Could not open PDF document.")
                }
            }
        }
        synchronized(pdfLock) {
            pfd = opened.first
            renderer = opened.second
            pageCount = opened.second?.pageCount?.coerceAtLeast(1) ?: 1
            pdfError = opened.third
        }
    }

    DisposableEffect(pdfFilePath) {
        onDispose {
            synchronized(pdfLock) {
                try { renderer?.close() } catch (_: Throwable) {}
                try { pfd?.close() } catch (_: Throwable) {}
                renderer = null
                pfd = null
            }
        }
    }

    var primaryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var secondaryBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (palette.isDark) Color(0xFF0A0908) else Color(0xFFE7E1D7))
    ) {
        val useSpread = shouldUseTwoPageSpread(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            posture = foldableState.posture,
            allowSpread = pageCount > 1
        )
        val step = if (useSpread) 2 else 1
        val safeIdx = currentPageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))

        LaunchedEffect(renderer, safeIdx, useSpread) {
            scale = 1f
            offset = Offset.Zero
            val activeRenderer = renderer ?: return@LaunchedEffect
            val rendered = withContext(Dispatchers.IO) {
                fun renderOne(index: Int): Bitmap? {
                    return synchronized(pdfLock) {
                        val current = renderer ?: return@synchronized null
                        if (current !== activeRenderer || index < 0 || index >= current.pageCount) {
                            return@synchronized null
                        }
                        try {
                            current.openPage(index).use { page ->
                                val pw = page.width.coerceAtLeast(1)
                                val ph = page.height.coerceAtLeast(1)
                                val targetW = if (useSpread) 1080 else 1320
                                val targetH = (targetW * ph.toFloat() / pw.toFloat()).toInt().coerceIn(320, 1920)
                                Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).apply {
                                    eraseColor(android.graphics.Color.WHITE)
                                    page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }
                renderOne(safeIdx) to if (useSpread) renderOne(safeIdx + 1) else null
            }
            primaryBitmap = rendered.first
            secondaryBitmap = rendered.second
            onPageChange(safeIdx, pageCount)
        }

        val invertFilter = if (settings.pdfNightInvert && palette.isDark) InvertColorFilter else null

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeIdx, pageCount, step) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f; offset = Offset.Zero
                            } else {
                                scale = 2.1f
                            }
                        },
                        onTap = { tapOffset ->
                            if (scale > 1.15f) {
                                onToggleChrome()
                            } else {
                                val w = size.width.toFloat()
                                when {
                                    tapOffset.x < w * 0.25f -> onPageChange((safeIdx - step).coerceAtLeast(0), pageCount)
                                    tapOffset.x > w * 0.75f -> onPageChange((safeIdx + step).coerceAtMost(pageCount - 1), pageCount)
                                    else -> onToggleChrome()
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val ns = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = ns
                        if (ns > 1.05f) {
                            val maxX = size.width * (ns - 1f) / 2f
                            val maxY = size.height * (ns - 1f) / 2f
                            offset = Offset(
                                x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        } else {
                            offset = Offset.Zero
                        }
                    }
                }
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentAlignment = Alignment.Center
        ) {
            val bmp1 = primaryBitmap
            val bmp2 = secondaryBitmap
            val image1 = remember(bmp1) { bmp1?.asImageBitmap() }
            val image2 = remember(bmp2) { bmp2?.asImageBitmap() }
            val errorMsg = pdfError
            if (errorMsg != null) {
                Text(
                    text = errorMsg,
                    color = palette.pageMuted,
                    style = MaterialTheme.typography.bodyLarge
                )
            } else if (image1 == null) {
                CircularProgressIndicator()
            } else if (useSpread) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = image1,
                        contentDescription = "PDF page ${safeIdx + 1}",
                        contentScale = ContentScale.Fit,
                        colorFilter = invertFilter,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    if (image2 != null) {
                        Image(
                            bitmap = image2,
                            contentDescription = "PDF page ${safeIdx + 2}",
                            contentScale = ContentScale.Fit,
                            colorFilter = invertFilter,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                Image(
                    bitmap = image1,
                    contentDescription = "PDF page ${safeIdx + 1} of $pageCount",
                    contentScale = ContentScale.Fit,
                    colorFilter = invertFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 56.dp)
                )
            }
        }
    }
}
