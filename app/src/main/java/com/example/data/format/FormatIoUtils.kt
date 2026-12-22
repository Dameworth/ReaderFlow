package com.example.data.format

import com.example.model.BookChapter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Shared low-level ZIP, stream, image-extension, and page-estimate helpers reused across
 * [FormatParser], [EpubComicSupport], [MobiParser], and [OfficeDocParser].
 */
internal object FormatIoUtils {

    val ALLOWED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif")
    val WHITESPACE_REGEX = Regex("""\s+""")

    fun String.hasImageExtension(): Boolean =
        substringAfterLast('.', "").lowercase(Locale.ROOT) in ALLOWED_IMAGE_EXTENSIONS

    fun safeImageExtension(name: String): String {
        val ext = name.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
        return if (ext in ALLOWED_IMAGE_EXTENSIONS) ext else "jpg"
    }

    fun estimateTextPages(chapters: List<BookChapter>): Int {
        val totalWords = chapters.sumOf { ch -> ch.paragraphs.sumOf { FormatParser.countWords(it) } }
        return (totalWords / 220).coerceAtLeast(chapters.size).coerceAtLeast(1)
    }

    fun InputStream.readBytesBounded(maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    fun File.readBytesBounded(maxBytes: Int): ByteArray? {
        if (!exists() || length() <= 0L || length() > maxBytes.toLong()) return null
        return readBytes()
    }

    fun copyZipEntryToFile(
        zip: ZipFile,
        entry: ZipEntry,
        outFile: File,
        buffer: ByteArray,
        maxBytes: Long
    ): Boolean {
        return try {
            var written = 0L
            zip.getInputStream(entry).use { input ->
                FileOutputStream(outFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        written += read
                        if (written > maxBytes) {
                            throw IllegalStateException("Archive entry exceeds safe size limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (outFile.length() > 0L) true else {
                outFile.delete()
                false
            }
        } catch (_: Throwable) {
            outFile.delete()
            false
        }
    }

    fun resolveZipEntry(zip: ZipFile, baseDir: String, rawHref: String): ZipEntry? {
        val candidates = linkedSetOf<String>()
        val decoded = try {
            URLDecoder.decode(rawHref.replace("+", "%2B"), "UTF-8")
        } catch (_: Throwable) {
            rawHref
        }
        listOf(rawHref, decoded).forEach { href ->
            val clean = href.substringBefore('#').substringBefore('?')
            val combined = if (baseDir.isEmpty()) clean else "$baseDir/$clean"
            candidates.add(normalizeZipPath(combined))
            candidates.add(combined)
            candidates.add(normalizeZipPath(clean))
            candidates.add(clean)
        }
        for (candidate in candidates) {
            zip.getEntry(candidate)?.let { return it }
        }
        return null
    }

    private fun normalizeZipPath(path: String): String {
        val parts = ArrayDeque<String>()
        path.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return parts.joinToString("/")
    }
}
