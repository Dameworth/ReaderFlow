package com.example.data.format

import com.example.data.format.FormatIoUtils.WHITESPACE_REGEX
import com.example.data.format.FormatIoUtils.estimateTextPages
import com.example.data.format.FormatIoUtils.readBytesBounded
import com.example.model.BookChapter
import com.example.model.ParsedBookContent
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset

/**
 * Lightweight, zero-dependency pure-Kotlin parser for PalmDB-backed e-book formats:
 * MOBI, PRC, AZW, AZW3 / KF8, and PDB (PalmDOC).
 *
 * Supports uncompressed text, PalmDOC LZ77 decompression, UTF-8 & Windows-1252 decoding,
 * MOBI/EXTH metadata & cover extraction, DRM/HUFF-CDIC detection, combo MOBI6/KF8 headers,
 * and embedded image-record extraction for fixed-layout/comic MOBI & AZW3 files.
 */
object MobiParser {

    private const val COMPRESSION_NONE = 1
    private const val COMPRESSION_PALMDOC = 2
    private const val COMPRESSION_HUFF_CDIC = 17480

    private const val MAX_DECOMPRESSED_BYTES = 48 * 1024 * 1024
    private const val MAX_COMIC_IMAGES = 1_500

    private val pageBreakRegex = Regex("""<mbp:pagebreak\s*/?>""", RegexOption.IGNORE_CASE)
    private val chapterHeadingRegex = Regex("""<h[1-3][^>]*>(.*?)</h[1-3]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val htmlParaRegex = Regex("""<(p|div|blockquote|li)[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val blankLineSplitRegex = Regex("""\r?\n\s*\r?\n""")

    data class MobiInspection(
        val title: String?,
        val author: String?,
        val description: String?,
        val coverPath: String?,
        val totalPages: Int,
        val isComic: Boolean = false,
        val warningMessage: String? = null
    )

    private data class RecordSlice(val start: Int, val end: Int) {
        val length: Int get() = (end - start).coerceAtLeast(0)
    }

    private data class ParsedHeader(
        val compression: Int,
        val textLength: Int,
        val textRecordCount: Int,
        val encryptionType: Int,
        val textEncoding: Charset,
        val fullName: String?,
        val firstImageIndex: Int,
        val extraDataFlags: Int,
        val author: String?,
        val description: String?,
        val updatedTitle: String?,
        val coverOffset: Int?,
        val kf8BoundaryRecord: Int?
    )

    fun inspect(
        file: File,
        bookKey: String,
        coversDir: File,
        comicsCacheDir: File
    ): MobiInspection {
        val bytes = file.readBytesBounded(MAX_DECOMPRESSED_BYTES)
            ?: return MobiInspection(null, null, null, null, 1, warningMessage = "File is too large to inspect safely.")
        val parsed = parseInternal(bytes, bookKey, coversDir, comicsCacheDir, extractAssets = true)
        return MobiInspection(
            title = parsed.title,
            author = parsed.author,
            description = parsed.description,
            coverPath = parsed.coverPath,
            totalPages = parsed.content.totalPages.coerceAtLeast(1),
            isComic = parsed.content.isFixedLayoutComic,
            warningMessage = parsed.content.warningMessage
        )
    }

    fun parseContent(
        file: File,
        bookKey: String,
        comicsCacheDir: File
    ): ParsedBookContent {
        val bytes = file.readBytesBounded(MAX_DECOMPRESSED_BYTES)
            ?: return ParsedBookContent(
                chapters = listOf(BookChapter(0, "File too large", listOf("This file exceeds the safe in-memory reading limit."))),
                totalPages = 1,
                warningMessage = "File is too large to open safely."
            )
        return parseInternal(bytes, bookKey, coversDir = null, comicsCacheDir = comicsCacheDir, extractAssets = true).content
    }

    private data class InternalResult(
        val title: String?,
        val author: String?,
        val description: String?,
        val coverPath: String?,
        val content: ParsedBookContent
    )

    private fun parseInternal(
        data: ByteArray,
        bookKey: String,
        coversDir: File?,
        comicsCacheDir: File?,
        extractAssets: Boolean
    ): InternalResult {
        if (data.size < 78) {
            return errorResult("This file is too short to be a valid MOBI/AZW/PDB book.")
        }

        val pdbTitle = readCString(data, 0, 32).replace('_', ' ').trim().takeIf { it.isNotBlank() }
        val numRecords = readUInt16(data, 76)
        val tableEnd = 78 + numRecords * 8
        if (numRecords <= 0 || tableEnd > data.size) {
            return errorResult("Corrupt PalmDB record table.")
        }

        val records = ArrayList<RecordSlice>(numRecords)
        for (i in 0 until numRecords) {
            val offset = readUInt32(data, 78 + i * 8).toInt()
            if (offset < 0 || offset > data.size) {
                return errorResult("Invalid record offset inside PalmDB header.")
            }
            val nextOffset = if (i + 1 < numRecords) {
                readUInt32(data, 78 + (i + 1) * 8).toInt().coerceIn(offset, data.size)
            } else {
                data.size
            }
            records.add(RecordSlice(offset, nextOffset))
        }

        val primaryHeader = parseRecord0Header(data, records[0])
            ?: return errorResult("Unsupported or damaged MOBI/PalmDOC header.")

        if (primaryHeader.encryptionType != 0) {
            val title = primaryHeader.updatedTitle ?: primaryHeader.fullName ?: pdbTitle
            return InternalResult(
                title = title,
                author = primaryHeader.author,
                description = primaryHeader.description,
                coverPath = extractCover(data, records, primaryHeader, bookKey, coversDir),
                content = ParsedBookContent(
                    chapters = listOf(
                        BookChapter(
                            index = 0,
                            title = "DRM-protected book",
                            paragraphs = listOf(
                                "This file is encrypted with Kindle/Mobipocket DRM and cannot be read directly offline.",
                                "Only DRM-free MOBI, AZW, AZW3, and PDB files are supported."
                            )
                        )
                    ),
                    totalPages = 1,
                    warningMessage = "DRM-protected file cannot be opened."
                )
            )
        }

        // For combo MOBI6/KF8 (AZW3) files, prefer KF8 text section when available and unencrypted.
        val kf8StartIdx = primaryHeader.kf8BoundaryRecord
            ?.takeIf { it in 1 until records.size }
        val activeBaseIdx = if (kf8StartIdx != null) {
            val kf8Hdr = parseRecord0Header(data, records[kf8StartIdx])
            if (kf8Hdr != null && kf8Hdr.encryptionType == 0 && kf8Hdr.compression != COMPRESSION_HUFF_CDIC) {
                kf8StartIdx
            } else 0
        } else 0
        val activeHeader = if (activeBaseIdx > 0) {
            parseRecord0Header(data, records[activeBaseIdx]) ?: primaryHeader
        } else primaryHeader

        val title = primaryHeader.updatedTitle
            ?: activeHeader.updatedTitle
            ?: primaryHeader.fullName
            ?: activeHeader.fullName
            ?: pdbTitle
        val author = primaryHeader.author ?: activeHeader.author
        val description = primaryHeader.description ?: activeHeader.description

        val coverPath = if (extractAssets) {
            extractCover(data, records, primaryHeader, bookKey, coversDir)
                ?: if (activeHeader !== primaryHeader) extractCover(data, records, activeHeader, bookKey, coversDir) else null
        } else null

        if (activeHeader.compression == COMPRESSION_HUFF_CDIC) {
            return InternalResult(
                title = title,
                author = author,
                description = description,
                coverPath = coverPath,
                content = ParsedBookContent(
                    chapters = listOf(
                        BookChapter(
                            index = 0,
                            title = "Unsupported compression",
                            paragraphs = listOf(
                                "This book uses legacy HUFF/CDIC compression, which FlowReader does not decode yet.",
                                "Convert the book to EPUB or standard PalmDOC MOBI/AZW3 to read it offline."
                            )
                        )
                    ),
                    totalPages = 1,
                    warningMessage = "HUFF/CDIC compression is not supported."
                )
            )
        }

        if (activeHeader.compression != COMPRESSION_NONE && activeHeader.compression != COMPRESSION_PALMDOC) {
            return InternalResult(
                title = title,
                author = author,
                description = description,
                coverPath = coverPath,
                content = ParsedBookContent(
                    chapters = listOf(
                        BookChapter(
                            index = 0,
                            title = "Unsupported compression",
                            paragraphs = listOf("This PalmDB file uses compression code ${activeHeader.compression}, which is not supported.")
                        )
                    ),
                    totalPages = 1,
                    warningMessage = "Unsupported PalmDB compression (${activeHeader.compression})."
                )
            )
        }

        val textOut = ByteArrayOutputStream()
        val firstTextIdx = activeBaseIdx + 1
        val lastTextIdxExclusive = (firstTextIdx + activeHeader.textRecordCount).coerceAtMost(records.size)
        for (i in firstTextIdx until lastTextIdxExclusive) {
            val slice = records[i]
            val trimmedEnd = stripTrailingExtraBytes(data, slice.start, slice.end, activeHeader.extraDataFlags)
            if (trimmedEnd <= slice.start) continue
            val chunkLen = trimmedEnd - slice.start
            if (activeHeader.compression == COMPRESSION_NONE) {
                if (textOut.size() + chunkLen > MAX_DECOMPRESSED_BYTES) break
                textOut.write(data, slice.start, chunkLen)
            } else {
                val remainingBudget = MAX_DECOMPRESSED_BYTES - textOut.size()
                if (remainingBudget <= 0) break
                decompressPalmDoc(data, slice.start, trimmedEnd, textOut, remainingBudget)
            }
        }

        val rawText = String(textOut.toByteArray(), activeHeader.textEncoding)
        val chapters = splitMobiHtmlIntoChapters(rawText, title ?: "Chapter 1")
        val totalWords = chapters.sumOf { ch -> ch.paragraphs.sumOf { FormatParser.countWords(it) } }

        // Detect image-heavy comic MOBI / AZW3 files (e.g., KCC exports)
        val imageStartIdx = listOf(primaryHeader.firstImageIndex, activeHeader.firstImageIndex)
            .filter { it in 1 until records.size }
            .minOrNull()
        val comicImages = if (imageStartIdx != null && totalWords < 120) {
            collectImageRecordIndices(data, records, imageStartIdx)
        } else emptyList()

        if (comicImages.size >= 2 && comicsCacheDir != null) {
            val pagePaths = extractComicRecords(data, records, comicImages, comicsCacheDir, bookKey)
            if (pagePaths.size >= 2) {
                return InternalResult(
                    title = title,
                    author = author,
                    description = description ?: "${pagePaths.size} comic pages extracted from ${title ?: "archive"}.",
                    coverPath = coverPath ?: pagePaths.firstOrNull(),
                    content = ParsedBookContent(
                        imagePages = pagePaths,
                        totalPages = pagePaths.size,
                        isFixedLayoutComic = true
                    )
                )
            }
        }

        val finalChapters = chapters.ifEmpty {
            listOf(BookChapter(0, title ?: "Book", listOf("No readable text was found in this file.")))
        }
        return InternalResult(
            title = title,
            author = author,
            description = description,
            coverPath = coverPath,
            content = ParsedBookContent(
                chapters = finalChapters,
                totalPages = estimateTextPages(finalChapters)
            )
        )
    }

    private fun parseRecord0Header(data: ByteArray, slice: RecordSlice): ParsedHeader? {
        val base = slice.start
        val len = slice.length
        if (len < 16) return null

        val compression = readUInt16(data, base)
        val textLength = readUInt32(data, base + 4).toInt().coerceAtLeast(0)
        val recordCount = readUInt16(data, base + 8)
        val encryptionType = readUInt16(data, base + 12)

        var textEncoding = Charset.forName("windows-1252")
        var fullName: String? = null
        var firstImageIndex = -1
        var extraDataFlags = 0
        var author: String? = null
        var description: String? = null
        var updatedTitle: String? = null
        var coverOffset: Int? = null
        var kf8Boundary: Int? = null

        val hasMobiMagic = len >= 24 &&
            data[base + 16] == 'M'.code.toByte() &&
            data[base + 17] == 'O'.code.toByte() &&
            data[base + 18] == 'B'.code.toByte() &&
            data[base + 19] == 'I'.code.toByte()

        if (hasMobiMagic) {
            val mobiHeaderLen = readUInt32(data, base + 20).toInt().coerceAtLeast(0)
            if (len >= 32) {
                val encodingCode = readUInt32(data, base + 28).toInt()
                if (encodingCode == 65001) {
                    textEncoding = Charsets.UTF_8
                }
            }
            if (len >= 92) {
                val fullNameOffset = readUInt32(data, base + 84).toInt()
                val fullNameLen = readUInt32(data, base + 88).toInt()
                if (fullNameOffset in 0..len && fullNameLen in 1..(len - fullNameOffset)) {
                    fullName = String(data, base + fullNameOffset, fullNameLen, textEncoding)
                        .let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = false) }
                        .takeIf { it.isNotBlank() }
                }
            }
            if (len >= 112) {
                val idx = readUInt32(data, base + 108).toInt()
                if (idx > 0) firstImageIndex = idx
            }
            if (mobiHeaderLen >= 228 && len >= 244) {
                extraDataFlags = readUInt16(data, base + 242)
            }
            val exthFlags = if (len >= 132) readUInt32(data, base + 128).toInt() else 0
            val exthPos = base + 16 + mobiHeaderLen
            if ((exthFlags and 0x40) != 0 && exthPos + 12 <= slice.end &&
                data[exthPos] == 'E'.code.toByte() &&
                data[exthPos + 1] == 'X'.code.toByte() &&
                data[exthPos + 2] == 'T'.code.toByte() &&
                data[exthPos + 3] == 'H'.code.toByte()
            ) {
                val exthCount = readUInt32(data, exthPos + 8).toInt().coerceIn(0, 512)
                val authors = mutableListOf<String>()
                var cursor = exthPos + 12
                for (i in 0 until exthCount) {
                    if (cursor + 8 > slice.end) break
                    val recType = readUInt32(data, cursor).toInt()
                    val recLen = readUInt32(data, cursor + 4).toInt()
                    if (recLen < 8 || cursor + recLen > slice.end) break
                    val valStart = cursor + 8
                    val valLen = recLen - 8
                    when (recType) {
                        100 -> String(data, valStart, valLen, textEncoding)
                            .let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = false) }
                            .takeIf { it.isNotBlank() }
                            ?.let { authors.add(it) }
                        103 -> description = String(data, valStart, valLen, textEncoding)
                            .let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = true) }
                            .takeIf { it.isNotBlank() }
                        121 -> if (valLen >= 4) {
                            val boundary = readUInt32(data, valStart).toInt()
                            if (boundary > 0 && boundary != -1) kf8Boundary = boundary
                        }
                        201 -> if (valLen >= 4) {
                            val cov = readUInt32(data, valStart).toInt()
                            if (cov >= 0) coverOffset = cov
                        }
                        503 -> updatedTitle = String(data, valStart, valLen, textEncoding)
                            .let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = false) }
                            .takeIf { it.isNotBlank() }
                    }
                    cursor += recLen
                }
                if (authors.isNotEmpty()) author = authors.distinct().joinToString(", ")
            }
        }

        return ParsedHeader(
            compression = compression,
            textLength = textLength,
            textRecordCount = recordCount,
            encryptionType = encryptionType,
            textEncoding = textEncoding,
            fullName = fullName,
            firstImageIndex = firstImageIndex,
            extraDataFlags = extraDataFlags,
            author = author,
            description = description,
            updatedTitle = updatedTitle,
            coverOffset = coverOffset,
            kf8BoundaryRecord = kf8Boundary
        )
    }

    /** Public for deterministic JVM unit testing of the PalmDOC LZ77 decoder. */
    fun decompressPalmDoc(
        data: ByteArray,
        start: Int,
        end: Int,
        out: ByteArrayOutputStream,
        maxOutputBytes: Int = MAX_DECOMPRESSED_BYTES
    ) {
        if (maxOutputBytes <= 0 || start >= end) return
        var buf = ByteArray(minOf(maxOutputBytes, maxOf(256, (end - start) * 2)))
        var outLen = 0

        fun ensureCapacity(extra: Int) {
            val needed = outLen + extra
            if (needed <= buf.size) return
            var newSize = buf.size
            while (newSize < needed) {
                newSize = minOf(maxOutputBytes, maxOf(newSize * 2, needed))
                if (newSize == maxOutputBytes) break
            }
            if (newSize > buf.size) {
                buf = buf.copyOf(newSize)
            }
        }

        var pos = start
        while (pos < end && outLen < maxOutputBytes) {
            val b = data[pos++].toInt() and 0xFF
            when (b) {
                0x00, in 0x09..0x7F -> {
                    ensureCapacity(1)
                    if (outLen < buf.size) buf[outLen++] = b.toByte()
                }
                in 0x01..0x08 -> {
                    val count = minOf(b, end - pos, maxOutputBytes - outLen)
                    if (count > 0) {
                        ensureCapacity(count)
                        System.arraycopy(data, pos, buf, outLen, count)
                        pos += count
                        outLen += count
                    }
                }
                in 0x80..0xBF -> {
                    if (pos >= end) break
                    val next = data[pos++].toInt() and 0xFF
                    val pair = ((b shl 8) or next) and 0x3FFF
                    val distance = pair shr 3
                    val length = minOf((pair and 0x07) + 3, maxOutputBytes - outLen)
                    if (distance in 1..outLen && length > 0) {
                        ensureCapacity(length)
                        for (k in 0 until length) {
                            buf[outLen] = buf[outLen - distance]
                            outLen++
                        }
                    }
                }
                in 0xC0..0xFF -> {
                    ensureCapacity(2)
                    if (outLen < buf.size) buf[outLen++] = ' '.code.toByte()
                    if (outLen < buf.size) buf[outLen++] = (b xor 0x80).toByte()
                }
            }
        }
        if (outLen > 0) {
            out.write(buf, 0, outLen)
        }
    }

    private fun stripTrailingExtraBytes(data: ByteArray, start: Int, end: Int, flags: Int): Int {
        if (flags == 0 || end <= start) return end
        var curEnd = end
        // Higher flag bits (bits 1..15) denote variable-length backwards-encoded trailing entries
        var bit = flags ushr 1
        var mask = 1
        while (bit != 0) {
            if ((bit and 1) != 0) {
                var size = 0
                var shift = 0
                var idx = curEnd - 1
                while (idx >= start && shift < 28) {
                    val v = data[idx].toInt() and 0xFF
                    size = size or ((v and 0x7F) shl shift)
                    shift += 7
                    idx--
                    if ((v and 0x80) != 0) break
                }
                if (size > 0 && size <= curEnd - start) {
                    curEnd -= size
                }
            }
            bit = bit ushr 1
            mask = mask shl 1
            if (mask == 0) break
        }
        // Bit 0 denotes multibyte character overlap bytes at the very end
        if ((flags and 1) != 0 && curEnd > start) {
            val overlap = (data[curEnd - 1].toInt() and 0x03) + 1
            if (overlap in 1..(curEnd - start)) {
                curEnd -= overlap
            }
        }
        return curEnd
    }

    private fun extractCover(
        data: ByteArray,
        records: List<RecordSlice>,
        header: ParsedHeader,
        bookKey: String,
        coversDir: File?
    ): String? {
        if (coversDir == null || header.firstImageIndex <= 0) return null
        val candidateIdx = header.coverOffset?.let { header.firstImageIndex + it } ?: header.firstImageIndex
        val indices = listOf(candidateIdx, header.firstImageIndex).distinct()
        for (idx in indices) {
            if (idx !in records.indices) continue
            val slice = records[idx]
            val ext = detectImageExtension(data, slice.start, slice.end) ?: continue
            val outFile = File(coversDir, "${bookKey}_cover.$ext")
            return try {
                FileOutputStream(outFile).use { it.write(data, slice.start, slice.length) }
                if (outFile.length() > 0L) outFile.absolutePath else {
                    outFile.delete(); null
                }
            } catch (_: Throwable) {
                outFile.delete(); null
            }
        }
        return null
    }

    private fun collectImageRecordIndices(
        data: ByteArray,
        records: List<RecordSlice>,
        firstImageIndex: Int
    ): List<Int> {
        val result = mutableListOf<Int>()
        for (i in firstImageIndex until records.size) {
            if (result.size >= MAX_COMIC_IMAGES) break
            val s = records[i]
            if (s.length > 256 && detectImageExtension(data, s.start, s.end) != null) {
                result.add(i)
            }
        }
        return result
    }

    private fun extractComicRecords(
        data: ByteArray,
        records: List<RecordSlice>,
        imageIndices: List<Int>,
        comicsCacheDir: File,
        bookKey: String
    ): List<String> {
        val targetDir = File(comicsCacheDir, bookKey).apply { mkdirs() }
        val existing = targetDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && it.name.startsWith("page_") }
            ?.sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.name })
            ?.map { it.absolutePath }
            .orEmpty()
        if (existing.isNotEmpty() && existing.size == imageIndices.size) return existing
        if (existing.isNotEmpty()) targetDir.listFiles()?.forEach { it.delete() }

        val paths = mutableListOf<String>()
        imageIndices.forEachIndexed { idx, recIdx ->
            val slice = records[recIdx]
            val ext = detectImageExtension(data, slice.start, slice.end) ?: "jpg"
            val outFile = File(targetDir, "page_${idx.toString().padStart(4, '0')}.$ext")
            try {
                FileOutputStream(outFile).use { it.write(data, slice.start, slice.length) }
                if (outFile.length() > 0L) paths.add(outFile.absolutePath) else outFile.delete()
            } catch (_: Throwable) {
                outFile.delete()
            }
        }
        return paths
    }

    private fun detectImageExtension(data: ByteArray, start: Int, end: Int): String? {
        val len = end - start
        if (len < 12) return null
        val b0 = data[start].toInt() and 0xFF
        val b1 = data[start + 1].toInt() and 0xFF
        val b2 = data[start + 2].toInt() and 0xFF
        val b3 = data[start + 3].toInt() and 0xFF
        return when {
            b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF -> "jpg"
            b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> "png"
            b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38 -> "gif"
            b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                data[start + 8] == 'W'.code.toByte() &&
                data[start + 9] == 'E'.code.toByte() &&
                data[start + 10] == 'B'.code.toByte() &&
                data[start + 11] == 'P'.code.toByte() -> "webp"
            else -> null
        }
    }

    private fun splitMobiHtmlIntoChapters(raw: String, fallbackTitle: String): List<BookChapter> {
        val sections = if (pageBreakRegex.containsMatchIn(raw)) {
            raw.split(pageBreakRegex)
        } else {
            listOf(raw)
        }
        val chapters = mutableListOf<BookChapter>()
        sections.forEach { section ->
            val trimmed = section.trim()
            if (trimmed.isEmpty()) return@forEach
            val heading = chapterHeadingRegex.find(trimmed)?.groupValues?.get(1)
                ?.let { FormatParser.formatRichTextToPlain(it, preserveParagraphs = false) }
                ?.takeIf { it.isNotBlank() && it.length < 100 }
                ?: if (chapters.isEmpty()) fallbackTitle else "Section ${chapters.size + 1}"

            val paraMatches = htmlParaRegex.findAll(trimmed)
                .map { FormatParser.formatRichTextToPlain(it.groupValues[2], preserveParagraphs = false) }
                .filter { it.length > 1 }
                .toList()
            val paras = if (paraMatches.isNotEmpty()) {
                paraMatches
            } else {
                FormatParser.formatRichTextToPlain(trimmed, preserveParagraphs = true)
                    .split(blankLineSplitRegex)
                    .map { it.replace(WHITESPACE_REGEX, " ").trim() }
                    .filter { it.length > 1 }
            }
            if (paras.isNotEmpty()) {
                chapters.add(BookChapter(chapters.size, heading, paras))
            }
        }
        return chapters
    }

    private fun errorResult(message: String) = InternalResult(
        title = null,
        author = null,
        description = null,
        coverPath = null,
        content = ParsedBookContent(
            chapters = listOf(BookChapter(0, "Unable to read file", listOf(message))),
            totalPages = 1,
            warningMessage = message
        )
    )

    private fun readUInt16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private fun readUInt32(data: ByteArray, offset: Int): Long =
        ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)

    private fun readCString(data: ByteArray, offset: Int, maxLen: Int): String {
        var end = offset
        val limit = (offset + maxLen).coerceAtMost(data.size)
        while (end < limit && data[end] != 0.toByte()) end++
        return String(data, offset, end - offset, Charsets.UTF_8)
    }
}
