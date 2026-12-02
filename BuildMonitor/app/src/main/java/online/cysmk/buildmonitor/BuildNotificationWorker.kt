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
import java.util.concurrent.TimeUnit

class BuildNotificationWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object {
        const val WORK_NAME = "build-monitor-completed-build-notification"
        private const val CHANNEL_ID = "completed_builds"
        private const val PREFS = "build_notification_state"
        private const val LAST_RUN_ID = "last_seen_completed_run_id"
        private const val LAST_RELEASE_ID = "last_seen_release_id"
        private const val PROGRESS_NOTIFICATION_ID = 5206
        private const val REPO = "dejogos082-max/AppofferNoty"
    }

    private val manager by lazy {
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    override fun doWork(): Result {
        return try {
            checkLatestInProgressBuild()
            checkLatestCompletedBuild()
            checkLatestPublishedRelease()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun checkLatestInProgressBuild() {
        val raw = getJson(
            "https://api.github.com/repos/$REPO/actions/workflows/android-build.yml/runs?branch=main&status=in_progress&per_page=5"
        )
        val runs = JSONObject(raw).optJSONArray("workflow_runs") ?: org.json.JSONArray()
        var latest: JSONObject? = null
        var latestId = 0L
        for (i in 0 until runs.length()) {
            val item = runs.optJSONObject(i) ?: continue
            if (item.optString("head_branch") != "main" || item.optString("event") == "pull_request") continue
            if (!item.optString("path").endsWith("android-build.yml")) continue
            val id = item.optLong("id", 0L)
            if (id > latestId) {
                latestId = id
                latest = item
            }
        }
        val run = latest
        if (run == null || latestId <= 0L) {
            manager.cancel(PROGRESS_NOTIFICATION_ID)
            return
        }

        val jobsJson = JSONObject(getJson(
            "https://api.github.com/repos/$REPO/actions/runs/$latestId/jobs?per_page=100"
        ))
        val jobs = jobsJson.optJSONArray("jobs") ?: org.json.JSONArray()
        var totalSteps = 0
        var completedSteps = 0
        var activeSteps = 0
        for (i in 0 until jobs.length()) {
            val job = jobs.optJSONObject(i) ?: continue
            val steps = job.optJSONArray("steps") ?: org.json.JSONArray()
            for (j in 0 until steps.length()) {
                val step = steps.optJSONObject(j) ?: continue
                totalSteps++
                when (step.optString("status")) {
                    "completed" -> completedSteps++
                    "in_progress" -> activeSteps++
                }
            }
        }
        val percent = if (totalSteps > 0) (completedSteps * 100 / totalSteps).coerceIn(0, 100) else 0
        val detail = if (totalSteps > 0) {
            "$percent% • $completedSteps/$totalSteps etapas concluídas" +
                if (activeSteps > 0) " • $activeSteps em andamento" else ""
        } else "Build em andamento • aguardando etapas do workflow"

        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL_ID,
                "Builds e versões",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progresso da build e avisos de conclusão."
                setShowBadge(false)
            })
        }
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_url", run.optString("html_url"))
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            stableNotificationId("build-progress-intent:$latestId"),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Compilando App Offer #${run.optInt("run_number")}")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(pending)
            .setProgress(100, percent, totalSteps == 0)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        manager.notify(PROGRESS_NOTIFICATION_ID, notification)
    }

    private fun checkLatestCompletedBuild() {
        val raw = getJson(
            "https://api.github.com/repos/$REPO/actions/workflows/android-build.yml/runs?branch=main&status=completed&per_page=10"
        )
        val runs = JSONObject(raw).optJSONArray("workflow_runs") ?: return
        if (runs.length() == 0) return

        var latest: JSONObject? = null
        var highestId = 0L
        for (i in 0 until runs.length()) {
            val item = runs.optJSONObject(i) ?: continue
            if (item.optString("head_branch") != "main" || item.optString("event") == "pull_request") continue
            if (!item.optString("path").endsWith("android-build.yml")) continue
            val id = item.optLong("id", 0L)
            if (id > highestId) {
                highestId = id
                latest = item
            }
        }
        val run = latest ?: return
        val runId = run.optLong("id", 0L)
        if (runId <= 0L) return

        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(LAST_RUN_ID)) {
            // Establish an initial baseline; don't notify historical builds on first launch.
            prefs.edit().putLong(LAST_RUN_ID, runId).apply()
            return
        }

        val lastSeen = prefs.getLong(LAST_RUN_ID, 0L)
        if (runId <= lastSeen) return

        postNotification(
            notificationId = stableNotificationId("run:$runId"),
            requestCode = stableNotificationId("run-intent:$runId"),
            title = "Build App Offer #${run.optInt("run_number")} concluído",
            message = when (run.optString("conclusion")) {
                "success" -> "Build do App Offer concluída com sucesso."
                "failure" -> "A compilação do App Offer falhou."
                "cancelled" -> "A compilação do App Offer foi cancelada."
                else -> "Build finalizada: ${run.optString("conclusion", "completed")}."
            },
            details = "Build ID $runId",
            url = run.optString("html_url")
        )
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(PROGRESS_NOTIFICATION_ID)
        prefs.edit().putLong(LAST_RUN_ID, runId).apply()
    }

    private fun checkLatestPublishedRelease() {
        val raw = getJson("https://api.github.com/repos/$REPO/releases?per_page=10")
        val releases = org.json.JSONArray(raw)
        var latest: JSONObject? = null
        var highestId = 0L
        for (i in 0 until releases.length()) {
            val item = releases.optJSONObject(i) ?: continue
            if (item.optBoolean("draft", false) || item.optBoolean("prerelease", false)) continue
            val id = item.optLong("id", 0L)
            if (id > highestId) {
                highestId = id
                latest = item
            }
        }
        val release = latest ?: return
        val releaseId = release.optLong("id", 0L)
        if (releaseId <= 0L) return

        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(LAST_RELEASE_ID)) {
            // Establish a baseline so existing releases don't trigger a notification storm.
            prefs.edit().putLong(LAST_RELEASE_ID, releaseId).apply()
            return
        }

        val lastSeen = prefs.getLong(LAST_RELEASE_ID, 0L)
        if (releaseId <= lastSeen) return

        val tag = release.optString("tag_name", "nova versão")
        val title = release.optString("name").ifBlank { tag }
        postNotification(
            notificationId = stableNotificationId("release:$releaseId"),
            requestCode = stableNotificationId("release-intent:$releaseId"),
            title = "Nova versão do App Offer",
            message = "$title ($tag) foi publicada.",
            details = release.optString("body").take(400),
            url = release.optString("html_url")
        )
        prefs.edit().putLong(LAST_RELEASE_ID, releaseId).apply()
    }

    private fun getJson(url: String): String {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "MK-Build-Monitor-Android")
        // Use the same encrypted, device-local GitHub token as the foreground app.
        // This avoids exhausting the anonymous API quota during background checks.
        val token = try {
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
            prefs.getString("github_token", null)?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer ${token}")
        return client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Empty GitHub response")
        }
    }

    private fun postNotification(
        notificationId: Int,
        requestCode: Int,
        title: String,
        message: String,
        details: String,
        url: String
    ) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Builds e versões",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de builds concluídas e novas versões publicadas."
            }
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notification_url", url)
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (details.isBlank()) message else "$message\n$details"
            ))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        manager.notify(notificationId, notification)
    }

    private fun stableNotificationId(value: String): Int {
        return (value.hashCode() and 0x7fffffff).coerceAtLeast(1)
    }
}
