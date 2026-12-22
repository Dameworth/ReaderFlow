package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.BookEntity
import com.example.model.BookmarkEntity
import com.example.model.PendingSyncEntity
import com.example.model.ShelfEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastReadEpochMs DESC, title ASC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE bookKey = :bookKey LIMIT 1")
    suspend fun getBookByKey(bookKey: String): BookEntity?

    @Query("SELECT * FROM books")
    suspend fun getAllBooksOnce(): List<BookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBook(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBooks(books: List<BookEntity>)

    @Query("UPDATE books SET shelfId = :shelfId, updatedAtEpochMs = :updatedAt, syncState = :syncState WHERE bookKey = :bookKey")
    suspend fun updateShelf(bookKey: String, shelfId: String?, updatedAt: Long, syncState: String)

    @Query("UPDATE books SET favorite = :favorite, updatedAtEpochMs = :updatedAt, syncState = :syncState WHERE bookKey = :bookKey")
    suspend fun updateFavorite(bookKey: String, favorite: Boolean, updatedAt: Long, syncState: String)

    @Query(
        """
        UPDATE books SET
            currentChapter = :chapter,
            currentPage = :page,
            totalPages = :totalPages,
            progressPercent = :progressPercent,
            readingStatus = :status,
            lastDeviceName = :deviceName,
            lastReadEpochMs = :lastReadMs,
            updatedAtEpochMs = :updatedAtMs,
            syncState = :syncState
        WHERE bookKey = :bookKey
        """
    )
    suspend fun updateProgress(
        bookKey: String,
        chapter: Int,
        page: Int,
        totalPages: Int,
        progressPercent: Double,
        status: String,
        deviceName: String,
        lastReadMs: Long,
        updatedAtMs: Long,
        syncState: String
    )

    @Query("UPDATE books SET syncState = :syncState WHERE bookKey = :bookKey")
    suspend fun updateSyncState(bookKey: String, syncState: String)

    @Query("UPDATE books SET shelfId = NULL WHERE shelfId = :shelfId")
    suspend fun clearShelfFromBooks(shelfId: String)

    @Query("UPDATE books SET coverPath = :coverPath, updatedAtEpochMs = :updatedAt WHERE bookKey = :bookKey")
    suspend fun updateCoverPath(bookKey: String, coverPath: String?, updatedAt: Long)

    @Query("UPDATE books SET categories = :categories, updatedAtEpochMs = :updatedAt WHERE bookKey = :bookKey")
    suspend fun updateCategories(bookKey: String, categories: String, updatedAt: Long)

    @Query("DELETE FROM books WHERE bookKey = :bookKey")
    suspend fun deleteBook(bookKey: String)
}

@Dao
interface ShelfDao {
    @Query("SELECT * FROM shelves ORDER BY sortOrder ASC, name ASC")
    fun observeAllShelves(): Flow<List<ShelfEntity>>

    @Query("SELECT * FROM shelves")
    suspend fun getAllShelvesOnce(): List<ShelfEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShelf(shelf: ShelfEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShelves(shelves: List<ShelfEntity>)

    @Query("DELETE FROM shelves WHERE shelfId = :shelfId")
    suspend fun deleteShelf(shelfId: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAtEpochMs DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE bookmarkId = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: String)

    @Query("DELETE FROM bookmarks WHERE bookKey = :bookKey")
    suspend fun deleteBookmarksForBook(bookKey: String)
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync ORDER BY enqueuedAtMs ASC")
    suspend fun getAllPending(): List<PendingSyncEntity>

    @Query("SELECT COUNT(*) FROM pending_sync")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingSyncEntity)

    @Query("DELETE FROM pending_sync WHERE entityKey = :entityKey")
    suspend fun remove(entityKey: String)
}

@Database(
    entities = [
        BookEntity::class,
        ShelfEntity::class,
        BookmarkEntity::class,
        PendingSyncEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class FolioDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun shelfDao(): ShelfDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN categories TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var INSTANCE: FolioDatabase? = null

        fun getInstance(context: Context): FolioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FolioDatabase::class.java,
                    "folio_offline.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
