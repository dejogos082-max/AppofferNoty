package online.cysmk.buildmonitor

import android.app.*
import android.os.*
import android.content.*
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.*
import org.json.JSONObject
import java.io.*
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import android.provider.MediaStore
import android.content.ContentValues

class MainActivity : Activity() {
    private val repo = "dejogos082-max/AppofferNoty"
    private val client = OkHttpClient()
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private val prefs by lazy {
        val key = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(this, "secure_settings", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,24,24,24) }
        val title = TextView(this).apply { text="MK Build Monitor"; textSize=25f; setPadding(0,0,0,16) }
        status = TextView(this).apply { text="Acompanhe as compilações do AppofferNoty"; textSize=15f }
        val controls = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        controls.addView(Button(this).apply { text="Atualizar"; setOnClickListener { loadRuns() } })
        controls.addView(Button(this).apply { text="Configurar token"; setOnClickListener { tokenDialog() } })
        list = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        root.addView(title); root.addView(status); root.addView(controls)
        val scroll = ScrollView(this); scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        if (prefs.getString("token",null).isNullOrBlank()) tokenDialog() else loadRuns()
        BuildNotifications.schedule(this, repo)
    }
    private fun tokenDialog() {
        val input = EditText(this).apply { hint="GitHub fine-grained token (Actions: read)" }
        AlertDialog.Builder(this).setTitle("Conectar GitHub")
            .setMessage("Crie um token limitado ao repositório AppofferNoty com permissão Actions: Read e Metadata: Read. O token fica criptografado neste aparelho.")
            .setView(input).setPositiveButton("Salvar") { _,_ ->
                val t=input.text.toString().trim()
                if(t.isNotEmpty()) { prefs.edit().putString("token",t).apply(); loadRuns() }
            }.setNegativeButton("Cancelar",null).show()
    }
    private fun request(url:String): JSONObject {
        val token=prefs.getString("token","") ?: ""
        val req=Request.Builder().url(url).header("Authorization","Bearer $token")
            .header("Accept","application/vnd.github+json").header("X-GitHub-Api-Version","2022-11-28").build()
        client.newCall(req).execute().use { res ->
            if(!res.isSuccessful) throw IOException("GitHub API: HTTP ${res.code}")
            return JSONObject(res.body!!.string())
        }
    }
    private fun loadRuns() {
        status.text="Consultando GitHub…"; list.removeAllViews()
        io.execute {
            try {
                val runs=request("https://api.github.com/repos/$repo/actions/runs?per_page=20").getJSONArray("workflow_runs")
                runOnUiThread { status.text="Últimas ${runs.length()} compilações" }
                for(i in 0 until runs.length()) {
                    val r=runs.getJSONObject(i); val runId=r.getLong("id")
                    val artifacts=request("https://api.github.com/repos/$repo/actions/runs/$runId/artifacts").getJSONArray("artifacts")
                    val apk=(0 until artifacts.length()).map { artifacts.getJSONObject(it) }.firstOrNull { it.getString("name").contains("Android",true) || it.getString("name").contains("AppofferNoty",true) }
                    runOnUiThread {
                        val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(12,12,12,12) }
                        val label=TextView(this).apply { text="#${r.getInt("run_number")} • ${r.getString("name")}\n${r.getString("status")} / ${r.optString("conclusion","em andamento")}\n${r.getString("created_at").replace("T"," ").take(16)}"; textSize=15f }
                        card.addView(label)
                        card.addView(Button(this).apply {
                            text=if(apk!=null) "Baixar APK" else "Ver compilação no GitHub"
                            setOnClickListener { if(apk!=null) downloadArtifact(apk.getLong("id"), runId) else startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(r.getString("html_url")))) }
                        })
                        list.addView(card)
                        val div=View(this).apply { setBackgroundColor(0xFFE0E0E0.toInt()) }
                        list.addView(div,LinearLayout.LayoutParams(-1,1))
                    }
                }
            } catch(e:Exception) { runOnUiThread { status.text="Erro: ${e.message}. Confira o token/permissões." } }
        }
    }
    private fun downloadArtifact(artifactId:Long, runId:Long) {
        status.text="Baixando APK da compilação #$runId…"
        io.execute {
            try {
                val token=prefs.getString("token","") ?: ""
                val req=Request.Builder().url("https://api.github.com/repos/$repo/actions/artifacts/$artifactId/zip").header("Authorization","Bearer $token").header("Accept","application/vnd.github+json").build()
                client.newCall(req).execute().use { response ->
                    if(!response.isSuccessful) throw IOException("Download HTTP ${response.code}")
                    ZipInputStream(response.body!!.byteStream()).use { zip ->
                        var entry=zip.nextEntry; var saved=false
                        while(entry!=null) {
                            if(entry.name.endsWith(".apk",true)) {
                                val values=ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME,"AppofferNoty-build-$runId.apk"); put(MediaStore.Downloads.MIME_TYPE,"application/vnd.android.package-archive") }
                                val uri=contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values) ?: throw IOException("Não foi possível criar arquivo em Downloads")
                                contentResolver.openOutputStream(uri)!!.use { out -> zip.copyTo(out) }
                                saved=true; break
                            }
                            entry=zip.nextEntry
                        }
                        if(!saved) throw IOException("APK não encontrado no artefato")
                    }
                }
                runOnUiThread { status.text="APK da compilação #$runId salvo em Downloads." }
            } catch(e:Exception) { runOnUiThread { status.text="Falha no download: ${e.message}" } }
        }
    }
}
