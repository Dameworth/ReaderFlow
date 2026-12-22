package com.example

import com.example.data.catalog.GutendexClient
import com.example.data.format.EpubComicSupport
import com.example.data.format.FormatParser
import com.example.data.format.MobiParser
import com.example.data.format.OfficeDocParser
import com.example.model.BookChapter
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.LibraryFilterState
import com.example.model.PageLengthFilter
import com.example.model.ReadingStatus
import com.example.model.SyncState
import com.example.ui.reader.MeasuredTextBlock
import com.example.ui.reader.paginateChaptersMeasured
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Repeatable JVM/Robolectric microbenchmarks for FlowReader's core parsing, filtering,
 * catalog decoding, and pagination hot paths. Prints a structured table to stdout.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlowReaderBenchmarkTest {

    private data class BenchmarkResult(
        val name: String,
        val payload: String,
        val iterations: Int,
        val avgMs: Double,
        val minMs: Double,
        val maxMs: Double,
        val throughput: String
    )

    private fun measure(
        name: String,
        payload: String,
        warmup: Int = 5,
        iterations: Int = 25,
        throughputLabel: (avgMs: Double) -> String,
        block: () -> Unit
    ): BenchmarkResult {
        repeat(warmup) { block() }
        val samples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val start = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - start) / 1_000_000.0
        }
        val avg = samples.average()
        val min = samples.minOrNull() ?: 0.0
        val max = samples.maxOrNull() ?: 0.0
        return BenchmarkResult(name, payload, iterations, avg, min, max, throughputLabel(avg))
    }

    @Test
    fun runCoreBenchmarks() {
        val results = mutableListOf<BenchmarkResult>()

        // 1. PalmDOC LZ77 decompression (~100 KB expanded payload)
        val compressed = buildCompressedPalmDocPayload(repeatCount = 2500)
        val verifyOut = ByteArrayOutputStream()
        MobiParser.decompressPalmDoc(compressed, 0, compressed.size, verifyOut, 512 * 1024)
        val expandedBytes = verifyOut.size()
        assertTrue("Expected expanded payload >= 50KB, got $expandedBytes", expandedBytes >= 50_000)
        val outBuf = ByteArrayOutputStream(expandedBytes + 1024)
        results.add(
            measure(
                name = "PalmDOC decompress",
                payload = "${expandedBytes / 1024} KB out",
                warmup = 5,
                iterations = 40,
                throughputLabel = { ms ->
                    val mbPerSec = (expandedBytes / (1024.0 * 1024.0)) / (ms / 1000.0)
                    String.format(Locale.ROOT, "%.1f MB/s", mbPerSec)
                }
            ) {
                outBuf.reset()
                MobiParser.decompressPalmDoc(compressed, 0, compressed.size, outBuf, 512 * 1024)
            }
        )

        // 2. HTML/entity stripping via FormatParser.formatRichTextToPlain
        val richSnippet = (
            "&lt;p&gt;A &lt;em&gt;gripping&lt;/em&gt; voyage &mdash; &ldquo;beyond the chart&rdquo; &amp;amp; " +
                "past every beacon.&lt;/p&gt;<script>noop()</script><p>Latitude 42&#176; N &copy; 2026.</p>"
            ).repeat(50)
        results.add(
            measure(
                name = "Rich text sanitize",
                payload = "${richSnippet.length / 1024} KB HTML",
                warmup = 5,
                iterations = 25,
                throughputLabel = { ms ->
                    val kbPerSec = (richSnippet.length / 1024.0) / (ms / 1000.0)
                    String.format(Locale.ROOT, "%.0f KB/s", kbPerSec)
                }
            ) {
                val out = FormatParser.formatRichTextToPlain(richSnippet, preserveParagraphs = true)
                assertTrue(out.isNotEmpty())
            }
        )

        // 3. Measured pagination across a 500-paragraph chapter
        val paraText = "The sea kept its own ledger of tides, drifting lanterns, and salt-stained sails " +
            "while the barque held steady along the meridian line beneath clear winter stars."
        val bigChapter = listOf(
            BookChapter(0, "Chapter I", List(500) { idx -> "[$idx] $paraText" })
        )
        val fakeMeasure: (String, Boolean, Int) -> MeasuredTextBlock = { text, isHeading, _ ->
            val charsPerLine = if (isHeading) 28 else 48
            val lineHeight = if (isHeading) 38f else 28f
            val lines = ((text.length + charsPerLine - 1) / charsPerLine).coerceAtLeast(1)
            MeasuredTextBlock(
                heightPx = (lines * lineHeight).toInt(),
                lineCount = lines,
                lineBottomPx = { line -> (line + 1) * lineHeight },
                lineEndOffset = { line -> ((line + 1) * charsPerLine).coerceAtMost(text.length) }
            )
        }
        var lastPageCount = 0
        results.add(
            measure(
                name = "Reader pagination",
                payload = "500 paras",
                warmup = 5,
                iterations = 30,
                throughputLabel = { ms ->
                    String.format(Locale.ROOT, "%.0f paras/ms", 500.0 / ms.coerceAtLeast(0.001))
                }
            ) {
                val pages = paginateChaptersMeasured(
                    chapters = bigChapter,
                    maxWidthPx = 920,
                    maxHeightPx = 1520,
                    paragraphSpacingPx = 18,
                    headingBottomPaddingPx = 28,
                    measure = fakeMeasure
                )
                lastPageCount = pages.size
            }
        )
        assertTrue("Expected multi-page result, got $lastPageCount", lastPageCount > 10)

        // 4. Multi-facet library filter across 1,000 books
        val statuses = ReadingStatus.entries
        val formats = BookFormat.entries
        val catPool = listOf("Sci-Fi", "Fantasy", "Classic", "History", "Comics", "Mystery")
        val library = List(1_000) { i ->
            BookItem(
                bookKey = "bk_$i",
                title = "Volume $i",
                author = "Author ${i % 40}",
                format = formats[i % formats.size],
                description = "",
                coverPath = null,
                coverDrawableKey = null,
                localFilePath = null,
                fileSizeBytes = 1024L * (i + 1),
                shelfId = "shelf_${i % 5}",
                currentChapter = 0,
                currentPage = i % 100,
                totalPages = 80 + (i % 450),
                progressPercent = (i % 100).toDouble(),
                readingStatus = statuses[i % statuses.size],
                favorite = i % 4 == 0,
                cachedOffline = true,
                bundledEdition = false,
                lastDeviceName = "Test",
                lastReadEpochMs = i.toLong(),
                syncState = SyncState.LOCAL,
                categories = listOf(catPool[i % catPool.size], catPool[(i + 2) % catPool.size])
            )
        }
        val complexFilter = LibraryFilterState(
            statuses = setOf(ReadingStatus.UNREAD, ReadingStatus.READING),
            categories = setOf("Sci-Fi", "Classic"),
            matchAllCategories = false,
            pageLength = PageLengthFilter.UNDER_200,
            favoritesOnly = true
        )
        results.add(
            measure(
                name = "Library filtering",
                payload = "1,000 books",
                warmup = 10,
                iterations = 100,
                throughputLabel = { ms ->
                    String.format(Locale.ROOT, "%.0f books/ms", 1_000.0 / ms.coerceAtLeast(0.001))
                }
            ) {
                val matched = library.count { complexFilter.matches(it) }
                assertTrue(matched > 0)
            }
        )

        // 5. Gutendex JSON catalog parse (32 books)
        val gutendexJson = buildGutendexJson(32)
        results.add(
            measure(
                name = "Gutendex JSON parse",
                payload = "32 books",
                warmup = 5,
                iterations = 40,
                throughputLabel = { ms ->
                    String.format(Locale.ROOT, "%.1f books/ms", 32.0 / ms.coerceAtLeast(0.001))
                }
            ) {
                val page = GutendexClient.parseSearchResponse(gutendexJson)
                assertTrue(page.books.size == 32)
            }
        )

        // 6. Gutenberg OPDS XML fallback parse (25 entries)
        val opdsXml = buildOpdsXml(25)
        results.add(
            measure(
                name = "OPDS XML parse",
                payload = "25 entries",
                warmup = 5,
                iterations = 30,
                throughputLabel = { ms ->
                    String.format(Locale.ROOT, "%.1f entries/ms", 25.0 / ms.coerceAtLeast(0.001))
                }
            ) {
                val page = GutendexClient.parseOpdsResponse(opdsXml)
                assertTrue(page.books.size == 25)
            }
        )

        // 7. Comic EPUB fixed-layout analysis (24 pages)
        val comicEpub = File.createTempFile("bench_comic_", ".epub")
        val docxFile = File.createTempFile("bench_doc_", ".docx")
        try {
            val opfXml = writeBenchComicEpub(comicEpub, 24)
            ZipFile(comicEpub).use { zip ->
                results.add(
                    measure(
                        name = "Comic EPUB analyze",
                        payload = "24 pages",
                        warmup = 5,
                        iterations = 30,
                        throughputLabel = { ms ->
                            String.format(Locale.ROOT, "%.1f pages/ms", 24.0 / ms.coerceAtLeast(0.001))
                        }
                    ) {
                        val analysis = EpubComicSupport.analyzeComicPages(zip, opfXml, "OEBPS", 0)
                        assertTrue(analysis.isComic && analysis.pageEntries.size == 24)
                    }
                )
            }

            // 8. DOCX XML parse (100 paragraphs)
            writeBenchDocx(docxFile, 100)
            results.add(
                measure(
                    name = "DOCX XML parse",
                    payload = "100 paras",
                    warmup = 5,
                    iterations = 30,
                    throughputLabel = { ms ->
                        String.format(Locale.ROOT, "%.1f paras/ms", 100.0 / ms.coerceAtLeast(0.001))
                    }
                ) {
                    val parsed = OfficeDocParser.parseDocx(docxFile, "Benchmark")
                    assertTrue(parsed.content.chapters.isNotEmpty())
                }
            )
        } finally {
            comicEpub.delete()
            docxFile.delete()
        }

        println("=== FLOWREADER BENCHMARK RESULTS ===")
        println(
            String.format(
                Locale.ROOT,
                "%-22s | %-12s | %7s | %7s | %7s | %s",
                "Operation", "Payload", "Avg ms", "Min ms", "Max ms", "Throughput"
            )
        )
        println("-".repeat(80))
        results.forEach { r ->
            println(
                String.format(
                    Locale.ROOT,
                    "%-22s | %-12s | %7.3f | %7.3f | %7.3f | %s",
                    r.name, r.payload, r.avgMs, r.minMs, r.maxMs, r.throughput
                )
            )
        }
        println("=== END BENCHMARK RESULTS ===")
    }

    private fun buildCompressedPalmDocPayload(repeatCount: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val seed = "The lighthouse beam swept over calm slate waters."
        val seedBytes = seed.toByteArray(Charsets.US_ASCII)
        // Literal chunk (length 0x01..0x7F)
        out.write(seedBytes.size)
        out.write(seedBytes)
        // Repeated back-reference copies using PalmDOC LZ77 token (distance=48, length=10)
        // Wait: encode 0x8000 | (distance << 3) | (length - 3)
        val dist = seedBytes.size.coerceAtMost(2047)
        val len = 10
        val token = 0x8000 or (dist shl 3) or (len - 3)
        repeat(repeatCount) {
            out.write((token ushr 8) and 0xFF)
            out.write(token and 0xFF)
            // Plus space-encoded pair for realistic mixed stream
            out.write('a'.code or 0x80)
            out.write('b'.code or 0x80)
            out.write('c'.code or 0x80)
            out.write(4)
            out.write("test".toByteArray(Charsets.US_ASCII))
            out.write(0x80 or ' '.code.coerceAtMost(0x7F))
            out.write((token ushr 8) and 0xFF)
            out.write(token and 0xFF)
            // Ensure distance stays valid; use short literal + back-ref of dist 48
            out.write(0x04)
            out.write("tide".toByteArray(Charsets.US_ASCII))
        }
        return out.toByteArray()
    }

    private fun buildGutendexJson(count: Int): String {
        val entries = (1..count).joinToString(",") { i ->
            """
            {
              "id": $i,
              "title": "Public Domain Title $i",
              "authors": [{"name": "Author$i, Classic"}],
              "languages": ["en"],
              "download_count": ${5000 - i * 10},
              "subjects": ["Fiction", "Adventure"],
              "formats": {
                "application/epub+zip": "https://www.gutenberg.org/ebooks/$i.epub3.images",
                "text/plain; charset=utf-8": "https://www.gutenberg.org/files/$i/$i-0.txt",
                "image/jpeg": "https://www.gutenberg.org/cache/epub/$i/pg$i.cover.medium.jpg"
              }
            }
            """.trimIndent()
        }
        return """{"count":$count,"next":"https://gutendex.com/books/?page=2","results":[$entries]}"""
    }

    private fun buildOpdsXml(count: Int): String {
        val entries = (1..count).joinToString("\n") { i ->
            """
            <entry>
              <id>https://www.gutenberg.org/ebooks/$i</id>
              <title>OPDS   Catalog   Title   $i</title>
              <author><name>Writer$i, Jane</name></author>
              <content type="text">${1200 + i} downloads</content>
              <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="https://www.gutenberg.org/ebooks/$i.epub3.images"/>
              <link rel="http://opds-spec.org/image/thumbnail" type="image/jpeg" href="https://www.gutenberg.org/cache/epub/$i/pg$i.cover.medium.jpg"/>
            </entry>
            """.trimIndent()
        }
        return """<?xml version="1.0" encoding="utf-8"?><feed xmlns="http://www.w3.org/2005/Atom"><link rel="next" href="https://www.gutenberg.org/ebooks/search.opds/?start_index=26"/>$entries</feed>"""
    }

    private fun writeBenchComicEpub(target: File, pages: Int): String {
        val manifest = (1..pages).joinToString("\n") { i ->
            """
            <item id="p$i" href="pages/page_$i.xhtml" media-type="application/xhtml+xml"/>
            <item id="img$i" href="images/page_$i.png" media-type="image/png"/>
            """.trimIndent()
        }
        val spine = (1..pages).joinToString("\n") { i -> """<itemref idref="p$i"/>""" }
        val opf = """
            <?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <dc:title>Bench Comic</dc:title>
                <meta property="rendition:layout">pre-paginated</meta>
              </metadata>
              <manifest>$manifest</manifest>
              <spine page-progression-direction="rtl">$spine</spine>
            </package>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(target)).use { zos ->
            zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zos.write(opf.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            for (i in 1..pages) {
                zos.putNextEntry(ZipEntry("OEBPS/pages/page_$i.xhtml"))
                zos.write("""<html><body><img src="../images/page_$i.png"/></body></html>""".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("OEBPS/images/page_$i.png"))
                zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
                zos.closeEntry()
            }
        }
        return opf
    }

    private fun writeBenchDocx(target: File, paragraphs: Int) {
        val body = (1..paragraphs).joinToString("") { i ->
            val style = if (i % 20 == 1) """<w:pPr><w:pStyle w:val="Heading1"/></w:pPr>""" else ""
            """<w:p>$style<w:r><w:t>Paragraph $i with clean prose for FlowReader benchmarking.</w:t></w:r></w:p>"""
        }
        val docXml = """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body</w:body></w:document>"""
        val coreXml = """<?xml version="1.0" encoding="UTF-8"?><cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Bench DOCX</dc:title><dc:creator>Benchmark Author</dc:creator></cp:coreProperties>"""
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("docProps/core.xml"))
            zos.write(coreXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }
}
