package com.chartis.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigrationAndFtsTest {

    private lateinit var db: ChartisDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ChartisDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun fts4Search_findsDocumentByOcrTextAndTitle() = runTest {
        val dao = db.documentDao()
        val now = System.currentTimeMillis()
        dao.upsert(
            DocumentEntity(
                id = "doc-1",
                title = "October Utility Bill",
                originalFilename = "bill.pdf",
                format = "PDF",
                mimeType = "application/pdf",
                filePath = "documents/doc-1.pdf",
                ocrText = "Pacific Gas and Electric statement account 889412 total due 142.50",
                ocrStatus = "DONE",
                createdAt = now,
                modifiedAt = now,
            ),
        )
        dao.upsert(
            DocumentEntity(
                id = "doc-vault",
                title = "Secret Passport",
                originalFilename = "pass.pdf",
                format = "PDF",
                mimeType = "application/pdf",
                filePath = "vault/doc-vault.chv",
                ocrText = "Pacific secret token",
                isInVault = true,
                createdAt = now,
                modifiedAt = now,
            ),
        )

        val hits = dao.searchFts("Pacific*")
        // FTS search excludes vault documents by design
        assertEquals(1, hits.size)
        assertEquals("doc-1", hits.first().id)
    }

    @Test
    fun folderTagsCollections_persistCleanly() = runTest {
        val org = db.organizerDao()
        val docDao = db.documentDao()
        val now = System.currentTimeMillis()

        val parent = FolderEntity("f1", "Finance", null, createdAt = now)
        val child = FolderEntity("f2", "Taxes 2026", "f1", createdAt = now)
        org.upsertFolder(parent)
        org.upsertFolder(child)

        docDao.upsert(
            DocumentEntity(
                id = "d1",
                title = "W2 Form",
                originalFilename = "w2.pdf",
                format = "PDF",
                mimeType = "application/pdf",
                filePath = "documents/d1.pdf",
                folderId = "f2",
                createdAt = now,
                modifiedAt = now,
            ),
        )
        val tag = TagEntity("t1", "Tax")
        org.upsertTag(tag)
        org.addTagToDoc(DocumentTagCrossRef("d1", "t1"))

        val tagged = org.observeDocsWithTag("t1").first()
        assertEquals(1, tagged.size)
        assertEquals("f2", tagged.first().folderId)
    }

    @Test
    fun migration1To2_preservesDocumentsAndAddsNewColumns() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        // Create a v1 schema SQLite database manually
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(sqLite: SupportSQLiteDatabase) {
                    sqLite.execSQL(
                        """
                        CREATE TABLE documents (
                            id TEXT NOT NULL PRIMARY KEY,
                            title TEXT NOT NULL,
                            originalFilename TEXT NOT NULL,
                            format TEXT NOT NULL,
                            mimeType TEXT NOT NULL,
                            filePath TEXT NOT NULL,
                            originalFilePath TEXT,
                            thumbnailPath TEXT,
                            folderId TEXT,
                            pageCount INTEGER NOT NULL,
                            sizeBytes INTEGER NOT NULL,
                            sha256 TEXT NOT NULL,
                            docType TEXT NOT NULL,
                            ocrText TEXT NOT NULL,
                            ocrStatus TEXT NOT NULL,
                            ocrLanguage TEXT NOT NULL,
                            ocrConfidence REAL,
                            extractedFieldsJson TEXT NOT NULL,
                            notes TEXT NOT NULL,
                            isFavorite INTEGER NOT NULL,
                            isPinned INTEGER NOT NULL,
                            isArchived INTEGER NOT NULL,
                            isTrashed INTEGER NOT NULL,
                            trashedAt INTEGER,
                            isInVault INTEGER NOT NULL,
                            isPasswordProtected INTEGER NOT NULL,
                            createdAt INTEGER NOT NULL,
                            modifiedAt INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    sqLite.insert(
                        "documents",
                        SQLiteDatabase.CONFLICT_REPLACE,
                        ContentValues().apply {
                            put("id", "v1-doc")
                            put("title", "Legacy Doc")
                            put("originalFilename", "legacy.pdf")
                            put("format", "PDF")
                            put("mimeType", "application/pdf")
                            put("filePath", "documents/v1-doc.pdf")
                            put("pageCount", 1)
                            put("sizeBytes", 100L)
                            put("sha256", "abc")
                            put("docType", "GENERAL")
                            put("ocrText", "Legacy OCR")
                            put("ocrStatus", "DONE")
                            put("ocrLanguage", "en-Latn")
                            put("extractedFieldsJson", "{}")
                            put("notes", "")
                            put("isFavorite", 0)
                            put("isPinned", 0)
                            put("isArchived", 0)
                            put("isTrashed", 0)
                            put("isInVault", 0)
                            put("isPasswordProtected", 0)
                            put("createdAt", 1000L)
                            put("modifiedAt", 1000L)
                        },
                    )
                }

                override fun onUpgrade(sqLite: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        ChartisDatabase.MIGRATION_1_2.migrate(rawDb)

        rawDb.query("SELECT id, title, readingPageIndex, perceptualHash FROM documents WHERE id = 'v1-doc'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Doc", c.getString(1))
            assertEquals(0, c.getInt(2))
            assertTrue(c.isNull(3))
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }
}
