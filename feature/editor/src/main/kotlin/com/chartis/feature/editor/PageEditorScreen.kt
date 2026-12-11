package com.chartis.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.ScanDraftPage
import com.chartis.core.ocr.DetectedBarcode
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ProgressDialog
import com.chartis.core.vision.DocumentEdgeDetector
import com.chartis.core.vision.EdgeQuad
import com.chartis.core.vision.EnhanceParams
import com.chartis.core.vision.FilterMode
import com.chartis.core.vision.ImageEnhancer
import com.chartis.core.vision.ImageToolkit
import com.chartis.core.vision.NormalizedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageEditorScreen(
    repository: DocumentRepository,
    page: ScanDraftPage,
    pageNumber: Int,
    onBack: () -> Unit,
    onSave: (ScanDraftPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var params by remember(page.pageId) { mutableStateOf(page.enhanceParams) }
    val undoStack = remember { mutableStateListOf<EnhanceParams>() }
    val redoStack = remember { mutableStateListOf<EnhanceParams>() }

    fun pushParams(next: EnhanceParams) {
        if (next != params) {
            undoStack.add(params)
            redoStack.clear()
            params = next
        }
    }

    var originalPreview by remember { mutableStateOf<Bitmap?>(null) }
    var processedPreview by remember { mutableStateOf<Bitmap?>(null) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Crop, 1=Filters, 2=Adjust, 3=Rotate
    var isSaving by remember { mutableStateOf(false) }
    var detectedBarcodes by remember { mutableStateOf<List<DetectedBarcode>?>(null) }

    LaunchedEffect(page.originalImagePath) {
        originalPreview = withContext(Dispatchers.IO) {
            ImageToolkit.decodeSafely(File(page.originalImagePath), maxDimension = 1200)
        }
    }

    // Re-render live preview cleanly whenever parameters change (non-destructive!)
    LaunchedEffect(originalPreview, params, activeTab) {
        val orig = originalPreview ?: return@LaunchedEffect
        val previewParams = if (activeTab == 0) {
            // While dragging crop corners, show full uncropped original so handles map cleanly to original frame
            params.copy(quad = EdgeQuad.FULL)
        } else {
            params
        }
        processedPreview = withContext(Dispatchers.Default) {
            ImageEnhancer.processPage(orig, previewParams, maxDimension = 1100)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Edit Page $pageNumber") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            redoStack.add(params)
                            params = prev
                        },
                    ) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo edit") }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            undoStack.add(params)
                            params = next
                        },
                    ) { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo edit") }
                    IconButton(onClick = {
                        val bmp = processedPreview ?: originalPreview ?: return@IconButton
                        scope.launch {
                            detectedBarcodes = repository.ocrEngine.detectBarcodes(bmp).getOrDefault(emptyList())
                        }
                    }) { Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan QR or barcode on page") }
                    IconButton(onClick = { pushParams(EnhanceParams(quad = EdgeQuad.FULL, filterMode = FilterMode.ORIGINAL)) }) {
                        Icon(Icons.Outlined.Restore, contentDescription = "Reset to original")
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
            // Image Canvas + Crop Quad Handles + Compare Hold
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A)),
                contentAlignment = Alignment.Center,
            ) {
                val shownBitmap = if (isComparingOriginal) originalPreview else processedPreview
                if (shownBitmap != null) {
                    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
                    var activeHandle by remember { mutableIntStateOf(-1) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .onSizeChanged { boxSize = it },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = shownBitmap.asImageBitmap(),
                            contentDescription = if (isComparingOriginal) "Original page preview" else "Enhanced page preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (activeTab == 0) {
                                        Modifier.pointerInput(boxSize, params.quad) {
                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    val w = boxSize.width.toFloat().coerceAtLeast(1f)
                                                    val h = boxSize.height.toFloat().coerceAtLeast(1f)
                                                    val q = params.quad
                                                    val corners = listOf(
                                                        Offset(q.topLeft.x * w, q.topLeft.y * h),
                                                        Offset(q.topRight.x * w, q.topRight.y * h),
                                                        Offset(q.bottomRight.x * w, q.bottomRight.y * h),
                                                        Offset(q.bottomLeft.x * w, q.bottomLeft.y * h),
                                                    )
                                                    activeHandle = corners.indices.minByOrNull { idx ->
                                                        hypot(corners[idx].x - start.x, corners[idx].y - start.y)
                                                    } ?: -1
                                                },
                                                onDrag = { change, drag ->
                                                    change.consume()
                                                    if (activeHandle !in 0..3) return@detectDragGestures
                                                    val w = boxSize.width.toFloat().coerceAtLeast(1f)
                                                    val h = boxSize.height.toFloat().coerceAtLeast(1f)
                                                    val nx = (change.position.x / w).coerceIn(0f, 1f)
                                                    val ny = (change.position.y / h).coerceIn(0f, 1f)
                                                    val pt = NormalizedPoint(nx, ny)
                                                    val cur = params.quad
                                                    params = params.copy(
                                                        quad = when (activeHandle) {
                                                            0 -> cur.copy(topLeft = pt)
                                                            1 -> cur.copy(topRight = pt)
                                                            2 -> cur.copy(bottomRight = pt)
                                                            else -> cur.copy(bottomLeft = pt)
                                                        },
                                                    )
                                                },
                                                onDragEnd = { activeHandle = -1 },
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )

                        if (activeTab == 0 && !isComparingOriginal) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val q = params.quad
                                val pts = listOf(
                                    Offset(q.topLeft.x * w, q.topLeft.y * h),
                                    Offset(q.topRight.x * w, q.topRight.y * h),
                                    Offset(q.bottomRight.x * w, q.bottomRight.y * h),
                                    Offset(q.bottomLeft.x * w, q.bottomLeft.y * h),
                                )
                                val path = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    lineTo(pts[1].x, pts[1].y)
                                    lineTo(pts[2].x, pts[2].y)
                                    lineTo(pts[3].x, pts[3].y)
                                    close()
                                }
                                drawPath(path, Color(0xFF38BDF8), style = Stroke(width = 4f))
                                pts.forEach { pt ->
                                    drawCircle(Color.White, radius = 16f, center = pt)
                                    drawCircle(Color(0xFF2563EB), radius = 11f, center = pt)
                                }
                            }
                        }
                    }
                }

                // Press-and-hold Before/After comparison pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isComparingOriginal = true
                                    tryAwaitRelease()
                                    isComparingOriginal = false
                                },
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Compare, contentDescription = "Hold to compare with original", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isComparingOriginal) "Original" else "Hold Compare", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Tool Tabs
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Crop") }, icon = { Icon(Icons.Outlined.Crop, null) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Filters") }, icon = { Icon(Icons.Outlined.AutoFixHigh, null) })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Adjust") }, icon = { Icon(Icons.Outlined.Tune, null) })
                Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text("Rotate") }, icon = { Icon(Icons.Outlined.RotateRight, null) })
            }

            // Tab Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(ChartisSpacing.md),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    0 -> {
                        Text("Drag the 4 blue corner handles to correct perspective.", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                originalPreview?.let { orig ->
                                    pushParams(params.copy(quad = DocumentEdgeDetector.detectFromBitmap(orig)))
                                }
                            }) {
                                Icon(Icons.Outlined.Crop, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Auto-detect edges")
                            }
                            TextButton(onClick = { pushParams(params.copy(quad = EdgeQuad.FULL)) }) {
                                Icon(Icons.Outlined.CropFree, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Full frame")
                            }
                        }
                    }
                    1 -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                        ) {
                            items(FilterMode.entries) { mode ->
                                FilterChip(
                                    selected = params.filterMode == mode,
                                    onClick = { pushParams(params.copy(filterMode = mode)) },
                                    label = { Text(mode.label) },
                                )
                            }
                        }
                        if (params.filterMode == FilterMode.BLACK_AND_WHITE) {
                            LabeledSlider("Adaptive B&W threshold", params.bwThresholdBias, 0.04f..0.32f) {
                                params = params.copy(bwThresholdBias = it)
                            }
                        }
                    }
                    2 -> {
                        LabeledSlider("Brightness", params.brightness, -0.5f..0.5f) { params = params.copy(brightness = it) }
                        LabeledSlider("Contrast", params.contrast, 0.6f..2.0f) { params = params.copy(contrast = it) }
                        LabeledSlider("Exposure", params.exposure, -0.8f..0.8f) { params = params.copy(exposure = it) }
                        LabeledSlider("Highlights", params.highlights, -0.8f..0.8f) { params = params.copy(highlights = it) }
                        LabeledSlider("Shadows", params.shadows, -0.8f..0.8f) { params = params.copy(shadows = it) }
                        LabeledSlider("Sharpen", params.sharpen, 0f..0.9f) { params = params.copy(sharpen = it) }
                        LabeledSlider("Denoise", params.denoise, 0f..0.7f) { params = params.copy(denoise = it) }
                    }
                    3 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            TextButton(onClick = {
                                pushParams(params.copy(rotationDegrees = (params.rotationDegrees + 270) % 360))
                            }) {
                                Icon(Icons.Outlined.RotateLeft, null)
                                Spacer(Modifier.width(4.dp))
                                Text("90° Left")
                            }
                            TextButton(onClick = {
                                pushParams(params.copy(rotationDegrees = (params.rotationDegrees + 90) % 360))
                            }) {
                                Icon(Icons.Outlined.RotateRight, null)
                                Spacer(Modifier.width(4.dp))
                                Text("90° Right")
                            }
                            TextButton(onClick = {
                                pushParams(params.copy(flipHorizontal = !params.flipHorizontal))
                            }) {
                                Icon(Icons.Outlined.Flip, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Flip H")
                            }
                        }
                        LabeledSlider("Straighten (${"%.1f".format(params.fineAngleDegrees)}°)", params.fineAngleDegrees, -15f..15f) {
                            params = params.copy(fineAngleDegrees = it)
                        }
                    }
                }
            }

            // Bottom Apply Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ChartisSpacing.lg, vertical = ChartisSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
            ) {
                TextButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val updated = withContext(Dispatchers.IO) {
                                val fullOrig = ImageToolkit.decodeSafely(File(page.originalImagePath), maxDimension = 2400)
                                val outBmp = ImageEnhancer.processPage(fullOrig, params, maxDimension = 2400)
                                File(page.processedImagePath).outputStream().use {
                                    outBmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
                                }
                                if (outBmp !== fullOrig) outBmp.recycle()
                                fullOrig.recycle()
                                page.copy(enhanceParams = params)
                            }
                            isSaving = false
                            onSave(updated)
                        }
                    },
                    modifier = Modifier.weight(2f),
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Changes")
                }
            }
        }
    }

    if (isSaving) {
        ProgressDialog(title = "Applying enhancements", message = "Rendering full-resolution page…")
    }

    detectedBarcodes?.let { list ->
        AlertDialog(
            onDismissRequest = { detectedBarcodes = null },
            title = { Text("QR & Barcodes (${list.size})") },
            text = {
                if (list.isEmpty()) {
                    Text("No QR codes or barcodes found on this page.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { bc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bc.formatLabel, style = MaterialTheme.typography.labelSmall)
                                        Text(bc.displayValue, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    TextButton(onClick = {
                                        clipboard.setText(AnnotatedString(bc.rawValue))
                                    }) { Text("Copy") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detectedBarcodes = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onValueChange, valueRange = range)
    }
}
