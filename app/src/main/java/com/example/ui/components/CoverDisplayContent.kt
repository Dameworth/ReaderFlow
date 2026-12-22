package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.R
import com.example.model.BookItem
import com.example.ui.theme.CoverGradientPalettes
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import java.io.File
import com.example.ui.theme.AppIcons

private val BottomProgressScrim = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.35f to Color.Black.copy(alpha = 0.28f),
    0.72f to Color.Black.copy(alpha = 0.72f),
    1.0f to Color.Black.copy(alpha = 0.88f)
)

/**
 * Full-bleed, high-quality book cover displayed across the entire outer cover screen
 * of folding phones (e.g., Galaxy Z Fold 8) while reading on the inner large display.
 *
 * The book cover fills 100% of the viewport edge-to-edge with a minimal, high-contrast
 * modern progress dock floating cleanly at the bottom.
 */
@Composable
fun CoverDisplayContent(
    book: BookItem,
    showProgressHairline: Boolean = true,
    showPreviewBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customCoverFile = remember(book.coverPath) {
        val p = book.coverPath
        if (!p.isNullOrBlank()) File(p).takeIf { it.exists() && it.length() > 0L } else null
    }
    val paletteStops = remember(book.coverDrawableKey, book.bookKey) {
        CoverGradientPalettes.hexPalettes[
            CoverGradientPalettes.indexForBook(book.coverDrawableKey, book.bookKey)
        ]
    }
    val baseColor = Color(paletteStops[0])
    val accentColor = Color(paletteStops[3])
    val progressFraction = (book.progressPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val progressInt = book.progressPercent.toInt().coerceIn(0, 100)
    val totalPages = book.totalPages.coerceAtLeast(1)
    val currentPageNumber = (book.currentPage + 1).coerceIn(1, totalPages)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1) Full-bleed high-resolution cover artwork filling the entire screen
        if (customCoverFile != null) {
            val imageRequest = remember(customCoverFile.absolutePath, customCoverFile.lastModified()) {
                ImageRequest.Builder(context)
                    .data(customCoverFile)
                    .size(CoilSize.ORIGINAL)
                    .crossfade(false)
                    .allowHardware(true)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.cd_book_cover, book.title),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Minimal editorial full-bleed book-cloth cover when no raster cover image exists
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseColor)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = accentColor.copy(alpha = 0.16f),
                        topLeft = Offset(size.width * 0.08f, size.height * 0.08f),
                        size = Size(size.width * 0.84f, size.height * 0.72f),
                        style = Stroke(width = 2f)
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 36.dp)
                        .padding(bottom = 140.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.88f))
                    )
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = book.title,
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 36.sp,
                        lineHeight = 42.sp,
                        color = Color(0xFFF6F6F8),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = book.author.uppercase(),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = 2.sp,
                        color = accentColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2) Subtle preview indicator chip (only shown in the in-app modal preview)
        if (showPreviewBadge) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.MenuBook,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "COVER SCREEN PREVIEW",
                        fontFamily = InterFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = Color.White
                    )
                }
            }
        }

        // 3) Minimal, modern reading progress UI anchored cleanly at the bottom
        if (showProgressHairline) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(BottomProgressScrim)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(start = 22.dp, end = 22.dp, top = 44.dp, bottom = 22.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 16.dp)
                        ) {
                            if (customCoverFile != null) {
                                Text(
                                    text = book.title,
                                    fontFamily = NewsreaderFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 17.sp,
                                    lineHeight = 21.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                text = "${book.format.label}  ·  Page $currentPageNumber of $totalPages",
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = 0.80f),
                                letterSpacing = 0.3.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "$progressInt%",
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 24.sp,
                                letterSpacing = (-0.5).sp,
                                fontFeatureSettings = "tnum",
                                color = Color.White
                            )
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(50)),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.26f),
                        drawStopIndicator = {}
                    )
                }
            }
        }
    }
}
