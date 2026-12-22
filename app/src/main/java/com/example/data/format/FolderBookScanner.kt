package com.example.data.format

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class ScannedEntryKind {
    SUPPORTED,
    UNSUPPORTED_ARCHIVE,
    IGNORED
}

data class ScannedBookFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val format: BookFormat,
    val relativeFolder: String
)

data class FolderScanResult(
    val files: List<ScannedBookFile>,
    val unsupportedCount: Int,
    val directoriesVisited: Int,
    val hitSafetyLimit: Boolean
)

/**
 * Recursively discovers supported e-book and comic files inside a Storage Access Framework
 * directory tree (`ACTION_OPEN_DOCUMENT_TREE`) with zero broad storage permissions.
 *
 * Uses iterative traversal over `DocumentsContract` directly (no `DocumentFile` overhead),
 * skips hidden/system directories, guards against directory cycles, and supports cooperative
 * coroutine cancellation.
 */
object FolderBookScanner {

    private const val MAX_DIRECTORIES = 2_000
    private val UNSUPPORTED_ARCHIVE_EXTENSIONS = setOf(
        "cbr", "rar", "cb7", "7z", "kfx", "lit", "chm", "djvu", "djv"
    )
    private val IGNORED_FILES = setOf("thumbs.db", "desktop.ini", "folder.jpg", "cover.jpg")

    private val CHILD_PROJECTION = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE
    )

    fun shouldSkipDirectory(name: String?): Boolean {
        val clean = name?.trim().orEmpty()
        if (clean.isEmpty()) return true
        if (clean.startsWith('.')) return true
        return clean.equals("__MACOSX", ignoreCase = true)
    }

    fun classifyDocument(
        displayName: String?,
        mimeType: String?
    ): Pair<ScannedEntryKind, BookFormat?> {
        val cleanName = displayName?.trim().orEmpty()
        if (cleanName.isEmpty() || cleanName.startsWith('.')) {
            return ScannedEntryKind.IGNORED to null
        }
        val lowerName = cleanName.lowercase(Locale.ROOT)
        if (lowerName in IGNORED_FILES) {
            return ScannedEntryKind.IGNORED to null
        }

        if (lowerName.endsWith(".fb2.zip")) {
            return ScannedEntryKind.SUPPORTED to BookFormat.FB2
        }

        val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in UNSUPPORTED_ARCHIVE_EXTENSIONS) {
            return ScannedEntryKind.UNSUPPORTED_ARCHIVE to null
        }

        BookFormat.fromFileName(cleanName)?.let { return ScannedEntryKind.SUPPORTED to it }

        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        val fromMime = when {
            mime.contains("epub") -> BookFormat.EPUB
            mime == "application/pdf" -> BookFormat.PDF
            mime == "application/vnd.comicbook+zip" || mime == "application/x-cbz" -> BookFormat.CBZ
            mime == "application/x-cbt" -> BookFormat.CBT
            mime.contains("mobipocket") || mime == "application/x-mobi8-ebook" -> BookFormat.MOBI
            mime.contains("kindle") || mime.contains("amazon.ebook") -> BookFormat.AZW3
            mime == "application/vnd.palm" -> BookFormat.PDB
            mime == "application/x-fictionbook+xml" -> BookFormat.FB2
            mime.contains("wordprocessingml.document") -> BookFormat.DOCX
            mime.contains("opendocument.text") -> BookFormat.ODT
            else -> null
        }
        return if (fromMime != null) {
            ScannedEntryKind.SUPPORTED to fromMime
        } else {
            ScannedEntryKind.IGNORED to null
        }
    }

    fun resolveTreeFolderName(context: Context, treeUri: Uri): String {
        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Throwable) {
            return "Selected folder"
        }
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val queried = try {
            context.contentResolver.query(
                rootDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
        return queried?.takeIf { it.isNotBlank() }
            ?: rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Selected folder" }
    }

    suspend fun scanTree(
        context: Context,
        treeUri: Uri,
        onDirectoryVisited: ((folderName: String, foundSoFar: Int) -> Unit)? = null
    ): FolderScanResult = withContext(Dispatchers.IO) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val resolver = context.contentResolver
        val queue = ArrayDeque<Pair<String, String>>()
        val visited = HashSet<String>()
        val discovered = ArrayList<ScannedBookFile>()
        var unsupportedCount = 0
        var dirsVisited = 0
        var hitLimit = false

        queue.addLast(rootDocId to "")
        visited.add(rootDocId)

        while (queue.isNotEmpty()) {
            coroutineContext.ensureActive()
            if (dirsVisited >= MAX_DIRECTORIES) {
                hitLimit = true
                break
            }

            val (currentDocId, relativePath) = queue.removeFirst()
            dirsVisited++
            val currentLabel = relativePath.substringAfterLast('/').ifBlank {
                rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "folder" }
            }
            onDirectoryVisited?.invoke(currentLabel, discovered.size)

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
            try {
                resolver.query(childrenUri, CHILD_PROJECTION, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    if (idIdx < 0) return@use

                    while (cursor.moveToNext()) {
                        coroutineContext.ensureActive()
                        val childId = cursor.getString(idIdx) ?: continue
                        val childName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        val childMime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                        val childSize = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        } else 0L

                        if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (!shouldSkipDirectory(childName) && visited.add(childId)) {
                                val nextRel = if (relativePath.isEmpty()) {
                                    childName.orEmpty().trim()
                                } else {
                                    "$relativePath/${childName.orEmpty().trim()}"
                                }
                                queue.addLast(childId to nextRel)
                            }
                            continue
                        }

                        val (kind, format) = classifyDocument(childName, childMime)
                        when (kind) {
                            ScannedEntryKind.SUPPORTED -> {
                                if (format != null && !childName.isNullOrBlank()) {
                                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                    discovered.add(
                                        ScannedBookFile(
                                            uri = docUri,
                                            displayName = childName,
                                            sizeBytes = childSize,
                                            format = format,
                                            relativeFolder = relativePath
                                        )
                                    )
                                }
                            }
                            ScannedEntryKind.UNSUPPORTED_ARCHIVE -> unsupportedCount++
                            ScannedEntryKind.IGNORED -> Unit
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Skip unreadable/restricted subfolder without failing the entire import
            }
        }

        discovered.sortWith(
            compareBy(
                { it.relativeFolder.lowercase(Locale.ROOT) },
                { it.displayName.lowercase(Locale.ROOT) }
            )
        )

        FolderScanResult(
            files = discovered,
            unsupportedCount = unsupportedCount,
            directoriesVisited = dirsVisited,
            hitSafetyLimit = hitLimit
        )
    }
}
