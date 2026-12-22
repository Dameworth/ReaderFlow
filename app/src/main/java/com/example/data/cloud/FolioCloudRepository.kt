package com.example.data.cloud

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.BookEntity
import com.example.model.BookFormat
import com.example.model.BookmarkDoc
import com.example.model.BookmarkEntity
import com.example.model.ReaderSettings
import com.example.model.ReadingProgressDoc
import com.example.model.ReadingStatus
import com.example.model.ShelfColorKey
import com.example.model.ShelfDoc
import com.example.model.ShelfEntity
import com.example.model.UserProfileDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FolioCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before syncing." }
        return uid
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(SANITIZE_ID_REGEX, "_").take(120).ifBlank { "item_default" }

    private fun deviceDisplayName(): String {
        val model = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
            .joinToString(" ")
            .replaceFirstChar { it.uppercase() }
            .trim()
        return model.take(78).ifBlank { "Android device" }
    }

    // --- Real-time Observation Flows ---

    fun observeProfile(userId: String): Flow<UserProfileDoc?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfileDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeProgress(userId: String): Flow<List<ReadingProgressDoc>> = flow {
        val path = "users/$userId/progress"
        emitAll(
            db.collection("users").document(userId).collection("progress")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ReadingProgressDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeShelves(userId: String): Flow<List<ShelfDoc>> = flow {
        val path = "users/$userId/shelves"
        emitAll(
            db.collection("users").document(userId).collection("shelves")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ShelfDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBookmarks(userId: String): Flow<List<BookmarkDoc>> = flow {
        val path = "users/$userId/bookmarks"
        emitAll(
            db.collection("users").document(userId).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BookmarkDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- Mutations (Result<Unit>, FieldValue.serverTimestamp(), null stripping) ---

    suspend fun upsertProfileSettings(settings: ReaderSettings, displayName: String?): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }

            if (existing.exists()) {
                val updatePayload = mutableMapOf<String, Any>(
                    "themeMode" to settings.themeMode.name,
                    "fontFamily" to settings.fontFamily.name,
                    "fontSizeSp" to settings.fontSizeSp.coerceIn(13, 30).toLong(),
                    "lineHeightScale" to settings.lineHeightScale.coerceIn(1.2f, 2.2f).toDouble(),
                    "marginMode" to settings.marginMode.name,
                    "autoCoverDisplay" to settings.autoCoverDisplay,
                    "comicRtl" to settings.comicRtl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeName != null) updatePayload["displayName"] = safeName
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "themeMode" to settings.themeMode.name,
                    "fontFamily" to settings.fontFamily.name,
                    "fontSizeSp" to settings.fontSizeSp.coerceIn(13, 30).toLong(),
                    "lineHeightScale" to settings.lineHeightScale.coerceIn(1.2f, 2.2f).toDouble(),
                    "marginMode" to settings.marginMode.name,
                    "autoCoverDisplay" to settings.autoCoverDisplay,
                    "comicRtl" to settings.comicRtl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeName != null) createPayload["displayName"] = safeName
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pushReadingProgress(book: BookEntity): Result<Unit> {
        var docPath = "users/unauthenticated/progress/${book.bookKey}"
        return try {
            val uid = requireUserId()
            val safeKey = sanitizeId(book.bookKey)
            docPath = "users/$uid/progress/$safeKey"
            val docRef = db.collection("users").document(uid)
                .collection("progress").document(safeKey)

            val existing = docRef.get().await()
            val safeTitle = book.title.trim().take(200).ifBlank { "Untitled" }
            val safeAuthor = book.author.trim().take(120).ifBlank { "Unknown" }
            val safeFormat = BookFormat.fromNameSafe(book.format).name
            val safeStatus = ReadingStatus.fromNameSafe(book.readingStatus).name
            val safeShelf = book.shelfId?.let { sanitizeId(it) }?.takeIf { it.isNotBlank() }
            val safeTotal = book.totalPages.coerceIn(1, 50000).toLong()
            val safePage = book.currentPage.coerceIn(0, 50000).toLong()
            val safeChapter = book.currentChapter.coerceIn(0, 50000).toLong()
            val safePercent = book.progressPercent.coerceIn(0.0, 100.0)
            val device = book.lastDeviceName.ifBlank { deviceDisplayName() }.take(80)

            if (existing.exists()) {
                val updateMap = mutableMapOf<String, Any>(
                    "title" to safeTitle,
                    "author" to safeAuthor,
                    "format" to safeFormat,
                    "currentChapter" to safeChapter,
                    "currentPage" to safePage,
                    "totalPages" to safeTotal,
                    "progressPercent" to safePercent,
                    "readingStatus" to safeStatus,
                    "favorite" to book.favorite,
                    "lastDeviceName" to device,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeShelf != null) {
                    updateMap["shelfId"] = safeShelf
                } else {
                    updateMap["shelfId"] = FieldValue.delete()
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "bookKey" to safeKey,
                    "title" to safeTitle,
                    "author" to safeAuthor,
                    "format" to safeFormat,
                    "currentChapter" to safeChapter,
                    "currentPage" to safePage,
                    "totalPages" to safeTotal,
                    "progressPercent" to safePercent,
                    "readingStatus" to safeStatus,
                    "favorite" to book.favorite,
                    "lastDeviceName" to device,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeShelf != null) {
                    createMap["shelfId"] = safeShelf
                }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReadingProgress(bookKey: String): Result<Unit> {
        var docPath = "users/unauthenticated/progress/$bookKey"
        return try {
            val uid = requireUserId()
            val safeKey = sanitizeId(bookKey)
            docPath = "users/$uid/progress/$safeKey"
            db.collection("users").document(uid)
                .collection("progress").document(safeKey)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertShelf(shelf: ShelfEntity): Result<Unit> {
        var docPath = "users/unauthenticated/shelves/${shelf.shelfId}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(shelf.shelfId)
            docPath = "users/$uid/shelves/$safeId"
            val docRef = db.collection("users").document(uid)
                .collection("shelves").document(safeId)
            val existing = docRef.get().await()
            val safeName = shelf.name.trim().take(40).ifBlank { "Shelf" }
            val safeColor = ShelfColorKey.fromNameSafe(shelf.colorKey).name
            val safeOrder = shelf.sortOrder.coerceIn(0, 1000).toLong()

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "colorKey" to safeColor,
                        "sortOrder" to safeOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "colorKey" to safeColor,
                        "sortOrder" to safeOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteShelf(shelfId: String): Result<Unit> {
        var docPath = "users/unauthenticated/shelves/$shelfId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(shelfId)
            docPath = "users/$uid/shelves/$safeId"
            db.collection("users").document(uid)
                .collection("shelves").document(safeId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertBookmark(bookmark: BookmarkEntity): Result<Unit> {
        var docPath = "users/unauthenticated/bookmarks/${bookmark.bookmarkId}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(bookmark.bookmarkId)
            val safeBookKey = sanitizeId(bookmark.bookKey)
            docPath = "users/$uid/bookmarks/$safeId"
            val docRef = db.collection("users").document(uid)
                .collection("bookmarks").document(safeId)
            val existing = docRef.get().await()
            val safeLabel = bookmark.label.trim().take(160).ifBlank { "Page ${bookmark.pageIndex + 1}" }

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "label" to safeLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "bookKey" to safeBookKey,
                        "chapterIndex" to bookmark.chapterIndex.coerceIn(0, 50000).toLong(),
                        "pageIndex" to bookmark.pageIndex.coerceIn(0, 50000).toLong(),
                        "label" to safeLabel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(bookmarkId: String): Result<Unit> {
        var docPath = "users/unauthenticated/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(bookmarkId)
            docPath = "users/$uid/bookmarks/$safeId"
            db.collection("users").document(uid)
                .collection("bookmarks").document(safeId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val SANITIZE_ID_REGEX = Regex("[^a-zA-Z0-9_\\-]")
    }
}
