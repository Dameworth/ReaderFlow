package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BookFormat
import com.example.model.BookItem
import com.example.model.LibraryContentType
import com.example.model.LibraryFilterState
import com.example.model.PageLengthFilter
import com.example.model.ReadingStatus
import com.example.model.ShelfItem
import com.example.ui.theme.NewsreaderFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryFiltersSheet(
    allBooks: List<BookItem>,
    availableCategories: List<String>,
    shelves: List<ShelfItem>,
    initialState: LibraryFilterState,
    searchQuery: String,
    onApply: (LibraryFilterState) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialState) { mutableStateOf(initialState) }

    val availableFormats = remember(allBooks) {
        val present = allBooks.map { it.format }.distinct().sortedBy { it.label }
        if (present.isNotEmpty()) present else listOf(
            BookFormat.EPUB, BookFormat.PDF, BookFormat.CBZ, BookFormat.MOBI, BookFormat.AZW3, BookFormat.TXT
        )
    }

    val previewMatchCount = remember(allBooks, draft, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allBooks.count { book ->
            val matchesQuery = q.isEmpty() ||
                book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.format.label.lowercase().contains(q) ||
                book.categories.any { it.lowercase().contains(q) }
            matchesQuery && draft.matches(book)
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("library_filters_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filters",
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!draft.isEmpty) {
                    TextButton(
                        onClick = { draft = LibraryFilterState() },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_filters_sheet_button")
                    ) {
                        Text("Clear all")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Reading Status (multi-select)
                FilterSection(title = "Reading status") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReadingStatus.entries.forEach { status ->
                            val selected = status in draft.statuses
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    draft = draft.copy(
                                        statuses = if (selected) draft.statuses - status else draft.statuses + status
                                    )
                                },
                                label = { Text(status.label) },
                                colors = chipColors,
                                modifier = Modifier.testTag("sheet_status_${status.name.lowercase()}")
                            )
                        }
                    }
                }

                // Page Length
                FilterSection(title = "Page count") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PageLengthFilter.entries.forEach { length ->
                            val selected = draft.pageLength == length
                            FilterChip(
                                selected = selected,
                                onClick = { draft = draft.copy(pageLength = length) },
                                label = { Text(length.label) },
                                colors = chipColors,
                                modifier = Modifier.testTag("sheet_length_${length.name.lowercase()}")
                            )
                        }
                    }
                }

                // Categories (multi-select)
                FilterSection(
                    title = "Categories",
                    trailing = if (draft.categories.size >= 2) {
                        {
                            TextButton(
                                onClick = { draft = draft.copy(matchAllCategories = !draft.matchAllCategories) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("toggle_category_match_mode")
                            ) {
                                Text(if (draft.matchAllCategories) "Match: All" else "Match: Any")
                            }
                        }
                    } else null
                ) {
                    if (availableCategories.isEmpty()) {
                        Text(
                            text = "No categories yet. Open a book's details to attach categories like Sci-Fi or Classic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            availableCategories.forEach { category ->
                                val selected = draft.categories.any { it.equals(category, ignoreCase = true) }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val existing = draft.categories.firstOrNull { it.equals(category, ignoreCase = true) }
                                        draft = draft.copy(
                                            categories = if (existing != null) draft.categories - existing else draft.categories + category
                                        )
                                    },
                                    label = { Text(category) },
                                    colors = chipColors,
                                    modifier = Modifier.testTag("sheet_category_$category")
                                )
                            }
                        }
                    }
                }

                // Type & Format
                FilterSection(title = "Type") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LibraryContentType.entries.forEach { type ->
                            FilterChip(
                                selected = draft.contentType == type,
                                onClick = { draft = draft.copy(contentType = type) },
                                label = { Text(type.label) },
                                colors = chipColors,
                                modifier = Modifier.testTag("sheet_type_${type.name.lowercase()}")
                            )
                        }
                    }
                }

                FilterSection(title = "Format") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableFormats.forEach { format ->
                            val selected = format in draft.formats
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    draft = draft.copy(
                                        formats = if (selected) draft.formats - format else draft.formats + format
                                    )
                                },
                                label = { Text(format.label) },
                                colors = chipColors,
                                modifier = Modifier.testTag("sheet_format_${format.name.lowercase()}")
                            )
                        }
                    }
                }

                // Shelves (multi-select)
                if (shelves.isNotEmpty()) {
                    FilterSection(title = "Bookcase") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            shelves.forEach { shelf ->
                                val selected = shelf.shelfId in draft.shelfIds
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        draft = draft.copy(
                                            shelfIds = if (selected) draft.shelfIds - shelf.shelfId else draft.shelfIds + shelf.shelfId
                                        )
                                    },
                                    label = { Text(shelf.name) },
                                    colors = chipColors,
                                    modifier = Modifier.testTag("sheet_shelf_${shelf.shelfId}")
                                )
                            }
                        }
                    }
                }

                // Other flags
                FilterSection(title = "Options") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = draft.favoritesOnly,
                            onClick = { draft = draft.copy(favoritesOnly = !draft.favoritesOnly) },
                            label = { Text("Favorites only") },
                            colors = chipColors,
                            modifier = Modifier.testTag("sheet_favorites_only")
                        )
                        FilterChip(
                            selected = draft.offlineOnly,
                            onClick = { draft = draft.copy(offlineOnly = !draft.offlineOnly) },
                            label = { Text("Stored offline") },
                            colors = chipColors,
                            modifier = Modifier.testTag("sheet_offline_only")
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onApply(draft) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("apply_filters_button")
                ) {
                    Text(
                        if (previewMatchCount == 1) "Show 1 book" else "Show $previewMatchCount books"
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            trailing?.invoke()
        }
        content()
    }
}
