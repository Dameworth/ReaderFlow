package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FolioRepository
import com.example.data.FolderFileOutcomeStatus
import com.example.data.catalog.GutendexBook
import com.example.data.cover.CoverCandidate
import com.example.data.dictionary.DictionaryRepository
import com.example.data.format.ImportResult
import com.example.data.format.ScannedBookFile
import com.example.data.local.SelectedLibraryFolder
import com.example.model.BookEntity
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.BookmarkItem
import com.example.model.DictionaryLookupState
import com.example.model.InstalledDictionary
import com.example.model.LibraryContentType
import com.example.model.LibraryFilter
import com.example.model.LibraryFilterState
import com.example.model.LibrarySort
import com.example.model.ParsedBookContent
import com.example.model.ReaderSettings
import com.example.model.ReadingStatus
import com.example.model.ShelfColorKey
import com.example.model.ShelfItem
import com.example.model.normalizeCategories
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AppDestination {
    LIBRARY,
    SHELVES,
    SETTINGS
}

data class ReaderSessionState(
    val book: BookItem? = null,
    val content: ParsedBookContent? = null,
    val isLoading: Boolean = false,
    val showCoverPreviewModal: Boolean = false
)

data class SyncFeedback(
    val isSyncing: Boolean = false,
    val cloudError: String? = null,
    val message: String? = null,
    val lastSyncedEpochMs: Long? = null
)

data class CoverEditorState(
    val book: BookItem? = null,
    val isSearching: Boolean = false,
    val isApplying: Boolean = false,
    val candidates: List<CoverCandidate> = emptyList(),
    val searchPerformed: Boolean = false,
    val statusMessage: String? = null
)

data class FolderImportState(
    val isActive: Boolean = false,
    val isScanning: Boolean = false,
    val folderIndex: Int = 0,
    val totalFolders: Int = 0,
    val folderName: String = "",
    val currentSubfolder: String = "",
    val currentFileName: String = "",
    val discoveredCount: Int = 0,
    val processedCount: Int = 0,
    val importedCount: Int = 0,
    val skippedDuplicatesCount: Int = 0,
    val unsupportedCount: Int = 0,
    val failedCount: Int = 0
)

data class DiscoverBooksState(
    val isOpen: Boolean = false,
    val query: String = "",
    val results: List<GutendexBook> = emptyList(),
    val totalCount: Int = 0,
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val downloadingBookIds: Set<Int> = emptySet(),
    val addedBookKeys: Set<String> = emptySet(),
    val errorMessage: String? = null
)

class FolioViewModel(
    private val repository: FolioRepository,
    private val currentUserId: String?,
    private val userDisplayName: String?,
    val userEmail: String?,
    private val dictionaryRepository: DictionaryRepository? = null
) : ViewModel() {

    val isSignedIn: Boolean get() = !currentUserId.isNullOrBlank()

    private val _destination = MutableStateFlow(AppDestination.LIBRARY)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterState = MutableStateFlow(LibraryFilterState())
    val filterState: StateFlow<LibraryFilterState> = _filterState.asStateFlow()

    private val _activeFilter = MutableStateFlow(LibraryFilter.ALL)
    val activeFilter: StateFlow<LibraryFilter> = _activeFilter.asStateFlow()

    private val _selectedShelfId = MutableStateFlow<String?>(null)
    val selectedShelfId: StateFlow<String?> = _selectedShelfId.asStateFlow()

    private val _sortMode = MutableStateFlow(LibrarySort.RECENT)
    val sortMode: StateFlow<LibrarySort> = _sortMode.asStateFlow()

    private val _selectedBookKey = MutableStateFlow<String?>(null)
    val selectedBookKey: StateFlow<String?> = _selectedBookKey.asStateFlow()

    private val _readerSession = MutableStateFlow(ReaderSessionState())
    val readerSession: StateFlow<ReaderSessionState> = _readerSession.asStateFlow()

    private val _coverEditorState = MutableStateFlow(CoverEditorState())
    val coverEditorState: StateFlow<CoverEditorState> = _coverEditorState.asStateFlow()

    private val _syncFeedback = MutableStateFlow(SyncFeedback())
    val syncFeedback: StateFlow<SyncFeedback> = _syncFeedback.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _offlineBytes = MutableStateFlow(0L)
    val offlineBytes: StateFlow<Long> = _offlineBytes.asStateFlow()

    private val _folderImportState = MutableStateFlow(FolderImportState())
    val folderImportState: StateFlow<FolderImportState> = _folderImportState.asStateFlow()

    private val _showTutorialDialog = MutableStateFlow(false)
    val showTutorialDialog: StateFlow<Boolean> = _showTutorialDialog.asStateFlow()

    private val _discoverState = MutableStateFlow(DiscoverBooksState())
    val discoverState: StateFlow<DiscoverBooksState> = _discoverState.asStateFlow()

    private var autoTutorialChecked = false
    private var progressPersistJob: Job? = null
    private var folderImportJob: Job? = null
    private var discoverSearchJob: Job? = null

    val settings: StateFlow<ReaderSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ReaderSettings())

    val libraryFolders: StateFlow<List<SelectedLibraryFolder>> = repository.libraryFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val hasSeenLibraryTutorial: StateFlow<Boolean?> = repository.hasSeenLibraryTutorialFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val allBooks: StateFlow<List<BookItem>> = repository.booksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val shelves: StateFlow<List<ShelfItem>> = repository.shelvesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bookmarks: StateFlow<List<BookmarkItem>> = repository.bookmarksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val availableCategories: StateFlow<List<String>> = allBooks
        .map { books -> normalizeCategories(books.flatMap { it.categories }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _dictionaryState = MutableStateFlow<DictionaryLookupState>(DictionaryLookupState.Idle)
    val dictionaryState: StateFlow<DictionaryLookupState> = _dictionaryState.asStateFlow()

    val installedDictionaries: StateFlow<List<InstalledDictionary>> =
        dictionaryRepository?.dictionaries ?: MutableStateFlow(emptyList())

    val cachedDictionaryWordCount: StateFlow<Int> =
        dictionaryRepository?.cachedWordCount ?: MutableStateFlow(0)

    private val _isImportingDictionary = MutableStateFlow(false)
    val isImportingDictionary: StateFlow<Boolean> = _isImportingDictionary.asStateFlow()

    private val _dictionaryStatusMessage = MutableStateFlow<String?>(null)
    val dictionaryStatusMessage: StateFlow<String?> = _dictionaryStatusMessage.asStateFlow()

    private var dictionaryLookupJob: Job? = null

    val filteredBooks: StateFlow<List<BookItem>> = combine(
        allBooks,
        searchQuery,
        filterState,
        sortMode
    ) { books, query, filters, sort ->
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty() && filters.isEmpty) {
            books
        } else {
            books.filter { book ->
                val matchesQuery = q.isEmpty() ||
                    book.title.lowercase(Locale.ROOT).contains(q) ||
                    book.author.lowercase(Locale.ROOT).contains(q) ||
                    book.format.label.lowercase(Locale.ROOT).contains(q) ||
                    book.categories.any { it.lowercase(Locale.ROOT).contains(q) }
                matchesQuery && filters.matches(book)
            }
        }
        when (sort) {
            LibrarySort.RECENT -> filtered.sortedByDescending { it.lastReadEpochMs }
            LibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            LibrarySort.AUTHOR -> filtered.sortedBy { it.author.lowercase(Locale.ROOT) }
            LibrarySort.PROGRESS -> filtered.sortedByDescending { it.progressPercent }
            LibrarySort.PAGES_ASC -> filtered.sortedBy { it.totalPages }
            LibrarySort.PAGES_DESC -> filtered.sortedByDescending { it.totalPages }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            repository.removeIncludedStarterContent()
            dictionaryRepository?.ensureInitialized()
            refreshStorageSize()
        }
        viewModelScope.launch {
            repository.hasSeenLibraryTutorialFlow.collect { seen ->
                if (!autoTutorialChecked) {
                    autoTutorialChecked = true
                    if (!seen && _destination.value == AppDestination.LIBRARY) {
                        _showTutorialDialog.value = true
                    }
                }
            }
        }
        viewModelScope.launch {
            allBooks.collect { books ->
                val keys = books.filter { it.cachedOffline }.map { it.bookKey }.toSet()
                if (_discoverState.value.addedBookKeys != keys) {
                    _discoverState.value = _discoverState.value.copy(addedBookKeys = keys)
                }
            }
        }
        val uid = currentUserId
        if (!uid.isNullOrBlank()) {
            observeCloudSync(uid)
        }
    }

    private fun observeCloudSync(uid: String) {
        collectCloudStream("profile", repository.observeCloudProfile(uid)) { doc ->
            repository.mergeCloudProfile(doc)
        }
        collectCloudStream("progress", repository.observeCloudProgress(uid)) { docs ->
            repository.mergeCloudProgress(docs)
            _syncFeedback.value = _syncFeedback.value.copy(
                cloudError = null,
                lastSyncedEpochMs = System.currentTimeMillis()
            )
        }
        collectCloudStream("shelves", repository.observeCloudShelves(uid)) { docs ->
            repository.mergeCloudShelves(docs)
        }
        collectCloudStream("bookmarks", repository.observeCloudBookmarks(uid)) { docs ->
            repository.mergeCloudBookmarks(docs)
        }
    }

    private fun <T> collectCloudStream(
        stream: String,
        flow: kotlinx.coroutines.flow.Flow<T>,
        onEach: suspend (T) -> Unit
    ) {
        viewModelScope.launch {
            flow.catch { error -> handleStreamError(stream, error) }
                .collect(onEach)
        }
    }

    private fun handleStreamError(stream: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w(TAG, "Cloud sync stream '$stream' error", root)
        _syncFeedback.value = _syncFeedback.value.copy(
            cloudError = root.localizedMessage ?: "Cloud sync unavailable — reading offline."
        )
    }

    fun navigate(destination: AppDestination) {
        _destination.value = destination
    }

    fun openTutorial() {
        _showTutorialDialog.value = true
    }

    fun dismissTutorial() {
        _showTutorialDialog.value = false
        viewModelScope.launch {
            repository.markLibraryTutorialSeen()
        }
    }

    fun openDiscoverBooks() {
        val current = _discoverState.value
        _discoverState.value = current.copy(isOpen = true, errorMessage = null)
        if (current.results.isEmpty() && !current.isLoading) {
            searchDiscoverBooks(current.query)
        }
    }

    fun closeDiscoverBooks() {
        discoverSearchJob?.cancel()
        _discoverState.value = _discoverState.value.copy(
            isOpen = false,
            isLoading = false,
            isLoadingMore = false
        )
    }

    fun updateDiscoverQuery(query: String) {
        _discoverState.value = _discoverState.value.copy(query = query)
    }

    fun searchDiscoverBooks(query: String = _discoverState.value.query) {
        discoverSearchJob?.cancel()
        val trimmed = query.trim()
        _discoverState.value = _discoverState.value.copy(
            query = query,
            results = emptyList(),
            totalCount = 0,
            hasNextPage = false,
            isLoading = true,
            isLoadingMore = false,
            errorMessage = null,
            page = 1
        )
        discoverSearchJob = viewModelScope.launch {
            val res = repository.searchFreeBooks(trimmed, page = 1)
            res.onSuccess { page ->
                _discoverState.value = _discoverState.value.copy(
                    results = page.books,
                    totalCount = page.count,
                    page = 1,
                    hasNextPage = page.hasNextPage,
                    isLoading = false,
                    errorMessage = null
                )
            }.onFailure { err ->
                _discoverState.value = _discoverState.value.copy(
                    isLoading = false,
                    results = emptyList(),
                    hasNextPage = false,
                    errorMessage = err.localizedMessage ?: "Couldn't reach the free book catalog. Check your connection."
                )
            }
        }
    }

    fun loadNextDiscoverPage() {
        val current = _discoverState.value
        if (!current.hasNextPage || current.isLoading || current.isLoadingMore) return
        val nextPage = current.page + 1
        _discoverState.value = current.copy(isLoadingMore = true)
        discoverSearchJob = viewModelScope.launch {
            val res = repository.searchFreeBooks(current.query.trim(), page = nextPage)
            res.onSuccess { page ->
                val seen = current.results.map { it.id }.toHashSet()
                val merged = current.results + page.books.filter { seen.add(it.id) }
                _discoverState.value = _discoverState.value.copy(
                    results = merged,
                    totalCount = page.count,
                    page = nextPage,
                    hasNextPage = page.hasNextPage,
                    isLoadingMore = false
                )
            }.onFailure { err ->
                _discoverState.value = _discoverState.value.copy(isLoadingMore = false)
                _bannerMessage.value = err.localizedMessage ?: "Couldn't load more books."
            }
        }
    }

    fun addDiscoverBook(book: GutendexBook) {
        if (book.id in _discoverState.value.downloadingBookIds) return
        _discoverState.value = _discoverState.value.copy(
            downloadingBookIds = _discoverState.value.downloadingBookIds + book.id
        )
        viewModelScope.launch {
            when (val result = repository.downloadAndImportGutendexBook(book)) {
                is ImportResult.Success -> {
                    _selectedBookKey.value = result.book.bookKey
                    refreshStorageSize()
                    _bannerMessage.value = "Added \"${result.book.title}\" to your library"
                }
                is ImportResult.Unsupported -> _bannerMessage.value = result.message
                is ImportResult.Failure -> _bannerMessage.value = result.message
            }
            _discoverState.value = _discoverState.value.copy(
                downloadingBookIds = _discoverState.value.downloadingBookIds - book.id
            )
        }
    }

    fun openAddedDiscoverBook(bookKey: String) {
        val target = allBooks.value.firstOrNull { it.bookKey == bookKey } ?: return
        closeDiscoverBooks()
        openBook(target)
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun applyFilterState(next: LibraryFilterState) {
        _filterState.value = next
        _activeFilter.value = next.toLegacyFilter()
        _selectedShelfId.value = next.shelfIds.singleOrNull()
    }

    fun setFilter(filter: LibraryFilter) {
        val next = when (filter) {
            LibraryFilter.ALL -> LibraryFilterState()
            LibraryFilter.READING -> _filterState.value.copy(statuses = setOf(ReadingStatus.READING))
            LibraryFilter.COMICS -> _filterState.value.copy(contentType = LibraryContentType.COMICS)
            LibraryFilter.BOOKS -> _filterState.value.copy(contentType = LibraryContentType.BOOKS)
            LibraryFilter.OFFLINE -> _filterState.value.copy(offlineOnly = true)
            LibraryFilter.FAVORITES -> _filterState.value.copy(favoritesOnly = true)
        }
        applyFilterState(next)
    }

    fun selectShelfFilter(shelfId: String?) {
        val current = _filterState.value
        val nextShelfIds = if (shelfId == null) emptySet() else setOf(shelfId)
        applyFilterState(current.copy(shelfIds = nextShelfIds))
    }

    fun setSort(sort: LibrarySort) {
        _sortMode.value = sort
    }

    fun selectBookForDetail(bookKey: String?) {
        _selectedBookKey.value = bookKey
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun importFile(uri: Uri) {
        viewModelScope.launch {
            _bannerMessage.value = "Importing into offline library…"
            when (val result = repository.importBook(uri)) {
                is ImportResult.Success -> {
                    _bannerMessage.value = "Imported \"${result.book.title}\" (${result.book.format}) offline"
                    _selectedBookKey.value = result.book.bookKey
                    refreshStorageSize()
                    if (result.book.coverPath.isNullOrBlank()) {
                        launch {
                            val fetched = repository.autoFetchCoverIfMissing(result.book)
                            if (fetched) {
                                _bannerMessage.value = "Found a free cover for \"${result.book.title}\""
                                refreshStorageSize()
                            }
                        }
                    }
                }
                is ImportResult.Unsupported -> {
                    _bannerMessage.value = result.message
                }
                is ImportResult.Failure -> {
                    _bannerMessage.value = result.message
                }
            }
        }
    }

    fun addLibraryFolder(treeUri: Uri, onResult: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            val (folder, added) = withContext(Dispatchers.IO) {
                repository.addLibraryFolder(treeUri)
            }
            val msg = if (added) {
                "Added \"${folder.displayName}\" — add more or tap Import."
            } else {
                "\"${folder.displayName}\" is already selected."
            }
            onResult?.invoke(msg)
        }
    }

    fun removeLibraryFolder(uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeLibraryFolder(uriString)
        }
    }

    fun importSelectedFolders(targetFolders: List<SelectedLibraryFolder> = libraryFolders.value) {
        if (targetFolders.isEmpty()) {
            _bannerMessage.value = "Select at least one folder first."
            return
        }
        folderImportJob?.cancel()
        folderImportJob = viewModelScope.launch {
            val totalFolders = targetFolders.size
            val allDiscovered = ArrayList<ScannedBookFile>()
            val seenDocUris = HashSet<String>()
            var unsupported = 0
            var unreadableFolders = 0
            var hitAnySafetyLimit = false

            try {
                // Phase 1: recursively scan every selected folder, deduplicating overlapping trees
                targetFolders.forEachIndexed { idx, folder ->
                    val treeUri = Uri.parse(folder.uriString)
                    _folderImportState.value = FolderImportState(
                        isActive = true,
                        isScanning = true,
                        folderIndex = idx + 1,
                        totalFolders = totalFolders,
                        folderName = folder.displayName,
                        currentSubfolder = folder.displayName,
                        discoveredCount = allDiscovered.size,
                        unsupportedCount = unsupported
                    )
                    try {
                        val scanResult = repository.scanFolderBooks(treeUri) { subfolder, foundInFolder ->
                            _folderImportState.value = _folderImportState.value.copy(
                                currentSubfolder = subfolder,
                                discoveredCount = allDiscovered.size + foundInFolder
                            )
                        }
                        scanResult.files.forEach { file ->
                            if (seenDocUris.add(file.uri.toString())) {
                                allDiscovered.add(file)
                            }
                        }
                        unsupported += scanResult.unsupportedCount
                        if (scanResult.hitSafetyLimit) hitAnySafetyLimit = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.w(TAG, "Could not scan folder '${folder.displayName}'", e)
                        unreadableFolders++
                    }
                }

                val scopeLabel = if (totalFolders == 1) {
                    "\"${targetFolders.first().displayName}\""
                } else {
                    "$totalFolders folders"
                }

                if (allDiscovered.isEmpty()) {
                    _folderImportState.value = FolderImportState()
                    _bannerMessage.value = when {
                        unreadableFolders == totalFolders ->
                            "Couldn't read $scopeLabel. Please remove and re-add folder access."
                        unsupported > 0 ->
                            "No supported books found in $scopeLabel ($unsupported unsupported archive(s) skipped)."
                        else ->
                            "No supported books or comics found in $scopeLabel."
                    }
                    return@launch
                }

                // Phase 2: import all discovered files into offline storage, skipping duplicates
                val (existingKeys, existingSignatures) = withContext(Dispatchers.IO) {
                    repository.loadExistingImportSignatures()
                }

                var imported = 0
                var duplicates = 0
                var failed = 0
                var lastImportedKey: String? = null
                val missingCoverBooks = mutableListOf<BookEntity>()

                _folderImportState.value = _folderImportState.value.copy(
                    isScanning = false,
                    totalFolders = totalFolders,
                    discoveredCount = allDiscovered.size,
                    unsupportedCount = unsupported
                )

                allDiscovered.forEachIndexed { idx, scanned ->
                    _folderImportState.value = _folderImportState.value.copy(
                        currentFileName = scanned.displayName,
                        processedCount = idx
                    )
                    val outcome = repository.importScannedBook(scanned, existingKeys, existingSignatures)
                    when (outcome.status) {
                        FolderFileOutcomeStatus.IMPORTED -> {
                            imported++
                            lastImportedKey = outcome.book?.bookKey
                            if (outcome.book != null && outcome.book.coverPath.isNullOrBlank()) {
                                missingCoverBooks.add(outcome.book)
                            }
                        }
                        FolderFileOutcomeStatus.DUPLICATE -> duplicates++
                        FolderFileOutcomeStatus.UNSUPPORTED -> unsupported++
                        FolderFileOutcomeStatus.FAILED -> failed++
                    }
                    _folderImportState.value = _folderImportState.value.copy(
                        processedCount = idx + 1,
                        importedCount = imported,
                        skippedDuplicatesCount = duplicates,
                        unsupportedCount = unsupported,
                        failedCount = failed
                    )
                }

                if (lastImportedKey != null) {
                    _selectedBookKey.value = lastImportedKey
                }
                refreshStorageSize()
                _folderImportState.value = FolderImportState()

                val details = buildList {
                    if (duplicates > 0) add("$duplicates already in library")
                    if (unsupported > 0) add("$unsupported unsupported")
                    if (failed > 0) add("$failed failed")
                    if (unreadableFolders > 0) add("$unreadableFolders unreadable folder(s)")
                    if (hitAnySafetyLimit) add("scan limit reached")
                }
                val suffix = if (details.isNotEmpty()) " (${details.joinToString(", ")})" else ""
                _bannerMessage.value = when {
                    imported > 0 -> "Imported $imported ${pluralBooks(imported)} from $scopeLabel$suffix"
                    duplicates > 0 -> "All $duplicates ${pluralBooks(duplicates)} in $scopeLabel are already in your library"
                    else -> "No books could be imported from $scopeLabel$suffix"
                }

                // Best-effort silent background cover lookup capped to avoid rate-limiting
                if (missingCoverBooks.isNotEmpty()) {
                    launch {
                        var fetchedAny = false
                        missingCoverBooks.take(MAX_AUTO_COVER_FETCHES_PER_FOLDER).forEach { entity ->
                            if (repository.autoFetchCoverIfMissing(entity)) {
                                fetchedAny = true
                            }
                        }
                        if (fetchedAny) refreshStorageSize()
                    }
                }
            } catch (e: CancellationException) {
                val partial = _folderImportState.value.importedCount
                _folderImportState.value = FolderImportState()
                refreshStorageSize()
                _bannerMessage.value = if (partial > 0) {
                    "Folder import stopped ($partial ${pluralBooks(partial)} imported)"
                } else {
                    "Folder import cancelled"
                }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Folder import failed", e)
                _folderImportState.value = FolderImportState()
                _bannerMessage.value = e.localizedMessage ?: "Couldn't read selected folders."
            }
        }
    }

    fun cancelFolderImport() {
        folderImportJob?.cancel()
        folderImportJob = null
    }

    fun openCoverEditor(book: BookItem) {
        val latest = allBooks.value.firstOrNull { it.bookKey == book.bookKey } ?: book
        _coverEditorState.value = CoverEditorState(book = latest)
    }

    fun closeCoverEditor() {
        _coverEditorState.value = CoverEditorState()
    }

    fun searchOnlineCovers(customTitle: String? = null, customAuthor: String? = null) {
        val target = _coverEditorState.value.book ?: return
        val qTitle = customTitle?.trim()?.ifBlank { target.title } ?: target.title
        val qAuthor = customAuthor?.trim() ?: target.author
        _coverEditorState.value = _coverEditorState.value.copy(
            isSearching = true,
            candidates = emptyList(),
            statusMessage = null
        )
        viewModelScope.launch {
            val found = repository.searchFreeCovers(qTitle, qAuthor)
            _coverEditorState.value = _coverEditorState.value.copy(
                isSearching = false,
                candidates = found,
                searchPerformed = true,
                statusMessage = if (found.isEmpty()) {
                    "No free covers found online — try adjusting the title or uploading an image."
                } else null
            )
        }
    }

    fun uploadCoverFromUri(uri: Uri) {
        val target = _coverEditorState.value.book ?: return
        applyCoverChange(
            target = target,
            pendingMessage = "Saving custom cover…",
            successMessage = "Updated cover for \"${target.title}\"",
            fallbackError = "Couldn't save selected image."
        ) { repository.replaceBookCoverFromUri(target.bookKey, uri) }
    }

    fun selectOnlineCover(candidate: CoverCandidate) {
        val target = _coverEditorState.value.book ?: return
        applyCoverChange(
            target = target,
            pendingMessage = "Downloading cover from ${candidate.source}…",
            successMessage = "Applied cover from ${candidate.source}",
            fallbackError = "Couldn't download that cover."
        ) { repository.applyOnlineBookCover(target.bookKey, candidate.imageUrl) }
    }

    private fun applyCoverChange(
        target: BookItem,
        pendingMessage: String,
        successMessage: String,
        fallbackError: String,
        action: suspend () -> Result<String>
    ) {
        _coverEditorState.value = _coverEditorState.value.copy(
            isApplying = true,
            statusMessage = pendingMessage
        )
        viewModelScope.launch {
            val res = action()
            if (res.isSuccess) {
                syncCoverPathInActiveStates(target.bookKey, res.getOrNull())
                refreshStorageSize()
                _bannerMessage.value = successMessage
                _coverEditorState.value = CoverEditorState()
            } else {
                _coverEditorState.value = _coverEditorState.value.copy(
                    isApplying = false,
                    statusMessage = res.exceptionOrNull()?.localizedMessage ?: fallbackError
                )
            }
        }
    }

    fun resetCoverToGradient() {
        val target = _coverEditorState.value.book ?: return
        _coverEditorState.value = _coverEditorState.value.copy(isApplying = true)
        viewModelScope.launch {
            repository.resetBookCover(target.bookKey)
            syncCoverPathInActiveStates(target.bookKey, null)
            refreshStorageSize()
            _bannerMessage.value = "Restored default cover"
            _coverEditorState.value = CoverEditorState()
        }
    }

    private fun syncCoverPathInActiveStates(bookKey: String, newCoverPath: String?) {
        val active = _readerSession.value.book
        if (active != null && active.bookKey == bookKey) {
            _readerSession.value = _readerSession.value.copy(
                book = active.copy(coverPath = newCoverPath)
            )
        }
    }

    fun openBook(book: BookItem) {
        _selectedBookKey.value = book.bookKey
        _readerSession.value = ReaderSessionState(book = book, isLoading = true)
        viewModelScope.launch {
            val content = repository.loadBookContent(book)
            val totalPages = content.totalPages.coerceAtLeast(1)
            val currentSession = _readerSession.value
            val currentBook = currentSession.book ?: return@launch
            if (currentBook.bookKey != book.bookKey) return@launch
            _readerSession.value = ReaderSessionState(
                book = currentBook.copy(totalPages = totalPages),
                content = content,
                isLoading = false,
                showCoverPreviewModal = currentSession.showCoverPreviewModal
            )
            if (!content.warningMessage.isNullOrBlank()) {
                _bannerMessage.value = content.warningMessage
            }
        }
    }

    fun closeReader() {
        val active = _readerSession.value.book
        progressPersistJob?.cancel()
        progressPersistJob = null
        dismissDictionary()
        if (active != null) {
            viewModelScope.launch {
                repository.updateProgress(active.bookKey, active.currentChapter, active.currentPage, active.totalPages)
            }
        }
        _readerSession.value = ReaderSessionState()
    }

    fun setCoverPreviewVisible(visible: Boolean) {
        _readerSession.value = _readerSession.value.copy(showCoverPreviewModal = visible)
    }

    fun updateReadingPosition(chapterIndex: Int, pageIndex: Int, totalPages: Int) {
        val activeBook = _readerSession.value.book ?: return
        val safeTotal = totalPages.coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, safeTotal - 1)
        val pct = (((safePage + 1).toDouble() / safeTotal.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        _readerSession.value = _readerSession.value.copy(
            book = activeBook.copy(
                currentChapter = chapterIndex,
                currentPage = safePage,
                totalPages = safeTotal,
                progressPercent = pct
            )
        )
        progressPersistJob?.cancel()
        progressPersistJob = viewModelScope.launch {
            delay(200L)
            repository.updateProgress(activeBook.bookKey, chapterIndex, safePage, safeTotal)
        }
    }

    fun toggleFavorite(bookKey: String) {
        val active = _readerSession.value.book
        if (active != null && active.bookKey == bookKey) {
            _readerSession.value = _readerSession.value.copy(
                book = active.copy(favorite = !active.favorite)
            )
        }
        viewModelScope.launch { repository.toggleFavorite(bookKey) }
    }

    fun assignBookToShelf(bookKey: String, shelfId: String?) {
        viewModelScope.launch {
            repository.assignShelf(bookKey, shelfId)
            val shelfName = shelves.value.firstOrNull { it.shelfId == shelfId }?.name
            _bannerMessage.value = if (shelfName != null) "Moved to $shelfName" else "Removed from shelf"
        }
    }

    fun updateBookCategories(bookKey: String, categories: List<String>) {
        viewModelScope.launch {
            val saved = repository.updateBookCategories(bookKey, categories)
            val active = _readerSession.value.book
            if (active != null && active.bookKey == bookKey) {
                _readerSession.value = _readerSession.value.copy(
                    book = active.copy(categories = saved)
                )
            }
            _bannerMessage.value = if (saved.isEmpty()) {
                "Cleared categories"
            } else {
                "Saved ${saved.size} ${if (saved.size == 1) "category" else "categories"}"
            }
        }
    }

    fun deleteBook(bookKey: String) {
        viewModelScope.launch {
            repository.deleteBook(bookKey)
            if (_selectedBookKey.value == bookKey) _selectedBookKey.value = null
            refreshStorageSize()
            _bannerMessage.value = "Removed from library"
        }
    }

    fun createOrUpdateShelf(name: String, colorKey: ShelfColorKey, existingId: String? = null) {
        viewModelScope.launch {
            val result = repository.saveShelf(name, colorKey, existingId)
            if (result.isFailure) {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Couldn't save shelf"
            } else {
                _bannerMessage.value = if (existingId == null) "Created shelf \"$name\"" else "Updated shelf \"$name\""
            }
        }
    }

    fun deleteShelf(shelfId: String) {
        viewModelScope.launch {
            val current = _filterState.value
            if (shelfId in current.shelfIds) {
                applyFilterState(current.copy(shelfIds = current.shelfIds - shelfId))
            }
            repository.deleteShelf(shelfId)
            _bannerMessage.value = "Shelf deleted"
        }
    }

    fun addBookmark(bookKey: String, chapterIndex: Int, pageIndex: Int, label: String) {
        viewModelScope.launch {
            repository.addBookmark(bookKey, chapterIndex, pageIndex, label)
            _bannerMessage.value = "Bookmark saved"
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        viewModelScope.launch { repository.deleteBookmark(bookmarkId) }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val next = transform(settings.value)
        viewModelScope.launch {
            repository.updateSettings(next, userDisplayName)
        }
    }

    fun syncNow() {
        if (!isSignedIn) {
            _syncFeedback.value = _syncFeedback.value.copy(
                isSyncing = false,
                cloudError = null,
                message = "Offline mode — sign in with Google in Settings to sync"
            )
            _bannerMessage.value = "Offline mode — sign in with Google in Settings to sync"
            return
        }
        viewModelScope.launch {
            _syncFeedback.value = _syncFeedback.value.copy(isSyncing = true, message = "Syncing with cloud…")
            val result = repository.syncNow(settings.value, userDisplayName)
            _syncFeedback.value = if (result.isSuccess) {
                SyncFeedback(
                    isSyncing = false,
                    cloudError = null,
                    message = "Synced ${result.getOrDefault(0)} items across your devices",
                    lastSyncedEpochMs = System.currentTimeMillis()
                )
            } else {
                SyncFeedback(
                    isSyncing = false,
                    cloudError = result.exceptionOrNull()?.localizedMessage ?: "Offline — queued for later sync",
                    message = "Offline — queued for later sync",
                    lastSyncedEpochMs = _syncFeedback.value.lastSyncedEpochMs
                )
            }
        }
    }

    fun refreshStorageSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { repository.getOfflineStorageBytes() }
            _offlineBytes.value = bytes
        }
    }

    fun clearComicCache() {
        viewModelScope.launch {
            val (freed, remainingBytes) = withContext(Dispatchers.IO) {
                val freedBytes = repository.clearComicCache()
                freedBytes to repository.getOfflineStorageBytes()
            }
            _offlineBytes.value = remainingBytes
            val mb = String.format(Locale.ROOT, "%.1f MB", freed / (1024.0 * 1024.0))
            _bannerMessage.value = "Cleared comic image cache ($mb freed)"
        }
    }

    fun lookupWord(word: String, allowNetwork: Boolean = true) {
        val dictRepo = dictionaryRepository ?: return
        val cleaned = word.trim()
        if (cleaned.isEmpty()) return
        dictionaryLookupJob?.cancel()
        _dictionaryState.value = DictionaryLookupState.Loading(cleaned)
        dictionaryLookupJob = viewModelScope.launch {
            val result = dictRepo.lookup(cleaned, allowNetwork = allowNetwork)
            _dictionaryState.value = result
        }
    }

    fun dismissDictionary() {
        dictionaryLookupJob?.cancel()
        dictionaryLookupJob = null
        _dictionaryState.value = DictionaryLookupState.Idle
    }

    fun clearDictionaryStatus() {
        _dictionaryStatusMessage.value = null
    }

    fun importDictionaryFolder(treeUri: Uri) {
        val dictRepo = dictionaryRepository ?: return
        _isImportingDictionary.value = true
        _dictionaryStatusMessage.value = null
        viewModelScope.launch {
            val result = dictRepo.importFromFolderTree(treeUri)
            _isImportingDictionary.value = false
            _dictionaryStatusMessage.value = result.fold(
                onSuccess = { list ->
                    if (list.size == 1) "Added StarDict dictionary “${list.first().name}”."
                    else "Added ${list.size} StarDict dictionaries."
                },
                onFailure = { it.message ?: "Could not import StarDict folder." }
            )
        }
    }

    fun importDictionaryArchive(uri: Uri, displayName: String?) {
        val dictRepo = dictionaryRepository ?: return
        _isImportingDictionary.value = true
        _dictionaryStatusMessage.value = null
        viewModelScope.launch {
            val result = dictRepo.importFromArchive(uri, displayName)
            _isImportingDictionary.value = false
            _dictionaryStatusMessage.value = result.fold(
                onSuccess = { list ->
                    if (list.size == 1) "Added StarDict dictionary “${list.first().name}”."
                    else "Added ${list.size} StarDict dictionaries."
                },
                onFailure = { it.message ?: "Could not import StarDict archive." }
            )
        }
    }

    fun toggleDictionaryEnabled(id: String, enabled: Boolean) {
        val dictRepo = dictionaryRepository ?: return
        viewModelScope.launch { dictRepo.toggleDictionaryEnabled(id, enabled) }
    }

    fun removeDictionary(id: String) {
        val dictRepo = dictionaryRepository ?: return
        viewModelScope.launch {
            dictRepo.removeDictionary(id)
            _dictionaryStatusMessage.value = "Dictionary removed."
        }
    }

    fun clearDictionaryCache() {
        val dictRepo = dictionaryRepository ?: return
        viewModelScope.launch {
            dictRepo.clearLookupCache()
            _dictionaryStatusMessage.value = "Cleared cached definitions."
        }
    }

    private fun pluralBooks(count: Int): String = if (count == 1) "book" else "books"

    private companion object {
        const val TAG = "FolioVM"
        const val MAX_AUTO_COVER_FETCHES_PER_FOLDER = 8
    }
}
