package com.chartis.feature.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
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
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chartis.core.common.FormatUtils
import com.chartis.core.common.toUserMessage
import com.chartis.core.domain.AppSettings
import com.chartis.core.domain.DocumentItem
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.ThemeMode
import com.chartis.core.security.VaultStatus
import com.chartis.core.storage.RestoreConflictPolicy
import com.chartis.core.storage.RestorePreview
import com.chartis.core.storage.StorageStats
import com.chartis.core.ui.ChartisSpacing
import com.chartis.core.ui.ConfirmDestructiveDialog
import com.chartis.core.ui.DocumentListRow
import com.chartis.core.ui.EmptyStateView
import com.chartis.core.ui.ErrorBanner
import com.chartis.core.ui.ProgressDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: DocumentRepository,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val settings by repository.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val vaultStatus by repository.vaultCrypto.statusFlow.collectAsStateWithLifecycle(initialValue = VaultStatus())
    val ocrPacks = remember { repository.ocrEngine.availableLanguagePacks() }

    var storageStats by remember { mutableStateOf<StorageStats?>(null) }
    LaunchedEffect(Unit) { storageStats = repository.computeStorageStats() }

    var showTemplateDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }

    var backupPassphrase by remember { mutableStateOf("") }
    var showBackupPrompt by remember { mutableStateOf(false) }
    var restoreUriPending by remember { mutableStateOf<android.net.Uri?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var restorePreview by remember { mutableStateOf<RestorePreview?>(null) }

    var busyMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busyMsg = "Creating & verifying backup checksums…"
                repository.exportVerifiedBackup(uri, backupPassphrase.takeIf { it.isNotBlank() })
                    .onSuccess { v ->
                        statusMsg = "Verified backup: ${v.verifiedChecksums}/${v.documentCount} files passed SHA-256 verification (${FormatUtils.formatBytes(v.totalBytes)})."
                    }
                    .onFailure { errorMsg = it.toUserMessage() }
                backupPassphrase = ""
                busyMsg = null
            }
        }
    }

    val restoreOpenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            if (repository.backupManager.isBackupEncrypted(uri)) {
                restoreUriPending = uri
            } else {
                scope.launch {
                    busyMsg = "Inspecting backup manifest…"
                    repository.previewRestoreBackup(uri, null)
                        .onSuccess {
                            restoreUriPending = uri
                            restorePreview = it
                        }
                        .onFailure { errorMsg = it.toUserMessage() }
                    busyMsg = null
                }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("Settings & Privacy") })
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(ChartisSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
        ) {
            errorMsg?.let { item { ErrorBanner(it, onDismiss = { errorMsg = null }) } }
            statusMsg?.let { msg ->
                item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                        Text(msg, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Protected Vault Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenVault),
                ) {
                    Row(
                        modifier = Modifier.padding(ChartisSpacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(ChartisSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Private Encrypted Vault", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (vaultStatus.isConfigured) {
                                    "AES-256-GCM • Keystore + ${if (vaultStatus.hasBiometric) "Biometric & PIN" else "PIN"}"
                                } else {
                                    "Tap to set up PIN / biometric protection"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Appearance
            item {
                Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThemeMode.entries) { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { repository.settingsRepo.updateThemeMode(mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Material You dynamic color", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = settings.useDynamicColor,
                            onCheckedChange = { scope.launch { repository.settingsRepo.updateDynamicColor(it) } },
                        )
                    }
                }
            }

            // OCR & Languages
            item {
                Text("Offline OCR & Languages", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(ChartisSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Auto-run OCR on imported scans", style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = settings.autoOcrOnImport,
                                onCheckedChange = { scope.launch { repository.settingsRepo.updateAutoOcr(it) } },
                            )
                        }
                        ocrPacks.forEach { pack ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Language, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.displayName, style = MaterialTheme.typography.labelLarge)
                                    Text(pack.statusNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    if (pack.isInstalled) "Installed" else "Unavailable",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pack.isInstalled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Naming templates & Scanner behavior
            item {
                Text("Documents & Scanner", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(ChartisSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showTemplateDialog = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Filename template", style = MaterialTheme.typography.titleMedium)
                                Text(settings.defaultNamingTemplate, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Edit", color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Capture shutter sound", style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = settings.captureSoundEnabled,
                                onCheckedChange = { scope.launch { repository.settingsRepo.updateCaptureFeedback(it, settings.captureHapticsEnabled) } },
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Document reminders enabled", style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = settings.remindersEnabled,
                                onCheckedChange = { scope.launch { repository.settingsRepo.updateRemindersEnabled(it) } },
                            )
                        }
                    }
                }
            }

            // Backup & Restore
            item {
                Text("Backup & Restore (SAF)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showBackupPrompt = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Backup, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Backup")
                    }
                    OutlinedButton(onClick = { restoreOpenLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }

            // Privacy Dashboard & Licenses
            item {
                Text("Privacy & App Data", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPrivacyDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.PrivacyTip, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Privacy & Local Storage Dashboard")
                    }
                    OutlinedButton(onClick = { showLicensesDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Info, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open-Source Licences & About Chartis")
                    }
                    OutlinedButton(onClick = { showDeleteAllDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Delete All App-Managed Data", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showTemplateDialog) {
        var tpl by remember { mutableStateOf(settings.defaultNamingTemplate) }
        var datePat by remember { mutableStateOf(settings.defaultDatePattern) }
        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            title = { Text("Naming Template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tokens: {document_type}, {date}, {merchant_or_title}, {seq}", style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(value = tpl, onValueChange = { tpl = it }, label = { Text("Template") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = datePat, onValueChange = { datePat = it }, label = { Text("Date format") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTemplateDialog = false
                    scope.launch { repository.settingsRepo.updateNamingTemplate(tpl, datePat) }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showTemplateDialog = false }) { Text("Cancel") } },
        )
    }

    if (showBackupPrompt) {
        AlertDialog(
            onDismissRequest = { showBackupPrompt = false },
            title = { Text("Export Verified Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Optionally encrypt the backup archive with a passphrase (AES-256-GCM). If lost, an encrypted backup cannot be recovered.")
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text("Optional backup passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showBackupPrompt = false
                    backupExportLauncher.launch("chartis_backup_${System.currentTimeMillis()}.chartisbackup")
                }) { Text("Choose Destination") }
            },
            dismissButton = { TextButton(onClick = { showBackupPrompt = false }) { Text("Cancel") } },
        )
    }

    if (restoreUriPending != null && restorePreview == null) {
        val uri = restoreUriPending!!
        AlertDialog(
            onDismissRequest = { restoreUriPending = null },
            title = { Text("Encrypted Backup") },
            text = {
                OutlinedTextField(
                    value = restorePassphrase,
                    onValueChange = { restorePassphrase = it },
                    label = { Text("Enter backup passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        busyMsg = "Decrypting & reading manifest…"
                        repository.previewRestoreBackup(uri, restorePassphrase)
                            .onSuccess { restorePreview = it }
                            .onFailure {
                                restoreUriPending = null
                                errorMsg = it.toUserMessage()
                            }
                        busyMsg = null
                    }
                }) { Text("Preview Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreUriPending = null }) { Text("Cancel") } },
        )
    }

    restorePreview?.let { preview ->
        val uri = restoreUriPending!!
        var policy by remember { mutableStateOf(RestoreConflictPolicy.RENAME) }
        AlertDialog(
            onDismissRequest = { restorePreview = null; restoreUriPending = null },
            title = { Text("Restore Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Documents: ${preview.manifest.documents.size} • Folders: ${preview.manifest.folders.size} • Tags: ${preview.manifest.tags.size}")
                    if (preview.conflictingTitles.isNotEmpty()) {
                        Text("Conflicts (${preview.conflictingTitles.size}): ${preview.conflictingTitles.take(4).joinToString()}", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RestoreConflictPolicy.entries.forEach { p ->
                                FilterChip(selected = policy == p, onClick = { policy = p }, label = { Text(p.name) })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    restorePreview = null
                    scope.launch {
                        busyMsg = "Verifying checksums & restoring…"
                        repository.restoreFromBackup(uri, restorePassphrase.takeIf { it.isNotBlank() }, policy)
                            .onSuccess { count -> statusMsg = "Restored $count verified document(s) into library." }
                            .onFailure { errorMsg = it.toUserMessage() }
                        restoreUriPending = null
                        restorePassphrase = ""
                        busyMsg = null
                    }
                }) { Text("Restore Now") }
            },
            dismissButton = {
                TextButton(onClick = { restorePreview = null; restoreUriPending = null }) { Text("Cancel") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Dashboard") },
            text = {
                val stats = storageStats
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Offline-first: Core scanning, OCR, PDF editing, search, and vault run 100% locally with zero telemetry or ad SDKs.")
                    Text("• Network: Chartis makes zero background uploads. Files leave only when you explicitly share or export.")
                    if (stats != null) {
                        Text("• Documents: ${FormatUtils.formatBytes(stats.documentsBytes)}")
                        Text("• Preserved Originals: ${FormatUtils.formatBytes(stats.originalsBytes)}")
                        Text("• Encrypted Vault: ${FormatUtils.formatBytes(stats.vaultBytes)}")
                        Text("• Drafts & Cache: ${FormatUtils.formatBytes(stats.draftsBytes + stats.cacheBytes)}")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } },
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("About Chartis & Licences") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Chartis v1.0.0 — Native Offline Document Scanner & Organizer")
                    Text("• AndroidX / Jetpack Compose / CameraX / Room / WorkManager / Biometric (Apache 2.0)")
                    Text("• PdfBox-Android 2.0.27.0 (Apache 2.0)")
                    Text("• Coil Image Loading (Apache 2.0)")
                    Text("• Google ML Kit Bundled Latin Text & Barcode Recognition (Google APIs Terms of Service)")
                }
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("OK") } },
        )
    }

    if (showDeleteAllDialog) {
        ConfirmDestructiveDialog(
            title = "Permanently delete ALL app data?",
            message = "This wipes every document, original, vault item, folder, tag, database record, and preference stored inside Chartis.",
            confirmLabel = "Delete Everything",
            onConfirm = {
                showDeleteAllDialog = false
                scope.launch {
                    repository.deleteAllAppManagedData()
                    storageStats = repository.computeStorageStats()
                    statusMsg = "All Chartis app-managed data permanently deleted."
                }
            },
            onDismiss = { showDeleteAllDialog = false },
        )
    }

    busyMsg?.let { ProgressDialog(title = "Working", message = it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    repository: DocumentRepository,
    onBack: () -> Unit,
    onOpenDocument: (DocumentItem) -> Unit,
    onOpenDetails: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vaultStatus by repository.vaultCrypto.statusFlow.collectAsStateWithLifecycle(initialValue = VaultStatus())
    val isUnlocked by repository.vaultSession.isUnlocked.collectAsStateWithLifecycle(initialValue = false)
    val vaultDocs by repository.observeVaultDocuments().collectAsStateWithLifecycle(initialValue = emptyList())

    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun launchBiometricUnlock() {
        val activity = context as? FragmentActivity ?: run {
            errorMsg = "Biometric prompt requires FragmentActivity host."
            return
        }
        scope.launch {
            val cipherRes = repository.vaultCrypto.createBiometricUnlockCipher()
            cipherRes.fold(
                onSuccess = { cipher ->
                    val prompt = BiometricPrompt(
                        activity,
                        ContextCompat.getMainExecutor(activity),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                val authedCipher = result.cryptoObject?.cipher ?: return
                                scope.launch {
                                    repository.vaultCrypto.unwrapDekWithBiometricCipher(authedCipher)
                                        .onSuccess { dek -> repository.vaultSession.unlock(dek) }
                                        .onFailure { errorMsg = it.toUserMessage() }
                                }
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                errorMsg = errString.toString()
                            }
                        },
                    )
                    val info = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock Chartis Vault")
                        .setSubtitle("Authenticate to decrypt your protected documents")
                        .setNegativeButtonText("Use Vault PIN")
                        .build()
                    prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
                },
                onFailure = { errorMsg = it.toUserMessage() },
            )
        }
    }

    fun launchBiometricEnrollment() {
        val activity = context as? FragmentActivity ?: return
        val dek = repository.vaultSession.getDekOrNull(vaultStatus.autoLockSeconds) ?: return
        repository.vaultCrypto.createBiometricEnrollCipher().fold(
            onSuccess = { cipher ->
                val prompt = BiometricPrompt(
                    activity,
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            val authed = result.cryptoObject?.cipher ?: return
                            scope.launch {
                                repository.vaultCrypto.saveBiometricWrappedDek(dek, authed)
                                    .onSuccess { statusMsg = "Biometric unlock enabled." }
                                    .onFailure { errorMsg = it.toUserMessage() }
                            }
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            errorMsg = errString.toString()
                        }
                    },
                )
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Enable Biometric Unlock")
                    .setSubtitle("Bind vault key to device biometrics")
                    .setNegativeButtonText("Cancel")
                    .build()
                prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            },
            onFailure = { errorMsg = it.toUserMessage() },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Private Vault") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                actions = {
                    if (isUnlocked) {
                        IconButton(onClick = { repository.vaultSession.lock() }) {
                            Icon(Icons.Outlined.Lock, contentDescription = "Lock Vault Now")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(ChartisSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ChartisSpacing.md),
        ) {
            errorMsg?.let { ErrorBanner(it, onDismiss = { errorMsg = null }) }
            statusMsg?.let { msg ->
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(msg, modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }

            if (!vaultStatus.isConfigured) {
                Text("Set up your Encrypted Vault", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Files moved to the Vault are encrypted with AES-256-GCM. Your PIN protects the decryption key via PBKDF2 + Android Keystore. If you forget your PIN without an enrolled biometric fallback, vault files cannot be recovered.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    label = { Text("Create Vault PIN (4+ digits/chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPinInput,
                    onValueChange = { confirmPinInput = it },
                    label = { Text("Confirm Vault PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = pinInput.length >= 4 && pinInput == confirmPinInput,
                    onClick = {
                        scope.launch {
                            repository.vaultCrypto.configureVaultWithPin(pinInput)
                                .onSuccess { dek ->
                                    repository.vaultSession.unlock(dek)
                                    pinInput = ""
                                    confirmPinInput = ""
                                    statusMsg = "Vault initialized and unlocked."
                                }
                                .onFailure { errorMsg = it.toUserMessage() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Create Encrypted Vault") }
            } else if (!isUnlocked) {
                EmptyStateView(
                    icon = Icons.Outlined.Lock,
                    title = "Vault is Locked",
                    subtitle = if (vaultStatus.biometricKeyInvalidated) {
                        "Device biometrics changed—unlock using your Vault PIN and re-enroll biometrics."
                    } else {
                        "Enter your Vault PIN or authenticate with biometrics to view protected files."
                    },
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it },
                    label = { Text("Vault PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = pinInput.length >= 4,
                    onClick = {
                        scope.launch {
                            repository.vaultCrypto.unlockWithPin(pinInput)
                                .onSuccess { dek ->
                                    repository.vaultSession.unlock(dek)
                                    pinInput = ""
                                    errorMsg = null
                                }
                                .onFailure { errorMsg = it.toUserMessage() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock with PIN")
                }
                if (vaultStatus.hasBiometric && vaultStatus.biometricAvailableOnDevice) {
                    FilledTonalButton(onClick = ::launchBiometricUnlock, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unlock with Biometrics")
                    }
                }
            } else {
                // Unlocked Vault Controls & Documents
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(ChartisSpacing.md), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Vault Controls", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Immediate", 60 to "1 min", 120 to "2 min", 300 to "5 min").forEach { (sec, lbl) ->
                                FilterChip(
                                    selected = vaultStatus.autoLockSeconds == sec,
                                    onClick = { scope.launch { repository.vaultCrypto.setAutoLockSeconds(sec) } },
                                    label = { Text(lbl) },
                                )
                            }
                        }
                        if (vaultStatus.biometricAvailableOnDevice && !vaultStatus.hasBiometric) {
                            OutlinedButton(onClick = ::launchBiometricEnrollment) {
                                Icon(Icons.Outlined.Fingerprint, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enable Biometric Unlock")
                            }
                        }
                    }
                }

                if (vaultDocs.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Outlined.Shield,
                        title = "No documents in Vault",
                        subtitle = "Open any document's Details screen and tap 'Move to Vault' to encrypt it at rest.",
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(ChartisSpacing.sm)) {
                        items(vaultDocs, key = { it.id }) { doc ->
                            DocumentListRow(
                                document = doc,
                                thumbnailFile = null,
                                onClick = { onOpenDocument(doc) },
                                onToggleFavorite = {},
                                onMoreClick = { onOpenDetails(doc.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}
