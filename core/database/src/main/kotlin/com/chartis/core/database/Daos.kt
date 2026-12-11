package com.chartis.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isArchived = 0 AND isInVault = 0 ORDER BY modifiedAt DESC")
    fun observeActiveDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isArchived = 0 AND isInVault = 0 AND folderId IS NULL ORDER BY modifiedAt DESC")
    fun observeInboxDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isInVault = 0 AND isFavorite = 1 ORDER BY modifiedAt DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isArchived = 1 AND isInVault = 0 ORDER BY modifiedAt DESC")
    fun observeArchived(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashed(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isInVault = 1 AND isTrashed = 0 ORDER BY modifiedAt DESC")
    fun observeVaultDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isInVault = 0 AND folderId = :folderId ORDER BY modifiedAt DESC")
    fun observeByFolder(folderId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observeById(id: String): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents")
    suspend fun getAllOnce(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isInVault = 0")
    suspend fun getNonVaultOnce(): List<DocumentEntity>

    @Query("SELECT title FROM documents WHERE isTrashed = 0")
    suspend fun getAllTitlesOnce(): List<String>

    @Query(
        """
        SELECT d.* FROM documents d
        JOIN documents_fts fts ON d.rowid = fts.rowid
        WHERE documents_fts MATCH :ftsQuery
          AND d.isTrashed = 0
          AND d.isInVault = 0
        ORDER BY d.modifiedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun searchFts(ftsQuery: String, limit: Int = 200): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE sha256 = :sha256 AND sha256 != '' AND isTrashed = 0")
    suspend fun findBySha256(sha256: String): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND isInVault = 0 AND ocrStatus IN ('NONE', 'PENDING')")
    suspend fun getPendingOcrDocuments(): List<DocumentEntity>

    @Upsert
    suspend fun upsert(document: DocumentEntity)

    @Query("UPDATE documents SET ocrText = :ocrText, ocrStatus = :status, ocrConfidence = :confidence, docType = :docType, extractedFieldsJson = :fieldsJson, modifiedAt = :now WHERE id = :id")
    suspend fun updateOcrResult(
        id: String,
        ocrText: String,
        status: String,
        confidence: Float?,
        docType: String,
        fieldsJson: String,
        now: Long,
    )

    @Query("UPDATE documents SET readingPageIndex = :pageIndex WHERE id = :id")
    suspend fun updateReadingPage(id: String, pageIndex: Int)

    @Query("UPDATE documents SET isTrashed = 1, trashedAt = :now, modifiedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: String, now: Long)

    @Query("UPDATE documents SET isTrashed = 0, trashedAt = NULL, modifiedAt = :now WHERE id = :id")
    suspend fun restoreFromTrash(id: String, now: Long)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM documents WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMillis")
    suspend fun getExpiredTrash(cutoffMillis: Long): List<DocumentEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM documents WHERE isTrashed = 0")
    fun observeTotalStorageBytes(): Flow<Long>

    @Query("DELETE FROM documents")
    suspend fun deleteAll()
}

@Dao
interface PageDao {
    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY pageIndex ASC")
    fun observePages(documentId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY pageIndex ASC")
    suspend fun getPagesOnce(documentId: String): List<PageEntity>

    @Upsert
    suspend fun upsertAll(pages: List<PageEntity>)

    @Upsert
    suspend fun upsert(page: PageEntity)

    @Query("DELETE FROM pages WHERE documentId = :documentId")
    suspend fun deleteByDocument(documentId: String)

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deleteById(pageId: String)
}

@Dao
interface OrganizerDao {
    @Query("SELECT * FROM folders ORDER BY isPinned DESC, name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun getFoldersOnce(): List<FolderEntity>

    @Upsert
    suspend fun upsertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: String)

    @Query("SELECT * FROM collections ORDER BY name ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getCollectionsOnce(): List<CollectionEntity>

    @Upsert
    suspend fun upsertCollection(collection: CollectionEntity)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollection(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addDocToCollection(ref: DocumentCollectionCrossRef)

    @Query("DELETE FROM document_collection_cross_ref WHERE documentId = :docId AND collectionId = :colId")
    suspend fun removeDocFromCollection(docId: String, colId: String)

    @Query("SELECT d.* FROM documents d JOIN document_collection_cross_ref r ON d.id = r.documentId WHERE r.collectionId = :collectionId AND d.isTrashed = 0 AND d.isInVault = 0")
    fun observeDocumentsInCollection(collectionId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM document_collection_cross_ref")
    suspend fun getCollectionRefsOnce(): List<DocumentCollectionCrossRef>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun getTagsOnce(): List<TagEntity>

    @Upsert
    suspend fun upsertTag(tag: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTagToDoc(ref: DocumentTagCrossRef)

    @Query("DELETE FROM document_tag_cross_ref WHERE documentId = :docId AND tagId = :tagId")
    suspend fun removeTagFromDoc(docId: String, tagId: String)

    @Query("SELECT t.* FROM tags t JOIN document_tag_cross_ref r ON t.id = r.tagId WHERE r.documentId = :docId ORDER BY t.name ASC")
    fun observeTagsForDoc(docId: String): Flow<List<TagEntity>>

    @Query("SELECT d.* FROM documents d JOIN document_tag_cross_ref r ON d.id = r.documentId WHERE r.tagId = :tagId AND d.isTrashed = 0 AND d.isInVault = 0")
    fun observeDocsWithTag(tagId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM document_tag_cross_ref")
    suspend fun getTagRefsOnce(): List<DocumentTagCrossRef>

    @Query("SELECT * FROM smart_folders ORDER BY createdAt DESC")
    fun observeSmartFolders(): Flow<List<SmartFolderEntity>>

    @Upsert
    suspend fun upsertSmartFolder(smartFolder: SmartFolderEntity)

    @Query("DELETE FROM smart_folders WHERE id = :id")
    suspend fun deleteSmartFolder(id: String)

    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC")
    fun observeSavedSearches(): Flow<List<SavedSearchEntity>>

    @Upsert
    suspend fun upsertSavedSearch(savedSearch: SavedSearchEntity)

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun deleteSavedSearch(id: String)

    @Query("DELETE FROM folders")
    suspend fun deleteAllFolders()

    @Query("DELETE FROM collections")
    suspend fun deleteAllCollections()

    @Query("DELETE FROM tags")
    suspend fun deleteAllTags()
}

@Dao
interface AnnotationAndExtrasDao {
    @Query("SELECT * FROM annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    fun observeAnnotations(documentId: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE documentId = :documentId ORDER BY pageIndex ASC, createdAt ASC")
    suspend fun getAnnotationsOnce(documentId: String): List<AnnotationEntity>

    @Upsert
    suspend fun upsertAnnotation(annotation: AnnotationEntity)

    @Query("DELETE FROM annotations WHERE id = :id")
    suspend fun deleteAnnotation(id: String)

    @Query("DELETE FROM annotations WHERE documentId = :documentId")
    suspend fun deleteAnnotationsForDocument(documentId: String)

    @Query("SELECT * FROM scan_drafts ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatestDraft(): Flow<ScanDraftEntity?>

    @Query("SELECT * FROM scan_drafts ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestDraftOnce(): ScanDraftEntity?

    @Upsert
    suspend fun upsertDraft(draft: ScanDraftEntity)

    @Query("DELETE FROM scan_drafts WHERE id = :id")
    suspend fun deleteDraft(id: String)

    @Query("DELETE FROM scan_drafts")
    suspend fun clearDrafts()

    @Query("SELECT * FROM reminders WHERE documentId = :documentId ORDER BY triggerAtMillis ASC")
    fun observeRemindersForDoc(documentId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isEnabled = 1 ORDER BY triggerAtMillis ASC")
    fun observeAllReminders(): Flow<List<ReminderEntity>>

    @Upsert
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)

    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun observeSignatures(): Flow<List<SignatureEntity>>

    @Upsert
    suspend fun upsertSignature(signature: SignatureEntity)

    @Query("DELETE FROM signatures WHERE id = :id")
    suspend fun deleteSignature(id: String)
}
