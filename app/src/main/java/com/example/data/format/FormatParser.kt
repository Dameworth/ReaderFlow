package com.example.data.format

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Xml
import com.example.model.BookChapter
import com.example.model.BookEntity
import com.example.model.BookFormat
import com.example.model.ParsedBookContent
import com.example.model.ReadingStatus
import com.example.model.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import com.example.data.format.FormatIoUtils.WHITESPACE_REGEX
import com.example.data.format.FormatIoUtils.copyZipEntryToFile
import com.example.data.format.FormatIoUtils.estimateTextPages
import com.example.data.format.FormatIoUtils.hasImageExtension
import com.example.data.format.FormatIoUtils.resolveZipEntry
import com.example.data.format.FormatIoUtils.safeImageExtension
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringReader
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

sealed class ImportResult {
    data class Success(val book: BookEntity) : ImportResult()
    data class Unsupported(val message: String) : ImportResult()
    data class Failure(val message: String) : ImportResult()
}

class FormatParser(private val context: Context) {

    private val libraryDir = File(context.applicationContext.filesDir, "library").apply { mkdirs() }
    private val coversDir = File(context.applicationContext.filesDir, "covers").apply { mkdirs() }
    private val comicsCacheDir = File(context.applicationContext.filesDir, "comics").apply { mkdirs() }

    fun computeBookKey(displayName: String, uri: Uri): String =
        buildBookKey(displayName, uri.toString())

    suspend fun importFromUri(
        uri: Uri,
        overrideDisplayName: String? = null,
        overrideFormat: BookFormat? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val displayName = overrideDisplayName?.takeIf { it.isNotBlank() }
                ?: resolveDisplayName(uri)
                ?: "imported_book"
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)

            if (ext == "kfx" || ext == "lit" || ext == "chm" || ext == "djvu" || ext == "djv") {
                return@withContext ImportResult.Unsupported(
                    ".${ext.uppercase(Locale.ROOT)} uses a proprietary format that isn't decoded on-device. Convert to EPUB, PDF, MOBI, or CBZ to read in FlowReader."
                )
            }

            var resolvedFormat = overrideFormat ?: BookFormat.fromFileName(displayName) ?: inferFormatFromMime(uri) ?: BookFormat.TXT
            val safeKey = buildBookKey(displayName, uri.toString())
            val initialDestExt = if (ext == "cbr" || ext == "rar" || ext == "cb7" || ext == "7z") "tmp" else resolvedFormat.name.lowercase(Locale.ROOT)
            var destFile = File(libraryDir, "$safeKey.$initialDestExt")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: return@withContext ImportResult.Failure("Could not open the selected file.")

            val fileSize = destFile.length()
            if (fileSize <= 0L) {
                destFile.delete()
                return@withContext ImportResult.Failure("Selected file is empty.")
            }

            if (ext == "cbr" || ext == "rar" || ext == "cb7" || ext == "7z") {
                if (isZipFile(destFile)) {
                    resolvedFormat = BookFormat.CBZ
                    val renamed = File(libraryDir, "$safeKey.cbz")
                    if (renamed.exists()) renamed.delete()
                    if (destFile.renameTo(renamed)) destFile = renamed
                } else {
                    destFile.delete()
                    val label = if (ext == "cbr" || ext == "rar") "CBR/RAR" else "CB7/7z"
                    return@withContext ImportResult.Unsupported(
                        "$label archives use a proprietary binary codec. Please convert to CBZ (ZIP), CBT (TAR), or comic EPUB to import natively offline."
                    )
                }
            }

            val cleanTitle = displayName
                .let { if (it.endsWith(".fb2.zip", ignoreCase = true)) it.dropLast(8) else it.substringBeforeLast('.') }
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Untitled Book" }

            importLocalFile(
                destFile = destFile,
                safeKey = safeKey,
                format = resolvedFormat,
                fallbackTitle = cleanTitle,
                fallbackAuthor = "Imported Author",
                fallbackDescription = "Imported ${resolvedFormat.label} edition stored offline on this device."
            )
        } catch (e: Exception) {
            ImportResult.Failure(e.localizedMessage ?: "Failed to import file.")
        }
    }

    suspend fun importLocalFile(
        destFile: File,
        safeKey: String,
        format: BookFormat,
        fallbackTitle: String,
        fallbackAuthor: String,
        fallbackDescription: String,
        fallbackCoverPath: String? = null
    ): ImportResult = withContext(Dispatchers.IO) {
        try {
            val fileSize = destFile.length()
            if (fileSize <= 0L) {
                destFile.delete()
                return@withContext ImportResult.Failure("Selected file is empty.")
            }

            var title = fallbackTitle
            var author = fallbackAuthor
            var description = fallbackDescription
            var coverPath: String? = fallbackCoverPath
            var totalPages = 1

            when (format) {
                BookFormat.EPUB -> {
                    val meta = inspectEpub(destFile, safeKey)
                    if (!meta.title.isNullOrBlank()) title = meta.title
                    if (!meta.author.isNullOrBlank()) author = meta.author
                    if (!meta.description.isNullOrBlank()) {
                        description = meta.description
                    } else if (meta.isComic) {
                        description = "${meta.totalPages} comic pages stored offline from EPUB archive."
                    }
                    if (!meta.coverPath.isNullOrBlank()) coverPath = meta.coverPath
                    totalPages = meta.totalPages.coerceAtLeast(1)
                }
                BookFormat.PDF -> {
                    val pdfMeta = inspectPdf(destFile, safeKey)
                    totalPages = pdfMeta.first.coerceAtLeast(1)
                    if (!pdfMeta.second.isNullOrBlank()) coverPath = pdfMeta.second
                }
                BookFormat.CBZ -> {
                    val pages = extractCbzImages(destFile, safeKey)
                    totalPages = pages.size.coerceAtLeast(1)
                    coverPath = pages.firstOrNull() ?: coverPath
                    author = "Comic Archive"
                    description = "$totalPages comic pages extracted for fast offline reading."
                }
                BookFormat.CBT -> {
                    val pages = extractCbtImages(destFile, safeKey)
                    totalPages = pages.size.coerceAtLeast(1)
                    coverPath = pages.firstOrNull() ?: coverPath
                    author = "Comic Archive"
                    description = "$totalPages comic pages extracted from TAR archive."
                }
                BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3, BookFormat.PDB -> {
                    val meta = MobiParser.inspect(destFile, safeKey, coversDir, comicsCacheDir)
                    if (!meta.title.isNullOrBlank()) title = meta.title
                    if (!meta.author.isNullOrBlank()) author = meta.author
                    if (!meta.description.isNullOrBlank()) {
                        description = meta.description
                    } else if (meta.isComic) {
                        description = "${meta.totalPages} comic pages extracted from ${format.label} file."
                    }
                    if (!meta.coverPath.isNullOrBlank()) coverPath = meta.coverPath
                    totalPages = meta.totalPages.coerceAtLeast(1)
                }
                BookFormat.FB2 -> {
                    val meta = inspectFb2(destFile, safeKey)
                    if (!meta.title.isNullOrBlank()) title = meta.title
                    if (!meta.author.isNullOrBlank()) author = meta.author
                    if (!meta.description.isNullOrBlank()) description = meta.description
                    if (!meta.coverPath.isNullOrBlank()) coverPath = meta.coverPath
                    totalPages = meta.totalPages.coerceAtLeast(1)
                }
                BookFormat.DOCX -> {
                    val meta = OfficeDocParser.parseDocx(destFile, title)
                    if (!meta.title.isNullOrBlank()) title = meta.title
                    if (!meta.author.isNullOrBlank()) author = meta.author
                    if (!meta.description.isNullOrBlank()) description = meta.description
                    totalPages = meta.content.totalPages.coerceAtLeast(1)
                }
                BookFormat.ODT -> {
                    val meta = OfficeDocParser.parseOdt(destFile, title)
                    if (!meta.title.isNullOrBlank()) title = meta.title
                    if (!meta.author.isNullOrBlank()) author = meta.author
                    if (!meta.description.isNullOrBlank()) description = meta.description
                    totalPages = meta.content.totalPages.coerceAtLeast(1)
                }
                else -> {
                    val parsed = parseTextBook(destFile, format, title)
                    totalPages = estimateTextPages(parsed.chapters)
                }
            }

            val now = System.currentTimeMillis()
            val entity = BookEntity(
                bookKey = safeKey,
                title = title.take(200),
                author = author.take(120),
                format = format.name,
                description = truncateAtWordBoundary(description, 500),
                coverPath = coverPath,
                coverDrawableKey = null,
                localFilePath = destFile.absolutePath,
                fileSizeBytes = fileSize,
                shelfId = null,
                currentChapter = 0,
                currentPage = 0,
                totalPages = totalPages,
                progressPercent = 0.0,
                readingStatus = ReadingStatus.UNREAD.name,
                favorite = false,
                cachedOffline = true,
                bundledEdition = false,
                lastDeviceName = android.os.Build.MODEL ?: "Android",
                lastReadEpochMs = now,
                updatedAtEpochMs = now,
                syncState = SyncState.LOCAL.name
            )
            ImportResult.Success(entity)
        } catch (e: Exception) {
            ImportResult.Failure(e.localizedMessage ?: "Failed to import file.")
        }
    }

    suspend fun loadBookContent(book: BookEntity): ParsedBookContent = withContext(Dispatchers.IO) {
        val format = BookFormat.fromNameSafe(book.format)
        val file = book.localFilePath?.let { File(it) }
        if (file == null || !file.exists()) {
            return@withContext ParsedBookContent(
                chapters = listOf(
                    BookChapter(
                        index = 0,
                        title = "Offline file missing",
                        paragraphs = listOf(
                            "This title's reading progress is synced from the cloud, but the local file isn't cached on this device yet.",
                            "Import the ${format.label} file with the same name to resume seamlessly right at page ${book.currentPage + 1}."
                        )
                    )
                ),
                totalPages = book.totalPages.coerceAtLeast(1),
                warningMessage = "Local file not stored on this device."
            )
        }

        try {
            when (format) {
                BookFormat.EPUB -> parseEpubChapters(file, book.bookKey)
                BookFormat.PDF -> {
                    val pageCount = countPdfPages(file)
                    ParsedBookContent(
                        pdfFilePath = file.absolutePath,
                        totalPages = pageCount.coerceAtLeast(1)
                    )
                }
                BookFormat.CBZ -> {
                    val pages = extractCbzImages(file, book.bookKey)
                    ParsedBookContent(
                        imagePages = pages,
                        totalPages = pages.size.coerceAtLeast(1),
                        warningMessage = if (pages.isEmpty()) "No images found inside this CBZ archive." else null
                    )
                }
                BookFormat.CBT -> {
                    val pages = extractCbtImages(file, book.bookKey)
                    ParsedBookContent(
                        imagePages = pages,
                        totalPages = pages.size.coerceAtLeast(1),
                        warningMessage = if (pages.isEmpty()) "No images found inside this CBT archive." else null
                    )
                }
                BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3, BookFormat.PDB ->
                    MobiParser.parseContent(file, book.bookKey, comicsCacheDir)
                BookFormat.FB2 -> parseFb2(file)
                BookFormat.DOCX -> OfficeDocParser.parseDocx(file, book.title).content
                BookFormat.ODT -> OfficeDocParser.parseOdt(file, book.title).content
                BookFormat.TXT, BookFormat.MD, BookFormat.HTML, BookFormat.RTF -> parseTextBook(file, format, book.title)
            }
        } catch (e: Exception) {
            ParsedBookContent(
                chapters = listOf(
                    BookChapter(
                        index = 0,
                        title = "Unable to parse ${format.label}",
                        paragraphs = listOf(e.localizedMessage ?: "The file may be encrypted or damaged.")
                    )
                ),
                totalPages = 1,
                warningMessage = e.localizedMessage
            )
        }
    }

    fun calculateOfflineStorageBytes(): Long {
        fun dirSize(dir: File): Long =
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return dirSize(libraryDir) + dirSize(coversDir) + dirSize(comicsCacheDir)
    }

    fun clearComicCache(): Long {
        var freed = 0L
        comicsCacheDir.listFiles()?.forEach { child ->
            freed += child.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            child.deleteRecursively()
        }
        return freed
    }

    fun removeBookFiles(book: BookEntity) {
        book.localFilePath?.let { File(it).delete() }
        book.coverPath?.let { path ->
            try {
                val f = File(path)
                if (f.parentFile?.canonicalPath == coversDir.canonicalPath) f.delete()
            } catch (_: Throwable) {}
        }
        File(comicsCacheDir, book.bookKey).deleteRecursively()
    }

    // --- EPUB Parser ---

    private data class EpubMeta(
        val title: String?,
        val author: String?,
        val description: String?,
        val coverPath: String?,
        val totalPages: Int,
        val isComic: Boolean = false
    )

    private fun inspectEpub(file: File, bookKey: String): EpubMeta {
        ZipFile(file).use { zip ->
            val containerEntry = zip.getEntry("META-INF/container.xml")
            val opfPath = containerEntry?.let { entry ->
                val containerXml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                containerPathRegex.find(containerXml)?.groupValues?.get(1)
            }
            val opfEntry = opfPath?.let { zip.getEntry(it) }
            val opfXml = opfEntry?.let { entry ->
                zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
            val baseDir = opfPath?.substringBeforeLast('/', "") ?: ""

            val title = opfXml?.let {
                dcTitleRegex.find(it)?.groupValues?.get(1)
                    ?.let { raw -> formatRichTextToPlain(raw, preserveParagraphs = false) }
                    ?.takeIf { s -> s.isNotBlank() }
            }
            val author = opfXml?.let {
                dcCreatorRegex.find(it)?.groupValues?.get(1)
                    ?.let { raw -> formatRichTextToPlain(raw, preserveParagraphs = false) }
                    ?.takeIf { s -> s.isNotBlank() }
            }
            val desc = opfXml?.let {
                dcDescriptionRegex.find(it)?.groupValues?.get(1)
                    ?.let { raw -> formatRichTextToPlain(raw, preserveParagraphs = true) }
                    ?.takeIf { s -> s.isNotBlank() }
            }

            var coverPath = if (opfXml != null) extractEpubCover(zip, opfXml, baseDir, bookKey) else null
            val content = parseEpubChaptersFromZip(zip, opfXml, baseDir, bookKey)
            if (coverPath.isNullOrBlank() && content.imagePages.isNotEmpty()) {
                coverPath = content.imagePages.firstOrNull()
            }
            return EpubMeta(
                title = title,
                author = author,
                description = desc,
                coverPath = coverPath,
                totalPages = content.totalPages,
                isComic = content.isFixedLayoutComic
            )
        }
    }

    private fun extractEpubCover(zip: ZipFile, opfXml: String, baseDir: String, bookKey: String): String? {
        val coverId = coverMetaRegex.find(opfXml)?.groupValues?.get(1)
            ?: coverItemRegex.find(opfXml)?.groupValues?.get(1)

        val href = if (coverId != null) {
            val escapedId = Regex.escape(coverId)
            Regex("""<item[^>]+id=["']$escapedId["'][^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(opfXml)?.groupValues?.get(1)
                ?: Regex("""<item[^>]+href=["']([^"']+)["'][^>]+id=["']$escapedId["']""", RegexOption.IGNORE_CASE)
                    .find(opfXml)?.groupValues?.get(1)
        } else null

        val coverEntry = href?.let { rawHref ->
            resolveZipEntry(zip, baseDir, rawHref)
        } ?: zip.entries().asSequence().firstOrNull { entry ->
            !entry.isDirectory &&
                entry.name.lowercase(Locale.ROOT).contains("cover") &&
                entry.name.hasImageExtension()
        }

        return coverEntry?.let { entry ->
            val outFile = File(coversDir, "${bookKey}_cover.jpg")
            try {
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                if (outFile.length() > 0L) outFile.absolutePath else {
                    outFile.delete()
                    null
                }
            } catch (_: Throwable) {
                outFile.delete()
                null
            }
        }
    }

    private fun parseEpubChapters(file: File, bookKey: String): ParsedBookContent {
        return ZipFile(file).use { zip -> parseEpubChaptersFromZip(zip, bookKey = bookKey) }
    }

    private fun parseEpubChaptersFromZip(
        zip: ZipFile,
        preloadedOpfXml: String? = null,
        preloadedBaseDir: String = "",
        bookKey: String? = null
    ): ParsedBookContent {
        val chapters = mutableListOf<BookChapter>()
        var opfXml = preloadedOpfXml
        var baseDir = preloadedBaseDir

        if (opfXml == null) {
            val containerEntry = zip.getEntry("META-INF/container.xml")
            val opfPath = containerEntry?.let { entry ->
                val xml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                containerPathRegex.find(xml)?.groupValues?.get(1)
            }
            if (opfPath != null) {
                val opfEntry = zip.getEntry(opfPath)
                if (opfEntry != null) {
                    opfXml = zip.getInputStream(opfEntry).bufferedReader().use { it.readText() }
                    baseDir = opfPath.substringBeforeLast('/', "")
                }
            }
        }

        val orderedPaths = mutableListOf<String>()
        if (opfXml != null) {
            val manifest = HashMap<String, String>()
            manifestItemRegex.findAll(opfXml).forEach { match ->
                val attrs = match.groupValues[1]
                val id = attrIdRegex.find(attrs)?.groupValues?.get(1)
                val href = attrHrefRegex.find(attrs)?.groupValues?.get(1)
                val media = attrMediaRegex.find(attrs)?.groupValues?.get(1)
                if (id != null && href != null && (media == null || media.contains("html") || media.contains("xml"))) {
                    manifest[id] = href
                }
            }
            itemRefRegex.findAll(opfXml).forEach { m ->
                manifest[m.groupValues[1]]?.let { href -> orderedPaths.add(href) }
            }
        }

        val chapterPaths = if (orderedPaths.isNotEmpty()) orderedPaths else {
            zip.entries().asSequence()
                .filter { !it.isDirectory && (it.name.endsWith(".xhtml", true) || it.name.endsWith(".html", true) || it.name.endsWith(".htm", true)) }
                .map { it.name }
                .sortedWith(naturalOrderStringComparator)
                .toList()
        }

        var idx = 0
        chapterPaths.forEach { rawPath ->
            val cleanPath = rawPath.substringBefore('#')
            val entry = (if (orderedPaths.isNotEmpty()) resolveZipEntry(zip, baseDir, cleanPath) else zip.getEntry(cleanPath))
                ?: return@forEach
            val raw = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val chapterTitle = chapterHeadingRegex.find(raw)?.groupValues?.get(1)
                ?.let { formatRichTextToPlain(it, preserveParagraphs = false) }
                ?.takeIf { it.isNotBlank() }
                ?: htmlTitleRegex.find(raw)?.groupValues?.get(1)
                    ?.let { formatRichTextToPlain(it, preserveParagraphs = false) }
                    ?.takeIf { it.isNotBlank() }
                ?: "Chapter ${idx + 1}"

            val paragraphs = extractHtmlParagraphs(raw)
            if (paragraphs.isNotEmpty()) {
                chapters.add(BookChapter(idx, chapterTitle.take(100), paragraphs))
                idx++
            }
        }

        val totalProseWords = chapters.sumOf { ch -> ch.paragraphs.sumOf(::countWords) }
        val comicAnalysis = EpubComicSupport.analyzeComicPages(zip, opfXml, baseDir, totalProseWords)
        if (comicAnalysis.isComic && comicAnalysis.pageEntries.isNotEmpty() && !bookKey.isNullOrBlank()) {
            val extractedPages = EpubComicSupport.extractComicPagesToCache(
                zip = zip,
                pageEntries = comicAnalysis.pageEntries,
                comicsCacheDir = comicsCacheDir,
                bookKey = bookKey
            )
            if (extractedPages.isNotEmpty()) {
                return ParsedBookContent(
                    imagePages = extractedPages,
                    totalPages = extractedPages.size,
                    isFixedLayoutComic = true,
                    preferRtl = comicAnalysis.preferRtl
                )
            }
        }

        val finalChapters = chapters.ifEmpty {
            listOf(BookChapter(0, "Document", listOf("No readable text chapters were found in this EPUB archive.")))
        }
        return ParsedBookContent(
            chapters = finalChapters,
            totalPages = estimateTextPages(finalChapters),
            preferRtl = comicAnalysis.preferRtl
        )
    }

    // --- CBZ & CBT Comic Extractors ---

    private fun findCachedComicPages(targetDir: File): List<String> = targetDir.listFiles()
        ?.filter { it.isFile && it.length() > 0L && it.name.startsWith("page_") && it.name.hasImageExtension() }
        ?.sortedWith(naturalFileComparator)
        ?.map { it.absolutePath }
        .orEmpty()

    private fun extractCbzImages(file: File, bookKey: String): List<String> {
        val targetDir = File(comicsCacheDir, bookKey).apply { mkdirs() }
        val existing = findCachedComicPages(targetDir)
        if (existing.isNotEmpty()) return existing

        val extracted = mutableListOf<String>()
        val copyBuffer = ByteArray(16 * 1024)
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory && !it.name.contains("__MACOSX") && it.name.hasImageExtension() }
                .sortedWith(compareBy(naturalOrderStringComparator) { it.name })
                .toList()
            entries.forEachIndexed { idx, entry ->
                val ext = safeImageExtension(entry.name)
                val outFile = File(targetDir, "page_${idx.toString().padStart(4, '0')}.$ext")
                if (copyZipEntryToFile(zip, entry, outFile, copyBuffer, MAX_COMIC_PAGE_BYTES)) {
                    extracted.add(outFile.absolutePath)
                }
            }
        }
        return extracted
    }

    private fun extractCbtImages(file: File, bookKey: String): List<String> {
        val targetDir = File(comicsCacheDir, bookKey).apply { mkdirs() }
        val existing = findCachedComicPages(targetDir)
        if (existing.isNotEmpty()) return existing

        val tempPairs = mutableListOf<Pair<String, File>>()
        val copyBuffer = ByteArray(16 * 1024)
        BufferedInputStream(FileInputStream(file)).use { input ->
            val header = ByteArray(512)
            var index = 0
            while (true) {
                val read = readFully(input, header)
                if (read < 512 || header.all { it == 0.toByte() }) break
                val name = String(header, 0, 100, Charsets.UTF_8).trim('\u0000', ' ')
                val sizeStr = String(header, 124, 12, Charsets.US_ASCII).trim('\u0000', ' ')
                val size = parseTarOctal(sizeStr) ?: break
                if (size < 0L) break
                val typeFlag = header[156].toInt().toChar()

                if (size > 0L && (typeFlag == '0' || typeFlag == '\u0000') && name.hasImageExtension() && !name.contains("__MACOSX")) {
                    val ext = safeImageExtension(name)
                    val outFile = File(targetDir, "raw_${index.toString().padStart(4, '0')}.$ext")
                    try {
                        FileOutputStream(outFile).use { out ->
                            var remaining = size
                            while (remaining > 0L) {
                                val chunk = input.read(copyBuffer, 0, minOf(copyBuffer.size.toLong(), remaining).toInt())
                                if (chunk <= 0) break
                                out.write(copyBuffer, 0, chunk)
                                remaining -= chunk
                            }
                        }
                        if (outFile.length() > 0L) {
                            tempPairs.add(name to outFile)
                            index++
                        } else {
                            outFile.delete()
                        }
                    } catch (_: Throwable) {
                        outFile.delete()
                    }
                } else if (size > 0L) {
                    skipFully(input, size)
                }
                val padding = (512L - (size % 512L)) % 512L
                if (padding > 0L) skipFully(input, padding)
            }
        }
        return tempPairs
            .sortedWith(compareBy(naturalOrderStringComparator) { it.first })
            .mapIndexedNotNull { idx, (_, f) ->
                val ext = f.extension.ifBlank { "jpg" }
                val renamed = File(targetDir, "page_${idx.toString().padStart(4, '0')}.$ext")
                if (renamed.exists()) renamed.delete()
                if (f.renameTo(renamed)) renamed.absolutePath else f.absolutePath.takeIf { f.exists() }
            }
    }

    // --- PDF Inspector ---

    private fun inspectPdf(file: File, bookKey: String): Pair<Int, String?> {
        var pageCount = 1
        var coverPath: String? = null
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                pageCount = renderer.pageCount.coerceAtLeast(1)
                if (renderer.pageCount > 0) {
                    try {
                        renderer.openPage(0).use { page ->
                            val pw = page.width.coerceAtLeast(1)
                            val ph = page.height.coerceAtLeast(1)
                            val width = 480
                            val height = (width * ph.toFloat() / pw.toFloat()).toInt().coerceIn(300, 900)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val outFile = File(coversDir, "${bookKey}_cover.jpg")
                            FileOutputStream(outFile).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                            }
                            bitmap.recycle()
                            coverPath = outFile.absolutePath
                        }
                    } catch (_: Throwable) {
                        coverPath = null
                    }
                }
            }
        }
        return pageCount to coverPath
    }

    private fun countPdfPages(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount.coerceAtLeast(1) }
        }

    // --- FB2 / TXT / MD / HTML / RTF Parsers ---

    private data class Fb2Meta(
        val title: String?,
        val author: String?,
        val description: String?,
        val coverPath: String?,
        val totalPages: Int
    )

    private fun readFb2Xml(file: File): String {
        if (!isZipFile(file)) return file.readText(Charsets.UTF_8)
        ZipFile(file).use { zip ->
            val entry = zip.entries().asSequence()
                .firstOrNull { !it.isDirectory && it.name.endsWith(".fb2", ignoreCase = true) }
                ?: zip.entries().asSequence()
                    .firstOrNull { !it.isDirectory && it.name.endsWith(".xml", ignoreCase = true) }
                ?: return ""
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }

    private fun inspectFb2(file: File, bookKey: String): Fb2Meta {
        val raw = readFb2Xml(file)
        val parsed = parseFb2Xml(raw, file.nameWithoutExtension)
        val title = fb2BookTitleRegex.find(raw)?.groupValues?.get(1)
            ?.let { formatRichTextToPlain(it, preserveParagraphs = false) }
            ?.takeIf { it.isNotBlank() }
        val authorBlock = fb2AuthorRegex.find(raw)?.groupValues?.get(1)
        val author = authorBlock?.let { block ->
            val first = fb2FirstNameRegex.find(block)?.groupValues?.get(1).orEmpty().trim()
            val last = fb2LastNameRegex.find(block)?.groupValues?.get(1).orEmpty().trim()
            "$first $last".trim().ifBlank { formatRichTextToPlain(block, preserveParagraphs = false) }
        }?.takeIf { it.isNotBlank() }
        val desc = fb2AnnotationRegex.find(raw)?.groupValues?.get(1)
            ?.let { formatRichTextToPlain(it, preserveParagraphs = true) }
            ?.takeIf { it.isNotBlank() }

        val coverPath = extractFb2Cover(raw, bookKey)
        return Fb2Meta(title, author, desc, coverPath, parsed.totalPages)
    }

    private fun extractFb2Cover(raw: String, bookKey: String): String? {
        val coverHref = fb2CoverImageRegex.find(raw)?.groupValues?.get(1)?.trimStart('#') ?: return null
        val escapedId = Regex.escape(coverHref)
        val binaryMatch = Regex(
            """<binary[^>]+id\s*=\s*["']$escapedId["'][^>]*>(.*?)</binary>""",
            ignoreDotAll
        ).find(raw) ?: return null
        return try {
            val base64 = binaryMatch.groupValues[1].replace(WHITESPACE_REGEX, "")
            val decoded = Base64.decode(base64, Base64.DEFAULT)
            if (decoded.isEmpty()) return null
            val outFile = File(coversDir, "${bookKey}_cover.jpg")
            FileOutputStream(outFile).use { it.write(decoded) }
            if (outFile.length() > 0L) outFile.absolutePath else {
                outFile.delete(); null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseFb2(file: File): ParsedBookContent {
        val raw = readFb2Xml(file)
        if (raw.isBlank()) {
            return ParsedBookContent(
                chapters = listOf(BookChapter(0, "Empty FictionBook", listOf("No readable FB2 XML found inside this file."))),
                totalPages = 1
            )
        }
        return parseFb2Xml(raw, file.nameWithoutExtension)
    }

    private fun parseFb2Xml(raw: String, fallbackName: String): ParsedBookContent {
        val chapters = mutableListOf<BookChapter>()
        try {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(raw))
            var inBody = false
            var inTitle = false
            var currentTitle = StringBuilder()
            val currentParagraphs = mutableListOf<String>()
            var currentPara = StringBuilder()
            var inP = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "body" -> inBody = true
                        "title" -> if (inBody) { inTitle = true; currentTitle = StringBuilder() }
                        "p" -> if (inBody) { inP = true; currentPara = StringBuilder() }
                        "section" -> if (inBody && currentParagraphs.isNotEmpty()) {
                            chapters.add(
                                BookChapter(
                                    index = chapters.size,
                                    title = currentTitle.toString().trim().ifBlank { "Section ${chapters.size + 1}" },
                                    paragraphs = currentParagraphs.toList()
                                )
                            )
                            currentParagraphs.clear()
                            currentTitle = StringBuilder()
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inTitle) currentTitle.append(parser.text)
                        else if (inP) currentPara.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "title" -> inTitle = false
                        "p" -> {
                            inP = false
                            val text = currentPara.toString().trim()
                            if (text.isNotEmpty() && !inTitle) currentParagraphs.add(text)
                        }
                        "body" -> {
                            if (currentParagraphs.isNotEmpty()) {
                                chapters.add(
                                    BookChapter(
                                        index = chapters.size,
                                        title = currentTitle.toString().trim().ifBlank { "Section ${chapters.size + 1}" },
                                        paragraphs = currentParagraphs.toList()
                                    )
                                )
                                currentParagraphs.clear()
                            }
                            inBody = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            val fallbackText = formatRichTextToPlain(raw, preserveParagraphs = true)
            val paras = fallbackText.split(blankLineSplitRegex).map { it.trim() }.filter { it.isNotEmpty() }
            val fallbackChapters = if (paras.isNotEmpty()) listOf(BookChapter(0, fallbackName, paras)) else emptyList()
            return ParsedBookContent(chapters = fallbackChapters, totalPages = estimateTextPages(fallbackChapters))
        }
        val finalChapters = chapters.ifEmpty {
            listOf(BookChapter(0, "Chapter 1", extractHtmlParagraphs(raw)))
        }
        return ParsedBookContent(chapters = finalChapters, totalPages = estimateTextPages(finalChapters))
    }

    private fun parseTextBook(file: File, format: BookFormat, fallbackTitle: String): ParsedBookContent {
        val raw = file.readText(Charsets.UTF_8)
        val cleaned = when (format) {
            BookFormat.HTML -> stripHtmlToLines(raw)
            BookFormat.RTF -> stripRtfControlWords(raw)
            else -> raw
        }

        val chapters = mutableListOf<BookChapter>()
        var chapterTitle = fallbackTitle
        val buffer = mutableListOf<String>()
        cleaned.split(blankLineSplitRegex).forEach { block ->
            val trimmed = block.trim()
            if (trimmed.isEmpty()) return@forEach
            val firstLine = trimmed.substringBefore('\n').trim()
            if (headingRegex.matches(firstLine) && firstLine.length < 90) {
                if (buffer.isNotEmpty()) {
                    chapters.add(BookChapter(chapters.size, chapterTitle, buffer.toList()))
                    buffer.clear()
                }
                chapterTitle = firstLine.trimStart('#').trim()
                val rest = trimmed.substringAfter('\n', "").trim()
                if (rest.isNotEmpty()) buffer.add(rest.replace('\n', ' '))
            } else {
                buffer.add(trimmed.replace(WHITESPACE_REGEX, " "))
            }
        }
        if (buffer.isNotEmpty()) {
            chapters.add(BookChapter(chapters.size, chapterTitle, buffer.toList()))
        }
        val finalChapters = chapters.ifEmpty {
            listOf(BookChapter(0, fallbackTitle, listOf("This file is empty.")))
        }
        return ParsedBookContent(chapters = finalChapters, totalPages = estimateTextPages(finalChapters))
    }

    // --- Helpers ---

    private fun extractHtmlParagraphs(raw: String): List<String> {
        val withoutScripts = stripNonContentBlocks(raw)
        val matches = htmlParaRegex.findAll(withoutScripts)
            .map { formatRichTextToPlain(it.groupValues[2], preserveParagraphs = false) }
            .filter { it.length > 2 }
            .toList()
        if (matches.isNotEmpty()) return matches
        return formatRichTextToPlain(withoutScripts, preserveParagraphs = true)
            .split(blankLineSplitRegex)
            .map { it.replace(WHITESPACE_REGEX, " ").trim() }
            .filter { it.length > 2 }
    }

    private fun stripHtmlToLines(raw: String): String =
        formatRichTextToPlain(raw, preserveParagraphs = true)

    private fun stripRtfControlWords(raw: String): String = raw
        .replace(rtfParRegex, "\n\n")
        .replace(rtfHexRegex, "")
        .replace(rtfCtrlRegex, "")
        .replace("{", "")
        .replace("}", "")

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        } ?: uri.lastPathSegment
    }

    private fun inferFormatFromMime(uri: Uri): BookFormat? {
        val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT) ?: return null
        return when {
            mime.contains("epub") -> BookFormat.EPUB
            mime.contains("pdf") -> BookFormat.PDF
            mime.contains("comicbook+zip") || mime.contains("cbz") -> BookFormat.CBZ
            mime.contains("cbt") || mime.contains("tar") -> BookFormat.CBT
            mime.contains("mobipocket") || mime.contains("mobi8") -> BookFormat.MOBI
            mime.contains("kindle") || mime.contains("amazon.ebook") -> BookFormat.AZW3
            mime.contains("vnd.palm") -> BookFormat.PDB
            mime.contains("fictionbook") -> BookFormat.FB2
            mime.contains("wordprocessingml.document") -> BookFormat.DOCX
            mime.contains("opendocument.text") -> BookFormat.ODT
            mime.contains("html") -> BookFormat.HTML
            mime.contains("markdown") -> BookFormat.MD
            mime.contains("rtf") -> BookFormat.RTF
            mime.contains("text") -> BookFormat.TXT
            else -> null
        }
    }

    private fun isZipFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { input ->
                val sig = ByteArray(4)
                val read = input.read(sig)
                read == 4 &&
                    sig[0] == 0x50.toByte() &&
                    sig[1] == 0x4B.toByte() &&
                    (sig[2] == 0x03.toByte() || sig[2] == 0x05.toByte() || sig[2] == 0x07.toByte())
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildBookKey(name: String, seed: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest("$name|$seed".toByteArray())
        val hash = digest.take(5).joinToString("") { "%02x".format(it) }
        val slug = name.substringBeforeLast('.')
            .lowercase(Locale.ROOT)
            .replace(slugRegex, "_")
            .trim('_')
            .take(28)
            .ifBlank { "book" }
        return "bk_${slug}_$hash"
    }

    private fun readFully(input: BufferedInputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val r = input.read(buffer, total, buffer.size - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun skipFully(input: BufferedInputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped <= 0L) {
                if (input.read() < 0) break
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }

    companion object {
        internal val naturalOrderStringComparator = Comparator<String> { a, b ->
            compareNatural(a, b)
        }
        private val naturalFileComparator = Comparator<File> { a, b ->
            compareNatural(a.name, b.name)
        }

        internal fun compareNatural(a: String, b: String): Int {
            var i = 0
            var j = 0
            while (i < a.length && j < b.length) {
                val ca = a[i]
                val cb = b[j]
                if (ca.isDigit() && cb.isDigit()) {
                    var ei = i
                    while (ei < a.length && a[ei].isDigit()) ei++
                    var ej = j
                    while (ej < b.length && b[ej].isDigit()) ej++
                    val numA = a.substring(i, ei).trimStart('0').ifEmpty { "0" }
                    val numB = b.substring(j, ej).trimStart('0').ifEmpty { "0" }
                    val lenCmp = numA.length.compareTo(numB.length)
                    if (lenCmp != 0) return lenCmp
                    val valCmp = numA.compareTo(numB)
                    if (valCmp != 0) return valCmp
                    i = ei
                    j = ej
                } else {
                    val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                    if (cmp != 0) return cmp
                    i++
                    j++
                }
            }
            return a.length.compareTo(b.length)
        }

        internal fun parseTarOctal(raw: String): Long? {
            val trimmed = raw.trim('\u0000', ' ')
            if (trimmed.isEmpty()) return 0L
            return trimmed.toLongOrNull(8)
        }

        /** Counts whitespace-delimited words without allocating a split list. */
        internal fun countWords(text: String): Int {
            var count = 0
            var inWord = false
            for (i in 0 until text.length) {
                if (text[i].isWhitespace()) {
                    inWord = false
                } else if (!inWord) {
                    inWord = true
                    count++
                }
            }
            return count
        }

        private val ignoreDotAll = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        private val containerPathRegex = Regex("""full-path\s*=\s*["']([^"']+)["']""")
        private val dcTitleRegex = Regex("""<dc:title[^>]*>(.*?)</dc:title>""", ignoreDotAll)
        private val dcCreatorRegex = Regex("""<dc:creator[^>]*>(.*?)</dc:creator>""", ignoreDotAll)
        private val dcDescriptionRegex = Regex("""<dc:description[^>]*>(.*?)</dc:description>""", ignoreDotAll)
        private val coverMetaRegex = Regex("""<meta[^>]+name=["']cover["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val coverItemRegex = Regex("""<item[^>]+properties=["'][^"']*cover-image[^"']*["'][^>]+id=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val manifestItemRegex = Regex("""<item\s+([^>]+)/?>""", RegexOption.IGNORE_CASE)
        private val attrIdRegex = Regex("""id=["']([^"']+)["']""")
        private val attrHrefRegex = Regex("""href=["']([^"']+)["']""")
        private val attrMediaRegex = Regex("""media-type=["']([^"']+)["']""")
        private val itemRefRegex = Regex("""<itemref[^>]+idref=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val chapterHeadingRegex = Regex("""<h[1-3][^>]*>(.*?)</h[1-3]>""", ignoreDotAll)
        private val htmlTitleRegex = Regex("""<title[^>]*>(.*?)</title>""", ignoreDotAll)
        private val fb2BookTitleRegex = Regex("""<book-title[^>]*>(.*?)</book-title>""", ignoreDotAll)
        private val fb2AuthorRegex = Regex("""<title-info>.*?<author>(.*?)</author>.*?</title-info>""", ignoreDotAll)
        private val fb2FirstNameRegex = Regex("""<first-name[^>]*>(.*?)</first-name>""", ignoreDotAll)
        private val fb2LastNameRegex = Regex("""<last-name[^>]*>(.*?)</last-name>""", ignoreDotAll)
        private val fb2AnnotationRegex = Regex("""<annotation[^>]*>(.*?)</annotation>""", ignoreDotAll)
        private val fb2CoverImageRegex = Regex("""<coverpage>.*?<image[^>]+(?:l:href|xlink:href|href)\s*=\s*["']([^"']+)["']""", ignoreDotAll)
        private val headingRegex = Regex("""^(#{1,3}\s+.+|chapter\s+\d+.*|part\s+[ivxlcdm\d]+.*)$""", RegexOption.IGNORE_CASE)
        private const val MAX_COMIC_PAGE_BYTES = 64L * 1024 * 1024
        private val blankLineSplitRegex = Regex("""\r?\n\s*\r?\n""")
        private val htmlParaRegex = Regex("""<(p|div|blockquote|li)[^>]*>(.*?)</\1>""", ignoreDotAll)
        private val rtfParRegex = Regex("""\\par[d]?\b""")
        private val rtfHexRegex = Regex("""\\'[0-9a-fA-F]{2}""")
        private val rtfCtrlRegex = Regex("""\\[a-zA-Z]+-?\d* ?""")
        private val slugRegex = Regex("[^a-z0-9]+")

        private val cdataRegex = Regex("""<!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL)
        private val htmlCommentRegex = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
        private val processingInstRegex = Regex("""<\?.*?\?>|<!DOCTYPE[^>]*>""", ignoreDotAll)
        private val nonContentBlockRegex = Regex("""<(script|style|head)\b[^>]*>.*?</\1\s*>""", ignoreDotAll)
        private val lineBreakTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
        private val listItemOpenRegex = Regex("""<li\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val listItemCloseRegex = Regex("""</li\s*>""", RegexOption.IGNORE_CASE)
        private val blockTagBoundaryRegex = Regex(
            """</?(p|div|blockquote|h[1-6]|ul|ol|tr|section|article|header|footer|hr)\b[^>]*>""",
            RegexOption.IGNORE_CASE
        )
        private val tableCellBoundaryRegex = Regex("""</?(td|th)\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val remainingHtmlTagRegex = Regex(
            """</?[a-zA-Z][a-zA-Z0-9:-]*(?:\s+[^<>]*)?\s*/?>"""
        )
        private val truncatedTrailingTagRegex = Regex(
            """(?:</[a-zA-Z][a-zA-Z0-9:-]*|<[a-zA-Z][a-zA-Z0-9:-]*\s+[^>]*)$"""
        )
        private val entityTokenRegex = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")
        private val horizontalSpaceRegex = Regex("""[ \t\f\u000B]+""")
        private val spaceAroundNewlineRegex = Regex(""" *\n *""")
        private val multiNewlineRegex = Regex("""\n{3,}""")

        private val NAMED_ENTITIES: Map<String, String> = mapOf(
            "lt" to "<",
            "gt" to ">",
            "quot" to "\"",
            "apos" to "'",
            "nbsp" to " ",
            "ensp" to " ",
            "emsp" to " ",
            "thinsp" to " ",
            "shy" to "",
            "zwnj" to "",
            "zwj" to "",
            "mdash" to "—",
            "ndash" to "–",
            "hellip" to "…",
            "lsquo" to "‘",
            "rsquo" to "’",
            "ldquo" to "“",
            "rdquo" to "”",
            "sbquo" to "‚",
            "bdquo" to "„",
            "laquo" to "«",
            "raquo" to "»",
            "bull" to "•",
            "middot" to "·",
            "copy" to "©",
            "reg" to "®",
            "trade" to "™",
            "times" to "×",
            "deg" to "°",
            "sect" to "§",
            "para" to "¶",
            "prime" to "′",
            "Prime" to "″",
            "eacute" to "é",
            "egrave" to "è",
            "ecirc" to "ê",
            "agrave" to "à",
            "aacute" to "á",
            "auml" to "ä",
            "ouml" to "ö",
            "uuml" to "ü",
            "ccedil" to "ç",
            "ntilde" to "ñ",
            "szlig" to "ß"
        )

        private fun stripNonContentBlocks(raw: String): String = raw
            .replace(htmlCommentRegex, "")
            .replace(processingInstRegex, "")
            .replace(nonContentBlockRegex, "")

        /**
         * Converts raw, CDATA-wrapped, or XML/double-escaped HTML metadata (such as EPUB
         * `<dc:description>`, `<dc:title>`, `<dc:creator>`, and HTML chapter content) into clean
         * human-readable plain text with no leftover markup or entities.
         */
        fun formatRichTextToPlain(raw: String, preserveParagraphs: Boolean = true): String {
            if (raw.isEmpty()) return ""
            // Fast path for already-clean plain text without markup, entities, or NBSP.
            if (!raw.contains('<') && !raw.contains('>') && !raw.contains('&') && !raw.contains('\u00A0')) {
                val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
                return collapseWhitespace(normalized, preserveParagraphs)
            }

            var current = cdataRegex.replace(raw) { it.groupValues[1] }

            // Up to 3 passes handle normal HTML, XML-escaped HTML (&lt;p&gt;),
            // and double-escaped metadata (&amp;lt;p&amp;gt;).
            repeat(3) {
                val previous = current
                if (current.contains('&')) {
                    current = decodeXmlEntitiesPublic(current)
                }
                current = stripNonContentBlocks(current)
                current = current.replace(lineBreakTagRegex, if (preserveParagraphs) "\n" else " ")
                if (preserveParagraphs) {
                    current = current.replace(listItemOpenRegex, "\n• ")
                    current = current.replace(listItemCloseRegex, "")
                } else {
                    current = current.replace(listItemOpenRegex, " ")
                    current = current.replace(listItemCloseRegex, " ")
                }
                current = current.replace(blockTagBoundaryRegex, if (preserveParagraphs) "\n\n" else " ")
                current = current.replace(tableCellBoundaryRegex, " ")
                current = current.replace(remainingHtmlTagRegex, "")
                if (current == previous) return@repeat
            }

            current = current
                .replace(truncatedTrailingTagRegex, "")
                .replace("<![CDATA[", "")
                .replace("]]>", "")
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\u00A0', ' ')

            return collapseWhitespace(current, preserveParagraphs)
        }

        private fun collapseWhitespace(text: String, preserveParagraphs: Boolean): String =
            if (preserveParagraphs) {
                text
                    .replace(horizontalSpaceRegex, " ")
                    .replace(spaceAroundNewlineRegex, "\n")
                    .replace(multiNewlineRegex, "\n\n")
                    .trim()
            } else {
                text.replace(WHITESPACE_REGEX, " ").trim()
            }

        fun truncateAtWordBoundary(text: String, maxChars: Int): String {
            if (text.length <= maxChars) return text
            val limit = maxChars - 1
            val slice = text.substring(0, limit)
            val atBoundary = limit < text.length && (text[limit] == ' ' || text[limit] == '\n')
            val trimmed = if (atBoundary) {
                slice
            } else {
                val lastSpace = slice.lastIndexOfAny(charArrayOf(' ', '\n'))
                if (lastSpace > maxChars / 2) slice.substring(0, lastSpace) else slice
            }
            return trimmed.trimEnd('.', ',', ';', ':', '-', ' ', '\n') + "…"
        }

        internal fun decodeXmlEntitiesPublic(text: String): String {
            if (!text.contains('&')) return text
            val singlePass = entityTokenRegex.replace(text) { match ->
                val token = match.groupValues[1]
                when {
                    token == "amp" -> match.value // deferred so &amp;lt; unwraps across passes
                    token.startsWith('#') -> {
                        val codePoint = if (token.length > 2 && (token[1] == 'x' || token[1] == 'X')) {
                            token.substring(2).toIntOrNull(16)
                        } else {
                            token.substring(1).toIntOrNull(10)
                        }
                        if (codePoint != null && codePoint in 1..0x10FFFF) {
                            String(Character.toChars(codePoint))
                        } else {
                            match.value
                        }
                    }
                    else -> NAMED_ENTITIES[token] ?: match.value
                }
            }
            return if (singlePass.contains("&amp;")) singlePass.replace("&amp;", "&") else singlePass
        }

        fun decodeSampledBitmap(path: String, maxWidthPx: Int = 1280): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxWidthPx) {
                sampleSize *= 2
            }
            return BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            )
        }
    }
}
