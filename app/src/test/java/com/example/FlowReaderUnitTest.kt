package com.example

import com.example.data.format.FormatParser
import com.example.model.BookChapter
import com.example.model.BookFormat
import com.example.model.MarginMode
import com.example.model.ReaderFontFamily
import com.example.model.ReadingStatus
import com.example.model.ReadingThemeMode
import com.example.model.ShelfColorKey
import com.example.ui.reader.paginateChapters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowReaderUnitTest {

    @Test
    fun `natural sort orders nested comic paths and avoids long overflow`() {
        val paths = listOf(
            "vol10/page2.jpg",
            "vol2/page10.jpg",
            "vol2/page2.jpg",
            "vol2/page1.jpg",
            "vol1/page003.jpg",
            "vol1/page2.jpg"
        )
        val sorted = paths.sortedWith(FormatParser.naturalOrderStringComparator)
        assertEquals(
            listOf(
                "vol1/page2.jpg",
                "vol1/page003.jpg",
                "vol2/page1.jpg",
                "vol2/page2.jpg",
                "vol2/page10.jpg",
                "vol10/page2.jpg"
            ),
            sorted
        )

        // Huge numbers beyond Long.MAX_VALUE must compare cleanly without throwing
        val hugeA = "scan_999999999999999999999999999991.png"
        val hugeB = "scan_999999999999999999999999999992.png"
        assertTrue(FormatParser.compareNatural(hugeA, hugeB) < 0)
        assertTrue(FormatParser.compareNatural("Page1.jpg", "page2.jpg") < 0)
    }

    @Test
    fun `parseTarOctal handles spaces nulls empty and invalid headers`() {
        assertEquals(0L, FormatParser.parseTarOctal(""))
        assertEquals(0L, FormatParser.parseTarOctal("   \u0000\u0000  "))
        assertEquals(668L, FormatParser.parseTarOctal("00001234\u0000"))
        assertEquals(512L, FormatParser.parseTarOctal("  00001000 "))
        assertNull(FormatParser.parseTarOctal("not_octal"))
        assertNull(FormatParser.parseTarOctal("00089"))
    }

    @Test
    fun `decodeXmlEntities decodes named decimal and hex entities safely`() {
        val input = "Tom &amp; Jerry &mdash; &ldquo;it&#8217;s a &rsquo;test&rsquo;&rdquo; &#x2014; &#9999999999;"
        val decoded = FormatParser.decodeXmlEntitiesPublic(input)
        assertTrue(decoded.contains("Tom & Jerry"))
        assertTrue(decoded.contains("—"))
        assertTrue(decoded.contains("“it’s a ’test’”"))
        assertTrue(decoded.contains("&#9999999999;"))
    }

    @Test
    fun `formatRichTextToPlain strips raw escaped double-escaped and CDATA html cleanly`() {
        // Real-world Calibre-style XML-escaped HTML in <dc:description>
        val escaped = "&lt;p&gt;A &lt;em&gt;gripping&lt;/em&gt; tale.&lt;/p&gt;&lt;p&gt;Second paragraph &amp;amp; more.&lt;/p&gt;"
        assertEquals(
            "A gripping tale.\n\nSecond paragraph & more.",
            FormatParser.formatRichTextToPlain(escaped, preserveParagraphs = true)
        )

        // Double-escaped HTML
        val doubleEscaped = "&amp;lt;div&amp;gt;Double &amp;lt;b&amp;gt;escaped&amp;lt;/b&amp;gt;.&amp;lt;/div&amp;gt;"
        assertEquals(
            "Double escaped.",
            FormatParser.formatRichTextToPlain(doubleEscaped, preserveParagraphs = true)
        )

        // CDATA with comments, script, style, break, and entities
        val cdata = "<![CDATA[<!-- note --><style>.a{color:red}</style><script>bad()</script>" +
            "<p>Line one<br/>Line two &ldquo;quoted&rdquo; &copy; 2026.</p>]]>"
        assertEquals(
            "Line one\nLine two “quoted” © 2026.",
            FormatParser.formatRichTextToPlain(cdata, preserveParagraphs = true)
        )

        // Compact bullet list
        val listHtml = "<p>Includes:</p><ul><li>Maps</li><li>Tide tables</li></ul>"
        assertEquals(
            "Includes:\n\n• Maps\n• Tide tables",
            FormatParser.formatRichTextToPlain(listHtml, preserveParagraphs = true)
        )

        // Single-line title/author mode collapses breaks and removes inline tags
        val inlineTitle = "<i>The</i><br/>Ocean&nbsp;&amp;&nbsp;Sky"
        assertEquals(
            "The Ocean & Sky",
            FormatParser.formatRichTextToPlain(inlineTitle, preserveParagraphs = false)
        )

        // Truncated trailing tag & literal comparison operators
        assertEquals(
            "Read more",
            FormatParser.formatRichTextToPlain("Read more <a href=\"https://example.com", preserveParagraphs = true)
        )
        assertEquals(
            "x < 5 and y > 2 & z",
            FormatParser.formatRichTextToPlain("x < 5 and y > 2 & z", preserveParagraphs = true)
        )
    }

    @Test
    fun `truncateAtWordBoundary cuts cleanly without splitting words`() {
        val sample = "One two three four five six seven eight nine ten"
        val truncated = FormatParser.truncateAtWordBoundary(sample, 24)
        assertTrue(truncated.endsWith("…"))
        assertTrue(truncated.length <= 24)
        assertEquals("One two three four five…", truncated)
    }

    @Test
    fun `paginateChapters handles empty chapters and scales with font size`() {
        val emptyPages = paginateChapters(emptyList(), fontSizeSp = 18, isWideSpread = false)
        assertEquals(1, emptyPages.size)
        assertTrue(emptyPages.first().isChapterStart)

        val longParagraph = List(50) { "word$it" }.joinToString(" ")
        val chapters = listOf(
            BookChapter(0, "One", List(6) { longParagraph }),
            BookChapter(1, "Two", List(3) { longParagraph })
        )
        val smallFont = paginateChapters(chapters, fontSizeSp = 14, isWideSpread = false)
        val largeFont = paginateChapters(chapters, fontSizeSp = 28, isWideSpread = true)
        assertTrue("Expected more pages at 28sp than 14sp", largeFont.size > smallFont.size)
        assertEquals(1, smallFont.count { it.chapterIndex == 0 && it.isChapterStart })
        assertEquals(1, smallFont.count { it.chapterIndex == 1 && it.isChapterStart })
    }

    @Test
    fun `enum parsers fall back safely on unknown or null values`() {
        assertEquals(BookFormat.TXT, BookFormat.fromNameSafe("UNKNOWN"))
        assertEquals(BookFormat.TXT, BookFormat.fromNameSafe(null))
        assertEquals(BookFormat.CBZ, BookFormat.fromExtension(".CBZ"))
        assertNotNull(BookFormat.fromExtension("epub"))
        assertNull(BookFormat.fromExtension("cbr"))

        assertEquals(ReadingThemeMode.NIGHT, ReadingThemeMode.fromNameSafe("INVALID"))
        assertEquals(ReaderFontFamily.LITERATA, ReaderFontFamily.fromNameSafe(null))
        assertEquals(MarginMode.BALANCED, MarginMode.fromNameSafe("HUGE"))
        assertEquals(ReadingStatus.UNREAD, ReadingStatus.fromNameSafe("LOST"))
        assertEquals(ShelfColorKey.SAGE, ShelfColorKey.fromNameSafe("NEON"))
    }

    @Test
    fun `countWords counts whitespace-delimited words accurately without splitting`() {
        assertEquals(0, FormatParser.countWords(""))
        assertEquals(0, FormatParser.countWords("   \n\t  "))
        assertEquals(1, FormatParser.countWords("FlowReader"))
        assertEquals(5, FormatParser.countWords("  One   two\tthree\nfour\r\nfive  "))
    }

    @Test
    fun `cover palette index handles known keys and arbitrary book keys safely`() {
        assertEquals(3, com.example.ui.theme.CoverGradientPalettes.indexForBook("cover_atlas", "bk1"))
        assertEquals(4, com.example.ui.theme.CoverGradientPalettes.indexForBook("cover_comic", "bk2"))
        assertEquals(2, com.example.ui.theme.CoverGradientPalettes.indexForBook("cover_botany", "bk3"))
        val idx = com.example.ui.theme.CoverGradientPalettes.indexForBook(null, "polygenelubricants")
        assertTrue(idx in com.example.ui.theme.CoverGradientPalettes.hexPalettes.indices)
    }

    @Test
    fun `folder scanner skips hidden and system directories`() {
        assertTrue(com.example.data.format.FolderBookScanner.shouldSkipDirectory(null))
        assertTrue(com.example.data.format.FolderBookScanner.shouldSkipDirectory(""))
        assertTrue(com.example.data.format.FolderBookScanner.shouldSkipDirectory(".thumbnails"))
        assertTrue(com.example.data.format.FolderBookScanner.shouldSkipDirectory(".git"))
        assertTrue(com.example.data.format.FolderBookScanner.shouldSkipDirectory("__MACOSX"))
        assertFalse(com.example.data.format.FolderBookScanner.shouldSkipDirectory("Sci-Fi"))
        assertFalse(com.example.data.format.FolderBookScanner.shouldSkipDirectory("2025"))
    }

    @Test
    fun `folder scanner classifies supported books, unsupported archives, and ignored files`() {
        val epub = com.example.data.format.FolderBookScanner.classifyDocument("Dune.epub", null)
        assertEquals(com.example.data.format.ScannedEntryKind.SUPPORTED, epub.first)
        assertEquals(BookFormat.EPUB, epub.second)

        val cbz = com.example.data.format.FolderBookScanner.classifyDocument("Issue_01.CBZ", "application/octet-stream")
        assertEquals(com.example.data.format.ScannedEntryKind.SUPPORTED, cbz.first)
        assertEquals(BookFormat.CBZ, cbz.second)

        val pdfByMime = com.example.data.format.FolderBookScanner.classifyDocument("Manual", "application/pdf")
        assertEquals(com.example.data.format.ScannedEntryKind.SUPPORTED, pdfByMime.first)
        assertEquals(BookFormat.PDF, pdfByMime.second)

        val cbr = com.example.data.format.FolderBookScanner.classifyDocument("OldComic.cbr", null)
        assertEquals(com.example.data.format.ScannedEntryKind.UNSUPPORTED_ARCHIVE, cbr.first)

        val cb7 = com.example.data.format.FolderBookScanner.classifyDocument("Bundle.cb7", null)
        assertEquals(com.example.data.format.ScannedEntryKind.UNSUPPORTED_ARCHIVE, cb7.first)

        val coverImg = com.example.data.format.FolderBookScanner.classifyDocument("cover.jpg", "image/jpeg")
        assertEquals(com.example.data.format.ScannedEntryKind.IGNORED, coverImg.first)

        val hiddenFile = com.example.data.format.FolderBookScanner.classifyDocument(".DS_Store", null)
        assertEquals(com.example.data.format.ScannedEntryKind.IGNORED, hiddenFile.first)
    }

    @Test
    fun `GutendexClient validates HTTPS allowlisted hosts and formats author names`() {
        val client = com.example.data.catalog.GutendexClient
        assertTrue(client.isAllowedHttpsUrl("https://gutendex.com/books/?search=dune"))
        assertTrue(client.isAllowedHttpsUrl("https://www.gutenberg.org/ebooks/84.epub3.images"))
        assertTrue(client.isAllowedHttpsUrl("https://aleph.gutenberg.org/files/84/84-0.txt"))
        assertFalse(client.isAllowedHttpsUrl("http://gutendex.com/books/"))
        assertFalse(client.isAllowedHttpsUrl("https://evil.example.com/book.epub"))
        assertFalse(client.isAllowedHttpsUrl("file:///etc/passwd"))

        assertEquals("Mary Wollstonecraft Shelley", client.formatAuthorName("Shelley, Mary Wollstonecraft"))
        assertEquals("Jane Austen", client.formatAuthorName("Austen, Jane"))
        assertEquals("Homer", client.formatAuthorName("Homer"))
    }

    @Test
    fun `category codec normalizes deduplicates strips delimiter and sorts`() {
        val raw = listOf("  sci-fi ", "Sci-Fi", "Classic|Era", "  ", "fantasy")
        val encoded = com.example.model.encodeCategories(raw)
        assertEquals("Classic Era|fantasy|sci-fi", encoded)
        assertEquals(listOf("Classic Era", "fantasy", "sci-fi"), com.example.model.decodeCategories(encoded))
        assertTrue(com.example.model.decodeCategories("").isEmpty())
    }

    @Test
    fun `LibraryFilterState combines categories status and page length filters accurately`() {
        fun makeBook(
            key: String,
            categories: List<String>,
            status: ReadingStatus,
            pages: Int,
            format: BookFormat = BookFormat.EPUB,
            fav: Boolean = false
        ) = com.example.model.BookItem(
            bookKey = key,
            title = key,
            author = "Author",
            format = format,
            description = "",
            coverPath = null,
            coverDrawableKey = null,
            localFilePath = null,
            fileSizeBytes = 1000L,
            shelfId = null,
            currentChapter = 0,
            currentPage = 0,
            totalPages = pages,
            progressPercent = 0.0,
            readingStatus = status,
            favorite = fav,
            cachedOffline = true,
            bundledEdition = false,
            lastDeviceName = "",
            lastReadEpochMs = 0L,
            syncState = com.example.model.SyncState.LOCAL,
            categories = categories
        )

        val shortUnreadSciFi = makeBook("short_scifi", listOf("Sci-Fi", "Classic"), ReadingStatus.UNREAD, 180)
        val longUnreadSciFi = makeBook("long_scifi", listOf("Sci-Fi"), ReadingStatus.UNREAD, 450)
        val shortReadingSciFi = makeBook("reading_scifi", listOf("Sci-Fi"), ReadingStatus.READING, 150)
        val shortUnreadFantasy = makeBook("short_fantasy", listOf("Fantasy"), ReadingStatus.UNREAD, 160)
        val all = listOf(shortUnreadSciFi, longUnreadSciFi, shortReadingSciFi, shortUnreadFantasy)

        // Exact user example: Sci-Fi, unread, less than 200 pages
        val filter = com.example.model.LibraryFilterState(
            categories = setOf("sci-fi"),
            statuses = setOf(ReadingStatus.UNREAD),
            pageLength = com.example.model.PageLengthFilter.UNDER_200
        )
        assertEquals(3, filter.activeCount)
        assertEquals(listOf("short_scifi"), all.filter { filter.matches(it) }.map { it.bookKey })

        // Match ALL vs Match ANY categories
        val bothCats = com.example.model.LibraryFilterState(
            categories = setOf("Sci-Fi", "Classic"),
            matchAllCategories = true
        )
        assertEquals(listOf("short_scifi"), all.filter { bothCats.matches(it) }.map { it.bookKey })

        val anyCat = bothCats.copy(matchAllCategories = false)
        assertEquals(
            listOf("short_scifi", "long_scifi", "reading_scifi"),
            all.filter { anyCat.matches(it) }.map { it.bookKey }
        )

        // Page length ranges
        assertTrue(com.example.model.PageLengthFilter.UNDER_200.matches(199))
        assertFalse(com.example.model.PageLengthFilter.UNDER_200.matches(200))
        assertTrue(com.example.model.PageLengthFilter.FROM_200_TO_400.matches(200))
        assertTrue(com.example.model.PageLengthFilter.FROM_200_TO_400.matches(400))
        assertTrue(com.example.model.PageLengthFilter.OVER_400.matches(401))
    }

    @Test
    fun `GutendexClient builds lean search URLs without languages=en bottleneck and encodes spaces`() {
        val client = com.example.data.catalog.GutendexClient
        assertEquals(
            "https://gutendex.com/books/?languages=en",
            client.buildGutendexSearchUrl("", page = 1)
        )
        assertEquals(
            "https://gutendex.com/books/?languages=en&page=2",
            client.buildGutendexSearchUrl("", page = 2)
        )
        assertEquals(
            "https://gutendex.com/books/?search=mary%20shelley",
            client.buildGutendexSearchUrl("  mary shelley  ", page = 1)
        )
        assertEquals(
            "https://gutendex.com/books/?search=dune&page=3",
            client.buildGutendexSearchUrl("dune", page = 3)
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?query=frankenstein",
            client.buildOpdsSearchUrl("frankenstein", page = 1)
        )
        assertEquals(
            "https://www.gutenberg.org/ebooks/search.opds/?query=frankenstein&start_index=26",
            client.buildOpdsSearchUrl("frankenstein", page = 2)
        )
    }

    @Test
    fun `paginateChaptersMeasured splits long paragraphs across pages with zero lost words`() {
        val lineHeightPx = 20
        val charsPerLine = 20
        val maxHeightPx = 100 // 5 lines max per page

        fun fakeWrapLines(text: String): List<IntRange> {
            val ranges = mutableListOf<IntRange>()
            var pos = 0
            while (pos < text.length) {
                var end = (pos + charsPerLine).coerceAtMost(text.length)
                if (end < text.length) {
                    val space = text.lastIndexOf(' ', end)
                    if (space > pos) end = space + 1
                }
                ranges.add(pos until end)
                pos = end
            }
            return ranges.ifEmpty { listOf(0 until 0) }
        }

        val longParagraph = List(30) { "word$it" }.joinToString(" ")
        val chapters = listOf(BookChapter(0, "Chapter One", listOf(longParagraph)))

        val pages = com.example.ui.reader.paginateChaptersMeasured(
            chapters = chapters,
            maxWidthPx = 400,
            maxHeightPx = maxHeightPx,
            paragraphSpacingPx = 12,
            headingBottomPaddingPx = 8
        ) { text, isHeading, _ ->
            val lh = if (isHeading) 32 else lineHeightPx
            val lines = if (isHeading) listOf(0 until text.length) else fakeWrapLines(text)
            com.example.ui.reader.MeasuredTextBlock(
                heightPx = lines.size * lh,
                lineCount = lines.size,
                lineBottomPx = { idx -> ((idx + 1) * lh).toFloat() },
                lineEndOffset = { idx -> lines[idx].last + 1 }
            )
        }

        // Heading takes 32+8=40px leaving 60px (3 lines) on page 1, then 5 lines per subsequent page
        assertTrue("Expected long paragraph to split across multiple pages, got ${pages.size}", pages.size >= 3)
        assertTrue(pages.first().isChapterStart)
        assertFalse(pages[1].isChapterStart)

        // Zero lost or duplicated words across all split pages
        val reconstructed = pages.flatMap { it.paragraphs }.joinToString(" ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        val originalWords = longParagraph.split(Regex("\\s+"))
        assertEquals(originalWords, reconstructed)

        // Every page fits strictly within maxHeightPx
        pages.forEachIndexed { idx, page ->
            var used = if (page.isChapterStart) 32 + 8 else 0
            page.paragraphs.forEachIndexed { pIdx, p ->
                if (pIdx > 0) used += 12
                used += fakeWrapLines(p).size * lineHeightPx
            }
            assertTrue("Page $idx overflowed ($used > $maxHeightPx)", used <= maxHeightPx)
        }
    }

    @Test
    fun `BookFormat fromFileName recognizes MOBI, AZW, AZW3, PDB, DOCX, ODT, KEPUB, and compound fb2 zip`() {
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("manga.epub"))
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("novel.kepub"))
        assertEquals(BookFormat.MOBI, BookFormat.fromFileName("book.mobi"))
        assertEquals(BookFormat.MOBI, BookFormat.fromFileName("legacy.prc"))
        assertEquals(BookFormat.AZW, BookFormat.fromFileName("old.azw"))
        assertEquals(BookFormat.AZW3, BookFormat.fromFileName("modern.azw3"))
        assertEquals(BookFormat.AZW3, BookFormat.fromFileName("combo.kf8"))
        assertEquals(BookFormat.PDB, BookFormat.fromFileName("palmdoc.pdb"))
        assertEquals(BookFormat.FB2, BookFormat.fromFileName("story.fb2"))
        assertEquals(BookFormat.FB2, BookFormat.fromFileName("story.fbz"))
        assertEquals(BookFormat.FB2, BookFormat.fromFileName("war_and_peace.fb2.zip"))
        assertEquals(BookFormat.DOCX, BookFormat.fromFileName("manuscript.docx"))
        assertEquals(BookFormat.ODT, BookFormat.fromFileName("draft.odt"))
        assertEquals(BookFormat.CBZ, BookFormat.fromFileName("issue01.cbz"))
        assertEquals(BookFormat.CBZ, BookFormat.fromFileName("issue01.zip"))
        assertNull(BookFormat.fromFileName("notes"))
    }

    @Test
    fun `FolderBookScanner classifies new e-reading formats and unsupported proprietary files`() {
        assertEquals(
            com.example.data.format.ScannedEntryKind.SUPPORTED to BookFormat.MOBI,
            com.example.data.format.FolderBookScanner.classifyDocument("dune.mobi", null)
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.SUPPORTED to BookFormat.AZW3,
            com.example.data.format.FolderBookScanner.classifyDocument("foundation.azw3", null)
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.SUPPORTED to BookFormat.FB2,
            com.example.data.format.FolderBookScanner.classifyDocument("novel.fb2.zip", "application/zip")
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.SUPPORTED to BookFormat.DOCX,
            com.example.data.format.FolderBookScanner.classifyDocument("book.docx", null)
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.SUPPORTED to BookFormat.ODT,
            com.example.data.format.FolderBookScanner.classifyDocument("book.odt", null)
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.UNSUPPORTED_ARCHIVE to null,
            com.example.data.format.FolderBookScanner.classifyDocument("protected.kfx", null)
        )
        assertEquals(
            com.example.data.format.ScannedEntryKind.UNSUPPORTED_ARCHIVE to null,
            com.example.data.format.FolderBookScanner.classifyDocument("scan.djvu", null)
        )
    }

    @Test
    fun `MobiParser decompressPalmDoc decodes literals, space-char pairs, and overlapping LZ77 runs`() {
        // "Hello" (literal), " w" (0xC0 | 'w'), "orld" (0x04 literal run), backreference dist=1 length=3 ("ddd")
        val compressed = byteArrayOf(
            'H'.code.toByte(), 'e'.code.toByte(), 'l'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(),
            (0xC0 or 'w'.code).toByte(),
            0x04, 'o'.code.toByte(), 'r'.code.toByte(), 'l'.code.toByte(), 'd'.code.toByte(),
            // distance=1, len=3 => pair = (1 shl 3) | (3 - 3) = 0x0008 => 0x80, 0x08
            0x80.toByte(), 0x08
        )
        val out = java.io.ByteArrayOutputStream()
        com.example.data.format.MobiParser.decompressPalmDoc(compressed, 0, compressed.size, out)
        assertEquals("Hello worldddd", String(out.toByteArray(), Charsets.UTF_8))
    }

    @Test
    fun `AppVersionInfo uses semantic versioning aligned with BuildConfig and history`() {
        val semver = Regex("""^\d+\.\d+\.\d+$""")
        assertTrue(
            "Expected MAJOR.MINOR.PATCH versionName, got ${com.example.model.AppVersionInfo.versionName}",
            semver.matches(com.example.model.AppVersionInfo.versionName)
        )
        assertTrue(com.example.model.AppVersionInfo.versionCode >= 10)
        assertEquals(
            com.example.model.AppVersionInfo.versionName,
            com.example.model.AppVersionInfo.releaseHistory.first().version
        )
        assertEquals("1.0.0", com.example.model.AppVersionInfo.releaseHistory.last().version)
        val allVersions = com.example.model.AppVersionInfo.releaseHistory.map { it.version }
        assertTrue(
            "Expected all releaseHistory versions to match MAJOR.MINOR.PATCH",
            allVersions.all { semver.matches(it) }
        )
        assertEquals(
            "Expected unique version entries in releaseHistory",
            allVersions.size,
            allVersions.toSet().size
        )
    }

    @Test
    fun `formatChapterDisplayTitle prefixes bare numbers and Roman numerals only`() {
        assertEquals("Chapter 1", com.example.ui.reader.formatChapterDisplayTitle("1"))
        assertEquals("Chapter 14", com.example.ui.reader.formatChapterDisplayTitle(" 14. "))
        assertEquals("Chapter 3", com.example.ui.reader.formatChapterDisplayTitle("3:"))
        assertEquals("Chapter IV", com.example.ui.reader.formatChapterDisplayTitle("iv"))
        assertEquals("Chapter XII", com.example.ui.reader.formatChapterDisplayTitle("XII."))
        assertEquals("Chapter 2", com.example.ui.reader.formatChapterDisplayTitle("Chapter 2"))
        assertEquals("Prologue", com.example.ui.reader.formatChapterDisplayTitle("Prologue"))
        assertEquals("DIM", com.example.ui.reader.formatChapterDisplayTitle("DIM"))
        assertEquals("", com.example.ui.reader.formatChapterDisplayTitle("   "))
    }

    @Test
    fun `StarDictParser extracts clean words around punctuation quotes and em-dashes`() {
        val sample = "“Harbor-light,” whispered Captain's log—steady 42 knots."
        assertEquals(
            "Harbor-light",
            com.example.data.dictionary.StarDictParser.extractWordAtOffset(sample, 3)?.word
        )
        assertEquals(
            "whispered",
            com.example.data.dictionary.StarDictParser.extractWordAtOffset(sample, 20)?.word
        )
        assertEquals(
            "steady",
            com.example.data.dictionary.StarDictParser.extractWordAtOffset(sample, sample.indexOf("steady") + 2)?.word
        )
        assertNull(
            com.example.data.dictionary.StarDictParser.extractWordAtOffset(sample, sample.indexOf("42"))
        )
    }

    @Test
    fun `StarDictParser generates English stem candidates for inflected words`() {
        val parser = com.example.data.dictionary.StarDictParser
        assertTrue("run" in parser.candidateLookupWords("running"))
        assertTrue("study" in parser.candidateLookupWords("studies"))
        assertTrue("walk" in parser.candidateLookupWords("walked"))
        assertTrue("hope" in parser.candidateLookupWords("hoping"))
        assertTrue("happy" in parser.candidateLookupWords("happily"))
        assertTrue("book" in parser.candidateLookupWords("Book's"))
    }

    @Test
    fun `StarDictParser parses ifo index binary lookup and part of speech payload`() {
        val ifoText = """
            StarDict's dict ifo file
            version=2.4.2
            wordcount=2
            idxfilesize=25
            bookname=Mini WordNet
            sametypesequence=m
        """.trimIndent()
        val ifo = com.example.data.dictionary.StarDictParser.parseIfo(ifoText)
        assertNotNull(ifo)
        assertEquals("Mini WordNet", ifo!!.bookName)
        assertEquals(2, ifo.wordCount)

        val def1 = "/ˈlætɪtjuːd/\nn. angular distance north or south.\nv. to chart broadly.".toByteArray(Charsets.UTF_8)
        val def2 = "(adj.) peaceful and untroubled.".toByteArray(Charsets.UTF_8)
        val dictFile = java.io.File.createTempFile("test_stardict", ".dict")
        try {
            dictFile.writeBytes(def1 + def2)
            val idxOut = java.io.ByteArrayOutputStream()
            fun appendIdx(word: String, offset: Int, size: Int) {
                idxOut.write(word.toByteArray(Charsets.UTF_8))
                idxOut.write(0)
                idxOut.write(java.nio.ByteBuffer.allocate(8).putInt(offset).putInt(size).array())
            }
            appendIdx("latitude", 0, def1.size)
            appendIdx("serene", def1.size, def2.size)

            val index = com.example.data.dictionary.StarDictParser.parseIndexBytes(idxOut.toByteArray(), 32)
            assertEquals(2, index.size)

            val hit = com.example.data.dictionary.StarDictParser.lookupWord("Latitudes", index, dictFile, ifo)
            assertNotNull(hit)
            assertEquals("latitude", hit!!.word)
            assertEquals("/ˈlætɪtjuːd/", hit.phonetic)
            assertEquals("noun", hit.meanings[0].partOfSpeech)
            assertEquals("verb", hit.meanings[1].partOfSpeech)
            assertEquals("Mini WordNet", hit.sourceName)
            assertEquals(com.example.model.DictionarySourceType.STARDICT, hit.sourceType)

            val adjHit = com.example.data.dictionary.StarDictParser.lookupWord("serene", index, dictFile, ifo)
            assertEquals("adjective", adjHit!!.meanings.first().partOfSpeech)
        } finally {
            dictFile.delete()
        }
    }

    @Test
    fun `FreeDictionaryClient validates HTTPS host safely`() {
        val client = com.example.data.dictionary.FreeDictionaryClient
        assertTrue(client.isAllowedUrl("https://api.dictionaryapi.dev/api/v2/entries/en/harbor"))
        assertFalse(client.isAllowedUrl("http://api.dictionaryapi.dev/api/v2/entries/en/harbor"))
        assertFalse(client.isAllowedUrl("https://example.org/api/v2/entries/en/harbor"))
        assertEquals(
            "https://api.dictionaryapi.dev/api/v2/entries/en/sea%20glass",
            client.buildLookupUrl(" Sea Glass ")
        )
    }
}
