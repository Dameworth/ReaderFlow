package com.example.data.catalog

import android.util.Log
import com.example.BuildConfig
import com.example.model.BookFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class GutendexBook(
    val id: Int,
    val title: String,
    val author: String,
    val languages: List<String>,
    val downloadCount: Int,
    val subjects: List<String>,
    val epubUrl: String?,
    val textUrl: String?,
    val coverUrl: String?
) {
    val bookKey: String get() = "gutenberg_$id"
    val preferredFormat: BookFormat?
        get() = when {
            !epubUrl.isNullOrBlank() -> BookFormat.EPUB
            !textUrl.isNullOrBlank() -> BookFormat.TXT
            else -> null
        }
}

data class GutendexSearchPage(
    val count: Int,
    val books: List<GutendexBook>,
    val hasNextPage: Boolean
)

/**
 * Client for Project Gutenberg public-domain e-books via the Gutendex API
 * (`https://gutendex.com/books/`), with automatic fallback to Project Gutenberg's
 * official OPDS search feed (`https://www.gutenberg.org/ebooks/search.opds/`)
 * when the public Gutendex server is slow or times out on search queries.
 */
object GutendexClient {

    private const val TAG = "GutendexClient"
    private const val BASE_URL = "https://gutendex.com/books/"
    private const val OPDS_BASE_URL = "https://www.gutenberg.org/ebooks/search.opds/"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val GUTENDEX_SEARCH_READ_TIMEOUT_MS = 9_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024
    private const val MAX_BOOK_BYTES = 25 * 1024 * 1024L
    private const val MAX_COVER_BYTES = 4 * 1024 * 1024L
    private const val MAX_REDIRECTS = 5
    private const val MAX_CACHE_ENTRIES = 16
    private const val OPDS_PAGE_SIZE = 25

    private val ALLOWED_HOSTS = setOf(
        "gutendex.com",
        "gutenberg.org",
        "www.gutenberg.org"
    )

    private val searchCache = object : LinkedHashMap<String, GutendexSearchPage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GutendexSearchPage>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    internal fun buildGutendexSearchUrl(query: String, page: Int = 1): String {
        val safePage = page.coerceAtLeast(1)
        val trimmed = query.trim()
        return buildString {
            append(BASE_URL).append("?")
            if (trimmed.isNotBlank()) {
                // Omit languages=en on search queries: combining both causes very slow scans
                // and timeouts on the shared public gutendex.com instance.
                append("search=").append(encodeQueryParam(trimmed))
                if (safePage > 1) append("&page=").append(safePage)
            } else {
                append("languages=en")
                if (safePage > 1) append("&page=").append(safePage)
            }
        }
    }

    internal fun buildOpdsSearchUrl(query: String, page: Int = 1): String {
        val safePage = page.coerceAtLeast(1)
        val trimmed = query.trim()
        val startIndex = ((safePage - 1) * OPDS_PAGE_SIZE) + 1
        return buildString {
            append(OPDS_BASE_URL).append("?")
            if (trimmed.isNotBlank()) {
                append("query=").append(encodeQueryParam(trimmed))
            } else {
                append("sort_order=downloads")
            }
            if (startIndex > 1) append("&start_index=").append(startIndex)
        }
    }

    private fun encodeQueryParam(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    suspend fun searchBooks(query: String, page: Int = 1): Result<GutendexSearchPage> =
        withContext(Dispatchers.IO) {
            val safePage = page.coerceAtLeast(1)
            val trimmed = query.trim()
            val cacheKey = "${trimmed.lowercase()}|$safePage"
            synchronized(searchCache) {
                searchCache[cacheKey]?.let { return@withContext Result.success(it) }
            }

            // 1. Primary: Gutendex API (lean query, no languages=en bottleneck when searching)
            var primaryError: Exception? = null
            val gutendexUrl = buildGutendexSearchUrl(trimmed, safePage)
            val primaryTimeout = if (trimmed.isNotBlank()) GUTENDEX_SEARCH_READ_TIMEOUT_MS else READ_TIMEOUT_MS
            try {
                val json = httpGetText(gutendexUrl, accept = "application/json", readTimeoutMs = primaryTimeout)
                val parsed = parseSearchResponse(json)
                val sortedBooks = if (trimmed.isNotBlank()) {
                    parsed.books.sortedByDescending { book ->
                        book.languages.any { it.equals("en", ignoreCase = true) }
                    }
                } else {
                    parsed.books
                }
                val finalPage = parsed.copy(books = sortedBooks)
                synchronized(searchCache) { searchCache[cacheKey] = finalPage }
                return@withContext Result.success(finalPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                primaryError = e
                Log.w(TAG, "Gutendex search failed for '$trimmed', trying OPDS fallback: ${e.message}")
            }

            // 2. Fallback: Project Gutenberg's official OPDS Atom feed
            try {
                val opdsUrl = buildOpdsSearchUrl(trimmed, safePage)
                val xml = httpGetText(
                    urlStr = opdsUrl,
                    accept = "application/atom+xml, application/xml, text/xml",
                    readTimeoutMs = READ_TIMEOUT_MS
                )
                val fallbackPage = parseOpdsResponse(xml)
                synchronized(searchCache) { searchCache[cacheKey] = fallbackPage }
                Result.success(fallbackPage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "OPDS fallback also failed for '$trimmed'", e)
                val message = when {
                    e is SocketTimeoutException || primaryError is SocketTimeoutException ->
                        "Book catalog took too long to respond. Please try again."
                    else -> e.localizedMessage
                        ?: primaryError.localizedMessage
                        ?: "Unable to reach the free book catalog."
                }
                Result.failure(IOException(message, e))
            }
        }

    suspend fun downloadBookFile(
        book: GutendexBook,
        destDir: File
    ): Result<Pair<File, BookFormat>> = withContext(Dispatchers.IO) {
        val format = book.preferredFormat
            ?: return@withContext Result.failure(IllegalStateException("No readable format available for this title."))
        val sourceUrl = (if (format == BookFormat.EPUB) book.epubUrl else book.textUrl)
            ?: return@withContext Result.failure(IllegalStateException("Missing download link."))

        if (!isAllowedHttpsUrl(sourceUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Unsupported download URL."))
        }

        destDir.mkdirs()
        val ext = format.name.lowercase()
        val destFile = File(destDir, "${book.bookKey}.$ext")
        val tempFile = File(destDir, "${book.bookKey}.tmp")

        try {
            val ok = downloadHttpsToFile(sourceUrl, tempFile, MAX_BOOK_BYTES)
            if (!ok || tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("Download failed or file exceeded size limit."))
            }
            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(destFile to format)
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Log.w(TAG, "Failed downloading Gutenberg book ${book.id}", e)
            Result.failure(e)
        }
    }

    suspend fun downloadCoverImage(book: GutendexBook, coversDir: File): String? =
        withContext(Dispatchers.IO) {
            val coverUrl = book.coverUrl?.takeIf(::isAllowedHttpsUrl) ?: return@withContext null
            coversDir.mkdirs()
            val dest = File(coversDir, "${book.bookKey}.jpg")
            val temp = File(coversDir, "${book.bookKey}_cover.tmp")
            return@withContext try {
                val ok = downloadHttpsToFile(coverUrl, temp, MAX_COVER_BYTES)
                if (ok && temp.length() > 0L) {
                    if (dest.exists()) dest.delete()
                    if (!temp.renameTo(dest)) {
                        temp.copyTo(dest, overwrite = true)
                        temp.delete()
                    }
                    dest.absolutePath
                } else {
                    temp.delete()
                    null
                }
            } catch (e: CancellationException) {
                temp.delete()
                throw e
            } catch (e: Exception) {
                temp.delete()
                Log.w(TAG, "Failed downloading cover for ${book.id}: ${e.message}")
                null
            }
        }

    internal fun parseSearchResponse(rawJson: String): GutendexSearchPage {
        val root = JSONObject(rawJson)
        val count = root.optInt("count", 0)
        val hasNext = !root.isNull("next") && root.optString("next").isNotBlank()
        val resultsArray = root.optJSONArray("results") ?: return GutendexSearchPage(count, emptyList(), false)

        val books = mutableListOf<GutendexBook>()
        for (i in 0 until resultsArray.length()) {
            val obj = resultsArray.optJSONObject(i) ?: continue
            val id = obj.optInt("id", -1)
            val title = obj.optString("title", "").trim()
            if (id <= 0 || title.isBlank()) continue

            val authorsArr = obj.optJSONArray("authors")
            val authorNames = buildList {
                if (authorsArr != null) {
                    for (j in 0 until authorsArr.length()) {
                        val a = authorsArr.optJSONObject(j) ?: continue
                        val rawName = a.optString("name", "").trim()
                        if (rawName.isNotBlank()) add(formatAuthorName(rawName))
                    }
                }
            }
            val author = authorNames.joinToString(", ").ifBlank { "Unknown Author" }

            val langsArr = obj.optJSONArray("languages")
            val languages = buildList {
                if (langsArr != null) {
                    for (j in 0 until langsArr.length()) {
                        val l = langsArr.optString(j, "").trim()
                        if (l.isNotBlank()) add(l)
                    }
                }
            }

            val subjectsArr = obj.optJSONArray("subjects")
            val subjects = buildList {
                if (subjectsArr != null) {
                    for (j in 0 until minOf(subjectsArr.length(), 4)) {
                        val s = subjectsArr.optString(j, "").trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
            }

            val formatsObj = obj.optJSONObject("formats")
            val epubUrl = pickFormatUrl(formatsObj, listOf("application/epub+zip"))
            val textUrl = pickFormatUrl(
                formatsObj,
                listOf("text/plain; charset=utf-8", "text/plain; charset=us-ascii", "text/plain")
            )
            val coverUrl = pickFormatUrl(formatsObj, listOf("image/jpeg"))

            if (epubUrl == null && textUrl == null) continue

            books.add(
                GutendexBook(
                    id = id,
                    title = title,
                    author = author,
                    languages = languages,
                    downloadCount = obj.optInt("download_count", 0),
                    subjects = subjects,
                    epubUrl = epubUrl,
                    textUrl = textUrl,
                    coverUrl = coverUrl
                )
            )
        }
        return GutendexSearchPage(count = count, books = books, hasNextPage = hasNext)
    }

    internal fun parseOpdsResponse(rawXml: String): GutendexSearchPage {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser().apply {
            setInput(StringReader(rawXml))
        }

        val books = mutableListOf<GutendexBook>()
        var hasNextPage = false
        var inEntry = false
        var inAuthor = false
        var currentTag: String? = null

        var entryId: Int = -1
        var title = ""
        val authors = mutableListOf<String>()
        var epubUrl: String? = null
        var textUrl: String? = null
        var coverUrl: String? = null
        var downloads = 0
        var contentText = ""
        val subjects = mutableListOf<String>()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase()
                    currentTag = tag
                    when {
                        tag == "entry" -> {
                            inEntry = true
                            entryId = -1
                            title = ""
                            authors.clear()
                            epubUrl = null
                            textUrl = null
                            coverUrl = null
                            downloads = 0
                            contentText = ""
                            subjects.clear()
                        }
                        inEntry && tag == "author" -> inAuthor = true
                        tag == "link" -> {
                            val rel = parser.getAttributeValue(null, "rel").orEmpty()
                            val href = parser.getAttributeValue(null, "href").orEmpty().trim()
                            val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                            if (!inEntry) {
                                if (rel.equals("next", ignoreCase = true) && href.isNotBlank()) {
                                    hasNextPage = true
                                }
                            } else if (href.isNotBlank()) {
                                val resolved = resolveGutenbergHttpsUrl(href)
                                if (resolved != null) {
                                    if (entryId <= 0) {
                                        extractGutenbergId(resolved)?.let { entryId = it }
                                    }
                                    when {
                                        type.startsWith("application/epub+zip") && epubUrl == null -> {
                                            epubUrl = resolved
                                        }
                                        type.startsWith("text/plain") && !resolved.endsWith(".zip") && textUrl == null -> {
                                            textUrl = resolved
                                        }
                                        (rel.contains("image") || rel.contains("thumbnail")) &&
                                            type.startsWith("image/") && coverUrl == null -> {
                                            coverUrl = resolved
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty()
                    if (inEntry && text.isNotBlank()) {
                        when (currentTag) {
                            "id" -> extractGutenbergId(text)?.let { entryId = it }
                            "title" -> if (!inAuthor) title += text
                            "name" -> if (inAuthor) authors.add(formatAuthorName(text.trim()))
                            "content" -> {
                                contentText += text
                                DOWNLOADS_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                                    downloads = it
                                }
                            }
                            "summary" -> {
                                if (downloads == 0) {
                                    DOWNLOADS_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                                        downloads = it
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase()
                    when (tag) {
                        "author" -> inAuthor = false
                        "entry" -> {
                            inEntry = false
                            val cleanTitle = title.replace(WHITESPACE_REGEX, " ").trim()
                            if (entryId > 0 && cleanTitle.isNotBlank()) {
                                val inferredAuthor = if (authors.isEmpty() && contentText.isNotBlank()) {
                                    contentText.lines()
                                        .map { it.trim() }
                                        .firstOrNull { line ->
                                            line.isNotBlank() && !DOWNLOADS_REGEX.matches(line)
                                        }
                                        ?.let(::formatAuthorName)
                                } else null
                                val resolvedEpub = epubUrl
                                    ?: "https://www.gutenberg.org/ebooks/$entryId.epub3.images"
                                val resolvedCover = coverUrl
                                    ?: "https://www.gutenberg.org/cache/epub/$entryId/pg$entryId.cover.medium.jpg"
                                books.add(
                                    GutendexBook(
                                        id = entryId,
                                        title = cleanTitle,
                                        author = authors.joinToString(", ").ifBlank { inferredAuthor ?: "Unknown Author" },
                                        languages = listOf("en"),
                                        downloadCount = downloads,
                                        subjects = subjects.toList(),
                                        epubUrl = resolvedEpub,
                                        textUrl = textUrl,
                                        coverUrl = resolvedCover
                                    )
                                )
                            }
                        }
                    }
                    if (currentTag == tag) currentTag = null
                }
            }
            eventType = parser.next()
        }
        return GutendexSearchPage(count = books.size, books = books, hasNextPage = hasNextPage)
    }

    private fun extractGutenbergId(raw: String): Int? =
        GUTENBERG_ID_REGEX.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private fun resolveGutenbergHttpsUrl(rawHref: String): String? {
        return try {
            val base = URI("https://www.gutenberg.org/")
            val resolved = base.resolve(rawHref.trim())
            val httpsStr = if (resolved.scheme.equals("http", ignoreCase = true)) {
                "https://" + resolved.rawAuthority + resolved.rawPath +
                    (if (!resolved.rawQuery.isNullOrBlank()) "?${resolved.rawQuery}" else "")
            } else {
                resolved.toString()
            }
            httpsStr.takeIf(::isAllowedHttpsUrl)
        } catch (_: Exception) {
            null
        }
    }

    internal fun formatAuthorName(raw: String): String {
        val parts = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
        return if (parts.size == 2) "${parts[1]} ${parts[0]}" else raw.trim()
    }

    internal fun isAllowedHttpsUrl(rawUrl: String): Boolean {
        return try {
            val uri = URI(rawUrl.trim())
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            host in ALLOWED_HOSTS || host.endsWith(".gutenberg.org")
        } catch (_: Exception) {
            false
        }
    }

    private fun pickFormatUrl(formats: JSONObject?, keys: List<String>): String? {
        if (formats == null) return null
        for (k in keys) {
            val candidate = formats.optString(k, "").trim()
            if (candidate.isNotBlank() && isAllowedHttpsUrl(candidate)) return candidate
        }
        val iter = formats.keys()
        while (iter.hasNext()) {
            val key = iter.next()
            if (keys.any { key.startsWith(it, ignoreCase = true) }) {
                val candidate = formats.optString(key, "").trim()
                if (candidate.isNotBlank() && isAllowedHttpsUrl(candidate) && !candidate.endsWith(".zip")) {
                    return candidate
                }
            }
        }
        return null
    }

    private fun openValidatedConnection(
        urlStr: String,
        accept: String,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): HttpURLConnection {
        var current = urlStr
        repeat(MAX_REDIRECTS) {
            if (!isAllowedHttpsUrl(current)) {
                throw IOException("Blocked unsupported catalog URL.")
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "FlowReader/${BuildConfig.VERSION_NAME} (Android)")
            }
            val code = conn.responseCode
            if (code in 301..308 && code != 304) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("Empty redirect from book catalog.")
                current = URI(current).resolve(location).toString()
            } else {
                if (code in 200..299) return conn
                conn.disconnect()
                throw IOException("Book catalog returned HTTP $code.")
            }
        }
        throw IOException("Too many redirects from book catalog.")
    }

    private fun httpGetText(
        urlStr: String,
        accept: String,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): String {
        val conn = openValidatedConnection(urlStr, accept, readTimeoutMs)
        return try {
            val declaredLen = conn.contentLengthLong
            if (declaredLen > MAX_JSON_BYTES) {
                throw IOException("Catalog response exceeded size limit.")
            }
            BufferedInputStream(conn.inputStream).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_JSON_BYTES) {
                        throw IOException("Catalog response exceeded size limit.")
                    }
                    out.write(buf, 0, read)
                }
                out.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadHttpsToFile(urlStr: String, destFile: File, maxBytes: Long): Boolean {
        val conn = try {
            openValidatedConnection(urlStr, "*/*")
        } catch (e: IOException) {
            Log.w(TAG, "Download open failed: ${e.message}")
            return false
        }
        return try {
            val declaredLen = conn.contentLengthLong
            if (declaredLen > maxBytes) return false
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) return false
                        output.write(buf, 0, read)
                    }
                }
            }
            true
        } finally {
            conn.disconnect()
        }
    }

    private val GUTENBERG_ID_REGEX = Regex("""/ebooks/(\d+)""")
    private val DOWNLOADS_REGEX = Regex("""(\d+)\s+downloads?""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")
}
