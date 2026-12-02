package online.cysmk.buildmonitor

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val repo = "dejogos082-max/AppofferNoty"
    private val client = OkHttpClient()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var releases: LinearLayout
    private lateinit var runs: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "APK Build • App Offer"
            textSize = 25f
            setPadding(0, 0, 0, 8)
        })
        root.addView(TextView(this).apply {
            text = "Versões públicas e histórico das compilações"
            textSize = 15f
        })
        status = TextView(this).apply {
            text = "Carregando dados do GitHub…"
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Atualizar"
            setOnClickListener { loadData() }
        })
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(sectionTitle("Versões para baixar"))
        releases = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(releases)
        content.addView(sectionTitle("Compilações recentes"))
        runs = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(runs)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Button(this).apply {
            text = "Abrir GitHub Actions"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$repo/actions")))
            }
        })
        setContentView(root)
        loadData()
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 19f
        setPadding(0, 18, 0, 8)
    }

    private fun request(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
            return response.body?.string() ?: throw IOException("Resposta vazia do GitHub")
        }
    }

    private fun loadData() {
        status.text = "Atualizando versões e builds…"
        releases.removeAllViews()
        runs.removeAllViews()
        io.execute {
            try {
                val releaseArray = JSONArray(request("https://api.github.com/repos/$repo/releases?per_page=20"))
                val runArray = JSONObject(request("https://api.github.com/repos/$repo/actions/runs?per_page=15"))
                    .getJSONArray("workflow_runs")
                runOnUiThread {
                    status.text = "${releaseArray.length()} versão(ões) publicada(s) • ${runArray.length()} compilações recentes"
                    if (releaseArray.length() == 0) addMessage(releases, "Ainda não há versões publicadas. Quando uma compilação principal terminar com sucesso, o APK será publicado aqui.")
                    for (i in 0 until releaseArray.length()) addRelease(releaseArray.getJSONObject(i))
                    if (runArray.length() == 0) addMessage(runs, "Nenhuma compilação encontrada.")
                    for (i in 0 until runArray.length()) addRun(runArray.getJSONObject(i))
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Não foi possível consultar o GitHub: ${e.message}" }
            }
        }
    }

    private fun addRelease(release: JSONObject) {
        val assets = release.optJSONArray("assets") ?: JSONArray()
        var apkUrl: String? = null
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name").equals("AppofferNoty.apk", true)) {
                apkUrl = asset.optString("browser_download_url")
                apkSize = asset.optLong("size")
                break
            }
        }
        val card = card()
        card.addView(TextView(this).apply {
            text = release.optString("name", release.optString("tag_name"))
            textSize = 17f
        })
        card.addView(TextView(this).apply {
            text = "${release.optString("tag_name")} • ${release.optString("published_at").replace("T", " ").take(16)}" +
                if (apkUrl != null) "\nAPK • ${formatBytes(apkSize)}" else "\nAPK não encontrado nesta versão"
            textSize = 14f
            setPadding(0, 5, 0, 8)
        })
        if (apkUrl != null) {
            val url = apkUrl
            card.addView(Button(this).apply {
                text = "Baixar APK"
                setOnClickListener { downloadApk(url, release.optString("tag_name")) }
            })
        }
        card.addView(Button(this).apply {
            text = "Detalhes da versão"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.optString("html_url"))))
            }
        })
        releases.addView(card)
        addDivider(releases)
    }

    private fun addRun(run: JSONObject) {
        val card = card()
        val conclusion = run.optString("conclusion").ifBlank { "em andamento" }
        val state = run.optString("status")
        val result = if (state == "completed") conclusion else state
        card.addView(TextView(this).apply {
            text = "#${run.optInt("run_number")} • ${run.optString("name")}\n$result • ${run.optString("created_at").replace("T", " ").take(16)}"
            textSize = 15f
        })
        card.addView(Button(this).apply {
            text = "Ver logs e detalhes"
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(run.optString("html_url"))))
            }
        })
        runs.addView(card)
        addDivider(runs)
    }

    private fun downloadApk(url: String, tag: String) {
        status.text = "Baixando APK $tag…"
        io.execute {
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download HTTP ${response.code}")
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, "AppOffer-${tag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")
                        put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                        put(MediaStore.Downloads.RELATIVE_PATH, "Download/App Offer")
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Não foi possível criar o arquivo em Downloads")
                    contentResolver.openOutputStream(uri)?.use { out ->
                        response.body?.byteStream()?.use { input -> input.copyTo(out) }
                            ?: throw IOException("Arquivo APK vazio")
                    } ?: throw IOException("Não foi possível gravar o APK")
                }
                runOnUiThread { status.text = "APK $tag salvo em Downloads/App Offer." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Falha ao baixar: ${e.message}" }
            }
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(14, 12, 14, 12)
    }

    private fun addMessage(parent: LinearLayout, message: String) {
        parent.addView(TextView(this).apply { text = message; textSize = 14f; setPadding(0, 8, 0, 12) })
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply { setBackgroundColor(0xFFE0E0E0.toInt()) },
            LinearLayout.LayoutParams(-1, 1))
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        if (bytes < 1024 * 1024) return "${bytes / 1024} KB"
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
