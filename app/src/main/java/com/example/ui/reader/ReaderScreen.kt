package com.example.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.R
import com.example.foldable.CoverScreenAvailability
import com.example.foldable.FoldableUiState
import com.example.foldable.configureFullScreenCoverWindow
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.BookmarkItem
import com.example.model.DictionaryLookupState
import com.example.model.MarginMode
import com.example.model.ParsedBookContent
import com.example.model.ReaderFontFamily
import com.example.model.ReaderSettings
import com.example.model.ReadingThemeMode
import com.example.ui.components.CoverDisplayContent
import com.example.ui.components.DictionaryPopupOverlay
import com.example.ui.theme.LocalReaderPalette
import com.example.ui.settings.ThemeSwatchChip
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.AppIcons

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: BookItem,
    content: ParsedBookContent?,
    isLoading: Boolean,
    bookmarks: List<BookmarkItem>,
    settings: ReaderSettings,
    foldableState: FoldableUiState,
    showCoverPreviewModal: Boolean,
    onBack: () -> Unit,
    onPageChange: (chapterIndex: Int, pageIndex: Int, totalPages: Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onAddBookmark: (chapterIndex: Int, pageIndex: Int, label: String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onToggleCoverScreenHardware: () -> Boolean,
    onSetCoverPreviewVisible: (Boolean) -> Unit,
    onCustomizeCover: () -> Unit,
    snackbarHostState: SnackbarHostState? = null,
    dictionaryState: DictionaryLookupState = DictionaryLookupState.Idle,
    onWordLongPress: ((String) -> Unit)? = null,
    onDismissDictionary: () -> Unit = {},
    onRetryDictionaryOnline: (String) -> Unit = {},
    onManageDictionaries: () -> Unit = {}
) {
    BackHandler(onBack = {
        if (dictionaryState !is DictionaryLookupState.Idle) onDismissDictionary() else onBack()
    })

    val palette = LocalReaderPalette.current
    var showChrome by remember { mutableStateOf(false) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showContentsSheet by remember { mutableStateOf(false) }
    var measuredTextPages by remember(book.bookKey) { mutableStateOf<List<TextPage>?>(null) }
    var comicRtlOverride by remember(book.bookKey) { mutableStateOf<Boolean?>(null) }

    val isComicContent = book.format.isComic ||
        (content != null && content.imagePages.isNotEmpty() && content.chapters.isEmpty())
    val effectiveComicRtl = comicRtlOverride ?: if (content?.preferRtl == true) true else settings.comicRtl
    val effectiveSettings = if (effectiveComicRtl == settings.comicRtl) {
        settings
    } else {
        settings.copy(comicRtl = effectiveComicRtl)
    }

    val totalPages = if (isComicContent) {
        (content?.imagePages?.size ?: book.totalPages).coerceAtLeast(1)
    } else {
        (measuredTextPages?.size ?: content?.totalPages ?: book.totalPages).coerceAtLeast(1)
    }
    val safePage = book.currentPage.coerceIn(0, totalPages - 1)
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDraft by remember { mutableFloatStateOf(safePage.toFloat()) }
    LaunchedEffect(safePage, isDraggingSlider) {
        if (!isDraggingSlider) sliderDraft = safePage.toFloat()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.pageBackground)
    ) {
        if (isLoading || content == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = palette.pageAccent)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Opening ${book.format.label}…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.pageMuted
                    )
                }
            }
        } else {
            when {
                isComicContent -> {
                    ComicReaderView(
                        imagePages = content.imagePages,
                        currentPageIndex = safePage,
                        settings = effectiveSettings,
                        foldableState = foldableState,
                        onPageChange = { page -> onPageChange(0, page, content.imagePages.size.coerceAtLeast(1)) },
                        onToggleChrome = { showChrome = !showChrome },
                        isChromeVisible = showChrome
                    )
                }
                book.format == BookFormat.PDF && content.pdfFilePath != null -> {
                    PdfReaderView(
                        pdfFilePath = content.pdfFilePath,
                        currentPageIndex = safePage,
                        settings = settings,
                        foldableState = foldableState,
                        onPageChange = { page, count -> onPageChange(0, page, count) },
                        onToggleChrome = { showChrome = !showChrome }
                    )
                }
                else -> {
                    TextReaderView(
                        chapters = content.chapters,
                        currentPageIndex = safePage,
                        settings = settings,
                        foldableState = foldableState,
                        onPageChange = onPageChange,
                        onToggleChrome = { showChrome = !showChrome },
                        onPaginationUpdated = { measuredTextPages = it },
                        isDictionaryPopupOpen = dictionaryState !is DictionaryLookupState.Idle,
                        onWordLongPress = onWordLongPress
                    )
                }
            }
        }

        // Compact top floating reader chrome (Top + Horizontal insets ONLY)
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = palette.chromeBackground.copy(alpha = 0.98f),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("reader_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = palette.pageText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = book.title,
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.pageText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val activeChapterTitle = remember(content?.chapters, book.currentChapter) {
                                content?.chapters
                                    ?.firstOrNull { it.index == book.currentChapter }
                                    ?.title
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let(::formatChapterDisplayTitle)
                            }
                            Text(
                                text = activeChapterTitle ?: book.format.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.pageMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                val active = onToggleCoverScreenHardware()
                                if (!active && foldableState.coverScreenAvailability == CoverScreenAvailability.UNSUPPORTED) {
                                    onSetCoverPreviewVisible(true)
                                }
                            },
                            modifier = Modifier.testTag("reader_cover_screen_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.DevicesFold,
                                contentDescription = stringResource(R.string.cd_cover_screen),
                                tint = if (foldableState.coverScreenAvailability == CoverScreenAvailability.ACTIVE) {
                                    palette.pageAccent
                                } else palette.pageText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val chTitle = content?.chapters?.getOrNull(book.currentChapter)?.title
                                val label = if (!chTitle.isNullOrBlank()) "$chTitle — p.${safePage + 1}" else "Page ${safePage + 1}"
                                onAddBookmark(book.currentChapter, safePage, label)
                            },
                            modifier = Modifier.testTag("reader_bookmark_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.BookmarkAdd,
                                contentDescription = stringResource(R.string.cd_bookmark),
                                tint = palette.pageText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (book.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = stringResource(R.string.cd_favorite),
                                tint = if (book.favorite) palette.pageAccent else palette.pageText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.45f), thickness = 0.5.dp)
                }
            }
        }

        // Compact bottom floating reader chrome (Bottom + Horizontal insets ONLY)
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = palette.chromeBackground.copy(alpha = 0.98f),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    HorizontalDivider(color = palette.divider.copy(alpha = 0.45f), thickness = 0.5.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    ) {
                        Slider(
                            value = if (isDraggingSlider) sliderDraft else safePage.toFloat(),
                            onValueChange = { v ->
                                isDraggingSlider = true
                                sliderDraft = v
                            },
                            onValueChangeFinished = {
                                isDraggingSlider = false
                                onPageChange(book.currentChapter, sliderDraft.toInt(), totalPages)
                            },
                            valueRange = 0f..(totalPages - 1).coerceAtLeast(1).toFloat(),
                            enabled = totalPages > 1,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.pageAccent,
                                activeTrackColor = palette.pageAccent,
                                inactiveTrackColor = palette.divider.copy(alpha = 0.45f)
                            ),
                            thumb = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(palette.pageAccent)
                                )
                            },
                            track = { sliderState ->
                                val fraction = if (sliderState.valueRange.endInclusive > sliderState.valueRange.start) {
                                    ((sliderState.value - sliderState.valueRange.start) /
                                        (sliderState.valueRange.endInclusive - sliderState.valueRange.start))
                                        .coerceIn(0f, 1f)
                                } else 0f
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.divider.copy(alpha = 0.4f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.pageAccent)
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .testTag("reader_page_slider")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { showContentsSheet = true },
                            modifier = Modifier.testTag("reader_contents_button")
                        ) {
                            Icon(AppIcons.FormatListBulleted, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Contents", fontSize = 13.sp, maxLines = 1)
                        }
                        val shownPage = (if (isDraggingSlider) sliderDraft.toInt() else safePage) + 1
                        val shownPct = (shownPage * 100f / totalPages).toInt().coerceIn(0, 100)
                        Text(
                            text = "Page $shownPage of $totalPages · $shownPct%",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.pageMuted,
                            maxLines = 1
                        )
                        TextButton(
                            onClick = { showTypographySheet = true },
                            modifier = Modifier.testTag("reader_typography_button")
                        ) {
                            Icon(AppIcons.FormatSize, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isComicContent) "View" else "Aa · Theme", fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (snackbarHostState != null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(bottom = if (showChrome) 96.dp else 16.dp)
            )
        }

        DictionaryPopupOverlay(
            state = dictionaryState,
            onDismiss = onDismissDictionary,
            onRetryOnline = onRetryDictionaryOnline,
            onManageDictionaries = onManageDictionaries
        )
    }

    // Appearance / Font Sizing / Night Mode / Comic Sheet
    if (showTypographySheet) {
        ModalBottomSheet(onDismissRequest = { showTypographySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isComicContent) "Comic Display" else "Reader Appearance",
                    fontFamily = NewsreaderFontFamily,
                    style = MaterialTheme.typography.headlineMedium
                )
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReadingThemeMode.entries.forEach { mode ->
                        ThemeSwatchChip(
                            mode = mode,
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } }
                        )
                    }
                }

                if (isComicContent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Read comics right-to-left", modifier = Modifier.weight(1f))
                        Switch(
                            checked = effectiveComicRtl,
                            onCheckedChange = { c ->
                                comicRtlOverride = c
                                onUpdateSettings { it.copy(comicRtl = c) }
                            }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Two-page spread on wide screens", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.comicTwoPageSpread,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(comicTwoPageSpread = c) } }
                        )
                    }
                } else if (book.format == BookFormat.PDF) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Dark mode for PDFs", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.pdfNightInvert,
                            onCheckedChange = { c -> onUpdateSettings { it.copy(pdfNightInvert = c) } }
                        )
                    }
                } else {
                    Text("Font", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReaderFontFamily.entries.forEach { family ->
                            FilterChip(
                                selected = settings.fontFamily == family,
                                onClick = { onUpdateSettings { it.copy(fontFamily = family) } },
                                label = { Text(family.label, maxLines = 1) }
                            )
                        }
                    }
                    Text("Text size: ${settings.fontSizeSp}", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = settings.fontSizeSp.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v.toInt()) } },
                        valueRange = 13f..30f,
                        steps = 16,
                        modifier = Modifier.testTag("reader_font_size_slider")
                    )
                    Text("Page margins", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MarginMode.entries.forEach { m ->
                            FilterChip(
                                selected = settings.marginMode == m,
                                onClick = { onUpdateSettings { it.copy(marginMode = m) } },
                                label = { Text(m.label, maxLines = 1) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Book cover", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Upload an image or find one free online",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            showTypographySheet = false
                            onCustomizeCover()
                        },
                        modifier = Modifier.testTag("reader_customize_cover_button")
                    ) {
                        Text("Customize")
                    }
                }
            }
        }
    }

    // Table of Contents & Bookmarks Sheet
    if (showContentsSheet) {
        var tabIdx by remember { mutableIntStateOf(0) }
        val chapters = content?.chapters.orEmpty()
        ModalBottomSheet(onDismissRequest = { showContentsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = tabIdx) {
                    Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("Chapters (${chapters.size})") })
                    Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("Bookmarks (${bookmarks.size})") })
                }
                if (tabIdx == 0) {
                    val chapterStartPages = remember(measuredTextPages, chapters, settings.fontSizeSp) {
                        val pages = measuredTextPages ?: paginateChapters(chapters, settings.fontSizeSp, isWideSpread = false)
                        val map = HashMap<Int, Int>(chapters.size)
                        pages.forEachIndexed { pageIdx, textPage ->
                            map.putIfAbsent(textPage.chapterIndex, pageIdx)
                        }
                        map to pages.size.coerceAtLeast(1)
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(chapters, key = { it.index }) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val exactPage = chapterStartPages.first[ch.index] ?: 0
                                        onPageChange(ch.index, exactPage, chapterStartPages.second)
                                        showContentsSheet = false
                                    }
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ch.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (ch.index == book.currentChapter) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                } else {
                    if (bookmarks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No bookmarks saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(bookmarks, key = { it.bookmarkId }) { bm ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPageChange(bm.chapterIndex, bm.pageIndex, totalPages)
                                            showContentsSheet = false
                                        }
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Page ${bm.pageIndex + 1}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.bookmarkId) }) {
                                        Icon(AppIcons.DeleteOutline, contentDescription = "Delete bookmark")
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen Static Outer Cover Screen Preview Dialog
    if (showCoverPreviewModal) {
        Dialog(
            onDismissRequest = { onSetCoverPreviewVisible(false) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let(::configureFullScreenCoverWindow)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                CoverDisplayContent(
                    book = book,
                    showProgressHairline = true,
                    showPreviewBadge = true
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        )
                        .padding(12.dp)
                ) {
                    IconButton(
                        onClick = { onSetCoverPreviewVisible(false) },
                        modifier = Modifier.testTag("close_cover_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close preview",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
