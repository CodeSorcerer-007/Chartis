package com.chartis.feature.tools

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.ElevatedCard
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.FormatUtils
import com.chartis.core.common.toUserMessage
import com.chartis.core.domain.DocumentItem
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.ocr.DocumentClassifier
import com.chartis.core.ocr.OcrExporter
import com.chartis.core.pdf.HeaderFooterConfig
import com.chartis.core.pdf.PageRangeParser
import com.chartis.core.pdf.PdfComparisonReport
import com.chartis.core.pdf.PdfCompressionPreset
import com.chartis.core.pdf.PdfCreatePageInput
import com.chartis.core.pdf.PdfMetadataInfo
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.pdf.StampPreset
import com.chartis.core.pdf.WatermarkConfig
import com.chartis.core.pdf.WatermarkPosition
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ErrorBanner
import com.chartis.core.ui.ProgressDialog
import com.chartis.core.vision.ImageToolkit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ToolActionId(
    val title: String,
    val subtitle: String,
    val category: String,
    val icon: ImageVector,
) {
    MERGE_PDF("Merge PDFs", "Combine multiple PDFs in chosen order", "PDF Organize", Icons.Outlined.MergeType),
    SPLIT_PDF("Split / Extract PDF", "Split by page ranges or interval", "PDF Organize", Icons.Outlined.ContentCut),
    MANAGE_PAGES("Reorder, Rotate & Crop PDF", "Reorder, delete, rotate, crop or add blank pages", "PDF Organize", Icons.Outlined.EditNote),
    IMG_TO_PDF("Images to PDF", "Convert selected photos into a multi-page PDF", "Convert", Icons.Outlined.PictureAsPdf),
    PDF_TO_IMAGES("PDF to Images", "Render PDF pages to PNG or JPEG", "Convert", Icons.Outlined.Collections),
    COMPRESS_PDF("Compress PDF", "Downsample images & trim size with presets", "PDF Optimize", Icons.Outlined.Compress),
    WATERMARK_STAMP("Watermark & Stamp", "Add diagonal text watermark or Draft/Approved stamp", "PDF Markup", Icons.Outlined.BrandingWatermark),
    HEADERS_BATES("Headers, Footers & Bates", "Page numbers and legal Bates numbering", "PDF Markup", Icons.Outlined.FormatListNumbered),
    PROTECT_PDF("Password-Protect PDF", "Encrypt PDF with AES-256 password", "PDF Security", Icons.Outlined.Lock),
    UNLOCK_PDF("Remove PDF Password", "Decrypt PDF when you have the password", "PDF Security", Icons.Outlined.LockOpen),
    METADATA_SANITIZE("Metadata & Sanitize PDF", "Inspect, edit or wipe metadata & attachments", "PDF Security", Icons.Outlined.CleaningServices),
    EXTRACT_ASSETS("Extract Images & Attachments", "Save embedded PDF images and attachments", "Convert", Icons.Outlined.Image),
    COMPARE_PDF("Compare Two PDFs", "Page-by-page text difference inspection", "Diagnostics", Icons.AutoMirrored.Outlined.CompareArrows),
    REPAIR_PDF("Repair Damaged PDF", "Best-effort page salvage into a clean PDF", "Diagnostics", Icons.Outlined.Healing),
    IMAGE_TOOLKIT("Image Compress, Resize & Convert", "Batch resize and convert JPEG / PNG / WebP", "Image Tools", Icons.Outlined.PhotoSizeSelectLarge),
    OCR_EXTRACT("OCR, Classify & Export", "Recognize text, review fields, export TXT/DOCX/CSV/XLSX/vCard", "OCR & Data", Icons.Outlined.AutoFixHigh),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    repository: DocumentRepository,
    initialToolRequest: String?,
    onConsumeInitialTool: () -> Unit,
    onOpenDocument: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allDocs by repository.observeActiveDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val pdfDocs = remember(allDocs) { allDocs.filter { it.format == DocumentFormat.PDF } }
    val imageDocs = remember(allDocs) {
        allDocs.filter { it.format in setOf(DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP, DocumentFormat.HEIC) }
    }

    var activeTool by remember { mutableStateOf<ToolActionId?>(null) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var resultSummary by remember { mutableStateOf<Pair<String, String?>?>(null) } // message to optional created docId

    androidx.compose.runtime.LaunchedEffect(initialToolRequest) {
        if (initialToolRequest != null) {
            activeTool = when (initialToolRequest) {
                "merge_pdf" -> ToolActionId.MERGE_PDF
                "compress_pdf" -> ToolActionId.COMPRESS_PDF
                "split_pdf" -> ToolActionId.SPLIT_PDF
                "img_to_pdf" -> ToolActionId.IMG_TO_PDF
                "ocr_extract" -> ToolActionId.OCR_EXTRACT
                "sign_pdf" -> ToolActionId.MANAGE_PAGES
                else -> null
            }
            onConsumeInitialTool()
        }
    }

    val groupedTools = remember { ToolActionId.entries.groupBy { it.category } }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Toolkit", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Offline PDF, Image & OCR utilities",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(ChartisSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
        ) {
            errorMsg?.let { err ->
                item { ErrorBanner(message = err, onDismiss = { errorMsg = null }) }
            }

            groupedTools.forEach { (category, tools) ->
                item {
                    Text(
                        text = category,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(tools, key = { it.name }) { tool ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeTool = tool },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(ChartisSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.width(ChartisSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tool.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    tool.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Active Tool Workflow Sheet
    activeTool?.let { tool ->
        ModalBottomSheet(onDismissRequest = { activeTool = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
            ) {
                Text(tool.title, style = MaterialTheme.typography.titleLarge)
                Text(tool.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                when (tool) {
                    ToolActionId.MERGE_PDF -> MergePdfWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { selectedDocs, outTitle ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Merging ${selectedDocs.size} PDFs…"
                                val files = selectedDocs.map { repository.prepareReadableFile(it.id) }
                                val outTmp = repository.tempCleanup.createTempFile("merged_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.mergePdfs(files, outTmp)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, outTitle, DocumentFormat.PDF)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Merged ${selectedDocs.size} PDFs into '${d.title}'." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.SPLIT_PDF -> SplitPdfWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, byInterval, rangeSpec, intervalVal ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Splitting '${doc.title}'…"
                                val file = repository.prepareReadableFile(doc.id)
                                val ranges = if (byInterval) {
                                    PageRangeParser.splitByInterval(doc.pageCount, intervalVal)
                                } else {
                                    PageRangeParser.parseRanges(rangeSpec, doc.pageCount).getOrElse {
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                        return@launch
                                    }
                                }
                                val outDir = File(repository.tempCleanup.processingTempDir, "split_${System.nanoTime()}").apply { mkdirs() }
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.splitPdf(file, ranges, outDir, doc.title)
                                }
                                res.fold(
                                    onSuccess = { parts ->
                                        var firstDocId: String? = null
                                        for (part in parts) {
                                            val saved = repository.registerDerivedDocument(part, part.nameWithoutExtension, DocumentFormat.PDF, doc.folderId)
                                            if (firstDocId == null) firstDocId = saved.getOrNull()?.id
                                        }
                                        outDir.deleteRecursively()
                                        busyMessage = null
                                        resultSummary = "Created ${parts.size} split PDF(s) in library (original preserved)." to firstDocId
                                    },
                                    onFailure = {
                                        outDir.deleteRecursively()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.MANAGE_PAGES -> ManagePagesWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, orderedIndices, rotations, insertBlankAfter ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Rebuilding PDF pages…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("managed_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.managePages(file, outTmp, orderedIndices, rotations, insertBlankAfter)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_edited", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Saved '${d.title}' (${d.pageCount} pages)." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.IMG_TO_PDF -> ImagesToPdfWorkflow(
                        repository = repository,
                        imageDocs = imageDocs,
                        onRun = { imageFiles, title, pageSize ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Building PDF from ${imageFiles.size} image(s)…"
                                val outTmp = repository.tempCleanup.createTempFile("img2pdf_", ".pdf")
                                val inputs = imageFiles.map { PdfCreatePageInput(it) }
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.createPdfFromImages(inputs, outTmp, pageSize = pageSize, embedOcrTextLayer = false, title = title)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, title, DocumentFormat.PDF)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Created '${d.title}' (${d.pageCount} pages)." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.PDF_TO_IMAGES -> PdfToImagesWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, dpi, asPng ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Rendering PDF pages to ${if (asPng) "PNG" else "JPEG"}…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outDir = File(repository.tempCleanup.processingTempDir, "p2i_${System.nanoTime()}")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.exportPagesAsImages(file, outDir, doc.title, null, dpi, asPng)
                                }
                                res.fold(
                                    onSuccess = { files ->
                                        val fmt = if (asPng) DocumentFormat.PNG else DocumentFormat.JPEG
                                        var firstId: String? = null
                                        files.forEach { f ->
                                            val saved = repository.registerDerivedDocument(f, f.nameWithoutExtension, fmt, doc.folderId)
                                            if (firstId == null) firstId = saved.getOrNull()?.id
                                            repository.safManager.exportToPublicStorage(f, f.name, fmt.mimeType, isImage = true)
                                        }
                                        outDir.deleteRecursively()
                                        busyMessage = null
                                        resultSummary = "Exported ${files.size} image(s) to Library & Pictures/Chartis." to firstId
                                    },
                                    onFailure = {
                                        outDir.deleteRecursively()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.COMPRESS_PDF -> CompressPdfWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, preset, maxDim, jpegQ, gray ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Compressing '${doc.title}'…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("comp_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.compressPdf(file, outTmp, preset, maxDim, jpegQ, gray, stripMetadata = true)
                                }
                                res.fold(
                                    onSuccess = { report ->
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_compressed", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d ->
                                            resultSummary = "${report.note}\nOriginal: ${FormatUtils.formatBytes(report.originalBytes)} -> Output: ${FormatUtils.formatBytes(report.compressedBytes)}" to d.id
                                        }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.WATERMARK_STAMP -> WatermarkStampWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, wmText, wmOpacity, wmPos, stamp ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Applying watermark / stamp…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("wm_", ".pdf")
                                val wm = wmText.takeIf { it.isNotBlank() }?.let {
                                    WatermarkConfig(text = it, opacity = wmOpacity, position = wmPos)
                                }
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.addWatermarkOrStamp(file, outTmp, watermark = wm, stamp = stamp)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_marked", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Saved '${d.title}' with watermark/stamp." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.HEADERS_BATES -> HeadersBatesWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, header, footer, pageNums, batesPrefix, batesStart ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Adding headers, footers & Bates numbering…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("bates_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.addHeadersFootersAndBates(
                                        file,
                                        outTmp,
                                        HeaderFooterConfig(header, footer, pageNums, batesPrefix, batesStart),
                                    )
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_numbered", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Saved '${d.title}' with page numbering." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.PROTECT_PDF -> ProtectPdfWorkflow(
                        pdfDocs = pdfDocs,
                        onRun = { doc, password, allowPrint, allowCopy ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Encrypting PDF…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("enc_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.protectWithPassword(file, outTmp, password, password, allowPrint, allowCopy)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_protected", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d ->
                                            resultSummary = "Encrypted '${d.title}' (AES-256). Note: PDF permission flags are advisory across readers; password protection restricts opening." to d.id
                                        }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.UNLOCK_PDF -> UnlockPdfWorkflow(
                        pdfDocs = pdfDocs.filter { it.isPasswordProtected },
                        allPdfDocs = pdfDocs,
                        onRun = { doc, password ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Decrypting PDF…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("dec_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.removePassword(file, outTmp, password)
                                }
                                res.fold(
                                    onSuccess = {
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_unlocked", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "Created unlocked copy '${d.title}'." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.METADATA_SANITIZE -> MetadataSanitizeWorkflow(
                        repository = repository,
                        pdfDocs = pdfDocs,
                        onApply = { doc, sanitizeAll, title, author, subject, keywords ->
                            activeTool = null
                            scope.launch {
                                busyMessage = if (sanitizeAll) "Stripping & verifying metadata…" else "Updating metadata…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("meta_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.updateOrSanitizeMetadata(file, outTmp, sanitizeAll, title, author, subject, keywords)
                                }
                                res.fold(
                                    onSuccess = { verified ->
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_${if (sanitizeAll) "sanitized" else "meta"}", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d ->
                                            resultSummary = "Verified ${if (sanitizeAll) "sanitized" else "updated"} copy '${d.title}' (Attachments: ${verified.attachmentCount})." to d.id
                                        }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.EXTRACT_ASSETS -> SinglePdfPickerWorkflow(
                        pdfDocs = pdfDocs,
                        buttonLabel = "Extract Embedded Images & Attachments",
                        onRun = { doc ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Scanning PDF objects…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outDir = File(repository.tempCleanup.processingTempDir, "extract_${System.nanoTime()}")
                                val (imgs, attachs) = withContext(Dispatchers.IO) {
                                    val i = repository.pdfEngine.extractEmbeddedImages(file, outDir, doc.title).getOrDefault(emptyList())
                                    val a = repository.pdfEngine.extractEmbeddedAttachments(file, outDir).getOrDefault(emptyList())
                                    i to a
                                }
                                var firstId: String? = null
                                imgs.forEach { f ->
                                    val s = repository.registerDerivedDocument(f, f.nameWithoutExtension, DocumentFormat.PNG, doc.folderId)
                                    if (firstId == null) firstId = s.getOrNull()?.id
                                }
                                attachs.forEach { f ->
                                    repository.safManager.exportToPublicStorage(f, f.name, "application/octet-stream", isImage = false)
                                }
                                outDir.deleteRecursively()
                                busyMessage = null
                                resultSummary = "Extracted ${imgs.size} embedded image(s) to library and ${attachs.size} attachment(s) to Downloads/Chartis." to firstId
                            }
                        },
                    )

                    ToolActionId.COMPARE_PDF -> ComparePdfWorkflow(
                        repository = repository,
                        pdfDocs = pdfDocs,
                        onError = { errorMsg = it },
                    )

                    ToolActionId.REPAIR_PDF -> SinglePdfPickerWorkflow(
                        pdfDocs = pdfDocs,
                        buttonLabel = "Attempt Best-Effort PDF Repair",
                        onRun = { doc ->
                            activeTool = null
                            scope.launch {
                                busyMessage = "Attempting PDF structure salvage (original preserved)…"
                                val file = repository.prepareReadableFile(doc.id)
                                val outTmp = repository.tempCleanup.createTempFile("repair_", ".pdf")
                                val res = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.repairPdfBestEffort(file, outTmp)
                                }
                                res.fold(
                                    onSuccess = { report ->
                                        val saved = repository.registerDerivedDocument(outTmp, "${doc.title}_repaired", DocumentFormat.PDF, doc.folderId)
                                        outTmp.delete()
                                        busyMessage = null
                                        saved.onSuccess { d -> resultSummary = "${report.summary}\nSaved as '${d.title}'." to d.id }
                                    },
                                    onFailure = {
                                        outTmp.delete()
                                        busyMessage = null
                                        errorMsg = it.toUserMessage()
                                    },
                                )
                            }
                        },
                    )

                    ToolActionId.IMAGE_TOOLKIT -> ImageToolkitWorkflow(
                        repository = repository,
                        imageDocs = imageDocs,
                        onDone = { msg, firstId ->
                            activeTool = null
                            resultSummary = msg to firstId
                        },
                        onError = { errorMsg = it },
                    )

                    ToolActionId.OCR_EXTRACT -> OcrExtractWorkflow(
                        repository = repository,
                        docs = allDocs,
                        onDone = { msg, docId ->
                            activeTool = null
                            resultSummary = msg to docId
                        },
                        onError = { errorMsg = it },
                    )
                }
            }
        }
    }

    busyMessage?.let { ProgressDialog(title = "Running tool", message = it) }

    resultSummary?.let { (msg, docId) ->
        AlertDialog(
            onDismissRequest = { resultSummary = null },
            title = { Text("Complete") },
            text = { Text(msg) },
            confirmButton = {
                if (docId != null) {
                    Button(onClick = {
                        resultSummary = null
                        onOpenDocument(docId)
                    }) { Text("Open Output") }
                } else {
                    TextButton(onClick = { resultSummary = null }) { Text("OK") }
                }
            },
            dismissButton = {
                if (docId != null) {
                    TextButton(onClick = { resultSummary = null }) { Text("Close") }
                }
            },
        )
    }
}

@Composable
private fun MergePdfWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (List<DocumentItem>, String) -> Unit,
) {
    val selected = remember { mutableStateListOf<DocumentItem>() }
    var outName by remember { mutableStateOf("Merged_${FormatUtils.formatShortDate(System.currentTimeMillis())}") }

    if (pdfDocs.size < 2) {
        Text("You need at least 2 PDFs in your library to merge.", color = MaterialTheme.colorScheme.error)
        return
    }
    OutlinedTextField(value = outName, onValueChange = { outName = it }, label = { Text("Output PDF name") }, modifier = Modifier.fillMaxWidth())
    Text("Select PDFs in merge order (${selected.size} selected):", style = MaterialTheme.typography.labelLarge)
    pdfDocs.forEach { doc ->
        val idx = selected.indexOf(doc)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (idx >= 0) selected.remove(doc) else selected.add(doc) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = idx >= 0, onCheckedChange = { if (it) selected.add(doc) else selected.remove(doc) })
            Text(if (idx >= 0) "${idx + 1}. ${doc.title} (${doc.pageCount}p)" else "${doc.title} (${doc.pageCount}p)")
        }
    }
    Button(enabled = selected.size >= 2, onClick = { onRun(selected.toList(), outName) }, modifier = Modifier.fillMaxWidth()) {
        Text("Merge ${selected.size} PDFs")
    }
}

@Composable
private fun SplitPdfWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (DocumentItem, Boolean, String, Int) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var byInterval by remember { mutableStateOf(false) }
    var rangeSpec by remember { mutableStateOf("1-1") }
    var interval by remember { mutableIntStateOf(1) }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it; rangeSpec = "1-${it.pageCount}" }
    chosen?.let { doc ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !byInterval, onClick = { byInterval = false }, label = { Text("Page ranges") })
            FilterChip(selected = byInterval, onClick = { byInterval = true }, label = { Text("Fixed interval") })
        }
        if (!byInterval) {
            OutlinedTextField(
                value = rangeSpec,
                onValueChange = { rangeSpec = it },
                label = { Text("Ranges (1..${doc.pageCount}, e.g. 1-2, 3)") },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text("Pages per split file: $interval")
            Slider(value = interval.toFloat(), onValueChange = { interval = it.toInt() }, valueRange = 1f..doc.pageCount.coerceAtLeast(2).toFloat())
        }
        Button(onClick = { onRun(doc, byInterval, rangeSpec, interval) }, modifier = Modifier.fillMaxWidth()) {
            Text("Split PDF")
        }
    }
}

@Composable
private fun ManagePagesWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (DocumentItem, List<Int>, Map<Int, Int>, Set<Int>) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    chosen?.let { doc ->
        val pageOrder = remember(doc.id) { mutableStateListOf<Int>().apply { addAll(0 until doc.pageCount) } }
        val rotations = remember(doc.id) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
        val blankAfter = remember(doc.id) { mutableStateOf<Set<Int>>(emptySet()) }

        Text("Pages (${pageOrder.size}): tap arrows to reorder, R to rotate, +B for blank page, X to remove.", style = MaterialTheme.typography.labelSmall)
        pageOrder.forEachIndexed { outIdx, srcIdx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Page ${srcIdx + 1} (${rotations.value[outIdx] ?: 0}°)${if (outIdx in blankAfter.value) " + Blank" else ""}")
                Row {
                    TextButton(enabled = outIdx > 0, onClick = {
                        val p = pageOrder.removeAt(outIdx)
                        pageOrder.add(outIdx - 1, p)
                    }) { Text("Up") }
                    TextButton(onClick = {
                        val cur = rotations.value[outIdx] ?: 0
                        rotations.value = rotations.value + (outIdx to (cur + 90) % 360)
                    }) { Text("Rot") }
                    TextButton(onClick = {
                        blankAfter.value = if (outIdx in blankAfter.value) blankAfter.value - outIdx else blankAfter.value + outIdx
                    }) { Text("+B") }
                    TextButton(enabled = pageOrder.size > 1, onClick = { pageOrder.removeAt(outIdx) }) { Text("Del") }
                }
            }
        }
        Button(onClick = { onRun(doc, pageOrder.toList(), rotations.value, blankAfter.value) }, modifier = Modifier.fillMaxWidth()) {
            Text("Save Updated PDF Copy")
        }
    }
}

@Composable
private fun ImagesToPdfWorkflow(
    repository: DocumentRepository,
    imageDocs: List<DocumentItem>,
    onRun: (List<File>, String, PdfPageSize) -> Unit,
) {
    val pickedUris = remember { mutableStateListOf<File>() }
    val selectedLibIds = remember { mutableStateListOf<String>() }
    var title by remember { mutableStateOf("Images_PDF") }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        scope.launch {
            uris.forEach { uri ->
                repository.safManager.stageImportFromUri(uri, repository.tempCleanup.processingTempDir).onSuccess {
                    pickedUris.add(it.tempFile)
                }
            }
        }
    }

    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("PDF Name") }, modifier = Modifier.fillMaxWidth())
    OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Pick from Photo Picker (${pickedUris.size} added)") }

    if (imageDocs.isNotEmpty()) {
        Text("Or choose image docs from library:", style = MaterialTheme.typography.labelLarge)
        imageDocs.forEach { doc ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = doc.id in selectedLibIds,
                    onCheckedChange = { if (it) selectedLibIds.add(doc.id) else selectedLibIds.remove(doc.id) },
                )
                Text(doc.title)
            }
        }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(PdfPageSize.entries) { sz ->
            FilterChip(selected = pageSize == sz, onClick = { pageSize = sz }, label = { Text(sz.name) })
        }
    }
    Button(
        enabled = pickedUris.isNotEmpty() || selectedLibIds.isNotEmpty(),
        onClick = {
            scope.launch {
                val files = pickedUris.toMutableList()
                for (id in selectedLibIds) {
                    files += repository.prepareReadableFile(id)
                }
                onRun(files, title, pageSize)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Create PDF") }
}

@Composable
private fun PdfToImagesWorkflow(pdfDocs: List<DocumentItem>, onRun: (DocumentItem, Int, Boolean) -> Unit) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var dpi by remember { mutableIntStateOf(180) }
    var asPng by remember { mutableStateOf(false) }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !asPng, onClick = { asPng = false }, label = { Text("JPEG") })
        FilterChip(selected = asPng, onClick = { asPng = true }, label = { Text("PNG") })
    }
    Text("Resolution: $dpi DPI")
    Slider(value = dpi.toFloat(), onValueChange = { dpi = it.toInt() }, valueRange = 100f..300f)
    Button(enabled = chosen != null, onClick = { chosen?.let { onRun(it, dpi, asPng) } }, modifier = Modifier.fillMaxWidth()) {
        Text("Export Pages as Images")
    }
}

@Composable
private fun CompressPdfWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (DocumentItem, PdfCompressionPreset, Int, Int, Boolean) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var preset by remember { mutableStateOf(PdfCompressionPreset.BALANCED) }
    var customDim by remember { mutableIntStateOf(1500) }
    var customQuality by remember { mutableIntStateOf(72) }
    var grayscale by remember { mutableStateOf(false) }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(PdfCompressionPreset.entries) { p ->
            FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.label) })
        }
    }
    if (preset == PdfCompressionPreset.CUSTOM) {
        Text("Max image side: ${customDim}px • JPEG quality: $customQuality%")
        Slider(value = customDim.toFloat(), onValueChange = { customDim = it.toInt() }, valueRange = 600f..2400f)
        Slider(value = customQuality.toFloat(), onValueChange = { customQuality = it.toInt() }, valueRange = 30f..95f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = grayscale, onCheckedChange = { grayscale = it })
            Text("Convert embedded images to grayscale")
        }
    }
    chosen?.let { doc ->
        Text("Current size: ${FormatUtils.formatBytes(doc.sizeBytes)}", style = MaterialTheme.typography.labelSmall)
        Button(onClick = { onRun(doc, preset, customDim, customQuality, grayscale) }, modifier = Modifier.fillMaxWidth()) {
            Text("Compress PDF Copy")
        }
    }
}

@Composable
private fun WatermarkStampWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (DocumentItem, String, Float, WatermarkPosition, StampPreset?) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var wmText by remember { mutableStateOf("CONFIDENTIAL") }
    var opacity by remember { mutableFloatStateOf(0.28f) }
    var pos by remember { mutableStateOf(WatermarkPosition.CENTER_DIAGONAL) }
    var stamp by remember { mutableStateOf<StampPreset?>(null) }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    OutlinedTextField(value = wmText, onValueChange = { wmText = it }, label = { Text("Watermark text (optional)") }, modifier = Modifier.fillMaxWidth())
    Text("Opacity: ${(opacity * 100).toInt()}%")
    Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..0.75f)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(WatermarkPosition.entries) { p -> FilterChip(selected = pos == p, onClick = { pos = p }, label = { Text(p.name) }) }
    }
    Text("Optional corner stamp:")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item { FilterChip(selected = stamp == null, onClick = { stamp = null }, label = { Text("None") }) }
        items(StampPreset.entries) { s -> FilterChip(selected = stamp == s, onClick = { stamp = s }, label = { Text(s.text) }) }
    }
    Button(enabled = chosen != null && (wmText.isNotBlank() || stamp != null), onClick = { chosen?.let { onRun(it, wmText, opacity, pos, stamp) } }, modifier = Modifier.fillMaxWidth()) {
        Text("Apply Watermark / Stamp")
    }
}

@Composable
private fun HeadersBatesWorkflow(
    pdfDocs: List<DocumentItem>,
    onRun: (DocumentItem, String, String, Boolean, String, Int) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var header by remember { mutableStateOf("") }
    var footer by remember { mutableStateOf("") }
    var pageNums by remember { mutableStateOf(true) }
    var batesPrefix by remember { mutableStateOf("EX-") }
    var batesStart by remember { mutableStateOf("1") }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text("Header text") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Footer text") }, modifier = Modifier.fillMaxWidth())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = pageNums, onCheckedChange = { pageNums = it })
        Text("Include 'Page X of Y'")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = batesPrefix, onValueChange = { batesPrefix = it }, label = { Text("Bates prefix") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = batesStart, onValueChange = { batesStart = it }, label = { Text("Start #") }, modifier = Modifier.weight(1f))
    }
    Button(enabled = chosen != null, onClick = { chosen?.let { onRun(it, header, footer, pageNums, batesPrefix, batesStart.toIntOrNull() ?: 1) } }, modifier = Modifier.fillMaxWidth()) {
        Text("Apply Numbering")
    }
}

@Composable
private fun ProtectPdfWorkflow(pdfDocs: List<DocumentItem>, onRun: (DocumentItem, String, Boolean, Boolean) -> Unit) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var pwd by remember { mutableStateOf("") }
    var allowPrint by remember { mutableStateOf(true) }
    var allowCopy by remember { mutableStateOf(false) }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    OutlinedTextField(value = pwd, onValueChange = { pwd = it }, label = { Text("New PDF password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = allowPrint, onCheckedChange = { allowPrint = it })
        Text("Allow printing")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = allowCopy, onCheckedChange = { allowCopy = it })
        Text("Allow copying text")
    }
    Button(enabled = chosen != null && pwd.length >= 4, onClick = { chosen?.let { onRun(it, pwd, allowPrint, allowCopy) } }, modifier = Modifier.fillMaxWidth()) {
        Text("Create Encrypted PDF")
    }
}

@Composable
private fun UnlockPdfWorkflow(pdfDocs: List<DocumentItem>, allPdfDocs: List<DocumentItem>, onRun: (DocumentItem, String) -> Unit) {
    val candidates = pdfDocs.ifEmpty { allPdfDocs }
    var chosen by remember { mutableStateOf(candidates.firstOrNull()) }
    var pwd by remember { mutableStateOf("") }
    DocChipSelector("Choose Protected PDF", candidates, chosen) { chosen = it }
    OutlinedTextField(value = pwd, onValueChange = { pwd = it }, label = { Text("Current PDF password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    Button(enabled = chosen != null && pwd.isNotEmpty(), onClick = { chosen?.let { onRun(it, pwd) } }, modifier = Modifier.fillMaxWidth()) {
        Text("Create Unlocked Copy")
    }
}

@Composable
private fun MetadataSanitizeWorkflow(
    repository: DocumentRepository,
    pdfDocs: List<DocumentItem>,
    onApply: (DocumentItem, Boolean, String, String, String, String) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var info by remember { mutableStateOf<PdfMetadataInfo?>(null) }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }

    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    androidx.compose.runtime.LaunchedEffect(chosen?.id) {
        val doc = chosen ?: return@LaunchedEffect
        val file = repository.prepareReadableFile(doc.id)
        info = withContext(Dispatchers.IO) { repository.pdfEngine.inspectMetadata(file).getOrNull() }
        info?.let {
            title = it.title
            author = it.author
            subject = it.subject
            keywords = it.keywords
        }
    }

    info?.let { m ->
        Text("Pages: ${m.pageCount} • Size: ${m.firstPageSizeLabel} • Forms: ${m.hasFormFields} • Attachments: ${m.attachmentCount}", style = MaterialTheme.typography.labelSmall)
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = keywords, onValueChange = { keywords = it }, label = { Text("Keywords") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { chosen?.let { onApply(it, false, title, author, subject, keywords) } }, modifier = Modifier.weight(1f)) {
                Text("Update Metadata")
            }
            Button(onClick = { chosen?.let { onApply(it, true, "", "", "", "") } }, modifier = Modifier.weight(1f)) {
                Text("Sanitize & Wipe All")
            }
        }
    }
}

@Composable
private fun SinglePdfPickerWorkflow(
    pdfDocs: List<DocumentItem>,
    buttonLabel: String,
    onRun: (DocumentItem) -> Unit,
) {
    var chosen by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    DocChipSelector("Choose PDF", pdfDocs, chosen) { chosen = it }
    Button(enabled = chosen != null, onClick = { chosen?.let(onRun) }, modifier = Modifier.fillMaxWidth()) {
        Text(buttonLabel)
    }
}

@Composable
private fun ComparePdfWorkflow(
    repository: DocumentRepository,
    pdfDocs: List<DocumentItem>,
    onError: (String) -> Unit,
) {
    var left by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var right by remember { mutableStateOf(pdfDocs.getOrNull(1)) }
    var report by remember { mutableStateOf<PdfComparisonReport?>(null) }
    val scope = rememberCoroutineScope()

    DocChipSelector("Left PDF", pdfDocs, left) { left = it }
    DocChipSelector("Right PDF", pdfDocs, right) { right = it }
    Button(
        enabled = left != null && right != null,
        onClick = {
            scope.launch {
                val lf = repository.prepareReadableFile(left!!.id)
                val rf = repository.prepareReadableFile(right!!.id)
                withContext(Dispatchers.IO) { repository.pdfEngine.comparePdfs(lf, rf) }
                    .onSuccess { report = it }
                    .onFailure { onError(it.toUserMessage()) }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Compare Text Across Pages") }

    report?.let { r ->
        Text("Left: ${r.leftPageCount}p vs Right: ${r.rightPageCount}p", style = MaterialTheme.typography.titleMedium)
        r.pageDiffs.forEach { diff ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        "Page ${diff.pageIndex + 1} • ${if (diff.hasTextChanges) "Differs" else "Identical text"}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (diff.hasTextChanges) {
                        Text("L: ${diff.leftSnippet}", style = MaterialTheme.typography.bodyMedium)
                        Text("R: ${diff.rightSnippet}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageToolkitWorkflow(
    repository: DocumentRepository,
    imageDocs: List<DocumentItem>,
    onDone: (String, String?) -> Unit,
    onError: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val picked = remember { mutableStateListOf<DocumentItem>() }
    var targetFormat by remember { mutableStateOf(DocumentFormat.JPEG) }
    var quality by remember { mutableIntStateOf(80) }
    var scalePct by remember { mutableIntStateOf(100) }
    var renamePrefix by remember { mutableStateOf("Edited") }

    imageDocs.forEach { doc ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = doc in picked, onCheckedChange = { if (it) picked.add(doc) else picked.remove(doc) })
            Text("${doc.title} (${FormatUtils.formatBytes(doc.sizeBytes)})")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP).forEach { fmt ->
            FilterChip(selected = targetFormat == fmt, onClick = { targetFormat = fmt }, label = { Text(fmt.displayName) })
        }
    }
    OutlinedTextField(value = renamePrefix, onValueChange = { renamePrefix = it }, label = { Text("Batch name prefix") }, modifier = Modifier.fillMaxWidth())
    Text("Scale: $scalePct% • Quality: $quality%")
    Slider(value = scalePct.toFloat(), onValueChange = { scalePct = it.toInt() }, valueRange = 25f..100f)
    Slider(value = quality.toFloat(), onValueChange = { quality = it.toInt() }, valueRange = 20f..100f)

    Button(
        enabled = picked.isNotEmpty(),
        onClick = {
            scope.launch {
                var firstId: String? = null
                val summaryLines = mutableListOf<String>()
                for ((idx, doc) in picked.withIndex()) {
                    val src = repository.prepareReadableFile(doc.id)
                    val outTmp = repository.tempCleanup.createTempFile("img_", ".${targetFormat.extension}")
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            ImageToolkit.convertOrCompress(
                                sourceFile = src,
                                destFile = outTmp,
                                targetFormat = targetFormat,
                                quality = quality,
                                scalePercent = scalePct,
                                sourceFormat = doc.format,
                            )
                        }
                    }
                    res.onSuccess { outcome ->
                        val saved = repository.registerDerivedDocument(outTmp, "${renamePrefix}_${idx + 1}", targetFormat, doc.folderId)
                        if (firstId == null) firstId = saved.getOrNull()?.id
                        summaryLines += "${doc.title}: ${outcome.originalWidth}x${outcome.originalHeight} (${FormatUtils.formatBytes(outcome.originalBytes)}) -> ${outcome.outputWidth}x${outcome.outputHeight} (${FormatUtils.formatBytes(outcome.outputBytes)})"
                    }.onFailure { onError(it.toUserMessage()) }
                    outTmp.delete()
                }
                if (summaryLines.isNotEmpty()) onDone(summaryLines.joinToString("\n"), firstId)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Process ${picked.size} Image(s)") }
}

@Composable
private fun OcrExtractWorkflow(
    repository: DocumentRepository,
    docs: List<DocumentItem>,
    onDone: (String, String?) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(docs.firstOrNull()) }
    var reviewedText by remember(chosen?.id) { mutableStateOf(chosen?.ocrText.orEmpty()) }
    val fields = remember(reviewedText) { DocumentClassifier.classifyAndExtract(reviewedText) }

    DocChipSelector("Choose document", docs, chosen) { chosen = it; reviewedText = it.ocrText }
    chosen?.let { doc ->
        OutlinedButton(
            onClick = {
                scope.launch {
                    repository.runOcrOnDocument(doc.id)
                        .onSuccess { updated -> reviewedText = updated.ocrText }
                        .onFailure { onError(it.toUserMessage()) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Run / Re-run Offline OCR") }

        OutlinedTextField(
            value = reviewedText,
            onValueChange = { reviewedText = it },
            label = { Text("Review & edit text before export") },
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Detected Type: ${fields.category.label} (Verify before saving)", style = MaterialTheme.typography.labelLarge)
                fields.merchantOrVendor?.let { Text("Merchant/Title: $it", style = MaterialTheme.typography.bodyMedium) }
                fields.detectedDate?.let { Text("Date: $it", style = MaterialTheme.typography.bodyMedium) }
                fields.invoiceNumber?.let { Text("Invoice/Ref: $it", style = MaterialTheme.typography.bodyMedium) }
                fields.totalAmount?.let { Text("Total: $it", style = MaterialTheme.typography.bodyMedium) }
                if (fields.emails.isNotEmpty()) Text("Email: ${fields.emails.joinToString()}", style = MaterialTheme.typography.bodyMedium)
                if (fields.phones.isNotEmpty()) Text("Phone: ${fields.phones.joinToString()}", style = MaterialTheme.typography.bodyMedium)
            }
        }

        Text("Export recognized content (layout caveats apply for complex scans):", style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Button(enabled = reviewedText.isNotBlank(), onClick = {
                    scope.launch {
                        val out = repository.tempCleanup.createTempFile("ocr_", ".txt")
                        OcrExporter.exportToTxt(reviewedText, out)
                        val saved = repository.registerDerivedDocument(out, "${doc.title}_text", DocumentFormat.TXT, doc.folderId)
                        out.delete()
                        saved.onSuccess { onDone("Exported TXT '${it.title}'.", it.id) }
                    }
                }) { Text("TXT") }
            }
            item {
                Button(enabled = reviewedText.isNotBlank(), onClick = {
                    scope.launch {
                        val out = repository.tempCleanup.createTempFile("ocr_", ".docx")
                        OcrExporter.exportToDocx(doc.title, reviewedText, out)
                        val saved = repository.registerDerivedDocument(out, "${doc.title}_doc", DocumentFormat.DOCX, doc.folderId)
                        out.delete()
                        saved.onSuccess { onDone("Exported DOCX '${it.title}'.", it.id) }
                    }
                }) { Text("DOCX") }
            }
            item {
                Button(enabled = reviewedText.isNotBlank(), onClick = {
                    scope.launch {
                        val rows = listOf(listOf("Line")) + reviewedText.lines().filter { it.isNotBlank() }.map { listOf(it) }
                        val out = repository.tempCleanup.createTempFile("ocr_", ".csv")
                        OcrExporter.exportToCsv(rows, out)
                        val saved = repository.registerDerivedDocument(out, "${doc.title}_table", DocumentFormat.CSV, doc.folderId)
                        out.delete()
                        saved.onSuccess { onDone("Exported CSV '${it.title}'.", it.id) }
                    }
                }) { Text("CSV") }
            }
            item {
                Button(enabled = reviewedText.isNotBlank(), onClick = {
                    scope.launch {
                        val rows = listOf(listOf("Line")) + reviewedText.lines().filter { it.isNotBlank() }.map { listOf(it) }
                        val out = repository.tempCleanup.createTempFile("ocr_", ".xlsx")
                        OcrExporter.exportToXlsx("Extracted", rows, out)
                        val saved = repository.registerDerivedDocument(out, "${doc.title}_sheet", DocumentFormat.XLSX, doc.folderId)
                        out.delete()
                        saved.onSuccess { onDone("Exported XLSX '${it.title}'.", it.id) }
                    }
                }) { Text("XLSX") }
            }
            item {
                OutlinedButton(enabled = reviewedText.isNotBlank(), onClick = {
                    scope.launch {
                        val out = repository.tempCleanup.createTempFile("contact_", ".vcf")
                        OcrExporter.exportVCard(fields, doc.title, out)
                        repository.safManager.exportToPublicStorage(out, "${doc.title}.vcf", "text/x-vcard", false)
                        context.startActivity(repository.safManager.createShareIntent(out, "text/x-vcard", "${doc.title}.vcf"))
                        onDone("Generated vCard (.vcf) and saved to Downloads/Chartis.", null)
                    }
                }) { Text("vCard") }
            }
        }
    }
}

@Composable
private fun DocChipSelector(
    label: String,
    docs: List<DocumentItem>,
    selected: DocumentItem?,
    onSelect: (DocumentItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        if (docs.isEmpty()) {
            Text("No compatible documents in library yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(docs, key = { it.id }) { doc ->
                    FilterChip(
                        selected = selected?.id == doc.id,
                        onClick = { onSelect(doc) },
                        label = { Text(doc.title, maxLines = 1) },
                    )
                }
            }
        }
    }
}
