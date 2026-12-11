package com.chartis.feature.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.FormatUtils
import com.chartis.core.domain.DocumentItem
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.storage.StorageStats
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.DocumentListRow
import com.chartis.core.ui.EmptyStateView
import kotlinx.coroutines.launch

data class QuickToolShortcut(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

private val ALL_QUICK_TOOLS = listOf(
    QuickToolShortcut("merge_pdf", "Merge PDF", Icons.Outlined.MergeType),
    QuickToolShortcut("compress_pdf", "Compress", Icons.Outlined.Compress),
    QuickToolShortcut("split_pdf", "Split PDF", Icons.Outlined.ContentCut),
    QuickToolShortcut("img_to_pdf", "Img to PDF", Icons.Outlined.PictureAsPdf),
    QuickToolShortcut("sign_pdf", "Sign PDF", Icons.Outlined.Draw),
    QuickToolShortcut("ocr_extract", "OCR Text", Icons.Outlined.AutoFixHigh),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: DocumentRepository,
    onOpenScanner: () -> Unit,
    onResumeDraft: (String) -> Unit,
    onImportFiles: () -> Unit,
    onImportGallery: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDocument: (DocumentItem) -> Unit,
    onOpenDocumentDetails: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenQuickTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val settings by repository.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = com.chartis.core.domain.AppSettings())
    val activeDocs by repository.observeActiveDocuments().collectAsStateWithLifecycle(initialValue = emptyList())
    val favorites by repository.observeFavorites().collectAsStateWithLifecycle(initialValue = emptyList())
    val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())
    val draft by repository.observeLatestDraft().collectAsStateWithLifecycle(initialValue = null)
    val totalManagedBytes by repository.observeTotalManagedBytes().collectAsStateWithLifecycle(initialValue = 0L)

    var storageStats by remember { mutableStateOf<StorageStats?>(null) }
    androidx.compose.runtime.LaunchedEffect(totalManagedBytes) {
        storageStats = repository.computeStorageStats()
    }

    var showCustomizeDialog by remember { mutableStateOf(false) }

    val pinnedFolders = remember(folders) { folders.filter { it.isPinned } }
    val recentDocs = remember(activeDocs) { activeDocs.take(8) }
    val hidden = settings.hiddenHomeSections

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Chartis", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Offline document workspace",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search documents")
                    }
                    IconButton(onClick = { showCustomizeDialog = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Customize Home sections")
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
            verticalArrangement = Arrangement.spacedBy(ChartisSpacing.lg),
        ) {
            // Primary Capture & Import Hero
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(ChartisSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
                    ) {
                        Text(
                            "Scan, organize & process locally",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Button(
                            onClick = onOpenScanner,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Scan document")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
                        ) {
                            FilledTonalButton(
                                onClick = onImportGallery,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery")
                            }
                            FilledTonalButton(
                                onClick = onImportFiles,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Files")
                            }
                        }
                    }
                }
            }

            // Draft recovery banner
            if (draft != null && draft!!.pages.isNotEmpty()) {
                val activeDraft = draft!!
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(ChartisSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Restore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(Modifier.width(ChartisSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Unfinished ${activeDraft.preset.label} scan",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    "${activeDraft.pages.size} page(s) saved locally",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            TextButton(onClick = { scope.launch { repository.clearDraft(activeDraft.id) } }) {
                                Text("Discard")
                            }
                            Button(onClick = { onResumeDraft(activeDraft.id) }) {
                                Text("Resume")
                            }
                        }
                    }
                }
            }

            // Quick Tools
            if ("quick_tools" !in hidden) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm)) {
                        Text("Quick tools", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(ChartisSpacing.sm)) {
                            items(ALL_QUICK_TOOLS, key = { it.id }) { tool ->
                                Surface(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .clickable { onOpenQuickTool(tool.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(ChartisSpacing.md),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = tool.label,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = tool.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Pinned Folders & Favorites
            if ("favorites" !in hidden && (favorites.isNotEmpty() || pinnedFolders.isNotEmpty())) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm)) {
                        Text("Pinned & favorites", style = MaterialTheme.typography.titleMedium)
                        if (pinnedFolders.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(ChartisSpacing.sm)) {
                                items(pinnedFolders, key = { it.id }) { folder ->
                                    OutlinedButton(onClick = { onOpenFolder(folder.id) }) {
                                        Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(folder.name)
                                    }
                                }
                            }
                        }
                    }
                }
                items(favorites.take(4), key = { "fav_${it.id}" }) { doc ->
                    DocumentListRow(
                        document = doc,
                        thumbnailFile = doc.thumbnailPath?.let { repository.fileRepo.resolveDocumentFile(it) },
                        onClick = { onOpenDocument(doc) },
                        onToggleFavorite = { scope.launch { repository.toggleFavorite(doc.id) } },
                        onMoreClick = { onOpenDocumentDetails(doc.id) },
                    )
                }
            }

            // Recent Documents
            if ("recent" !in hidden) {
                item {
                    Text("Recent documents", style = MaterialTheme.typography.titleMedium)
                }
                if (recentDocs.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.Description,
                            title = "No documents yet",
                            subtitle = "Scan a physical page or import a PDF or image to get started offline.",
                            actionLabel = "Scan first page",
                            onAction = onOpenScanner,
                        )
                    }
                } else {
                    items(recentDocs, key = { it.id }) { doc ->
                        DocumentListRow(
                            document = doc,
                            thumbnailFile = doc.thumbnailPath?.let { repository.fileRepo.resolveDocumentFile(it) },
                            onClick = { onOpenDocument(doc) },
                            onToggleFavorite = { scope.launch { repository.toggleFavorite(doc.id) } },
                            onMoreClick = { onOpenDocumentDetails(doc.id) },
                        )
                    }
                }
            }

            // Calm Storage Summary
            if ("storage" !in hidden && storageStats != null) {
                val stats = storageStats!!
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(ChartisSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Local storage", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${FormatUtils.formatBytes(stats.totalManagedBytes)} used • ${FormatUtils.formatBytes(stats.deviceAvailableBytes)} free",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val denom = (stats.totalManagedBytes + stats.deviceAvailableBytes).coerceAtLeast(1L)
                            LinearProgressIndicator(
                                progress = { (stats.totalManagedBytes.toFloat() / denom).coerceIn(0.01f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "Docs ${FormatUtils.formatBytes(stats.documentsBytes)} • Originals ${FormatUtils.formatBytes(stats.originalsBytes)} • Vault ${FormatUtils.formatBytes(stats.vaultBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        val sections = listOf(
            "quick_tools" to "Quick tools",
            "favorites" to "Pinned & favorites",
            "recent" to "Recent documents",
            "storage" to "Local storage summary",
        )
        AlertDialog(
            onDismissRequest = { showCustomizeDialog = false },
            title = { Text("Customize Home sections") },
            text = {
                Column {
                    sections.forEach { (key, label) ->
                        val visible = key !in hidden
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope.launch { repository.settingsRepo.toggleHomeSection(key) } }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = visible,
                                onCheckedChange = { scope.launch { repository.settingsRepo.toggleHomeSection(key) } },
                            )
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomizeDialog = false }) { Text("Done") }
            },
        )
    }
}
