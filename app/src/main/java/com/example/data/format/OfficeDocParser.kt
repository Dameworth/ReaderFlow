package com.example.data.format

import com.example.data.format.FormatIoUtils.WHITESPACE_REGEX
import com.example.data.format.FormatIoUtils.estimateTextPages
import com.example.data.format.FormatIoUtils.readBytesBounded
import com.example.model.BookChapter
import com.example.model.ParsedBookContent
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Lightweight, zero-dependency parser for DOCX (`word/document.xml`) and ODT (`content.xml`)
 * e-books and manuscripts using `ZipFile` and `XmlPullParserFactory`.
 */
object OfficeDocParser {

    private const val MAX_XML_BYTES = 24 * 1024 * 1024

    data class OfficeMeta(
        val title: String?,
        val author: String?,
        val description: String?,
        val content: ParsedBookContent
    )

    fun parseDocx(file: File, fallbackTitle: String): OfficeMeta {
        ZipFile(file).use { zip ->
            val coreXml = zip.getEntry("docProps/core.xml")?.let { readXmlBounded(zip, it) }
            val title = coreXml?.let { extractTagText(it, "title") }
            val author = coreXml?.let { extractTagText(it, "creator") }
            val desc = coreXml?.let { extractTagText(it, "description") }

            val docEntry = zip.getEntry("word/document.xml")
                ?: return OfficeMeta(
                    title, author, desc,
                    ParsedBookContent(
                        chapters = listOf(BookChapter(0, fallbackTitle, listOf("No readable document body found in this DOCX file."))),
                        totalPages = 1
                    )
                )
            val xml = readXmlBounded(zip, docEntry)
                ?: return OfficeMeta(
                    title, author, desc,
                    ParsedBookContent(
                        chapters = listOf(BookChapter(0, fallbackTitle, listOf("Document XML is too large to parse safely."))),
                        totalPages = 1
                    )
                )
            val chapters = extractDocxChapters(xml, title ?: fallbackTitle)
            return OfficeMeta(
                title = title,
                author = author,
                description = desc,
                content = ParsedBookContent(
                    chapters = chapters,
                    totalPages = estimateTextPages(chapters)
                )
            )
        }
    }

    fun parseOdt(file: File, fallbackTitle: String): OfficeMeta {
        ZipFile(file).use { zip ->
            val metaXml = zip.getEntry("meta.xml")?.let { readXmlBounded(zip, it) }
            val title = metaXml?.let { extractTagText(it, "title") }
            val author = metaXml?.let { extractTagText(it, "creator") ?: extractTagText(it, "initial-creator") }
            val desc = metaXml?.let { extractTagText(it, "description") }

            val contentEntry = zip.getEntry("content.xml")
                ?: return OfficeMeta(
                    title, author, desc,
                    ParsedBookContent(
                        chapters = listOf(BookChapter(0, fallbackTitle, listOf("No readable document body found in this ODT file."))),
                        totalPages = 1
                    )
                )
            val xml = readXmlBounded(zip, contentEntry)
                ?: return OfficeMeta(
                    title, author, desc,
                    ParsedBookContent(
                        chapters = listOf(BookChapter(0, fallbackTitle, listOf("Document XML is too large to parse safely."))),
                        totalPages = 1
                    )
                )
            val chapters = extractOdtChapters(xml, title ?: fallbackTitle)
            return OfficeMeta(
                title = title,
                author = author,
                description = desc,
                content = ParsedBookContent(
                    chapters = chapters,
                    totalPages = estimateTextPages(chapters)
                )
            )
        }
    }

    private fun extractDocxChapters(xml: String, fallbackTitle: String): List<BookChapter> {
        val parser = newPullParser(xml)
        val chapters = mutableListOf<BookChapter>()
        var currentTitle = fallbackTitle
        val currentParagraphs = mutableListOf<String>()
        var inParagraph = false
        var isHeadingParagraph = false
        var inText = false
        var paraBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name.substringAfter(':')
                    when (local) {
                        "p" -> {
                            inParagraph = true
                            isHeadingParagraph = false
                            paraBuf = StringBuilder()
                        }
                        "pStyle" -> if (inParagraph) {
                            val styleVal = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                                ?: ""
                            if (styleVal.startsWith("Heading1", true) ||
                                styleVal.startsWith("Heading2", true) ||
                                styleVal.equals("Title", true)
                            ) {
                                isHeadingParagraph = true
                            }
                        }
                        "t" -> if (inParagraph) inText = true
                        "br", "cr" -> if (inParagraph) paraBuf.append(' ')
                        "tab" -> if (inParagraph) paraBuf.append(' ')
                    }
                }
                XmlPullParser.TEXT -> if (inText) paraBuf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    val local = parser.name.substringAfter(':')
                    when (local) {
                        "t" -> inText = false
                        "p" -> {
                            val line = paraBuf.toString().replace(WHITESPACE_REGEX, " ").trim()
                            if (line.isNotEmpty()) {
                                if (isHeadingParagraph && line.length < 100) {
                                    if (currentParagraphs.isNotEmpty()) {
                                        chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
                                        currentParagraphs.clear()
                                    }
                                    currentTitle = line
                                } else {
                                    currentParagraphs.add(line)
                                }
                            }
                            inParagraph = false
                            isHeadingParagraph = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        if (currentParagraphs.isNotEmpty()) {
            chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
        }
        return chapters.ifEmpty {
            listOf(BookChapter(0, fallbackTitle, listOf("This DOCX document is empty.")))
        }
    }

    private fun extractOdtChapters(xml: String, fallbackTitle: String): List<BookChapter> {
        val parser = newPullParser(xml)
        val chapters = mutableListOf<BookChapter>()
        var currentTitle = fallbackTitle
        val currentParagraphs = mutableListOf<String>()
        var inBlock = false
        var isHeading = false
        var buf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name.substringAfter(':')
                    when (local) {
                        "h" -> {
                            val level = (parser.getAttributeValue(null, "text:outline-level")
                                ?: parser.getAttributeValue(null, "outline-level"))?.toIntOrNull() ?: 1
                            inBlock = true
                            isHeading = level <= 2
                            buf = StringBuilder()
                        }
                        "p" -> if (!inBlock) {
                            inBlock = true
                            isHeading = false
                            buf = StringBuilder()
                        }
                        "s" -> if (inBlock) buf.append(' ')
                        "tab" -> if (inBlock) buf.append(' ')
                        "line-break" -> if (inBlock) buf.append(' ')
                    }
                }
                XmlPullParser.TEXT -> if (inBlock) buf.append(parser.text)
                XmlPullParser.END_TAG -> {
                    val local = parser.name.substringAfter(':')
                    if ((local == "h" || local == "p") && inBlock) {
                        val line = buf.toString().replace(WHITESPACE_REGEX, " ").trim()
                        if (line.isNotEmpty()) {
                            if (isHeading && line.length < 100) {
                                if (currentParagraphs.isNotEmpty()) {
                                    chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
                                    currentParagraphs.clear()
                                }
                                currentTitle = line
                            } else {
                                currentParagraphs.add(line)
                            }
                        }
                        inBlock = false
                        isHeading = false
                    }
                }
            }
            event = parser.next()
        }
        if (currentParagraphs.isNotEmpty()) {
            chapters.add(BookChapter(chapters.size, currentTitle, currentParagraphs.toList()))
        }
        return chapters.ifEmpty {
            listOf(BookChapter(0, fallbackTitle, listOf("This ODT document is empty.")))
        }
    }

    private fun extractTagText(xml: String, localTag: String): String? {
        return try {
            val regex = Regex("""<(?:[a-zA-Z0-9]+:)?$localTag\b[^>]*>(.*?)</(?:[a-zA-Z0-9]+:)?$localTag>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            regex.find(xml)?.groupValues?.get(1)
                ?.let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = false) }
                ?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun newPullParser(xml: String): XmlPullParser =
        XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser().apply {
            setInput(StringReader(xml))
        }

    private fun readXmlBounded(zip: ZipFile, entry: ZipEntry): String? {
        if (entry.size > MAX_XML_BYTES.toLong()) return null
        return zip.getInputStream(entry).use { input ->
            input.readBytesBounded(MAX_XML_BYTES)?.let { String(it, Charsets.UTF_8) }
        }
    }
}
