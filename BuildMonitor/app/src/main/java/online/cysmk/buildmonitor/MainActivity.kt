package online.cysmk.buildmonitor

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.ClipDrawable
import android.view.Gravity
import android.widget.*
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.core.content.FileProvider
import androidx.core.app.NotificationCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val repo = "dejogos082-max/AppofferNoty"
    private val client = OkHttpClient()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var releases: LinearLayout
    private lateinit var runs: LinearLayout
    private lateinit var saved: LinearLayout
    private lateinit var progressBox: LinearLayout
    private lateinit var progressLabel: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var retryButton: Button
    private lateinit var cancelButton: Button
    private var activeCall: okhttp3.Call? = null
    private var latestActiveRunId: Long = 0L
    private var apiRateRemaining: Int = 60
    private var lastDownloadUrl: String? = null
    private var lastDownloadTag: String? = null
    private var promptedInstallPath: String? = null
    private var downloadWorkLiveData: LiveData<List<WorkInfo>>? = null
    private var downloadWorkObserver: Observer<List<WorkInfo>>? = null
    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed) {
                loadData()
                refreshHandler.postDelayed(this, 300_000L)
            }
        }
    }

    private val bg = 0xFF0B1020.toInt()
    private val panel = 0xFF151D31.toInt()
    private val accent = 0xFF9B5CFF.toInt()
    private val cyan = 0xFF31D9FF.toInt()
    private val white = 0xFFF2F6FF.toInt()
    private val muted = 0xFFA9B7D0.toInt()
    private val green = 0xFF69E6B1.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = 0
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = AuraBackgroundDrawable()
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(dp(20), dp(16) + bars.top, dp(20), dp(16) + bars.bottom)
            insets
        }

        val scroll = ScrollView(this).apply { clipToPadding = false }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1A1238.toInt(), 0xFF101C38.toInt(), bg)
            ).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0xFF7654D9.toInt())
            }
        }
        header.addView(TextView(this).apply {
            text = "MK  /  BUILD MONITOR"
            textSize = 12f
            letterSpacing = .16f
            setTextColor(accent)
            setPadding(0, dp(4), 0, dp(8))
        })
        header.addView(TextView(this).apply {
            text = "Builds sob controle."
            textSize = 28f
            setTextColor(white)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "App Offer • versões, histórico e instalação"
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(8))
        })
        content.addView(header, params(bottom = 16))
        status = TextView(this).apply {
            text = "Conectando ao GitHub…"
            textSize = 14f
            setTextColor(green)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
        }
        content.addView(status, params(bottom = 12))
        content.addView(Button(this).apply {
            text = "⟳  Atualizar dados"
            setOnClickListener { loadData() }
        }, params(bottom = 12))
        content.addView(Button(this).apply {
            text = "Configurar acesso GitHub"
            setOnClickListener { showGithubTokenDialog() }
        }, params(bottom = 12))

        progressBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
            visibility = View.GONE
        }
        progressLabel = TextView(this).apply { textSize = 14f; setTextColor(white) }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressDrawable = AuraProgressDrawable()
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }
        retryButton = Button(this).apply {
            text = "Tentar novamente"
            visibility = View.GONE
            setOnClickListener {
                val url = lastDownloadUrl
                val tag = lastDownloadTag
                if (url != null && tag != null) downloadApk(url, tag)
            }
        }
        progressBox.addView(progressLabel)
        progressBox.addView(progressBar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(12) })
        progressBox.addView(retryButton)
        cancelButton = Button(this).apply {
            text = "Cancelar download"
            visibility = View.GONE
            setOnClickListener { activeCall?.cancel() }
        }
        progressBox.addView(cancelButton)
        content.addView(progressBox, params(bottom = 14))

        content.addView(sectionTitle("VERSÕES PUBLICADAS"))
        releases = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(releases)
        content.addView(sectionTitle("MINHAS VERSÕES"))
        content.addView(TextView(this).apply {
            text = "APK guardados neste dispositivo. Instale uma versão antiga para voltar atrás ou exclua-a para liberar espaço."
            textSize = 13f
            setTextColor(muted)
            setPadding(0, 0, 0, dp(8))
        })
        saved = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(saved)
        content.addView(sectionTitle("BUILDS RECENTES"))
        runs = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(runs)
        content.addView(Button(this).apply {
            text = "Abrir GitHub Actions"
            setOnClickListener { openUrl("https://github.com/" + repo + "/actions") }
        }, params(top = 16))

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        styleButtons(root)

        scheduleNotifications()
        askNotificationPermission()
        renderSavedApks()
        loadData()
    }

    override fun onResume() {
        super.onResume()
        handleInstallIntent(intent)
        refreshHandler.removeCallbacks(refreshRunnable)
        refreshHandler.postDelayed(refreshRunnable, 30_000L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInstallIntent(intent)
    }

    private fun handleInstallIntent(source: Intent?) {
        if (source == null) return
        val notificationUrl = source.getStringExtra("notification_url")
        if (!notificationUrl.isNullOrBlank()) {
            source.removeExtra("notification_url")
            openUrl(notificationUrl)
        }
        val path = source.getStringExtra("install_apk_path") ?: return
        source.removeExtra("install_apk_path")
        val file = File(path)
        if (!file.exists() || file.length() <= 0L || promptedInstallPath == path) return
        promptedInstallPath = path
        window.decorView.post { if (!isFinishing && !isDestroyed) showInstallPrompt(file) }
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun styleButtons(view: View) {
        if (view is Button) {
            val label = view.text.toString().lowercase(java.util.Locale.ROOT)
            val primary = label.contains("instalar") || label.contains("baixar e guardar") || label.contains("atualizar dados")
            val fill = if (primary) GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF6B2BDF.toInt(), 0xFF9B35F5.toInt(), 0xFF315FEA.toInt())
            ) else GradientDrawable().apply { setColor(panel) }
            fill.cornerRadius = dp(18).toFloat()
            fill.setStroke(dp(1), if (primary) 0xFFB99BFF.toInt() else 0xFF55458D.toInt())
            val mask = GradientDrawable().apply {
                setColor(0xFFFFFFFF.toInt())
                cornerRadius = dp(18).toFloat()
            }
            view.background = RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x66B9A0FF.toInt()),
                fill,
                mask
            )
            view.setTextColor(white)
            view.isAllCaps = false
            view.setPadding(dp(16), dp(10), dp(16), dp(10))
            view.elevation = dp(if (primary) 5 else 2).toFloat()
            view.minimumHeight = dp(48)
        } else if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) styleButtons(view.getChildAt(i))
        }
    }

    private fun scheduleNotifications() {
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()
        val workManager = WorkManager.getInstance(this)

        // Run a background check soon after the app is opened, even if it is then closed.
        val immediate = androidx.work.OneTimeWorkRequestBuilder<BuildNotificationWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            "${BuildNotificationWorker.WORK_NAME}-startup",
            androidx.work.ExistingWorkPolicy.KEEP,
            immediate
        )

        // Keep the periodic schedule stable; UPDATE on every launch could alter its timing.
        val periodic = PeriodicWorkRequestBuilder<BuildNotificationWorker>(15, TimeUnit.MINUTES, 5, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            BuildNotificationWorker.WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, periodic
        )
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2201)
    }

    private fun showBuildProgressNotification(
        run: org.json.JSONObject,
        percent: Int,
        completedSteps: Int,
        totalSteps: Int,
        activeSteps: Int
    ) {
        val manager = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                "completed_builds",
                "Builds e versões",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progresso da compilação do App Offer."
                setShowBadge(false)
            })
        }
        val runId = run.optLong("id", 0L)
        val detail = if (totalSteps > 0) {
            "$percent% • $completedSteps/$totalSteps etapas concluídas" +
                if (activeSteps > 0) " • $activeSteps em andamento" else ""
        } else "Build em andamento • aguardando etapas do workflow"
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_url", run.optString("html_url"))
        }
        val pending = android.app.PendingIntent.getActivity(
            this, ("build-progress-intent:$runId".hashCode() and 0x7fffffff), intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "completed_builds")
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
        manager.notify(5206, notification)
    }

    private fun checkCompletedBuildNotification(runArray: org.json.JSONArray) {
        var latest: org.json.JSONObject? = null
        var latestId = 0L
        for (i in 0 until runArray.length()) {
            val run = runArray.optJSONObject(i) ?: continue
            if (run.optString("status") != "completed") continue
            if (run.optString("head_branch") != "main" || run.optString("event") == "pull_request") continue
            if (!run.optString("path").endsWith("android-build.yml")) continue
            val id = run.optLong("id", 0L)
            if (id > latestId) {
                latestId = id
                latest = run
            }
        }
        val run = latest ?: return
        val prefs = getSharedPreferences("build_notification_state", MODE_PRIVATE)
        if (!prefs.contains("last_seen_completed_run_id")) {
            prefs.edit().putLong("last_seen_completed_run_id", latestId).apply()
            return
        }
        if (latestId <= prefs.getLong("last_seen_completed_run_id", 0L)) return

        val manager = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                "completed_builds",
                "Builds e versões",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Avisos quando uma build do App Offer termina." })
        }
        val result = run.optString("conclusion")
        val message = when (result) {
            "success" -> "Build concluída com sucesso. A publicação do APK pode levar mais alguns instantes."
            "failure" -> "A build terminou com erro. Toque para abrir os logs."
            "cancelled" -> "A build foi cancelada."
            else -> "Build finalizada: $result"
        }
        val url = run.optString("html_url")
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_url", url)
        }
        val pending = android.app.PendingIntent.getActivity(
            this, ("run-intent:$latestId".hashCode() and 0x7fffffff), intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "completed_builds")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Build App Offer #${run.optInt("run_number")} concluída")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        manager.cancel(5206)
        manager.notify(("run:$latestId".hashCode() and 0x7fffffff).coerceAtLeast(1), notification)
        prefs.edit().putLong("last_seen_completed_run_id", latestId).apply()
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        letterSpacing = .12f
        setTextColor(accent)
        setPadding(0, dp(18), 0, dp(10))
    }

    private fun secureGithubPrefs(): android.content.SharedPreferences {
        val masterKey = MasterKey.Builder(this)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            this,
            "github_credentials",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun showGithubTokenDialog() {
        val prefs = secureGithubPrefs()
        val input = EditText(this).apply {
            hint = "github_pat_…"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("github_token", null) ?: "")
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Acesso GitHub")
            .setMessage("Para evitar o limite anônimo da API, use um Fine-grained Personal Access Token restrito ao repositório AppofferNoty, com Actions: Read-only e Contents: Read-only (Metadata: Read-only é obrigatória). O token fica criptografado neste dispositivo e não é incluído no APK.")
            .setView(input)
            .setNeutralButton("Remover token") { _, _ ->
                prefs.edit().remove("github_token").apply()
                Toast.makeText(this, "Token removido. O acesso volta ao limite público.", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Salvar") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isEmpty()) {
                    Toast.makeText(this, "Cole um token válido.", Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit().putString("github_token", value).apply()
                    Toast.makeText(this, "Token salvo com criptografia local.", Toast.LENGTH_SHORT).show()
                    loadData()
                }
            }
            .show()
    }

    private fun request(url: String): String {
        val builder = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "MK-Build-Monitor-Android")
        val token = secureGithubPrefs().getString("github_token", null)?.trim()
        if (token.isNullOrBlank()) {
            throw IOException("Token GitHub não configurado. Toque em Configurar acesso GitHub.")
        }
        builder.header("Authorization", "Bearer " + token)
        val request = builder.build()
        client.newCall(request).execute().use { response ->
            apiRateRemaining = response.header("X-RateLimit-Remaining")?.toIntOrNull() ?: apiRateRemaining
            if (!response.isSuccessful) {
                val resetEpoch = response.header("X-RateLimit-Reset")?.toLongOrNull()
                val resetText = if (resetEpoch != null) java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("pt", "BR")).format(java.util.Date(resetEpoch * 1000L)) else null
                val detail = if (response.code == 403 && apiRateRemaining == 0) {
                    "limite público da API GitHub atingido" + (resetText?.let { "; libera às $it" } ?: "")
                } else "GitHub HTTP " + response.code
                throw IOException(detail)
            }
            return response.body?.string() ?: throw IOException("Resposta vazia do GitHub")
        }
    }

    private fun loadData() {
        status.text = "Sincronizando com o GitHub…"
        io.execute {
            val prefs = getSharedPreferences("github_api_cache", MODE_PRIVATE)
            try {
                val releaseText = request("https://api.github.com/repos/" + repo + "/releases?per_page=20")
                val runText = request("https://api.github.com/repos/" + repo + "/actions/runs?per_page=15")
                prefs.edit().putString("releases_json", releaseText).putString("runs_json", runText).putLong("saved_at", System.currentTimeMillis()).apply()
                renderData(org.json.JSONArray(releaseText), org.json.JSONObject(runText).getJSONArray("workflow_runs"), null)
            } catch (e: Exception) {
                val cachedReleases = prefs.getString("releases_json", null)
                val cachedRuns = prefs.getString("runs_json", null)
                if (cachedReleases != null && cachedRuns != null) {
                    try {
                        val savedAt = prefs.getLong("saved_at", 0L)
                        val ageHours = if (savedAt > 0L) ((System.currentTimeMillis() - savedAt) / 3_600_000L).coerceAtLeast(0L) else -1L
                        val age = if (ageHours >= 0) " de ${ageHours}h" else ""
                        renderData(org.json.JSONArray(cachedReleases), org.json.JSONObject(cachedRuns).getJSONArray("workflow_runs"), "API indisponível (${e.message}); exibindo cache$age")
                    } catch (_: Exception) { runOnUiThread { status.text = "Falha ao consultar GitHub: " + e.message } }
                } else { runOnUiThread { status.text = "GitHub indisponível: " + e.message + ". Atualize após o limite resetar." } }
            }
        }
    }

    private fun renderData(releaseArray: org.json.JSONArray, runArray: org.json.JSONArray, warning: String?) {
        runOnUiThread {
            releases.removeAllViews()
            runs.removeAllViews()
            latestActiveRunId = (0 until runArray.length()).mapNotNull { index ->
                val item = runArray.optJSONObject(index) ?: return@mapNotNull null
                if (item.optString("path").endsWith("android-build.yml") && item.optString("head_branch") == "main" && item.optString("event") != "pull_request" && (item.optString("status") == "in_progress" || item.optString("status") == "queued")) item.optLong("id").takeIf { it > 0L } else null
            }.maxOrNull() ?: 0L
            checkCompletedBuildNotification(runArray)
            if (latestActiveRunId == 0L) (getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(5206)
            status.text = warning ?: (releaseArray.length().toString() + " versões publicadas  •  " + runArray.length() + " builds recentes")
            if (releaseArray.length() == 0) addMessage(releases, "Nenhuma versão publicada ainda.")
            for (i in 0 until releaseArray.length()) addRelease(releaseArray.getJSONObject(i))
            if (runArray.length() == 0) addMessage(runs, "Nenhuma compilação encontrada.")
            for (i in 0 until runArray.length()) addRun(runArray.getJSONObject(i))
        }
    }

    private fun addRelease(release: org.json.JSONObject) {
        val assets = release.optJSONArray("assets") ?: org.json.JSONArray()
        var apkUrl: String? = null
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            if (name.equals("AppofferNoty.apk", true) || name.endsWith(".apk", true)) {
                apkUrl = asset.optString("url")
                apkSize = asset.optLong("size")
                break
            }
        }
        val card = makeCard()
        card.addView(TextView(this).apply {
            text = release.optString("name", release.optString("tag_name"))
            textSize = 17f
            setTextColor(white)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = release.optString("tag_name") + "  •  " + release.optString("published_at").replace("T", " ").take(16) +
                if (apkUrl != null) "\nAPK  •  " + formatBytes(apkSize) else "\nAPK não encontrado nesta versão"
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(8))
        })
        if (apkUrl != null) {
            val url = apkUrl
            val tag = release.optString("tag_name")
            val safeTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val cached = File(apkFolder(), "AppOffer-" + safeTag + ".apk")
            card.addView(Button(this).apply {
                text = if (cached.exists() && cached.length() > 0L) "✓  Instalar versão salva" else "↓  Baixar e guardar"
                setOnClickListener {
                    if (cached.exists() && cached.length() > 0L) showInstallPrompt(cached)
                    else downloadApk(url, tag)
                }
            })
        }
        card.addView(Button(this).apply {
            text = "Detalhes da versão"
            setOnClickListener { openUrl(release.optString("html_url")) }
        })
        styleButtons(card)
        releases.addView(card, params(bottom = 10))
    }

    private fun addRun(run: org.json.JSONObject) {
        val runId = run.optLong("id")
        val runStatus = run.optString("status")
        val card = makeCard()
        val state = if (runStatus == "completed") run.optString("conclusion") else runStatus
        val color = when (state) {
            "success" -> green
            "failure", "cancelled" -> 0xFFFF8292.toInt()
            else -> accent
        }
        card.addView(TextView(this).apply {
            text = "#" + run.optInt("run_number") + "  •  " + run.optString("name")
            textSize = 15f
            setTextColor(white)
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = state + "  •  " + run.optString("created_at").replace("T", " ").take(16)
            textSize = 13f
            setTextColor(color)
            setPadding(0, dp(6), 0, dp(8))
        })

        val buildProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = if (runStatus == "completed" && state == "success") 100 else 0
            progressDrawable = AuraProgressDrawable()
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            isIndeterminate = runStatus == "queued"
        }
        card.addView(buildProgress, LinearLayout.LayoutParams(-1, dp(7)).apply {
            bottomMargin = dp(6)
        })
        val progressText = TextView(this).apply {
            text = if (runStatus == "completed" && state == "success") "100% • concluído"
                else if (runStatus == "queued") "Na fila do GitHub Actions"
                else if (runStatus == "in_progress") "Calculando etapas concluídas…"
                else "Build finalizada"
            textSize = 12f
            setTextColor(cyan)
            setPadding(0, 0, 0, dp(8))
        }
        card.addView(progressText)

        val jobDetails = TextView(this).apply {
            text = if (runStatus == "in_progress" || runStatus == "queued") "Consultando jobs e etapas do workflow…"
                else "Execução finalizada • consulte os logs para detalhes"
            textSize = 12f
            setTextColor(muted)
            setPadding(0, 0, 0, dp(8))
        }
        card.addView(jobDetails)
        card.addView(Button(this).apply {
            text = "Abrir logs"
            setOnClickListener { openUrl(run.optString("html_url")) }
        })
        styleButtons(card)
        runs.addView(card, params(bottom = 10))

        if (runId == latestActiveRunId && runId > 0L && apiRateRemaining > 1 && (runStatus == "in_progress" || runStatus == "queued")) {
            io.execute {
                try {
                    val json = org.json.JSONObject(request(
                        "https://api.github.com/repos/" + repo + "/actions/runs/" + runId + "/jobs?per_page=100"
                    ))
                    val jobs = json.optJSONArray("jobs") ?: org.json.JSONArray()
                    val lines = StringBuilder()
                    var totalSteps = 0
                    var completedSteps = 0
                    var activeSteps = 0
                    for (i in 0 until jobs.length()) {
                        val job = jobs.optJSONObject(i) ?: continue
                        lines.append(job.optString("name")).append(" — ")
                            .append(job.optString("status"))
                        if (job.optString("conclusion").isNotBlank())
                            lines.append(" (").append(job.optString("conclusion")).append(")")
                        lines.append("\n")
                        val steps = job.optJSONArray("steps") ?: org.json.JSONArray()
                        for (j in 0 until steps.length()) {
                            val step = steps.optJSONObject(j) ?: continue
                            totalSteps++
                            if (step.optString("status") == "completed") completedSteps++
                            if (step.optString("status") == "in_progress") activeSteps++
                            lines.append("  • ").append(step.optString("name"))
                                .append(": ").append(step.optString("status"))
                            if (step.optString("conclusion").isNotBlank())
                                lines.append(" / ").append(step.optString("conclusion"))
                            lines.append("\\n")
                        }
                    }
                    val percent = if (totalSteps > 0) (completedSteps * 100 / totalSteps).coerceIn(0, 100) else 0
                    val detailText = if (lines.isEmpty()) "Ainda não há jobs disponíveis nesta execução." else lines.toString().trim()
                    runOnUiThread {
                        if (jobDetails.isAttachedToWindow) {
                            jobDetails.text = detailText
                            buildProgress.isIndeterminate = false
                            buildProgress.progress = percent
                            progressText.text = if (totalSteps > 0)
                                "$percent% • $completedSteps/$totalSteps etapas concluídas" +
                                    if (activeSteps > 0) " • $activeSteps em andamento" else ""
                            else "Aguardando o GitHub Actions disponibilizar as etapas"
                            showBuildProgressNotification(run, percent, completedSteps, totalSteps, activeSteps)
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        if (jobDetails.isAttachedToWindow)
                            jobDetails.text = "Não foi possível carregar os jobs agora: " + (e.message ?: "erro de rede")
                    }
                }
            }
        }
    }

    private fun downloadApk(url: String, tag: String) {
        lastDownloadUrl = url
        lastDownloadTag = tag
        val safeTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val finalFile = File(apkFolder(), "AppOffer-$safeTag.apk")
        if (finalFile.exists() && finalFile.length() > 0L) {
            progressBox.visibility = View.VISIBLE
            progressBar.isIndeterminate = false
            progressBar.progress = 100
            progressLabel.text = "Esta versão já está guardada localmente."
            retryButton.visibility = View.GONE
            cancelButton.visibility = View.GONE
            renderSavedApks()
            showInstallPrompt(finalFile)
            return
        }

        val workName = ApkDownloadWorker.uniqueName(tag)
        val request = androidx.work.OneTimeWorkRequestBuilder<ApkDownloadWorker>()
            .setInputData(androidx.work.workDataOf(
                ApkDownloadWorker.KEY_URL to url,
                ApkDownloadWorker.KEY_TAG to tag
            ))
            .setConstraints(androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build())
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniqueWork(
            workName, androidx.work.ExistingWorkPolicy.KEEP, request
        )
        progressBox.visibility = View.VISIBLE
        progressLabel.text = "Download em segundo plano: $tag"
        progressBar.isIndeterminate = true
        retryButton.visibility = View.GONE
        cancelButton.visibility = View.VISIBLE
        cancelButton.setOnClickListener { WorkManager.getInstance(this).cancelUniqueWork(workName) }

        downloadWorkObserver?.let { observer -> downloadWorkLiveData?.removeObserver(observer) }
        val workLiveData = WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData(workName)
        val workObserver = Observer<List<WorkInfo>> { infos ->
            val info = infos.firstOrNull() ?: return@Observer
            when (info.state) {
                androidx.work.WorkInfo.State.RUNNING -> {
                    val percent = info.progress.getInt(ApkDownloadWorker.KEY_PROGRESS, 0)
                    val downloaded = info.progress.getLong(ApkDownloadWorker.KEY_DOWNLOADED, 0L)
                    val total = info.progress.getLong(ApkDownloadWorker.KEY_TOTAL, 0L)
                    progressBar.isIndeterminate = total <= 0L
                    if (total > 0L) progressBar.progress = percent
                    progressLabel.text = if (total > 0L)
                        "$percent%  •  ${formatBytes(downloaded)} / ${formatBytes(total)}"
                    else "${formatBytes(downloaded)} baixados • continuando em segundo plano"
                    cancelButton.visibility = View.VISIBLE
                    retryButton.visibility = View.GONE
                }
                androidx.work.WorkInfo.State.ENQUEUED -> {
                    progressBar.isIndeterminate = true
                    progressLabel.text = "Aguardando conexão ou nova tentativa…"
                    cancelButton.visibility = View.VISIBLE
                }
                androidx.work.WorkInfo.State.SUCCEEDED -> {
                    progressBar.isIndeterminate = false
                    progressBar.progress = 100
                    progressLabel.text = "Download concluído • APK salvo no dispositivo"
                    cancelButton.visibility = View.GONE
                    retryButton.visibility = View.GONE
                    renderSavedApks()
                    val apkPath = info.outputData.getString("apk_path")
                        ?: File(apkFolder(), "AppOffer-${(info.outputData.getString(ApkDownloadWorker.KEY_TAG) ?: lastDownloadTag ?: "").replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk").absolutePath
                    val downloadedApk = File(apkPath)
                    if (hasWindowFocus() && downloadedApk.exists() && downloadedApk.length() > 0L && promptedInstallPath != apkPath) {
                        promptedInstallPath = apkPath
                        showInstallPrompt(downloadedApk)
                    }
                }
                androidx.work.WorkInfo.State.CANCELLED -> {
                    progressBar.isIndeterminate = false
                    progressLabel.text = "Download cancelado"
                    cancelButton.visibility = View.GONE
                    retryButton.visibility = View.VISIBLE
                }
                androidx.work.WorkInfo.State.FAILED -> {
                    progressBar.isIndeterminate = false
                    progressLabel.text = "Não foi possível baixar esta versão."
                    cancelButton.visibility = View.GONE
                    retryButton.visibility = View.VISIBLE
                }
                else -> Unit
            }
        }
        downloadWorkLiveData = workLiveData
        downloadWorkObserver = workObserver
        workLiveData.observeForever(workObserver)
    }

    private fun renderSavedApks() {
        saved.removeAllViews()
        val files = apkFolder().listFiles { file -> file.isFile && file.extension.equals("apk", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
        val totalBytes = files.sumOf { it.length() }
        saved.addView(TextView(this).apply {
            text = "${files.size} APK guardado(s)  •  ${formatBytes(totalBytes)} usados"
            textSize = 13f
            setTextColor(cyan)
            setPadding(0, 0, 0, dp(10))
        })
        if (files.isEmpty()) {
            addMessage(saved, "Nenhum APK guardado localmente.")
            return
        }
        for (file in files) {
            val card = makeCard()
            card.addView(TextView(this).apply {
                text = file.nameWithoutExtension.removePrefix("AppOffer-")
                textSize = 16f
                setTextColor(white)
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                val date = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date(file.lastModified()))
                text = formatBytes(file.length()) + "  •  " + date
                textSize = 13f
                setTextColor(muted)
                setPadding(0, dp(5), 0, dp(8))
            })
            card.addView(Button(this).apply {
                text = "Instalar / voltar para esta versão"
                setOnClickListener { showInstallPrompt(file) }
            })
            card.addView(Button(this).apply {
                text = "Excluir do cache"
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Excluir APK?")
                        .setMessage("O arquivo " + file.name + " será removido do armazenamento local.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Excluir") { _, _ ->
                            file.delete()
                            renderSavedApks()
                        }.show()
                }
            })
            styleButtons(card)
            saved.addView(card, params(bottom = 10))
        }
    }

    private fun showInstallPrompt(file: File) {
        AlertDialog.Builder(this)
            .setTitle("Instalar versão")
            .setMessage("O Android abrirá o instalador para confirmar a instalação ou atualização do App Offer.")
            .setNegativeButton("Agora não", null)
            .setPositiveButton("Continuar") { _, _ -> installApk(file) }
            .show()
    }

    private fun installApk(file: File) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + packageName)))
            Toast.makeText(this, "Autorize instalar apps desta fonte e toque em instalar novamente.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Não foi possível abrir o instalador: " + e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun apkFolder() = File(filesDir, "apk-cache")

    private fun makeCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(12))
        setBackgroundColor(panel)
    }

    private fun addMessage(parent: LinearLayout, message: String) {
        parent.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(12))
        })
    }

    private fun params(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply {
        if (top > 0) topMargin = dp(top)
        if (bottom > 0) bottomMargin = dp(bottom)
    }

    private fun openUrl(url: String) {
        if (url.isNotBlank()) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return bytes.toString() + " B"
        if (bytes < 1024 * 1024) return (bytes / 1024).toString() + " KB"
        if (bytes < 1024L * 1024L * 1024L) return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        return String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        downloadWorkObserver?.let { observer -> downloadWorkLiveData?.removeObserver(observer) }
        downloadWorkObserver = null
        downloadWorkLiveData = null
        activeCall?.cancel()
        io.shutdownNow()
        super.onDestroy()
    }
}
