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
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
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
    private var lastDownloadUrl: String? = null
    private var lastDownloadTag: String? = null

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
            setBackgroundColor(bg)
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

        progressBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
            visibility = View.GONE
        }
        progressLabel = TextView(this).apply { textSize = 14f; setTextColor(white) }
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            progressDrawable = LayerDrawable(arrayOf(
                GradientDrawable().apply {
                    setColor(0xFF252B48.toInt())
                    cornerRadius = dp(12).toFloat()
                },
                ClipDrawable(GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(accent, cyan)
                ).apply { cornerRadius = dp(12).toFloat() }, Gravity.START, ClipDrawable.HORIZONTAL)
            )).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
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
        val request = PeriodicWorkRequestBuilder<BuildNotificationWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            BuildNotificationWorker.WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
        )
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2201)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        letterSpacing = .12f
        setTextColor(accent)
        setPadding(0, dp(18), 0, dp(10))
    }

    private fun request(url: String): String {
        val request = Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub HTTP " + response.code)
            return response.body?.string() ?: throw IOException("Resposta vazia do GitHub")
        }
    }

    private fun loadData() {
        status.text = "Sincronizando com o GitHub…"
        releases.removeAllViews()
        runs.removeAllViews()
        io.execute {
            try {
                val releaseArray = org.json.JSONArray(request("https://api.github.com/repos/" + repo + "/releases?per_page=20"))
                val runArray = org.json.JSONObject(request("https://api.github.com/repos/" + repo + "/actions/runs?per_page=15"))
                    .getJSONArray("workflow_runs")
                runOnUiThread {
                    status.text = releaseArray.length().toString() + " versões publicadas  •  " + runArray.length() + " builds recentes"
                    if (releaseArray.length() == 0) addMessage(releases, "Nenhuma versão publicada ainda.")
                    for (i in 0 until releaseArray.length()) addRelease(releaseArray.getJSONObject(i))
                    if (runArray.length() == 0) addMessage(runs, "Nenhuma compilação encontrada.")
                    for (i in 0 until runArray.length()) addRun(runArray.getJSONObject(i))
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Falha ao consultar GitHub: " + e.message }
            }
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
                apkUrl = asset.optString("browser_download_url")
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
        releases.addView(card, params(bottom = 10))
    }

    private fun addRun(run: org.json.JSONObject) {
        val card = makeCard()
        val state = if (run.optString("status") == "completed") run.optString("conclusion") else run.optString("status")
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
        card.addView(Button(this).apply {
            text = "Abrir logs"
            setOnClickListener { openUrl(run.optString("html_url")) }
        })
        runs.addView(card, params(bottom = 10))
    }

    private fun downloadApk(url: String, tag: String) {
        lastDownloadUrl = url
        lastDownloadTag = tag
        progressBox.visibility = View.VISIBLE
        retryButton.visibility = View.GONE
        cancelButton.visibility = View.VISIBLE
        progressBar.isIndeterminate = true
        progressLabel.text = "Iniciando download de " + tag + "…"
        val folder = apkFolder()
        folder.mkdirs()
        val safeTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val finalFile = File(folder, "AppOffer-" + safeTag + ".apk")
        val tempFile = File(folder, "AppOffer-" + safeTag + ".apk.part")
        if (finalFile.exists() && finalFile.length() > 0L) {
            progressBar.isIndeterminate = false
            progressBar.progress = 100
            progressLabel.text = "Esta versão já está guardada localmente."
            cancelButton.visibility = View.GONE
            renderSavedApks()
            showInstallPrompt(finalFile)
            return
        }
        activeCall?.cancel()
        io.execute {
            try {
                val call = client.newCall(Request.Builder().url(url).build())
                activeCall = call
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download HTTP " + response.code)
                    val body = response.body ?: throw IOException("Arquivo vazio")
                    val total = body.contentLength()
                    var downloaded = 0L
                    val started = System.nanoTime()
                    body.byteStream().use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (call.isCanceled()) throw IOException("Download cancelado")
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                downloaded += count
                                val percent = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                                val elapsed = (System.nanoTime() - started) / 1_000_000_000.0
                                val speed = if (elapsed > 0) downloaded / elapsed else 0.0
                                runOnUiThread {
                                    progressBar.isIndeterminate = total <= 0
                                    if (total > 0) progressBar.progress = percent
                                    progressLabel.text = if (total > 0)
                                        percent.toString() + "%  •  " + formatBytes(downloaded) + " / " + formatBytes(total) +
                                            "\n" + formatBytes(speed.toLong()) + "/s"
                                    else formatBytes(downloaded) + " baixados"
                                }
                            }
                        }
                    }
                }
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                runOnUiThread {
                    progressBar.isIndeterminate = false
                    progressBar.progress = 100
                    progressLabel.text = "Download concluído  •  " + formatBytes(finalFile.length())
                    retryButton.visibility = View.GONE
                    cancelButton.visibility = View.GONE
                    renderSavedApks()
                    showInstallPrompt(finalFile)
                }
            } catch (e: Exception) {
                tempFile.delete()
                runOnUiThread {
                    progressBar.isIndeterminate = false
                    progressLabel.text = if (e.message == "Download cancelado") "Download cancelado" else "Erro no download: " + e.message
                    retryButton.visibility = View.VISIBLE
                    cancelButton.visibility = View.GONE
                }
            }
        }
    }

    private fun renderSavedApks() {
        saved.removeAllViews()
        val files = apkFolder().listFiles { file -> file.isFile && file.extension.equals("apk", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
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
        activeCall?.cancel()
        io.shutdownNow()
        super.onDestroy()
    }
}
