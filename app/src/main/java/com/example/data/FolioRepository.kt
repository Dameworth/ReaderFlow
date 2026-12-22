package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.data.catalog.GutendexBook
import com.example.data.catalog.GutendexClient
import com.example.data.catalog.GutendexSearchPage
import com.example.data.cloud.FolioCloudRepository
import com.example.data.cover.BookCoverFinder
import com.example.data.cover.CoverCandidate
import com.example.data.format.FolderBookScanner
import com.example.data.format.FolderScanResult
import com.example.data.format.FormatParser
import com.example.data.format.ImportResult
import com.example.data.format.ScannedBookFile
import com.example.data.local.FolioDatabase
import com.example.data.local.ReaderPreferencesStore
import com.example.data.local.SelectedLibraryFolder
import com.example.model.BookEntity
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.BookmarkDoc
import com.example.model.BookmarkEntity
import com.example.model.BookmarkItem
import com.example.model.MarginMode
import com.example.model.ParsedBookContent
import com.example.model.PendingSyncEntity
import com.example.model.ReaderFontFamily
import com.example.model.ReaderSettings
import com.example.model.ReadingProgressDoc
import com.example.model.ReadingStatus
import com.example.model.ReadingThemeMode
import com.example.model.ShelfColorKey
import com.example.model.ShelfDoc
import com.example.model.ShelfEntity
import com.example.model.ShelfItem
import com.example.model.SyncState
import com.example.model.UserProfileDoc
import com.example.model.decodeCategories
import com.example.model.encodeCategories
import com.example.model.normalizeCategories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

enum class FolderFileOutcomeStatus {
    IMPORTED,
    DUPLICATE,
    UNSUPPORTED,
    FAILED
}

data class FolderFileOutcome(
    val status: FolderFileOutcomeStatus,
    val book: BookEntity? = null
)

class FolioRepository(
    context: Context,
    private val cloudRepository: FolioCloudRepository
) {
    private val appContext = context.applicationContext
    private val database = FolioDatabase.getInstance(appContext)
    private val bookDao = database.bookDao()
    private val shelfDao = database.shelfDao()
    private val bookmarkDao = database.bookmarkDao()
    private val pendingSyncDao = database.pendingSyncDao()

    private val prefsStore = ReaderPreferencesStore(appContext)
    private val formatParser = FormatParser(appContext)
    private val coverFinder = BookCoverFinder(appContext)

    val booksFlow: Flow<List<BookItem>> = bookDao.observeAllBooks().map { list ->
        list.map { it.toDomain() }
    }

    val shelvesFlow: Flow<List<ShelfItem>> = shelfDao.observeAllShelves().map { list ->
        list.map { it.toDomain() }
    }

    val bookmarksFlow: Flow<List<BookmarkItem>> = bookmarkDao.observeAllBookmarks().map { list ->
        list.map { it.toDomain() }
    }

    val settingsFlow: Flow<ReaderSettings> = prefsStore.settingsFlow

    val libraryFoldersFlow: Flow<List<SelectedLibraryFolder>> = prefsStore.libraryFoldersFlow

    val hasSeenLibraryTutorialFlow: Flow<Boolean> = prefsStore.hasSeenLibraryTutorialFlow

    val pendingSyncCountFlow: Flow<Int> = pendingSyncDao.observePendingCount()

    // Cloud real-time streams scoped to signed-in user
    fun observeCloudProfile(userId: String): Flow<UserProfileDoc?> =
        cloudRepository.observeProfile(userId)

    fun observeCloudProgress(userId: String): Flow<List<ReadingProgressDoc>> =
        cloudRepository.observeProgress(userId)

    fun observeCloudShelves(userId: String): Flow<List<ShelfDoc>> =
        cloudRepository.observeShelves(userId)

    fun observeCloudBookmarks(userId: String): Flow<List<BookmarkDoc>> =
        cloudRepository.observeBookmarks(userId)

    suspend fun removeIncludedStarterContent() {
        val currentBooks = bookDao.getAllBooksOnce()
        val starterBooks = currentBooks.filter { book ->
            book.bundledEdition || book.bookKey in STARTER_BOOK_KEYS
        }
        starterBooks.forEach { book ->
            formatParser.removeBookFiles(book)
            bookmarkDao.deleteBookmarksForBook(book.bookKey)
            bookDao.deleteBook(book.bookKey)
            if (hasActiveSession()) {
                cloudRepository.deleteReadingProgress(book.bookKey)
            }
        }

        // Remove any leftover starter files on disk from earlier app versions
        java.io.File(appContext.filesDir, "library").listFiles()?.forEach { file ->
            if (file.name.startsWith("starter_")) file.delete()
        }
        java.io.File(appContext.filesDir, "comics").listFiles()?.forEach { dir ->
            if (dir.name.startsWith("starter_")) dir.deleteRecursively()
        }

        val currentShelves = shelfDao.getAllShelvesOnce()
        STARTER_SHELF_IDS.forEach { shelfId ->
            if (currentShelves.any { it.shelfId == shelfId }) {
                bookDao.clearShelfFromBooks(shelfId)
                shelfDao.deleteShelf(shelfId)
                if (hasActiveSession()) {
                    cloudRepository.deleteShelf(shelfId)
                }
            }
        }
    }

    suspend fun importBook(uri: Uri): ImportResult {
        val result = formatParser.importFromUri(uri)
        if (result is ImportResult.Success) {
            bookDao.upsertBook(result.book)
            pushProgressWithOfflineQueue(result.book)
        }
        return result
    }

    suspend fun searchFreeBooks(query: String, page: Int = 1): Result<GutendexSearchPage> =
        GutendexClient.searchBooks(query, page)

    suspend fun downloadAndImportGutendexBook(book: GutendexBook): ImportResult {
        val existing = bookDao.getBookByKey(book.bookKey)
        if (existing != null && existing.cachedOffline) {
            return ImportResult.Success(existing)
        }
        val libraryDir = java.io.File(appContext.filesDir, "library").apply { mkdirs() }
        val coversDir = java.io.File(appContext.filesDir, "covers").apply { mkdirs() }

        val downloadRes = GutendexClient.downloadBookFile(book, libraryDir)
        val (file, format) = downloadRes.getOrElse { err ->
            return ImportResult.Failure(err.localizedMessage ?: "Could not download \"${book.title}\".")
        }

        val coverPath = GutendexClient.downloadCoverImage(book, coversDir)
        val subjectSummary = book.subjects.take(3).joinToString(" · ")
        val desc = if (subjectSummary.isNotBlank()) {
            "Public domain edition from Project Gutenberg. $subjectSummary"
        } else {
            "Public domain ${format.label} edition from Project Gutenberg."
        }

        val result = formatParser.importLocalFile(
            destFile = file,
            safeKey = book.bookKey,
            format = format,
            fallbackTitle = book.title,
            fallbackAuthor = book.author,
            fallbackDescription = desc,
            fallbackCoverPath = coverPath
        )
        if (result is ImportResult.Success) {
            bookDao.upsertBook(result.book)
            pushProgressWithOfflineQueue(result.book)
        } else {
            file.delete()
        }
        return result
    }

    suspend fun markLibraryTutorialSeen() {
        prefsStore.setHasSeenLibraryTutorial(true)
    }

    suspend fun addLibraryFolder(treeUri: Uri): Pair<SelectedLibraryFolder, Boolean> {
        val displayName = FolderBookScanner.resolveTreeFolderName(appContext, treeUri)
        val entry = SelectedLibraryFolder(
            uriString = treeUri.toString(),
            displayName = displayName,
            addedEpochMs = System.currentTimeMillis()
        )
        val added = prefsStore.addLibraryFolder(entry)
        return entry to added
    }

    suspend fun removeLibraryFolder(uriString: String) {
        prefsStore.removeLibraryFolder(uriString)
        try {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Throwable) {
            // Permission may already be revoked or non-persistable
        }
    }

    suspend fun scanFolderBooks(
        treeUri: Uri,
        onDirectoryVisited: ((folderName: String, foundSoFar: Int) -> Unit)? = null
    ): FolderScanResult = FolderBookScanner.scanTree(appContext, treeUri, onDirectoryVisited)

    suspend fun loadExistingImportSignatures(): Pair<MutableSet<String>, MutableSet<String>> {
        val books = bookDao.getAllBooksOnce()
        val keys = HashSet<String>(books.size * 2)
        val signatures = HashSet<String>(books.size * 2)
        books.forEach { book ->
            keys.add(book.bookKey)
            if (book.fileSizeBytes > 0L) {
                signatures.add(fileSignature(book.title, book.fileSizeBytes))
            }
        }
        return keys to signatures
    }

    suspend fun importScannedBook(
        scanned: ScannedBookFile,
        existingKeys: MutableSet<String>,
        existingSignatures: MutableSet<String>
    ): FolderFileOutcome {
        val candidateKey = formatParser.computeBookKey(scanned.displayName, scanned.uri)
        val sig = if (scanned.sizeBytes > 0L) fileSignature(scanned.displayName, scanned.sizeBytes) else null
        if (candidateKey in existingKeys || (sig != null && sig in existingSignatures)) {
            return FolderFileOutcome(FolderFileOutcomeStatus.DUPLICATE)
        }

        return when (
            val result = formatParser.importFromUri(
                uri = scanned.uri,
                overrideDisplayName = scanned.displayName,
                overrideFormat = scanned.format
            )
        ) {
            is ImportResult.Success -> {
                val book = result.book
                if (book.bookKey in existingKeys) {
                    return FolderFileOutcome(FolderFileOutcomeStatus.DUPLICATE)
                }
                bookDao.upsertBook(book)
                pushProgressWithOfflineQueue(book)
                existingKeys.add(book.bookKey)
                if (book.fileSizeBytes > 0L) {
                    existingSignatures.add(fileSignature(book.title, book.fileSizeBytes))
                }
                if (sig != null) {
                    existingSignatures.add(sig)
                }
                FolderFileOutcome(FolderFileOutcomeStatus.IMPORTED, book)
            }
            is ImportResult.Unsupported -> FolderFileOutcome(FolderFileOutcomeStatus.UNSUPPORTED)
            is ImportResult.Failure -> FolderFileOutcome(FolderFileOutcomeStatus.FAILED)
        }
    }

    private fun fileSignature(rawNameOrTitle: String, sizeBytes: Long): String {
        val normalized = rawNameOrTitle
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .lowercase(Locale.ROOT)
        return "$normalized|$sizeBytes"
    }

    suspend fun searchFreeCovers(title: String, author: String): List<CoverCandidate> =
        coverFinder.searchFreeCovers(title, author)

    suspend fun replaceBookCoverFromUri(bookKey: String, uri: Uri): Result<String> {
        val existing = bookDao.getBookByKey(bookKey)
            ?: return Result.failure(IllegalStateException("Book not found."))
        val saved = coverFinder.saveCoverFromUri(bookKey, uri)
        saved.onSuccess { newPath ->
            coverFinder.deleteCoverIfManaged(existing.coverPath)
            bookDao.updateCoverPath(bookKey, newPath, System.currentTimeMillis())
        }
        return saved
    }

    suspend fun applyOnlineBookCover(bookKey: String, imageUrl: String): Result<String> {
        val existing = bookDao.getBookByKey(bookKey)
            ?: return Result.failure(IllegalStateException("Book not found."))
        val saved = coverFinder.downloadAndSaveCover(bookKey, imageUrl)
        saved.onSuccess { newPath ->
            coverFinder.deleteCoverIfManaged(existing.coverPath)
            bookDao.updateCoverPath(bookKey, newPath, System.currentTimeMillis())
        }
        return saved
    }

    suspend fun resetBookCover(bookKey: String) {
        val existing = bookDao.getBookByKey(bookKey) ?: return
        coverFinder.deleteCoverIfManaged(existing.coverPath)
        bookDao.updateCoverPath(bookKey, null, System.currentTimeMillis())
    }

    /**
     * Best-effort silent background lookup for imported books missing an embedded cover.
     * Never overwrites an existing custom/embedded cover and never errors offline.
     */
    suspend fun autoFetchCoverIfMissing(book: BookEntity): Boolean {
        if (!book.coverPath.isNullOrBlank() || book.bundledEdition) return false
        return try {
            val candidates = coverFinder.searchFreeCovers(book.title, book.author)
            for (candidate in candidates.take(3)) {
                val res = coverFinder.downloadAndSaveCover(book.bookKey, candidate.imageUrl)
                if (res.isSuccess) {
                    val current = bookDao.getBookByKey(book.bookKey)
                    if (current != null && current.coverPath.isNullOrBlank()) {
                        bookDao.updateCoverPath(book.bookKey, res.getOrNull(), System.currentTimeMillis())
                        return true
                    } else {
                        coverFinder.deleteCoverIfManaged(res.getOrNull())
                        return false
                    }
                }
            }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun loadBookContent(book: BookItem): ParsedBookContent {
        val entity = bookDao.getBookByKey(book.bookKey) ?: return ParsedBookContent()
        return formatParser.loadBookContent(entity)
    }

    suspend fun updateProgress(
        bookKey: String,
        chapterIndex: Int,
        pageIndex: Int,
        totalPages: Int
    ) {
        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, safeTotal - 1)
        val pct = (((safePage + 1).toDouble() / safeTotal.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        val status = if (safePage >= safeTotal - 1 && safeTotal > 1) {
            ReadingStatus.FINISHED
        } else {
            ReadingStatus.READING
        }
        val now = System.currentTimeMillis()
        val device = Build.MODEL?.take(78)?.ifBlank { "Android" } ?: "Android"

        val nextSyncState = if (hasActiveSession()) SyncState.SYNCING.name else SyncState.LOCAL.name
        bookDao.updateProgress(
            bookKey = bookKey,
            chapter = chapterIndex,
            page = safePage,
            totalPages = safeTotal,
            progressPercent = pct,
            status = status.name,
            deviceName = device,
            lastReadMs = now,
            updatedAtMs = now,
            syncState = nextSyncState
        )

        val updated = bookDao.getBookByKey(bookKey) ?: return
        pushProgressWithOfflineQueue(updated)
    }

    suspend fun toggleFavorite(bookKey: String) {
        val current = bookDao.getBookByKey(bookKey) ?: return
        val now = System.currentTimeMillis()
        val nextSyncState = if (hasActiveSession()) SyncState.SYNCING.name else SyncState.LOCAL.name
        bookDao.updateFavorite(bookKey, !current.favorite, now, nextSyncState)
        bookDao.getBookByKey(bookKey)?.let { pushProgressWithOfflineQueue(it) }
    }

    suspend fun assignShelf(bookKey: String, shelfId: String?) {
        val now = System.currentTimeMillis()
        val nextSyncState = if (hasActiveSession()) SyncState.SYNCING.name else SyncState.LOCAL.name
        bookDao.updateShelf(bookKey, shelfId, now, nextSyncState)
        bookDao.getBookByKey(bookKey)?.let { pushProgressWithOfflineQueue(it) }
    }

    suspend fun updateBookCategories(bookKey: String, categories: List<String>): List<String> {
        val normalized = normalizeCategories(categories)
        bookDao.updateCategories(bookKey, encodeCategories(normalized), System.currentTimeMillis())
        return normalized
    }

    private fun hasActiveSession(): Boolean =
        !com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.isNullOrBlank()

    suspend fun deleteBook(bookKey: String) {
        val existing = bookDao.getBookByKey(bookKey) ?: return
        formatParser.removeBookFiles(existing)
        bookmarkDao.deleteBookmarksForBook(bookKey)
        bookDao.deleteBook(bookKey)
        if (hasActiveSession()) {
            cloudRepository.deleteReadingProgress(bookKey)
        }
    }

    suspend fun saveShelf(name: String, colorKey: ShelfColorKey, existingId: String? = null): Result<Unit> {
        val cleanName = name.trim().take(40)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Shelf name is required"))
        val currentShelves = shelfDao.getAllShelvesOnce()
        val id = existingId ?: "shelf_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val order = currentShelves.firstOrNull { it.shelfId == id }?.sortOrder ?: currentShelves.size
        val entity = ShelfEntity(
            shelfId = id,
            name = cleanName,
            colorKey = colorKey.name,
            sortOrder = order.coerceIn(0, 1000),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        shelfDao.upsertShelf(entity)
        syncOrEnqueue("SHELF:$id", "SHELF", id) { cloudRepository.upsertShelf(entity) }
        return Result.success(Unit)
    }

    suspend fun deleteShelf(shelfId: String) {
        val affectedBooks = bookDao.getAllBooksOnce().filter { it.shelfId == shelfId }
        bookDao.clearShelfFromBooks(shelfId)
        shelfDao.deleteShelf(shelfId)
        if (hasActiveSession()) {
            cloudRepository.deleteShelf(shelfId)
            val now = System.currentTimeMillis()
            affectedBooks.forEach { old ->
                pushProgressWithOfflineQueue(
                    old.copy(shelfId = null, updatedAtEpochMs = now, syncState = SyncState.SYNCING.name)
                )
            }
        }
    }

    suspend fun addBookmark(bookKey: String, chapterIndex: Int, pageIndex: Int, label: String) {
        val id = "bm_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = BookmarkEntity(
            bookmarkId = id,
            bookKey = bookKey,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            label = label.trim().take(160).ifBlank { "Page ${pageIndex + 1}" },
            createdAtEpochMs = System.currentTimeMillis()
        )
        bookmarkDao.upsertBookmark(entity)
        syncOrEnqueue("BM:$id", "BOOKMARK", id) { cloudRepository.upsertBookmark(entity) }
    }

    suspend fun deleteBookmark(bookmarkId: String) {
        bookmarkDao.deleteBookmark(bookmarkId)
        if (hasActiveSession()) {
            cloudRepository.deleteBookmark(bookmarkId)
        }
    }

    suspend fun updateSettings(settings: ReaderSettings, displayName: String?) {
        prefsStore.saveSettings(settings)
        syncOrEnqueue("PROFILE", "PROFILE", "") {
            cloudRepository.upsertProfileSettings(settings, displayName)
        }
    }

    // --- Cloud Snapshot Merging (Conflict-Aware by updatedAt) ---

    suspend fun mergeCloudProfile(profile: UserProfileDoc?) {
        if (profile == null) return
        val currentLocal = settingsFlow.first()
        val remoteSettings = currentLocal.copy(
            themeMode = ReadingThemeMode.fromNameSafe(profile.themeMode),
            fontFamily = ReaderFontFamily.fromNameSafe(profile.fontFamily),
            fontSizeSp = profile.fontSizeSp.toInt().coerceIn(13, 30),
            lineHeightScale = profile.lineHeightScale.toFloat().coerceIn(1.2f, 2.2f),
            marginMode = MarginMode.fromNameSafe(profile.marginMode),
            autoCoverDisplay = profile.autoCoverDisplay,
            comicRtl = profile.comicRtl
        )
        prefsStore.saveSettings(remoteSettings)
    }

    suspend fun mergeCloudProgress(docs: List<ReadingProgressDoc>) {
        if (docs.isEmpty()) return
        val localByKey = bookDao.getAllBooksOnce().associateBy { it.bookKey }
        val toUpsert = mutableListOf<BookEntity>()
        val markSyncedKeys = mutableListOf<String>()

        docs.forEach { doc ->
            val key = doc.bookKey.ifBlank { doc.id }
            if (key.isBlank()) return@forEach
            val remoteUpdatedMs = doc.updatedAt?.toDate()?.time ?: 0L
            val local = localByKey[key]
            if (local == null) {
                toUpsert.add(
                    BookEntity(
                        bookKey = key,
                        title = doc.title.ifBlank { "Synced Book" },
                        author = doc.author.ifBlank { "Unknown" },
                        format = BookFormat.fromNameSafe(doc.format).name,
                        description = "Reading progress synced from ${doc.lastDeviceName}. Import the file locally for offline reading.",
                        shelfId = doc.shelfId,
                        currentChapter = doc.currentChapter.toInt(),
                        currentPage = doc.currentPage.toInt(),
                        totalPages = doc.totalPages.toInt().coerceAtLeast(1),
                        progressPercent = doc.progressPercent,
                        readingStatus = ReadingStatus.fromNameSafe(doc.readingStatus).name,
                        favorite = doc.favorite,
                        cachedOffline = false,
                        bundledEdition = false,
                        lastDeviceName = doc.lastDeviceName,
                        lastReadEpochMs = remoteUpdatedMs,
                        updatedAtEpochMs = remoteUpdatedMs,
                        syncState = SyncState.SYNCED.name
                    )
                )
            } else if (remoteUpdatedMs > local.updatedAtEpochMs) {
                toUpsert.add(
                    local.copy(
                        shelfId = doc.shelfId,
                        currentChapter = doc.currentChapter.toInt(),
                        currentPage = doc.currentPage.toInt(),
                        totalPages = doc.totalPages.toInt().coerceAtLeast(local.totalPages),
                        progressPercent = doc.progressPercent,
                        readingStatus = ReadingStatus.fromNameSafe(doc.readingStatus).name,
                        favorite = doc.favorite,
                        lastDeviceName = doc.lastDeviceName.ifBlank { local.lastDeviceName },
                        lastReadEpochMs = maxOf(local.lastReadEpochMs, remoteUpdatedMs),
                        updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remoteUpdatedMs),
                        syncState = SyncState.SYNCED.name
                    )
                )
            } else if (local.syncState != SyncState.SYNCED.name) {
                markSyncedKeys.add(key)
            }
        }
        if (toUpsert.isNotEmpty()) {
            bookDao.upsertBooks(toUpsert)
        }
        markSyncedKeys.forEach { key ->
            bookDao.updateSyncState(key, SyncState.SYNCED.name)
        }
    }

    suspend fun mergeCloudShelves(docs: List<ShelfDoc>) {
        if (docs.isEmpty()) return
        val entities = docs.mapNotNull { doc ->
            val id = doc.id.ifBlank { return@mapNotNull null }
            ShelfEntity(
                shelfId = id,
                name = doc.name.ifBlank { "Shelf" },
                colorKey = ShelfColorKey.fromNameSafe(doc.colorKey).name,
                sortOrder = doc.sortOrder.toInt(),
                updatedAtEpochMs = doc.updatedAt?.toDate()?.time ?: 0L
            )
        }
        shelfDao.upsertShelves(entities)
    }

    suspend fun mergeCloudBookmarks(docs: List<BookmarkDoc>) {
        val entities = docs.mapNotNull { doc ->
            val id = doc.id.ifBlank { return@mapNotNull null }
            BookmarkEntity(
                bookmarkId = id,
                bookKey = doc.bookKey,
                chapterIndex = doc.chapterIndex.toInt(),
                pageIndex = doc.pageIndex.toInt(),
                label = doc.label,
                createdAtEpochMs = doc.createdAt?.toDate()?.time ?: 0L
            )
        }
        bookmarkDao.upsertBookmarks(entities)
    }

    suspend fun syncNow(settings: ReaderSettings, displayName: String?): Result<Int> {
        if (!hasActiveSession()) {
            return Result.failure(IllegalStateException("Sign in with Google in Settings to sync across devices."))
        }
        var pushed = 0
        return try {
            val profileRes = cloudRepository.upsertProfileSettings(settings, displayName)
            if (profileRes.isSuccess) pushed++

            val localShelves = shelfDao.getAllShelvesOnce()
            localShelves.forEach { shelf ->
                if (cloudRepository.upsertShelf(shelf).isSuccess) {
                    pendingSyncDao.remove("SHELF:${shelf.shelfId}")
                    pushed++
                }
            }

            val localBooks = bookDao.getAllBooksOnce()
            localBooks.forEach { book ->
                val res = cloudRepository.pushReadingProgress(book)
                if (res.isSuccess) {
                    bookDao.updateSyncState(book.bookKey, SyncState.SYNCED.name)
                    pendingSyncDao.remove("PROGRESS:${book.bookKey}")
                    pushed++
                } else {
                    bookDao.updateSyncState(book.bookKey, SyncState.PENDING.name)
                }
            }

            pendingSyncDao.getAllPending().forEach { pending ->
                if (pending.kind == "BOOKMARK") {
                    // Already synced on creation, retry ignored if missing locally
                    pendingSyncDao.remove(pending.entityKey)
                }
            }
            Result.success(pushed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getOfflineStorageBytes(): Long = formatParser.calculateOfflineStorageBytes()

    fun clearComicCache(): Long = formatParser.clearComicCache()

    private suspend fun syncOrEnqueue(
        entityKey: String,
        kind: String,
        targetId: String,
        action: suspend () -> Result<Unit>
    ) {
        if (!hasActiveSession()) return
        val res = action()
        if (res.isFailure) {
            pendingSyncDao.enqueue(PendingSyncEntity(entityKey, kind, targetId, System.currentTimeMillis()))
        } else {
            pendingSyncDao.remove(entityKey)
        }
    }

    private suspend fun pushProgressWithOfflineQueue(book: BookEntity) {
        if (!hasActiveSession()) {
            bookDao.updateSyncState(book.bookKey, SyncState.LOCAL.name)
            return
        }
        val result = cloudRepository.pushReadingProgress(book)
        if (result.isSuccess) {
            bookDao.updateSyncState(book.bookKey, SyncState.SYNCED.name)
            pendingSyncDao.remove("PROGRESS:${book.bookKey}")
        } else {
            bookDao.updateSyncState(book.bookKey, SyncState.PENDING.name)
            pendingSyncDao.enqueue(
                PendingSyncEntity("PROGRESS:${book.bookKey}", "PROGRESS", book.bookKey, System.currentTimeMillis())
            )
        }
    }

    private fun BookEntity.toDomain() = BookItem(
        bookKey = bookKey,
        title = FormatParser.formatRichTextToPlain(title, preserveParagraphs = false).ifBlank { title },
        author = FormatParser.formatRichTextToPlain(author, preserveParagraphs = false).ifBlank { author },
        format = BookFormat.fromNameSafe(format),
        description = FormatParser.formatRichTextToPlain(description, preserveParagraphs = true),
        coverPath = coverPath,
        coverDrawableKey = coverDrawableKey,
        localFilePath = localFilePath,
        fileSizeBytes = fileSizeBytes,
        shelfId = shelfId,
        currentChapter = currentChapter,
        currentPage = currentPage,
        totalPages = totalPages.coerceAtLeast(1),
        progressPercent = progressPercent.coerceIn(0.0, 100.0),
        readingStatus = ReadingStatus.fromNameSafe(readingStatus),
        favorite = favorite,
        cachedOffline = cachedOffline,
        bundledEdition = bundledEdition,
        lastDeviceName = lastDeviceName,
        lastReadEpochMs = lastReadEpochMs,
        syncState = SyncState.entries.firstOrNull { it.name == syncState } ?: SyncState.LOCAL,
        categories = decodeCategories(categories)
    )

    private fun ShelfEntity.toDomain() = ShelfItem(
        shelfId = shelfId,
        name = name,
        colorKey = ShelfColorKey.fromNameSafe(colorKey),
        sortOrder = sortOrder
    )

    private fun BookmarkEntity.toDomain() = BookmarkItem(
        bookmarkId = bookmarkId,
        bookKey = bookKey,
        chapterIndex = chapterIndex,
        pageIndex = pageIndex,
        label = label,
        createdAtEpochMs = createdAtEpochMs
    )

    private companion object {
        val WHITESPACE_REGEX = Regex("\\s+")
        val STARTER_BOOK_KEYS = setOf(
            "starter_saltwater_almanac",
            "starter_meridian_comic",
            "starter_herbarium_notes"
        )
        val STARTER_SHELF_IDS = setOf(
            "shelf_fiction",
            "shelf_comics",
            "shelf_reference"
        )
    }
}
