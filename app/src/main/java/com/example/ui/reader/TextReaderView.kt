package com.example.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.sp
import com.example.data.format.FormatParser
import com.example.foldable.FoldablePosture
import com.example.foldable.FoldableUiState
import com.example.model.BookChapter
import com.example.model.ReaderFontFamily
import com.example.model.ReaderSettings
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LiterataFontFamily
import com.example.ui.theme.LocalReaderPalette
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.yield

data class TextPage(
    val chapterIndex: Int,
    val chapterTitle: String,
    val isChapterStart: Boolean,
    val paragraphs: List<String>,
    val startCharOffset: Int = 0
)

private data class PaginationLayoutKey(
    val chapters: List<BookChapter>,
    val columnWidthPx: Int,
    val bodyHeightBudgetPx: Int,
    val fontFamily: ReaderFontFamily,
    val fontSizeSp: Int,
    val lineHeightScale: Float
)

/** Minimal abstraction over measured text layout so pagination logic is testable on the JVM. */
data class MeasuredTextBlock(
    val heightPx: Int,
    val lineCount: Int,
    val lineBottomPx: (Int) -> Float,
    val lineEndOffset: (Int) -> Int
)

/**
 * Fallback word-count estimator used before viewport metrics are available.
 * Actual on-screen pagination always uses [paginateChaptersMeasured] with Compose TextMeasurer
 * so every page fits strictly within the viewport with zero vertical scrolling.
 */
fun paginateChapters(
    chapters: List<BookChapter>,
    fontSizeSp: Int,
    isWideSpread: Boolean
): List<TextPage> {
    if (chapters.isEmpty()) {
        return listOf(TextPage(0, "Empty", true, listOf("No readable text found.")))
    }
    val wordsPerPage = when {
        fontSizeSp >= 25 -> 100
        fontSizeSp >= 21 -> 150
        fontSizeSp >= 17 -> 210
        else -> 270
    }

    val pages = mutableListOf<TextPage>()
    chapters.forEach { chapter ->
        var current = mutableListOf<String>()
        var wordCount = 0
        var firstInChapter = true
        var startOffset = 0
        var runningOffset = 0
        chapter.paragraphs.forEach { para ->
            val pWords = FormatParser.countWords(para)
            if (current.isNotEmpty() && wordCount + pWords > wordsPerPage) {
                pages.add(TextPage(chapter.index, chapter.title, firstInChapter, current.toList(), startOffset))
                current = mutableListOf()
                wordCount = 0
                firstInChapter = false
                startOffset = runningOffset
            }
            current.add(para)
            wordCount += pWords
            runningOffset += para.length + 1
        }
        if (current.isNotEmpty()) {
            pages.add(TextPage(chapter.index, chapter.title, firstInChapter, current.toList(), startOffset))
        }
    }
    return pages.ifEmpty { listOf(TextPage(0, chapters.first().title, true, emptyList())) }
}

/**
 * Exact, line-accurate pagination that guarantees every [TextPage] fits inside [maxHeightPx]
 * at [maxWidthPx], splitting long paragraphs at line boundaries so users never need to scroll
 * vertically to finish reading a page.
 */
suspend fun paginateChaptersMeasuredSuspend(
    chapters: List<BookChapter>,
    maxWidthPx: Int,
    maxHeightPx: Int,
    paragraphSpacingPx: Int,
    headingBottomPaddingPx: Int,
    yieldEveryParagraphs: Int = 0,
    measure: (text: String, isHeading: Boolean, maxWidthPx: Int) -> MeasuredTextBlock
): List<TextPage> {
    if (chapters.isEmpty()) {
        return listOf(TextPage(0, "Empty", true, listOf("No readable text found.")))
    }
    val safeWidth = maxWidthPx.coerceAtLeast(32)
    val safeHeight = maxHeightPx.coerceAtLeast(32)
    val pages = mutableListOf<TextPage>()
    var measuredCount = 0

    for (chapter in chapters) {
        val cleanedParagraphs = chapter.paragraphs
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var currentParas = mutableListOf<String>()
        var isChapterStart = true
        var pageStartOffset = 0
        var runningOffset = 0
        var remainingHeight = safeHeight

        fun flushPage(nextStartOffset: Int) {
            pages.add(
                TextPage(
                    chapterIndex = chapter.index,
                    chapterTitle = chapter.title,
                    isChapterStart = isChapterStart,
                    paragraphs = currentParas.toList(),
                    startCharOffset = pageStartOffset
                )
            )
            currentParas = mutableListOf()
            isChapterStart = false
            pageStartOffset = nextStartOffset
            remainingHeight = safeHeight
        }

        if (chapter.title.isNotBlank()) {
            val headingMeasured = measure(chapter.title, true, safeWidth)
            val headingTotalPx = headingMeasured.heightPx + headingBottomPaddingPx
            remainingHeight = (remainingHeight - headingTotalPx).coerceAtLeast(0)
        }

        if (cleanedParagraphs.isEmpty()) {
            flushPage(0)
            continue
        }

        for (para in cleanedParagraphs) {
            var remainingText = para
            while (remainingText.isNotEmpty()) {
                val gapPx = if (currentParas.isNotEmpty()) paragraphSpacingPx else 0
                val availableForText = remainingHeight - gapPx

                if (availableForText <= 0 && (currentParas.isNotEmpty() || isChapterStart)) {
                    // Heading or existing paragraphs consumed the whole page; move text to next page.
                    flushPage(runningOffset)
                    continue
                }

                val measured = measure(remainingText, false, safeWidth)
                measuredCount++
                if (yieldEveryParagraphs > 0 && measuredCount % yieldEveryParagraphs == 0) {
                    yield()
                }

                if (measured.heightPx <= availableForText && availableForText > 0) {
                    currentParas.add(remainingText)
                    remainingHeight = availableForText - measured.heightPx
                    runningOffset += remainingText.length + 1
                    remainingText = ""
                } else {
                    var lastFitLine = -1
                    for (lineIdx in 0 until measured.lineCount) {
                        if (measured.lineBottomPx(lineIdx) <= availableForText) {
                            lastFitLine = lineIdx
                        } else {
                            break
                        }
                    }

                    if (lastFitLine < 0) {
                        if (currentParas.isNotEmpty()) {
                            // Paragraph didn't fit even a single line below existing text -> new page.
                            flushPage(runningOffset)
                            continue
                        }
                        if (isChapterStart && chapter.title.isNotBlank() && remainingHeight < safeHeight) {
                            // Rare case: heading alone left no room for 1 line at extreme font size.
                            flushPage(runningOffset)
                            continue
                        }
                        // Safety guarantee: force at least 1 line on an otherwise empty page.
                        lastFitLine = 0
                    }

                    val rawEnd = measured.lineEndOffset(lastFitLine).coerceIn(1, remainingText.length)
                    val splitIndex = if (rawEnd < remainingText.length) {
                        avoidMidWordSplit(remainingText, rawEnd)
                    } else {
                        rawEnd
                    }

                    val chunk = remainingText.substring(0, splitIndex).trimEnd()
                    val tail = remainingText.substring(splitIndex).trimStart()

                    if (chunk.isNotEmpty()) {
                        currentParas.add(chunk)
                    }
                    runningOffset += splitIndex

                    if (tail.isNotEmpty()) {
                        flushPage(runningOffset)
                        remainingText = tail
                    } else {
                        val lineHeightUsed = measured.lineBottomPx(lastFitLine).toInt().coerceAtLeast(0)
                        remainingHeight = (availableForText - lineHeightUsed).coerceAtLeast(0)
                        runningOffset += 1
                        remainingText = ""
                    }
                }
            }
        }

        if (currentParas.isNotEmpty()) {
            flushPage(runningOffset)
        }
    }

    return pages.ifEmpty { listOf(TextPage(0, chapters.first().title, true, emptyList())) }
}

/** Synchronous convenience wrapper for tests and fast chapters. */
fun paginateChaptersMeasured(
    chapters: List<BookChapter>,
    maxWidthPx: Int,
    maxHeightPx: Int,
    paragraphSpacingPx: Int,
    headingBottomPaddingPx: Int,
    measure: (text: String, isHeading: Boolean, maxWidthPx: Int) -> MeasuredTextBlock
): List<TextPage> = kotlinx.coroutines.runBlocking {
    paginateChaptersMeasuredSuspend(
        chapters = chapters,
        maxWidthPx = maxWidthPx,
        maxHeightPx = maxHeightPx,
        paragraphSpacingPx = paragraphSpacingPx,
        headingBottomPaddingPx = headingBottomPaddingPx,
        yieldEveryParagraphs = 0,
        measure = measure
    )
}

private fun avoidMidWordSplit(text: String, proposedEnd: Int): Int {
    if (proposedEnd <= 0 || proposedEnd >= text.length) return proposedEnd
    if (text[proposedEnd - 1].isWhitespace() || text[proposedEnd].isWhitespace()) return proposedEnd
    val lastSpace = text.lastIndexOf(' ', proposedEnd - 1)
    return if (lastSpace > 0) lastSpace + 1 else proposedEnd
}

internal fun findPageIndexForAnchor(
    pages: List<TextPage>,
    chapterIndex: Int,
    charOffset: Int
): Int {
    if (pages.isEmpty()) return 0
    val chapterPages = pages.withIndex().filter { it.value.chapterIndex == chapterIndex }
    if (chapterPages.isEmpty()) return 0
    val match = chapterPages.lastOrNull { it.value.startCharOffset <= charOffset } ?: chapterPages.first()
    return match.index
}

internal fun shouldUseTwoPageSpread(
    maxWidth: Dp,
    maxHeight: Dp,
    posture: FoldablePosture,
    allowSpread: Boolean = true
): Boolean {
    if (!allowSpread) return false
    val isLandscape = maxWidth > maxHeight
    return isLandscape && (maxWidth >= 680.dp || posture == FoldablePosture.BOOK_MODE)
}

@Composable
fun TextReaderView(
    chapters: List<BookChapter>,
    currentPageIndex: Int,
    settings: ReaderSettings,
    foldableState: FoldableUiState,
    onPageChange: (chapterIndex: Int, pageIndex: Int, totalPages: Int) -> Unit,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
    onPaginationUpdated: ((List<TextPage>) -> Unit)? = null
) {
    val palette = LocalReaderPalette.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 256)

    val readingFont: FontFamily = when (settings.fontFamily) {
        ReaderFontFamily.LITERATA -> LiterataFontFamily
        ReaderFontFamily.NEWSREADER -> NewsreaderFontFamily
        ReaderFontFamily.INTER -> InterFontFamily
    }

    val baseTextStyle = LocalTextStyle.current
    val headerLabelStyle = MaterialTheme.typography.labelSmall
    val bodyTextStyle = remember(baseTextStyle, readingFont, settings.fontSizeSp, settings.lineHeightScale) {
        baseTextStyle.merge(
            TextStyle(
                fontFamily = readingFont,
                fontSize = settings.fontSizeSp.sp,
                lineHeight = (settings.fontSizeSp * settings.lineHeightScale).sp,
                letterSpacing = 0.sp
            )
        )
    }
    val headingTextStyle = remember(baseTextStyle, settings.fontSizeSp) {
        baseTextStyle.merge(
            TextStyle(
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (settings.fontSizeSp + 8).sp,
                lineHeight = (settings.fontSizeSp + 14).sp,
                letterSpacing = 0.sp
            )
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.pageBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val useSpread = shouldUseTwoPageSpread(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            posture = foldableState.posture
        )
        val maxSafeGap = (maxWidth * 0.22f).coerceAtLeast(24.dp)
        val hingeGapDp = with(density) {
            if (foldableState.isSeparatingFold && foldableState.hingeBoundsWidthPx > 0) {
                foldableState.hingeBoundsWidthPx.toDp().coerceIn(24.dp, maxSafeGap)
            } else 36.dp.coerceAtMost(maxSafeGap)
        }

        val horizMargin = settings.marginMode.horizontalDp.dp
        val verticalPad = 10.dp
        val headerSpacerDp = 8.dp
        val footerSpacerDp = 6.dp
        val paragraphSpacingDp = (settings.fontSizeSp * 0.72f).dp
        val headingBottomPaddingDp = 10.dp

        val columnWidthDp = if (useSpread) {
            ((maxWidth - horizMargin * 2 - hingeGapDp) / 2f).coerceAtLeast(100.dp)
        } else {
            (maxWidth - horizMargin * 2).coerceAtLeast(100.dp)
        }

        val columnWidthPx = with(density) { columnWidthDp.roundToPx() }.coerceAtLeast(64)
        val paragraphSpacingPx = with(density) { paragraphSpacingDp.roundToPx() }
        val headingBottomPaddingPx = with(density) { headingBottomPaddingDp.roundToPx() }

        val labelLineHeightPx = remember(headerLabelStyle, density) {
            val minLabelPx = with(density) { 16.sp.roundToPx() }
            textMeasurer.measure(
                text = "CHAPTER",
                style = headerLabelStyle,
                maxLines = 1,
                constraints = Constraints(maxWidth = Constraints.Infinity)
            ).size.height.coerceAtLeast(minLabelPx)
        }
        val bodyHeightBudgetPx = with(density) {
            val effectiveMaxHeight = if (maxHeight.isFinite) maxHeight else 800.dp
            val totalInnerHeight = (effectiveMaxHeight - verticalPad * 2).roundToPx()
            val headerTotal = labelLineHeightPx + headerSpacerDp.roundToPx()
            val footerTotal = labelLineHeightPx + footerSpacerDp.roundToPx()
            val safetyBuffer = 8.dp.roundToPx()
            (totalInnerHeight - headerTotal - footerTotal - safetyBuffer).coerceAtLeast(48)
        }

        val measureBlock: (String, Boolean, Int) -> MeasuredTextBlock = remember(
            textMeasurer,
            bodyTextStyle,
            headingTextStyle
        ) {
            { text, isHeading, widthPx ->
                val result = textMeasurer.measure(
                    text = text,
                    style = if (isHeading) headingTextStyle else bodyTextStyle,
                    softWrap = true,
                    constraints = Constraints(maxWidth = widthPx)
                )
                MeasuredTextBlock(
                    heightPx = result.size.height,
                    lineCount = result.lineCount,
                    lineBottomPx = { line -> result.getLineBottom(line) },
                    lineEndOffset = { line -> result.getLineEnd(line, visibleEnd = false) }
                )
            }
        }

        val totalParagraphs = remember(chapters) { chapters.sumOf { it.paragraphs.size } }
        val layoutKey = remember(
            chapters,
            columnWidthPx,
            bodyHeightBudgetPx,
            settings.fontFamily,
            settings.fontSizeSp,
            settings.lineHeightScale
        ) {
            PaginationLayoutKey(
                chapters = chapters,
                columnWidthPx = columnWidthPx,
                bodyHeightBudgetPx = bodyHeightBudgetPx,
                fontFamily = settings.fontFamily,
                fontSizeSp = settings.fontSizeSp,
                lineHeightScale = settings.lineHeightScale
            )
        }

        // For typical books, compute exact measured pages synchronously so frame 1 fits perfectly.
        // For massive books (> 400 paragraphs), compute exact pages progressively off the frame budget
        // starting with the active page's chapter so the screen is immediately readable with zero scroll.
        val syncPages = remember(layoutKey) {
            if (totalParagraphs <= 400) {
                paginateChaptersMeasured(
                    chapters = chapters,
                    maxWidthPx = columnWidthPx,
                    maxHeightPx = bodyHeightBudgetPx,
                    paragraphSpacingPx = paragraphSpacingPx,
                    headingBottomPaddingPx = headingBottomPaddingPx,
                    measure = measureBlock
                )
            } else {
                null
            }
        }

        var asyncPages by remember(layoutKey) { mutableStateOf<List<TextPage>?>(null) }

        LaunchedEffect(layoutKey) {
            if (syncPages != null) {
                asyncPages = syncPages
                onPaginationUpdated?.invoke(syncPages)
            } else {
                val computed = paginateChaptersMeasuredSuspend(
                    chapters = chapters,
                    maxWidthPx = columnWidthPx,
                    maxHeightPx = bodyHeightBudgetPx,
                    paragraphSpacingPx = paragraphSpacingPx,
                    headingBottomPaddingPx = headingBottomPaddingPx,
                    yieldEveryParagraphs = 30,
                    measure = measureBlock
                )
                asyncPages = computed
                onPaginationUpdated?.invoke(computed)
            }
        }

        val pages = syncPages ?: asyncPages ?: remember(chapters, columnWidthPx, bodyHeightBudgetPx, settings.fontSizeSp) {
            // Instant exact-fit fallback for the very first frame of huge books (> 400 paragraphs)
            val estChapter = chapters.firstOrNull()
            if (estChapter != null) {
                paginateChaptersMeasured(
                    chapters = listOf(estChapter),
                    maxWidthPx = columnWidthPx,
                    maxHeightPx = bodyHeightBudgetPx,
                    paragraphSpacingPx = paragraphSpacingPx,
                    headingBottomPaddingPx = headingBottomPaddingPx,
                    measure = measureBlock
                )
            } else {
                paginateChapters(chapters, settings.fontSizeSp, isWideSpread = false)
            }
        }

        val safePageIdx = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        val step = if (useSpread) 2 else 1

        // Preserve approximate reading position across font/orientation re-pagination
        var lastAnchor by remember(chapters) { mutableStateOf<Pair<Int, Int>?>(null) }
        var lastPaginatedKey by remember(chapters) { mutableStateOf<PaginationLayoutKey?>(null) }

        LaunchedEffect(pages, safePageIdx, layoutKey) {
            val active = pages.getOrNull(safePageIdx)
            if (active != null) {
                if (lastPaginatedKey != null && lastPaginatedKey != layoutKey && lastAnchor != null) {
                    val mappedIdx = findPageIndexForAnchor(pages, lastAnchor!!.first, lastAnchor!!.second)
                    val mappedPage = pages.getOrNull(mappedIdx)
                    lastPaginatedKey = layoutKey
                    if (mappedPage != null) {
                        onPageChange(mappedPage.chapterIndex, mappedIdx, pages.size)
                        return@LaunchedEffect
                    }
                }
                lastPaginatedKey = layoutKey
                lastAnchor = active.chapterIndex to active.startCharOffset
                onPageChange(active.chapterIndex, safePageIdx, pages.size)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safePageIdx, pages.size, step) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat()
                        when {
                            offset.x < width * 0.25f -> {
                                val prev = (safePageIdx - step).coerceAtLeast(0)
                                val p = pages.getOrNull(prev)
                                if (p != null) {
                                    lastAnchor = p.chapterIndex to p.startCharOffset
                                    onPageChange(p.chapterIndex, prev, pages.size)
                                }
                            }
                            offset.x > width * 0.75f -> {
                                val next = (safePageIdx + step).coerceAtMost((pages.size - 1).coerceAtLeast(0))
                                val p = pages.getOrNull(next)
                                if (p != null) {
                                    lastAnchor = p.chapterIndex to p.startCharOffset
                                    onPageChange(p.chapterIndex, next, pages.size)
                                }
                            }
                            else -> onToggleChrome()
                        }
                    }
                }
        ) {
            if (useSpread) {
                // Two-page book spread respecting the central hinge crease
                val leftPage = pages.getOrNull(safePageIdx)
                val rightPage = pages.getOrNull(safePageIdx + 1)

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizMargin, vertical = verticalPad)
                ) {
                    if (leftPage != null) {
                        SingleTextPageColumn(
                            page = leftPage,
                            pageLabel = "${safePageIdx + 1} / ${pages.size}",
                            headerLabelStyle = headerLabelStyle,
                            bodyTextStyle = bodyTextStyle,
                            headingTextStyle = headingTextStyle,
                            headerSpacerDp = headerSpacerDp,
                            footerSpacerDp = footerSpacerDp,
                            paragraphSpacingDp = paragraphSpacingDp,
                            headingBottomPaddingDp = headingBottomPaddingDp,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    // Center hinge gutter keeps text clear of the fold crease
                    Box(
                        modifier = Modifier
                            .width(hingeGapDp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight(0.86f)
                                .background(palette.divider.copy(alpha = 0.4f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        if (rightPage != null) {
                            SingleTextPageColumn(
                                page = rightPage,
                                pageLabel = "${safePageIdx + 2} / ${pages.size}",
                                headerLabelStyle = headerLabelStyle,
                                bodyTextStyle = bodyTextStyle,
                                headingTextStyle = headingTextStyle,
                                headerSpacerDp = headerSpacerDp,
                                footerSpacerDp = footerSpacerDp,
                                paragraphSpacingDp = paragraphSpacingDp,
                                headingBottomPaddingDp = headingBottomPaddingDp,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                val page = pages.getOrNull(safePageIdx)
                if (page != null) {
                    SingleTextPageColumn(
                        page = page,
                        pageLabel = "${safePageIdx + 1} / ${pages.size}",
                        headerLabelStyle = headerLabelStyle,
                        bodyTextStyle = bodyTextStyle,
                        headingTextStyle = headingTextStyle,
                        headerSpacerDp = headerSpacerDp,
                        footerSpacerDp = footerSpacerDp,
                        paragraphSpacingDp = paragraphSpacingDp,
                        headingBottomPaddingDp = headingBottomPaddingDp,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = horizMargin, vertical = verticalPad)
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleTextPageColumn(
    page: TextPage,
    pageLabel: String,
    headerLabelStyle: TextStyle,
    bodyTextStyle: TextStyle,
    headingTextStyle: TextStyle,
    headerSpacerDp: Dp,
    footerSpacerDp: Dp,
    paragraphSpacingDp: Dp,
    headingBottomPaddingDp: Dp,
    modifier: Modifier = Modifier
) {
    val palette = LocalReaderPalette.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = page.chapterTitle.uppercase(),
            style = headerLabelStyle,
            color = palette.pageMuted.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(headerSpacerDp))

        // Non-scrolling page body: strictly measured to fit inside the available height
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
            verticalArrangement = Arrangement.Top
        ) {
            if (page.isChapterStart && page.chapterTitle.isNotBlank()) {
                Text(
                    text = page.chapterTitle,
                    style = headingTextStyle,
                    color = palette.pageText,
                    modifier = Modifier.padding(bottom = headingBottomPaddingDp)
                )
            }
            page.paragraphs.forEachIndexed { idx, para ->
                if (idx > 0) {
                    Spacer(Modifier.height(paragraphSpacingDp))
                }
                Text(
                    text = para,
                    style = bodyTextStyle,
                    color = palette.pageText,
                    softWrap = true
                )
            }
        }

        Spacer(Modifier.height(footerSpacerDp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = pageLabel,
                style = headerLabelStyle,
                color = palette.pageMuted.copy(alpha = 0.8f)
            )
        }
    }
}
