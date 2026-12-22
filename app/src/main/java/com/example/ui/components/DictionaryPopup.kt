package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DictionaryEntry
import com.example.model.DictionaryLookupState
import com.example.model.DictionarySourceType
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalReaderPalette
import com.example.ui.theme.NewsreaderFontFamily
import java.util.Locale

/**
 * Floating instant dictionary pop-up shown inside the reader when a user long-presses a word.
 * Adapts to the active reader theme and highlights part-of-speech labels (noun, verb, etc.).
 */
@Composable
fun DictionaryPopupOverlay(
    state: DictionaryLookupState,
    onDismiss: () -> Unit,
    onRetryOnline: (String) -> Unit,
    onManageDictionaries: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalReaderPalette.current
    val visible = state !is DictionaryLookupState.Idle

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle scrim dismisses popup on outside tap without interfering when idle
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.chromeBackground,
                border = BorderStroke(1.dp, palette.divider.copy(alpha = 0.65f)),
                shadowElevation = 10.dp,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag("dictionary_popup")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
                ) {
                    when (state) {
                        is DictionaryLookupState.Loading -> {
                            DictionaryHeader(
                                word = state.word,
                                phonetic = null,
                                sourceLabel = "Looking up…",
                                onDismiss = onDismiss
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 22.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = palette.pageAccent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.dictionary_loading, state.word),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.pageMuted
                                )
                            }
                        }

                        is DictionaryLookupState.Found -> {
                            val entry = state.entry
                            DictionaryFoundContent(
                                entry = entry,
                                onDismiss = onDismiss,
                                onManageDictionaries = onManageDictionaries
                            )
                        }

                        is DictionaryLookupState.NotFound -> {
                            DictionaryHeader(
                                word = state.word,
                                phonetic = null,
                                sourceLabel = "Dictionary",
                                onDismiss = onDismiss
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.pageMuted,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .testTag("dictionary_not_found_text")
                            )
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(
                                color = palette.divider.copy(alpha = 0.45f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, end = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = onManageDictionaries,
                                    modifier = Modifier.testTag("dictionary_manage_button")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.MenuBook,
                                        contentDescription = null,
                                        tint = palette.pageAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.dictionary_manage),
                                        color = palette.pageAccent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                if (state.canRetryOnline) {
                                    TextButton(
                                        onClick = { onRetryOnline(state.word) },
                                        modifier = Modifier.testTag("dictionary_retry_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = palette.pageText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.dictionary_retry),
                                            color = palette.pageText,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        DictionaryLookupState.Idle -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionaryFoundContent(
    entry: DictionaryEntry,
    onDismiss: () -> Unit,
    onManageDictionaries: () -> Unit
) {
    val palette = LocalReaderPalette.current
    val sourceLabel = when (entry.sourceType) {
        DictionarySourceType.STARDICT -> "StarDict · ${entry.sourceName}"
        DictionarySourceType.CACHED -> "${entry.sourceName} · Offline cache"
        DictionarySourceType.FREE_API -> entry.sourceName
    }

    DictionaryHeader(
        word = entry.word,
        phonetic = entry.phonetic,
        sourceLabel = sourceLabel,
        onDismiss = onDismiss
    )

    if (!entry.queriedWord.equals(entry.word, ignoreCase = true)) {
        Text(
            text = "Matched from “${entry.queriedWord}”",
            style = MaterialTheme.typography.labelSmall,
            color = palette.pageMuted,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )
    }

    Spacer(Modifier.height(6.dp))
    HorizontalDivider(
        color = palette.divider.copy(alpha = 0.45f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(end = 10.dp)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp)
            .verticalScroll(rememberScrollState())
            .padding(top = 10.dp, end = 10.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        entry.meanings.forEach { meaning ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val posLabel = meaning.partOfSpeech.uppercase(Locale.ROOT)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.pageAccent.copy(alpha = 0.16f),
                    border = BorderStroke(0.5.dp, palette.pageAccent.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("dictionary_pos_badge_${meaning.partOfSpeech.lowercase(Locale.ROOT)}")
                ) {
                    Text(
                        text = posLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = palette.pageAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                meaning.definitions.forEachIndexed { idx, defText ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (meaning.definitions.size > 1) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = palette.pageMuted
                            )
                        }
                        Text(
                            text = defText,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = palette.pageText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!meaning.example.isNullOrBlank()) {
                    Text(
                        text = "“${meaning.example}”",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = FontStyle.Italic,
                            lineHeight = 18.sp
                        ),
                        color = palette.pageMuted,
                        modifier = Modifier.padding(start = if (meaning.definitions.size > 1) 18.dp else 0.dp)
                    )
                }
            }
        }
    }

    HorizontalDivider(
        color = palette.divider.copy(alpha = 0.45f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(end = 10.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, end = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onManageDictionaries,
            modifier = Modifier.testTag("dictionary_manage_button")
        ) {
            Icon(
                imageVector = AppIcons.MenuBook,
                contentDescription = null,
                tint = palette.pageAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.dictionary_manage),
                color = palette.pageAccent,
                style = MaterialTheme.typography.labelLarge
            )
        }
        Text(
            text = entry.sourceType.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = palette.pageMuted.copy(alpha = 0.8f),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DictionaryHeader(
    word: String,
    phonetic: String?,
    sourceLabel: String,
    onDismiss: () -> Unit
) {
    val palette = LocalReaderPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp
                ),
                color = palette.pageAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = word,
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.pageText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dictionary_word_title")
                )
                if (!phonetic.isNullOrBlank()) {
                    Text(
                        text = phonetic,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.pageMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("dictionary_close_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.cd_close_dictionary),
                tint = palette.pageText,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
