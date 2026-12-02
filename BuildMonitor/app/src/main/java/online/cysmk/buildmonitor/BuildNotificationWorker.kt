package online.cysmk.buildmonitor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

class BuildNotificationWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object {
        const val WORK_NAME = "build-monitor-completed-build-notification"
        private const val CHANNEL_ID = "completed_builds"
        private const val PREFS = "build_notification_state"
        private const val BASELINE_KEY = "baseline_run_id"
        private const val NOTIFIED_KEY = "last_notified_run_id"
        private const val REPO = "dejogos082-max/AppofferNoty"
    }

    override fun doWork(): Result {
        return try {
            val client = OkHttpClient()
            val request = Request.Builder()
                .url("https://api.github.com/repos/" + REPO + "/actions/workflows/android-build.yml/runs?status=completed&per_page=1")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            val raw = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("GitHub HTTP " + response.code)
                response.body?.string() ?: throw IOException("Empty GitHub response")
            }
            val runs = JSONObject(raw).optJSONArray("workflow_runs") ?: return Result.success()
            if (runs.length() == 0) return Result.success()
            val latest = runs.getJSONObject(0)
            val runId = latest.optLong("id", 0L)
            val status = latest.optString("status")
            if (runId <= 0L) return Result.success()

            val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.contains(BASELINE_KEY)) {
                prefs.edit().putLong(BASELINE_KEY, runId).putLong(NOTIFIED_KEY, runId).apply()
                return Result.success()
            }

            val baseline = prefs.getLong(BASELINE_KEY, 0L)
            val notified = prefs.getLong(NOTIFIED_KEY, baseline)
            if (runId > baseline && runId > notified && status == "completed") {
                val conclusion = latest.optString("conclusion", "completed")
                postNotification(runId, latest.optInt("run_number"), conclusion)
                prefs.edit().putLong(NOTIFIED_KEY, runId).apply()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun postNotification(runId: Long, runNumber: Int, conclusion: String) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Builds concluídos",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifica quando uma nova compilação do App Offer termina."
            }
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            901,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val result = if (conclusion == "success") "Concluído com sucesso" else "Finalizado: " + conclusion
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Build App Offer #" + runNumber + " concluído")
            .setContentText(result)
            .setStyle(NotificationCompat.BigTextStyle().bigText(result + " • build ID " + runId))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(runNumber.coerceAtLeast(1), notification)
    }
}
