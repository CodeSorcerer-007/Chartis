package com.chartis.core.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.chartis.core.common.AppError
import com.chartis.core.common.ChartisDispatchers
import com.chartis.core.common.DefaultChartisDispatchers
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.FormatUtils
import com.chartis.core.common.OfficeDocumentHelper
import com.chartis.core.database.AnnotationEntity
import com.chartis.core.database.ChartisDatabase
import com.chartis.core.database.CollectionEntity
import com.chartis.core.database.DocumentCollectionCrossRef
import com.chartis.core.database.DocumentEntity
import com.chartis.core.database.DocumentTagCrossRef
import com.chartis.core.database.FolderEntity
import com.chartis.core.database.PageEntity
import com.chartis.core.database.ReminderEntity
import com.chartis.core.database.SavedSearchEntity
import com.chartis.core.database.ScanDraftEntity
import com.chartis.core.database.SignatureEntity
import com.chartis.core.database.SmartFolderEntity
import com.chartis.core.database.TagEntity
import com.chartis.core.ocr.DocumentCategory
import com.chartis.core.ocr.DocumentClassifier
import com.chartis.core.ocr.ExtractedDocFields
import com.chartis.core.ocr.OcrEngine
import com.chartis.core.ocr.PageOcrResult
import com.chartis.core.pdf.BakedAnnotation
import com.chartis.core.pdf.PdfCreatePageInput
import com.chartis.core.pdf.PdfEngine
import com.chartis.core.pdf.PdfPageOrientation
import com.chartis.core.pdf.PdfPageRenderer
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.security.TempCleanupManager
import com.chartis.core.security.VaultCryptoManager
import com.chartis.core.security.VaultSessionManager
import com.chartis.core.storage.BackupCollectionRecord
import com.chartis.core.storage.BackupDocumentRecord
import com.chartis.core.storage.BackupFolderRecord
import com.chartis.core.storage.BackupManifest
import com.chartis.core.storage.BackupManager
import com.chartis.core.storage.BackupTagRecord
import com.chartis.core.storage.BackupVerificationResult
import com.chartis.core.storage.FileRepository
import com.chartis.core.storage.RestoreConflictPolicy
import com.chartis.core.storage.RestorePreview
import com.chartis.core.storage.SafExportImportManager
import com.chartis.core.storage.StorageStats
import com.chartis.core.vision.EnhanceParams
import com.chartis.core.vision.ImageEnhancer
import com.chartis.core.vision.ImageToolkit
import com.chartis.core.vision.PerceptualHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

data class ImportOutcome(
    val document: DocumentItem,
    val duplicateWarnings: List<DocumentItem>,
)

data class SaveScanConfig(
    val title: String,
    val folderId: String? = null,
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val orientation: PdfPageOrientation = PdfPageOrientation.AUTO,
    val jpegQuality: Int = 85,
    val searchablePdf: Boolean = true,
    val runOcrNow: Boolean = true,
    val ocrLanguage: String = "en-Latn",
    val exportAsImagesOnly: Boolean = false,
    val exportImageFormat: DocumentFormat = DocumentFormat.JPEG,
    val categoryHint: DocumentCategory = DocumentCategory.GENERAL,
)

class DocumentRepository(
    private val context: Context,
    private val db: ChartisDatabase,
    val fileRepo: FileRepository,
    val safManager: SafExportImportManager,
    val vaultCrypto: VaultCryptoManager,
    val vaultSession: VaultSessionManager,
    val tempCleanup: TempCleanupManager,
    val pdfEngine: PdfEngine,
    val pdfRenderer: PdfPageRenderer,
    val ocrEngine: OcrEngine,
    val backupManager: BackupManager,
    val settingsRepo: SettingsRepository,
    private val dispatchers: ChartisDispatchers = DefaultChartisDispatchers,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val docDao = db.documentDao()
    private val pageDao = db.pageDao()
    private val orgDao = db.organizerDao()
    private val extrasDao = db.annotationAndExtrasDao()

    fun observeActiveDocuments(): Flow<List<DocumentItem>> =
        docDao.observeActiveDocuments().map { list -> list.map { it.toDomain() } }

    fun observeInboxDocuments(): Flow<List<DocumentItem>> =
        docDao.observeInboxDocuments().map { list -> list.map { it.toDomain() } }

    fun observeFavorites(): Flow<List<DocumentItem>> =
        docDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    fun observeArchived(): Flow<List<DocumentItem>> =
        docDao.observeArchived().map { list -> list.map { it.toDomain() } }

    fun observeTrashed(): Flow<List<DocumentItem>> =
        docDao.observeTrashed().map { list -> list.map { it.toDomain() } }

    fun observeVaultDocuments(): Flow<List<DocumentItem>> =
        docDao.observeVaultDocuments().map { list -> list.map { it.toDomain() } }

    fun observeByFolder(folderId: String): Flow<List<DocumentItem>> =
        docDao.observeByFolder(folderId).map { list -> list.map { it.toDomain() } }

    fun observeDocument(id: String): Flow<DocumentItem?> =
        docDao.observeById(id).map { it?.toDomain() }

    fun observePages(documentId: String): Flow<List<PageEntity>> = pageDao.observePages(documentId)
    fun observeFolders(): Flow<List<FolderEntity>> = orgDao.observeFolders()
    fun observeCollections(): Flow<List<CollectionEntity>> = orgDao.observeCollections()
    fun observeDocumentsInCollection(collectionId: String): Flow<List<DocumentItem>> =
        orgDao.observeDocumentsInCollection(collectionId).map { list -> list.map { it.toDomain() } }

    fun observeTags(): Flow<List<TagEntity>> = orgDao.observeTags()
    fun observeTagsForDoc(docId: String): Flow<List<TagEntity>> = orgDao.observeTagsForDoc(docId)
    fun observeDocsWithTag(tagId: String): Flow<List<DocumentItem>> =
        orgDao.observeDocsWithTag(tagId).map { list -> list.map { it.toDomain() } }

    fun observeSmartFolders(): Flow<List<SmartFolderEntity>> = orgDao.observeSmartFolders()
    fun observeSavedSearches(): Flow<List<SavedSearchEntity>> = orgDao.observeSavedSearches()
    fun observeAnnotations(docId: String): Flow<List<AnnotationEntity>> = extrasDao.observeAnnotations(docId)
    fun observeSignatures(): Flow<List<SignatureEntity>> = extrasDao.observeSignatures()
    fun observeRemindersForDoc(docId: String): Flow<List<ReminderEntity>> = extrasDao.observeRemindersForDoc(docId)
    fun observeAllReminders(): Flow<List<ReminderEntity>> = extrasDao.observeAllReminders()
    fun observeTotalManagedBytes(): Flow<Long> = docDao.observeTotalStorageBytes()

    fun observeLatestDraft(): Flow<ScanDraft?> =
        extrasDao.observeLatestDraft().map { entity -> entity?.toDomain() }

    suspend fun getDocumentOnce(id: String): DocumentItem? = withContext(dispatchers.io) {
        docDao.getById(id)?.toDomain()
    }

    suspend fun getPagesOnce(docId: String): List<PageEntity> = withContext(dispatchers.io) {
        pageDao.getPagesOnce(docId)
    }

    suspend fun computeStorageStats(): StorageStats = withContext(dispatchers.io) {
        fileRepo.computeStorageStats()
    }

    // --- Draft Management ---
    suspend fun saveDraft(draft: ScanDraft) = withContext(dispatchers.io) {
        val entity = ScanDraftEntity(
            id = draft.id,
            presetName = draft.preset.name,
            pagesJson = json.encodeToString(draft.pages),
            pageSize = draft.pageSize.name,
            updatedAt = System.currentTimeMillis(),
        )
        extrasDao.upsertDraft(entity)
    }

    suspend fun clearDraft(draftId: String) = withContext(dispatchers.io) {
        extrasDao.deleteDraft(draftId)
        fileRepo.deleteDraftDir(draftId)
    }

    // --- Scanning & Saving ---
    suspend fun saveScanSession(
        pages: List<ScanDraftPage>,
        config: SaveScanConfig,
        draftIdToClear: String? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<DocumentItem> = withContext(dispatchers.io) {
        runCatching {
            require(pages.isNotEmpty()) { "Cannot save an empty scan session." }
            fileRepo.ensureEnoughSpace(4L * 1024L * 1024L)

            val docId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val existingTitles = docDao.getAllTitlesOnce().map { it.lowercase(Locale.ROOT) }.toSet()
            val uniqueTitle = FormatUtils.resolveUniqueName(config.title, existingTitles)

            val ocrResults = mutableListOf<PageOcrResult?>()
            val pageInputs = mutableListOf<PdfCreatePageInput>()
            val persistedPages = mutableListOf<PageEntity>()

            pages.forEachIndexed { idx, draftPage ->
                onProgress((idx + 1).toFloat() / (pages.size + 1), "Processing page ${idx + 1} of ${pages.size}")
                val pageId = UUID.randomUUID().toString()
                val origSrc = File(draftPage.originalImagePath)
                val procSrc = File(draftPage.processedImagePath)
                val permanentOrig = fileRepo.newOriginalPageFile(pageId, "jpg")
                val permanentProc = fileRepo.newPageFile(pageId, "jpg")

                if (origSrc.exists()) origSrc.copyTo(permanentOrig, overwrite = true)
                if (procSrc.exists()) {
                    procSrc.copyTo(permanentProc, overwrite = true)
                } else if (permanentOrig.exists()) {
                    val bmp = ImageToolkit.decodeSafely(permanentOrig, 2400)
                    val enhanced = ImageEnhancer.processPage(bmp, draftPage.enhanceParams, 2400)
                    permanentProc.outputStream().use { enhanced.compress(Bitmap.CompressFormat.JPEG, config.jpegQuality, it) }
                    if (enhanced !== bmp) enhanced.recycle()
                    bmp.recycle()
                }

                var pageOcr: PageOcrResult? = null
                if (config.runOcrNow) {
                    val bmp = ImageToolkit.decodeSafely(permanentProc, 2200)
                    pageOcr = ocrEngine.recognizeBitmap(bmp, config.ocrLanguage).getOrNull()
                    bmp.recycle()
                }
                ocrResults += pageOcr
                pageInputs += PdfCreatePageInput(permanentProc, pageOcr)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(permanentProc.absolutePath, bounds)
                persistedPages += PageEntity(
                    id = pageId,
                    documentId = docId,
                    pageIndex = idx,
                    imagePath = fileRepo.toRelativePath(permanentProc),
                    originalImagePath = if (permanentOrig.exists()) fileRepo.toRelativePath(permanentOrig) else null,
                    editParamsJson = json.encodeToString(draftPage.enhanceParams),
                    ocrText = pageOcr?.fullText.orEmpty(),
                    ocrBlocksJson = json.encodeToString(pageOcr?.lines.orEmpty()),
                    ocrConfidence = pageOcr?.meanConfidence,
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    rotationDegrees = draftPage.enhanceParams.rotationDegrees,
                )
            }

            onProgress(0.92f, "Generating document file")
            val primaryFormat: DocumentFormat
            val destFile: File
            if (config.exportAsImagesOnly && pages.size == 1) {
                primaryFormat = config.exportImageFormat
                destFile = fileRepo.newDocumentFile(docId, primaryFormat.extension)
                val firstProc = fileRepo.resolveDocumentFile(persistedPages.first().imagePath)
                if (primaryFormat == DocumentFormat.JPEG) {
                    firstProc.copyTo(destFile, overwrite = true)
                } else {
                    ImageToolkit.convertOrCompress(firstProc, destFile, primaryFormat, config.jpegQuality)
                }
            } else {
                primaryFormat = DocumentFormat.PDF
                destFile = fileRepo.newDocumentFile(docId, "pdf")
                pdfEngine.createPdfFromImages(
                    pages = pageInputs,
                    destFile = destFile,
                    pageSize = config.pageSize,
                    orientation = config.orientation,
                    jpegQuality = config.jpegQuality,
                    embedOcrTextLayer = config.searchablePdf,
                    title = uniqueTitle,
                ).getOrThrow()
            }

            // Also preserve an unmodified original PDF or image snapshot when exporting multi-page
            val origFile = fileRepo.newOriginalFile(docId, primaryFormat.extension)
            destFile.copyTo(origFile, overwrite = true)

            val firstProcFile = fileRepo.resolveDocumentFile(persistedPages.first().imagePath)
            val thumbFile = fileRepo.newThumbnailFile(docId)
            val firstBmp = ImageToolkit.decodeSafely(firstProcFile, 900)
            val dHash = PerceptualHasher.computeDHash(firstBmp)
            ImageToolkit.generateThumbnail(firstBmp, thumbFile)
            firstBmp.recycle()

            val combinedText = ocrResults.filterNotNull().joinToString("\n\n") { it.fullText }.trim()
            val allBarcodes = ocrResults.filterNotNull().flatMap { it.barcodes }
            val confidences = ocrResults.mapNotNull { it?.meanConfidence }
            val meanConf = if (confidences.isNotEmpty()) confidences.average().toFloat() else null
            val fields = if (combinedText.isNotBlank() || allBarcodes.isNotEmpty()) {
                DocumentClassifier.classifyAndExtract(combinedText, allBarcodes)
            } else {
                ExtractedDocFields(category = config.categoryHint)
            }

            val docEntity = DocumentEntity(
                id = docId,
                title = uniqueTitle,
                originalFilename = "${uniqueTitle}.${primaryFormat.extension}",
                format = primaryFormat.name,
                mimeType = primaryFormat.mimeType,
                filePath = fileRepo.toRelativePath(destFile),
                originalFilePath = fileRepo.toRelativePath(origFile),
                thumbnailPath = fileRepo.toRelativePath(thumbFile),
                folderId = config.folderId,
                pageCount = pages.size,
                sizeBytes = destFile.length(),
                sha256 = FormatUtils.sha256Hex(destFile),
                perceptualHash = dHash,
                docType = fields.category.name,
                ocrText = combinedText,
                ocrStatus = if (config.runOcrNow) OcrStatus.DONE.name else OcrStatus.PENDING.name,
                ocrLanguage = config.ocrLanguage,
                ocrConfidence = meanConf,
                extractedFieldsJson = json.encodeToString(fields),
                createdAt = now,
                modifiedAt = now,
            )

            docDao.upsert(docEntity)
            pageDao.upsertAll(persistedPages)
            if (draftIdToClear != null) {
                clearDraft(draftIdToClear)
            }
            if (!config.runOcrNow) {
                enqueueBackgroundOcr(docId)
            }
            docEntity.toDomain()
        }
    }

    // --- Import ---
    suspend fun importUri(
        uri: Uri,
        folderId: String? = null,
        runOcrAutomatically: Boolean = true,
    ): Result<ImportOutcome> = withContext(dispatchers.io) {
        runCatching {
            val staged = safManager.stageImportFromUri(uri, tempCleanup.processingTempDir).getOrThrow()
            try {
                val dupByHash = docDao.findBySha256(staged.sha256).map { it.toDomain() }
                val docId = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val baseTitle = staged.displayName.substringBeforeLast('.').ifBlank { "Imported_Document" }
                val existingTitles = docDao.getAllTitlesOnce().map { it.lowercase(Locale.ROOT) }.toSet()
                val uniqueTitle = FormatUtils.resolveUniqueName(baseTitle, existingTitles)

                val format = staged.detectedFormat
                val destFile = fileRepo.newDocumentFile(docId, format.extension)
                val origFile = fileRepo.newOriginalFile(docId, format.extension)
                staged.tempFile.copyTo(destFile, overwrite = true)
                staged.tempFile.copyTo(origFile, overwrite = true)

                var pageCount = 1
                var isPwdProtected = false
                var initialText = ""
                var ocrStatus = OcrStatus.NONE
                var thumbRelPath: String? = null
                var dHash: Long? = null

                when (format) {
                    DocumentFormat.PDF -> {
                        val metaRes = pdfEngine.inspectMetadata(destFile)
                        metaRes.fold(
                            onSuccess = { meta ->
                                pageCount = meta.pageCount.coerceAtLeast(1)
                                isPwdProtected = meta.isEncrypted
                                if (!meta.isEncrypted) {
                                    val thumbBmp = pdfRenderer.renderPage(destFile, 0, 380, cacheable = false).getOrNull()
                                    if (thumbBmp != null) {
                                        val tf = fileRepo.newThumbnailFile(docId)
                                        ImageToolkit.generateThumbnail(thumbBmp, tf)
                                        dHash = PerceptualHasher.computeDHash(thumbBmp)
                                        thumbBmp.recycle()
                                        thumbRelPath = fileRepo.toRelativePath(tf)
                                    }
                                    val extractedPages = pdfEngine.extractAllTextByPage(destFile).getOrDefault(emptyList())
                                    val joined = extractedPages.joinToString("\n\n").trim()
                                    if (joined.length >= 24) {
                                        initialText = joined
                                        ocrStatus = OcrStatus.DONE
                                    } else if (runOcrAutomatically) {
                                        ocrStatus = OcrStatus.PENDING
                                    }
                                } else {
                                    ocrStatus = OcrStatus.UNSUPPORTED
                                }
                            },
                            onFailure = { err ->
                                if (err is AppError.PasswordRequired) {
                                    isPwdProtected = true
                                    ocrStatus = OcrStatus.UNSUPPORTED
                                } else {
                                    throw err
                                }
                            },
                        )
                    }
                    DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP, DocumentFormat.HEIC -> {
                        val bmp = ImageToolkit.decodeSafely(destFile, 1200, format)
                        dHash = PerceptualHasher.computeDHash(bmp)
                        val tf = fileRepo.newThumbnailFile(docId)
                        ImageToolkit.generateThumbnail(bmp, tf)
                        thumbRelPath = fileRepo.toRelativePath(tf)

                        val pageId = UUID.randomUUID().toString()
                        val pageFile = fileRepo.newPageFile(pageId, "jpg")
                        val origPageFile = fileRepo.newOriginalPageFile(pageId, "jpg")
                        pageFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        origPageFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                        pageDao.upsert(
                            PageEntity(
                                id = pageId,
                                documentId = docId,
                                pageIndex = 0,
                                imagePath = fileRepo.toRelativePath(pageFile),
                                originalImagePath = fileRepo.toRelativePath(origPageFile),
                                width = bmp.width,
                                height = bmp.height,
                            ),
                        )
                        bmp.recycle()
                        if (runOcrAutomatically) ocrStatus = OcrStatus.PENDING
                    }
                    DocumentFormat.TXT, DocumentFormat.CSV -> {
                        initialText = destFile.readText(Charsets.UTF_8).take(150_000)
                        ocrStatus = OcrStatus.DONE
                    }
                    DocumentFormat.DOCX -> {
                        initialText = destFile.inputStream().use {
                            OfficeDocumentHelper.readDocxParagraphs(it).getOrDefault(emptyList()).joinToString("\n")
                        }
                        ocrStatus = OcrStatus.DONE
                    }
                    DocumentFormat.XLSX -> {
                        initialText = destFile.inputStream().use {
                            OfficeDocumentHelper.readXlsxRows(it).getOrDefault(emptyList())
                                .joinToString("\n") { row -> row.joinToString(" | ") }
                        }
                        ocrStatus = OcrStatus.DONE
                    }
                    DocumentFormat.PPTX -> {
                        val slides = destFile.inputStream().use {
                            OfficeDocumentHelper.readPptxSlides(it).getOrDefault(emptyList())
                        }
                        pageCount = slides.size.coerceAtLeast(1)
                        initialText = slides.joinToString("\n\n")
                        ocrStatus = OcrStatus.DONE
                    }
                    DocumentFormat.RTF -> {
                        initialText = destFile.inputStream().use {
                            OfficeDocumentHelper.readRtfText(it).getOrDefault("")
                        }
                        ocrStatus = OcrStatus.DONE
                    }
                    else -> {
                        ocrStatus = OcrStatus.UNSUPPORTED
                    }
                }

                val fields = if (initialText.isNotBlank()) {
                    DocumentClassifier.classifyAndExtract(initialText)
                } else {
                    ExtractedDocFields()
                }
                val settings = settingsRepo.settingsFlow.first()
                val docEntity = DocumentEntity(
                    id = docId,
                    title = uniqueTitle,
                    originalFilename = staged.displayName,
                    format = format.name,
                    mimeType = staged.mimeType ?: format.mimeType,
                    filePath = fileRepo.toRelativePath(destFile),
                    originalFilePath = fileRepo.toRelativePath(origFile),
                    thumbnailPath = thumbRelPath,
                    folderId = folderId,
                    pageCount = pageCount,
                    sizeBytes = destFile.length(),
                    sha256 = staged.sha256,
                    perceptualHash = dHash,
                    docType = fields.category.name,
                    ocrText = initialText,
                    ocrStatus = ocrStatus.name,
                    ocrLanguage = settings.defaultOcrLanguage,
                    extractedFieldsJson = json.encodeToString(fields),
                    isPasswordProtected = isPwdProtected,
                    createdAt = now,
                    modifiedAt = now,
                )
                docDao.upsert(docEntity)
                if (ocrStatus == OcrStatus.PENDING && !settings.ocrIndexPaused) {
                    enqueueBackgroundOcr(docId)
                }
                ImportOutcome(docEntity.toDomain(), dupByHash)
            } finally {
                staged.tempFile.delete()
            }
        }
    }

    // --- OCR Execution & Search ---
    suspend fun runOcrOnDocument(
        docId: String,
        languageCode: String? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): Result<DocumentItem> = withContext(dispatchers.io) {
        runCatching {
            val entity = docDao.getById(docId) ?: throw AppError.OperationFailed("ERR_NOT_FOUND", "Document not found.")
            if (entity.isInVault && !vaultSession.isUnlocked.value) throw AppError.VaultLocked()
            if (entity.isPasswordProtected) throw AppError.PasswordRequired("Unlock the password-protected PDF before running OCR.")

            val lang = languageCode ?: entity.ocrLanguage
            val format = runCatching { DocumentFormat.valueOf(entity.format) }.getOrDefault(DocumentFormat.UNKNOWN)
            val file = prepareReadableFile(entity)

            docDao.upsert(entity.copy(ocrStatus = OcrStatus.RUNNING.name, ocrLanguage = lang))
            try {
                val pagesText = mutableListOf<String>()
                val confs = mutableListOf<Float>()
                val barcodes = mutableListOf<com.chartis.core.ocr.DetectedBarcode>()

                when (format) {
                    DocumentFormat.PDF -> {
                        val total = pdfRenderer.getPageCount(file).getOrThrow()
                        val existingPages = pageDao.getPagesOnce(docId)
                        for (i in 0 until total) {
                            onProgress((i + 1).toFloat() / total, "Recognizing page ${i + 1} of $total")
                            val bmp = pdfRenderer.renderPage(file, i, 1500, cacheable = false).getOrThrow()
                            val res = try {
                                ocrEngine.recognizeBitmap(bmp, lang).getOrThrow()
                            } finally {
                                bmp.recycle()
                            }
                            pagesText += res.fullText
                            res.meanConfidence?.let { confs += it }
                            barcodes += res.barcodes

                            val existing = existingPages.firstOrNull { it.pageIndex == i }
                            if (existing != null) {
                                pageDao.upsert(
                                    existing.copy(
                                        ocrText = res.fullText,
                                        ocrBlocksJson = json.encodeToString(res.lines),
                                        ocrConfidence = res.meanConfidence,
                                    ),
                                )
                            } else {
                                pageDao.upsert(
                                    PageEntity(
                                        id = UUID.randomUUID().toString(),
                                        documentId = docId,
                                        pageIndex = i,
                                        imagePath = "",
                                        ocrText = res.fullText,
                                        ocrBlocksJson = json.encodeToString(res.lines),
                                        ocrConfidence = res.meanConfidence,
                                    ),
                                )
                            }
                        }
                    }
                    DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP, DocumentFormat.HEIC -> {
                        onProgress(0.5f, "Recognizing image text")
                        val bmp = ImageToolkit.decodeSafely(file, 2200, format)
                        val res = try {
                            ocrEngine.recognizeBitmap(bmp, lang).getOrThrow()
                        } finally {
                            bmp.recycle()
                        }
                        pagesText += res.fullText
                        res.meanConfidence?.let { confs += it }
                        barcodes += res.barcodes
                        val existing = pageDao.getPagesOnce(docId).firstOrNull()
                        if (existing != null) {
                            pageDao.upsert(
                                existing.copy(
                                    ocrText = res.fullText,
                                    ocrBlocksJson = json.encodeToString(res.lines),
                                    ocrConfidence = res.meanConfidence,
                                ),
                            )
                        }
                    }
                    else -> {
                        throw AppError.UnsupportedFormat(format.displayName, "OCR runs on scanned images and PDFs.")
                    }
                }

                val combined = pagesText.joinToString("\n\n").trim()
                val fields = DocumentClassifier.classifyAndExtract(combined, barcodes)
                val meanConf = if (confs.isNotEmpty()) confs.average().toFloat() else null
                val now = System.currentTimeMillis()
                docDao.updateOcrResult(
                    id = docId,
                    ocrText = combined,
                    status = OcrStatus.DONE.name,
                    confidence = meanConf,
                    docType = fields.category.name,
                    fieldsJson = json.encodeToString(fields),
                    now = now,
                )
                docDao.getById(docId)!!.toDomain()
            } catch (t: Throwable) {
                docDao.upsert(entity.copy(ocrStatus = OcrStatus.FAILED.name))
                throw t
            }
        }
    }

    suspend fun updateOcrCorrection(docId: String, correctedText: String, pageIndex: Int? = null) = withContext(dispatchers.io) {
        val entity = docDao.getById(docId) ?: return@withContext
        if (pageIndex != null) {
            val pages = pageDao.getPagesOnce(docId)
            val target = pages.firstOrNull { it.pageIndex == pageIndex }
            if (target != null) {
                pageDao.upsert(target.copy(ocrText = correctedText))
                val merged = pages.map { if (it.pageIndex == pageIndex) correctedText else it.ocrText }.joinToString("\n\n").trim()
                val fields = DocumentClassifier.classifyAndExtract(merged)
                docDao.updateOcrResult(docId, merged, OcrStatus.DONE.name, entity.ocrConfidence, fields.category.name, json.encodeToString(fields), System.currentTimeMillis())
                return@withContext
            }
        }
        val fields = DocumentClassifier.classifyAndExtract(correctedText)
        docDao.updateOcrResult(docId, correctedText, OcrStatus.DONE.name, entity.ocrConfidence, fields.category.name, json.encodeToString(fields), System.currentTimeMillis())
    }

    suspend fun searchDocuments(query: String, filters: SearchFilters): List<DocumentItem> = withContext(dispatchers.io) {
        val baseList = if (query.isNotBlank()) {
            val ftsQuery = buildFtsQuery(query)
            if (ftsQuery.isNotBlank()) {
                runCatching { docDao.searchFts(ftsQuery) }.getOrElse {
                    docDao.getNonVaultOnce().filter {
                        it.title.contains(query, true) || it.ocrText.contains(query, true)
                    }
                }
            } else {
                docDao.getNonVaultOnce()
            }
        } else {
            docDao.getNonVaultOnce()
        }

        val tagDocIds = filters.tagIdFilter?.let { tagId ->
            orgDao.getTagRefsOnce().filter { it.tagId == tagId }.map { it.documentId }.toSet()
        }

        val filtered = baseList.asSequence()
            .filter { !it.isTrashed && !it.isInVault }
            .filter { filters.formatFilter == null || it.format == filters.formatFilter }
            .filter { filters.docTypeFilter == null || it.docType == filters.docTypeFilter }
            .filter { filters.folderIdFilter == null || it.folderId == filters.folderIdFilter }
            .filter { tagDocIds == null || it.id in tagDocIds }
            .filter { !filters.favoritesOnly || it.isFavorite }
            .filter { !filters.ocrDoneOnly || it.ocrStatus == OcrStatus.DONE.name }
            .filter { filters.minSizeBytes == null || it.sizeBytes >= filters.minSizeBytes }
            .filter { filters.fromEpochMillis == null || it.createdAt >= filters.fromEpochMillis }
            .filter { filters.toEpochMillis == null || it.createdAt <= filters.toEpochMillis }
            .map { it.toDomain() }
            .toList()

        when (filters.sortOrder) {
            SortOrder.MODIFIED_DESC -> filtered.sortedByDescending { it.modifiedAt }
            SortOrder.CREATED_DESC -> filtered.sortedByDescending { it.createdAt }
            SortOrder.NAME_ASC -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            SortOrder.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
            SortOrder.TYPE_ASC -> filtered.sortedBy { it.format.displayName }
        }
    }

    fun evaluateSmartFolder(rule: SmartFolderRule, allDocs: List<DocumentItem>, tagNamesByDoc: Map<String, Set<String>>): List<DocumentItem> {
        val now = System.currentTimeMillis()
        return allDocs.filter { doc ->
            (rule.docTypes.isEmpty() || doc.category.name in rule.docTypes) &&
                (rule.formats.isEmpty() || doc.format.name in rule.formats) &&
                (!rule.favoritesOnly || doc.isFavorite) &&
                (!rule.hasOcrOnly || doc.ocrStatus == OcrStatus.DONE) &&
                (rule.minSizeBytes == null || doc.sizeBytes >= rule.minSizeBytes) &&
                (rule.maxAgeDays == null || now - doc.createdAt <= rule.maxAgeDays * 86_400_000L) &&
                (rule.requiredTagNames.isEmpty() || rule.requiredTagNames.all { req ->
                    tagNamesByDoc[doc.id]?.any { it.equals(req, ignoreCase = true) } == true
                })
        }
    }

    // --- Document & Organizer Mutations ---
    suspend fun updateMetadata(
        docId: String,
        newTitle: String? = null,
        folderId: String? = null,
        clearFolder: Boolean = false,
        notes: String? = null,
        category: DocumentCategory? = null,
    ) = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: return@withContext
        val updated = e.copy(
            title = newTitle?.let { FormatUtils.sanitizeFilename(it, e.title) } ?: e.title,
            folderId = if (clearFolder) null else (folderId ?: e.folderId),
            notes = notes ?: e.notes,
            docType = category?.name ?: e.docType,
            modifiedAt = System.currentTimeMillis(),
        )
        docDao.upsert(updated)
    }

    suspend fun toggleFavorite(docId: String) = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: return@withContext
        docDao.upsert(e.copy(isFavorite = !e.isFavorite, modifiedAt = System.currentTimeMillis()))
    }

    suspend fun togglePinned(docId: String) = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: return@withContext
        docDao.upsert(e.copy(isPinned = !e.isPinned, modifiedAt = System.currentTimeMillis()))
    }

    suspend fun setArchived(docId: String, archived: Boolean) = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: return@withContext
        docDao.upsert(e.copy(isArchived = archived, modifiedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateDocument(docId: String): Result<DocumentItem> = withContext(dispatchers.io) {
        runCatching {
            val e = docDao.getById(docId) ?: throw AppError.OperationFailed("ERR_NOT_FOUND", "Document not found.")
            if (e.isInVault) throw AppError.VaultLocked("Unlock and remove from vault before duplicating outside.")
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val format = runCatching { DocumentFormat.valueOf(e.format) }.getOrDefault(DocumentFormat.PDF)
            val src = fileRepo.resolveDocumentFile(e.filePath)
            val dst = fileRepo.newDocumentFile(newId, format.extension)
            src.copyTo(dst, overwrite = true)

            val existingTitles = docDao.getAllTitlesOnce().map { it.lowercase(Locale.ROOT) }.toSet()
            val copyTitle = FormatUtils.resolveUniqueName("${e.title}_copy", existingTitles)

            val newThumb = e.thumbnailPath?.let { rel ->
                val tSrc = fileRepo.resolveDocumentFile(rel)
                if (tSrc.exists()) {
                    val tDst = fileRepo.newThumbnailFile(newId)
                    tSrc.copyTo(tDst, overwrite = true)
                    fileRepo.toRelativePath(tDst)
                } else null
            }

            val copyEntity = e.copy(
                id = newId,
                title = copyTitle,
                filePath = fileRepo.toRelativePath(dst),
                originalFilePath = e.originalFilePath?.let { op ->
                    val f = fileRepo.resolveDocumentFile(op)
                    if (f.exists()) {
                        val copyOrig = fileRepo.newOriginalFile(newId, format.extension)
                        f.copyTo(copyOrig, overwrite = true)
                        fileRepo.toRelativePath(copyOrig)
                    } else null
                },
                thumbnailPath = newThumb,
                createdAt = now,
                modifiedAt = now,
            )
            docDao.upsert(copyEntity)
            copyEntity.toDomain()
        }
    }

    suspend fun moveToTrash(docId: String) = withContext(dispatchers.io) {
        docDao.moveToTrash(docId, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(docId: String) = withContext(dispatchers.io) {
        docDao.restoreFromTrash(docId, System.currentTimeMillis())
    }

    suspend fun permanentlyDelete(docId: String) = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: return@withContext
        val pages = pageDao.getPagesOnce(docId)
        fileRepo.resolveDocumentFile(e.filePath).delete()
        e.originalFilePath?.let { fileRepo.resolveDocumentFile(it).delete() }
        e.thumbnailPath?.let { fileRepo.resolveDocumentFile(it).delete() }
        for (p in pages) {
            if (p.imagePath.isNotBlank()) fileRepo.resolveDocumentFile(p.imagePath).delete()
            p.originalImagePath?.let { fileRepo.resolveDocumentFile(it).delete() }
        }
        pdfRenderer.clearCacheForFile(fileRepo.resolveDocumentFile(e.filePath).absolutePath)
        docDao.deleteById(docId)
    }

    suspend fun purgeExpiredTrash(retentionDays: Int): Int = withContext(dispatchers.io) {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        val expired = docDao.getExpiredTrash(cutoff)
        expired.forEach { permanentlyDelete(it.id) }
        expired.size
    }

    // --- Folders, Collections, Tags, Smart Folders, Saved Searches ---
    suspend fun createFolder(name: String, parentId: String? = null, colorHex: Long = 0xFF3F51B5L): FolderEntity =
        withContext(dispatchers.io) {
            val f = FolderEntity(
                id = UUID.randomUUID().toString(),
                name = FormatUtils.sanitizeFilename(name, "Folder"),
                parentId = parentId,
                colorHex = colorHex,
                createdAt = System.currentTimeMillis(),
            )
            orgDao.upsertFolder(f)
            f
        }

    suspend fun deleteFolder(folderId: String) = withContext(dispatchers.io) {
        // Move contained docs back to Inbox cleanly rather than deleting files
        docDao.getAllOnce().filter { it.folderId == folderId }.forEach {
            docDao.upsert(it.copy(folderId = null))
        }
        orgDao.deleteFolder(folderId)
    }

    suspend fun createCollection(name: String, description: String = ""): CollectionEntity = withContext(dispatchers.io) {
        val c = CollectionEntity(UUID.randomUUID().toString(), name.trim().ifBlank { "Collection" }, description, System.currentTimeMillis())
        orgDao.upsertCollection(c)
        c
    }

    suspend fun addDocToCollection(docId: String, colId: String) = withContext(dispatchers.io) {
        orgDao.addDocToCollection(DocumentCollectionCrossRef(docId, colId))
    }

    suspend fun removeDocFromCollection(docId: String, colId: String) = withContext(dispatchers.io) {
        orgDao.removeDocFromCollection(docId, colId)
    }

    suspend fun createTagAndAttach(docId: String?, tagName: String, colorHex: Long = 0xFF475569L): TagEntity =
        withContext(dispatchers.io) {
            val clean = tagName.trim().take(32)
            val existing = orgDao.getTagsOnce().firstOrNull { it.name.equals(clean, ignoreCase = true) }
            val tag = existing ?: TagEntity(UUID.randomUUID().toString(), clean.ifBlank { "Tag" }, colorHex).also {
                orgDao.upsertTag(it)
            }
            if (docId != null) orgDao.addTagToDoc(DocumentTagCrossRef(docId, tag.id))
            tag
        }

    suspend fun detachTagFromDoc(docId: String, tagId: String) = withContext(dispatchers.io) {
        orgDao.removeTagFromDoc(docId, tagId)
    }

    suspend fun createSmartFolder(name: String, rule: SmartFolderRule) = withContext(dispatchers.io) {
        orgDao.upsertSmartFolder(
            SmartFolderEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { "Smart View" },
                ruleJson = json.encodeToString(rule),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteSmartFolder(id: String) = withContext(dispatchers.io) { orgDao.deleteSmartFolder(id) }

    suspend fun saveSearch(name: String, query: String, filters: SearchFilters) = withContext(dispatchers.io) {
        orgDao.upsertSavedSearch(
            SavedSearchEntity(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { query.ifBlank { "Saved Filter" } },
                query = query,
                filtersJson = json.encodeToString(filters),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteSavedSearch(id: String) = withContext(dispatchers.io) { orgDao.deleteSavedSearch(id) }

    // --- Annotations & Signatures ---
    suspend fun saveAnnotation(annotation: AnnotationEntity) = withContext(dispatchers.io) {
        extrasDao.upsertAnnotation(annotation)
    }

    suspend fun deleteAnnotation(id: String) = withContext(dispatchers.io) {
        extrasDao.deleteAnnotation(id)
    }

    suspend fun getAnnotationsOnce(docId: String): List<AnnotationEntity> = withContext(dispatchers.io) {
        extrasDao.getAnnotationsOnce(docId)
    }

    suspend fun saveSignature(label: String, bitmap: Bitmap, isInitials: Boolean): SignatureEntity =
        withContext(dispatchers.io) {
            val id = UUID.randomUUID().toString()
            val file = fileRepo.newSignatureFile(id)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val entity = SignatureEntity(
                id = id,
                label = label.ifBlank { if (isInitials) "Initials" else "Signature" },
                imagePath = fileRepo.toRelativePath(file),
                isInitials = isInitials,
                createdAt = System.currentTimeMillis(),
            )
            extrasDao.upsertSignature(entity)
            entity
        }

    suspend fun deleteSignature(sig: SignatureEntity) = withContext(dispatchers.io) {
        fileRepo.resolveDocumentFile(sig.imagePath).delete()
        extrasDao.deleteSignature(sig.id)
    }

    suspend fun updateReadingPage(docId: String, pageIndex: Int) = withContext(dispatchers.io) {
        docDao.updateReadingPage(docId, pageIndex)
    }

    // --- Protected Vault Operations ---
    suspend fun moveDocumentToVault(docId: String): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val settings = vaultCrypto.statusFlow.first()
            val dek = vaultSession.getDekOrNull(settings.autoLockSeconds)
                ?: throw AppError.VaultLocked("Unlock the vault before moving sensitive files into it.")
            val entity = docDao.getById(docId) ?: throw AppError.OperationFailed("ERR_NOT_FOUND", "Document missing.")
            if (entity.isInVault) return@runCatching

            val plainFile = fileRepo.resolveDocumentFile(entity.filePath)
            val vaultFile = fileRepo.newVaultFile(docId)
            vaultCrypto.encryptFile(dek, plainFile, vaultFile)
            if (!vaultCrypto.isEncryptedVaultFile(vaultFile)) {
                throw AppError.OperationFailed("ERR_VAULT_ENCRYPT", "Vault encryption header verification failed.")
            }

            // Securely remove plaintext copies outside the vault after verified encryption
            plainFile.delete()
            entity.originalFilePath?.let { fileRepo.resolveDocumentFile(it).delete() }
            entity.thumbnailPath?.let { fileRepo.resolveDocumentFile(it).delete() }
            pdfRenderer.clearCacheForFile(plainFile.absolutePath)

            docDao.upsert(
                entity.copy(
                    filePath = fileRepo.toRelativePath(vaultFile),
                    originalFilePath = null,
                    thumbnailPath = null,
                    isInVault = true,
                    modifiedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun removeDocumentFromVault(docId: String): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val status = vaultCrypto.statusFlow.first()
            val dek = vaultSession.getDekOrNull(status.autoLockSeconds)
                ?: throw AppError.VaultLocked("Unlock the vault first.")
            val entity = docDao.getById(docId) ?: throw AppError.OperationFailed("ERR_NOT_FOUND", "Document missing.")
            if (!entity.isInVault) return@runCatching

            val format = runCatching { DocumentFormat.valueOf(entity.format) }.getOrDefault(DocumentFormat.PDF)
            val vaultFile = fileRepo.resolveDocumentFile(entity.filePath)
            val destFile = fileRepo.newDocumentFile(docId, format.extension)
            vaultCrypto.decryptFile(dek, vaultFile, destFile)

            val origFile = fileRepo.newOriginalFile(docId, format.extension)
            destFile.copyTo(origFile, overwrite = true)

            var thumbRel: String? = null
            if (format == DocumentFormat.PDF) {
                pdfRenderer.renderPage(destFile, 0, 380, cacheable = false).getOrNull()?.let { bmp ->
                    val tf = fileRepo.newThumbnailFile(docId)
                    ImageToolkit.generateThumbnail(bmp, tf)
                    bmp.recycle()
                    thumbRel = fileRepo.toRelativePath(tf)
                }
            }
            vaultFile.delete()
            docDao.upsert(
                entity.copy(
                    filePath = fileRepo.toRelativePath(destFile),
                    originalFilePath = fileRepo.toRelativePath(origFile),
                    thumbnailPath = thumbRel,
                    isInVault = false,
                    modifiedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun prepareReadableFile(entity: DocumentEntity): File = withContext(dispatchers.io) {
        val stored = fileRepo.resolveDocumentFile(entity.filePath)
        if (!entity.isInVault) return@withContext stored
        val status = vaultCrypto.statusFlow.first()
        val dek = vaultSession.getDekOrNull(status.autoLockSeconds)
            ?: throw AppError.VaultLocked()
        val format = runCatching { DocumentFormat.valueOf(entity.format) }.getOrDefault(DocumentFormat.PDF)
        val tempOut = File(tempCleanup.vaultPreviewDir, "${entity.id}.${format.extension}")
        tempCleanup.vaultPreviewDir.mkdirs()
        vaultCrypto.decryptFile(dek, stored, tempOut)
        tempOut
    }

    suspend fun prepareReadableFile(docId: String): File = withContext(dispatchers.io) {
        val e = docDao.getById(docId) ?: throw AppError.OperationFailed("ERR_NOT_FOUND", "Document not found.")
        prepareReadableFile(e)
    }

    // --- Duplicate Detection ---
    suspend fun detectDuplicates(): List<DuplicateGroup> = withContext(dispatchers.default) {
        val docs = docDao.getNonVaultOnce().map { it.toDomain() }
        val groups = mutableListOf<DuplicateGroup>()
        val usedIds = mutableSetOf<String>()

        // Exact SHA-256 duplicates
        docs.filter { it.sha256.isNotBlank() }
            .groupBy { it.sha256 }
            .values
            .filter { it.size > 1 }
            .forEach { grp ->
                groups += DuplicateGroup("Exact file match (SHA-256)", grp)
                usedIds += grp.map { it.id }
            }

        // Visual perceptual similarity (Hamming distance <= 5)
        val remainingWithHash = docs.filter { it.id !in usedIds && it.perceptualHash != null }
        val visited = mutableSetOf<String>()
        for (i in remainingWithHash.indices) {
            val anchor = remainingWithHash[i]
            if (anchor.id in visited) continue
            val similar = mutableListOf(anchor)
            for (j in i + 1 until remainingWithHash.size) {
                val other = remainingWithHash[j]
                if (other.id !in visited &&
                    PerceptualHasher.hammingDistance(anchor.perceptualHash!!, other.perceptualHash!!) <= 5
                ) {
                    similar += other
                }
            }
            if (similar.size > 1) {
                visited += similar.map { it.id }
                groups += DuplicateGroup("Visually similar pages", similar)
            }
        }
        groups
    }

    // --- Create New Derived Document (preserves source!) ---
    suspend fun registerDerivedDocument(
        sourceFile: File,
        title: String,
        format: DocumentFormat,
        folderId: String? = null,
        notes: String = "",
    ): Result<DocumentItem> = withContext(dispatchers.io) {
        runCatching {
            val docId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val existingTitles = docDao.getAllTitlesOnce().map { it.lowercase(Locale.ROOT) }.toSet()
            val uniqueTitle = FormatUtils.resolveUniqueName(title, existingTitles)
            val dest = fileRepo.newDocumentFile(docId, format.extension)
            sourceFile.copyTo(dest, overwrite = true)
            val orig = fileRepo.newOriginalFile(docId, format.extension)
            dest.copyTo(orig, overwrite = true)

            var pageCount = 1
            var thumbRel: String? = null
            var isEncrypted = false
            var initialText = ""
            if (format == DocumentFormat.PDF) {
                val meta = pdfEngine.inspectMetadata(dest).getOrNull()
                if (meta != null) {
                    pageCount = meta.pageCount.coerceAtLeast(1)
                    isEncrypted = meta.isEncrypted
                } else {
                    isEncrypted = true
                }
                if (!isEncrypted) {
                    pdfRenderer.renderPage(dest, 0, 380, cacheable = false).getOrNull()?.let { bmp ->
                        val tf = fileRepo.newThumbnailFile(docId)
                        ImageToolkit.generateThumbnail(bmp, tf)
                        bmp.recycle()
                        thumbRel = fileRepo.toRelativePath(tf)
                    }
                    initialText = pdfEngine.extractAllTextByPage(dest).getOrDefault(emptyList()).joinToString("\n\n").trim()
                }
            } else if (format in setOf(DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP)) {
                val bmp = ImageToolkit.decodeSafely(dest, 1000, format)
                val tf = fileRepo.newThumbnailFile(docId)
                ImageToolkit.generateThumbnail(bmp, tf)
                bmp.recycle()
                thumbRel = fileRepo.toRelativePath(tf)
            }

            val entity = DocumentEntity(
                id = docId,
                title = uniqueTitle,
                originalFilename = "${uniqueTitle}.${format.extension}",
                format = format.name,
                mimeType = format.mimeType,
                filePath = fileRepo.toRelativePath(dest),
                originalFilePath = fileRepo.toRelativePath(orig),
                thumbnailPath = thumbRel,
                folderId = folderId,
                pageCount = pageCount,
                sizeBytes = dest.length(),
                sha256 = FormatUtils.sha256Hex(dest),
                ocrText = initialText,
                ocrStatus = if (initialText.isNotBlank()) OcrStatus.DONE.name else OcrStatus.NONE.name,
                notes = notes,
                isPasswordProtected = isEncrypted,
                createdAt = now,
                modifiedAt = now,
            )
            docDao.upsert(entity)
            entity.toDomain()
        }
    }

    // --- Reminders ---
    suspend fun scheduleReminder(
        docId: String,
        title: String,
        triggerAtMillis: Long,
        type: String = "EXPIRY",
    ): ReminderEntity = withContext(dispatchers.io) {
        val id = UUID.randomUUID().toString()
        val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(5_000L)
        val input = Data.Builder()
            .putString(ExpiryReminderWorker.KEY_REMINDER_ID, id)
            .putString(ExpiryReminderWorker.KEY_DOC_ID, docId)
            .putString(ExpiryReminderWorker.KEY_TITLE, title)
            .putString(ExpiryReminderWorker.KEY_TYPE, type)
            .build()
        val req = OneTimeWorkRequestBuilder<ExpiryReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(input)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("reminder_$id", ExistingWorkPolicy.REPLACE, req)
        val entity = ReminderEntity(
            id = id,
            documentId = docId,
            title = title,
            triggerAtMillis = triggerAtMillis,
            type = type,
            isEnabled = true,
            workRequestId = req.id.toString(),
        )
        extrasDao.upsertReminder(entity)
        entity
    }

    suspend fun cancelReminder(reminder: ReminderEntity) = withContext(dispatchers.io) {
        WorkManager.getInstance(context).cancelUniqueWork("reminder_${reminder.id}")
        extrasDao.deleteReminder(reminder.id)
    }

    // --- Backup & Restore ---
    suspend fun exportVerifiedBackup(destUri: Uri, passphrase: String?): Result<BackupVerificationResult> =
        withContext(dispatchers.io) {
            runCatching {
                val docs = docDao.getAllOnce().filter { !it.isTrashed && !it.isInVault }
                val folders = orgDao.getFoldersOnce()
                val tags = orgDao.getTagsOnce()
                val cols = orgDao.getCollectionsOnce()
                val tagRefs = orgDao.getTagRefsOnce().groupBy { it.documentId }
                val colRefs = orgDao.getCollectionRefsOnce().groupBy { it.documentId }

                val filesById = mutableMapOf<String, File>()
                val docRecords = docs.map { d ->
                    val file = fileRepo.resolveDocumentFile(d.filePath)
                    filesById[d.id] = file
                    val ext = file.extension.ifBlank { "bin" }
                    BackupDocumentRecord(
                        id = d.id,
                        title = d.title,
                        originalFilename = d.originalFilename,
                        format = d.format,
                        mimeType = d.mimeType,
                        folderId = d.folderId,
                        docType = d.docType,
                        ocrText = d.ocrText,
                        notes = d.notes,
                        isFavorite = d.isFavorite,
                        isArchived = d.isArchived,
                        isInVault = false,
                        createdAt = d.createdAt,
                        modifiedAt = d.modifiedAt,
                        archiveEntryPath = "files/${d.id}.$ext",
                        sha256 = FormatUtils.sha256Hex(file),
                        sizeBytes = file.length(),
                        tagIds = tagRefs[d.id]?.map { it.tagId }.orEmpty(),
                        collectionIds = colRefs[d.id]?.map { it.collectionId }.orEmpty(),
                    )
                }

                val manifest = BackupManifest(
                    createdAt = System.currentTimeMillis(),
                    encrypted = !passphrase.isNullOrBlank(),
                    folders = folders.map { BackupFolderRecord(it.id, it.name, it.parentId, it.colorHex, it.isPinned, it.createdAt) },
                    tags = tags.map { BackupTagRecord(it.id, it.name, it.colorHex) },
                    collections = cols.map { BackupCollectionRecord(it.id, it.name, it.description, it.createdAt) },
                    documents = docRecords,
                )
                backupManager.exportAndVerifyBackup(
                    destUri = destUri,
                    manifest = manifest,
                    sourceFilesByDocId = filesById,
                    passphrase = passphrase,
                    tempDir = tempCleanup.processingTempDir,
                ).getOrThrow()
            }
        }

    suspend fun previewRestoreBackup(uri: Uri, passphrase: String?): Result<RestorePreview> = withContext(dispatchers.io) {
        val existingTitles = docDao.getAllTitlesOnce().toSet()
        backupManager.previewBackup(uri, passphrase, existingTitles, tempCleanup.processingTempDir)
    }

    suspend fun restoreFromBackup(
        uri: Uri,
        passphrase: String?,
        conflictPolicy: RestoreConflictPolicy,
    ): Result<Int> = withContext(dispatchers.io) {
        runCatching {
            val (manifest, zipFile, _) = backupManager.openBackupZip(uri, passphrase, tempCleanup.processingTempDir)
            try {
                for (f in manifest.folders) {
                    orgDao.upsertFolder(FolderEntity(f.id, f.name, f.parentId, f.colorHex, f.isPinned, f.createdAt))
                }
                for (t in manifest.tags) {
                    orgDao.upsertTag(TagEntity(t.id, t.name, t.colorHex))
                }
                for (c in manifest.collections) {
                    orgDao.upsertCollection(CollectionEntity(c.id, c.name, c.description, c.createdAt))
                }

                val existingDocs = docDao.getAllOnce()
                val existingByTitle = existingDocs.associateBy { it.title.lowercase(Locale.ROOT) }
                var restoredCount = 0

                ZipFile(zipFile).use { zf ->
                    for (rec in manifest.documents) {
                        val entry = zf.getEntry(rec.archiveEntryPath) ?: continue
                        val conflict = existingByTitle[rec.title.lowercase(Locale.ROOT)]
                        if (conflict != null && conflictPolicy == RestoreConflictPolicy.SKIP) continue

                        val targetId = if (conflict != null && conflictPolicy == RestoreConflictPolicy.REPLACE) conflict.id else UUID.randomUUID().toString()
                        val targetTitle = if (conflict != null && conflictPolicy == RestoreConflictPolicy.RENAME) {
                            FormatUtils.resolveUniqueName(rec.title, docDao.getAllTitlesOnce().map { it.lowercase() }.toSet())
                        } else {
                            rec.title
                        }
                        val format = runCatching { DocumentFormat.valueOf(rec.format) }.getOrDefault(DocumentFormat.PDF)
                        val destFile = fileRepo.newDocumentFile(targetId, format.extension)
                        zf.getInputStream(entry).use { input ->
                            fileRepo.copyInputToFile(input, destFile)
                        }
                        if (FormatUtils.sha256Hex(destFile) != rec.sha256) {
                            destFile.delete()
                            throw AppError.BackupVerificationFailed("Restored file checksum mismatch for ${rec.title}.")
                        }
                        val docEntity = DocumentEntity(
                            id = targetId,
                            title = targetTitle,
                            originalFilename = rec.originalFilename,
                            format = format.name,
                            mimeType = rec.mimeType,
                            filePath = fileRepo.toRelativePath(destFile),
                            originalFilePath = fileRepo.toRelativePath(destFile),
                            folderId = rec.folderId,
                            sizeBytes = destFile.length(),
                            sha256 = rec.sha256,
                            docType = rec.docType,
                            ocrText = rec.ocrText,
                            ocrStatus = if (rec.ocrText.isNotBlank()) OcrStatus.DONE.name else OcrStatus.NONE.name,
                            notes = rec.notes,
                            isFavorite = rec.isFavorite,
                            isArchived = rec.isArchived,
                            createdAt = rec.createdAt,
                            modifiedAt = rec.modifiedAt,
                        )
                        docDao.upsert(docEntity)
                        rec.tagIds.forEach { tid -> orgDao.addTagToDoc(DocumentTagCrossRef(targetId, tid)) }
                        rec.collectionIds.forEach { cid -> orgDao.addDocToCollection(DocumentCollectionCrossRef(targetId, cid)) }
                        restoredCount++
                    }
                }
                restoredCount
            } finally {
                zipFile.delete()
            }
        }
    }

    suspend fun deleteAllAppManagedData() = withContext(dispatchers.io) {
        WorkManager.getInstance(context).cancelAllWork()
        vaultSession.lock()
        vaultCrypto.resetVaultKeysCompletely()
        docDao.deleteAll()
        orgDao.deleteAllFolders()
        orgDao.deleteAllCollections()
        orgDao.deleteAllTags()
        extrasDao.clearDrafts()
        fileRepo.deleteAllAppManagedData()
        pdfRenderer.clearAll()
        settingsRepo.clearAllPreferences()
    }

    fun enqueueBackgroundOcr(docId: String? = null) {
        val data = Data.Builder()
            .apply { if (docId != null) putString(OcrBackgroundWorker.KEY_DOC_ID, docId) }
            .build()
        val req = OneTimeWorkRequestBuilder<OcrBackgroundWorker>()
            .setConstraints(Constraints.NONE)
            .setInputData(data)
            .build()
        val workName = if (docId != null) "ocr_doc_$docId" else "ocr_batch_index"
        WorkManager.getInstance(context).enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, req)
    }

    private fun buildFtsQuery(raw: String): String {
        val tokens = raw.trim()
            .replace(Regex("[^\\p{L}\\p{N}\\s_-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        return tokens.joinToString(" ") { "$it*" }
    }

    private fun DocumentEntity.toDomain(): DocumentItem {
        val fmt = runCatching { DocumentFormat.valueOf(format) }.getOrDefault(DocumentFormat.UNKNOWN)
        val cat = runCatching { DocumentCategory.valueOf(docType) }.getOrDefault(DocumentCategory.GENERAL)
        val status = runCatching { OcrStatus.valueOf(ocrStatus) }.getOrDefault(OcrStatus.NONE)
        val fields = runCatching { json.decodeFromString(ExtractedDocFields.serializer(), extractedFieldsJson) }
            .getOrDefault(ExtractedDocFields(category = cat))
        return DocumentItem(
            id = id,
            title = title,
            originalFilename = originalFilename,
            format = fmt,
            mimeType = mimeType,
            filePath = filePath,
            originalFilePath = originalFilePath,
            thumbnailPath = thumbnailPath,
            folderId = folderId,
            pageCount = pageCount,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            perceptualHash = perceptualHash,
            category = cat,
            ocrText = ocrText,
            ocrStatus = status,
            ocrLanguage = ocrLanguage,
            ocrConfidence = ocrConfidence,
            extractedFields = fields,
            notes = notes,
            isFavorite = isFavorite,
            isPinned = isPinned,
            isArchived = isArchived,
            isTrashed = isTrashed,
            trashedAt = trashedAt,
            isInVault = isInVault,
            isPasswordProtected = isPasswordProtected,
            readingPageIndex = readingPageIndex,
            createdAt = createdAt,
            modifiedAt = modifiedAt,
        )
    }

    private fun ScanDraftEntity.toDomain(): ScanDraft {
        val pages = runCatching { json.decodeFromString<List<ScanDraftPage>>(pagesJson) }.getOrDefault(emptyList())
        val preset = runCatching { CapturePreset.valueOf(presetName) }.getOrDefault(CapturePreset.DOCUMENT)
        val pSize = runCatching { PdfPageSize.valueOf(pageSize) }.getOrDefault(PdfPageSize.A4)
        return ScanDraft(id, preset, pages, pSize, updatedAt)
    }
}
