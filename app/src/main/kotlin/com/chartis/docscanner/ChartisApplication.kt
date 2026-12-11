package com.chartis.docscanner

import android.app.Application
import com.chartis.core.common.DefaultChartisDispatchers
import com.chartis.core.database.ChartisDatabase
import com.chartis.core.domain.ChartisWorkerDependencyProvider
import com.chartis.core.domain.DocumentRepository
import com.chartis.core.domain.SettingsRepository
import com.chartis.core.ocr.OcrEngine
import com.chartis.core.pdf.PdfEngine
import com.chartis.core.pdf.PdfPageRenderer
import com.chartis.core.security.TempCleanupManager
import com.chartis.core.security.VaultCryptoManager
import com.chartis.core.security.VaultSessionManager
import com.chartis.core.storage.BackupManager
import com.chartis.core.storage.FileRepository
import com.chartis.core.storage.SafExportImportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val dispatchers = DefaultChartisDispatchers
    val database = ChartisDatabase.create(application)
    val fileRepo = FileRepository(application)
    val tempCleanup = TempCleanupManager(application)
    val vaultCrypto = VaultCryptoManager(application)
    val vaultSession = VaultSessionManager(tempCleanup.vaultPreviewDir)
    val safManager = SafExportImportManager(application, fileRepo)
    val backupManager = BackupManager(application, fileRepo)
    val ocrEngine = OcrEngine()
    val pdfEngine = PdfEngine(application)
    val pdfRenderer = PdfPageRenderer(application)
    val settingsRepo = SettingsRepository(application)

    val documentRepository = DocumentRepository(
        context = application,
        db = database,
        fileRepo = fileRepo,
        safManager = safManager,
        vaultCrypto = vaultCrypto,
        vaultSession = vaultSession,
        tempCleanup = tempCleanup,
        pdfEngine = pdfEngine,
        pdfRenderer = pdfRenderer,
        ocrEngine = ocrEngine,
        backupManager = backupManager,
        settingsRepo = settingsRepo,
        dispatchers = dispatchers,
    )
}

class ChartisApplication : Application(), ChartisWorkerDependencyProvider {

    lateinit var container: AppContainer
        private set

    override val documentRepository: DocumentRepository
        get() = container.documentRepository

    private val appScope = CoroutineScope(SupervisorJob() + DefaultChartisDispatchers.io)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.pdfEngine.ensureInitialized()
        appScope.launch {
            container.tempCleanup.cleanupStaleFiles()
            val settings = container.settingsRepo.settingsFlow.first()
            container.documentRepository.purgeExpiredTrash(settings.trashRetentionDays)
        }
    }
}
