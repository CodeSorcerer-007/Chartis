package com.chartis.feature.library

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.FormatUtils
import com.chartis.core.common.toUserMessage
import com.chartis.core.domain.AppSettings
import com.chartis.core.domain.DocumentItem
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.DuplicateGroup
import com.chartis.core.domain.OcrStatus
import com.chartis.core.domain.SmartFolderRule
import com.chartis.core.ocr.DocumentCategory
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ConfirmDestructiveDialog
import com.chartis.core.ui.DocumentListRow
import com.chartis.core.ui.DocumentThumbnailBox
import com.chartis.core.ui.EmptyStateView
import com.chartis.core.ui.ErrorBanner
import com.chartis.core.ui.ProgressDialog
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

enum class LibraryTab(val label: String) {
    ALL("All"),
    INBOX("Inbox"),
    FOLDERS("Folders"),
    COLLECTIONS("Collections"),
    TAGS("Tags"),
    SMART("Smart"),
    FAVORITES("Favorites"),
    ARCHIVE("Archive"),
    TRASH("Trash"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: DocumentRepository,
    initialFolderId: String? = null,
    onOpenDocument: (DocumentItem) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val json = remember { Json { ignoreUnknownKeys = true } }

    var activeTab by remember { mutableStateOf(if (initialFolderId != null) LibraryTab.FOLDERS else LibraryTab.ALL) }
    var currentFolderId by remember(initialFolderId) { mutableStateOf(initialFolderId) }
    var selectedCollectionId by remember { mutableStateOf<String?>(null) }
    var selectedTagId by remember { mutableStateOf<String?>(null) }
    var selectedSmartFolderId by remember { mutableStateOf<String?>(null) }

    val allDocs by repository.observeActiveDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val inboxDocs by repository.observeInboxDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteDocs by repository.observeFavorites().collectAsStateWithLifecycle(initialValue = emptyList())
    val archivedDocs by repository.observeArchived().collectAsStateWithLifecycle(initialValue = emptyList())
    val trashedDocs by repository.observeTrashed().collectAsStateWithLifecycle(initialValue = emptyList())

    val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
    val collections by repository.observeCollections().collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by repository.observeTags().collectAsStateWithLifecycle(initialValue = emptyList())
    val smartFolders by repository.observeSmartFolders().collectAsStateWithLifecycle(initialValue = emptyList())

    val collectionDocs by (selectedCollectionId?.let { repository.observeDocumentsInCollection(it) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(initialValue = emptyList())
    val taggedDocs by (selectedTagId?.let { repository.observeDocsWithTag(it) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(initialValue = emptyList())

    val selectedBatchIds = remember { mutableStateListOf<String>() }
    var batchMode by remember { mutableStateOf(false) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var showCreateSmartFolderDialog by remember { mutableStateOf(false) }
    var duplicatesList by remember { mutableStateOf<List<DuplicateGroup>?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    val childFolders = remember(folders, currentFolderId) {
        folders.filter { it.parentId == currentFolderId }
    }
    val folderDocs = remember(allDocs, currentFolderId) {
        allDocs.filter { it.folderId == currentFolderId }
    }

    val displayedDocs = remember(
        activeTab, allDocs, inboxDocs, favoriteDocs, archivedDocs, trashedDocs,
        folderDocs, collectionDocs, taggedDocs, smartFolders, selectedSmartFolderId,
    ) {
        when (activeTab) {
            LibraryTab.ALL -> allDocs
            LibraryTab.INBOX -> inboxDocs
            LibraryTab.FOLDERS -> if (currentFolderId != null) folderDocs else emptyList()
            LibraryTab.COLLECTIONS -> if (selectedCollectionId != null) collectionDocs else emptyList()
            LibraryTab.TAGS -> if (selectedTagId != null) taggedDocs else emptyList()
            LibraryTab.SMART -> {
                val sf = smartFolders.firstOrNull { it.id == selectedSmartFolderId }
                if (sf != null) {
                    val rule = runCatching { json.decodeFromString(SmartFolderRule.serializer(), sf.ruleJson) }.getOrDefault(SmartFolderRule())
                    repository.evaluateSmartFolder(rule, allDocs, emptyMap())
                } else {
                    emptyList()
                }
            }
            LibraryTab.FAVORITES -> favoriteDocs
            LibraryTab.ARCHIVE -> archivedDocs
            LibraryTab.TRASH -> trashedDocs
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    val titleText = when {
                        batchMode -> "${selectedBatchIds.size} selected"
                        activeTab == LibraryTab.FOLDERS && currentFolderId != null ->
                            folders.firstOrNull { it.id == currentFolderId }?.name ?: "Folder"
                        else -> "Library"
                    }
                    Text(titleText)
                },
                navigationIcon = {
                    if (activeTab == LibraryTab.FOLDERS && currentFolderId != null) {
                        IconButton(onClick = {
                            val parent = folders.firstOrNull { it.id == currentFolderId }?.parentId
                            currentFolderId = parent
                        }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Up to parent folder")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenVault) {
                        Icon(Icons.Outlined.Lock, contentDescription = "Open Protected Vault")
                    }
                    IconButton(onClick = {
                        scope.launch { duplicatesList = repository.detectDuplicates() }
                    }) {
                        Icon(Icons.Outlined.FileCopy, contentDescription = "Detect duplicate documents")
                    }
                    IconButton(onClick = {
                        batchMode = !batchMode
                        if (!batchMode) selectedBatchIds.clear()
                    }) {
                        Text(if (batchMode) "Done" else "Select", style = MaterialTheme.typography.labelLarge)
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
            LazyRow(
                contentPadding = PaddingValues(horizontal = ChartisSpacing.md, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(LibraryTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label) },
                    )
                }
            }

            if (batchMode && selectedBatchIds.isNotEmpty()) {
                Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ChartisSpacing.md, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = {
                            scope.launch {
                                selectedBatchIds.forEach { repository.setArchived(it, true) }
                                selectedBatchIds.clear()
                                batchMode = false
                            }
                        }) { Text("Archive") }
                        TextButton(onClick = {
                            scope.launch {
                                selectedBatchIds.forEach { repository.moveToTrash(it) }
                                selectedBatchIds.clear()
                                batchMode = false
                            }
                        }) { Text("Trash") }
                        TextButton(onClick = {
                            scope.launch {
                                selectedBatchIds.forEach { repository.runOcrOnDocument(it) }
                                selectedBatchIds.clear()
                                batchMode = false
                            }
                        }) { Text("Run OCR") }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(ChartisSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
            ) {
                // Folders sub-header
                if (activeTab == LibraryTab.FOLDERS) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (currentFolderId == null) "Folders" else "Subfolders", style = MaterialTheme.typography.titleMedium)
                            FilledTonalButton(onClick = { showCreateFolderDialog = true }) {
                                Icon(Icons.Outlined.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Folder")
                            }
                        }
                    }
                    items(childFolders, key = { "fld_${it.id}" }) { folder ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentFolderId = folder.id },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(ChartisSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(folder.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                IconButton(onClick = { scope.launch { repository.deleteFolder(folder.id) } }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete folder")
                                }
                            }
                        }
                    }
                }

                // Collections header
                if (activeTab == LibraryTab.COLLECTIONS) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Collections", style = MaterialTheme.typography.titleMedium)
                            FilledTonalButton(onClick = { showCreateCollectionDialog = true }) {
                                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Collection")
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(collections, key = { it.id }) { col ->
                                FilterChip(
                                    selected = selectedCollectionId == col.id,
                                    onClick = { selectedCollectionId = col.id },
                                    label = { Text(col.name) },
                                )
                            }
                        }
                    }
                }

                // Tags header
                if (activeTab == LibraryTab.TAGS) {
                    item {
                        if (tags.isEmpty()) {
                            Text("No tags yet. Open a document's Details screen to add tags.", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(tags, key = { it.id }) { tag ->
                                    FilterChip(
                                        selected = selectedTagId == tag.id,
                                        onClick = { selectedTagId = tag.id },
                                        label = { Text("#${tag.name}") },
                                    )
                                }
                            }
                        }
                    }
                }

                // Smart Folders header
                if (activeTab == LibraryTab.SMART) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Smart Views", style = MaterialTheme.typography.titleMedium)
                            FilledTonalButton(onClick = { showCreateSmartFolderDialog = true }) {
                                Text("New Smart Rule")
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(smartFolders, key = { it.id }) { sf ->
                                FilterChip(
                                    selected = selectedSmartFolderId == sf.id,
                                    onClick = { selectedSmartFolderId = sf.id },
                                    label = { Text(sf.name) },
                                )
                            }
                        }
                    }
                }

                // Trash empty button
                if (activeTab == LibraryTab.TRASH && trashedDocs.isNotEmpty()) {
                    item {
                        OutlinedButton(
                            onClick = { confirmEmptyTrash = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.DeleteForever, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Empty Trash (${trashedDocs.size})")
                        }
                    }
                }

                if (displayedDocs.isEmpty() && (activeTab != LibraryTab.FOLDERS || childFolders.isEmpty())) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.FolderOpen,
                            title = "Nothing in ${activeTab.label}",
                            subtitle = "Documents you scan or import will appear here.",
                        )
                    }
                } else {
                    items(displayedDocs, key = { it.id }) { doc ->
                        val isSelected = doc.id in selectedBatchIds
                        Column {
                            DocumentListRow(
                                document = doc,
                                thumbnailFile = doc.thumbnailPath?.let { repository.fileRepo.resolveDocumentFile(it) },
                                isSelected = isSelected,
                                onClick = {
                                    if (batchMode) {
                                        if (isSelected) selectedBatchIds.remove(doc.id) else selectedBatchIds.add(doc.id)
                                    } else if (activeTab != LibraryTab.TRASH) {
                                        onOpenDocument(doc)
                                    }
                                },
                                onToggleFavorite = { scope.launch { repository.toggleFavorite(doc.id) } },
                                onMoreClick = { onOpenDetails(doc.id) },
                            )
                            if (activeTab == LibraryTab.TRASH) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { scope.launch { repository.restoreFromTrash(doc.id) } }) {
                                        Icon(Icons.Outlined.RestoreFromTrash, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Restore")
                                    }
                                    TextButton(onClick = { scope.launch { repository.permanentlyDelete(doc.id) } }) {
                                        Text("Delete permanently", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("New Folder") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true) },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    showCreateFolderDialog = false
                    scope.launch { repository.createFolder(name, currentFolderId) }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateCollectionDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateCollectionDialog = false },
            title = { Text("New Collection") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Collection name") }, singleLine = true) },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    showCreateCollectionDialog = false
                    scope.launch {
                        val c = repository.createCollection(name)
                        selectedCollectionId = c.id
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateCollectionDialog = false }) { Text("Cancel") } },
        )
    }

    if (showCreateSmartFolderDialog) {
        var name by remember { mutableStateOf("Receipts & Invoices") }
        var onlyReceipts by remember { mutableStateOf(true) }
        var onlyOcr by remember { mutableStateOf(false) }
        var onlyFav by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateSmartFolderDialog = false },
            title = { Text("Create Smart View Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Smart view name") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyReceipts, onCheckedChange = { onlyReceipts = it })
                        Text("Receipts & Invoices only")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyOcr, onCheckedChange = { onlyOcr = it })
                        Text("Has OCR text")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyFav, onCheckedChange = { onlyFav = it })
                        Text("Favorites only")
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    showCreateSmartFolderDialog = false
                    val rule = SmartFolderRule(
                        docTypes = if (onlyReceipts) listOf(DocumentCategory.RECEIPT.name, DocumentCategory.INVOICE.name) else emptyList(),
                        hasOcrOnly = onlyOcr,
                        favoritesOnly = onlyFav,
                    )
                    scope.launch { repository.createSmartFolder(name, rule) }
                }) { Text("Save Rule") }
            },
            dismissButton = { TextButton(onClick = { showCreateSmartFolderDialog = false }) { Text("Cancel") } },
        )
    }

    duplicatesList?.let { groups ->
        AlertDialog(
            onDismissRequest = { duplicatesList = null },
            title = { Text("Duplicate Check (${groups.size} group(s))") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (groups.isEmpty()) {
                        Text("No duplicate or visually identical documents detected.")
                    } else {
                        groups.forEach { grp ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(grp.reason, style = MaterialTheme.typography.labelLarge)
                                    grp.documents.forEach { d ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("${d.title} (${FormatUtils.formatBytes(d.sizeBytes)})", modifier = Modifier.weight(1f))
                                            TextButton(onClick = {
                                                duplicatesList = null
                                                onOpenDetails(d.id)
                                            }) { Text("Inspect") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { duplicatesList = null }) { Text("Close") } },
        )
    }

    if (confirmEmptyTrash) {
        ConfirmDestructiveDialog(
            title = "Empty Trash?",
            message = "Permanently delete all ${trashedDocs.size} trashed document(s)? This cannot be undone.",
            confirmLabel = "Delete All",
            onConfirm = {
                confirmEmptyTrash = false
                scope.launch { trashedDocs.forEach { repository.permanentlyDelete(it.id) } }
            },
            onDismiss = { confirmEmptyTrash = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailsScreen(
    repository: DocumentRepository,
    documentId: String,
    onBack: () -> Unit,
    onOpenDocument: (DocumentItem) -> Unit,
    onNavigateVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val doc by repository.observeDocument(documentId).collectAsStateWithLifecycle(initialValue = null)
    val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
    val docTags by repository.observeTagsForDoc(documentId).collectAsStateWithLifecycle(initialValue = emptyList())
    val collections by repository.observeCollections().collectAsStateWithLifecycle(initialValue = emptyList())
    val reminders by repository.observeRemindersForDoc(documentId).collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by repository.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())

    var editableTitle by remember(doc?.id) { mutableStateOf(doc?.title.orEmpty()) }
    var editableNotes by remember(doc?.id) { mutableStateOf(doc?.notes.orEmpty()) }
    var newTagName by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busyMsg by remember { mutableStateOf<String?>(null) }
    var confirmTrash by remember { mutableStateOf(false) }

    LaunchedEffect(doc?.id) {
        doc?.let {
            editableTitle = it.title
            editableNotes = it.notes
        }
    }

    val exportSafLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(doc?.mimeType ?: "application/pdf"),
    ) { destUri ->
        val d = doc ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            scope.launch {
                val src = repository.prepareReadableFile(d.id)
                repository.safManager.exportToSafUri(src, destUri)
                    .onSuccess { statusMessage = "Exported ${FormatUtils.formatBytes(it)} to selected location." }
                    .onFailure { errorMsg = it.toUserMessage() }
            }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val d = doc
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Document Details") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                actions = {
                    if (d != null) {
                        IconButton(onClick = { scope.launch { repository.toggleFavorite(d.id) } }) {
                            Icon(
                                if (d.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Toggle favorite",
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                repository.updateMetadata(d.id, newTitle = editableTitle, notes = editableNotes)
                                statusMessage = "Saved metadata changes."
                            }
                        }) {
                            Icon(Icons.Outlined.Save, contentDescription = "Save changes")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (d == null) {
            Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Document not found.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(ChartisSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
        ) {
            errorMsg?.let { ErrorBanner(it, onDismiss = { errorMsg = null }) }
            statusMessage?.let { msg ->
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(msg, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Header preview card
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(ChartisSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DocumentThumbnailBox(d, d.thumbnailPath?.let { repository.fileRepo.resolveDocumentFile(it) }, Modifier.size(72.dp, 96.dp))
                    Spacer(Modifier.width(ChartisSpacing.md))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${d.format.displayName} • ${d.pageCount} page(s) • ${FormatUtils.formatBytes(d.sizeBytes)}", style = MaterialTheme.typography.labelLarge)
                        Text("Created: ${FormatUtils.formatDateTime(d.createdAt)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Modified: ${FormatUtils.formatDateTime(d.modifiedAt)}", style = MaterialTheme.typography.bodyMedium)
                        if (d.originalFilePath != null) {
                            Text("Unmodified original preserved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpenDocument(d) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open")
                }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val file = repository.prepareReadableFile(d.id)
                        context.startActivity(repository.safManager.createShareIntent(file, d.mimeType, d.title))
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            // Title & Smart Naming Suggestion
            OutlinedTextField(
                value = editableTitle,
                onValueChange = { editableTitle = it },
                label = { Text("Title") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = {
                    val suggestion = FormatUtils.formatFromTemplate(
                        template = settings.defaultNamingTemplate,
                        documentType = d.category.label,
                        epochMillis = d.createdAt,
                        titleOrMerchant = d.extractedFields.merchantOrVendor ?: d.title,
                        datePattern = settings.defaultDatePattern,
                    )
                    editableTitle = suggestion
                    statusMessage = "Suggested name applied to field—tap Save icon to confirm."
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Suggest Smart Filename")
            }

            // Folder selector
            Text("Folder", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = d.folderId == null,
                        onClick = { scope.launch { repository.updateMetadata(d.id, clearFolder = true) } },
                        label = { Text("Inbox") },
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FilterChip(
                        selected = d.folderId == folder.id,
                        onClick = { scope.launch { repository.updateMetadata(d.id, folderId = folder.id) } },
                        label = { Text(folder.name) },
                    )
                }
            }

            // Collections
            if (collections.isNotEmpty()) {
                Text("Add to collection", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(collections, key = { it.id }) { col ->
                        OutlinedButton(onClick = {
                            scope.launch {
                                repository.addDocToCollection(d.id, col.id)
                                statusMessage = "Added to '${col.name}'."
                            }
                        }) { Text("+ ${col.name}") }
                    }
                }
            }

            // Tags
            Text("Tags", style = MaterialTheme.typography.titleMedium)
            if (docTags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(docTags, key = { it.id }) { tag ->
                        FilterChip(
                            selected = true,
                            onClick = { scope.launch { repository.detachTagFromDoc(d.id, tag.id) } },
                            label = { Text("#${tag.name} ×") },
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newTagName,
                    onValueChange = { newTagName = it },
                    label = { Text("Add tag") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = newTagName.isNotBlank(), onClick = {
                    scope.launch {
                        repository.createTagAndAttach(d.id, newTagName)
                        newTagName = ""
                    }
                }) { Text("Add") }
            }

            // Notes
            OutlinedTextField(
                value = editableNotes,
                onValueChange = { editableNotes = it },
                label = { Text("Notes / description") },
                modifier = Modifier.fillMaxWidth(),
            )

            // OCR & Smart Classification status
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(ChartisSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("OCR & Classification (${d.ocrStatus.label})", style = MaterialTheme.typography.titleMedium)
                    Text("Category: ${d.category.label}", style = MaterialTheme.typography.bodyMedium)
                    d.extractedFields.expiryDate?.let { Text("Detected expiry text: $it (Review before scheduling reminder)", style = MaterialTheme.typography.bodyMedium) }
                    if (d.ocrText.isNotBlank()) {
                        Text(d.ocrText.take(260), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            busyMsg = "Recognizing text offline…"
                            repository.runOcrOnDocument(d.id)
                                .onSuccess { statusMessage = "OCR updated (${it.ocrText.length} characters)." }
                                .onFailure { errorMsg = it.toUserMessage() }
                            busyMsg = null
                        }
                    }) { Text("Re-run Offline OCR") }
                }
            }

            // User-Confirmed Reminders
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(ChartisSpacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Reminders (${reminders.size})", style = MaterialTheme.typography.titleMedium)
                    reminders.forEach { rem ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${rem.title} • ${FormatUtils.formatShortDate(rem.triggerAtMillis)}", style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { scope.launch { repository.cancelReminder(rem) } }) { Text("Remove") }
                        }
                    }
                    OutlinedButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        scope.launch {
                            val in7Days = System.currentTimeMillis() + 7L * 86_400_000L
                            repository.scheduleReminder(d.id, "Review: ${d.title}", in7Days, "EXPIRY")
                            statusMessage = "Scheduled reminder for 7 days from now."
                        }
                    }) {
                        Icon(Icons.Outlined.NotificationsActive, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remind in 7 days")
                    }
                }
            }

            // File actions grid
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportSafLauncher.launch(d.originalFilename) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save As")
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        repository.duplicateDocument(d.id)
                            .onSuccess { statusMessage = "Created duplicate '${it.title}'." }
                            .onFailure { errorMsg = it.toUserMessage() }
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Duplicate")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    scope.launch { repository.setArchived(d.id, !d.isArchived) }
                }, modifier = Modifier.weight(1f)) {
                    Icon(if (d.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (d.isArchived) "Unarchive" else "Archive")
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        val res = if (d.isInVault) repository.removeDocumentFromVault(d.id) else repository.moveDocumentToVault(d.id)
                        res.onSuccess {
                            statusMessage = if (d.isInVault) "Moved back to regular library." else "Encrypted & moved into Private Vault."
                        }.onFailure {
                            errorMsg = it.toUserMessage()
                            if (!d.isInVault) onNavigateVault()
                        }
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (d.isInVault) "Unlock Out" else "Move to Vault")
                }
            }

            if (d.format == DocumentFormat.PDF) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val file = repository.prepareReadableFile(d.id)
                            repository.pdfEngine.printPdf(context, file, d.title)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Print, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print PDF")
                }
            }

            OutlinedButton(
                onClick = { confirmTrash = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(6.dp))
                Text("Move to Trash", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmTrash && d != null) {
        ConfirmDestructiveDialog(
            title = "Move '${d.title}' to Trash?",
            message = "You can recover it from Library -> Trash before retention expires.",
            confirmLabel = "Move to Trash",
            onConfirm = {
                confirmTrash = false
                scope.launch {
                    repository.moveToTrash(d.id)
                    onBack()
                }
            },
            onDismiss = { confirmTrash = false },
        )
    }

    busyMsg?.let { ProgressDialog(title = "Working", message = it) }
}
