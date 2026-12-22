package com.example.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.ui.theme.ShelfAmber
import com.example.ui.theme.ShelfInk
import com.example.ui.theme.ShelfPlum
import com.example.ui.theme.ShelfSage
import com.example.ui.theme.ShelfSlate
import com.example.ui.theme.ShelfTerracotta
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BookFormat(val label: String, val isComic: Boolean = false, val isPagedImage: Boolean = false) {
    EPUB("EPUB"),
    PDF("PDF", isPagedImage = true),
    CBZ("CBZ", isComic = true, isPagedImage = true),
    CBT("CBT", isComic = true, isPagedImage = true),
    MOBI("MOBI"),
    AZW("AZW"),
    AZW3("AZW3"),
    PDB("PDB"),
    FB2("FB2"),
    DOCX("DOCX"),
    ODT("ODT"),
    TXT("TXT"),
    MD("MD"),
    HTML("HTML"),
    RTF("RTF");

    companion object {
        fun fromNameSafe(raw: String?): BookFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TXT

        fun fromFileName(fileName: String): BookFormat? {
            val lower = fileName.trim().lowercase()
            if (lower.endsWith(".fb2.zip")) return FB2
            val ext = lower.substringAfterLast('.', "")
            if (ext.isEmpty() || ext == lower) return null
            return fromExtension(ext)
        }

        fun fromExtension(ext: String): BookFormat? = when (ext.lowercase().trimStart('.')) {
            "epub", "kepub" -> EPUB
            "pdf" -> PDF
            "cbz", "zip" -> CBZ
            "cbt", "tar" -> CBT
            "mobi", "prc" -> MOBI
            "azw" -> AZW
            "azw3", "kf8" -> AZW3
            "pdb" -> PDB
            "fb2", "fbz" -> FB2
            "docx" -> DOCX
            "odt" -> ODT
            "txt", "text", "log" -> TXT
            "md", "markdown" -> MD
            "html", "htm", "xhtml" -> HTML
            "rtf" -> RTF
            else -> null
        }
    }
}

enum class ReadingThemeMode(val label: String) {
    PAPER("Paper"),
    SEPIA("Sepia"),
    SAGE("Sage"),
    SKY("Sky"),
    NIGHT("Night"),
    DUSK("Dusk"),
    FOREST("Forest"),
    AMOLED("AMOLED");

    val isDark: Boolean get() = this == NIGHT || this == DUSK || this == FOREST || this == AMOLED

    companion object {
        fun fromNameSafe(raw: String?): ReadingThemeMode =
            entries.firstOrNull { it.name == raw } ?: NIGHT
    }
}

enum class ReaderFontFamily(val label: String) {
    LITERATA("Literata"),
    NEWSREADER("Newsreader"),
    INTER("Inter");

    companion object {
        fun fromNameSafe(raw: String?): ReaderFontFamily =
            entries.firstOrNull { it.name == raw } ?: LITERATA
    }
}

enum class MarginMode(val label: String, val horizontalDp: Int) {
    NARROW("Narrow", 16),
    BALANCED("Balanced", 28),
    WIDE("Wide", 48);

    companion object {
        fun fromNameSafe(raw: String?): MarginMode =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class ReadingStatus(val label: String) {
    UNREAD("Unread"),
    READING("Reading"),
    FINISHED("Finished");

    companion object {
        fun fromNameSafe(raw: String?): ReadingStatus =
            entries.firstOrNull { it.name == raw } ?: UNREAD
    }
}

enum class ShelfColorKey(val label: String, val color: Color) {
    AMBER("Amber", ShelfAmber),
    SAGE("Sage", ShelfSage),
    SLATE("Slate", ShelfSlate),
    TERRACOTTA("Clay", ShelfTerracotta),
    PLUM("Plum", ShelfPlum),
    INK("Ink", ShelfInk);

    companion object {
        fun fromNameSafe(raw: String?): ShelfColorKey =
            entries.firstOrNull { it.name == raw } ?: SAGE
    }
}

enum class SyncState(val label: String) {
    SYNCED("Synced"),
    SYNCING("Syncing"),
    PENDING("Offline pending"),
    LOCAL("Device only")
}

enum class LibrarySort(val label: String) {
    RECENT("Recently read"),
    TITLE("Title A–Z"),
    AUTHOR("Author"),
    PROGRESS("Progress"),
    PAGES_ASC("Shortest first"),
    PAGES_DESC("Longest first")
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    READING("Reading"),
    COMICS("Comics"),
    BOOKS("Books"),
    OFFLINE("Offline"),
    FAVORITES("Favorites")
}

enum class LibraryContentType(val label: String) {
    ALL("All types"),
    BOOKS("Books"),
    COMICS("Comics")
}

enum class PageLengthFilter(val label: String) {
    ANY("Any length"),
    UNDER_200("< 200 pages"),
    FROM_200_TO_400("200–400 pages"),
    OVER_400("> 400 pages");

    fun matches(totalPages: Int): Boolean = when (this) {
        ANY -> true
        UNDER_200 -> totalPages < 200
        FROM_200_TO_400 -> totalPages in 200..400
        OVER_400 -> totalPages > 400
    }
}

data class LibraryFilterState(
    val statuses: Set<ReadingStatus> = emptySet(),
    val categories: Set<String> = emptySet(),
    val matchAllCategories: Boolean = true,
    val shelfIds: Set<String> = emptySet(),
    val formats: Set<BookFormat> = emptySet(),
    val contentType: LibraryContentType = LibraryContentType.ALL,
    val pageLength: PageLengthFilter = PageLengthFilter.ANY,
    val favoritesOnly: Boolean = false,
    val offlineOnly: Boolean = false
) {
    val activeCount: Int
        get() = statuses.size +
            categories.size +
            shelfIds.size +
            formats.size +
            (if (contentType != LibraryContentType.ALL) 1 else 0) +
            (if (pageLength != PageLengthFilter.ANY) 1 else 0) +
            (if (favoritesOnly) 1 else 0) +
            (if (offlineOnly) 1 else 0)

    val isEmpty: Boolean get() = activeCount == 0

    fun matches(book: BookItem): Boolean {
        if (statuses.isNotEmpty() && book.readingStatus !in statuses) return false
        if (categories.isNotEmpty()) {
            val catMatch = if (matchAllCategories) {
                categories.all { target -> book.categories.any { it.equals(target, ignoreCase = true) } }
            } else {
                categories.any { target -> book.categories.any { it.equals(target, ignoreCase = true) } }
            }
            if (!catMatch) return false
        }
        if (shelfIds.isNotEmpty() && (book.shelfId == null || book.shelfId !in shelfIds)) return false
        if (formats.isNotEmpty() && book.format !in formats) return false
        when (contentType) {
            LibraryContentType.ALL -> Unit
            LibraryContentType.BOOKS -> if (book.format.isComic) return false
            LibraryContentType.COMICS -> if (!book.format.isComic) return false
        }
        if (!pageLength.matches(book.totalPages)) return false
        if (favoritesOnly && !book.favorite) return false
        if (offlineOnly && !book.cachedOffline) return false
        return true
    }

    fun toLegacyFilter(): LibraryFilter = when {
        favoritesOnly && activeCount == 1 -> LibraryFilter.FAVORITES
        offlineOnly && activeCount == 1 -> LibraryFilter.OFFLINE
        contentType == LibraryContentType.COMICS && activeCount == 1 -> LibraryFilter.COMICS
        contentType == LibraryContentType.BOOKS && activeCount == 1 -> LibraryFilter.BOOKS
        statuses.size == 1 && ReadingStatus.READING in statuses && activeCount == 1 -> LibraryFilter.READING
        else -> LibraryFilter.ALL
    }
}

val DEFAULT_CATEGORY_SUGGESTIONS = listOf(
    "Sci-Fi",
    "Fantasy",
    "Fiction",
    "Mystery",
    "Romance",
    "History",
    "Non-Fiction",
    "Classic",
    "Biography",
    "Comics",
    "Science",
    "Horror"
)

private val CATEGORY_WHITESPACE_REGEX = Regex("\\s+")

fun normalizeCategoryName(raw: String): String =
    raw.replace('|', ' ')
        .replace(CATEGORY_WHITESPACE_REGEX, " ")
        .trim()
        .take(32)

fun normalizeCategories(categories: Iterable<String>): List<String> {
    val seen = LinkedHashMap<String, String>()
    categories.forEach { raw ->
        val clean = normalizeCategoryName(raw)
        if (clean.isNotEmpty()) {
            val key = clean.lowercase()
            if (key !in seen) seen[key] = clean
        }
    }
    return seen.values.sortedBy { it.lowercase() }
}

fun encodeCategories(categories: Iterable<String>): String =
    normalizeCategories(categories).joinToString("|")

fun decodeCategories(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return normalizeCategories(raw.split('|'))
}

// --- Room Entities (Offline-First Local Storage) ---

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val bookKey: String,
    val title: String,
    val author: String,
    val format: String,
    val description: String = "",
    val coverPath: String? = null,
    val coverDrawableKey: String? = null,
    val localFilePath: String? = null,
    val fileSizeBytes: Long = 0L,
    val shelfId: String? = null,
    val categories: String = "",
    val currentChapter: Int = 0,
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val progressPercent: Double = 0.0,
    val readingStatus: String = ReadingStatus.UNREAD.name,
    val favorite: Boolean = false,
    val cachedOffline: Boolean = true,
    val bundledEdition: Boolean = false,
    val lastDeviceName: String = "",
    val lastReadEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val syncState: String = SyncState.LOCAL.name
)

@Entity(tableName = "shelves")
data class ShelfEntity(
    @PrimaryKey val shelfId: String,
    val name: String,
    val colorKey: String,
    val sortOrder: Int = 0,
    val updatedAtEpochMs: Long = 0L
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val bookmarkId: String,
    val bookKey: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val label: String,
    val createdAtEpochMs: Long = 0L
)

@Entity(tableName = "pending_sync")
data class PendingSyncEntity(
    @PrimaryKey val entityKey: String,
    val kind: String, // PROGRESS, SHELF, BOOKMARK, PROFILE
    val payloadJson: String = "",
    val enqueuedAtMs: Long = 0L
)

// --- Firestore DTOs (@Keep + @IgnoreExtraProperties + @DocumentId + defaults) ---

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String? = null,
    val themeMode: String = ReadingThemeMode.NIGHT.name,
    val fontFamily: String = ReaderFontFamily.LITERATA.name,
    val fontSizeSp: Long = 18L,
    val lineHeightScale: Double = 1.6,
    val marginMode: String = MarginMode.BALANCED.name,
    val autoCoverDisplay: Boolean = true,
    val comicRtl: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReadingProgressDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookKey: String = "",
    val title: String = "",
    val author: String = "",
    val format: String = BookFormat.EPUB.name,
    val shelfId: String? = null,
    val currentChapter: Long = 0L,
    val currentPage: Long = 0L,
    val totalPages: Long = 1L,
    val progressPercent: Double = 0.0,
    val readingStatus: String = ReadingStatus.UNREAD.name,
    val favorite: Boolean = false,
    val lastDeviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShelfDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorKey: String = ShelfColorKey.SAGE.name,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookmarkDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookKey: String = "",
    val chapterIndex: Long = 0L,
    val pageIndex: Long = 0L,
    val label: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- UI Domain Models ---

data class BookItem(
    val bookKey: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val description: String,
    val coverPath: String?,
    val coverDrawableKey: String?,
    val localFilePath: String?,
    val fileSizeBytes: Long,
    val shelfId: String?,
    val currentChapter: Int,
    val currentPage: Int,
    val totalPages: Int,
    val progressPercent: Double,
    val readingStatus: ReadingStatus,
    val favorite: Boolean,
    val cachedOffline: Boolean,
    val bundledEdition: Boolean,
    val lastDeviceName: String,
    val lastReadEpochMs: Long,
    val syncState: SyncState,
    val categories: List<String> = emptyList()
) {
    val readableSizeLabel: String
        get() = when {
            fileSizeBytes <= 0L -> "Bundled"
            fileSizeBytes < 1024L * 1024L -> "${(fileSizeBytes / 1024L).coerceAtLeast(1)} KB"
            else -> String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))
        }
}

data class BookChapter(
    val index: Int,
    val title: String,
    val paragraphs: List<String>
)

data class ParsedBookContent(
    val chapters: List<BookChapter> = emptyList(),
    val imagePages: List<String> = emptyList(),
    val pdfFilePath: String? = null,
    val totalPages: Int = 1,
    val warningMessage: String? = null,
    val isFixedLayoutComic: Boolean = false,
    val preferRtl: Boolean = false
)

data class ShelfItem(
    val shelfId: String,
    val name: String,
    val colorKey: ShelfColorKey,
    val sortOrder: Int
)

data class BookmarkItem(
    val bookmarkId: String,
    val bookKey: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val label: String,
    val createdAtEpochMs: Long
)

data class ReaderSettings(
    val themeMode: ReadingThemeMode = ReadingThemeMode.NIGHT,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.LITERATA,
    val fontSizeSp: Int = 18,
    val lineHeightScale: Float = 1.6f,
    val marginMode: MarginMode = MarginMode.BALANCED,
    val autoCoverDisplay: Boolean = true,
    val comicRtl: Boolean = false,
    val comicTwoPageSpread: Boolean = true,
    val pdfNightInvert: Boolean = false,
    val paginatedTextMode: Boolean = true
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
