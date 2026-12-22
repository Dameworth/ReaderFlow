package com.example.ui.shelves

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BookItem
import com.example.model.BookmarkItem
import com.example.model.LibraryFilter
import com.example.model.ReadingStatus
import com.example.model.ShelfColorKey
import com.example.model.ShelfItem
import com.example.ui.components.RefreshFoldersButton
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.AppIcons

@Composable
fun ShelvesScreen(
    books: List<BookItem>,
    shelves: List<ShelfItem>,
    bookmarks: List<BookmarkItem>,
    onCreateOrUpdateShelf: (String, ShelfColorKey, String?) -> Unit,
    onDeleteShelf: (String) -> Unit,
    onOpenShelfInLibrary: (String?) -> Unit,
    onOpenFilterInLibrary: (LibraryFilter) -> Unit,
    onOpenBookmark: (BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    modifier: Modifier = Modifier,
    isRefreshingFolders: Boolean = false,
    onRefreshFoldersClick: () -> Unit = {}
) {
    var editingShelf by remember { mutableStateOf<ShelfItem?>(null) }
    var shelfPendingDelete by remember { mutableStateOf<ShelfItem?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    val summary = remember(books) {
        var reading = 0
        var comics = 0
        var offline = 0
        var favorites = 0
        val perShelf = HashMap<String, Int>()
        val titles = HashMap<String, String>(books.size)
        books.forEach { book ->
            if (book.readingStatus == ReadingStatus.READING) reading++
            if (book.format.isComic) comics++
            if (book.cachedOffline) offline++
            if (book.favorite) favorites++
            book.shelfId?.let { sid -> perShelf[sid] = (perShelf[sid] ?: 0) + 1 }
            titles[book.bookKey] = book.title
        }
        ShelvesSummary(reading, comics, offline, favorites, perShelf, titles)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nav_shelves),
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${shelves.size} ${if (shelves.size == 1) "shelf" else "shelves"} · ${bookmarks.size} ${if (bookmarks.size == 1) "bookmark" else "bookmarks"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RefreshFoldersButton(
                isRefreshing = isRefreshingFolders,
                onClick = onRefreshFoldersClick,
                testTag = "bookcase_refresh_button"
            )
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = {
                    editingShelf = null
                    showDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("create_shelf_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New shelf")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "SMART COLLECTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmartCollectionTile(
                        title = "Reading Now",
                        count = summary.readingCount,
                        icon = AppIcons.OutlinedAutoStories,
                        onClick = { onOpenFilterInLibrary(LibraryFilter.READING) },
                        modifier = Modifier.weight(1f)
                    )
                    SmartCollectionTile(
                        title = "Comic Books",
                        count = summary.comicCount,
                        icon = AppIcons.OutlinedCollections,
                        onClick = { onOpenFilterInLibrary(LibraryFilter.COMICS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SmartCollectionTile(
                        title = "Stored Offline",
                        count = summary.offlineCount,
                        icon = AppIcons.OutlinedOfflinePin,
                        onClick = { onOpenFilterInLibrary(LibraryFilter.OFFLINE) },
                        modifier = Modifier.weight(1f)
                    )
                    SmartCollectionTile(
                        title = "Favorites",
                        count = summary.favoriteCount,
                        icon = Icons.Outlined.FavoriteBorder,
                        onClick = { onOpenFilterInLibrary(LibraryFilter.FAVORITES) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "CUSTOM SHELVES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            if (shelves.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.empty_shelves_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_shelves_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(shelves, key = { it.shelfId }) { shelf ->
                    val count = summary.shelfCounts[shelf.shelfId] ?: 0
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenShelfInLibrary(shelf.shelfId) }
                            .testTag("shelf_card_${shelf.shelfId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(shelf.colorKey.color)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shelf.name,
                                    fontFamily = NewsreaderFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$count ${if (count == 1) "title" else "titles"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingShelf = shelf
                                    showDialog = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit shelf",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { shelfPendingDelete = shelf },
                                modifier = Modifier.testTag("delete_shelf_${shelf.shelfId}")
                            ) {
                                Icon(
                                    imageVector = AppIcons.DeleteOutline,
                                    contentDescription = "Delete shelf",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "SAVED BOOKMARKS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                items(bookmarks, key = { it.bookmarkId }) { bm ->
                    val bookTitle = summary.bookTitles[bm.bookKey] ?: "Book"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBookmark(bm) }
                            .testTag("bookmark_card_${bm.bookmarkId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = AppIcons.OutlinedBookmarkBorder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bm.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$bookTitle · Page ${bm.pageIndex + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.bookmarkId) }) {
                                Icon(
                                    imageVector = AppIcons.DeleteOutline,
                                    contentDescription = "Delete bookmark",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    shelfPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { shelfPendingDelete = null },
            title = {
                Text(
                    text = "Delete \"${pending.name}\"?",
                    fontFamily = NewsreaderFontFamily
                )
            },
            text = {
                Text("Books on this shelf will stay safe in your library.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteShelf(pending.shelfId)
                        shelfPendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_shelf_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { shelfPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDialog) {
        ShelfEditorDialog(
            initial = editingShelf,
            onDismiss = { showDialog = false },
            onSave = { name, color ->
                onCreateOrUpdateShelf(name, color, editingShelf?.shelfId)
                showDialog = false
            }
        )
    }
}

private data class ShelvesSummary(
    val readingCount: Int,
    val comicCount: Int,
    val offlineCount: Int,
    val favoriteCount: Int,
    val shelfCounts: Map<String, Int>,
    val bookTitles: Map<String, String>
)

@Composable
private fun SmartCollectionTile(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = count.toString(),
                fontFamily = NewsreaderFontFamily,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ShelfEditorDialog(
    initial: ShelfItem?,
    onDismiss: () -> Unit,
    onSave: (String, ShelfColorKey) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var colorKey by remember { mutableStateOf(initial?.colorKey ?: ShelfColorKey.SAGE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) "New shelf" else "Edit shelf",
                fontFamily = NewsreaderFontFamily
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    label = { Text("Shelf name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shelf_name_input")
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShelfColorKey.entries.forEach { key ->
                        val selected = key == colorKey
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(key.color)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorKey = key }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), colorKey) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_shelf_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
