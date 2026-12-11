package com.chartis.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DocumentEntity::class,
        DocumentFtsEntity::class,
        PageEntity::class,
        FolderEntity::class,
        CollectionEntity::class,
        DocumentCollectionCrossRef::class,
        TagEntity::class,
        DocumentTagCrossRef::class,
        AnnotationEntity::class,
        SmartFolderEntity::class,
        SavedSearchEntity::class,
        ScanDraftEntity::class,
        ReminderEntity::class,
        SignatureEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ChartisDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun pageDao(): PageDao
    abstract fun organizerDao(): OrganizerDao
    abstract fun annotationAndExtrasDao(): AnnotationAndExtrasDao

    companion object {
        const val DB_NAME = "chartis.db"

        /**
         * Schema v1 -> v2 migration adding reading position tracking and perceptual duplicate hash.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN perceptualHash INTEGER")
                db.execSQL("ALTER TABLE documents ADD COLUMN readingPageIndex INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): ChartisDatabase =
            Room.databaseBuilder(context.applicationContext, ChartisDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
