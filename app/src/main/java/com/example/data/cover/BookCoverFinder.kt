package com.example.data.cover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max

data class CoverCandidate(
    val id: String,
    val imageUrl: String,
    val title: String,
    val author: String,
    val source: String
)

/**
 * Handles custom book cover uploads (via zero-permission Android Photo Picker),
 * safe bitmap downsampling/orientation handling, and free public online cover lookup
 * using Open Library Covers API and Google Books public Volumes API (no API keys required).
 */
class BookCoverFinder(context: Context) {

    private val appContext = context.applicationContext
    private val coversDir = File(appContext.filesDir, "covers").apply { mkdirs() }

    suspend fun searchFreeCovers(title: String, author: String): List<CoverCandidate> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        if (cleanTitle.isBlank()) return@withContext emptyList()
        val cleanAuthor = cleanQuery(author).takeUnless {
            it.equals("imported author", ignoreCase = true) ||
                it.equals("unknown", ignoreCase = true) ||
                it.equals("unknown author", ignoreCase = true)
        }.orEmpty()

        val results = mutableListOf<CoverCandidate>()
        val seenUrls = mutableSetOf<String>()

        fun addCandidate(candidate: CoverCandidate) {
            if (candidate.imageUrl.startsWith("https://") && seenUrls.add(candidate.imageUrl)) {
                results.add(candidate)
            }
        }

        // 1. Query Open Library and Google Books concurrently for faster cover lookup
        coroutineScope {
            val openLibDeferred = async {
                safeFetchCandidates("Open Library") { fetchOpenLibraryCandidates(cleanTitle, cleanAuthor) }
            }
            val googleDeferred = async {
                safeFetchCandidates("Google Books") { fetchGoogleBooksCandidates(cleanTitle, cleanAuthor) }
            }
            openLibDeferred.await().forEach(::addCandidate)
            googleDeferred.await().forEach(::addCandidate)
        }

        // If author-scoped search yielded nothing, retry concurrently with title only
        if (results.isEmpty() && cleanAuthor.isNotBlank()) {
            coroutineScope {
                val openLibDeferred = async {
                    safeFetchCandidates("Open Library") { fetchOpenLibraryCandidates(cleanTitle, "") }
                }
                val googleDeferred = async {
                    safeFetchCandidates("Google Books") { fetchGoogleBooksCandidates(cleanTitle, "") }
                }
                openLibDeferred.await().forEach(::addCandidate)
                googleDeferred.await().forEach(::addCandidate)
            }
        }

        results.take(12)
    }

    private suspend inline fun safeFetchCandidates(
        sourceName: String,
        crossinline block: () -> List<CoverCandidate>
    ): List<CoverCandidate> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.w(TAG, "$sourceName cover search failed: ${e.message}")
        emptyList()
    }

    private fun fetchOpenLibraryCandidates(title: String, author: String): List<CoverCandidate> {
        val encTitle = URLEncoder.encode(title, "UTF-8")
        val urlStr = buildString {
            append("https://openlibrary.org/search.json?title=").append(encTitle)
            if (author.isNotBlank()) {
                append("&author=").append(URLEncoder.encode(author, "UTF-8"))
            }
            append("&fields=title,author_name,cover_i,edition_key&limit=8")
        }
        val body = httpGetText(urlStr) ?: return emptyList()
        val root = JSONObject(body)
        val docs = root.optJSONArray("docs") ?: return emptyList()
        val list = mutableListOf<CoverCandidate>()
        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val coverId = doc.optLong("cover_i", -1L)
            if (coverId <= 0L) continue
            val docTitle = doc.optString("title", title).ifBlank { title }
            val authorsArr = doc.optJSONArray("author_name")
            val docAuthor = if (authorsArr != null && authorsArr.length() > 0) {
                authorsArr.optString(0, author)
            } else author
            val imageUrl = "https://covers.openlibrary.org/b/id/${coverId}-L.jpg?default=false"
            list.add(
                CoverCandidate(
                    id = "ol_$coverId",
                    imageUrl = imageUrl,
                    title = docTitle,
                    author = docAuthor,
                    source = "Open Library"
                )
            )
        }
        return list
    }

    private fun fetchGoogleBooksCandidates(title: String, author: String): List<CoverCandidate> {
        val rawQuery = buildString {
            append("intitle:").append(title)
            if (author.isNotBlank()) {
                append("+inauthor:").append(author)
            }
        }
        val encQuery = URLEncoder.encode(rawQuery, "UTF-8")
        val urlStr = "https://www.googleapis.com/books/v1/volumes?q=$encQuery&printType=books&maxResults=8"
        val body = httpGetText(urlStr) ?: return emptyList()
        val root = JSONObject(body)
        val items = root.optJSONArray("items") ?: return emptyList()
        val list = mutableListOf<CoverCandidate>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id", "gb_$i")
            val info = item.optJSONObject("volumeInfo") ?: continue
            val imageLinks = info.optJSONObject("imageLinks") ?: continue
            val rawUrl = imageLinks.optString("thumbnail")
                .ifBlank { imageLinks.optString("smallThumbnail") }
                .trim()
            if (rawUrl.isBlank()) continue
            val safeUrl = rawUrl
                .replaceFirst("http://", "https://")
                .replace("&edge=curl", "")
            val docTitle = info.optString("title", title).ifBlank { title }
            val authorsArr = info.optJSONArray("authors")
            val docAuthor = if (authorsArr != null && authorsArr.length() > 0) {
                authorsArr.optString(0, author)
            } else author
            list.add(
                CoverCandidate(
                    id = "gb_$id",
                    imageUrl = safeUrl,
                    title = docTitle,
                    author = docAuthor,
                    source = "Google Books"
                )
            )
        }
        return list
    }

    suspend fun downloadAndSaveCover(bookKey: String, imageUrl: String): Result<String> = withContext(Dispatchers.IO) {
        if (!imageUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS cover URLs are allowed."))
        }
        try {
            val bytes = httpGetBytes(imageUrl)
                ?: return@withContext Result.failure(IllegalStateException("Could not download cover image."))
            if (bytes.size < 512) {
                return@withContext Result.failure(IllegalStateException("Cover image was empty or missing."))
            }
            val bitmap = decodeSampledBitmap(bytes, MAX_COVER_WIDTH, MAX_COVER_HEIGHT)
                ?: return@withContext Result.failure(IllegalStateException("Downloaded file is not a valid image."))
            if (bitmap.width < 80 || bitmap.height < 100) {
                bitmap.recycle()
                return@withContext Result.failure(IllegalStateException("Cover image resolution is too small."))
            }
            val savedPath = writeCoverBitmap(bookKey, bitmap)
            bitmap.recycle()
            Result.success(savedPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun saveCoverFromUri(bookKey: String, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                readBytesCapped(stream, MAX_UPLOAD_BYTES)
            } ?: return@withContext Result.failure(IllegalStateException("Could not read selected image."))
            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Selected image file is empty."))
            }
            val decoded = decodeSampledBitmap(bytes, MAX_COVER_WIDTH, MAX_COVER_HEIGHT)
                ?: return@withContext Result.failure(IllegalStateException("Unsupported image format."))
            val oriented = applyExifOrientation(bytes, decoded)
            val savedPath = writeCoverBitmap(bookKey, oriented)
            if (oriented !== decoded) decoded.recycle()
            oriented.recycle()
            Result.success(savedPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun deleteCoverIfManaged(coverPath: String?) {
        if (coverPath.isNullOrBlank()) return
        try {
            val file = File(coverPath)
            if (file.exists() && file.parentFile?.canonicalPath == coversDir.canonicalPath) {
                file.delete()
            }
        } catch (_: Throwable) {}
    }

    private fun writeCoverBitmap(bookKey: String, source: Bitmap): String {
        val safeKey = bookKey.replace(safeKeyRegex, "_").take(64)
        val outFile = File(coversDir, "${safeKey}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            source.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        return outFile.absolutePath
    }

    private fun decodeSampledBitmap(bytes: ByteArray, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        var inSampleSize = 1
        while (origW / inSampleSize > reqW * 2 || origH / inSampleSize > reqH * 2) {
            inSampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        ) ?: return null

        // Final crisp downscale if still larger than target
        val scale = minOf(
            1f,
            reqW.toFloat() / decoded.width.toFloat(),
            reqH.toFloat() / decoded.height.toFloat()
        )
        return if (scale < 0.99f) {
            val w = max(1, (decoded.width * scale).toInt())
            val h = max(1, (decoded.height * scale).toInt())
            val scaled = Bitmap.createScaledBitmap(decoded, w, h, true)
            if (scaled !== decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
    }

    private fun applyExifOrientation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        return try {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) bitmap
            else {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun httpGetText(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "FlowReader-Android/${BuildConfig.VERSION_NAME}")
                instanceFollowRedirects = true
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpGetBytes(initialUrl: String): ByteArray? {
        var currentUrl = initialUrl
        for (hop in 0..3) {
            if (!currentUrl.startsWith("https://")) return null
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "FlowReader-Android/${BuildConfig.VERSION_NAME}")
                    instanceFollowRedirects = false
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    currentUrl = when {
                        loc.startsWith("https://") -> loc
                        loc.startsWith("http://") -> loc.replaceFirst("http://", "https://")
                        else -> return null
                    }
                    continue
                }
                if (code in 200..299) {
                    return conn.inputStream.use { readBytesCapped(it, MAX_UPLOAD_BYTES) }
                }
                return null
            } finally {
                conn?.disconnect()
            }
        }
        return null
    }

    internal fun cleanQuery(raw: String): String = raw
        .replace(issueNumberRegex, "")
        .replace(parensRegex, "")
        .replace(whitespaceRegex, " ")
        .trim()

    private fun readBytesCapped(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val buffered = BufferedInputStream(input, 16 * 1024)
        val out = ByteArrayOutputStream(32 * 1024)
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = buffered.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("Image is too large (max 15 MB).")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val TAG = "BookCoverFinder"
        const val MAX_COVER_WIDTH = 900
        const val MAX_COVER_HEIGHT = 1350
        const val MAX_UPLOAD_BYTES = 15 * 1024 * 1024
        val safeKeyRegex = Regex("[^A-Za-z0-9_-]")
        val issueNumberRegex = Regex("#\\d+")
        val parensRegex = Regex("\\([^)]*\\)")
        val whitespaceRegex = Regex("\\s+")
    }
}
