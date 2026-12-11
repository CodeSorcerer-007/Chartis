package com.chartis.feature.pdfviewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.AppError
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.OfficeDocumentHelper
import com.chartis.core.common.toUserMessage
import com.chartis.core.database.AnnotationEntity
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.pdf.BakedAnnotation
import com.chartis.core.pdf.FormFieldType
import com.chartis.core.pdf.PdfFormFieldInfo
import com.chartis.core.pdf.PdfRedactionZone
import com.chartis.core.pdf.PdfSearchMatch
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ConfirmDestructiveDialog
import com.chartis.core.ui.EmptyStateView
import com.chartis.core.ui.ErrorBanner
import com.chartis.core.ui.ProgressDialog
import com.chartis.core.ui.SignaturePadDialog
import com.chartis.core.vision.ImageToolkit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

enum class ViewerTool(val label: String) {
    VIEW("Pan / Zoom"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKEOUT("Strike"),
    PEN("Pen"),
    MARKER("Marker"),
    RECT("Rectangle"),
    ARROW("Arrow"),
    LINE("Line"),
    TEXT_BOX("Text Box"),
    STICKY_NOTE("Note"),
    SIGNATURE("Sign / Date"),
    REDACT("Redact"),
    ERASER("Erase"),
}

private val MARKUP_COLORS = listOf(
    0xFFFACC15.toInt(), // Yellow
    0xFF2563EB.toInt(), // Blue
    0xFFDC2626.toInt(), // Red
    0xFF16A34A.toInt(), // Green
    0xFF0F172A.toInt(), // Ink
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentViewerScreen(
    repository: DocumentRepository,
    documentId: String,
    initialPageIndex: Int = 0,
    onBack: () -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenNewDocument: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val json = remember { Json { ignoreUnknownKeys = true } }

    val document by repository.observeDocument(documentId).collectAsStateWithLifecycle(initialValue = null)
    val dbAnnotations by repository.observeAnnotations(documentId).collectAsStateWithLifecycle(initialValue = emptyList())
    val signatures by repository.observeSignatures().collectAsStateWithLifecycle(initialValue = emptyList())
    val pagesMeta by repository.observePages(documentId).collectAsStateWithLifecycle(initialValue = emptyList())

    var activeFile by remember { mutableStateOf<File?>(null) }
    var tempDecryptedPdf by remember { mutableStateOf<File?>(null) }
    var pageCount by remember { mutableIntStateOf(1) }
    var currentPage by remember { mutableIntStateOf(initialPageIndex) }
    var continuousScroll by remember { mutableStateOf(true) }
    var showThumbnails by remember { mutableStateOf(false) }

    var passwordPromptVisible by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf<String?>(null) }

    var activeTool by remember { mutableStateOf(ViewerTool.VIEW) }
    var showMarkupBar by remember { mutableStateOf(false) }
    var selectedColor by remember { mutableIntStateOf(MARKUP_COLORS.first()) }
    var strokeWidth by remember { mutableFloatStateOf(5f) }

    var showSearchDialog by remember { mutableStateOf(false) }
    var searchMatches by remember { mutableStateOf<List<PdfSearchMatch>>(emptyList()) }
    var showOcrSheet by remember { mutableStateOf(false) }
    var showFormSheet by remember { mutableStateOf(false) }
    var formFields by remember { mutableStateOf<List<PdfFormFieldInfo>>(emptyList()) }
    var showSignatureSheet by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var pendingSignaturePath by remember { mutableStateOf<String?>(null) }
    var pendingTextNoteCoord by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }

    val pendingRedactionZones = remember { mutableStateListOf<PdfRedactionZone>() }
    var showRedactionConfirm by remember { mutableStateOf(false) }
    var redactionResultMessage by remember { mutableStateOf<String?>(null) }

    var officeTextLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var officeTableRows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var imageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    DisposableEffect(documentId) {
        onDispose {
            tempDecryptedPdf?.delete()
            scope.launch { repository.updateReadingPage(documentId, currentPage) }
        }
    }

    LaunchedEffect(document?.id, document?.modifiedAt) {
        val doc = document ?: return@LaunchedEffect
        runCatching {
            val file = repository.prepareReadableFile(docId = doc.id)
            if (doc.format == DocumentFormat.PDF) {
                val meta = repository.pdfEngine.inspectMetadata(file)
                meta.fold(
                    onSuccess = { info ->
                        if (info.isEncrypted) {
                            passwordPromptVisible = true
                        } else {
                            activeFile = file
                            pageCount = info.pageCount.coerceAtLeast(1)
                            if (initialPageIndex == 0 && doc.readingPageIndex in 0 until pageCount) {
                                currentPage = doc.readingPageIndex
                            }
                            formFields = repository.pdfEngine.readFormFields(file).getOrDefault(emptyList())
                        }
                    },
                    onFailure = { err ->
                        if (err is AppError.PasswordRequired) {
                            passwordPromptVisible = true
                        } else {
                            errorMsg = err.toUserMessage()
                        }
                    },
                )
            } else if (doc.format in setOf(DocumentFormat.JPEG, DocumentFormat.PNG, DocumentFormat.WEBP, DocumentFormat.HEIC)) {
                activeFile = file
                pageCount = 1
                imageBitmap = withContext(Dispatchers.IO) {
                    ImageToolkit.decodeSafely(file, 2200, doc.format)
                }
            } else {
                activeFile = file
                withContext(Dispatchers.IO) {
                    when (doc.format) {
                        DocumentFormat.TXT -> officeTextLines = file.readLines(Charsets.UTF_8)
                        DocumentFormat.CSV -> officeTableRows = file.inputStream().use { OfficeDocumentHelper.readCsvRows(it).getOrDefault(emptyList()) }
                        DocumentFormat.DOCX -> officeTextLines = file.inputStream().use { OfficeDocumentHelper.readDocxParagraphs(it).getOrDefault(emptyList()) }
                        DocumentFormat.XLSX -> officeTableRows = file.inputStream().use { OfficeDocumentHelper.readXlsxRows(it).getOrDefault(emptyList()) }
                        DocumentFormat.PPTX -> officeTextLines = file.inputStream().use {
                            OfficeDocumentHelper.readPptxSlides(it).getOrDefault(emptyList())
                                .mapIndexed { idx, s -> "--- Slide ${idx + 1} ---\n$s" }
                        }
                        DocumentFormat.RTF -> officeTextLines = file.inputStream().use {
                            listOf(OfficeDocumentHelper.readRtfText(it).getOrDefault(""))
                        }
                        else -> {}
                    }
                }
            }
        }.onFailure { errorMsg = it.toUserMessage() }
    }

    val parsedAnnotations = remember(dbAnnotations) {
        dbAnnotations.mapNotNull { entity ->
            runCatching { json.decodeFromString(BakedAnnotation.serializer(), entity.payloadJson) to entity.id }.getOrNull()
        }
    }

    val doc = document
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(doc?.title ?: "Document", maxLines = 1)
                        if (doc?.format == DocumentFormat.PDF) {
                            Text(
                                "Page ${currentPage + 1} of $pageCount${if (activeTool != ViewerTool.VIEW) " • ${activeTool.label}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (doc?.format == DocumentFormat.PDF && activeFile != null) {
                        IconButton(onClick = { showSearchDialog = true }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Search inside PDF")
                        }
                        IconButton(onClick = { showMarkupBar = !showMarkupBar }) {
                            Icon(
                                Icons.Outlined.Draw,
                                contentDescription = "Toggle annotation tools",
                                tint = if (showMarkupBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { continuousScroll = !continuousScroll }) {
                            Icon(
                                if (continuousScroll) Icons.Outlined.ViewCarousel else Icons.Outlined.ViewStream,
                                contentDescription = if (continuousScroll) "Switch to single-page mode" else "Switch to continuous scroll",
                            )
                        }
                    }
                    IconButton(onClick = { showOcrSheet = true }) {
                        Icon(Icons.Outlined.TextFields, contentDescription = "View OCR text")
                    }
                    val file = activeFile
                    if (file != null && doc != null) {
                        IconButton(onClick = {
                            context.startActivity(repository.safManager.createShareIntent(file, doc.mimeType, doc.title))
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share document")
                        }
                        if (doc.format == DocumentFormat.PDF) {
                            IconButton(onClick = {
                                repository.pdfEngine.printPdf(context, file, doc.title)
                            }) {
                                Icon(Icons.Outlined.Print, contentDescription = "Print PDF")
                            }
                        }
                    }
                    IconButton(onClick = { doc?.let { onOpenDetails(it.id) } }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Document details")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            errorMsg?.let { msg ->
                ErrorBanner(message = msg, onDismiss = { errorMsg = null }, modifier = Modifier.padding(ChartisSpacing.sm))
            }
            statusBanner?.let { banner ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(banner, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { statusBanner = null }) { Text("OK") }
                    }
                }
            }

            // Annotation & Signature & Redaction Toolbar
            if (showMarkupBar && doc?.format == DocumentFormat.PDF && activeFile != null) {
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = ChartisSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(ViewerTool.entries) { tool ->
                                FilterChip(
                                    selected = activeTool == tool,
                                    onClick = {
                                        activeTool = tool
                                        if (tool == ViewerTool.SIGNATURE) showSignatureSheet = true
                                    },
                                    label = { Text(tool.label) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ChartisSpacing.md, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MARKUP_COLORS.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selectedColor == argb) 3.dp else 1.dp,
                                            color = if (selectedColor == argb) MaterialTheme.colorScheme.primary else Color.Gray,
                                            shape = CircleShape,
                                        )
                                        .clickable { selectedColor = argb },
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (formFields.isNotEmpty()) {
                                TextButton(onClick = { showFormSheet = true }) {
                                    Text("Forms (${formFields.size})")
                                }
                            }
                            if (pendingRedactionZones.isNotEmpty()) {
                                Button(onClick = { showRedactionConfirm = true }) {
                                    Text("Redact (${pendingRedactionZones.size})")
                                }
                            }
                            TextButton(
                                enabled = dbAnnotations.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        val file = activeFile ?: return@launch
                                        busyMessage = "Saving flattened copy with annotations…"
                                        val outFile = repository.tempCleanup.createTempFile("annotated_", ".pdf")
                                        val res = withContext(Dispatchers.IO) {
                                            repository.pdfEngine.fillFormAndBakeAnnotations(
                                                sourceFile = file,
                                                destFile = outFile,
                                                formValues = emptyMap(),
                                                checkboxValues = emptyMap(),
                                                flattenForms = false,
                                                bakedAnnotations = parsedAnnotations.map { it.first },
                                            )
                                        }
                                        res.fold(
                                            onSuccess = {
                                                val created = repository.registerDerivedDocument(
                                                    sourceFile = outFile,
                                                    title = "${doc!!.title}_annotated",
                                                    format = DocumentFormat.PDF,
                                                    folderId = doc!!.folderId,
                                                )
                                                outFile.delete()
                                                busyMessage = null
                                                created.onSuccess { newDoc ->
                                                    statusBanner = "Saved annotated copy '${newDoc.title}' (original preserved)."
                                                }
                                            },
                                            onFailure = {
                                                outFile.delete()
                                                busyMessage = null
                                                errorMsg = it.toUserMessage()
                                            },
                                        )
                                    }
                                },
                            ) {
                                Icon(Icons.Outlined.SaveAs, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Bake Copy")
                            }
                        }
                    }
                }
            }

            // Main Content Surface
            val file = activeFile
            if (doc == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading…") }
            } else if (doc.format == DocumentFormat.PDF && file != null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    var zoomScale by remember { mutableFloatStateOf(1f) }
                    var panOffset by remember { mutableStateOf(Offset.Zero) }
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        if (activeTool == ViewerTool.VIEW) {
                            zoomScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                            panOffset = if (zoomScale > 1.02f) panOffset + panChange else Offset.Zero
                        }
                    }

                    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                    val pagerState = rememberPagerState(initialPage = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))) { pageCount }

                    LaunchedEffect(listState.firstVisibleItemIndex, continuousScroll) {
                        if (continuousScroll) currentPage = listState.firstVisibleItemIndex
                    }
                    LaunchedEffect(pagerState.currentPage, continuousScroll) {
                        if (!continuousScroll) currentPage = pagerState.currentPage
                    }

                    if (continuousScroll) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (activeTool == ViewerTool.VIEW) Modifier.transformable(transformState) else Modifier)
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(pageCount) { pageIdx ->
                                PdfAnnotatedPageCard(
                                    repository = repository,
                                    pdfFile = file,
                                    pageIndex = pageIdx,
                                    activeTool = activeTool,
                                    selectedColor = selectedColor,
                                    strokeWidth = strokeWidth,
                                    pageAnnotations = parsedAnnotations.filter { it.first.pageIndex == pageIdx },
                                    pageRedactions = pendingRedactionZones.filter { it.pageIndex == pageIdx },
                                    pendingSignaturePath = pendingSignaturePath,
                                    onAddAnnotation = { baked ->
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            repository.saveAnnotation(
                                                AnnotationEntity(
                                                    id = UUID.randomUUID().toString(),
                                                    documentId = doc.id,
                                                    pageIndex = pageIdx,
                                                    type = baked.type,
                                                    payloadJson = json.encodeToString(baked),
                                                    colorArgb = baked.colorArgb,
                                                    strokeWidth = baked.strokeWidth,
                                                    opacity = baked.opacity,
                                                    createdAt = now,
                                                    updatedAt = now,
                                                ),
                                            )
                                        }
                                    },
                                    onDeleteAnnotation = { annId ->
                                        scope.launch { repository.deleteAnnotation(annId) }
                                    },
                                    onRequestTextNote = { x, y ->
                                        pendingTextNoteCoord = Triple(pageIdx, x, y)
                                    },
                                    onAddRedaction = { rect ->
                                        pendingRedactionZones.add(PdfRedactionZone(pageIdx, rect))
                                    },
                                )
                            }
                        }
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = activeTool == ViewerTool.VIEW && zoomScale <= 1.05f,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (activeTool == ViewerTool.VIEW) Modifier.transformable(transformState) else Modifier)
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                        ) { pageIdx ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PdfAnnotatedPageCard(
                                    repository = repository,
                                    pdfFile = file,
                                    pageIndex = pageIdx,
                                    activeTool = activeTool,
                                    selectedColor = selectedColor,
                                    strokeWidth = strokeWidth,
                                    pageAnnotations = parsedAnnotations.filter { it.first.pageIndex == pageIdx },
                                    pageRedactions = pendingRedactionZones.filter { it.pageIndex == pageIdx },
                                    pendingSignaturePath = pendingSignaturePath,
                                    onAddAnnotation = { baked ->
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            repository.saveAnnotation(
                                                AnnotationEntity(
                                                    id = UUID.randomUUID().toString(),
                                                    documentId = doc.id,
                                                    pageIndex = pageIdx,
                                                    type = baked.type,
                                                    payloadJson = json.encodeToString(baked),
                                                    colorArgb = baked.colorArgb,
                                                    strokeWidth = baked.strokeWidth,
                                                    opacity = baked.opacity,
                                                    createdAt = now,
                                                    updatedAt = now,
                                                ),
                                            )
                                        }
                                    },
                                    onDeleteAnnotation = { annId ->
                                        scope.launch { repository.deleteAnnotation(annId) }
                                    },
                                    onRequestTextNote = { x, y ->
                                        pendingTextNoteCoord = Triple(pageIdx, x, y)
                                    },
                                    onAddRedaction = { rect ->
                                        pendingRedactionZones.add(PdfRedactionZone(pageIdx, rect))
                                    },
                                )
                            }
                        }
                    }

                    // Bottom floating page indicator + jump toggle
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clickable { showThumbnails = !showThumbnails },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Page ${currentPage + 1} / $pageCount", style = MaterialTheme.typography.labelLarge)
                            if (zoomScale > 1.05f) {
                                TextButton(onClick = { zoomScale = 1f; panOffset = Offset.Zero }) {
                                    Text("Reset Zoom")
                                }
                            }
                        }
                    }
                }
            } else if (imageBitmap != null) {
                var zoom by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(Offset.Zero) }
                val state = rememberTransformableState { z, p, _ ->
                    zoom = (zoom * z).coerceIn(1f, 5f)
                    offset = if (zoom > 1.05f) offset + p else Offset.Zero
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .transformable(state)
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = { zoom = if (zoom > 1.5f) 1f else 2.5f; offset = Offset.Zero })
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = imageBitmap!!.asImageBitmap(),
                        contentDescription = doc.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            } else if (officeTableRows.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(ChartisSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    officeTableRows.forEachIndexed { rIdx, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cell ->
                                Surface(
                                    color = if (rIdx == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = cell,
                                        style = if (rIdx == 0) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (officeTextLines.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(ChartisSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(officeTextLines) { para ->
                        Text(para, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else if (file != null && doc != null) {
                EmptyStateView(
                    icon = Icons.Outlined.OpenInNew,
                    title = "${doc.format.displayName} cannot be rendered natively",
                    subtitle = "Chartis preserves the original file safely without altering it. Open it with an installed compatible app.",
                    actionLabel = "Open with installed app",
                    onAction = {
                        context.startActivity(repository.safManager.createOpenWithIntent(file, doc.mimeType))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // Password-Protected PDF Dialog
    if (passwordPromptVisible && doc != null) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text("Password-protected PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the password to open '${doc.title}'.")
                    passwordError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text("PDF Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val encFile = repository.prepareReadableFile(doc.id)
                        val tmpDec = repository.tempCleanup.createTempFile("unlock_", ".pdf")
                        val res = withContext(Dispatchers.IO) {
                            repository.pdfEngine.decryptToTempFile(encFile, pwd, tmpDec)
                        }
                        res.fold(
                            onSuccess = { unlocked ->
                                tempDecryptedPdf = unlocked
                                activeFile = unlocked
                                pageCount = repository.pdfRenderer.getPageCount(unlocked).getOrDefault(1)
                                passwordPromptVisible = false
                                passwordError = null
                            },
                            onFailure = {
                                tmpDec.delete()
                                passwordError = it.toUserMessage()
                            },
                        )
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = onBack) { Text("Close") }
            },
        )
    }

    // In-PDF Search Dialog
    if (showSearchDialog && activeFile != null) {
        var q by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Search inside PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = q,
                        onValueChange = { q = it },
                        label = { Text("Word or phrase") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val file = activeFile ?: return@launch
                                val pdfHits = withContext(Dispatchers.IO) {
                                    repository.pdfEngine.searchInPdf(file, q).getOrDefault(emptyList())
                                }
                                val ocrHits = if (pdfHits.isEmpty()) {
                                    pagesMeta.filter { it.ocrText.contains(q, ignoreCase = true) }
                                        .map { PdfSearchMatch(it.pageIndex, it.ocrText.take(120)) }
                                } else {
                                    pdfHits
                                }
                                searchMatches = ocrHits
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Find Matches") }
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(searchMatches) { hit ->
                            ListMatchRow(hit) {
                                currentPage = hit.pageIndex
                                showSearchDialog = false
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearchDialog = false }) { Text("Close") } },
        )
    }

    // OCR Text Inspect & Edit Bottom Sheet
    if (showOcrSheet && doc != null) {
        var editableOcr by remember(doc.ocrText) { mutableStateOf(doc.ocrText) }
        ModalBottomSheet(onDismissRequest = { showOcrSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Recognized text (OCR)", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Status: ${doc.ocrStatus.label}" +
                                (doc.ocrConfidence?.let { " • ${(it * 100).toInt()}% confidence" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(onClick = {
                        scope.launch {
                            busyMessage = "Running offline OCR…"
                            repository.runOcrOnDocument(doc.id).onSuccess { updated ->
                                editableOcr = updated.ocrText
                            }.onFailure { errorMsg = it.toUserMessage() }
                            busyMessage = null
                        }
                    }) {
                        Icon(Icons.Outlined.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run OCR")
                    }
                }

                OutlinedTextField(
                    value = editableOcr,
                    onValueChange = { editableOcr = it },
                    label = { Text("Editable OCR text (page image stays untouched)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(editableOcr)) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Copy") }
                    Button(
                        onClick = {
                            scope.launch {
                                repository.updateOcrCorrection(doc.id, editableOcr)
                                statusBanner = "OCR text corrections saved to search index."
                                showOcrSheet = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Save Text") }
                }
            }
        }
    }

    // AcroForm Filling Sheet
    if (showFormSheet && activeFile != null && doc != null) {
        val textValues = remember { mutableStateMapOf<String, String>().apply {
            formFields.filter { it.fieldType != FormFieldType.CHECKBOX }.forEach { put(it.qualifiedName, it.value) }
        } }
        val checkValues = remember { mutableStateMapOf<String, Boolean>().apply {
            formFields.filter { it.fieldType == FormFieldType.CHECKBOX }.forEach { put(it.qualifiedName, it.isChecked) }
        } }
        var flattenForms by remember { mutableStateOf(true) }

        ModalBottomSheet(onDismissRequest = { showFormSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
            ) {
                Text("PDF Form Fields (${formFields.size})", style = MaterialTheme.typography.titleLarge)
                LazyColumn(
                    modifier = Modifier.height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(formFields, key = { it.qualifiedName }) { field ->
                        if (field.fieldType == FormFieldType.CHECKBOX) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = checkValues[field.qualifiedName] == true,
                                    onCheckedChange = { checkValues[field.qualifiedName] = it },
                                )
                                Text(field.label)
                            }
                        } else {
                            OutlinedTextField(
                                value = textValues[field.qualifiedName].orEmpty(),
                                onValueChange = { textValues[field.qualifiedName] = it },
                                label = { Text(field.label) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Flatten filled form into shareable copy")
                    Switch(checked = flattenForms, onCheckedChange = { flattenForms = it })
                }
                Button(
                    onClick = {
                        showFormSheet = false
                        scope.launch {
                            busyMessage = "Saving filled form copy…"
                            val outFile = repository.tempCleanup.createTempFile("filled_", ".pdf")
                            val res = withContext(Dispatchers.IO) {
                                repository.pdfEngine.fillFormAndBakeAnnotations(
                                    sourceFile = activeFile!!,
                                    destFile = outFile,
                                    formValues = textValues,
                                    checkboxValues = checkValues,
                                    flattenForms = flattenForms,
                                    bakedAnnotations = parsedAnnotations.map { it.first },
                                )
                            }
                            res.fold(
                                onSuccess = {
                                    val saved = repository.registerDerivedDocument(outFile, "${doc.title}_filled", DocumentFormat.PDF, doc.folderId)
                                    outFile.delete()
                                    busyMessage = null
                                    saved.onSuccess { onOpenNewDocument(it.id) }
                                },
                                onFailure = {
                                    outFile.delete()
                                    busyMessage = null
                                    errorMsg = it.toUserMessage()
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save Filled Copy") }
            }
        }
    }

    // Signatures Picker Sheet
    if (showSignatureSheet) {
        ModalBottomSheet(onDismissRequest = { showSignatureSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
            ) {
                Text("Select or draw visual signature", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Visual signatures are stored in protected app storage and are not cryptographic digital certificates.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { showSignaturePad = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Draw New Signature / Initials") }

                signatures.forEach { sig ->
                    val sigFile = repository.fileRepo.resolveDocumentFile(sig.imagePath)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                            .clickable {
                                pendingSignaturePath = sigFile.absolutePath
                                activeTool = ViewerTool.SIGNATURE
                                showSignatureSheet = false
                                statusBanner = "Tap anywhere on a page to place '${sig.label}'."
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sig.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { scope.launch { repository.deleteSignature(sig) } }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete saved signature")
                        }
                    }
                }
            }
        }
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onSave = { label, bmp, isInitials ->
                showSignaturePad = false
                scope.launch {
                    val saved = repository.saveSignature(label, bmp, isInitials)
                    bmp.recycle()
                    pendingSignaturePath = repository.fileRepo.resolveDocumentFile(saved.imagePath).absolutePath
                    activeTool = ViewerTool.SIGNATURE
                    showSignatureSheet = false
                    statusBanner = "Tap a page to place '${saved.label}'."
                }
            },
            onDismiss = { showSignaturePad = false },
        )
    }

    // Text Box / Sticky Note Input Dialog
    pendingTextNoteCoord?.let { (pageIdx, nx, ny) ->
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingTextNoteCoord = null },
            title = { Text(if (activeTool == ViewerTool.STICKY_NOTE) "Add Sticky Note" else "Add Text Box") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note text") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = noteText.isNotBlank(),
                    onClick = {
                        val baked = BakedAnnotation(
                            pageIndex = pageIdx,
                            type = if (activeTool == ViewerTool.STICKY_NOTE) "STICKY_NOTE" else "TEXT_BOX",
                            text = noteText.trim(),
                            colorArgb = selectedColor,
                            rectLeft = nx,
                            rectTop = ny,
                            rectRight = (nx + 0.35f).coerceAtMost(0.98f),
                            rectBottom = (ny + 0.08f).coerceAtMost(0.98f),
                        )
                        pendingTextNoteCoord = null
                        scope.launch {
                            val now = System.currentTimeMillis()
                            repository.saveAnnotation(
                                AnnotationEntity(
                                    id = UUID.randomUUID().toString(),
                                    documentId = documentId,
                                    pageIndex = pageIdx,
                                    type = baked.type,
                                    payloadJson = json.encodeToString(baked),
                                    colorArgb = baked.colorArgb,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                        }
                    },
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { pendingTextNoteCoord = null }) { Text("Cancel") } },
        )
    }

    // Permanent Redaction Confirmation
    if (showRedactionConfirm && activeFile != null && doc != null) {
        ConfirmDestructiveDialog(
            title = "Apply permanent redaction?",
            message = "This creates a NEW redacted PDF copy (${pendingRedactionZones.size} region(s)). Redacted pages are flattened and metadata/annotations are stripped so underlying text and images cannot be recovered.",
            confirmLabel = "Create Redacted Copy",
            onConfirm = {
                showRedactionConfirm = false
                scope.launch {
                    busyMessage = "Applying & verifying permanent redaction…"
                    val outFile = repository.tempCleanup.createTempFile("redacted_", ".pdf")
                    val res = withContext(Dispatchers.IO) {
                        repository.pdfEngine.redactPermanently(activeFile!!, outFile, pendingRedactionZones.toList())
                    }
                    res.fold(
                        onSuccess = { report ->
                            val created = repository.registerDerivedDocument(
                                sourceFile = outFile,
                                title = "${doc.title}_redacted",
                                format = DocumentFormat.PDF,
                                folderId = doc.folderId,
                            )
                            outFile.delete()
                            busyMessage = null
                            pendingRedactionZones.clear()
                            created.onSuccess { newDoc ->
                                redactionResultMessage = "${report.verificationNote}\nSaved as '${newDoc.title}'."
                            }
                        },
                        onFailure = {
                            outFile.delete()
                            busyMessage = null
                            errorMsg = it.toUserMessage()
                        },
                    )
                }
            },
            onDismiss = { showRedactionConfirm = false },
        )
    }

    redactionResultMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { redactionResultMessage = null },
            title = { Text("Redaction verified") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { redactionResultMessage = null }) { Text("OK") } },
        )
    }

    busyMessage?.let { ProgressDialog(title = "Processing", message = it) }
}

@Composable
private fun ListMatchRow(hit: PdfSearchMatch, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text("Page ${hit.pageIndex + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(hit.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        }
    }
}

@Composable
private fun PdfAnnotatedPageCard(
    repository: DocumentRepository,
    pdfFile: File,
    pageIndex: Int,
    activeTool: ViewerTool,
    selectedColor: Int,
    strokeWidth: Float,
    pageAnnotations: List<Pair<BakedAnnotation, String>>,
    pageRedactions: List<PdfRedactionZone>,
    pendingSignaturePath: String?,
    onAddAnnotation: (BakedAnnotation) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onRequestTextNote: (Float, Float) -> Unit,
    onAddRedaction: (RectF) -> Unit,
) {
    var bitmap by remember(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) { mutableStateOf<Bitmap?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val livePoints = remember { mutableStateListOf<Float>() }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(pdfFile.absolutePath, pdfFile.lastModified(), pageIndex) {
        bitmap = withContext(Dispatchers.IO) {
            repository.pdfRenderer.renderPage(pdfFile, pageIndex, targetWidthPx = 1280).getOrNull()
        }
    }

    val aspect = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 0.707f
    val isDragTool = activeTool in setOf(
        ViewerTool.PEN, ViewerTool.MARKER, ViewerTool.HIGHLIGHT,
        ViewerTool.UNDERLINE, ViewerTool.STRIKEOUT, ViewerTool.RECT,
        ViewerTool.LINE, ViewerTool.ARROW, ViewerTool.REDACT,
    )
    val gestureModifier = if (activeTool == ViewerTool.VIEW) {
        Modifier
    } else {
        Modifier
            .pointerInput(activeTool, selectedColor, strokeWidth, pendingSignaturePath) {
                detectTapGestures { pos ->
                    val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                    val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                    val nx = (pos.x / w).coerceIn(0f, 1f)
                    val ny = (pos.y / h).coerceIn(0f, 1f)
                    when (activeTool) {
                        ViewerTool.TEXT_BOX, ViewerTool.STICKY_NOTE -> onRequestTextNote(nx, ny)
                        ViewerTool.SIGNATURE -> if (pendingSignaturePath != null) {
                            onAddAnnotation(
                                BakedAnnotation(
                                    pageIndex = pageIndex,
                                    type = "SIGNATURE",
                                    signatureImagePath = pendingSignaturePath,
                                    rectLeft = (nx - 0.14f).coerceIn(0f, 0.75f),
                                    rectTop = (ny - 0.05f).coerceIn(0f, 0.88f),
                                    rectRight = (nx + 0.14f).coerceAtMost(1f),
                                    rectBottom = (ny + 0.05f).coerceAtMost(1f),
                                ),
                            )
                        }
                        ViewerTool.ERASER -> {
                            val hit = pageAnnotations.lastOrNull { (ann, _) ->
                                val inBox = nx in ann.rectLeft..ann.rectRight && ny in ann.rectTop..ann.rectBottom
                                val nearPt = ann.points.chunked(2).any { pair ->
                                    pair.size == 2 && kotlin.math.hypot(pair[0] - nx, pair[1] - ny) < 0.05f
                                }
                                inBox || nearPt
                            }
                            if (hit != null) onDeleteAnnotation(hit.second)
                        }
                        else -> {}
                    }
                }
            }
            .then(
                if (isDragTool) {
                    Modifier.pointerInput(activeTool, selectedColor, strokeWidth) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                dragStart = start
                                dragCurrent = start
                                livePoints.clear()
                                livePoints.add((start.x / w).coerceIn(0f, 1f))
                                livePoints.add((start.y / h).coerceIn(0f, 1f))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                dragCurrent = change.position
                                livePoints.add((change.position.x / w).coerceIn(0f, 1f))
                                livePoints.add((change.position.y / h).coerceIn(0f, 1f))
                            },
                            onDragEnd = {
                                val s = dragStart
                                val e = dragCurrent
                                val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                if (s != null && e != null) {
                                    val l = (min(s.x, e.x) / w).coerceIn(0f, 1f)
                                    val t = (min(s.y, e.y) / h).coerceIn(0f, 1f)
                                    val r = (max(s.x, e.x) / w).coerceIn(0f, 1f)
                                    val b = (max(s.y, e.y) / h).coerceIn(0f, 1f)
                                    if (activeTool == ViewerTool.REDACT) {
                                        if (r - l > 0.01f && b - t > 0.01f) {
                                            onAddRedaction(RectF(l, t, r, b))
                                        }
                                    } else {
                                        val baked = when (activeTool) {
                                            ViewerTool.HIGHLIGHT -> BakedAnnotation(
                                                pageIndex = pageIndex,
                                                type = "HIGHLIGHT",
                                                colorArgb = selectedColor,
                                                opacity = 0.35f,
                                                rectLeft = l, rectTop = t, rectRight = r, rectBottom = b,
                                            )
                                            ViewerTool.RECT -> BakedAnnotation(
                                                pageIndex = pageIndex,
                                                type = "RECT",
                                                colorArgb = selectedColor,
                                                strokeWidth = strokeWidth,
                                                rectLeft = l, rectTop = t, rectRight = r, rectBottom = b,
                                            )
                                            ViewerTool.MARKER -> BakedAnnotation(
                                                pageIndex = pageIndex,
                                                type = "MARKER",
                                                points = livePoints.toList(),
                                                colorArgb = selectedColor,
                                                strokeWidth = strokeWidth * 2.8f,
                                                opacity = 0.42f,
                                            )
                                            ViewerTool.LINE, ViewerTool.ARROW, ViewerTool.UNDERLINE, ViewerTool.STRIKEOUT -> BakedAnnotation(
                                                pageIndex = pageIndex,
                                                type = activeTool.name,
                                                points = listOf((s.x / w).coerceIn(0f, 1f), (s.y / h).coerceIn(0f, 1f), (e.x / w).coerceIn(0f, 1f), (e.y / h).coerceIn(0f, 1f)),
                                                colorArgb = selectedColor,
                                                strokeWidth = strokeWidth,
                                            )
                                            else -> BakedAnnotation(
                                                pageIndex = pageIndex,
                                                type = "PEN",
                                                points = livePoints.toList(),
                                                colorArgb = selectedColor,
                                                strokeWidth = strokeWidth,
                                            )
                                        }
                                        onAddAnnotation(baked)
                                    }
                                }
                                livePoints.clear()
                                dragStart = null
                                dragCurrent = null
                            },
                        )
                    }
                } else {
                    Modifier
                },
            )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .onSizeChanged { canvasSize = it }
                .then(gestureModifier),
        ) {
            bitmap?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Render non-destructive annotations & pending redactions on canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for ((ann, _) in pageAnnotations) {
                    val col = Color(ann.colorArgb).copy(alpha = ann.opacity)
                    when (ann.type) {
                        "HIGHLIGHT" -> drawRect(
                            color = col,
                            topLeft = Offset(ann.rectLeft * w, ann.rectTop * h),
                            size = Size((ann.rectRight - ann.rectLeft) * w, (ann.rectBottom - ann.rectTop) * h),
                        )
                        "RECT" -> drawRect(
                            color = col,
                            topLeft = Offset(ann.rectLeft * w, ann.rectTop * h),
                            size = Size((ann.rectRight - ann.rectLeft) * w, (ann.rectBottom - ann.rectTop) * h),
                            style = Stroke(width = ann.strokeWidth),
                        )
                        "TEXT_BOX", "STICKY_NOTE" -> {
                            drawRect(
                                color = Color(0xFFFEF08A).copy(alpha = 0.88f),
                                topLeft = Offset(ann.rectLeft * w, ann.rectTop * h),
                                size = Size(160f, 52f),
                            )
                        }
                        "SIGNATURE" -> {
                            drawRect(
                                color = Color(0xFF2563EB).copy(alpha = 0.25f),
                                topLeft = Offset(ann.rectLeft * w, ann.rectTop * h),
                                size = Size((ann.rectRight - ann.rectLeft) * w, (ann.rectBottom - ann.rectTop) * h),
                                style = Stroke(width = 2f),
                            )
                        }
                        else -> {
                            if (ann.points.size >= 4) {
                                val path = Path().apply {
                                    moveTo(ann.points[0] * w, ann.points[1] * h)
                                    var i = 2
                                    while (i + 1 < ann.points.size) {
                                        lineTo(ann.points[i] * w, ann.points[i + 1] * h)
                                        i += 2
                                    }
                                }
                                drawPath(path, col, style = Stroke(width = ann.strokeWidth, cap = StrokeCap.Round))
                            }
                        }
                    }
                }
                // Render pending redaction zones as distinct striped-border dark boxes
                for (zone in pageRedactions) {
                    val r = zone.normalizedRect
                    drawRect(
                        color = Color.Black.copy(alpha = 0.78f),
                        topLeft = Offset(r.left * w, r.top * h),
                        size = Size(r.width() * w, r.height() * h),
                    )
                    drawRect(
                        color = Color.Red,
                        topLeft = Offset(r.left * w, r.top * h),
                        size = Size(r.width() * w, r.height() * h),
                        style = Stroke(width = 3f),
                    )
                }
                // Live stroke preview
                if (livePoints.size >= 4 && dragStart != null && dragCurrent != null) {
                    if (activeTool == ViewerTool.REDACT || activeTool == ViewerTool.HIGHLIGHT || activeTool == ViewerTool.RECT) {
                        val l = min(dragStart!!.x, dragCurrent!!.x)
                        val t = min(dragStart!!.y, dragCurrent!!.y)
                        val rw = kotlin.math.abs(dragCurrent!!.x - dragStart!!.x)
                        val rh = kotlin.math.abs(dragCurrent!!.y - dragStart!!.y)
                        drawRect(
                            color = if (activeTool == ViewerTool.REDACT) Color.Black.copy(0.6f) else Color(selectedColor).copy(0.35f),
                            topLeft = Offset(l, t),
                            size = Size(rw, rh),
                        )
                    } else {
                        val path = Path().apply {
                            moveTo(livePoints[0] * w, livePoints[1] * h)
                            var i = 2
                            while (i + 1 < livePoints.size) {
                                lineTo(livePoints[i] * w, livePoints[i + 1] * h)
                                i += 2
                            }
                        }
                        drawPath(path, Color(selectedColor), style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
                    }
                }
            }

            // Overlay rendered signature images & note labels cleanly
            pageAnnotations.forEach { (ann, _) ->
                if (ann.type == "SIGNATURE" && ann.signatureImagePath != null) {
                    val sigBmp = remember(ann.signatureImagePath) {
                        runCatching { BitmapFactory.decodeFile(ann.signatureImagePath) }.getOrNull()
                    }
                    if (sigBmp != null) {
                        Image(
                            bitmap = sigBmp.asImageBitmap(),
                            contentDescription = "Placed signature",
                            modifier = Modifier
                                .fillMaxWidth(ann.rectRight - ann.rectLeft)
                                .padding(start = 8.dp, top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
