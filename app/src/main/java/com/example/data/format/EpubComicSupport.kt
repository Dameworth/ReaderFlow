package com.example.data.format

import com.example.data.format.FormatIoUtils.copyZipEntryToFile
import com.example.data.format.FormatIoUtils.hasImageExtension
import com.example.data.format.FormatIoUtils.readBytesBounded
import com.example.data.format.FormatIoUtils.resolveZipEntry
import com.example.data.format.FormatIoUtils.safeImageExtension
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Detects and extracts fixed-layout / image-heavy EPUB comic books (EPUB 3 `pre-paginated`,
 * Kindle Comic Converter, Calibre CBZ-to-EPUB, and SVG-wrapped image spines).
 */
internal object EpubComicSupport {

    private const val MAX_COMIC_PAGES = 2_000
    private const val MAX_SINGLE_ENTRY_BYTES = 32L * 1024L * 1024L
    private const val MAX_WORDS_PER_COMIC_IMAGE = 35.0
    private const val MAX_TEXT_WORDS_IF_IMAGES_ONLY = 40

    private val ignoreDotAll = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    private val manifestItemRegex = Regex("""<item\s+([^>]+)/?>""", RegexOption.IGNORE_CASE)
    private val itemRefRegex = Regex("""<itemref\s+([^>]+)/?>""", RegexOption.IGNORE_CASE)
    private val attrIdRegex = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val attrIdRefRegex = Regex("""\bidref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val attrHrefRegex = Regex("""\bhref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val attrMediaRegex = Regex("""\bmedia-type\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val attrPropertiesRegex = Regex("""\bproperties\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val renditionPrePaginatedRegex = Regex(
        """<meta[^>]+property\s*=\s*["']rendition:layout["'][^>]*>\s*pre-paginated\s*</meta>""",
        ignoreDotAll
    )
    private val fixedLayoutMetaRegex = Regex(
        """<meta[^>]+name\s*=\s*["']fixed-layout["'][^>]+content\s*=\s*["']true["']|<meta[^>]+content\s*=\s*["']true["'][^>]+name\s*=\s*["']fixed-layout["']""",
        RegexOption.IGNORE_CASE
    )
    private val comicBookTypeMetaRegex = Regex(
        """<meta[^>]+name\s*=\s*["']book-type["'][^>]+content\s*=\s*["']comic["']|<meta[^>]+content\s*=\s*["']comic["'][^>]+name\s*=\s*["']book-type["']""",
        RegexOption.IGNORE_CASE
    )
    private val spineRtlRegex = Regex(
        """<spine[^>]+page-progression-direction\s*=\s*["']rtl["']""",
        RegexOption.IGNORE_CASE
    )

    private val htmlImgSrcRegex = Regex("""<img\b[^>]*\bsrc\s*=\s*["']([^"']+)["']""", ignoreDotAll)
    private val svgImageHrefRegex = Regex(
        """<image\b[^>]*\b(?:xlink:href|href)\s*=\s*["']([^"']+)["']""",
        ignoreDotAll
    )
    private val objectDataRegex = Regex("""<object\b[^>]*\bdata\s*=\s*["']([^"']+)["']""", ignoreDotAll)

    private data class ManifestEntry(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String
    ) {
        val isImage: Boolean
            get() = mediaType.startsWith("image/", ignoreCase = true) || href.hasImageExtension()

        val isDocument: Boolean
            get() = mediaType.contains("html", ignoreCase = true) ||
                mediaType.contains("xml", ignoreCase = true) ||
                mediaType.contains("svg", ignoreCase = true) ||
                href.endsWith(".xhtml", true) ||
                href.endsWith(".html", true) ||
                href.endsWith(".htm", true) ||
                href.endsWith(".svg", true)
    }

    data class EpubComicAnalysis(
        val isComic: Boolean,
        val preferRtl: Boolean,
        val pageEntries: List<ZipEntry>
    )

    fun isRtlProgression(opfXml: String?): Boolean =
        opfXml != null && spineRtlRegex.containsMatchIn(opfXml)

    fun isFixedLayoutOpf(opfXml: String?): Boolean =
        opfXml != null && (
            renditionPrePaginatedRegex.containsMatchIn(opfXml) ||
                fixedLayoutMetaRegex.containsMatchIn(opfXml) ||
                comicBookTypeMetaRegex.containsMatchIn(opfXml)
            )

    fun analyzeComicPages(
        zip: ZipFile,
        opfXml: String?,
        baseDir: String,
        totalProseWords: Int
    ): EpubComicAnalysis {
        val isFixedLayout = isFixedLayoutOpf(opfXml)
        val preferRtl = isRtlProgression(opfXml)

        val manifestById = HashMap<String, ManifestEntry>()
        val spineEntries = mutableListOf<ManifestEntry>()

        if (opfXml != null) {
            manifestItemRegex.findAll(opfXml).forEach { match ->
                val attrs = match.groupValues[1]
                val id = attrIdRegex.find(attrs)?.groupValues?.get(1) ?: return@forEach
                val href = attrHrefRegex.find(attrs)?.groupValues?.get(1) ?: return@forEach
                val media = attrMediaRegex.find(attrs)?.groupValues?.get(1).orEmpty()
                val props = attrPropertiesRegex.find(attrs)?.groupValues?.get(1).orEmpty()
                manifestById[id] = ManifestEntry(id, href, media, props)
            }
            itemRefRegex.findAll(opfXml).forEach { match ->
                val attrs = match.groupValues[1]
                val idRef = attrIdRefRegex.find(attrs)?.groupValues?.get(1) ?: return@forEach
                manifestById[idRef]?.let { spineEntries.add(it) }
            }
        }

        val orderedImageEntries = mutableListOf<ZipEntry>()
        val seenEntryNames = HashSet<String>()

        fun addImageEntry(entry: ZipEntry) {
            if (orderedImageEntries.size >= MAX_COMIC_PAGES) return
            if (entry.isDirectory || !entry.name.hasImageExtension()) return
            if (seenEntryNames.add(entry.name)) {
                orderedImageEntries.add(entry)
            }
        }

        if (spineEntries.isNotEmpty()) {
            for (item in spineEntries) {
                if (item.isImage) {
                    resolveZipEntry(zip, baseDir, item.href)?.let(::addImageEntry)
                    continue
                }
                if (!item.isDocument) continue
                val docEntry = resolveZipEntry(zip, baseDir, item.href) ?: continue
                if (docEntry.name.endsWith(".svg", true)) {
                    val svgText = readZipEntryTextBounded(zip, docEntry) ?: continue
                    val docBaseDir = docEntry.name.substringBeforeLast('/', "")
                    extractImageHrefsFromMarkup(svgText).forEach { rawHref ->
                        resolveZipEntry(zip, docBaseDir, rawHref)?.let(::addImageEntry)
                    }
                    continue
                }
                val html = readZipEntryTextBounded(zip, docEntry) ?: continue
                val docBaseDir = docEntry.name.substringBeforeLast('/', "")
                extractImageHrefsFromMarkup(html).forEach { rawHref ->
                    resolveZipEntry(zip, docBaseDir, rawHref)?.let(::addImageEntry)
                }
            }
        } else {
            // Fallback when OPF spine is missing or empty: check HTML/XHTML files in natural order,
            // then raw images inside the archive if HTML wrappers aren't present.
            val docEntries = zip.entries().asSequence()
                .filter {
                    !it.isDirectory && !it.name.contains("__MACOSX") && (
                        it.name.endsWith(".xhtml", true) ||
                            it.name.endsWith(".html", true) ||
                            it.name.endsWith(".htm", true)
                        )
                }
                .sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.name })
                .toList()
            for (docEntry in docEntries) {
                val html = readZipEntryTextBounded(zip, docEntry) ?: continue
                val docBaseDir = docEntry.name.substringBeforeLast('/', "")
                extractImageHrefsFromMarkup(html).forEach { rawHref ->
                    resolveZipEntry(zip, docBaseDir, rawHref)?.let(::addImageEntry)
                }
            }
            if (orderedImageEntries.isEmpty()) {
                zip.entries().asSequence()
                    .filter { !it.isDirectory && !it.name.contains("__MACOSX") && it.name.hasImageExtension() }
                    .sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.name })
                    .forEach(::addImageEntry)
            }
        }

        // If spine docs referenced no local images via markup but this EPUB is declared fixed-layout
        // or has zero text, also inspect image manifest items directly in natural order.
        if (orderedImageEntries.isEmpty() && (isFixedLayout || totalProseWords < MAX_TEXT_WORDS_IF_IMAGES_ONLY)) {
            val fallbackImages = if (manifestById.isNotEmpty()) {
                manifestById.values
                    .filter { it.isImage && !it.properties.contains("cover-image", ignoreCase = true) }
                    .sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.href })
                    .mapNotNull { resolveZipEntry(zip, baseDir, it.href) }
            } else {
                zip.entries().asSequence()
                    .filter { !it.isDirectory && !it.name.contains("__MACOSX") && it.name.hasImageExtension() }
                    .sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.name })
                    .toList()
            }
            fallbackImages.forEach(::addImageEntry)
        }

        val imageCount = orderedImageEntries.size
        val avgWordsPerImage = if (imageCount > 0) totalProseWords.toDouble() / imageCount else Double.MAX_VALUE
        val isComic = when {
            imageCount == 0 -> false
            isFixedLayout -> true
            imageCount >= 2 && avgWordsPerImage <= MAX_WORDS_PER_COMIC_IMAGE -> true
            totalProseWords < MAX_TEXT_WORDS_IF_IMAGES_ONLY && imageCount >= 1 -> true
            else -> false
        }

        return EpubComicAnalysis(
            isComic = isComic,
            preferRtl = preferRtl,
            pageEntries = if (isComic) orderedImageEntries else emptyList()
        )
    }

    fun extractImageHrefsFromMarkup(markup: String): List<String> {
        val found = mutableListOf<String>()
        fun collect(regex: Regex) {
            regex.findAll(markup).forEach { match ->
                val raw = match.groupValues[1].trim()
                if (raw.isNotEmpty() &&
                    !raw.startsWith("data:", ignoreCase = true) &&
                    !raw.startsWith("http://", ignoreCase = true) &&
                    !raw.startsWith("https://", ignoreCase = true)
                ) {
                    val clean = raw.substringBefore('#').substringBefore('?')
                    if (clean.hasImageExtension()) found.add(clean)
                }
            }
        }
        collect(svgImageHrefRegex)
        collect(htmlImgSrcRegex)
        collect(objectDataRegex)
        return found.distinct()
    }

    fun extractComicPagesToCache(
        zip: ZipFile,
        pageEntries: List<ZipEntry>,
        comicsCacheDir: File,
        bookKey: String
    ): List<String> {
        val targetDir = File(comicsCacheDir, bookKey).apply { mkdirs() }
        val existing = targetDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && it.name.startsWith("page_") && it.name.hasImageExtension() }
            ?.sortedWith(compareBy(FormatParser.naturalOrderStringComparator) { it.name })
            ?.map { it.absolutePath }
            .orEmpty()
        if (existing.isNotEmpty() && existing.size == pageEntries.size) return existing

        // Clear partial/stale cache before re-extracting
        if (existing.isNotEmpty()) {
            targetDir.listFiles()?.forEach { it.delete() }
        }

        val extracted = mutableListOf<String>()
        val buffer = ByteArray(16 * 1024)
        pageEntries.take(MAX_COMIC_PAGES).forEachIndexed { idx, entry ->
            val outFile = File(targetDir, "page_${idx.toString().padStart(4, '0')}.${safeImageExtension(entry.name)}")
            if (copyZipEntryToFile(zip, entry, outFile, buffer, MAX_SINGLE_ENTRY_BYTES)) {
                extracted.add(outFile.absolutePath)
            }
        }
        return extracted
    }

    private fun readZipEntryTextBounded(zip: ZipFile, entry: ZipEntry): String? {
        if (entry.size > 4L * 1024L * 1024L) return null
        return try {
            zip.getInputStream(entry).use { input ->
                val bytes = input.readBytesBounded(4 * 1024 * 1024) ?: return null
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
