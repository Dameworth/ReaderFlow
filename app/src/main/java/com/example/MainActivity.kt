package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import android.provider.OpenableColumns
import com.example.data.FolioRepository
import com.example.data.cloud.FolioCloudRepository
import com.example.data.dictionary.DictionaryRepository
import com.example.data.local.ReaderPreferencesStore
import com.example.foldable.FoldableController
import com.example.model.ReadingThemeMode
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOutFromFolio
import com.example.ui.components.CoverEditorDialog
import com.example.ui.components.DictionaryManagerDialog
import com.example.ui.components.DiscoverBooksDialog
import com.example.ui.components.LibraryFoldersDialog
import com.example.ui.components.ReaderTutorialDialog
import com.example.ui.library.LibraryScreen
import com.example.ui.reader.ReaderScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.shelves.ShelvesScreen
import com.example.ui.theme.FolioTheme
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.FolioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import com.example.ui.theme.AppIcons

class MainActivity : ComponentActivity() {

    private lateinit var foldableController: FoldableController
    private val pendingIncomingUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        foldableController = FoldableController(this).also { it.startObserving() }
        handleIncomingIntent(intent)

        setContent {
            FolioRoot(
                foldableController = foldableController,
                incomingUri = pendingIncomingUri.value,
                onIncomingUriConsumed = { pendingIncomingUri.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { pendingIncomingUri.value = it }
        }
    }

    override fun onDestroy() {
        foldableController.dispose()
        super.onDestroy()
    }
}

@Composable
private fun FolioRoot(
    foldableController: FoldableController,
    incomingUri: Uri?,
    onIncomingUriConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsStore = remember(context) { ReaderPreferencesStore(context.applicationContext) }
    val guestMode by prefsStore.guestModeFlow.collectAsStateWithLifecycle(initialValue = null)
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user == null && guestMode == null -> {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {}
            }
        }
        user == null && guestMode == false -> {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                AuthScreen(
                    onContinueOffline = {
                        scope.launch { prefsStore.setGuestMode(true) }
                    },
                    onAuthSuccess = {
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }
        }
        else -> {
            val sessionKey = user?.uid ?: "guest_local"
            key(sessionKey) {
                val viewModel: FolioViewModel = viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            val cloudRepo = FolioCloudRepository(db)
                            val repo = FolioRepository(app, cloudRepo)
                            val dictRepo = DictionaryRepository(app)
                            FolioViewModel(
                                repository = repo,
                                currentUserId = user?.uid,
                                userDisplayName = user?.displayName,
                                userEmail = user?.email,
                                dictionaryRepository = dictRepo
                            )
                        }
                    }
                )
                FlowReaderShell(
                    viewModel = viewModel,
                    foldableController = foldableController,
                    incomingUri = incomingUri,
                    onIncomingUriConsumed = onIncomingUriConsumed,
                    onGoogleSignInSuccess = {
                        currentUser = Firebase.auth.currentUser
                    },
                    onAfterSignOut = {
                        scope.launch { prefsStore.setGuestMode(false) }
                    }
                )
            }
        }
    }
}

@Composable
private fun FlowReaderShell(
    viewModel: FolioViewModel,
    foldableController: FoldableController,
    incomingUri: Uri?,
    onIncomingUriConsumed: () -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onAfterSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()
    val filteredBooks by viewModel.filteredBooks.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val availableCategories by viewModel.availableCategories.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val selectedShelfId by viewModel.selectedShelfId.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val selectedBookKey by viewModel.selectedBookKey.collectAsStateWithLifecycle()
    val readerSession by viewModel.readerSession.collectAsStateWithLifecycle()
    val coverEditorState by viewModel.coverEditorState.collectAsStateWithLifecycle()
    val syncFeedback by viewModel.syncFeedback.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val offlineBytes by viewModel.offlineBytes.collectAsStateWithLifecycle()
    val libraryFolders by viewModel.libraryFolders.collectAsStateWithLifecycle()
    val folderImportState by viewModel.folderImportState.collectAsStateWithLifecycle()
    val showTutorialDialog by viewModel.showTutorialDialog.collectAsStateWithLifecycle()
    val discoverState by viewModel.discoverState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val dictionaryState by viewModel.dictionaryState.collectAsStateWithLifecycle()
    val installedDictionaries by viewModel.installedDictionaries.collectAsStateWithLifecycle()
    val cachedDictionaryWordCount by viewModel.cachedDictionaryWordCount.collectAsStateWithLifecycle()
    val isImportingDictionary by viewModel.isImportingDictionary.collectAsStateWithLifecycle()
    val dictionaryStatusMessage by viewModel.dictionaryStatusMessage.collectAsStateWithLifecycle()
    val foldableState by foldableController.state.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showLibraryFoldersDialog by remember { mutableStateOf(false) }
    var showDictionaryManager by remember { mutableStateOf(false) }
    var folderDialogStatusMessage by remember { mutableStateOf<String?>(null) }

    val coverPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadCoverFromUri(uri)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // App copies discovered books internally for offline storage regardless
            }
            viewModel.addLibraryFolder(treeUri) { status ->
                folderDialogStatusMessage = status
            }
            showLibraryFoldersDialog = true
        }
    }

    val dictionaryFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importDictionaryFolder(treeUri)
        }
    }

    val dictionaryArchivePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val displayName = context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            viewModel.importDictionaryArchive(uri, displayName)
        }
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            viewModel.importFile(incomingUri)
            onIncomingUriConsumed()
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Automatically project the static book cover onto the Fold 8 outer cover screen while reading
    // and keep its bottom progress bar live as the user flips pages.
    LaunchedEffect(
        readerSession.book?.bookKey,
        readerSession.book?.coverPath,
        readerSession.book?.currentPage,
        readerSession.book?.totalPages,
        readerSession.book?.progressPercent?.toInt(),
        settings.autoCoverDisplay,
        foldableState.coverScreenAvailability
    ) {
        val activeBook = readerSession.book
        if (activeBook != null && settings.autoCoverDisplay) {
            foldableController.showBookCoverOnOuterScreen(activeBook)
        } else if (activeBook == null) {
            foldableController.dismissCoverScreen()
        }
    }

    FolioTheme(themeMode = settings.themeMode) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            val activeBook = readerSession.book
            if (activeBook != null) {
                ReaderScreen(
                    book = activeBook,
                    content = readerSession.content,
                    isLoading = readerSession.isLoading,
                    bookmarks = bookmarks.filter { it.bookKey == activeBook.bookKey },
                    settings = settings,
                    foldableState = foldableState,
                    showCoverPreviewModal = readerSession.showCoverPreviewModal,
                    onBack = {
                        foldableController.dismissCoverScreen()
                        viewModel.closeReader()
                    },
                    onPageChange = { ch, page, total ->
                        viewModel.updateReadingPosition(ch, page, total)
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(activeBook.bookKey) },
                    onAddBookmark = { ch, page, label ->
                        viewModel.addBookmark(activeBook.bookKey, ch, page, label)
                    },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) },
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onToggleCoverScreenHardware = {
                        foldableController.toggleCoverScreen(activeBook)
                    },
                    onSetCoverPreviewVisible = { viewModel.setCoverPreviewVisible(it) },
                    onCustomizeCover = { viewModel.openCoverEditor(activeBook) },
                    snackbarHostState = snackbarHostState,
                    dictionaryState = dictionaryState,
                    onWordLongPress = { word -> viewModel.lookupWord(word) },
                    onDismissDictionary = { viewModel.dismissDictionary() },
                    onRetryDictionaryOnline = { word -> viewModel.lookupWord(word, allowNetwork = true) },
                    onManageDictionaries = {
                        viewModel.clearDictionaryStatus()
                        showDictionaryManager = true
                    }
                )
            } else {
                val openFolderPicker = {
                    folderDialogStatusMessage = null
                    folderPickerLauncher.launch(null)
                }
                val openLibraryFolders = {
                    folderDialogStatusMessage = null
                    showLibraryFoldersDialog = true
                }
                val refreshLibraryFolders = {
                    if (libraryFolders.isEmpty()) {
                        openLibraryFolders()
                    } else {
                        viewModel.importSelectedFolders(libraryFolders)
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing,
                        floatingActionButton = {
                            if (destination == AppDestination.LIBRARY) {
                                if (useNavRail) {
                                    ExtendedFloatingActionButton(
                                        onClick = openLibraryFolders,
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        elevation = FloatingActionButtonDefaults.elevation(
                                            defaultElevation = 2.dp,
                                            pressedElevation = 4.dp
                                        ),
                                        icon = { Icon(AppIcons.CreateNewFolder, contentDescription = null) },
                                        text = {
                                            Text(
                                                if (libraryFolders.isNotEmpty()) {
                                                    "Folders (${libraryFolders.size})"
                                                } else {
                                                    "Add folders"
                                                }
                                            )
                                        },
                                        modifier = Modifier.testTag("import_fab")
                                    )
                                } else {
                                    FloatingActionButton(
                                        onClick = openLibraryFolders,
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        elevation = FloatingActionButtonDefaults.elevation(
                                            defaultElevation = 2.dp,
                                            pressedElevation = 4.dp
                                        ),
                                        modifier = Modifier.testTag("import_fab")
                                    ) {
                                        Icon(
                                            AppIcons.CreateNewFolder,
                                            contentDescription = stringResource(R.string.import_folders)
                                        )
                                    }
                                }
                            }
                        },
                        bottomBar = {
                            if (!useNavRail) {
                                Column {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.background,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                    ) {
                                    NavigationBarItem(
                                        selected = destination == AppDestination.LIBRARY,
                                        onClick = { viewModel.navigate(AppDestination.LIBRARY) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.LIBRARY) AppIcons.AutoStories
                                                else AppIcons.OutlinedAutoStories,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_library)) },
                                        modifier = Modifier.testTag("nav_library")
                                    )
                                    NavigationBarItem(
                                        selected = destination == AppDestination.SHELVES,
                                        onClick = { viewModel.navigate(AppDestination.SHELVES) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.SHELVES) AppIcons.CollectionsBookmark
                                                else AppIcons.OutlinedCollectionsBookmark,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_shelves)) },
                                        modifier = Modifier.testTag("nav_shelves")
                                    )
                                    NavigationBarItem(
                                        selected = destination == AppDestination.SETTINGS,
                                        onClick = { viewModel.navigate(AppDestination.SETTINGS) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.SETTINGS) Icons.Filled.Settings
                                                else Icons.Outlined.Settings,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_settings)) },
                                        modifier = Modifier.testTag("nav_settings")
                                    )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useNavRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.background,
                                    modifier = Modifier.padding(top = 8.dp)
                                ) {
                                    NavigationRailItem(
                                        selected = destination == AppDestination.LIBRARY,
                                        onClick = { viewModel.navigate(AppDestination.LIBRARY) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.LIBRARY) AppIcons.AutoStories
                                                else AppIcons.OutlinedAutoStories,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_library)) },
                                        modifier = Modifier.testTag("nav_library")
                                    )
                                    NavigationRailItem(
                                        selected = destination == AppDestination.SHELVES,
                                        onClick = { viewModel.navigate(AppDestination.SHELVES) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.SHELVES) AppIcons.CollectionsBookmark
                                                else AppIcons.OutlinedCollectionsBookmark,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_shelves)) },
                                        modifier = Modifier.testTag("nav_shelves")
                                    )
                                    NavigationRailItem(
                                        selected = destination == AppDestination.SETTINGS,
                                        onClick = { viewModel.navigate(AppDestination.SETTINGS) },
                                        icon = {
                                            Icon(
                                                if (destination == AppDestination.SETTINGS) Icons.Filled.Settings
                                                else Icons.Outlined.Settings,
                                                contentDescription = null
                                            )
                                        },
                                        label = { Text(stringResource(R.string.nav_settings)) },
                                        modifier = Modifier.testTag("nav_settings")
                                    )
                                }
                                VerticalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (destination) {
                                    AppDestination.LIBRARY -> LibraryScreen(
                                        books = filteredBooks,
                                        allBooksCount = allBooks.size,
                                        shelves = shelves,
                                        searchQuery = searchQuery,
                                        activeFilter = activeFilter,
                                        selectedShelfId = selectedShelfId,
                                        sortMode = sortMode,
                                        selectedBookKey = selectedBookKey,
                                        pendingSyncCount = pendingSyncCount,
                                        isSyncing = syncFeedback.isSyncing,
                                        isSignedIn = viewModel.isSignedIn,
                                        foldableState = foldableState,
                                        onSearchChange = { viewModel.updateSearch(it) },
                                        onFilterChange = { viewModel.setFilter(it) },
                                        onShelfFilterChange = { viewModel.selectShelfFilter(it) },
                                        onSortChange = { viewModel.setSort(it) },
                                        onSelectBook = { viewModel.selectBookForDetail(it.bookKey) },
                                        onOpenBook = { viewModel.openBook(it) },
                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                        onAssignShelf = { key, shelfId -> viewModel.assignBookToShelf(key, shelfId) },
                                        onDeleteBook = { viewModel.deleteBook(it) },
                                        onCustomizeCover = { viewModel.openCoverEditor(it) },
                                        onSyncNow = { viewModel.syncNow() },
                                        folderImportState = folderImportState,
                                        selectedFolderCount = libraryFolders.size,
                                        onImportFolderClick = openLibraryFolders,
                                        onCancelFolderImport = { viewModel.cancelFolderImport() },
                                        onHelpClick = { viewModel.openTutorial() },
                                        onDiscoverBooksClick = { viewModel.openDiscoverBooks() },
                                        allBooks = allBooks,
                                        availableCategories = availableCategories,
                                        filterState = filterState,
                                        onFilterStateChange = { viewModel.applyFilterState(it) },
                                        onUpdateBookCategories = { key, cats -> viewModel.updateBookCategories(key, cats) },
                                        isRefreshingFolders = folderImportState.isActive,
                                        onRefreshFoldersClick = refreshLibraryFolders
                                    )

                                    AppDestination.SHELVES -> ShelvesScreen(
                                        books = allBooks,
                                        shelves = shelves,
                                        bookmarks = bookmarks,
                                        onCreateOrUpdateShelf = { name, color, id ->
                                            viewModel.createOrUpdateShelf(name, color, id)
                                        },
                                        onDeleteShelf = { viewModel.deleteShelf(it) },
                                        onOpenShelfInLibrary = { shelfId ->
                                            viewModel.selectShelfFilter(shelfId)
                                            viewModel.navigate(AppDestination.LIBRARY)
                                        },
                                        onOpenFilterInLibrary = { filter ->
                                            viewModel.selectShelfFilter(null)
                                            viewModel.setFilter(filter)
                                            viewModel.navigate(AppDestination.LIBRARY)
                                        },
                                        onOpenBookmark = { bm ->
                                            val target = allBooks.firstOrNull { it.bookKey == bm.bookKey }
                                            if (target != null) {
                                                viewModel.openBook(
                                                    target.copy(
                                                        currentChapter = bm.chapterIndex,
                                                        currentPage = bm.pageIndex
                                                    )
                                                )
                                            }
                                        },
                                        onDeleteBookmark = { viewModel.deleteBookmark(it) },
                                        isRefreshingFolders = folderImportState.isActive,
                                        onRefreshFoldersClick = refreshLibraryFolders
                                    )

                                    AppDestination.SETTINGS -> SettingsScreen(
                                        isSignedIn = viewModel.isSignedIn,
                                        userEmail = viewModel.userEmail,
                                        settings = settings,
                                        syncFeedback = syncFeedback,
                                        pendingSyncCount = pendingSyncCount,
                                        offlineBytes = offlineBytes,
                                        foldableState = foldableState,
                                        onUpdateSettings = { viewModel.updateSettings(it) },
                                        onSyncNow = { viewModel.syncNow() },
                                        onSignInWithGoogle = {
                                            onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                onAuthSuccess = onGoogleSignInSuccess,
                                                onAuthError = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onAuthCancelled = {}
                                            )
                                        },
                                        onClearComicCache = { viewModel.clearComicCache() },
                                        onPreviewCoverScreen = {
                                            val previewBook = allBooks.firstOrNull { it.bookKey == selectedBookKey }
                                                ?: allBooks.firstOrNull()
                                            if (previewBook != null) {
                                                viewModel.openBook(previewBook)
                                                viewModel.setCoverPreviewVisible(true)
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Add a folder of books first to preview a cover.")
                                                }
                                            }
                                        },
                                        onSignOut = {
                                            foldableController.dismissCoverScreen()
                                            signOutFromFolio(
                                                credentialManager = credentialManager,
                                                scope = scope,
                                                onComplete = onAfterSignOut
                                            )
                                        },
                                        selectedFolderCount = libraryFolders.size,
                                        onManageFoldersClick = openLibraryFolders,
                                        isRefreshingFolders = folderImportState.isActive,
                                        onRefreshFoldersClick = refreshLibraryFolders,
                                        installedDictionaryCount = installedDictionaries.size,
                                        onManageDictionariesClick = {
                                            viewModel.clearDictionaryStatus()
                                            showDictionaryManager = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showLibraryFoldersDialog) {
                    LibraryFoldersDialog(
                        folders = libraryFolders,
                        isImporting = folderImportState.isActive,
                        statusMessage = folderDialogStatusMessage,
                        onAddFolder = openFolderPicker,
                        onRemoveFolder = { folder ->
                            folderDialogStatusMessage = null
                            viewModel.removeLibraryFolder(folder.uriString)
                        },
                        onScanAndImportAll = {
                            folderDialogStatusMessage = null
                            showLibraryFoldersDialog = false
                            viewModel.importSelectedFolders(libraryFolders)
                        },
                        onDismiss = {
                            folderDialogStatusMessage = null
                            showLibraryFoldersDialog = false
                        }
                    )
                }

                if (showTutorialDialog && !showLibraryFoldersDialog && !discoverState.isOpen) {
                    ReaderTutorialDialog(
                        onDismiss = { viewModel.dismissTutorial() }
                    )
                }

                if (discoverState.isOpen) {
                    DiscoverBooksDialog(
                        state = discoverState,
                        onQueryChange = { viewModel.updateDiscoverQuery(it) },
                        onSearchSubmit = { viewModel.searchDiscoverBooks(it) },
                        onLoadMore = { viewModel.loadNextDiscoverPage() },
                        onAddBook = { viewModel.addDiscoverBook(it) },
                        onOpenAddedBook = { viewModel.openAddedDiscoverBook(it) },
                        onDismiss = { viewModel.closeDiscoverBooks() }
                    )
                }
            }

            if (coverEditorState.book != null) {
                CoverEditorDialog(
                    state = coverEditorState,
                    onDismiss = { viewModel.closeCoverEditor() },
                    onUploadPhotoClick = {
                        coverPhotoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSearchOnline = { title, author ->
                        viewModel.searchOnlineCovers(title, author)
                    },
                    onSelectCandidate = { candidate ->
                        viewModel.selectOnlineCover(candidate)
                    },
                    onResetToGradient = { viewModel.resetCoverToGradient() }
                )
            }

            if (showDictionaryManager) {
                DictionaryManagerDialog(
                    dictionaries = installedDictionaries,
                    cachedWordCount = cachedDictionaryWordCount,
                    isImporting = isImportingDictionary,
                    statusMessage = dictionaryStatusMessage,
                    onImportFolderClick = { dictionaryFolderPickerLauncher.launch(null) },
                    onImportArchiveClick = { dictionaryArchivePickerLauncher.launch(arrayOf("*/*")) },
                    onToggleEnabled = { id, enabled -> viewModel.toggleDictionaryEnabled(id, enabled) },
                    onRemoveDictionary = { id -> viewModel.removeDictionary(id) },
                    onClearCache = { viewModel.clearDictionaryCache() },
                    onDismiss = {
                        viewModel.clearDictionaryStatus()
                        showDictionaryManager = false
                    }
                )
            }
        }
    }
}
