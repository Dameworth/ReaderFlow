package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.BookItem
import com.example.model.SyncState
import com.example.ui.theme.CoverGradientPalettes
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import java.io.File
import kotlin.math.abs
import com.example.ui.theme.AppIcons

private data class CoverClothTheme(
    val base: Color,
    val rule: Color,
    val accent: Color
)

private val CoverPalettes = CoverGradientPalettes.hexPalettes.map { stops ->
    CoverClothTheme(Color(stops[0]), Color(stops[2]), Color(stops[3]))
}

private val SpineCreaseBrush = Brush.horizontalGradient(
    listOf(
        Color.Black.copy(alpha = 0.28f),
        Color.White.copy(alpha = 0.08f),
        Color.Transparent
    )
)

/**
 * Displays the book's custom uploaded, online-fetched, or embedded cover image when available,
 * and falls back gracefully to a minimal editorial book-cloth typographic cover.
 */
@Composable
fun BookCoverArtwork(
    book: BookItem,
    modifier: Modifier = Modifier
) {
    val customCoverFile = remember(book.coverPath) {
        val p = book.coverPath
        if (!p.isNullOrBlank()) File(p).takeIf { it.exists() && it.length() > 0L } else null
    }
    val paletteIdx = CoverGradientPalettes.indexForBook(book.coverDrawableKey, book.bookKey)
    val palette = CoverPalettes[paletteIdx]
    val motifVariant = remember(book.bookKey) {
        val h = book.bookKey.hashCode()
        (if (h == Int.MIN_VALUE) 0 else abs(h)) % 3
    }

    Box(modifier = modifier.background(palette.base)) {
        if (customCoverFile != null) {
            AsyncImage(
                model = customCoverFile,
                contentDescription = stringResource(R.string.cd_book_cover, book.title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
        // Restrained hairline editorial rule motif
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (motifVariant) {
                0 -> {
                    drawRect(
                        color = palette.accent.copy(alpha = 0.16f),
                        topLeft = Offset(w * 0.12f, h * 0.10f),
                        size = Size(w * 0.76f, h * 0.80f),
                        style = Stroke(width = 1.5f)
                    )
                }
                1 -> {
                    drawLine(
                        color = palette.accent.copy(alpha = 0.22f),
                        start = Offset(w * 0.12f, h * 0.14f),
                        end = Offset(w * 0.88f, h * 0.14f),
                        strokeWidth = 1.5f
                    )
                    drawLine(
                        color = palette.accent.copy(alpha = 0.14f),
                        start = Offset(w * 0.12f, h * 0.19f),
                        end = Offset(w * 0.52f, h * 0.19f),
                        strokeWidth = 1.5f
                    )
                }
                else -> {
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.14f),
                        radius = w * 0.24f,
                        center = Offset(w * 0.5f, h * 0.30f),
                        style = Stroke(width = 1.5f)
                    )
                }
            }
        }

        // Crisp typographic layout directly on the cloth cover
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Box(
                modifier = Modifier
                    .size(width = 24.dp, height = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accent.copy(alpha = 0.85f))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = book.title,
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF6F8FC),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = book.author.uppercase(),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                letterSpacing = 0.8.sp,
                fontSize = 9.sp
            )
        }
        }

        // Subtle tactile book spine crease lighting on the left edge
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(10.dp)
                .align(Alignment.CenterStart)
                .background(SpineCreaseBrush)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookGridCard(
    book: BookItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSyncBadge: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("book_card_${book.bookKey}")
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                else Color.Transparent
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .shadow(
                    elevation = if (isSelected) 12.dp else 6.dp,
                    shape = shape,
                    spotColor = Color.Black.copy(alpha = 0.4f)
                )
                .clip(shape)
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())

            // Format pill top-left
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 8.dp, start = 12.dp)
            ) {
                Text(
                    text = book.format.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            if (book.favorite) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (book.progressPercent > 0.5) {
                LinearProgressIndicator(
                    progress = { (book.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = Color.White,
                    trackColor = Color.Black.copy(alpha = 0.55f)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.testTag("book_more_${book.bookKey}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Book options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (book.progressPercent < 1.0) "New" else "${book.progressPercent.toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (showSyncBadge && book.syncState != SyncState.LOCAL) {
                val syncIcon = when (book.syncState) {
                    SyncState.SYNCED -> AppIcons.CloudDone
                    SyncState.SYNCING -> AppIcons.Sync
                    else -> AppIcons.CloudOff
                }
                val syncTint = when (book.syncState) {
                    SyncState.SYNCED -> MaterialTheme.colorScheme.onSurface
                    SyncState.SYNCING -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Icon(
                    imageVector = syncIcon,
                    contentDescription = stringResource(R.string.cd_sync_status),
                    tint = syncTint,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = book.readableSizeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
