package online.cysmk.buildmonitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApkDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val KEY_URL = "apk_url"
        const val KEY_TAG = "apk_tag"
        const val KEY_PROGRESS = "download_progress"
        const val KEY_DOWNLOADED = "downloaded_bytes"
        const val KEY_TOTAL = "total_bytes"
        const val WORK_PREFIX = "apk-download-"
        private const val CHANNEL = "apk_downloads"
        private const val NOTIFICATION_ID = 5207
        fun uniqueName(tag: String) = WORK_PREFIX + tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private val manager by lazy { applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL) ?: return Result.failure()
        val tag = inputData.getString(KEY_TAG) ?: "APK"
        createChannel()
        setForeground(createForeground(0, tag, "Preparando download…", true))

        val folder = File(applicationContext.filesDir, "apk-cache").apply { mkdirs() }
        val safeTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val finalFile = File(folder, "AppOffer-$safeTag.apk")
        val tempFile = File(folder, "AppOffer-$safeTag.apk.part")
        if (finalFile.exists() && finalFile.length() > 0L) {
            showCompleted(tag, finalFile.length(), finalFile.absolutePath)
            return Result.success()
        }

        try {
            val masterKey = androidx.security.crypto.MasterKey.Builder(applicationContext)
                .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                .build()
            val prefs = androidx.security.crypto.EncryptedSharedPreferences.create(
                applicationContext,
                "github_credentials",
                masterKey,
                androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            val token = prefs.getString("github_token", null)?.trim()
            if (token.isNullOrBlank()) throw IOException("Configure o token GitHub antes de baixar APKs.")
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/octet-stream")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "MK-Build-Monitor-Android")
                .build()
            val client = OkHttpClient.Builder().callTimeout(0, TimeUnit.MILLISECONDS).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Download HTTP ${response.code}")
                val body = response.body ?: throw IOException("Resposta vazia do servidor")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    tempFile.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var lastNotify = 0L
                        while (true) {
                            if (isStopped) throw InterruptedException("Download cancelado")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val percent = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                            setProgress(workDataOf(KEY_PROGRESS to percent, KEY_DOWNLOADED to downloaded, KEY_TOTAL to total, KEY_TAG to tag))
                            val now = System.currentTimeMillis()
                            if (now - lastNotify >= 450L || (total > 0 && downloaded >= total)) {
                                val detail = if (total > 0) "$percent% • ${formatBytes(downloaded)} / ${formatBytes(total)}"
                                    else "${formatBytes(downloaded)} baixados"
                                setForeground(createForeground(percent, tag, detail, total <= 0))
                                lastNotify = now
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (isStopped) throw InterruptedException("Download cancelado")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            setProgress(workDataOf(KEY_PROGRESS to 100, KEY_DOWNLOADED to finalFile.length(), KEY_TOTAL to finalFile.length(), KEY_TAG to tag))
            showCompleted(tag, finalFile.length(), finalFile.absolutePath)
            return Result.success(workDataOf("apk_path" to finalFile.absolutePath, KEY_TAG to tag))
        } catch (e: InterruptedException) {
            tempFile.delete()
            manager.cancel(NOTIFICATION_ID)
            return Result.failure()
        } catch (e: Exception) {
            if (isStopped) {
                tempFile.delete()
                manager.cancel(NOTIFICATION_ID)
                return Result.failure()
            }
            tempFile.delete()
            setForeground(createForeground(0, tag, "Falha: ${e.message ?: "erro de rede"}. Tentando novamente…", true))
            return Result.retry()
        }
    }

    private suspend fun createForeground(progress: Int, tag: String, detail: String, indeterminate: Boolean): ForegroundInfo {
        val notification = buildNotification(progress, tag, detail, indeterminate, true)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(progress: Int, tag: String, detail: String, indeterminate: Boolean, ongoing: Boolean, apkPath: String? = null): Notification {
        val activityIntent = Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (!apkPath.isNullOrBlank()) activityIntent.putExtra("install_apk_path", apkPath)
        val openIntent = PendingIntent.getActivity(applicationContext, 5208,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val cancelIntent = PendingIntent.getBroadcast(applicationContext, 5209,
            Intent(applicationContext, CancelApkDownloadReceiver::class.java).putExtra("work_name", uniqueName(tag)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(if (ongoing) "Baixando APK • $tag" else "APK baixado")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setCategory(if (ongoing) NotificationCompat.CATEGORY_PROGRESS else NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress, indeterminate)
        if (ongoing) builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancelar", cancelIntent)
        return builder.build()
    }

    private fun showCompleted(tag: String, bytes: Long, apkPath: String) {
        manager.notify(NOTIFICATION_ID + 1, buildNotification(100, tag, "Download concluído • ${formatBytes(bytes)}. Toque para instalar ou atualizar.", false, false, apkPath))
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads de APK", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progresso e conclusão dos downloads do MK Build Monitor"
                setShowBadge(false)
            })
        }
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
