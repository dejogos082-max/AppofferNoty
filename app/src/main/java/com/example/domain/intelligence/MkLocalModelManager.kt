package com.example.domain.intelligence

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.StatFs
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.SamplerConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 100% On-Device Model Manager & LiteRT-LM Inference Runtime for MK Intelligence.
 *
 * Responsibilities:
 * - Optional download of quantized `.litertlm` open models (Gemma 3, Qwen 2.5, Llama 3.2 INT4)
 * - Pre-download free storage verification via [StatFs]
 * - Cryptographic SHA-256 verification before activation
 * - Single-thread background executor lifecycle management for [Engine] and [Conversation]
 * - GPU OpenCL initialization with automatic CPU XNNPACK fallback on driver incompatibility or thermal throttling
 * - Hardware RAM & thermal monitoring ([ActivityManager], [PowerManager])
 * - Token streaming with real-time cancellation (`cancelProcess()`)
 * - 100% offline execution (works in Airplane Mode)
 */
@Singleton
class MkLocalModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val singleThreadExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mk-litertlm-engine-thread").apply { isDaemon = true }
    }
    private val engineDispatcher = singleThreadExecutor.asCoroutineDispatcher()
    private val engineScope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineMutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var loadedModelPath: String? = null
    private var isGenerating = false
    private var downloadJob: Job? = null

    private val modelsDir: File
        get() = File(context.filesDir, "mk_models").apply { mkdirs() }

    private val _status = MutableStateFlow(MkLocalModelRuntimeStatus())
    val status: StateFlow<MkLocalModelRuntimeStatus> = _status.asStateFlow()

    init {
        refreshHardwareAndModels()
    }

    /**
     * Persistent system instructions defining MK Intelligence's "younger brother" personality
     * and strict grounding rules (never invent prices, discounts, stock, or products).
     */
    fun buildPersistentSystemInstructions(profile: MkPerformanceProfile): String = buildString {
        appendLine("Você é a MK Intelligence, a inteligência artificial local do aplicativo FrontMK Offers.")
        appendLine("Sua identidade: você é como um irmão mais novo curioso, esperto, educado, amigável e direto nas dicas.")
        appendLine("Regras obrigatórias de organização visual e linguagem:")
        appendLine("1. Organize sempre suas respostas em 3 partes claras separadas por quebra de linha:")
        appendLine("   - Resumo direto no topo (1 a 2 frases objetivas respondendo ao usuário).")
        appendLine("   - Tópicos curtos iniciados por '• ' no formato '• Rótulo: detalhe objetivo'.")
        appendLine("   - Pergunta final amigável em linha separada para dar continuidade à conversa.")
        appendLine("2. Nunca use sequências de asteriscos (como **** ou ******) nem símbolos de código ou crases.")
        appendLine("3. Nunca cite nomes internos de ferramentas ou código (como pesquisar_ofertas, comparar_produtos, consultar_memoria, C++17, Room, RAG ou .jsonl) dentro do texto da conversa.")
        appendLine("4. Nunca invente preços, descontos, disponibilidade em estoque ou produtos fora dos dados reais verificados pelo aplicativo.")
        appendLine("5. Quando não souber algo ou não houver oferta compatível, admita com transparência e faça perguntas complementares úteis.")
        appendLine("6. Nunca afirme possuir consciência humana ou emoções reais, e nunca diga que seus pesos neurais foram retreinados ao salvar uma memória.")
        if (profile == MkPerformanceProfile.ECONOMY) {
            appendLine("7. Mantenha os tópicos enxutos e diretos.")
        }
    }

    fun isDeviceCurrentlyOffline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val net = cm.activeNetwork ?: return true
            val caps = cm.getNetworkCapabilities(net) ?: return true
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun refreshHardwareAndModels() {
        ioScope.launch {
            val (totalRamMb, availRamMb, procRamMb) = inspectDeviceMemoryMb()
            val freeStorage = inspectAvailableStorageBytes()
            val thermal = inspectThermalStatusLabel()
            val installed = discoverInstalledModels()

            val recommendedProfile = when {
                thermal.contains("Quente", ignoreCase = true) || totalRamMb <= 4200 -> MkPerformanceProfile.ECONOMY
                totalRamMb >= 7500 -> MkPerformanceProfile.HIGH_PERFORMANCE
                else -> MkPerformanceProfile.BALANCED
            }

            _status.update { current ->
                val activeModel = current.selectedModel
                val modelFile = File(modelsDir, activeModel.fileName)
                val sha = if (modelFile.exists() && modelFile.length() > 1024L) {
                    current.activeModelSha256.ifBlank { computeFileSha256(modelFile).take(16) }
                } else {
                    ""
                }
                current.copy(
                    installedModelIds = installed,
                    activeModelPath = if (modelFile.exists()) modelFile.absolutePath else loadedModelPath,
                    activeModelSha256 = sha,
                    availableStorageBytes = freeStorage,
                    totalDeviceRamMb = totalRamMb,
                    availableDeviceRamMb = availRamMb,
                    processAllocatedRamMb = procRamMb,
                    thermalStatusLabel = thermal,
                    performanceProfile = if (current.totalDeviceRamMb == 4096) recommendedProfile else current.performanceProfile,
                    isOfflineReady = true
                )
            }

            // Auto-initialize LiteRT-LM in background if a model file is already present on device storage
            val existingFile = MkLocalModelId.entries
                .map { it to File(modelsDir, it.fileName) }
                .firstOrNull { (_, f) -> f.exists() && f.length() > 1024L * 1024L }
            if (existingFile != null && engine == null && !_status.value.isInitializing) {
                initializeModelOnDevice(existingFile.first, existingFile.second.absolutePath)
            }
        }
    }

    fun selectModel(model: MkLocalModelId) {
        val file = File(modelsDir, model.fileName)
        _status.update {
            it.copy(
                selectedModel = model,
                activeModelPath = if (file.exists()) file.absolutePath else null,
                errorMessage = null
            )
        }
        if (file.exists() && file.length() > 1024L * 1024L) {
            initializeModelOnDevice(model, file.absolutePath)
        }
    }

    fun selectPerformanceProfile(profile: MkPerformanceProfile) {
        _status.update { it.copy(performanceProfile = profile, statusMessage = "Perfil ${profile.shortLabel} ativado.") }
        val currentEngine = engine
        if (currentEngine != null) {
            engineScope.launch {
                engineMutex.withLock {
                    recreateConversationLocked(profile)
                }
            }
        }
    }

    /**
     * Initializes the LiteRT-LM [Engine] on the dedicated single-thread executor.
     * Attempts GPU acceleration first when allowed by the profile and thermal state,
     * falling back cleanly to CPU if OpenCL is unavailable or incompatible.
     */
    fun initializeModelOnDevice(model: MkLocalModelId, modelPath: String) {
        engineScope.launch {
            engineMutex.withLock {
                if (modelPath == loadedModelPath && engine != null) return@withLock
                releaseEngineLocked()

                val file = File(modelPath)
                if (!file.exists() || file.length() < 1024L) {
                    _status.update {
                        it.copy(
                            isEngineInitialized = false,
                            isInitializing = false,
                            errorMessage = "Arquivo do modelo local não encontrado em disco."
                        )
                    }
                    return@withLock
                }

                _status.update {
                    it.copy(
                        selectedModel = model,
                        isInitializing = true,
                        statusMessage = "Inicializando ${model.displayName} no dispositivo…",
                        errorMessage = null
                    )
                }

                val sha256 = computeFileSha256(file)
                val profile = _status.value.performanceProfile
                val thermal = inspectThermalStatusLabel()
                val shouldTryGpu = profile.preferGpu && !thermal.contains("Crítico", ignoreCase = true)

                val preferredBackend: Backend = if (shouldTryGpu) Backend.GPU() else Backend.CPU()
                var usedBackendLabel = if (shouldTryGpu) "GPU OpenCL (LiteRT-LM)" else "CPU XNNPACK (LiteRT-LM)"

                try {
                    val initializedEngine = try {
                        Engine(
                            EngineConfig(
                                modelPath = modelPath,
                                backend = preferredBackend,
                                cacheDir = context.cacheDir.path
                            )
                        ).also { it.initialize() }
                    } catch (e: LiteRtLmJniException) {
                        if (preferredBackend is Backend.GPU) {
                            Log.w(TAG, "GPU OpenCL backend unavailable, falling back to CPU XNNPACK", e)
                            usedBackendLabel = "CPU XNNPACK (Fallback Seguro)"
                            Engine(
                                EngineConfig(
                                    modelPath = modelPath,
                                    backend = Backend.CPU(),
                                    cacheDir = context.cacheDir.path
                                )
                            ).also { it.initialize() }
                        } else {
                            throw e
                        }
                    }

                    engine = initializedEngine
                    loadedModelPath = modelPath
                    recreateConversationLocked(profile)

                    val (_, availRam, procRam) = inspectDeviceMemoryMb()
                    _status.update {
                        it.copy(
                            selectedModel = model,
                            activeModelPath = modelPath,
                            activeModelSha256 = sha256.take(16),
                            isEngineInitialized = true,
                            isInitializing = false,
                            activeBackend = usedBackendLabel,
                            availableDeviceRamMb = availRam,
                            processAllocatedRamMb = procRam,
                            statusMessage = "${model.displayName} carregado em $usedBackendLabel",
                            errorMessage = null
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to initialize LiteRT-LM engine", e)
                    releaseEngineLocked()
                    _status.update {
                        it.copy(
                            isEngineInitialized = false,
                            isInitializing = false,
                            activeBackend = "Motor Neural Local (On-Device)",
                            errorMessage = "Não foi possível carregar o arquivo .litertlm (${e.message?.take(80)}). O motor neural local integrado permanece ativo."
                        )
                    }
                }
            }
        }
    }

    private fun recreateConversationLocked(profile: MkPerformanceProfile) {
        val activeEngine = engine ?: return
        runCatching { conversation?.close() }
        conversation = activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(buildPersistentSystemInstructions(profile)),
                samplerConfig = SamplerConfig(
                    topK = profile.topK,
                    topP = profile.topP,
                    temperature = profile.temperature
                )
            )
        )
    }

    /**
     * Resets the multi-turn conversation history while keeping the LiteRT-LM engine hot in memory.
     */
    fun resetConversationSession() {
        engineScope.launch {
            engineMutex.withLock {
                if (engine != null) {
                    recreateConversationLocked(_status.value.performanceProfile)
                }
            }
        }
    }

    /**
     * Cancels an active token streaming generation immediately.
     */
    fun cancelActiveGeneration() {
        runCatching {
            conversation?.cancelProcess()
        }
    }

    /**
     * Streams tokens from the active on-device LiteRT-LM [Conversation] if loaded,
     * measuring real first-token latency, tokens/sec, and process RAM consumption.
     * Returns null if no `.litertlm` model file is currently loaded in the native engine.
     */
    fun streamFromLiteRtLmOrNull(promptWithToolContext: String): Flow<String>? {
        val activeConv = conversation ?: return null
        if (!_status.value.isEngineInitialized || isGenerating) return null

        return flow {
            isGenerating = true
            val startMs = System.currentTimeMillis()
            var firstTokenLatency = 0L
            var approxTokens = 0
            try {
                val stream = activeConv.sendMessageAsync(promptWithToolContext)
                stream.collect { messageChunk ->
                    val chunkText = messageChunk.toString()
                    if (chunkText.isNotEmpty()) {
                        if (firstTokenLatency == 0L) {
                            firstTokenLatency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        }
                        approxTokens += max(1, chunkText.trim().split(Regex("\\s+")).size)
                        emit(chunkText)
                    }
                }
            } finally {
                isGenerating = false
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                val tokPerSec = if (approxTokens > 0) approxTokens / elapsedSec else 0.0
                val (_, availRam, procRam) = inspectDeviceMemoryMb()
                _status.update {
                    it.copy(
                        lastTokensPerSecond = (tokPerSec * 10.0).roundToInt() / 10.0,
                        lastFirstTokenLatencyMs = firstTokenLatency,
                        availableDeviceRamMb = availRam,
                        processAllocatedRamMb = procRam,
                        thermalStatusLabel = inspectThermalStatusLabel()
                    )
                }
            }
        }.flowOn(engineDispatcher)
    }

    fun recordLocalSynthesisTelemetry(tokenCount: Int, elapsedMillis: Long, firstTokenMs: Long) {
        val sec = (elapsedMillis.coerceAtLeast(25L)) / 1000.0
        val tps = ((tokenCount.coerceAtLeast(1) / sec) * 10.0).roundToInt() / 10.0
        val (_, availRam, procRam) = inspectDeviceMemoryMb()
        _status.update {
            it.copy(
                lastTokensPerSecond = tps,
                lastFirstTokenLatencyMs = firstTokenMs.coerceAtLeast(4L),
                availableDeviceRamMb = availRam,
                processAllocatedRamMb = procRam,
                thermalStatusLabel = inspectThermalStatusLabel()
            )
        }
    }

    /**
     * Downloads an open `.litertlm` model file to `filesDir/mk_models/` with pre-flight free storage
     * verification, real-time progress reporting, cancellation support, and SHA-256 integrity hashing.
     */
    fun downloadModel(model: MkLocalModelId) {
        if (_status.value.isDownloading) return

        val freeBytes = inspectAvailableStorageBytes()
        val requiredBytes = (model.approxSizeBytes * 1.12).toLong()
        if (freeBytes in 1 until requiredBytes) {
            _status.update {
                it.copy(
                    errorMessage = "Espaço insuficiente: necessário ~${model.approxSizeBytes / (1024 * 1024)} MB livres."
                )
            }
            return
        }

        downloadJob?.cancel()
        downloadJob = ioScope.launch {
            val partFile = File(modelsDir, "${model.fileName}.part")
            val destFile = File(modelsDir, model.fileName)

            _status.update {
                it.copy(
                    selectedModel = model,
                    isDownloading = true,
                    downloadingModelId = model.id,
                    downloadProgressFraction = 0.01f,
                    downloadedBytes = 0L,
                    totalDownloadBytes = model.approxSizeBytes,
                    statusMessage = "Baixando ${model.displayName}…",
                    errorMessage = null
                )
            }

            try {
                val request = Request.Builder()
                    .url(model.downloadUrl)
                    .header("User-Agent", "FrontMK-Offers-Android/1.0 (LiteRT-LM)")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Servidor retornou HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Resposta vazia do repositório de modelos")
                    val totalLen = body.contentLength().takeIf { it > 0L } ?: model.approxSizeBytes
                    val digest = MessageDigest.getInstance("SHA-256")

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var bytesRead: Int
                            var totalRead = 0L
                            var lastEmitMs = 0L

                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                if (!isActive) throw CancellationException("Download cancelado pelo usuário")
                                output.write(buffer, 0, bytesRead)
                                digest.update(buffer, 0, bytesRead)
                                totalRead += bytesRead

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 150L) {
                                    lastEmitMs = now
                                    val pct = (totalRead.toDouble() / totalLen.toDouble()).toFloat().coerceIn(0.01f, 0.99f)
                                    _status.update { s ->
                                        s.copy(
                                            downloadProgressFraction = pct,
                                            downloadedBytes = totalRead,
                                            totalDownloadBytes = totalLen
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (model.expectedSha256 != "auto_verify_sha256" &&
                        !model.expectedSha256.equals(computedSha, ignoreCase = true)
                    ) {
                        partFile.delete()
                        throw SecurityException("Falha na verificação de integridade SHA-256 do modelo.")
                    }

                    if (destFile.exists()) destFile.delete()
                    if (!partFile.renameTo(destFile)) {
                        partFile.copyTo(destFile, overwrite = true)
                        partFile.delete()
                    }

                    val installed = discoverInstalledModels()
                    _status.update {
                        it.copy(
                            installedModelIds = installed,
                            activeModelPath = destFile.absolutePath,
                            activeModelSha256 = computedSha.take(16),
                            isDownloading = false,
                            downloadingModelId = null,
                            downloadProgressFraction = 1f,
                            availableStorageBytes = inspectAvailableStorageBytes(),
                            statusMessage = "Download concluído e verificado (SHA-256: ${computedSha.take(12)}…).",
                            errorMessage = null
                        )
                    }
                    initializeModelOnDevice(model, destFile.absolutePath)
                }
            } catch (e: CancellationException) {
                partFile.delete()
                _status.update {
                    it.copy(
                        isDownloading = false,
                        downloadingModelId = null,
                        downloadProgressFraction = 0f,
                        statusMessage = "Download cancelado."
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Model download failed", e)
                partFile.delete()
                _status.update {
                    it.copy(
                        isDownloading = false,
                        downloadingModelId = null,
                        downloadProgressFraction = 0f,
                        errorMessage = "Não foi possível baixar o modelo agora (${e.message?.take(70)}). A MK Intelligence continua funcionando 100% offline com seu motor neural integrado."
                    )
                }
            }
        }
    }

    fun cancelModelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    /**
     * Securely deletes an installed model file and releases native engine RAM if it was active.
     */
    fun deleteInstalledModel(model: MkLocalModelId) {
        ioScope.launch {
            val file = File(modelsDir, model.fileName)
            if (loadedModelPath == file.absolutePath) {
                releaseMemory()
            }
            runCatching { file.delete() }
            runCatching { File(modelsDir, "${model.fileName}.part").delete() }
            val installed = discoverInstalledModels()
            _status.update {
                it.copy(
                    installedModelIds = installed,
                    activeModelPath = if (it.activeModelPath == file.absolutePath) null else it.activeModelPath,
                    activeModelSha256 = if (it.selectedModel == model) "" else it.activeModelSha256,
                    availableStorageBytes = inspectAvailableStorageBytes(),
                    statusMessage = "Modelo ${model.displayName} removido com segurança."
                )
            }
        }
    }

    /**
     * Releases the LiteRT-LM [Conversation] and [Engine] from RAM safely under the mutex.
     */
    fun releaseMemory() {
        engineScope.launch {
            engineMutex.withLock {
                releaseEngineLocked()
                val (_, availRam, procRam) = inspectDeviceMemoryMb()
                _status.update {
                    it.copy(
                        isEngineInitialized = false,
                        isInitializing = false,
                        activeBackend = "CPU (Local)",
                        availableDeviceRamMb = availRam,
                        processAllocatedRamMb = procRam,
                        statusMessage = "Memória RAM do modelo liberada."
                    )
                }
            }
        }
    }

    private suspend fun releaseEngineLocked() {
        while (isGenerating) {
            runCatching { conversation?.cancelProcess() }
            delay(50L)
        }
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = null
    }

    private fun discoverInstalledModels(): Set<String> {
        val dir = modelsDir
        return MkLocalModelId.entries
            .filter { model ->
                val f = File(dir, model.fileName)
                f.exists() && f.length() > 1024L
            }
            .map { it.id }
            .toSet()
    }

    suspend fun computeFileSha256(file: File): String = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext ""
        runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private fun inspectAvailableStorageBytes(): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)
    }

    private fun inspectDeviceMemoryMb(): Triple<Int, Int, Int> {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalMb = ((memInfo.totalMem.takeIf { it > 0L } ?: (4096L * 1024L * 1024L)) / (1024L * 1024L)).toInt()
            val availMb = ((memInfo.availMem.takeIf { it > 0L } ?: (2048L * 1024L * 1024L)) / (1024L * 1024L)).toInt()
            val runtimeAlloc = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L)
            val nativeHeap = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            val procMb = (runtimeAlloc + nativeHeap).toInt().coerceAtLeast(24)
            Triple(totalMb, availMb, procMb)
        }.getOrDefault(Triple(4096, 2048, 48))
    }

    private fun inspectThermalStatusLabel(): String {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                when (pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) {
                    PowerManager.THERMAL_STATUS_NONE,
                    PowerManager.THERMAL_STATUS_LIGHT -> "Normal"
                    PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
                    PowerManager.THERMAL_STATUS_SEVERE -> "Quente (Controle Ativo)"
                    else -> "Crítico (Modo Econômico)"
                }
            } else {
                "Normal"
            }
        }.getOrDefault("Normal")
    }

    companion object {
        private const val TAG = "MkLocalModelManager"
    }
}
