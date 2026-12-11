package com.chartis.core.domain

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first

interface ChartisWorkerDependencyProvider {
    val documentRepository: DocumentRepository
}

/**
 * Durable WorkManager job for background OCR indexing across pending non-vault documents.
 * Supports cancellation, settings pause toggle, and real progress updates.
 */
class OcrBackgroundWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? ChartisWorkerDependencyProvider ?: return Result.failure()
        val repo = provider.documentRepository
        val settings = repo.settingsRepo.settingsFlow.first()
        if (settings.ocrIndexPaused) return Result.success()

        val singleDocId = inputData.getString(KEY_DOC_ID)
        if (singleDocId != null) {
            repo.runOcrOnDocument(singleDocId, settings.defaultOcrLanguage) { p, msg ->
                setProgressAsync(
                    Data.Builder()
                        .putFloat(KEY_PROGRESS, p)
                        .putString(KEY_MESSAGE, msg)
                        .build(),
                )
            }
            return Result.success()
        }

        val pending = repo.observeActiveDocuments().first()
            .filter { it.ocrStatus == OcrStatus.NONE || it.ocrStatus == OcrStatus.PENDING }
        pending.forEachIndexed { idx, doc ->
            if (isStopped) return Result.success()
            setProgressAsync(
                Data.Builder()
                    .putFloat(KEY_PROGRESS, (idx + 1).toFloat() / pending.size.coerceAtLeast(1))
                    .putString(KEY_MESSAGE, "Indexing ${idx + 1} of ${pending.size}")
                    .build(),
            )
            repo.runOcrOnDocument(doc.id, settings.defaultOcrLanguage)
        }
        return Result.success()
    }

    companion object {
        const val KEY_DOC_ID = "doc_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_MESSAGE = "message"
    }
}

class ExpiryReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? ChartisWorkerDependencyProvider ?: return Result.failure()
        val settings = provider.documentRepository.settingsRepo.settingsFlow.first()
        if (!settings.remindersEnabled) return Result.success()

        val title = inputData.getString(KEY_TITLE) ?: "Document reminder"
        val type = inputData.getString(KEY_TYPE) ?: "REMINDER"
        val docId = inputData.getString(KEY_DOC_ID).orEmpty()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Document Expiry & Renewal Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        mgr.createNotificationChannel(channel)

        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply { putExtra("open_doc_id", docId) }

        val pendingIntent = launchIntent?.let {
            android.app.PendingIntent.getActivity(
                applicationContext,
                docId.hashCode(),
                it,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText("Chartis $type reminder for a document you marked.")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(docId.hashCode(), notification)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "chartis_reminders"
        const val KEY_REMINDER_ID = "reminder_id"
        const val KEY_DOC_ID = "doc_id"
        const val KEY_TITLE = "title"
        const val KEY_TYPE = "type"
    }
}
