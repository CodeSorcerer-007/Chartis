package com.chartis.docscanner

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.chartis.core.common.toUserMessage
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.ScanDraftPage
import com.chartis.core.ui.ProgressDialog
import com.chartis.feature.editor.PageEditorScreen
import com.chartis.feature.home.HomeScreen
import com.chartis.feature.library.DocumentDetailsScreen
import com.chartis.feature.library.LibraryScreen
import com.chartis.feature.pdfviewer.DocumentViewerScreen
import com.chartis.feature.scanner.ScannerScreen
import com.chartis.feature.search.SearchScreen
import com.chartis.feature.settings.SettingsScreen
import com.chartis.feature.settings.VaultScreen
import com.chartis.feature.tools.ToolsScreen
import kotlinx.coroutines.launch

enum class PrimaryTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
    LIBRARY("Library", Icons.Outlined.FolderCopy),
    SCAN("Scan", Icons.Outlined.DocumentScanner),
    TOOLS("Tools", Icons.Outlined.Build),
    SETTINGS("Settings", Icons.Outlined.Settings),
}

sealed interface AppOverlayRoute {
    data class Scanner(val resumeDraftId: String? = null) : AppOverlayRoute
    data class PageEditor(
        val pageIndex: Int,
        val page: ScanDraftPage,
        val onUpdated: (ScanDraftPage) -> Unit,
    ) : AppOverlayRoute
    data class Viewer(val documentId: String, val pageIndex: Int = 0) : AppOverlayRoute
    data class Details(val documentId: String) : AppOverlayRoute
    data object Search : AppOverlayRoute
    data object Vault : AppOverlayRoute
}

@Composable
fun ChartisAppShell(
    repository: DocumentRepository,
    widthSizeClass: WindowWidthSizeClass,
    launchRequest: LaunchRequest?,
    onConsumeLaunchRequest: () -> Unit,
    onSetWindowSecure: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(PrimaryTab.HOME) }
    var libraryInitialFolderId by remember { mutableStateOf<String?>(null) }
    var pendingToolId by remember { mutableStateOf<String?>(null) }
    val overlayStack = remember { mutableStateListOf<AppOverlayRoute>() }

    var importingMessage by remember { mutableStateOf<String?>(null) }
    var duplicateWarningInfo by remember { mutableStateOf<String?>(null) }

    fun pushRoute(route: AppOverlayRoute) {
        overlayStack.add(route)
    }

    fun popRoute() {
        if (overlayStack.isNotEmpty()) overlayStack.removeAt(overlayStack.lastIndex)
    }

    val currentOverlay = overlayStack.lastOrNull()

    // Secure screen capture protection while inside Vault or viewing Vault documents
    LaunchedEffect(currentOverlay) {
        val secure = when (currentOverlay) {
            is AppOverlayRoute.Vault -> true
            is AppOverlayRoute.Viewer -> repository.getDocumentOnce(currentOverlay.documentId)?.isInVault == true
            is AppOverlayRoute.Details -> repository.getDocumentOnce(currentOverlay.documentId)?.isInVault == true
            else -> false
        }
        onSetWindowSecure(secure)
    }

    val fileImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                importingMessage = "Importing ${uris.size} file(s)…"
                var lastId: String? = null
                val dupTitles = mutableListOf<String>()
                var failedMsg: String? = null
                for (uri in uris) {
                    repository.importUri(uri)
                        .onSuccess { outcome ->
                            lastId = outcome.document.id
                            if (outcome.duplicateWarnings.isNotEmpty()) {
                                dupTitles += "${outcome.document.title} (matches ${outcome.duplicateWarnings.first().title})"
                            }
                        }
                        .onFailure { failedMsg = it.toUserMessage() }
                }
                importingMessage = null
                if (dupTitles.isNotEmpty()) {
                    duplicateWarningInfo = "Imported with possible duplicate(s) already in library:\n${dupTitles.joinToString("\n")}"
                }
                if (failedMsg != null) {
                    snackbarHostState.showSnackbar(failedMsg)
                } else if (lastId != null && uris.size == 1) {
                    pushRoute(AppOverlayRoute.Viewer(lastId!!))
                } else if (uris.size > 1) {
                    snackbarHostState.showSnackbar("Imported ${uris.size} files into Library.")
                }
            }
        }
    }

    val galleryImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                importingMessage = "Importing ${uris.size} image(s)…"
                var lastId: String? = null
                for (uri in uris) {
                    repository.importUri(uri).onSuccess { lastId = it.document.id }
                }
                importingMessage = null
                if (lastId != null && uris.size == 1) {
                    pushRoute(AppOverlayRoute.Viewer(lastId!!))
                } else if (uris.isNotEmpty()) {
                    snackbarHostState.showSnackbar("Imported ${uris.size} image(s) into Library.")
                }
            }
        }
    }

    LaunchedEffect(launchRequest) {
        when (launchRequest) {
            LaunchRequest.OpenScanner -> {
                pushRoute(AppOverlayRoute.Scanner())
                onConsumeLaunchRequest()
            }
            LaunchRequest.OpenImportPicker -> {
                fileImportLauncher.launch(arrayOf("*/*"))
                onConsumeLaunchRequest()
            }
            LaunchRequest.OpenSearch -> {
                pushRoute(AppOverlayRoute.Search)
                onConsumeLaunchRequest()
            }
            is LaunchRequest.OpenDocumentId -> {
                pushRoute(AppOverlayRoute.Viewer(launchRequest.docId))
                onConsumeLaunchRequest()
            }
            is LaunchRequest.ImportIncomingUris -> {
                importingMessage = "Importing shared file(s)…"
                var firstId: String? = null
                for (uri in launchRequest.uris) {
                    repository.importUri(uri).onSuccess { if (firstId == null) firstId = it.document.id }
                }
                importingMessage = null
                if (firstId != null) pushRoute(AppOverlayRoute.Viewer(firstId!!))
                onConsumeLaunchRequest()
            }
            null -> {}
        }
    }

    BackHandler(enabled = overlayStack.isNotEmpty() || activeTab != PrimaryTab.HOME) {
        if (overlayStack.isNotEmpty()) {
            popRoute()
        } else if (activeTab != PrimaryTab.HOME) {
            activeTab = PrimaryTab.HOME
        }
    }

    if (currentOverlay != null) {
        when (currentOverlay) {
            is AppOverlayRoute.Scanner -> ScannerScreen(
                repository = repository,
                resumeDraftId = currentOverlay.resumeDraftId,
                onClose = ::popRoute,
                onEditPage = { idx, page, onUpdated ->
                    pushRoute(AppOverlayRoute.PageEditor(idx, page, onUpdated))
                },
                onSavedDocument = { docId ->
                    popRoute()
                    pushRoute(AppOverlayRoute.Viewer(docId))
                },
            )
            is AppOverlayRoute.PageEditor -> PageEditorScreen(
                repository = repository,
                page = currentOverlay.page,
                pageNumber = currentOverlay.pageIndex + 1,
                onBack = ::popRoute,
                onSave = { updated ->
                    currentOverlay.onUpdated(updated)
                    popRoute()
                },
            )
            is AppOverlayRoute.Viewer -> DocumentViewerScreen(
                repository = repository,
                documentId = currentOverlay.documentId,
                initialPageIndex = currentOverlay.pageIndex,
                onBack = ::popRoute,
                onOpenDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
                onOpenNewDocument = { newDocId ->
                    popRoute()
                    pushRoute(AppOverlayRoute.Viewer(newDocId))
                },
            )
            is AppOverlayRoute.Details -> DocumentDetailsScreen(
                repository = repository,
                documentId = currentOverlay.documentId,
                onBack = ::popRoute,
                onOpenDocument = { doc -> pushRoute(AppOverlayRoute.Viewer(doc.id)) },
                onNavigateVault = { pushRoute(AppOverlayRoute.Vault) },
            )
            AppOverlayRoute.Search -> SearchScreen(
                repository = repository,
                onBack = ::popRoute,
                onOpenDocumentMatch = { docId, pageIdx -> pushRoute(AppOverlayRoute.Viewer(docId, pageIdx)) },
                onOpenDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
            )
            AppOverlayRoute.Vault -> VaultScreen(
                repository = repository,
                onBack = ::popRoute,
                onOpenDocument = { doc -> pushRoute(AppOverlayRoute.Viewer(doc.id)) },
                onOpenDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
            )
        }
    } else {
        val useRail = widthSizeClass != WindowWidthSizeClass.Compact
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        PrimaryTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = {
                                    if (tab == PrimaryTab.SCAN) {
                                        pushRoute(AppOverlayRoute.Scanner())
                                    } else {
                                        activeTab = tab
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                if (useRail) {
                    NavigationRail {
                        PrimaryTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = {
                                    if (tab == PrimaryTab.SCAN) {
                                        pushRoute(AppOverlayRoute.Scanner())
                                    } else {
                                        activeTab = tab
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        PrimaryTab.HOME -> HomeScreen(
                            repository = repository,
                            onOpenScanner = { pushRoute(AppOverlayRoute.Scanner()) },
                            onResumeDraft = { draftId -> pushRoute(AppOverlayRoute.Scanner(resumeDraftId = draftId)) },
                            onImportFiles = { fileImportLauncher.launch(arrayOf("*/*")) },
                            onImportGallery = {
                                galleryImportLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onOpenSearch = { pushRoute(AppOverlayRoute.Search) },
                            onOpenDocument = { doc -> pushRoute(AppOverlayRoute.Viewer(doc.id)) },
                            onOpenDocumentDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
                            onOpenFolder = { folderId ->
                                libraryInitialFolderId = folderId
                                activeTab = PrimaryTab.LIBRARY
                            },
                            onOpenQuickTool = { toolId ->
                                pendingToolId = toolId
                                activeTab = PrimaryTab.TOOLS
                            },
                        )
                        PrimaryTab.LIBRARY -> LibraryScreen(
                            repository = repository,
                            initialFolderId = libraryInitialFolderId,
                            onOpenDocument = { doc -> pushRoute(AppOverlayRoute.Viewer(doc.id)) },
                            onOpenDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
                            onOpenVault = { pushRoute(AppOverlayRoute.Vault) },
                        )
                        PrimaryTab.SCAN -> HomeScreen(
                            repository = repository,
                            onOpenScanner = { pushRoute(AppOverlayRoute.Scanner()) },
                            onResumeDraft = { draftId -> pushRoute(AppOverlayRoute.Scanner(resumeDraftId = draftId)) },
                            onImportFiles = { fileImportLauncher.launch(arrayOf("*/*")) },
                            onImportGallery = {
                                galleryImportLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onOpenSearch = { pushRoute(AppOverlayRoute.Search) },
                            onOpenDocument = { doc -> pushRoute(AppOverlayRoute.Viewer(doc.id)) },
                            onOpenDocumentDetails = { docId -> pushRoute(AppOverlayRoute.Details(docId)) },
                            onOpenFolder = { folderId ->
                                libraryInitialFolderId = folderId
                                activeTab = PrimaryTab.LIBRARY
                            },
                            onOpenQuickTool = { toolId ->
                                pendingToolId = toolId
                                activeTab = PrimaryTab.TOOLS
                            },
                        )
                        PrimaryTab.TOOLS -> ToolsScreen(
                            repository = repository,
                            initialToolRequest = pendingToolId,
                            onConsumeInitialTool = { pendingToolId = null },
                            onOpenDocument = { docId -> pushRoute(AppOverlayRoute.Viewer(docId)) },
                        )
                        PrimaryTab.SETTINGS -> SettingsScreen(
                            repository = repository,
                            onOpenVault = { pushRoute(AppOverlayRoute.Vault) },
                        )
                    }
                }
            }
        }
    }

    importingMessage?.let { ProgressDialog(title = "Importing", message = it) }

    duplicateWarningInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { duplicateWarningInfo = null },
            title = { Text("Possible Duplicate Detected") },
            text = { Text(info) },
            confirmButton = {
                TextButton(onClick = { duplicateWarningInfo = null }) { Text("OK") }
            },
        )
    }
}
