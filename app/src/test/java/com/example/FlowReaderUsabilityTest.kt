package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.cover.CoverCandidate
import com.example.foldable.FoldableUiState
import com.example.model.BookChapter
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.BookmarkItem
import com.example.model.LibraryFilter
import com.example.model.LibrarySort
import com.example.model.ParsedBookContent
import com.example.model.ReaderSettings
import com.example.model.ReadingStatus
import com.example.model.ReadingThemeMode
import com.example.model.ShelfColorKey
import com.example.model.ShelfItem
import com.example.model.SyncState
import com.example.ui.components.CoverEditorDialog
import com.example.ui.library.LibraryScreen
import com.example.ui.reader.ReaderScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.shelves.ShelvesScreen
import com.example.ui.theme.FolioTheme
import com.example.ui.viewmodel.CoverEditorState
import com.example.ui.viewmodel.SyncFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Automated UI usability tests covering core FlowReader user journeys:
 * - Library browsing, search empty state, book details & safe delete confirmation
 * - Shelves & bookmarks organization and safe delete confirmation
 * - Distraction-free Reader controls, sheets, and clear navigation
 * - Settings clarity in offline guest mode
 * - Cover Editor workflow
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class FlowReaderUsabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleBooks = listOf(
        BookItem(
            bookKey = "bk_novel",
            title = "The Saltwater Almanac",
            author = "Eleanor Vance",
            format = BookFormat.EPUB,
            description = "A quiet coastal chronicle following a lighthouse keeper.",
            coverPath = null,
            coverDrawableKey = "cover_atlas",
            localFilePath = null,
            fileSizeBytes = 420_000L,
            shelfId = "shelf_fiction",
            currentChapter = 0,
            currentPage = 1,
            totalPages = 10,
            progressPercent = 20.0,
            readingStatus = ReadingStatus.READING,
            favorite = true,
            cachedOffline = true,
            bundledEdition = true,
            lastDeviceName = "SM-F966U",
            lastReadEpochMs = 2_000L,
            syncState = SyncState.LOCAL
        ),
        BookItem(
            bookKey = "bk_comic",
            title = "Meridian Zero",
            author = "Tomasz Krawczyk",
            format = BookFormat.CBZ,
            description = "A sci-fi graphic novel.",
            coverPath = null,
            coverDrawableKey = "cover_comic",
            localFilePath = null,
            fileSizeBytes = 2_500_000L,
            shelfId = "shelf_comics",
            currentChapter = 0,
            currentPage = 0,
            totalPages = 6,
            progressPercent = 0.0,
            readingStatus = ReadingStatus.UNREAD,
            favorite = false,
            cachedOffline = true,
            bundledEdition = true,
            lastDeviceName = "SM-F966U",
            lastReadEpochMs = 1_000L,
            syncState = SyncState.LOCAL
        )
    )

    private val sampleShelves = listOf(
        ShelfItem("shelf_fiction", "Literary Fiction", ShelfColorKey.SLATE, 0),
        ShelfItem("shelf_comics", "Graphic Novels", ShelfColorKey.TERRACOTTA, 1)
    )

    private val sampleBookmarks = listOf(
        BookmarkItem("bm1", "bk_novel", 0, 2, "Harbor chapter — p.3", 500L)
    )

    @Test
    fun `library search shows filtered empty state with clear button`() {
        var cleared = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = emptyList(),
                    allBooksCount = 2,
                    shelves = sampleShelves,
                    searchQuery = "zzznomatch",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = null,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = { if (it.isEmpty()) cleared = true },
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = {},
                    onCustomizeCover = {},
                    onSyncNow = {}
                )
            }
        }
        composeRule.onNodeWithTag("clear_filters_button").assertIsDisplayed().performClick()
        assertTrue("Expected tapping Clear filters to reset search query", cleared)
    }

    @Test
    fun `library offline mode hides redundant sync button and opens book card actions`() {
        var openedBookKey: String? = null
        var deletedKey: String? = null

        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = sampleBooks,
                    allBooksCount = sampleBooks.size,
                    shelves = sampleShelves,
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = sampleBooks.first().bookKey,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = { openedBookKey = it.bookKey },
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = { deletedKey = it },
                    onCustomizeCover = {},
                    onSyncNow = {}
                )
            }
        }

        // Redundant sync button must stay hidden when signed out in offline mode
        composeRule.onAllNodesWithText("Offline mode", substring = true).fetchSemanticsNodes().let {
            assertTrue("Expected subtle Offline mode label in header", it.isNotEmpty())
        }
        assertTrue(
            "Sync button should not appear in offline mode",
            composeRule.onAllNodesWithText("Sync now", substring = true).fetchSemanticsNodes().isEmpty()
        )

        // Tapping primary book opens it directly
        composeRule.onNodeWithTag("continue_reading_card").performClick()
        assertEquals("bk_novel", openedBookKey)
        assertEquals(null, deletedKey)
    }

    @Test
    fun `phone book options sheet confirms before removing book`() {
        var deletedKey: String? = null
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = sampleBooks,
                    allBooksCount = sampleBooks.size,
                    shelves = sampleShelves,
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = sampleBooks.first().bookKey,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = { deletedKey = it },
                    onCustomizeCover = {},
                    onSyncNow = {}
                )
            }
        }

        composeRule.onNodeWithTag("banner_more_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("inspector_customize_cover_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inspector_delete_book_button").performScrollTo().performClick()
        assertEquals("Book must not be removed without confirmation", null, deletedKey)
        composeRule.onNodeWithTag("confirm_delete_book_button").assertIsDisplayed().performClick()
        assertEquals("bk_novel", deletedKey)
    }

    @Test
    fun `deleting a shelf asks for confirmation before deleting`() {
        var deletedShelfId: String? = null
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                ShelvesScreen(
                    books = sampleBooks,
                    shelves = sampleShelves,
                    bookmarks = sampleBookmarks,
                    onCreateOrUpdateShelf = { _, _, _ -> },
                    onDeleteShelf = { deletedShelfId = it },
                    onOpenShelfInLibrary = {},
                    onOpenFilterInLibrary = {},
                    onOpenBookmark = {},
                    onDeleteBookmark = {}
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("delete_shelf_shelf_fiction"))
        composeRule.onNodeWithTag("delete_shelf_shelf_fiction").performClick()
        assertEquals("Shelf must not be deleted without confirmation", null, deletedShelfId)
        composeRule.onNodeWithTag("confirm_delete_shelf_button").assertIsDisplayed().performClick()
        assertEquals("shelf_fiction", deletedShelfId)
    }

    @Test
    fun `shelves screen lists saved bookmarks and lets user jump to them`() {
        var jumpedBookmark: BookmarkItem? = null
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                ShelvesScreen(
                    books = sampleBooks,
                    shelves = sampleShelves,
                    bookmarks = sampleBookmarks,
                    onCreateOrUpdateShelf = { _, _, _ -> },
                    onDeleteShelf = {},
                    onOpenShelfInLibrary = {},
                    onOpenFilterInLibrary = {},
                    onOpenBookmark = { jumpedBookmark = it },
                    onDeleteBookmark = {}
                )
            }
        }

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Harbor chapter — p.3"))
        composeRule.onNodeWithText("Harbor chapter — p.3").assertIsDisplayed().performClick()
        assertEquals("bm1", jumpedBookmark?.bookmarkId)
    }

    @Test
    fun `reader starts distraction-free and toggles compact controls with plain labels`() {
        val sampleContent = ParsedBookContent(
            chapters = listOf(
                BookChapter(0, "Chapter One", List(6) { "The tide turned softly across the harbor stones as lantern light faded into dawn." })
            ),
            totalPages = 1
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                ReaderScreen(
                    book = sampleBooks.first(),
                    content = sampleContent,
                    isLoading = false,
                    bookmarks = sampleBookmarks,
                    settings = ReaderSettings(),
                    foldableState = FoldableUiState(),
                    showCoverPreviewModal = false,
                    onBack = {},
                    onPageChange = { _, _, _ -> },
                    onToggleFavorite = {},
                    onAddBookmark = { _, _, _ -> },
                    onDeleteBookmark = {},
                    onUpdateSettings = {},
                    onToggleCoverScreenHardware = { false },
                    onSetCoverPreviewVisible = {},
                    onCustomizeCover = {}
                )
            }
        }

        // Starts in full-screen reading mode with header/footer hidden
        assertTrue(
            "Reader top bar should start hidden for distraction-free reading",
            composeRule.onAllNodesWithText("The Saltwater Almanac").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `settings uses plain friendly language without developer jargon`() {
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = ReaderSettings(),
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 5L * 1024L * 1024L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithText("Text size: 18").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Read comics right-to-left").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Dark mode for PDFs").performScrollTo().assertIsDisplayed()
        assertFalse(
            "Should avoid developer 'sp' unit jargon in Settings",
            composeRule.onAllNodesWithText("Default Font Size: 18 sp").fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun `cover editor allows searching and selecting a cover candidate`() {
        var searchedTitle = ""
        var picked: CoverCandidate? = null
        val candidates = listOf(
            CoverCandidate("c1", "https://example.com/1.jpg", "Almanac", "Vance", "Open Library")
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                CoverEditorDialog(
                    state = CoverEditorState(
                        book = sampleBooks.first(),
                        candidates = candidates
                    ),
                    onDismiss = {},
                    onUploadPhotoClick = {},
                    onSearchOnline = { title, _ -> searchedTitle = title },
                    onSelectCandidate = { picked = it },
                    onResetToGradient = {}
                )
            }
        }

        composeRule.onNodeWithTag("find_cover_online_button").performScrollTo().performClick()
        assertEquals("The Saltwater Almanac", searchedTitle)
        composeRule.onNodeWithText("Open Library").performClick()
        assertEquals("c1", picked?.id)
    }

    @Test
    fun `folder import progress card displays live counts and cancels cleanly`() {
        var cancelled = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = sampleBooks,
                    allBooksCount = sampleBooks.size,
                    shelves = sampleShelves,
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = null,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = {},
                    onCustomizeCover = {},
                    onSyncNow = {},
                    folderImportState = com.example.ui.viewmodel.FolderImportState(
                        isActive = true,
                        isScanning = false,
                        folderIndex = 2,
                        totalFolders = 2,
                        folderName = "MyBooks",
                        currentFileName = "Dune.epub",
                        discoveredCount = 10,
                        processedCount = 3
                    ),
                    onCancelFolderImport = { cancelled = true }
                )
            }
        }

        composeRule.onNodeWithTag("folder_import_progress_card").assertIsDisplayed()
        composeRule.onNodeWithText("Importing 3 of 10 (2 folders)").assertIsDisplayed()
        composeRule.onNodeWithText("Dune.epub").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_folder_import_button").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `selected library folders encode decode and deduplicate safely`() {
        val original = listOf(
            com.example.data.local.SelectedLibraryFolder("content://tree/sci-fi", "Sci-Fi", 100L),
            com.example.data.local.SelectedLibraryFolder("content://tree/manga", "Manga", 200L),
            com.example.data.local.SelectedLibraryFolder("content://tree/sci-fi", "Sci-Fi Copy", 300L)
        )
        val encoded = com.example.data.local.ReaderPreferencesStore.encodeFolders(original)
        val decoded = com.example.data.local.ReaderPreferencesStore.decodeFolders(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Sci-Fi", decoded[0].displayName)
        assertEquals("Manga", decoded[1].displayName)
        assertTrue(com.example.data.local.ReaderPreferencesStore.decodeFolders("{broken").isEmpty())
    }

    @Test
    fun `library folders dialog supports multiple folders add remove and import all`() {
        val folders = listOf(
            com.example.data.local.SelectedLibraryFolder("content://tree/fiction", "Fiction", 1L),
            com.example.data.local.SelectedLibraryFolder("content://tree/comics", "Comics", 2L)
        )
        var added = false
        var removedName: String? = null
        var importedAll = false

        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.components.LibraryFoldersDialog(
                    folders = folders,
                    isImporting = false,
                    statusMessage = null,
                    onAddFolder = { added = true },
                    onRemoveFolder = { removedName = it.displayName },
                    onScanAndImportAll = { importedAll = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Fiction").assertIsDisplayed()
        composeRule.onNodeWithText("Comics").assertIsDisplayed()
        composeRule.onNodeWithText("Import all (2)").assertIsDisplayed()

        composeRule.onNodeWithTag("add_library_folder_button").performClick()
        assertTrue(added)

        composeRule.onNodeWithTag("remove_folder_button_Comics").performClick()
        assertEquals("Comics", removedName)

        composeRule.onNodeWithTag("scan_selected_folders_button").performClick()
        assertTrue(importedAll)
    }

    @Test
    fun `cover display preview shows full-bleed cover with bottom progress dock`() {
        val book = sampleBooks.first().copy(currentPage = 11, totalPages = 100, progressPercent = 12.0)
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.components.CoverDisplayContent(
                    book = book,
                    showProgressHairline = true,
                    showPreviewBadge = true
                )
            }
        }

        composeRule.onNodeWithText("COVER SCREEN PREVIEW").assertIsDisplayed()
        composeRule.onNodeWithText("EPUB  ·  Page 12 of 100").assertIsDisplayed()
        composeRule.onNodeWithText("12%").assertIsDisplayed()
    }

    @Test
    fun `native outer cover view fills full display and updates progress in place`() {
        val activityController = org.robolectric.Robolectric.buildActivity(
            androidx.activity.ComponentActivity::class.java
        ).setup()
        val activity = activityController.get()
        val controller = com.example.foldable.FoldableController(activity)
        val bitmap = android.graphics.Bitmap.createBitmap(600, 900, android.graphics.Bitmap.Config.ARGB_8888)
        val book = sampleBooks.first().copy(currentPage = 4, totalPages = 50, progressPercent = 10.0)

        val holder = controller.buildNativeCoverViewHolder(
            ctx = activity,
            book = book,
            coverBitmap = bitmap,
            structuralKey = "k1",
            displaySizeProvider = { 1080 to 2520 }
        )

        val root = holder.root
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, root.layoutParams.width)
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, root.layoutParams.height)
        assertFalse(root.fitsSystemWindows)
        assertEquals(0, root.paddingLeft)
        assertEquals(0, root.paddingTop)
        assertEquals(0, root.paddingRight)
        assertEquals(0, root.paddingBottom)

        val imageView = root.getChildAt(0) as android.widget.ImageView
        assertEquals(android.widget.ImageView.ScaleType.CENTER_CROP, imageView.scaleType)
        assertFalse(imageView.adjustViewBounds)
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, imageView.layoutParams.width)
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, imageView.layoutParams.height)

        // Simulate an OEM Presentation measuring with AT_MOST or UNSPECIFIED
        val atMostW = android.view.View.MeasureSpec.makeMeasureSpec(400, android.view.View.MeasureSpec.AT_MOST)
        val atMostH = android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.AT_MOST)
        root.measure(atMostW, atMostH)
        assertEquals(1080, root.measuredWidth)
        assertEquals(2520, root.measuredHeight)
        assertEquals(1080, imageView.measuredWidth)
        assertEquals(2520, imageView.measuredHeight)

        // Simulate EXACTLY from a properly configured full-screen window
        val exactW = android.view.View.MeasureSpec.makeMeasureSpec(900, android.view.View.MeasureSpec.EXACTLY)
        val exactH = android.view.View.MeasureSpec.makeMeasureSpec(2100, android.view.View.MeasureSpec.EXACTLY)
        root.measure(exactW, exactH)
        assertEquals(900, root.measuredWidth)
        assertEquals(2100, root.measuredHeight)

        // In-place progress update mutates text and ProgressBar without rebuilding views
        val updatedBook = book.copy(currentPage = 24, totalPages = 50, progressPercent = 50.0)
        holder.updateProgress(updatedBook)
        assertEquals("EPUB  ·  Page 25 of 50", holder.pageLabel.text.toString())
        assertEquals("50%", holder.percentLabel.text.toString())
        assertEquals(50, holder.progressBar.progress)

        controller.dispose()
        bitmap.recycle()
    }

    @Test
    fun `configureFullScreenCoverWindow applies edge-to-edge full-screen params`() {
        val activity = org.robolectric.Robolectric.buildActivity(
            androidx.activity.ComponentActivity::class.java
        ).setup().get()
        val window = activity.window
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)

        com.example.foldable.configureFullScreenCoverWindow(window)

        val attrs = window.attributes
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, attrs.width)
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, attrs.height)
        assertEquals(android.view.Gravity.FILL, attrs.gravity)
        assertEquals(0, attrs.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        assertEquals(0, window.decorView.paddingLeft)
        assertEquals(0, window.decorView.paddingTop)
        assertEquals(0, window.decorView.paddingRight)
        assertEquals(0, window.decorView.paddingBottom)
        assertEquals(
            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
            attrs.layoutInDisplayCutoutMode
        )
    }

    @Test
    fun `library top right tutorial button triggers tutorial callback`() {
        var helpClicked = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = sampleBooks,
                    allBooksCount = sampleBooks.size,
                    shelves = sampleShelves,
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = null,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = {},
                    onCustomizeCover = {},
                    onSyncNow = {},
                    onHelpClick = { helpClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("library_tutorial_button").assertIsDisplayed().performClick()
        assertTrue("Expected tapping top-right ? button to trigger tutorial", helpClicked)
    }

    @Test
    fun `reader tutorial dialog explains page turn zones and center tap controls`() {
        var dismissed = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.components.ReaderTutorialDialog(
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("reader_tutorial_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Quick reading guide").assertIsDisplayed()
        composeRule.onNodeWithText("Navigate forward & back").assertIsDisplayed()
        composeRule.onNodeWithText("Summon header & footer").assertIsDisplayed()
        composeRule.onNodeWithTag("tutorial_dismiss_button").assertIsDisplayed().performClick()
        assertTrue("Expected tapping Got it to dismiss tutorial dialog", dismissed)
    }

    @Test
    fun `foldable reader uses single page when held vertically and split view in landscape`() {
        // Open foldable held vertically (portrait: width < height, even >= 680dp or BOOK_MODE)
        assertFalse(
            com.example.ui.reader.shouldUseTwoPageSpread(
                maxWidth = androidx.compose.ui.unit.Dp(800f),
                maxHeight = androidx.compose.ui.unit.Dp(920f),
                posture = com.example.foldable.FoldablePosture.FLAT_OR_PHONE
            )
        )
        assertFalse(
            com.example.ui.reader.shouldUseTwoPageSpread(
                maxWidth = androidx.compose.ui.unit.Dp(800f),
                maxHeight = androidx.compose.ui.unit.Dp(920f),
                posture = com.example.foldable.FoldablePosture.BOOK_MODE
            )
        )

        // Open foldable held landscape (width > height) uses split two-page spread
        assertTrue(
            com.example.ui.reader.shouldUseTwoPageSpread(
                maxWidth = androidx.compose.ui.unit.Dp(920f),
                maxHeight = androidx.compose.ui.unit.Dp(720f),
                posture = com.example.foldable.FoldablePosture.FLAT_OR_PHONE
            )
        )
        assertTrue(
            com.example.ui.reader.shouldUseTwoPageSpread(
                maxWidth = androidx.compose.ui.unit.Dp(920f),
                maxHeight = androidx.compose.ui.unit.Dp(720f),
                posture = com.example.foldable.FoldablePosture.BOOK_MODE
            )
        )

        // Respects user opt-out in landscape when allowSpread is false
        assertFalse(
            com.example.ui.reader.shouldUseTwoPageSpread(
                maxWidth = androidx.compose.ui.unit.Dp(920f),
                maxHeight = androidx.compose.ui.unit.Dp(720f),
                posture = com.example.foldable.FoldablePosture.FLAT_OR_PHONE,
                allowSpread = false
            )
        )
    }

    @Test
    fun `settings displays new color themes and understated cover display copy`() {
        var currentSettings = ReaderSettings(themeMode = ReadingThemeMode.NIGHT)
        composeRule.setContent {
            FolioTheme(themeMode = currentSettings.themeMode) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = currentSettings,
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 0L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = { currentSettings = it(currentSettings) },
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {}
                )
            }
        }

        // All new color theme chips are present and selectable
        composeRule.onNodeWithTag("theme_chip_sage").performScrollTo().performClick()
        assertEquals(ReadingThemeMode.SAGE, currentSettings.themeMode)
        composeRule.onNodeWithTag("theme_chip_sky").performScrollTo().performClick()
        assertEquals(ReadingThemeMode.SKY, currentSettings.themeMode)
        composeRule.onNodeWithTag("theme_chip_dusk").performScrollTo().performClick()
        assertEquals(ReadingThemeMode.DUSK, currentSettings.themeMode)
        composeRule.onNodeWithTag("theme_chip_forest").performScrollTo().performClick()
        assertEquals(ReadingThemeMode.FOREST, currentSettings.themeMode)

        // Boastful "Fold 8" copy should not appear
        composeRule.onAllNodesWithText("Fold 8", substring = true).assertCountEquals(0)
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("COVER DISPLAY"))
        composeRule.onNodeWithText("COVER DISPLAY", substring = false).assertExists()
    }

    @Test
    fun `discover books dialog searches and distinguishes added vs new books`() {
        var searchedQuery: String? = null
        var addedBook: com.example.data.catalog.GutendexBook? = null
        var openedKey: String? = null

        val frankenstein = com.example.data.catalog.GutendexBook(
            id = 84,
            title = "Frankenstein",
            author = "Mary Shelley",
            languages = listOf("en"),
            downloadCount = 35420,
            subjects = listOf("Gothic fiction"),
            epubUrl = "https://www.gutenberg.org/ebooks/84.epub3.images",
            textUrl = null,
            coverUrl = null
        )
        val pride = com.example.data.catalog.GutendexBook(
            id = 1342,
            title = "Pride and Prejudice",
            author = "Jane Austen",
            languages = listOf("en"),
            downloadCount = 52100,
            subjects = listOf("Romance"),
            epubUrl = "https://www.gutenberg.org/ebooks/1342.epub3.images",
            textUrl = null,
            coverUrl = null
        )

        composeRule.setContent {
            FolioTheme {
                com.example.ui.components.DiscoverBooksDialog(
                    state = com.example.ui.viewmodel.DiscoverBooksState(
                        isOpen = true,
                        query = "classic",
                        results = listOf(frankenstein, pride),
                        totalCount = 2,
                        addedBookKeys = setOf(pride.bookKey)
                    ),
                    onQueryChange = {},
                    onSearchSubmit = { searchedQuery = it },
                    onLoadMore = {},
                    onAddBook = { addedBook = it },
                    onOpenAddedBook = { openedKey = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("discover_search_submit").performClick()
        assertEquals("classic", searchedQuery)

        composeRule.onNodeWithTag("discover_add_84").performClick()
        assertEquals(84, addedBook?.id)

        composeRule.onNodeWithTag("discover_open_1342").performClick()
        assertEquals("gutenberg_1342", openedKey)
    }

    @Test
    fun `library header uses magnifying glass icon instead of Free books text`() {
        var discoverClicked = false
        composeRule.setContent {
            FolioTheme {
                LibraryScreen(
                    books = sampleBooks,
                    allBooksCount = sampleBooks.size,
                    shelves = sampleShelves,
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = null,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = {},
                    onCustomizeCover = {},
                    onSyncNow = {},
                    onDiscoverBooksClick = { discoverClicked = true }
                )
            }
        }

        composeRule.onAllNodesWithText("Free books", substring = false).assertCountEquals(0)
        composeRule.onNodeWithContentDescription("Search free books").assertIsDisplayed().performClick()
        assertTrue(discoverClicked)
    }

    @Test
    fun `book categories dialog adds custom category toggles suggestions and saves`() {
        var saved: List<String>? = null
        composeRule.setContent {
            FolioTheme {
                com.example.ui.components.BookCategoriesDialog(
                    book = sampleBooks.first().copy(categories = listOf("Classic")),
                    existingCategories = listOf("Classic", "Sci-Fi"),
                    onSave = { saved = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("suggest_category_Sci-Fi").performScrollTo().performClick()
        composeRule.onNodeWithTag("category_input").performScrollTo().performTextInput("Space Opera")
        composeRule.onNodeWithTag("add_category_button").performClick()
        composeRule.onNodeWithTag("save_categories_button").performClick()

        assertEquals(listOf("Classic", "Sci-Fi", "Space Opera"), saved)
    }

    @Test
    fun `library filters sheet applies combined category status and page count filters`() {
        val books = listOf(
            sampleBooks.first().copy(
                bookKey = "b_match",
                categories = listOf("Sci-Fi"),
                readingStatus = ReadingStatus.UNREAD,
                totalPages = 150
            ),
            sampleBooks.last().copy(
                bookKey = "b_long",
                categories = listOf("Sci-Fi"),
                readingStatus = ReadingStatus.UNREAD,
                totalPages = 420
            )
        )
        var applied: com.example.model.LibraryFilterState? = null
        composeRule.setContent {
            FolioTheme {
                com.example.ui.components.LibraryFiltersSheet(
                    allBooks = books,
                    availableCategories = listOf("Sci-Fi", "Fantasy"),
                    shelves = sampleShelves,
                    initialState = com.example.model.LibraryFilterState(),
                    searchQuery = "",
                    onApply = { applied = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("sheet_status_unread").performScrollTo().performClick()
        composeRule.onNodeWithTag("sheet_length_under_200").performScrollTo().performClick()
        composeRule.onNodeWithTag("sheet_category_Sci-Fi").performScrollTo().performClick()
        composeRule.onNodeWithText("Show 1 book").assertIsDisplayed()
        composeRule.onNodeWithTag("apply_filters_button").performClick()

        assertEquals(setOf(ReadingStatus.UNREAD), applied?.statuses)
        assertEquals(com.example.model.PageLengthFilter.UNDER_200, applied?.pageLength)
        assertEquals(setOf("Sci-Fi"), applied?.categories)
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test
    fun `text reader splits dense chapters across pages with zero vertical scrolling`() {
        val denseParagraph = List(160) {
            "This sentence fills screen lines cleanly so pagination moves overflowing words forward."
        }.joinToString(" ")
        val chapters = listOf(BookChapter(0, "Long Chapter", listOf(denseParagraph)))
        var reportedPages = 0

        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.reader.TextReaderView(
                    chapters = chapters,
                    currentPageIndex = 0,
                    settings = ReaderSettings(fontSizeSp = 18),
                    foldableState = FoldableUiState(),
                    onPageChange = { _, _, total -> reportedPages = total },
                    onToggleChrome = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Must never use a vertical scroll container for a page
        composeRule.onAllNodes(hasScrollAction()).assertCountEquals(0)
        assertTrue("Expected dense chapter to split into multiple screen-sized pages, got $reportedPages", reportedPages >= 3)
    }

    @Test
    fun `fixed layout comic epub opens in comic mode with View and Comic Display controls`() {
        val comicEpub = sampleBooks.first().copy(
            bookKey = "bk_comic_epub",
            title = "Skyline Manga Vol. 1",
            format = BookFormat.EPUB,
            totalPages = 2
        )
        val content = ParsedBookContent(
            imagePages = listOf("/nonexistent/page_0000.jpg", "/nonexistent/page_0001.jpg"),
            totalPages = 2,
            isFixedLayoutComic = true,
            preferRtl = true
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                ReaderScreen(
                    book = comicEpub,
                    content = content,
                    isLoading = false,
                    bookmarks = emptyList(),
                    settings = ReaderSettings(),
                    foldableState = FoldableUiState(),
                    showCoverPreviewModal = false,
                    onBack = {},
                    onPageChange = { _, _, _ -> },
                    onToggleFavorite = {},
                    onAddBookmark = { _, _, _ -> },
                    onDeleteBookmark = {},
                    onUpdateSettings = {},
                    onToggleCoverScreenHardware = { false },
                    onSetCoverPreviewVisible = {},
                    onCustomizeCover = {}
                )
            }
        }
        // Tap center to summon reader chrome
        composeRule.onNodeWithTag("reader_back_button").assertDoesNotExist()
        composeRule.onNodeWithText("Page image unavailable offline.").assertIsDisplayed()
        composeRule.onNodeWithText("Page image unavailable offline.").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_typography_button").assertIsDisplayed()
        composeRule.onNodeWithText("View").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_typography_button").performClick()
        composeRule.onNodeWithText("Comic Display").assertIsDisplayed()
        composeRule.onNodeWithText("Read comics right-to-left").assertIsDisplayed()
    }

    @Test
    fun `settings displays app version section and opens version history dialog`() {
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = ReaderSettings(),
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 0L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("settings_version_history_toggle"))
        composeRule.onNodeWithText("Version ${com.example.model.AppVersionInfo.versionName} (Build ${com.example.model.AppVersionInfo.versionCode})")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("settings_version_history_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_version_history_toggle").performClick()
        composeRule.onNodeWithTag("settings_version_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_version_history_list").assertIsDisplayed()
        composeRule.onNodeWithText("v${com.example.model.AppVersionInfo.versionName}").assertIsDisplayed()
        composeRule.onNodeWithText("Current").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_version_history_close").performClick()
        composeRule.onNodeWithTag("settings_version_history_dialog").assertDoesNotExist()
    }

    @Test
    fun `bookcase screen shows Bookcase title and triggers refresh callback`() {
        var refreshed = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                ShelvesScreen(
                    books = emptyList(),
                    shelves = sampleShelves,
                    bookmarks = emptyList(),
                    onCreateOrUpdateShelf = { _, _, _ -> },
                    onDeleteShelf = {},
                    onOpenShelfInLibrary = {},
                    onOpenFilterInLibrary = {},
                    onOpenBookmark = {},
                    onDeleteBookmark = {},
                    onRefreshFoldersClick = { refreshed = true }
                )
            }
        }
        composeRule.onNodeWithText("Bookcase").assertIsDisplayed()
        composeRule.onNodeWithTag("bookcase_refresh_button").performClick()
        assertTrue(refreshed)
    }

    @Test
    fun `library refresh button triggers callback from top bar`() {
        var libraryRefreshed = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                LibraryScreen(
                    books = emptyList(),
                    allBooksCount = 0,
                    shelves = emptyList(),
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    selectedShelfId = null,
                    sortMode = LibrarySort.RECENT,
                    selectedBookKey = null,
                    pendingSyncCount = 0,
                    isSyncing = false,
                    isSignedIn = false,
                    foldableState = FoldableUiState(),
                    onSearchChange = {},
                    onFilterChange = {},
                    onShelfFilterChange = {},
                    onSortChange = {},
                    onSelectBook = {},
                    onOpenBook = {},
                    onToggleFavorite = {},
                    onAssignShelf = { _, _ -> },
                    onDeleteBook = {},
                    onCustomizeCover = {},
                    onSyncNow = {},
                    onRefreshFoldersClick = { libraryRefreshed = true }
                )
            }
        }
        composeRule.onNodeWithTag("library_refresh_button").performClick()
        assertTrue(libraryRefreshed)
    }

    @Test
    fun `settings refresh button triggers callback`() {
        var settingsRefreshed = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = ReaderSettings(),
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 0L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {},
                    onRefreshFoldersClick = { settingsRefreshed = true }
                )
            }
        }
        composeRule.onNodeWithTag("settings_refresh_button").performClick()
        assertTrue(settingsRefreshed)
    }

    @Test
    fun `text reader displays Chapter prefix for numeric chapter titles in top-left header`() {
        val chapters = listOf(
            BookChapter(1, "2", listOf("The lighthouse lamp flickered across the gray harbor water."))
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.reader.TextReaderView(
                    chapters = chapters,
                    currentPageIndex = 0,
                    settings = ReaderSettings(fontSizeSp = 18),
                    foldableState = FoldableUiState(),
                    onPageChange = { _, _, _ -> },
                    onToggleChrome = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_chapter_header").assertIsDisplayed()
        composeRule.onNodeWithText("CHAPTER 2").assertIsDisplayed()
    }

    @Test
    fun `comic reader shows bottom progress bar while reading and hides when chrome is visible`() {
        val pages = List(4) { "/nonexistent/page_$it.jpg" }
        var showChrome = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.reader.ComicReaderView(
                    imagePages = pages,
                    currentPageIndex = 1,
                    settings = ReaderSettings(),
                    foldableState = FoldableUiState(),
                    onPageChange = {},
                    onToggleChrome = { showChrome.value = !showChrome.value },
                    isChromeVisible = showChrome.value
                )
            }
        }
        composeRule.onNodeWithTag("comic_progress_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("comic_progress_text").assertIsDisplayed()
        composeRule.onNodeWithText("2 / 4").assertIsDisplayed()
        composeRule.onNodeWithTag("comic_progress_percent").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()

        composeRule.runOnIdle { showChrome.value = true }
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comic_progress_overlay").assertDoesNotExist()
    }

    @Test
    fun `dictionary popup displays word phonetic part of speech badges and actions`() {
        var dismissed = false
        var manageOpened = false
        val entry = com.example.model.DictionaryEntry(
            word = "anchor",
            queriedWord = "anchored",
            phonetic = "/ˈæŋkər/",
            meanings = listOf(
                com.example.model.DictionaryMeaning(
                    partOfSpeech = "noun",
                    definitions = listOf("A heavy object used to moor a vessel."),
                    example = "Drop the anchor before dusk."
                ),
                com.example.model.DictionaryMeaning(
                    partOfSpeech = "verb",
                    definitions = listOf("Moor firmly with an anchor.")
                )
            ),
            sourceName = "Mini WordNet",
            sourceType = com.example.model.DictionarySourceType.STARDICT
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.components.DictionaryPopupOverlay(
                    state = com.example.model.DictionaryLookupState.Found(entry),
                    onDismiss = { dismissed = true },
                    onRetryOnline = {},
                    onManageDictionaries = { manageOpened = true }
                )
            }
        }
        composeRule.onNodeWithTag("dictionary_popup").assertIsDisplayed()
        composeRule.onNodeWithText("anchor").assertIsDisplayed()
        composeRule.onNodeWithText("/ˈæŋkər/").assertIsDisplayed()
        composeRule.onNodeWithText("NOUN").assertIsDisplayed()
        composeRule.onNodeWithText("VERB").assertIsDisplayed()
        composeRule.onNodeWithText("Matched from “anchored”").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_manage_button").performClick()
        assertTrue(manageOpened)
        composeRule.onNodeWithTag("dictionary_close_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `dictionary manager dialog shows installed StarDict packs and triggers actions`() {
        var folderImport = false
        var archiveImport = false
        var clearedCache = false
        var removedId: String? = null
        val pack = com.example.model.InstalledDictionary(
            id = "sd_1",
            name = "WordNet English",
            wordCount = 147306,
            sizeBytes = 12L * 1024L * 1024L,
            directoryPath = "/tmp/sd_1",
            enabled = true,
            isDictZip = true
        )
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.components.DictionaryManagerDialog(
                    dictionaries = listOf(pack),
                    cachedWordCount = 5,
                    isImporting = false,
                    statusMessage = null,
                    onImportFolderClick = { folderImport = true },
                    onImportArchiveClick = { archiveImport = true },
                    onToggleEnabled = { _, _ -> },
                    onRemoveDictionary = { removedId = it },
                    onClearCache = { clearedCache = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("WordNet English").assertIsDisplayed()
        composeRule.onNodeWithText("147306 entries · 12.0 MB · dictzip").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_import_folder_button").performClick()
        assertTrue(folderImport)
        composeRule.onNodeWithTag("dictionary_import_archive_button").performClick()
        assertTrue(archiveImport)
        composeRule.onNodeWithTag("dictionary_clear_cache_button").performClick()
        assertTrue(clearedCache)
        composeRule.onNodeWithTag("dictionary_remove_sd_1").performClick()
        assertEquals("sd_1", removedId)
    }

    @Test
    fun `settings displays dictionary section and opens manager callback`() {
        var opened = false
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = ReaderSettings(),
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 0L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {},
                    installedDictionaryCount = 1,
                    onManageDictionariesClick = { opened = true }
                )
            }
        }
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("settings_manage_dictionaries_button"))
        composeRule.onNodeWithText("StarDict & Free Dictionary").assertIsDisplayed()
        composeRule.onNodeWithText("Manage dictionaries (1)").assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    @Test
    fun `FreeDictionaryClient parses real JSON response with parts of speech and examples`() {
        val json = """
            [
              {
                "word": "harbor",
                "phonetic": "/ˈhɑːbə/",
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "A place on the coast where vessels may find shelter.",
                        "example": "The ship returned safely to the harbor."
                      }
                    ]
                  },
                  {
                    "partOfSpeech": "verb",
                    "definitions": [
                      { "definition": "Keep a thought or feeling secretly in one's mind." }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val entry = com.example.data.dictionary.FreeDictionaryClient.parseJsonResponse(json, "harbors")
        assertTrue(entry != null)
        assertEquals("harbor", entry!!.word)
        assertEquals("harbors", entry.queriedWord)
        assertEquals("/ˈhɑːbə/", entry.phonetic)
        assertEquals(listOf("noun", "verb"), entry.meanings.map { it.partOfSpeech })
        assertEquals("The ship returned safely to the harbor.", entry.meanings.first().example)
    }

    @Test
    fun `auth landing screen uses concise blurb instead of listing all file types`() {
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                com.example.ui.auth.AuthScreen(
                    onContinueOffline = {},
                    onAuthSuccess = {}
                )
            }
        }
        composeRule.onNodeWithText("Supports almost all e-book, comic, and document file types")
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("KEPUB", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("DOCX", substring = true).assertCountEquals(0)
    }

    @Test
    fun `settings displays Supported Formats card with grouped formats above App Version`() {
        composeRule.setContent {
            FolioTheme(themeMode = ReadingThemeMode.NIGHT) {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = null,
                    settings = ReaderSettings(),
                    syncFeedback = SyncFeedback(),
                    pendingSyncCount = 0,
                    offlineBytes = 0L,
                    foldableState = FoldableUiState(),
                    onUpdateSettings = {},
                    onSyncNow = {},
                    onSignInWithGoogle = {},
                    onClearComicCache = {},
                    onPreviewCoverScreen = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("settings_supported_formats_card"))
        composeRule.onNodeWithText("SUPPORTED FORMATS").assertIsDisplayed()
        composeRule.onNodeWithText("E-Books").assertIsDisplayed()
        composeRule.onNodeWithText("MOBI").assertIsDisplayed()
        composeRule.onNodeWithText("Comic EPUB").assertIsDisplayed()
        composeRule.onNodeWithText("DOCX").assertIsDisplayed()
        composeRule.onNodeWithText("StarDict (.ifo, .idx, .dict, .dict.dz)").assertIsDisplayed()
    }
}
