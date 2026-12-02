package online.cysmk.buildmonitor

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.View
import android.widget.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val repo = "dejogos082-max/AppofferNoty"
    private val client = OkHttpClient()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var releases: LinearLayout
    private lateinit var runs: LinearLayout
    private lateinit var jksLabel: TextView
    private lateinit var inputLabel: TextView
    private lateinit var aliasField: EditText
    private lateinit var storePasswordField: EditText
    private lateinit var keyPasswordField: EditText
    private var jksBytes: ByteArray? = null
    private var inputUri: Uri? = null
    private var inputName: String = "artifact"

    companion object {
        private const val PICK_JKS = 101
        private const val PICK_ARTIFACT = 102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "MK Build Monitor"
            textSize = 26f
            setPadding(0, 0, 0, 8)
        })
        root.addView(TextView(this).apply {
            text = "APK e AAB • histórico de builds • assinatura local"
            textSize = 15f
        })
        status = TextView(this).apply {
            text = "Carregando dados do GitHub…"
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Atualizar versões e builds"
            setOnClickListener { loadData() }
        })

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(sectionTitle("Versões para baixar"))
        releases = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(releases)
        content.addView(sectionTitle("Assinar APK ou AAB com JKS"))
        content.addView(TextView(this).apply {
            text = "A chave é usada localmente no aparelho. O arquivo JKS e as senhas não são enviados ao GitHub nem a um servidor."
            textSize = 13f
            setPadding(0, 0, 0, 10)
        })
        jksLabel = TextView(this).apply {
            text = "Nenhuma chave JKS selecionada"
            textSize = 14f
        }
        content.addView(jksLabel)
        content.addView(Button(this).apply {
            text = "Selecionar arquivo JKS"
            setOnClickListener { chooseJks() }
        })
        aliasField = editField("Alias da chave", "Ex.: release")
        content.addView(aliasField)
        storePasswordField = editField("Senha do keystore", "")
        storePasswordField.inputType = 129
        content.addView(storePasswordField)
        keyPasswordField = editField("Senha da chave (key password)", "")
        keyPasswordField.inputType = 129
        content.addView(keyPasswordField)
        inputLabel = TextView(this).apply {
            text = "Nenhum APK ou AAB selecionado"
            textSize = 14f
            setPadding(0, 8, 0, 4)
        }
        content.addView(inputLabel)
        content.addView(Button(this).apply {
            text = "Selecionar APK ou AAB para assinar"
            setOnClickListener { chooseArtifact() }
        })
        content.addView(Button(this).apply {
            text = "Assinar e salvar em Downloads"
            setOnClickListener { signSelectedArtifact() }
        })
        content.addView(TextView(this).apply {
            text = "APK: assinatura v1/v2/v3. AAB: assinatura JAR para envio à Play Console. A assinatura não converte AAB em APK."
            textSize = 12f
            setPadding(0, 4, 0, 12)
        })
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

    private fun editField(hintText: String, value: String) = EditText(this).apply {
        hint = hintText
        setText(value)
        textSize = 14f
        setSingleLine(true)
        setPadding(12, 8, 12, 8)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 19f
        setPadding(0, 18, 0, 8)
    }

    private fun request(url: String): String {
        val request = Request.Builder().url(url)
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
                    status.text = "${releaseArray.length()} versão(ões) • ${runArray.length()} compilações recentes"
                    if (releaseArray.length() == 0) addMessage(releases, "Ainda não há versões publicadas.")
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
        var aabUrl: String? = null
        var apkSize = 0L
        var aabSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            when {
                name.equals("AppofferNoty.apk", true) || name.endsWith(".apk", true) -> {
                    if (apkUrl == null) { apkUrl = asset.optString("browser_download_url"); apkSize = asset.optLong("size") }
                }
                name.equals("AppofferNoty.aab", true) || name.endsWith(".aab", true) -> {
                    if (aabUrl == null) { aabUrl = asset.optString("browser_download_url"); aabSize = asset.optLong("size") }
                }
            }
        }
        val tag = release.optString("tag_name")
        val card = card()
        card.addView(TextView(this).apply {
            text = release.optString("name", tag)
            textSize = 17f
        })
        card.addView(TextView(this).apply {
            text = "$tag • ${release.optString("published_at").replace("T", " ").take(16)}\n" +
                (if (apkUrl != null) "APK • ${formatBytes(apkSize)}" else "APK indisponível") + "   " +
                (if (aabUrl != null) "AAB • ${formatBytes(aabSize)}" else "AAB indisponível")
            textSize = 14f
            setPadding(0, 5, 0, 8)
        })
        apkUrl?.let { url ->
            card.addView(Button(this).apply {
                text = "Baixar APK"
                setOnClickListener { downloadAsset(url, tag, "apk") }
            })
        }
        aabUrl?.let { url ->
            card.addView(Button(this).apply {
                text = "Baixar AAB"
                setOnClickListener { downloadAsset(url, tag, "aab") }
            })
        }
        card.addView(Button(this).apply {
            text = "Detalhes da versão"
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.optString("html_url")))) }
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
            text = "Ver logs e artefatos no GitHub"
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(run.optString("html_url")))) }
        })
        runs.addView(card)
        addDivider(runs)
    }

    private fun downloadAsset(url: String, tag: String, extension: String) {
        status.text = "Baixando $extension de $tag…"
        io.execute {
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Download HTTP ${response.code}")
                    val safeTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val name = "AppOffer-$safeTag.$extension"
                    val mime = if (extension == "apk") "application/vnd.android.package-archive" else "application/octet-stream"
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, mime)
                        put(MediaStore.Downloads.RELATIVE_PATH, "Download/App Offer")
                    }
                    val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IOException("Não foi possível criar o arquivo em Downloads")
                    contentResolver.openOutputStream(uri)?.use { out ->
                        response.body?.byteStream()?.use { input -> input.copyTo(out) }
                            ?: throw IOException("Arquivo vazio")
                    } ?: throw IOException("Não foi possível gravar o arquivo")
                }
                runOnUiThread { status.text = "$extension $tag salvo em Downloads/App Offer." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Falha ao baixar: ${e.message}" }
            }
        }
    }

    private fun chooseJks() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, PICK_JKS)
    }

    private fun chooseArtifact() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, PICK_ARTIFACT)
    }

    @Deprecated("Using activity result for compatibility with the current minimal Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        when (requestCode) {
            PICK_JKS -> {
                try {
                    jksBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IOException("Não foi possível ler o JKS")
                    jksLabel.text = "JKS carregado na memória do app (${formatBytes(jksBytes!!.size.toLong())})"
                    status.text = "Chave selecionada. Preencha alias e senhas para assinar."
                } catch (e: Exception) {
                    jksBytes = null
                    status.text = "Falha ao abrir JKS: ${e.message}"
                }
            }
            PICK_ARTIFACT -> {
                inputUri = uri
                inputName = queryDisplayName(uri) ?: "artifact"
                inputLabel.text = "Arquivo selecionado: $inputName"
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return uri.lastPathSegment
    }

    private fun signSelectedArtifact() {
        val keyBytes = jksBytes?.clone() ?: run { status.text = "Selecione primeiro um arquivo JKS."; return }
        val sourceUri = inputUri ?: run { status.text = "Selecione um APK ou AAB."; return }
        val alias = aliasField.text.toString().trim()
        val storePass = storePasswordField.text.toString()
        val keyPass = keyPasswordField.text.toString()
        if (alias.isBlank() || storePass.isEmpty() || keyPass.isEmpty()) {
            status.text = "Preencha alias, senha do keystore e senha da chave."
            return
        }
        val extension = inputName.substringAfterLast('.', "").lowercase()
        if (extension != "apk" && extension != "aab") {
            status.text = "O arquivo selecionado precisa ter extensão .apk ou .aab."
            return
        }
        status.text = "Assinando $inputName localmente…"
        io.execute {
            var source: File? = null
            var output: File? = null
            try {
                source = File(cacheDir, "sign-input-${System.currentTimeMillis()}.$extension")
                output = File(cacheDir, "sign-output-${System.currentTimeMillis()}.$extension")
                contentResolver.openInputStream(sourceUri)?.use { input -> source.outputStream().use { input.copyTo(it) } }
                    ?: throw IOException("Não foi possível ler o arquivo selecionado")
                if (extension == "apk") {
                    ArtifactSigner.signApk(source, output, keyBytes, storePass, alias, keyPass)
                } else {
                    ArtifactSigner.signAab(source, output, keyBytes, storePass, alias, keyPass)
                }
                saveSignedFile(output, inputName, extension)
                runOnUiThread {
                    status.text = "Arquivo assinado e salvo em Downloads/App Offer."
                    storePasswordField.text?.clear()
                    keyPasswordField.text?.clear()
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Falha na assinatura: ${e.message ?: e.javaClass.simpleName}" }
            } finally {
                keyBytes.fill(0)
                source?.delete()
                output?.delete()
            }
        }
    }

    private fun saveSignedFile(file: File, originalName: String, extension: String) {
        val base = originalName.substringBeforeLast('.', originalName)
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val name = "$base-signed.$extension"
        val mime = if (extension == "apk") "application/vnd.android.package-archive" else "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/App Offer")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Não foi possível criar o arquivo assinado")
        contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("Não foi possível salvar o arquivo assinado")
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

    override fun onDestroy() {
        io.shutdown()
        jksBytes?.fill(0)
        jksBytes = null
        if (::storePasswordField.isInitialized) storePasswordField.text?.clear()
        if (::keyPasswordField.isInitialized) keyPasswordField.text?.clear()
        super.onDestroy()
    }
}
