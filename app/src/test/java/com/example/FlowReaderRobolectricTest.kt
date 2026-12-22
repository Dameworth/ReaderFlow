package com.example

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cover.BookCoverFinder
import com.example.data.format.FormatParser
import com.example.data.format.ImportResult
import com.example.data.local.FolioDatabase
import com.example.foldable.FoldableController
import com.example.foldable.FoldablePosture
import com.example.model.BookEntity
import com.example.model.BookFormat
import com.example.model.BookmarkEntity
import com.example.model.PendingSyncEntity
import com.example.model.ReadingStatus
import com.example.model.ShelfColorKey
import com.example.model.ShelfEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlowReaderRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: FolioDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FolioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app identity and firestore database id are configured`() {
        assertEquals("FlowReader", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `BookCoverFinder cleans queries and rejects non-https urls`() = runBlocking {
        val finder = BookCoverFinder(context)
        assertEquals("Meridian Zero: Issue", finder.cleanQuery("Meridian Zero: Issue #1 (2024)  "))
        assertEquals("Dune", finder.cleanQuery("Dune (Special Edition)"))

        val httpRes = finder.downloadAndSaveCover("bk_test", "http://example.com/cover.jpg")
        assertTrue(httpRes.isFailure)

        val fileRes = finder.downloadAndSaveCover("bk_test", "file:///etc/passwd")
        assertTrue(fileRes.isFailure)
    }

    @Test
    fun `Room DAOs handle cover update shelf clear bookmark cascade and pending sync`() = runBlocking {
        val bookDao = db.bookDao()
        val shelfDao = db.shelfDao()
        val bookmarkDao = db.bookmarkDao()
        val syncDao = db.pendingSyncDao()

        shelfDao.upsertShelf(ShelfEntity("s1", "Sci-Fi", ShelfColorKey.SLATE.name, 0, 100L))
        val b1 = BookEntity(
            bookKey = "b1",
            title = "One",
            author = "Author A",
            format = BookFormat.EPUB.name,
            shelfId = "s1",
            readingStatus = ReadingStatus.READING.name
        )
        val b2 = BookEntity(
            bookKey = "b2",
            title = "Two",
            author = "Author B",
            format = BookFormat.CBZ.name,
            shelfId = "s1",
            readingStatus = ReadingStatus.UNREAD.name
        )
        bookDao.upsertBooks(listOf(b1, b2))

        bookDao.updateCoverPath("b1", "/tmp/custom_cover.jpg", 500L)
        assertEquals("/tmp/custom_cover.jpg", bookDao.getBookByKey("b1")?.coverPath)

        bookDao.clearShelfFromBooks("s1")
        assertNull(bookDao.getBookByKey("b1")?.shelfId)
        assertNull(bookDao.getBookByKey("b2")?.shelfId)

        bookmarkDao.upsertBookmarks(
            listOf(
                BookmarkEntity("bm1", "b1", 0, 1, "Start", 10L),
                BookmarkEntity("bm2", "b1", 1, 2, "Mid", 20L),
                BookmarkEntity("bm3", "b2", 0, 0, "Other", 30L)
            )
        )
        bookmarkDao.deleteBookmarksForBook("b1")
        val remaining = bookmarkDao.observeAllBookmarks().first()
        assertEquals(1, remaining.size)
        assertEquals("bm3", remaining.first().bookmarkId)

        syncDao.enqueue(PendingSyncEntity("progress:b1", "PROGRESS", "", 10L))
        assertEquals(1, syncDao.observePendingCount().first())
        syncDao.remove("progress:b1")
        assertEquals(0, syncDao.observePendingCount().first())
    }

    @Test
    fun `fresh library starts with no included books or shelves and cleans up legacy bundled entries`() = runBlocking {
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(context)
        }
        val appDb = FolioDatabase.getInstance(context)
        val bookDao = appDb.bookDao()
        val shelfDao = appDb.shelfDao()
        val repo = com.example.data.FolioRepository(
            context,
            com.example.data.cloud.FolioCloudRepository(context)
        )

        try {
            assertTrue("Fresh library must start with 0 books", bookDao.getAllBooksOnce().isEmpty())
            assertTrue("Fresh library must start with 0 shelves", shelfDao.getAllShelvesOnce().isEmpty())

            // Seed legacy included shelves/books alongside user-created ones
            shelfDao.upsertShelf(ShelfEntity("shelf_fiction", "Literary Fiction", ShelfColorKey.SLATE.name, 0, 100L))
            shelfDao.upsertShelf(ShelfEntity("shelf_comics", "Sequential Art", ShelfColorKey.AMBER.name, 1, 100L))
            shelfDao.upsertShelf(ShelfEntity("shelf_reference", "Field Guides", ShelfColorKey.SAGE.name, 2, 100L))
            shelfDao.upsertShelf(ShelfEntity("shelf_user_custom", "My Favorites", ShelfColorKey.TERRACOTTA.name, 3, 100L))

            bookDao.upsertBook(
                BookEntity(
                    bookKey = "starter_saltwater_almanac",
                    title = "The Saltwater Almanac",
                    author = "Eleanor Vance",
                    format = BookFormat.EPUB.name,
                    shelfId = "shelf_fiction",
                    bundledEdition = true
                )
            )
            bookDao.upsertBook(
                BookEntity(
                    bookKey = "user_imported_book",
                    title = "User Book",
                    author = "Reader",
                    format = BookFormat.EPUB.name,
                    shelfId = "shelf_user_custom",
                    bundledEdition = false
                )
            )

            repo.removeIncludedStarterContent()

            val remainingBooks = repo.booksFlow.first()
            val remainingShelves = repo.shelvesFlow.first()
            assertEquals(1, remainingBooks.size)
            assertEquals("user_imported_book", remainingBooks.first().bookKey)
            assertEquals(1, remainingShelves.size)
            assertEquals("shelf_user_custom", remainingShelves.first().shelfId)
        } finally {
            bookDao.deleteBook("starter_saltwater_almanac")
            bookDao.deleteBook("user_imported_book")
            shelfDao.deleteShelf("shelf_fiction")
            shelfDao.deleteShelf("shelf_comics")
            shelfDao.deleteShelf("shelf_reference")
            shelfDao.deleteShelf("shelf_user_custom")
        }
    }

    @Test
    fun `FormatParser rejects empty imported file and unsupported CBR archive`() {
        runBlocking {
            val parser = FormatParser(context)

            val emptyFile = File(context.cacheDir, "empty_book.txt").apply { writeBytes(ByteArray(0)) }
            val emptyRes = parser.importFromUri(Uri.fromFile(emptyFile))
            assertTrue(emptyRes is ImportResult.Failure)

            val cbrFile = File(context.cacheDir, "issue1.cbr").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val cbrRes = parser.importFromUri(Uri.fromFile(cbrFile))
            assertTrue(cbrRes is ImportResult.Unsupported)
            emptyFile.delete()
            cbrFile.delete()
        }
    }

    @Test
    fun `FormatParser extracts CBT tar archive pages in natural order`() = runBlocking {
        val parser = FormatParser(context)
        val tarFile = File(context.cacheDir, "test_comic.cbt")
        writeMinimalTar(
            tarFile,
            listOf(
                "page10.jpg" to ByteArray(64) { 10 },
                "page2.jpg" to ByteArray(64) { 2 },
                "page1.jpg" to ByteArray(64) { 1 }
            )
        )
        val book = BookEntity(
            bookKey = "test_cbt_roundtrip",
            title = "Test CBT",
            author = "Tester",
            format = BookFormat.CBT.name,
            localFilePath = tarFile.absolutePath,
            fileSizeBytes = tarFile.length(),
            readingStatus = ReadingStatus.UNREAD.name
        )
        val content = parser.loadBookContent(book)
        assertEquals(3, content.imagePages.size)
        // Verify natural ordering preserved the byte payloads (1, 2, 10)
        assertEquals(1.toByte(), File(content.imagePages[0]).readBytes()[0])
        assertEquals(2.toByte(), File(content.imagePages[1]).readBytes()[0])
        assertEquals(10.toByte(), File(content.imagePages[2]).readBytes()[0])

        parser.removeBookFiles(book)
        assertFalse(File(context.filesDir, "comics/test_cbt_roundtrip").exists())
    }

    @Test
    fun `FormatParser strips escaped HTML tags from imported EPUB metadata`() {
        runBlocking {
            val parser = FormatParser(context)
            val epubFile = File(context.cacheDir, "escaped_meta.epub")
            java.util.zip.ZipOutputStream(epubFile.outputStream()).use { zos ->
                fun put(name: String, body: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(body.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
                )
                put(
                    "OEBPS/content.opf",
                    """<?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title><![CDATA[<em>Starlight</em> &amp; Salt]]></dc:title>
                        <dc:creator><span>Clara</span> Vance</dc:creator>
                        <dc:description>&lt;p&gt;A &lt;b&gt;vivid&lt;/b&gt; mystery.&lt;/p&gt;&lt;p&gt;Set on the coast &amp;mdash; with &lt;i&gt;secrets&lt;/i&gt;.&lt;/p&gt;</dc:description>
                      </metadata>
                      <manifest>
                        <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine><itemref idref="ch1"/></spine>
                    </package>""".trimIndent()
                )
                put(
                    "OEBPS/ch1.xhtml",
                    """<html><head><title>Ch 1</title></head><body><h1>Chapter &ldquo;One&rdquo;</h1><p>Hello &lt;em&gt;world&lt;/em&gt;.</p></body></html>"""
                )
            }
            val result = parser.importFromUri(Uri.fromFile(epubFile))
            assertTrue("Expected Success, got $result", result is ImportResult.Success)
            val book = (result as ImportResult.Success).book
            assertEquals("Starlight & Salt", book.title)
            assertEquals("Clara Vance", book.author)
            assertEquals("A vivid mystery.\n\nSet on the coast — with secrets.", book.description)
            assertFalse(book.description.contains("<"))
            assertFalse(book.description.contains("&lt;"))

            val parsed = parser.loadBookContent(book)
            assertEquals("Chapter “One”", parsed.chapters.first().title)
            assertEquals("Hello world.", parsed.chapters.first().paragraphs.first())

            parser.removeBookFiles(book)
            epubFile.delete()
        }
    }

    @Test
    fun `FoldableController startObserving and dispose do not crash`() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val foldable = FoldableController(activity)
        foldable.startObserving()
        foldable.dispose()
        controller.pause().stop().destroy()
    }

    @Test
    fun `GutendexClient parses search JSON and skips non-readable or untrusted entries`() {
        val sampleJson = """
            {
              "count": 2,
              "next": "https://gutendex.com/books/?page=2&search=shelley",
              "previous": null,
              "results": [
                {
                  "id": 84,
                  "title": "Frankenstein; Or, The Modern Prometheus",
                  "authors": [{"name": "Shelley, Mary Wollstonecraft"}],
                  "languages": ["en"],
                  "subjects": ["Horror tales", "Science fiction"],
                  "download_count": 35420,
                  "formats": {
                    "application/epub+zip": "https://www.gutenberg.org/ebooks/84.epub3.images",
                    "image/jpeg": "https://www.gutenberg.org/cache/epub/84/pg84.cover.medium.jpg",
                    "text/plain; charset=utf-8": "http://insecure.example.com/84.txt"
                  }
                },
                {
                  "id": 999,
                  "title": "Audio Only Entry",
                  "authors": [{"name": "Narrator, Test"}],
                  "languages": ["en"],
                  "subjects": [],
                  "download_count": 10,
                  "formats": {
                    "audio/mpeg": "https://www.gutenberg.org/files/999/999.mp3"
                  }
                }
              ]
            }
        """.trimIndent()

        val page = com.example.data.catalog.GutendexClient.parseSearchResponse(sampleJson)
        assertEquals(2, page.count)
        assertTrue(page.hasNextPage)
        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals("gutenberg_84", book.bookKey)
        assertEquals("Mary Wollstonecraft Shelley", book.author)
        assertEquals(BookFormat.EPUB, book.preferredFormat)
        assertEquals("https://www.gutenberg.org/ebooks/84.epub3.images", book.epubUrl)
        assertNull(book.textUrl)
        assertNotNull(book.coverUrl)
    }

    @Test
    fun `BookDao updates and persists multiple categories and MIGRATION_1_2 adds categories column`() = runBlocking {
        val bookDao = db.bookDao()
        bookDao.upsertBook(
            BookEntity(
                bookKey = "bk_cat",
                title = "Dune",
                author = "Frank Herbert",
                format = BookFormat.EPUB.name,
                totalPages = 190
            )
        )
        bookDao.updateCategories("bk_cat", com.example.model.encodeCategories(listOf("Sci-Fi", "Classic")), 999L)
        val stored = bookDao.getBookByKey("bk_cat")
        assertEquals(listOf("Classic", "Sci-Fi"), com.example.model.decodeCategories(stored?.categories))

        // Verify MIGRATION_1_2 SQLite statement succeeds cleanly on a v1 table
        val helper = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE books (bookKey TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")
                    db.execSQL("INSERT INTO books (bookKey, title) VALUES ('old_1', 'Old Book')")
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val sqlite = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(helper).writableDatabase
        FolioDatabase.MIGRATION_1_2.migrate(sqlite)
        sqlite.query("SELECT categories FROM books WHERE bookKey = 'old_1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("", cursor.getString(0))
        }
        sqlite.close()
    }

    @Test
    fun `GutendexClient parses Project Gutenberg OPDS Atom XML fallback cleanly`() {
        val sampleOpds = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <link rel="next" href="/ebooks/search.opds/?query=shelley&amp;start_index=26"/>
              <entry>
                <id>http://www.gutenberg.org/ebooks/84.opds</id>
                <title>Frankenstein; Or, The Modern Prometheus</title>
                <content type="text">Shelley, Mary Wollstonecraft&#x0a;42100 downloads</content>
                <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/ebooks/84.epub3.images"/>
                <link rel="http://opds-spec.org/image" type="image/jpeg" href="/cache/epub/84/pg84.cover.medium.jpg"/>
              </entry>
              <entry>
                <id>http://www.gutenberg.org/ebooks/search.opds/?sort_order=downloads</id>
                <title>Most Popular</title>
                <content type="text">Browse popular books</content>
              </entry>
            </feed>
        """.trimIndent()

        val page = com.example.data.catalog.GutendexClient.parseOpdsResponse(sampleOpds)
        assertTrue(page.hasNextPage)
        assertEquals(1, page.books.size)
        val book = page.books.first()
        assertEquals(84, book.id)
        assertEquals("Frankenstein; Or, The Modern Prometheus", book.title)
        assertEquals("Mary Wollstonecraft Shelley", book.author)
        assertEquals(42100, book.downloadCount)
        assertEquals("https://www.gutenberg.org/ebooks/84.epub3.images", book.epubUrl)
        assertEquals("https://www.gutenberg.org/cache/epub/84/pg84.cover.medium.jpg", book.coverUrl)
    }

    @Test
    fun `FormatParser imports fixed-layout SVG comic EPUB with RTL progression as image pages`(): Unit = runBlocking {
        val parser = FormatParser(context)
        val epubFile = File(context.cacheDir, "manga_comic.epub")
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(64) { 1 }
        java.util.zip.ZipOutputStream(epubFile.outputStream()).use { zos ->
            fun putBytes(name: String, data: ByteArray) {
                zos.putNextEntry(java.util.zip.ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
            fun putText(name: String, text: String) = putBytes(name, text.toByteArray(Charsets.UTF_8))

            putText(
                "META-INF/container.xml",
                """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
            )
            putText(
                "OEBPS/content.opf",
                """<?xml version="1.0" encoding="utf-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>Cloud Runner Vol. 1</dc:title>
                    <dc:creator>Akira Test</dc:creator>
                    <meta property="rendition:layout">pre-paginated</meta>
                  </metadata>
                  <manifest>
                    <item id="p1" href="text/page1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="p2" href="text/page2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="img1" href="images/001.jpg" media-type="image/jpeg"/>
                    <item id="img2" href="images/002.jpg" media-type="image/jpeg"/>
                  </manifest>
                  <spine page-progression-direction="rtl">
                    <itemref idref="p1"/>
                    <itemref idref="p2"/>
                  </spine>
                </package>""".trimIndent()
            )
            putText(
                "OEBPS/text/page1.xhtml",
                """<html><body><svg viewBox="0 0 800 1200"><image width="800" height="1200" xlink:href="../images/001.jpg"/></svg></body></html>"""
            )
            putText(
                "OEBPS/text/page2.xhtml",
                """<html><body><img src="../images/002.jpg" alt="Page 2"/></body></html>"""
            )
            putBytes("OEBPS/images/001.jpg", fakeJpeg)
            putBytes("OEBPS/images/002.jpg", fakeJpeg)
        }

        val result = parser.importFromUri(Uri.fromFile(epubFile))
        assertTrue("Expected Success, got $result", result is ImportResult.Success)
        val book = (result as ImportResult.Success).book
        assertEquals(BookFormat.EPUB.name, book.format)
        assertEquals("Cloud Runner Vol. 1", book.title)
        assertEquals(2, book.totalPages)
        assertNotNull(book.coverPath)

        val content = parser.loadBookContent(book)
        assertTrue("Expected fixed-layout comic flag", content.isFixedLayoutComic)
        assertTrue("Expected RTL progression flag", content.preferRtl)
        assertEquals(2, content.imagePages.size)
        assertTrue(content.chapters.isEmpty())
        assertTrue(content.imagePages.all { File(it).exists() && File(it).length() > 0L })

        parser.removeBookFiles(book)
        epubFile.delete()
    }

    @Test
    fun `FormatParser imports MOBI with EXTH metadata and detects DRM-protected files`(): Unit = runBlocking {
        val parser = FormatParser(context)
        val mobiFile = writeMinimalMobi(
            dest = File(context.cacheDir, "voyage.mobi"),
            title = "Voyage Across Glass",
            author = "Jules Example",
            description = "A classic adventure in MOBI format.",
            bodyHtml = "<h1>Chapter One</h1><p>The sky turned copper over the harbor.</p><mbp:pagebreak/><h2>Chapter Two</h2><p>Sails rose against the tide.</p>",
            encrypted = false
        )
        val res = parser.importFromUri(Uri.fromFile(mobiFile))
        assertTrue("Expected Success, got $res", res is ImportResult.Success)
        val book = (res as ImportResult.Success).book
        assertEquals(BookFormat.MOBI.name, book.format)
        assertEquals("Voyage Across Glass", book.title)
        assertEquals("Jules Example", book.author)
        assertEquals("A classic adventure in MOBI format.", book.description)

        val content = parser.loadBookContent(book)
        assertEquals(2, content.chapters.size)
        assertEquals("Chapter One", content.chapters[0].title)
        assertEquals("The sky turned copper over the harbor.", content.chapters[0].paragraphs.first())
        assertEquals("Chapter Two", content.chapters[1].title)
        parser.removeBookFiles(book)
        mobiFile.delete()

        val drmFile = writeMinimalMobi(
            dest = File(context.cacheDir, "locked.azw3"),
            title = "Locked Book",
            author = "DRM Author",
            description = "",
            bodyHtml = "<p>Secret</p>",
            encrypted = true
        )
        val drmRes = parser.importFromUri(Uri.fromFile(drmFile)) as ImportResult.Success
        val drmContent = parser.loadBookContent(drmRes.book)
        assertTrue(drmContent.warningMessage?.contains("DRM", ignoreCase = true) == true)
        parser.removeBookFiles(drmRes.book)
        drmFile.delete()
    }

    @Test
    fun `FormatParser imports DOCX, ODT, and zipped FB2 books cleanly`(): Unit = runBlocking {
        val parser = FormatParser(context)

        // DOCX
        val docxFile = File(context.cacheDir, "draft.docx")
        java.util.zip.ZipOutputStream(docxFile.outputStream()).use { zos ->
            fun put(name: String, text: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(name))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("docProps/core.xml", """<cp:coreProperties><dc:title>Northern Light</dc:title><dc:creator>Ada Author</dc:creator></cp:coreProperties>""")
            put(
                "word/document.xml",
                """<w:document><w:body>
                    <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Part One</w:t></w:r></w:p>
                    <w:p><w:r><w:t>Morning frost dusted the observatory dome.</w:t></w:r></w:p>
                </w:body></w:document>"""
            )
        }
        val docxBook = (parser.importFromUri(Uri.fromFile(docxFile)) as ImportResult.Success).book
        assertEquals(BookFormat.DOCX.name, docxBook.format)
        assertEquals("Northern Light", docxBook.title)
        assertEquals("Ada Author", docxBook.author)
        val docxContent = parser.loadBookContent(docxBook)
        assertEquals("Part One", docxContent.chapters.first().title)
        assertEquals("Morning frost dusted the observatory dome.", docxContent.chapters.first().paragraphs.first())
        parser.removeBookFiles(docxBook)
        docxFile.delete()

        // ODT
        val odtFile = File(context.cacheDir, "essay.odt")
        java.util.zip.ZipOutputStream(odtFile.outputStream()).use { zos ->
            fun put(name: String, text: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(name))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("meta.xml", """<office:document-meta><office:meta><dc:title>Quiet Rivers</dc:title><dc:creator>Leo Writer</dc:creator></office:meta></office:document-meta>""")
            put(
                "content.xml",
                """<office:document-content><office:body><office:text>
                    <text:h text:outline-level="1">Introduction</text:h>
                    <text:p>Water carries the memory of every stone.</text:p>
                </office:text></office:body></office:document-content>"""
            )
        }
        val odtBook = (parser.importFromUri(Uri.fromFile(odtFile)) as ImportResult.Success).book
        assertEquals(BookFormat.ODT.name, odtBook.format)
        assertEquals("Quiet Rivers", odtBook.title)
        val odtContent = parser.loadBookContent(odtBook)
        assertEquals("Introduction", odtContent.chapters.first().title)
        assertEquals("Water carries the memory of every stone.", odtContent.chapters.first().paragraphs.first())
        parser.removeBookFiles(odtBook)
        odtFile.delete()

        // FB2.ZIP
        val fbzFile = File(context.cacheDir, "tales.fb2.zip")
        java.util.zip.ZipOutputStream(fbzFile.outputStream()).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("tales.fb2"))
            zos.write(
                """<?xml version="1.0" encoding="utf-8"?>
                <FictionBook>
                  <description><title-info>
                    <author><first-name>Ivan</first-name><last-name>Test</last-name></author>
                    <book-title>Winter Tales</book-title>
                    <annotation><p>Short stories from the north.</p></annotation>
                  </title-info></description>
                  <body><section><title><p>Snowfall</p></title><p>The lantern flickered by the gate.</p></section></body>
                </FictionBook>""".trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()
        }
        val fbzBook = (parser.importFromUri(Uri.fromFile(fbzFile)) as ImportResult.Success).book
        assertEquals(BookFormat.FB2.name, fbzBook.format)
        assertEquals("Winter Tales", fbzBook.title)
        assertEquals("Ivan Test", fbzBook.author)
        val fbzContent = parser.loadBookContent(fbzBook)
        assertEquals("The lantern flickered by the gate.", fbzContent.chapters.first().paragraphs.first())
        parser.removeBookFiles(fbzBook)
        fbzFile.delete()
    }

    private fun writeMinimalMobi(
        dest: File,
        title: String,
        author: String,
        description: String,
        bodyHtml: String,
        encrypted: Boolean
    ): File {
        val textBytes = bodyHtml.toByteArray(Charsets.UTF_8)
        val titleBytes = title.toByteArray(Charsets.UTF_8)

        val exthRecords = mutableListOf<Pair<Int, ByteArray>>()
        if (author.isNotBlank()) exthRecords.add(100 to author.toByteArray(Charsets.UTF_8))
        if (description.isNotBlank()) exthRecords.add(103 to description.toByteArray(Charsets.UTF_8))
        exthRecords.add(503 to titleBytes)

        val exthBuf = java.io.ByteArrayOutputStream()
        exthBuf.write("EXTH".toByteArray(Charsets.US_ASCII))
        val exthBody = java.io.ByteArrayOutputStream()
        for ((type, payload) in exthRecords) {
            writeBe32(exthBody, type)
            writeBe32(exthBody, payload.size + 8)
            exthBody.write(payload)
        }
        val exthTotalLen = 12 + exthBody.size()
        writeBe32(exthBuf, exthTotalLen)
        writeBe32(exthBuf, exthRecords.size)
        exthBuf.write(exthBody.toByteArray())
        val exthBytes = exthBuf.toByteArray()

        val mobiHeaderLen = 232
        val rec0PrefixLen = 16 + mobiHeaderLen + exthBytes.size
        val rec0 = ByteArray(rec0PrefixLen + titleBytes.size)
        // PalmDOC header
        writeBe16(rec0, 0, 1) // uncompressed
        writeBe32(rec0, 4, textBytes.size)
        writeBe16(rec0, 8, 1) // 1 text record
        writeBe16(rec0, 10, 4096)
        writeBe16(rec0, 12, if (encrypted) 2 else 0)
        // MOBI header
        "MOBI".toByteArray(Charsets.US_ASCII).copyInto(rec0, 16)
        writeBe32(rec0, 20, mobiHeaderLen)
        writeBe32(rec0, 28, 65001) // UTF-8
        writeBe32(rec0, 84, rec0PrefixLen) // fullNameOffset
        writeBe32(rec0, 88, titleBytes.size) // fullNameLength
        writeBe32(rec0, 108, 0xFFFF_FFFF.toInt()) // no images
        writeBe32(rec0, 128, 0x40) // has EXTH
        exthBytes.copyInto(rec0, 16 + mobiHeaderLen)
        titleBytes.copyInto(rec0, rec0PrefixLen)

        val numRecords = 2
        val rec0Offset = 78 + numRecords * 8 + 2
        val rec1Offset = rec0Offset + rec0.size

        dest.outputStream().use { out ->
            val header = ByteArray(78)
            val pdbName = title.take(31).toByteArray(Charsets.US_ASCII)
            pdbName.copyInto(header, 0)
            "BOOKMOBI".toByteArray(Charsets.US_ASCII).copyInto(header, 60)
            writeBe16(header, 76, numRecords)
            out.write(header)

            val tbl = ByteArray(numRecords * 8 + 2)
            writeBe32(tbl, 0, rec0Offset)
            writeBe32(tbl, 8, rec1Offset)
            out.write(tbl)
            out.write(rec0)
            out.write(textBytes)
        }
        return dest
    }

    private fun writeBe16(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeBe32(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun writeBe32(out: java.io.ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeMinimalTar(dest: File, entries: List<Pair<String, ByteArray>>) {
        dest.outputStream().use { out ->
            for ((name, data) in entries) {
                val header = ByteArray(512)
                name.toByteArray(Charsets.UTF_8).copyInto(header, 0)
                "0000644\u0000".toByteArray(Charsets.US_ASCII).copyInto(header, 100)
                val sizeOct = data.size.toString(8).padStart(11, '0') + "\u0000"
                sizeOct.toByteArray(Charsets.US_ASCII).copyInto(header, 124)
                header[156] = '0'.code.toByte()
                out.write(header)
                out.write(data)
                val pad = (512 - (data.size % 512)) % 512
                if (pad > 0) out.write(ByteArray(pad))
            }
            out.write(ByteArray(1024)) // end-of-archive blocks
        }
    }
}
