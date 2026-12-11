package com.chartis.feature.search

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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.DocumentFormat
import com.chartis.core.domain.AppSettings
import com.chartis.core.domain.DocumentItem
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.SearchFilters
import com.chartis.core.domain.SortOrder
import com.chartis.core.ocr.DocumentCategory
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.DocumentListRow
import com.chartis.core.ui.EmptyStateView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    repository: DocumentRepository,
    onBack: () -> Unit,
    onOpenDocumentMatch: (docId: String, matchingPageIndex: Int) -> Unit,
    onOpenDetails: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val json = remember { Json { ignoreUnknownKeys = true } }
    val settings by repository.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val savedSearches by repository.observeSavedSearches().collectAsStateWithLifecycle(initialValue = emptyList())
    val tags by repository.observeTags().collectAsStateWithLifecycle(initialValue = emptyList())
    val folders by repository.observeFolders().collectAsStateWithLifecycle(initialValue = emptyList())

    var query by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(SearchFilters()) }
    var results by remember { mutableStateOf<List<DocumentItem>>(emptyList()) }
    var showSaveDialog by remember { mutableStateOf(false) }

    // Debounced SQLite FTS4 search
    LaunchedEffect(query, filters) {
        if (query.isNotBlank()) delay(140)
        results = repository.searchDocuments(query, filters)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Search Library") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showSaveDialog = true }) {
                        Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Save current search")
                    }
                    IconButton(onClick = { repository.enqueueBackgroundOcr() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Rebuild / index pending OCR")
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search filenames, OCR text, invoices, merchants…") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Clear, "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ChartisSpacing.lg, vertical = ChartisSpacing.sm),
            )

            // Index control status row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ChartisSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${results.size} match(es) • Index ${if (settings.ocrIndexPaused) "Paused" else "Active"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    scope.launch { repository.settingsRepo.updateOcrPaused(!settings.ocrIndexPaused) }
                }) {
                    Text(if (settings.ocrIndexPaused) "Resume Indexing" else "Pause Indexing")
                }
            }

            // Filter & Sort Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = ChartisSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    FilterChip(
                        selected = filters.favoritesOnly,
                        onClick = { filters = filters.copy(favoritesOnly = !filters.favoritesOnly) },
                        label = { Text("Favorites") },
                    )
                }
                item {
                    FilterChip(
                        selected = filters.ocrDoneOnly,
                        onClick = { filters = filters.copy(ocrDoneOnly = !filters.ocrDoneOnly) },
                        label = { Text("Has OCR") },
                    )
                }
                items(listOf(DocumentFormat.PDF, DocumentFormat.JPEG, DocumentFormat.DOCX, DocumentFormat.XLSX)) { fmt ->
                    FilterChip(
                        selected = filters.formatFilter == fmt.name,
                        onClick = {
                            filters = filters.copy(formatFilter = if (filters.formatFilter == fmt.name) null else fmt.name)
                        },
                        label = { Text(fmt.displayName) },
                    )
                }
                items(listOf(DocumentCategory.RECEIPT, DocumentCategory.INVOICE, DocumentCategory.BUSINESS_CARD, DocumentCategory.ID_CARD)) { cat ->
                    FilterChip(
                        selected = filters.docTypeFilter == cat.name,
                        onClick = {
                            filters = filters.copy(docTypeFilter = if (filters.docTypeFilter == cat.name) null else cat.name)
                        },
                        label = { Text(cat.label) },
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = ChartisSpacing.lg, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(SortOrder.entries) { sort ->
                    FilterChip(
                        selected = filters.sortOrder == sort,
                        onClick = { filters = filters.copy(sortOrder = sort) },
                        label = { Text("Sort: ${sort.label}") },
                    )
                }
            }

            if (query.isBlank() && savedSearches.isNotEmpty()) {
                Text(
                    "Saved searches",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = ChartisSpacing.lg, vertical = 4.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = ChartisSpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(savedSearches, key = { it.id }) { saved ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable {
                                query = saved.query
                                filters = runCatching { json.decodeFromString(SearchFilters.serializer(), saved.filtersJson) }
                                    .getOrDefault(SearchFilters())
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(saved.name, style = MaterialTheme.typography.labelLarge)
                                IconButton(
                                    onClick = { scope.launch { repository.deleteSavedSearch(saved.id) } },
                                    modifier = Modifier.size(28.dp),
                                ) { Icon(Icons.Outlined.Delete, "Delete saved search", modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }

            if (results.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.Search,
                    title = "No matching documents",
                    subtitle = "Try another keyword, clear filters, or run OCR on scanned files.",
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(ChartisSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm),
                ) {
                    items(results, key = { it.id }) { doc ->
                        Column {
                            DocumentListRow(
                                document = doc,
                                thumbnailFile = doc.thumbnailPath?.let { repository.fileRepo.resolveDocumentFile(it) },
                                onClick = {
                                    scope.launch {
                                        val pages = repository.getPagesOnce(doc.id)
                                        val hitPage = if (query.isNotBlank()) {
                                            pages.firstOrNull { it.ocrText.contains(query, ignoreCase = true) }?.pageIndex ?: 0
                                        } else {
                                            0
                                        }
                                        onOpenDocumentMatch(doc.id, hitPage)
                                    }
                                },
                                onToggleFavorite = { scope.launch { repository.toggleFavorite(doc.id) } },
                                onMoreClick = { onOpenDetails(doc.id) },
                            )
                            if (query.isNotBlank() && doc.ocrText.contains(query, ignoreCase = true)) {
                                val pos = doc.ocrText.indexOf(query, ignoreCase = true)
                                val snippet = doc.ocrText.substring(
                                    (pos - 25).coerceAtLeast(0),
                                    (pos + query.length + 55).coerceAtMost(doc.ocrText.length),
                                ).replace('\n', ' ')
                                Text(
                                    text = "Match: …$snippet…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf(query.ifBlank { "Filtered View" }) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save search") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    showSaveDialog = false
                    scope.launch { repository.saveSearch(name, query, filters) }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } },
        )
    }
}
