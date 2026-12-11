package com.chartis.docscanner

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.chartis.core.domain.AppSettings
import com.chartis.core.ui.ChartisTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface LaunchRequest {
    data object OpenScanner : LaunchRequest
    data object OpenImportPicker : LaunchRequest
    data object OpenSearch : LaunchRequest
    data class OpenDocumentId(val docId: String) : LaunchRequest
    data class ImportIncomingUris(val uris: List<Uri>) : LaunchRequest
}

class MainActivity : FragmentActivity() {

    private var pendingLaunchRequest by mutableStateOf<LaunchRequest?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val container = (application as ChartisApplication).container
        setContent {
            val settings by container.settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass

            ChartisTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor,
            ) {
                ChartisAppShell(
                    repository = container.documentRepository,
                    widthSizeClass = widthSizeClass,
                    launchRequest = pendingLaunchRequest,
                    onConsumeLaunchRequest = { pendingLaunchRequest = null },
                    onSetWindowSecure = { secure ->
                        if (secure) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE,
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        val container = (application as ChartisApplication).container
        lifecycleScope.launch {
            val status = container.vaultCrypto.statusFlow.first()
            if (status.autoLockSeconds == 0) {
                container.vaultSession.lock()
            } else {
                // Clean decrypted vault previews when app goes to background
                container.vaultSession.clearTempVaultFiles()
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val docExtra = intent.getStringExtra("open_doc_id")
        if (!docExtra.isNullOrBlank()) {
            pendingLaunchRequest = LaunchRequest.OpenDocumentId(docExtra)
            return
        }
        when (intent.getStringExtra(EXTRA_ROUTE)) {
            "scan" -> {
                pendingLaunchRequest = LaunchRequest.OpenScanner
                return
            }
            "import" -> {
                pendingLaunchRequest = LaunchRequest.OpenImportPicker
                return
            }
            "search" -> {
                pendingLaunchRequest = LaunchRequest.OpenSearch
                return
            }
        }

        when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_VIEW -> {
                val uri = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: intent.data
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: intent.data
                }
                if (uri != null) {
                    pendingLaunchRequest = LaunchRequest.ImportIncomingUris(listOf(uri))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) {
                    pendingLaunchRequest = LaunchRequest.ImportIncomingUris(uris)
                }
            }
        }
    }

    companion object {
        const val EXTRA_ROUTE = "chartis_route"
    }
}
