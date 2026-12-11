package com.chartis.feature.scanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.FormatUtils
import com.chartis.core.common.toUserMessage
import com.chartis.core.domain.AppSettings
import com.chartis.core.domain.CapturePreset
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.SaveScanConfig
import com.chartis.core.domain.ScanDraft
import com.chartis.core.domain.ScanDraftPage
import com.chartis.core.pdf.PdfPageOrientation
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ConfirmDestructiveDialog
import com.chartis.core.ui.EmptyStateView
import com.chartis.core.ui.ErrorBanner
import com.chartis.core.ui.ProgressDialog
import com.chartis.core.vision.DocumentEdgeDetector
import com.chartis.core.vision.EdgeQuad
import com.chartis.core.vision.EnhanceParams
import com.chartis.core.vision.FilterMode
import com.chartis.core.vision.FrameDetectionResult
import com.chartis.core.vision.ImageEnhancer
import com.chartis.core.vision.ImageToolkit
import com.chartis.core.vision.PerspectiveWarper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    repository: DocumentRepository,
    resumeDraftId: String?,
    onClose: () -> Unit,
    onEditPage: (pageIndex: Int, page: ScanDraftPage, onUpdated: (ScanDraftPage) -> Unit) -> Unit,
    onSavedDocument: (docId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by repository.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
    val latestDraft by repository.observeLatestDraft().collectAsStateWithLifecycle(initialValue = null)

    val draftId = remember(resumeDraftId) { resumeDraftId ?: UUID.randomUUID().toString() }
    val pages = remember { mutableStateListOf<ScanDraftPage>() }
    var preset by remember { mutableStateOf(CapturePreset.DOCUMENT) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var retakeIndex by remember { mutableStateOf<Int?>(null) }
    var loadedDraftOnce by remember { mutableStateOf(false) }

    LaunchedEffect(resumeDraftId, latestDraft) {
        if (!loadedDraftOnce && resumeDraftId != null && latestDraft != null && latestDraft!!.id == resumeDraftId) {
            loadedDraftOnce = true
            preset = latestDraft!!.preset
            pageSize = latestDraft!!.pageSize
            pages.clear()
            pages.addAll(latestDraft!!.pages)
        }
    }

    fun persistDraftNow() {
        val snapshot = pages.toList()
        scope.launch {
            if (snapshot.isEmpty()) {
                repository.clearDraft(draftId)
            } else {
                repository.saveDraft(ScanDraft(draftId, preset, snapshot, pageSize, System.currentTimeMillis()))
            }
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var useFrontCamera by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var timerSeconds by remember { mutableIntStateOf(0) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var exposureStep by remember { mutableFloatStateOf(0f) }
    var showExposureBar by remember { mutableStateOf(false) }

    var detection by remember { mutableStateOf<FrameDetectionResult?>(null) }
    var smoothedQuad by remember { mutableStateOf<EdgeQuad?>(null) }
    var stableFramesCount by remember { mutableIntStateOf(0) }
    var lastAutoCaptureAt by remember { mutableStateOf(0L) }
    var isCapturing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var saveProgress by remember { mutableStateOf<Pair<Float, String>?>(null) }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraControlRef by remember { mutableStateOf<Camera?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    BackHandler {
        when {
            showSaveDialog -> showSaveDialog = false
            showWorkspaceSheet -> showWorkspaceSheet = false
            pages.isNotEmpty() -> showDiscardDialog = true
            else -> onClose()
        }
    }

    fun playCaptureFeedback() {
        if (settings.captureHapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
        if (settings.captureSoundEnabled) {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_SYSTEM, 65)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            }
        }
    }

    suspend fun ingestCapturedFile(rawFile: File, detectedQuad: EdgeQuad?) {
        withContext(Dispatchers.IO) {
            val pageId = UUID.randomUUID().toString()
            val origFile = repository.fileRepo.newDraftPageFile(draftId, "${pageId}_orig")
            val procFile = repository.fileRepo.newDraftPageFile(draftId, pageId)
            val decoded = ImageToolkit.decodeSafely(rawFile, 2400)
            origFile.outputStream().use { decoded.compress(Bitmap.CompressFormat.JPEG, 95, it) }

            val quad = detectedQuad ?: DocumentEdgeDetector.detectFromBitmap(decoded)
            val params = EnhanceParams(quad = quad, filterMode = preset.defaultFilter)
            val enhanced = ImageEnhancer.processPage(decoded, params, 2200)
            procFile.outputStream().use { enhanced.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (enhanced !== decoded) enhanced.recycle()
            decoded.recycle()
            rawFile.delete()

            val newPage = ScanDraftPage(
                pageId = pageId,
                originalImagePath = origFile.absolutePath,
                processedImagePath = procFile.absolutePath,
                enhanceParams = params,
            )
            withContext(Dispatchers.Main) {
                val rIdx = retakeIndex
                if (rIdx != null && rIdx in pages.indices) {
                    pages[rIdx] = newPage
                    retakeIndex = null
                } else {
                    pages.add(newPage)
                }
                persistDraftNow()
            }
        }
    }

    fun triggerCapture() {
        val cap = imageCapture ?: run {
            errorMsg = "Camera is not ready yet."
            return
        }
        if (isCapturing) return
        scope.launch {
            if (timerSeconds > 0 && countdownRemaining == 0) {
                for (t in timerSeconds downTo 1) {
                    countdownRemaining = t
                    delay(1000)
                }
                countdownRemaining = 0
            }
            isCapturing = true
            val tmpFile = repository.tempCleanup.createTempFile("cam_", ".jpg")
            val outputOpts = ImageCapture.OutputFileOptions.Builder(tmpFile).build()
            cap.takePicture(
                outputOpts,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        playCaptureFeedback()
                        val quadSnap = smoothedQuad
                        scope.launch {
                            runCatching { ingestCapturedFile(tmpFile, quadSnap) }
                                .onFailure { errorMsg = it.toUserMessage() }
                            isCapturing = false
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        tmpFile.delete()
                        errorMsg = "Capture failed: ${exception.message ?: "camera error"}"
                        isCapturing = false
                    }
                },
            )
        }
    }

    // Gallery import directly into scan workspace
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isCapturing = true
                for (uri in uris) {
                    val staged = repository.safManager.stageImportFromUri(uri, repository.tempCleanup.processingTempDir)
                    staged.onSuccess { meta ->
                        runCatching { ingestCapturedFile(meta.tempFile, null) }
                            .onFailure { errorMsg = it.toUserMessage() }
                    }.onFailure { errorMsg = it.toUserMessage() }
                }
                isCapturing = false
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (retakeIndex != null) "Retake page ${retakeIndex!! + 1}" else preset.label)
                        if (preset.promptTwoSides) {
                            Text(
                                if (pages.isEmpty()) "Step 1: Capture Front side" else if (pages.size == 1) "Step 2: Capture Back side" else "${pages.size} side(s) captured",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (pages.isNotEmpty()) showDiscardDialog = true else onClose()
                    }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close scanner")
                    }
                },
                actions = {
                    if (hasCameraPermission) {
                        IconButton(onClick = {
                            torchEnabled = !torchEnabled
                            cameraControlRef?.cameraControl?.enableTorch(torchEnabled)
                        }) {
                            Icon(
                                if (torchEnabled) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                                contentDescription = if (torchEnabled) "Turn off flash torch" else "Turn on flash torch",
                            )
                        }
                        IconButton(onClick = {
                            timerSeconds = when (timerSeconds) {
                                0 -> 3
                                3 -> 5
                                else -> 0
                            }
                        }) {
                            Icon(Icons.Outlined.Timer, contentDescription = "Timer: ${timerSeconds}s")
                        }
                        IconButton(onClick = { showExposureBar = !showExposureBar }) {
                            Icon(Icons.Outlined.Exposure, contentDescription = "Exposure adjustment")
                        }
                        IconButton(onClick = { useFrontCamera = !useFrontCamera }) {
                            Icon(Icons.Outlined.Cameraswitch, contentDescription = "Switch camera")
                        }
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
                ErrorBanner(
                    message = msg,
                    onDismiss = { errorMsg = null },
                    modifier = Modifier.padding(ChartisSpacing.sm),
                )
            }

            if (!hasCameraPermission) {
                EmptyStateView(
                    icon = Icons.Outlined.PhotoCamera,
                    title = "Camera permission needed to scan",
                    subtitle = "Chartis uses the camera locally for live document edge detection and capture. Nothing leaves your device.",
                    actionLabel = if (permissionDeniedOnce) "Open App Settings" else "Grant Camera Access",
                    onAction = {
                        if (permissionDeniedOnce) {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                },
                            )
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(ChartisSpacing.lg),
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import from Gallery instead")
                }
            } else {
                // Camera viewfinder + edge detection overlay
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                ) {
                    val previewView = remember {
                        PreviewView(context).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FIT_CENTER
                        }
                    }

                    LaunchedEffect(useFrontCamera) {
                        val providerFuture = ProcessCameraProvider.getInstance(context)
                        val provider = withContext(Dispatchers.Main) { providerFuture.get() }
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .build()
                        val analyzer = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                    try {
                                        val plane = imageProxy.planes[0]
                                        val buf = plane.buffer
                                        val bytes = ByteArray(buf.remaining())
                                        buf.get(bytes)
                                        val res = DocumentEdgeDetector.analyzeLumaFrame(
                                            luma = bytes,
                                            width = imageProxy.width,
                                            height = imageProxy.height,
                                            rowStride = plane.rowStride,
                                            rotationDegrees = imageProxy.imageInfo.rotationDegrees,
                                        )
                                        val prev = smoothedQuad
                                        val nextQuad = res.quad?.let { q ->
                                            if (prev == null) q else lerpQuad(prev, q, 0.35f)
                                        }
                                        val isStableMove = prev != null && nextQuad != null && quadDelta(prev, nextQuad) < 0.025f
                                        detection = res
                                        smoothedQuad = nextQuad
                                        if (autoCaptureEnabled &&
                                            nextQuad != null &&
                                            res.confidence >= 0.42f &&
                                            !res.isBlurry &&
                                            !res.isLowLight &&
                                            !res.isGlare &&
                                            isStableMove
                                        ) {
                                            stableFramesCount++
                                            val now = System.currentTimeMillis()
                                            if (stableFramesCount >= 4 && now - lastAutoCaptureAt > 2500L && !isCapturing) {
                                                lastAutoCaptureAt = now
                                                stableFramesCount = 0
                                                ContextCompat.getMainExecutor(context).execute {
                                                    triggerCapture()
                                                }
                                            }
                                        } else {
                                            stableFramesCount = 0
                                        }
                                    } finally {
                                        imageProxy.close()
                                    }
                                }
                            }

                        val selector = if (useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        runCatching {
                            provider.unbindAll()
                            val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analyzer)
                            imageCapture = capture
                            cameraControlRef = cam
                            cam.cameraControl.enableTorch(torchEnabled)
                        }.onFailure {
                            errorMsg = "Camera unavailable: ${it.message}"
                        }
                    }

                    AndroidView(
                        factory = {
                            previewView.setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val factory = previewView.meteringPointFactory
                                    val pt = factory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(pt).build()
                                    cameraControlRef?.cameraControl?.startFocusAndMetering(action)
                                    v.performClick()
                                }
                                true
                            }
                            previewView
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Document Quad Overlay
                    val activeQuad = smoothedQuad
                    if (activeQuad != null) {
                        val strokeColor = if (detection?.isBlurry == true || detection?.isGlare == true) {
                            Color(0xFFF59E0B)
                        } else {
                            Color(0xFF38BDF8)
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val pts = listOf(
                                Offset(activeQuad.topLeft.x * w, activeQuad.topLeft.y * h),
                                Offset(activeQuad.topRight.x * w, activeQuad.topRight.y * h),
                                Offset(activeQuad.bottomRight.x * w, activeQuad.bottomRight.y * h),
                                Offset(activeQuad.bottomLeft.x * w, activeQuad.bottomLeft.y * h),
                            )
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            drawPath(path, color = strokeColor.copy(alpha = 0.14f))
                            drawPath(path, color = strokeColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
                            pts.forEach { drawCircle(strokeColor, radius = 10f, center = it) }
                        }
                    }

                    // Top guidance chip & timer indicator
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        detection?.guidanceHint?.let { hint ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                            ) {
                                Text(
                                    text = hint,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                        if (countdownRemaining > 0) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                Text(
                                    text = "$countdownRemaining",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }

                    if (showExposureBar) {
                        val range = cameraControlRef?.cameraInfo?.exposureState?.exposureCompensationRange
                        if (range != null && range.lower < range.upper) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Exp", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                    Slider(
                                        value = exposureStep,
                                        onValueChange = {
                                            exposureStep = it
                                            val idx = it.toInt().coerceIn(range.lower, range.upper)
                                            cameraControlRef?.cameraControl?.setExposureCompensationIndex(idx)
                                        },
                                        valueRange = range.lower.toFloat()..range.upper.toFloat(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Preset selector row
            LazyRow(
                contentPadding = PaddingValues(horizontal = ChartisSpacing.md, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(CapturePreset.entries) { item ->
                    FilterChip(
                        selected = preset == item,
                        onClick = {
                            preset = item
                            pageSize = item.defaultPageSize
                            autoCaptureEnabled = item.autoCaptureDefault
                        },
                        label = { Text(item.label) },
                    )
                }
            }

            // Multi-page thumbnail strip if pages captured
            if (pages.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ChartisSpacing.md, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pages) { idx, page ->
                        Box(
                            modifier = Modifier
                                .size(54.dp, 70.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                .clickable {
                                    onEditPage(idx, page) { updated ->
                                        pages[idx] = updated
                                        persistDraftNow()
                                    }
                                },
                        ) {
                            AsyncImage(
                                model = File(page.processedImagePath),
                                contentDescription = "Scanned page ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }

            // Bottom shutter & action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ChartisSpacing.sm, vertical = ChartisSpacing.md),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Add pages from gallery")
                    }
                    Text("Import", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { autoCaptureEnabled = !autoCaptureEnabled },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Outlined.AutoAwesome,
                            contentDescription = if (autoCaptureEnabled) "Disable auto capture" else "Enable auto capture",
                            tint = if (autoCaptureEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        if (autoCaptureEnabled) "Auto" else "Manual",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                // Shutter Button
                Surface(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(4.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable(enabled = hasCameraPermission && !isCapturing) { triggerCapture() },
                    color = if (isCapturing) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.PhotoCamera,
                            contentDescription = "Capture page",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                FilledTonalButton(
                    enabled = pages.isNotEmpty(),
                    onClick = { showWorkspaceSheet = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text("Pages (${pages.size})", maxLines = 1, softWrap = false)
                }

                Button(
                    enabled = pages.isNotEmpty() && !isCapturing,
                    onClick = { showSaveDialog = true },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", maxLines = 1, softWrap = false)
                }
            }
        }
    }

    // Multi-Page Workspace Bottom Sheet (Reorder, Retake, Duplicate, Rotate, Split, Delete, Batch Filter)
    if (showWorkspaceSheet) {
        val selectedIndices = remember { mutableStateListOf<Int>() }
        ModalBottomSheet(onDismissRequest = { showWorkspaceSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Scan workspace (${pages.size} page(s))", style = MaterialTheme.typography.titleLarge)
                    if (selectedIndices.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                for (i in selectedIndices.toList()) {
                                    if (i !in pages.indices) continue
                                    val p = pages[i]
                                    val updatedParams = p.enhanceParams.copy(filterMode = FilterMode.MAGIC_DOCUMENT)
                                    val bmp = ImageToolkit.decodeSafely(File(p.originalImagePath), 2200)
                                    val out = ImageEnhancer.processPage(bmp, updatedParams, 2200)
                                    File(p.processedImagePath).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                    if (out !== bmp) out.recycle()
                                    bmp.recycle()
                                    withContext(Dispatchers.Main) {
                                        pages[i] = p.copy(enhanceParams = updatedParams)
                                    }
                                }
                                persistDraftNow()
                                withContext(Dispatchers.Main) { selectedIndices.clear() }
                            }
                        }) {
                            Text("Magic Doc (${selectedIndices.size})")
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
                ) {
                    itemsIndexed(pages) { index, page ->
                        val isSel = index in selectedIndices
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier.border(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(12.dp),
                            ),
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            showWorkspaceSheet = false
                                            onEditPage(index, page) { updated ->
                                                pages[index] = updated
                                                persistDraftNow()
                                            }
                                        },
                                ) {
                                    AsyncImage(
                                        model = File(page.processedImagePath),
                                        contentDescription = "Page ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                    Checkbox(
                                        checked = isSel,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedIndices.add(index) else selectedIndices.remove(index)
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            val item = pages.removeAt(index)
                                            pages.add(index - 1, item)
                                            persistDraftNow()
                                        },
                                    ) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Move left") }
                                    IconButton(
                                        enabled = index < pages.lastIndex,
                                        onClick = {
                                            val item = pages.removeAt(index)
                                            pages.add(index + 1, item)
                                            persistDraftNow()
                                        },
                                    ) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Move right") }
                                    IconButton(onClick = {
                                        retakeIndex = index
                                        showWorkspaceSheet = false
                                    }) { Icon(Icons.Outlined.Refresh, contentDescription = "Retake page") }
                                    IconButton(onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val p = pages[index]
                                            val newParams = p.enhanceParams.copy(rotationDegrees = (p.enhanceParams.rotationDegrees + 90) % 360)
                                            val bmp = ImageToolkit.decodeSafely(File(p.originalImagePath), 2200)
                                            val out = ImageEnhancer.processPage(bmp, newParams, 2200)
                                            File(p.processedImagePath).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                            if (out !== bmp) out.recycle()
                                            bmp.recycle()
                                            withContext(Dispatchers.Main) {
                                                pages[index] = p.copy(enhanceParams = newParams)
                                                persistDraftNow()
                                            }
                                        }
                                    }) { Icon(Icons.Outlined.RotateRight, contentDescription = "Rotate page") }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val p = pages[index]
                                            val copyId = UUID.randomUUID().toString()
                                            val copyOrig = repository.fileRepo.newDraftPageFile(draftId, "${copyId}_orig")
                                            val copyProc = repository.fileRepo.newDraftPageFile(draftId, copyId)
                                            File(p.originalImagePath).copyTo(copyOrig, true)
                                            File(p.processedImagePath).copyTo(copyProc, true)
                                            withContext(Dispatchers.Main) {
                                                pages.add(index + 1, p.copy(pageId = copyId, originalImagePath = copyOrig.absolutePath, processedImagePath = copyProc.absolutePath))
                                                persistDraftNow()
                                            }
                                        }
                                    }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate page") }
                                    IconButton(onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val p = pages[index]
                                            val bmp = ImageToolkit.decodeSafely(File(p.processedImagePath), 2200)
                                            val (left, right) = PerspectiveWarper.splitBookSpread(bmp)
                                            bmp.recycle()
                                            val leftId = UUID.randomUUID().toString()
                                            val rightId = UUID.randomUUID().toString()
                                            val lf = repository.fileRepo.newDraftPageFile(draftId, leftId)
                                            val rf = repository.fileRepo.newDraftPageFile(draftId, rightId)
                                            lf.outputStream().use { left.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                            rf.outputStream().use { right.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                            left.recycle()
                                            right.recycle()
                                            withContext(Dispatchers.Main) {
                                                pages[index] = ScanDraftPage(leftId, lf.absolutePath, lf.absolutePath, EnhanceParams(filterMode = FilterMode.ORIGINAL))
                                                pages.add(index + 1, ScanDraftPage(rightId, rf.absolutePath, rf.absolutePath, EnhanceParams(filterMode = FilterMode.ORIGINAL)))
                                                persistDraftNow()
                                            }
                                        }
                                    }) { Icon(Icons.Outlined.VerticalSplit, contentDescription = "Split spread into two pages") }
                                    IconButton(onClick = {
                                        pages.removeAt(index)
                                        persistDraftNow()
                                    }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete page") }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showWorkspaceSheet = false
                        showSaveDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = pages.isNotEmpty(),
                ) {
                    Text("Continue to Save (${pages.size} page(s))")
                }
            }
        }
    }

    // Save & Export Step Dialog
    if (showSaveDialog) {
        val defaultTitle = remember(preset) {
            FormatUtils.formatFromTemplate(
                template = settings.defaultNamingTemplate,
                documentType = preset.defaultCategory.label,
                epochMillis = System.currentTimeMillis(),
                titleOrMerchant = preset.label,
                datePattern = settings.defaultDatePattern,
            )
        }
        var docTitle by remember { mutableStateOf(defaultTitle) }
        var selectedFolderId by remember { mutableStateOf<String?>(null) }
        var selectedPageSize by remember { mutableStateOf(pageSize) }
        var selectedOrientation by remember { mutableStateOf(PdfPageOrientation.AUTO) }
        var searchablePdf by remember { mutableStateOf(settings.createSearchablePdfByDefault) }
        var runOcrNow by remember { mutableStateOf(true) }
        var exportImagesOnly by remember { mutableStateOf(false) }
        var quality by remember { mutableIntStateOf(settings.defaultExportQuality) }

        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save document (${pages.size} page(s))") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
                ) {
                    OutlinedTextField(
                        value = docTitle,
                        onValueChange = { docTitle = it },
                        label = { Text("Document name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Destination: App Library (Inbox${selectedFolderId?.let { id -> folders.firstOrNull { it.id == id }?.let { " -> ${it.name}" } } ?: ""})", style = MaterialTheme.typography.labelSmall)
                    if (folders.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedFolderId == null,
                                    onClick = { selectedFolderId = null },
                                    label = { Text("Inbox") },
                                )
                            }
                            items(folders, key = { it.id }) { folder ->
                                FilterChip(
                                    selected = selectedFolderId == folder.id,
                                    onClick = { selectedFolderId = folder.id },
                                    label = { Text(folder.name) },
                                )
                            }
                        }
                    }

                    Text("Output format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !exportImagesOnly && searchablePdf,
                            onClick = { exportImagesOnly = false; searchablePdf = true },
                            label = { Text("Searchable PDF") },
                        )
                        FilterChip(
                            selected = !exportImagesOnly && !searchablePdf,
                            onClick = { exportImagesOnly = false; searchablePdf = false },
                            label = { Text("Image PDF") },
                        )
                        if (pages.size == 1) {
                            FilterChip(
                                selected = exportImagesOnly,
                                onClick = { exportImagesOnly = true },
                                label = { Text("JPEG") },
                            )
                        }
                    }

                    if (!exportImagesOnly) {
                        Text("Page size", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(PdfPageSize.entries) { sz ->
                                FilterChip(
                                    selected = selectedPageSize == sz,
                                    onClick = { selectedPageSize = sz },
                                    label = { Text(sz.name) },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Run offline OCR now", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = runOcrNow, onCheckedChange = { runOcrNow = it })
                    }

                    Text("Quality: $quality%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = quality.toFloat(),
                        onValueChange = { quality = it.toInt() },
                        valueRange = 45f..95f,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showSaveDialog = false
                    scope.launch {
                        saveProgress = 0.05f to "Preparing pages…"
                        val res = repository.saveScanSession(
                            pages = pages.toList(),
                            config = SaveScanConfig(
                                title = docTitle,
                                folderId = selectedFolderId,
                                pageSize = selectedPageSize,
                                orientation = selectedOrientation,
                                jpegQuality = quality,
                                searchablePdf = searchablePdf,
                                runOcrNow = runOcrNow,
                                ocrLanguage = settings.defaultOcrLanguage,
                                exportAsImagesOnly = exportImagesOnly,
                                categoryHint = preset.defaultCategory,
                            ),
                            draftIdToClear = draftId,
                            onProgress = { p, msg -> saveProgress = p to msg },
                        )
                        saveProgress = null
                        res.onSuccess { saved ->
                            pages.clear()
                            onSavedDocument(saved.id)
                        }.onFailure { err ->
                            errorMsg = err.toUserMessage()
                        }
                    }
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Back") }
            },
        )
    }

    if (showDiscardDialog) {
        ConfirmDestructiveDialog(
            title = "Leave scanner?",
            message = "You have ${pages.size} scanned page(s). You can keep them as a local draft to resume later, or discard them.",
            confirmLabel = "Discard scan",
            onConfirm = {
                showDiscardDialog = false
                scope.launch {
                    pages.clear()
                    repository.clearDraft(draftId)
                    onClose()
                }
            },
            onDismiss = {
                showDiscardDialog = false
                persistDraftNow()
                onClose()
            },
        )
    }

    saveProgress?.let { (progress, msg) ->
        ProgressDialog(title = "Saving document", message = msg, progress = progress)
    }
}

private fun lerpQuad(a: EdgeQuad, b: EdgeQuad, t: Float): EdgeQuad = EdgeQuad(
    topLeft = com.chartis.core.vision.NormalizedPoint(a.topLeft.x + (b.topLeft.x - a.topLeft.x) * t, a.topLeft.y + (b.topLeft.y - a.topLeft.y) * t),
    topRight = com.chartis.core.vision.NormalizedPoint(a.topRight.x + (b.topRight.x - a.topRight.x) * t, a.topRight.y + (b.topRight.y - a.topRight.y) * t),
    bottomRight = com.chartis.core.vision.NormalizedPoint(a.bottomRight.x + (b.bottomRight.x - a.bottomRight.x) * t, a.bottomRight.y + (b.bottomRight.y - a.bottomRight.y) * t),
    bottomLeft = com.chartis.core.vision.NormalizedPoint(a.bottomLeft.x + (b.bottomLeft.x - a.bottomLeft.x) * t, a.bottomLeft.y + (b.bottomLeft.y - a.bottomLeft.y) * t),
)

private fun quadDelta(a: EdgeQuad, b: EdgeQuad): Float {
    return maxOf(
        abs(a.topLeft.x - b.topLeft.x) + abs(a.topLeft.y - b.topLeft.y),
        abs(a.topRight.x - b.topRight.x) + abs(a.topRight.y - b.topRight.y),
        abs(a.bottomRight.x - b.bottomRight.x) + abs(a.bottomRight.y - b.bottomRight.y),
        abs(a.bottomLeft.x - b.bottomLeft.x) + abs(a.bottomLeft.y - b.bottomLeft.y),
    )
}
