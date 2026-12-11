package com.chartis.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["folderId"]),
        Index(value = ["modifiedAt"]),
        Index(value = ["isTrashed", "isArchived", "isInVault"]),
        Index(value = ["sha256"]),
    ],
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val originalFilename: String,
    val format: String,
    val mimeType: String,
    val filePath: String,
    val originalFilePath: String? = null,
    val thumbnailPath: String? = null,
    val folderId: String? = null,
    val pageCount: Int = 1,
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val perceptualHash: Long? = null,
    val docType: String = "GENERAL",
    val ocrText: String = "",
    val ocrStatus: String = "NONE",
    val ocrLanguage: String = "en-Latn",
    val ocrConfidence: Float? = null,
    val extractedFieldsJson: String = "{}",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val isInVault: Boolean = false,
    val isPasswordProtected: Boolean = false,
    val readingPageIndex: Int = 0,
    val createdAt: Long,
    val modifiedAt: Long,
)

@Fts4(contentEntity = DocumentEntity::class)
@Entity(tableName = "documents_fts")
data class DocumentFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Int = 0,
    val title: String,
    val originalFilename: String,
    val docType: String,
    val ocrText: String,
    val extractedFieldsJson: String,
    val notes: String,
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["documentId", "pageIndex"])],
)
data class PageEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageIndex: Int,
    val imagePath: String,
    val originalImagePath: String? = null,
    val editParamsJson: String = "{}",
    val ocrText: String = "",
    val ocrBlocksJson: String = "[]",
    val ocrConfidence: Float? = null,
    val width: Int = 0,
    val height: Int = 0,
    val rotationDegrees: Int = 0,
    val isBookmarked: Boolean = false,
)

@Entity(
    tableName = "folders",
    indices = [Index(value = ["parentId"])],
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val colorHex: Long = 0xFF3F51B5L,
    val isPinned: Boolean = false,
    val createdAt: Long,
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long,
)

@Entity(
    tableName = "document_collection_cross_ref",
    primaryKeys = ["documentId", "collectionId"],
    indices = [Index(value = ["collectionId"])],
)
data class DocumentCollectionCrossRef(
    val documentId: String,
    val collectionId: String,
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: Long = 0xFF546E7AL,
)

@Entity(
    tableName = "document_tag_cross_ref",
    primaryKeys = ["documentId", "tagId"],
    indices = [Index(value = ["tagId"])],
)
data class DocumentTagCrossRef(
    val documentId: String,
    val tagId: String,
)

@Entity(
    tableName = "annotations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["documentId", "pageIndex"])],
)
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageIndex: Int,
    val type: String,
    val payloadJson: String,
    val colorArgb: Int,
    val strokeWidth: Float = 4f,
    val opacity: Float = 1f,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "smart_folders")
data class SmartFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val ruleJson: String,
    val createdAt: Long,
)

@Entity(tableName = "saved_searches")
data class SavedSearchEntity(
    @PrimaryKey val id: String,
    val name: String,
    val query: String,
    val filtersJson: String,
    val createdAt: Long,
)

@Entity(tableName = "scan_drafts")
data class ScanDraftEntity(
    @PrimaryKey val id: String,
    val presetName: String,
    val pagesJson: String,
    val pageSize: String = "AUTO",
    val updatedAt: Long,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["documentId"])],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val title: String,
    val triggerAtMillis: Long,
    val type: String,
    val isEnabled: Boolean = true,
    val workRequestId: String? = null,
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey val id: String,
    val label: String,
    val imagePath: String,
    val isInitials: Boolean = false,
    val createdAt: Long,
)
