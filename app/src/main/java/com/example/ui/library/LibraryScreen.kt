package com.example.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.foldable.CoverScreenAvailability
import com.example.foldable.FoldableUiState
import com.example.model.BookItem
import com.example.model.LibraryContentType
import com.example.model.LibraryFilter
import com.example.model.LibraryFilterState
import com.example.model.LibrarySort
import com.example.model.PageLengthFilter
import com.example.model.ReadingStatus
import com.example.model.ShelfItem
import com.example.model.SyncState
import com.example.ui.components.BookCategoriesDialog
import com.example.ui.components.BookCoverArtwork
import com.example.ui.components.BookGridCard
import com.example.ui.components.LibraryFiltersSheet
import com.example.ui.components.RefreshFoldersButton
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.FolderImportState
import com.example.ui.theme.AppIcons

private val VisibleLibraryFilters = LibraryFilter.entries.filter { it != LibraryFilter.OFFLINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    books: List<BookItem>,
    allBooksCount: Int,
    shelves: List<ShelfItem>,
    searchQuery: String,
    activeFilter: LibraryFilter,
    selectedShelfId: String?,
    sortMode: LibrarySort,
    selectedBookKey: String?,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    isSignedIn: Boolean,
    foldableState: FoldableUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onShelfFilterChange: (String?) -> Unit,
    onSortChange: (LibrarySort) -> Unit,
    onSelectBook: (BookItem) -> Unit,
    onOpenBook: (BookItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAssignShelf: (String, String?) -> Unit,
    onDeleteBook: (String) -> Unit,
    onCustomizeCover: (BookItem) -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier,
    folderImportState: FolderImportState = FolderImportState(),
    selectedFolderCount: Int = 0,
    onImportFolderClick: () -> Unit = {},
    onCancelFolderImport: () -> Unit = {},
    onHelpClick: () -> Unit = {},
    onDiscoverBooksClick: () -> Unit = {},
    allBooks: List<BookItem> = books,
    availableCategories: List<String> = emptyList(),
    filterState: LibraryFilterState = LibraryFilterState(),
    onFilterStateChange: (LibraryFilterState) -> Unit = {},
    onUpdateBookCategories: (String, List<String>) -> Unit = { _, _ -> },
    isRefreshingFolders: Boolean = false,
    onRefreshFoldersClick: () -> Unit = {}
) {
    var bookActionTarget by remember { mutableStateOf<BookItem?>(null) }
    var bookPendingDelete by remember { mutableStateOf<BookItem?>(null) }
    var bookEditingCategories by remember { mutableStateOf<BookItem?>(null) }
    var showFiltersSheet by remember { mutableStateOf(false) }

    val hasAnyFilter = !filterState.isEmpty || activeFilter != LibraryFilter.ALL || selectedShelfId != null

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 820.dp
        val columns = when {
            maxWidth >= 1150.dp -> 4
            maxWidth >= 820.dp -> 3
            maxWidth >= 560.dp -> 3
            else -> 2
        }

        val activeDetailBook = remember(books, selectedBookKey) {
            books.firstOrNull { it.bookKey == selectedBookKey } ?: books.firstOrNull()
        }

        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 16.dp)
            ) {
                LibraryHeader(
                    bookCount = allBooksCount,
                    pendingSyncCount = pendingSyncCount,
                    isSyncing = isSyncing,
                    isSignedIn = isSignedIn,
                    isRefreshingFolders = isRefreshingFolders,
                    sortMode = sortMode,
                    onSortChange = onSortChange,
                    onSyncNow = onSyncNow,
                    onRefreshFoldersClick = onRefreshFoldersClick,
                    onHelpClick = onHelpClick,
                    onDiscoverBooksClick = onDiscoverBooksClick
                )

                Spacer(Modifier.height(10.dp))

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = "Search titles, authors, categories…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )

                Spacer(Modifier.height(10.dp))

                // Multi-filter button + active constraint pills + quick chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeFilterCount = filterState.activeCount
                    FilterChip(
                        selected = activeFilterCount > 0,
                        onClick = { showFiltersSheet = true },
                        label = {
                            Text(
                                text = if (activeFilterCount > 0) {
                                    "${stringResource(R.string.filters)} ($activeFilterCount)"
                                } else {
                                    stringResource(R.string.filters)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("open_filters_button")
                    )

                    if (activeFilterCount > 1) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                onFilterStateChange(LibraryFilterState())
                                onShelfFilterChange(null)
                                onFilterChange(LibraryFilter.ALL)
                            },
                            label = { Text("Clear", style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear all filters",
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            modifier = Modifier.testTag("clear_all_filter_chips")
                        )
                    }

                    // Active removable pills for sheet-only constraints
                    if (filterState.pageLength != PageLengthFilter.ANY) {
                        FilterChip(
                            selected = true,
                            onClick = {
                                onFilterStateChange(filterState.copy(pageLength = PageLengthFilter.ANY))
                            },
                            label = { Text(filterState.pageLength.label, maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "Remove page filter", modifier = Modifier.size(14.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    filterState.formats.sortedBy { it.label }.forEach { fmt ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                onFilterStateChange(filterState.copy(formats = filterState.formats - fmt))
                            },
                            label = { Text(fmt.label, maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "Remove ${fmt.label}", modifier = Modifier.size(14.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    if (filterState.offlineOnly) {
                        FilterChip(
                            selected = true,
                            onClick = {
                                onFilterStateChange(filterState.copy(offlineOnly = false))
                            },
                            label = { Text("Offline", maxLines = 1) },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "Remove offline filter", modifier = Modifier.size(14.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    // Quick status chip: Unread
                    val unreadSelected = ReadingStatus.UNREAD in filterState.statuses
                    FilterChip(
                        selected = unreadSelected,
                        onClick = {
                            val next = if (unreadSelected) {
                                filterState.statuses - ReadingStatus.UNREAD
                            } else {
                                filterState.statuses + ReadingStatus.UNREAD
                            }
                            onFilterStateChange(filterState.copy(statuses = next))
                        },
                        label = { Text("Unread", style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("filter_unread")
                    )

                    VisibleLibraryFilters.forEach { filter ->
                        val selected = when (filter) {
                            LibraryFilter.ALL -> !hasAnyFilter
                            LibraryFilter.READING -> ReadingStatus.READING in filterState.statuses ||
                                (activeFilter == LibraryFilter.READING && filterState.isEmpty)
                            LibraryFilter.COMICS -> filterState.contentType == LibraryContentType.COMICS ||
                                (activeFilter == LibraryFilter.COMICS && filterState.isEmpty)
                            LibraryFilter.BOOKS -> filterState.contentType == LibraryContentType.BOOKS ||
                                (activeFilter == LibraryFilter.BOOKS && filterState.isEmpty)
                            LibraryFilter.FAVORITES -> filterState.favoritesOnly ||
                                (activeFilter == LibraryFilter.FAVORITES && filterState.isEmpty)
                            LibraryFilter.OFFLINE -> filterState.offlineOnly
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                when (filter) {
                                    LibraryFilter.ALL -> {
                                        onFilterStateChange(LibraryFilterState())
                                        onShelfFilterChange(null)
                                        onFilterChange(LibraryFilter.ALL)
                                    }
                                    LibraryFilter.READING -> {
                                        val next = if (ReadingStatus.READING in filterState.statuses) {
                                            filterState.statuses - ReadingStatus.READING
                                        } else {
                                            filterState.statuses + ReadingStatus.READING
                                        }
                                        onFilterStateChange(filterState.copy(statuses = next))
                                    }
                                    LibraryFilter.COMICS -> {
                                        val next = if (filterState.contentType == LibraryContentType.COMICS) {
                                            LibraryContentType.ALL
                                        } else {
                                            LibraryContentType.COMICS
                                        }
                                        onFilterStateChange(filterState.copy(contentType = next))
                                    }
                                    LibraryFilter.BOOKS -> {
                                        val next = if (filterState.contentType == LibraryContentType.BOOKS) {
                                            LibraryContentType.ALL
                                        } else {
                                            LibraryContentType.BOOKS
                                        }
                                        onFilterStateChange(filterState.copy(contentType = next))
                                    }
                                    LibraryFilter.FAVORITES -> {
                                        onFilterStateChange(filterState.copy(favoritesOnly = !filterState.favoritesOnly))
                                    }
                                    LibraryFilter.OFFLINE -> {
                                        onFilterStateChange(filterState.copy(offlineOnly = !filterState.offlineOnly))
                                    }
                                }
                            },
                            label = {
                                Text(filter.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                        )
                    }

                    availableCategories.forEach { category ->
                        val existing = filterState.categories.firstOrNull { it.equals(category, ignoreCase = true) }
                        val selected = existing != null
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val nextCats = if (existing != null) {
                                    filterState.categories - existing
                                } else {
                                    filterState.categories + category
                                }
                                onFilterStateChange(filterState.copy(categories = nextCats))
                            },
                            label = { Text(category, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("filter_category_$category")
                        )
                    }

                    shelves.forEach { shelf ->
                        val selected = shelf.shelfId in filterState.shelfIds ||
                            (selectedShelfId == shelf.shelfId && filterState.isEmpty)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val nextShelves = if (shelf.shelfId in filterState.shelfIds) {
                                    filterState.shelfIds - shelf.shelfId
                                } else {
                                    filterState.shelfIds + shelf.shelfId
                                }
                                onFilterStateChange(filterState.copy(shelfIds = nextShelves))
                            },
                            label = { Text(shelf.name, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(shelf.colorKey.color)
                                )
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (folderImportState.isActive) {
                    FolderImportProgressCard(
                        state = folderImportState,
                        onCancel = onCancelFolderImport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    )
                }

                if (books.isEmpty()) {
                    if (allBooksCount > 0 && (searchQuery.isNotBlank() || hasAnyFilter)) {
                        NoMatchingBooksState(
                            searchQuery = searchQuery,
                            onClearFilters = {
                                onSearchChange("")
                                onFilterStateChange(LibraryFilterState())
                                onShelfFilterChange(null)
                                onFilterChange(LibraryFilter.ALL)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    } else {
                        EmptyLibraryState(
                            selectedFolderCount = selectedFolderCount,
                            onImportFolderClick = onImportFolderClick,
                            onDiscoverBooksClick = onDiscoverBooksClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                } else {
                    // Continue reading hero card when viewing unfiltered Library on compact/medium
                    val topBook = remember(books) { books.maxByOrNull { it.lastReadEpochMs } }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (!isWideLayout && searchQuery.isBlank() && !hasAnyFilter && topBook != null) {
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(columns) }) {
                                ContinueReadingBanner(
                                    book = topBook,
                                    isSignedIn = isSignedIn,
                                    onOpen = { onOpenBook(topBook) },
                                    onMoreClick = { bookActionTarget = topBook }
                                )
                            }
                        }

                        items(books, key = { it.bookKey }) { book ->
                            BookGridCard(
                                book = book,
                                isSelected = isWideLayout && activeDetailBook?.bookKey == book.bookKey,
                                showSyncBadge = isSignedIn,
                                onClick = {
                                    if (isWideLayout) onSelectBook(book) else onOpenBook(book)
                                },
                                onLongClick = { bookActionTarget = book },
                                onMoreClick = if (!isWideLayout) ({ bookActionTarget = book }) else null
                            )
                        }
                    }
                }
            }

            // Canonical List-Detail Inspector Pane on wide screens & tablets
            if (isWideLayout && activeDetailBook != null) {
                HorizontalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                BookDetailInspectorPane(
                    book = activeDetailBook,
                    shelves = shelves,
                    isSignedIn = isSignedIn,
                    foldableState = foldableState,
                    onOpen = { onOpenBook(activeDetailBook) },
                    onToggleFavorite = { onToggleFavorite(activeDetailBook.bookKey) },
                    onAssignShelf = { shelfId -> onAssignShelf(activeDetailBook.bookKey, shelfId) },
                    onEditCategories = { bookEditingCategories = activeDetailBook },
                    onCustomizeCover = { onCustomizeCover(activeDetailBook) },
                    onDelete = { bookPendingDelete = activeDetailBook },
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                )
            }
        }
    }

    bookActionTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { bookActionTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            BookDetailInspectorPane(
                book = target,
                shelves = shelves,
                isSignedIn = isSignedIn,
                foldableState = foldableState,
                onOpen = {
                    bookActionTarget = null
                    onOpenBook(target)
                },
                onToggleFavorite = {
                    onToggleFavorite(target.bookKey)
                    bookActionTarget = target.copy(favorite = !target.favorite)
                },
                onAssignShelf = { shelfId ->
                    onAssignShelf(target.bookKey, shelfId)
                    bookActionTarget = target.copy(shelfId = shelfId)
                },
                onEditCategories = { bookEditingCategories = target },
                onCustomizeCover = {
                    bookActionTarget = null
                    onCustomizeCover(target)
                },
                onDelete = {
                    bookActionTarget = null
                    bookPendingDelete = target
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )
        }
    }

    bookPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { bookPendingDelete = null },
            title = {
                Text(
                    text = "Remove \"${pending.title}\"?",
                    fontFamily = NewsreaderFontFamily
                )
            },
            text = {
                Text("This removes the book and its saved bookmarks from this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBook(pending.bookKey)
                        bookPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_book_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { bookPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    bookEditingCategories?.let { target ->
        BookCategoriesDialog(
            book = target,
            existingCategories = availableCategories,
            onSave = { updated ->
                onUpdateBookCategories(target.bookKey, updated)
                if (bookActionTarget?.bookKey == target.bookKey) {
                    bookActionTarget = bookActionTarget?.copy(categories = updated)
                }
                bookEditingCategories = null
            },
            onDismiss = { bookEditingCategories = null }
        )
    }

    if (showFiltersSheet) {
        LibraryFiltersSheet(
            allBooks = allBooks,
            availableCategories = availableCategories,
            shelves = shelves,
            initialState = filterState,
            searchQuery = searchQuery,
            onApply = { next ->
                onFilterStateChange(next)
                showFiltersSheet = false
            },
            onDismiss = { showFiltersSheet = false }
        )
    }
}

@Composable
private fun LibraryHeader(
    bookCount: Int,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    isSignedIn: Boolean,
    isRefreshingFolders: Boolean,
    sortMode: LibrarySort,
    onSortChange: (LibrarySort) -> Unit,
    onSyncNow: () -> Unit,
    onRefreshFoldersClick: () -> Unit,
    onHelpClick: () -> Unit,
    onDiscoverBooksClick: () -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Library",
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val statusLabel = when {
                !isSignedIn -> "Offline mode"
                pendingSyncCount > 0 -> "$pendingSyncCount pending sync"
                else -> "Offline & synced"
            }
            Text(
                text = "$bookCount ${if (bookCount == 1) "title" else "titles"} · $statusLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        RefreshFoldersButton(
            isRefreshing = isRefreshingFolders,
            onClick = onRefreshFoldersClick,
            testTag = "library_refresh_button"
        )

        IconButton(
            onClick = onDiscoverBooksClick,
            modifier = Modifier.testTag("discover_books_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = stringResource(R.string.cd_discover_books),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        if (isSignedIn) {
            IconButton(
                onClick = onSyncNow,
                modifier = Modifier.testTag("sync_now_button")
            ) {
                Icon(
                    imageVector = when {
                        isSyncing -> AppIcons.Sync
                        pendingSyncCount > 0 -> AppIcons.CloudOff
                        else -> AppIcons.CloudDone
                    },
                    contentDescription = stringResource(R.string.cd_sync_status),
                    tint = if (pendingSyncCount > 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondary
                )
            }
        }

        Box {
            IconButton(
                onClick = { showSortMenu = true },
                modifier = Modifier.testTag("sort_menu_button")
            ) {
                Icon(
                    imageVector = AppIcons.Sort,
                    contentDescription = "Sort library",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false }
            ) {
                LibrarySort.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = mode.label,
                                fontWeight = if (mode == sortMode) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSortChange(mode)
                            showSortMenu = false
                        }
                    )
                }
            }
        }

        IconButton(
            onClick = onHelpClick,
            modifier = Modifier.testTag("library_tutorial_button")
        ) {
            Icon(
                imageVector = AppIcons.OutlinedHelpOutline,
                contentDescription = stringResource(R.string.cd_reader_guide),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun ContinueReadingBanner(
    book: BookItem,
    isSignedIn: Boolean,
    onOpen: () -> Unit,
    onMoreClick: () -> Unit
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("continue_reading_card")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .aspectRatio(0.68f)
                    .clip(RoundedCornerShape(6.dp))
            ) {
                BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CONTINUE READING",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.testTag("banner_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Book options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = book.title,
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${book.author} · ${book.format.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (book.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Page ${book.currentPage + 1} of ${book.totalPages} (${book.progressPercent.toInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isSignedIn && book.lastDeviceName.isNotBlank()) {
                        Text(
                            text = book.lastDeviceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookDetailInspectorPane(
    book: BookItem,
    shelves: List<ShelfItem>,
    isSignedIn: Boolean,
    foldableState: FoldableUiState,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAssignShelf: (String?) -> Unit,
    onEditCategories: () -> Unit,
    onCustomizeCover: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showShelfMenu by remember { mutableStateOf(false) }
    val currentShelf = shelves.firstOrNull { it.shelfId == book.shelfId }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(172.dp)
                .aspectRatio(0.68f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpen)
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onCustomizeCover,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("inspector_customize_cover_button")
        ) {
            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Customize cover")
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = book.title,
            fontFamily = NewsreaderFontFamily,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = book.author,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = book.format.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.OfflinePin,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = book.readableSizeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        LinearProgressIndicator(
            progress = { (book.progressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${book.progressPercent.toInt()}% complete · Page ${book.currentPage + 1}/${book.totalPages}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("inspector_read_button")
        ) {
            Icon(AppIcons.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (book.progressPercent > 0.5) "Resume reading" else "Start reading")
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { showShelfMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = currentShelf?.name ?: "Add to shelf",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DropdownMenu(expanded = showShelfMenu, onDismissRequest = { showShelfMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("No shelf") },
                        onClick = {
                            onAssignShelf(null)
                            showShelfMenu = false
                        }
                    )
                    shelves.forEach { shelf ->
                        DropdownMenuItem(
                            text = { Text(shelf.name) },
                            onClick = {
                                onAssignShelf(shelf.shelfId)
                                showShelfMenu = false
                            }
                        )
                    }
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (book.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = if (book.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("inspector_delete_book_button")
            ) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_book),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Categories section
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Categories",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onEditCategories,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("inspector_edit_categories_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (book.categories.isEmpty()) "Add" else "Edit")
                }
            }
            if (book.categories.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    book.categories.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "No categories attached.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = book.description.ifBlank { "Stored privately in your FlowReader offline library." },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )

        if (foldableState.coverScreenAvailability != CoverScreenAvailability.UNSUPPORTED) {
            Spacer(Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.OutlinedDevicesFold,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Cover Display",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = foldableState.coverScreenStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (isSignedIn && book.syncState != SyncState.LOCAL) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Cloud sync: ${book.syncState.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (book.syncState == SyncState.SYNCED) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NoMatchingBooksState(
    searchQuery: String,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (searchQuery.isNotBlank()) "No matches for \"$searchQuery\"" else "No books in this view",
            fontFamily = NewsreaderFontFamily,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Try a different title, author, or filter.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        OutlinedButton(
            onClick = onClearFilters,
            modifier = Modifier.testTag("clear_filters_button")
        ) {
            Text("Clear search & filters")
        }
    }
}

@Composable
private fun FolderImportProgressCard(
    state: FolderImportState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag("folder_import_progress_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isScanning) {
                            if (state.totalFolders > 1) {
                                "Scanning folder ${state.folderIndex} of ${state.totalFolders} · ${state.folderName}"
                            } else {
                                "Scanning \"${state.folderName}\"…"
                            }
                        } else {
                            if (state.totalFolders > 1) {
                                "Importing ${state.processedCount} of ${state.discoveredCount} (${state.totalFolders} folders)"
                            } else {
                                "Importing ${state.processedCount} of ${state.discoveredCount}"
                            }
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.isScanning) {
                            "${state.discoveredCount} found · ${state.currentSubfolder}"
                        } else {
                            state.currentFileName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_folder_import_button")
                ) {
                    Text("Cancel")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (state.isScanning || state.discoveredCount <= 0) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            } else {
                LinearProgressIndicator(
                    progress = {
                        (state.processedCount.toFloat() / state.discoveredCount.toFloat()).coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    selectedFolderCount: Int,
    onImportFolderClick: () -> Unit,
    onDiscoverBooksClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = AppIcons.OutlinedAutoStories,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_library_title),
            fontFamily = NewsreaderFontFamily,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_library_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onImportFolderClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("empty_import_folder_button")
        ) {
            Icon(AppIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (selectedFolderCount > 0) {
                    "Manage folders ($selectedFolderCount)"
                } else {
                    stringResource(R.string.select_folders)
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onDiscoverBooksClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("empty_discover_books_button")
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Browse free books")
        }
    }
}
