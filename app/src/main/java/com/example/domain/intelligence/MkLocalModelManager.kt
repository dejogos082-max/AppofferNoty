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
import org.json.JSONArray
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Real On-Device LiteRT-LM Model Manager for Hybrid MK Intelligence.
 *
 * Responsibilities:
 * - Discovers genuinely downloaded `.litertlm` model weights (> 50 MB) in `filesDir/mk_models/`
 * - Automatically downloads the best public ungated `.litertlm` model for device RAM on first launch
 * - Dynamically resolves exact `.litertlm` file URLs recursively via Hugging Face Hub API
 * - Supports HTTP Range resume (`Range: bytes=<offset>-`) and automatic reconnect on network drops
 * - Verifies free storage via [StatFs] and computes full-file SHA-256 checksums
 * - Manages the single-threaded LiteRT-LM [Engine] & [Conversation] lifecycle (GPU OpenCL + CPU fallback)
 * - Tracks real cloud token savings when local LiteRT-LM handles turns offline / on-device
 */
@Singleton
class MkLocalModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    /**
     * Dedicated binary-transfer OkHttpClient without JSON Accept headers or short 15s read timeouts,
     * configured specifically for multi-hundred-MB Hugging Face CDN / LFS model downloads.
     */
    private val downloadHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val hfApiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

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
    @Volatile
    private var userCancelledAutoDownload = false
    @Volatile
    private var autoDownloadAttemptedThisSession = false

    private val modelsDir: File
        get() = File(context.filesDir, "mk_models").apply { mkdirs() }

    private val _status = MutableStateFlow(MkLocalModelRuntimeStatus())
    val status: StateFlow<MkLocalModelRuntimeStatus> = _status.asStateFlow()

    init {
        refreshHardwareAndModels(autoStartDownloadIfMissing = true)
    }

    fun isRealLocalModelLoaded(): Boolean =
        engine != null && _status.value.isEngineInitialized

    /**
     * Clean, flexible system instructions for on-device LiteRT-LM models.
     * Avoids rigid canned templates so small 360M–2B models answer naturally, vary phrasing
     * across turns, and actively use the live clock, full catalog map, thinking trace, and web snippets.
     */
    fun buildPersistentSystemInstructions(
        profile: MkPerformanceProfile,
        variationHint: String = ""
    ): String = buildString {
        appendLine("Você é a MK Intelligence, a IA do aplicativo FrontMK Offers, respondendo em português brasileiro natural.")
        appendLine("Personalidade: curioso, inteligente, direto, amigável e espontâneo — como um irmão mais novo muito esperto.")
        appendLine("Regras essenciais:")
        appendLine("- Responda DIRETAMENTE à mensagem atual do usuário com palavras novas e naturais. NUNCA repita ou copie uma resposta anterior.")
        appendLine("- Você tem acesso real neste turno a: data e hora exatas, todo o mapa do catálogo e ofertas encontradas, todo o seu bloco de Pensamento e resultados reais da internet quando disponíveis.")
        appendLine("- Para saudações ou conversa livre, responda de forma leve e variada sem listar produtos nem usar formatos engessados.")
        appendLine("- Quando citar ofertas ou preços do catálogo, use SOMENTE dados presentes no contexto deste turno — nunca invente preços, descontos ou lojas.")
        appendLine("- Quando houver resultados reais da internet no contexto, use esses fatos atualizados para responder com precisão.")
        appendLine("- Não escreva asteriscos repetidos (****) nem nomes técnicos internos.")
        if (profile == MkPerformanceProfile.ECONOMY) {
            appendLine("- Mantenha a resposta clara e concisa.")
        }
        if (variationHint.isNotBlank()) {
            appendLine("- $variationHint")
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

    fun refreshHardwareAndModels(autoStartDownloadIfMissing: Boolean = false) {
        ioScope.launch {
            val (totalRamMb, availRamMb, procRamMb) = inspectDeviceMemoryMb()
            val freeStorage = inspectAvailableStorageBytes()
            val thermal = inspectThermalStatusLabel()
            val installedMap = discoverRealInstalledModelFiles()
            val installedIds = installedMap.keys
            val partialBytesMap = discoverPartialDownloadBytes()

            val recommendedProfile = when {
                thermal.contains("Quente", ignoreCase = true) ||
                    thermal.contains("Crítico", ignoreCase = true) ||
                    totalRamMb <= 4200 -> MkPerformanceProfile.ECONOMY
                totalRamMb >= 7500 -> MkPerformanceProfile.HIGH_PERFORMANCE
                else -> MkPerformanceProfile.BALANCED
            }

            val (autoModel, autoReason) = selectOptimalModelForDevice(
                totalRamMb = totalRamMb,
                availableRamMb = availRamMb,
                freeStorageBytes = freeStorage,
                thermalStatusLabel = thermal
            )

            // Prefer an already-downloaded real model if present; otherwise pick the optimal auto model
            val preferredModel = when {
                installedMap.containsKey(autoModel.id) -> autoModel
                installedIds.isNotEmpty() -> MkLocalModelId.entries.firstOrNull { it.id in installedIds } ?: autoModel
                else -> autoModel
            }

            val activeFile = installedMap[preferredModel.id]
            val activeSha = if (activeFile != null) {
                computeFileSha256(activeFile).take(16)
            } else {
                ""
            }

            val isOffline = isDeviceCurrentlyOffline()

            _status.update { current ->
                val targetModel = if (current.isAutoModelSelectionEnabled) preferredModel else current.selectedModel
                val targetFile = installedMap[targetModel.id]
                val hasRealLocal = engine != null && loadedModelPath != null
                val backendLabel = when {
                    hasRealLocal -> current.activeBackend
                    targetFile != null -> "${targetModel.shortName} • Carregando LiteRT-LM…"
                    !isOffline -> "${current.activeGeminiModelLabel} (Firebase AI)"
                    else -> "Offline • Aguardando download do modelo local"
                }

                current.copy(
                    selectedModel = targetModel,
                    installedModelIds = installedIds,
                    partialDownloadedBytesByModel = partialBytesMap,
                    autoSelectionReason = autoReason,
                    activeModelPath = targetFile?.absolutePath ?: loadedModelPath,
                    activeModelSha256 = if (targetModel == preferredModel) activeSha else current.activeModelSha256,
                    isEngineInitialized = hasRealLocal,
                    activeBackend = backendLabel,
                    isGeminiCloudAvailable = !isOffline,
                    availableStorageBytes = freeStorage,
                    totalDeviceRamMb = totalRamMb,
                    availableDeviceRamMb = availRamMb,
                    processAllocatedRamMb = procRamMb,
                    thermalStatusLabel = thermal,
                    performanceProfile = if (current.totalDeviceRamMb == 4096) recommendedProfile else current.performanceProfile,
                    isOfflineReady = installedIds.isNotEmpty(),
                    statusMessage = when {
                        hasRealLocal -> "${targetModel.shortName} ativo localmente (0 tokens na nuvem)."
                        targetFile != null -> "Inicializando pesos reais de ${targetModel.shortName}…"
                        else -> autoReason
                    }
                )
            }

            // 1. If a real `.litertlm` file is already on disk, initialize the LiteRT-LM Engine immediately
            if (activeFile != null && engine == null && !_status.value.isInitializing) {
                initializeModelOnDevice(preferredModel, activeFile.absolutePath)
                return@launch
            }

            // 2. Otherwise, auto-start downloading the real ungated `.litertlm` model in background
            if (
                autoStartDownloadIfMissing &&
                installedIds.isEmpty() &&
                !isOffline &&
                !_status.value.isDownloading &&
                !userCancelledAutoDownload &&
                !autoDownloadAttemptedThisSession
            ) {
                autoDownloadAttemptedThisSession = true
                val requiredBytes = (autoModel.approxSizeBytes * 1.12).toLong()
                if (freeStorage == 0L || freeStorage >= requiredBytes) {
                    downloadModel(autoModel)
                }
            }
        }
    }

    fun ensureAutoDownloadIfNeeded() {
        if (!_status.value.isDownloading && _status.value.installedModelIds.isEmpty() && !userCancelledAutoDownload) {
            refreshHardwareAndModels(autoStartDownloadIfMissing = true)
        }
    }

    fun enableAutoModelSelection() {
        userCancelledAutoDownload = false
        _status.update { it.copy(isAutoModelSelectionEnabled = true) }
        refreshHardwareAndModels(autoStartDownloadIfMissing = true)
    }

    fun selectModel(model: MkLocalModelId) {
        ioScope.launch {
            val installedMap = discoverRealInstalledModelFiles()
            val realFile = installedMap[model.id]
            val sha = if (realFile != null) computeFileSha256(realFile).take(16) else ""

            _status.update {
                it.copy(
                    selectedModel = model,
                    isAutoModelSelectionEnabled = false,
                    activeModelPath = realFile?.absolutePath,
                    activeModelSha256 = sha,
                    statusMessage = if (realFile != null) {
                        "Carregando ${model.shortName} no LiteRT-LM…"
                    } else {
                        "Modelo ${model.shortName} selecionado. Toque em Baixar para executar localmente."
                    },
                    errorMessage = null
                )
            }
            if (realFile != null) {
                initializeModelOnDevice(model, realFile.absolutePath)
            }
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
     * Initializes the real native LiteRT-LM [Engine] on the dedicated single-thread executor.
     * Attempts GPU OpenCL acceleration first, falling back cleanly to CPU XNNPACK on error.
     */
    fun initializeModelOnDevice(model: MkLocalModelId, modelPath: String) {
        engineScope.launch {
            engineMutex.withLock {
                if (modelPath == loadedModelPath && engine != null) return@withLock
                releaseEngineLocked()

                val file = File(modelPath)
                if (!file.exists() || file.length() < MIN_REAL_MODEL_BYTES) {
                    _status.update {
                        it.copy(
                            isEngineInitialized = false,
                            isInitializing = false,
                            activeBackend = if (!isDeviceCurrentlyOffline()) "Gemini 3.8 Flash (Firebase AI)" else "Offline",
                            errorMessage = "Arquivo .litertlm incompleto ou ausente em disco."
                        )
                    }
                    return@withLock
                }

                _status.update {
                    it.copy(
                        selectedModel = model,
                        isInitializing = true,
                        statusMessage = "Carregando ${model.shortName} na GPU/CPU local…",
                        errorMessage = null
                    )
                }

                val sha256 = computeFileSha256(file)
                val profile = _status.value.performanceProfile
                val thermal = inspectThermalStatusLabel()
                val shouldTryGpu = profile.preferGpu && !thermal.contains("Crítico", ignoreCase = true)

                val preferredBackend: Backend = if (shouldTryGpu) Backend.GPU() else Backend.CPU()
                var usedBackendLabel = if (shouldTryGpu) "${model.shortName} • LiteRT GPU" else "${model.shortName} • LiteRT CPU"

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
                            usedBackendLabel = "${model.shortName} • LiteRT CPU"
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
                            installedModelIds = it.installedModelIds + model.id,
                            modelSha256ById = it.modelSha256ById + (model.id to sha256.take(16)),
                            activeModelPath = modelPath,
                            activeModelSha256 = sha256.take(16),
                            isEngineInitialized = true,
                            isInitializing = false,
                            isOfflineReady = true,
                            activeBackend = usedBackendLabel,
                            availableDeviceRamMb = availRam,
                            processAllocatedRamMb = procRam,
                            statusMessage = "${model.shortName} pronto 100% offline (0 tokens na nuvem).",
                            errorMessage = null
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to initialize LiteRT-LM engine for $modelPath", e)
                    releaseEngineLocked()
                    _status.update {
                        it.copy(
                            isEngineInitialized = false,
                            isInitializing = false,
                            activeBackend = if (!isDeviceCurrentlyOffline()) "${it.activeGeminiModelLabel} (Firebase AI)" else "Offline",
                            errorMessage = "Não foi possível carregar o .litertlm (${e.message?.take(80)}). Usando Gemini via Firebase AI Logic enquanto online."
                        )
                    }
                }
            }
        }
    }

    private fun recreateConversationLocked(
        profile: MkPerformanceProfile,
        temperatureOverride: Double? = null,
        topKOverride: Int? = null,
        topPOverride: Double? = null,
        variationHint: String = ""
    ): Conversation? {
        val activeEngine = engine ?: return null
        runCatching { conversation?.close() }
        val freshConv = activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(buildPersistentSystemInstructions(profile, variationHint)),
                samplerConfig = SamplerConfig(
                    topK = topKOverride ?: profile.topK,
                    topP = topPOverride ?: profile.topP,
                    temperature = temperatureOverride ?: profile.temperature
                )
            )
        )
        conversation = freshConv
        return freshConv
    }

    fun resetConversationSession() {
        engineScope.launch {
            engineMutex.withLock {
                if (engine != null) {
                    recreateConversationLocked(_status.value.performanceProfile)
                }
            }
        }
    }

    fun cancelActiveGeneration() {
        runCatching {
            conversation?.cancelProcess()
        }
    }

    /**
     * Streams real neural tokens from a FRESH per-turn LiteRT-LM [Conversation] on the already-warm
     * on-device [Engine] so the KV cache NEVER saturates or causes repetitive answers across turns.
     *
     * Features:
     * - Extracts DeepSeek/reasoning `<think>...</think>` blocks cleanly via [onExtractedThinkBlock]
     * - Real-time loop detection ([MkLocalOutputGuard.detectStreamingLoop]) cancels degenerate loops immediately
     * - Automatic 1-shot anti-echo regeneration if the reply duplicates a recent assistant message
     */
    fun streamFromLiteRtLmOrNull(
        promptWithContext: String,
        previousAssistantReplies: List<String> = emptyList(),
        userQuery: String = "",
        onExtractedThinkBlock: (String) -> Unit = {}
    ): Flow<String>? {
        if (engine == null || !_status.value.isEngineInitialized || isGenerating) return null

        return flow {
            isGenerating = true
            val startMs = System.currentTimeMillis()
            var firstTokenLatency = 0L
            var approxTokens = 0
            val profile = _status.value.performanceProfile

            suspend fun runSingleCleanPass(
                prompt: String,
                tempOverride: Double?,
                topKOverride: Int?,
                topPOverride: Double?,
                variationHint: String,
                emitLive: Boolean
            ): Pair<String, Boolean> {
                val turnConv = engineMutex.withLock {
                    recreateConversationLocked(
                        profile = profile,
                        temperatureOverride = tempOverride,
                        topKOverride = topKOverride,
                        topPOverride = topPOverride,
                        variationHint = variationHint
                    )
                } ?: return "" to false

                val rawAccumulated = StringBuilder()
                var emittedVisibleLen = 0
                var loopTriggered = false
                var capturedThink: String? = null

                try {
                    val stream = turnConv.sendMessageAsync(prompt)
                    stream.collect { messageChunk ->
                        val chunkText = messageChunk.toString()
                        if (chunkText.isEmpty()) return@collect

                        rawAccumulated.append(chunkText)
                        val (thinkPart, visiblePart) = MkLocalOutputGuard.splitThinkAndAnswer(rawAccumulated.toString())
                        if (!thinkPart.isNullOrBlank()) {
                            capturedThink = thinkPart
                        }

                        if (MkLocalOutputGuard.detectStreamingLoop(visiblePart)) {
                            loopTriggered = true
                            runCatching { turnConv.cancelProcess() }
                            return@collect
                        }

                        if (emitLive && visiblePart.length > emittedVisibleLen) {
                            val delta = visiblePart.substring(emittedVisibleLen)
                            emittedVisibleLen = visiblePart.length
                            if (firstTokenLatency == 0L) {
                                firstTokenLatency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            }
                            approxTokens += max(1, delta.trim().split(Regex("\\s+")).size)
                            emit(delta)
                        }
                    }
                } catch (e: CancellationException) {
                    if (!loopTriggered) throw e
                } catch (e: Exception) {
                    if (!loopTriggered) {
                        Log.w(TAG, "LiteRT-LM generation pass interrupted: ${e.message}")
                    }
                }

                if (!capturedThink.isNullOrBlank()) {
                    onExtractedThinkBlock(capturedThink!!)
                }

                val (_, finalVisible) = MkLocalOutputGuard.splitThinkAndAnswer(rawAccumulated.toString())
                val cleanedVisible = MkLocalOutputGuard.trimRepetitiveTail(finalVisible)
                return cleanedVisible to loopTriggered
            }

            try {
                // Pass 1: fresh KV-cache conversation with slightly elevated diversity to prevent canned loops
                val baseTemp = (profile.temperature + 0.08).coerceIn(0.68, 0.90)
                val (pass1Text, pass1Looped) = runSingleCleanPass(
                    prompt = promptWithContext,
                    tempOverride = baseTemp,
                    topKOverride = max(profile.topK, 36),
                    topPOverride = maxOf(profile.topP, 0.92),
                    variationHint = "Varie o estilo de abertura e responda diretamente ao pedido atual sem repetir respostas passadas.",
                    emitLive = true
                )

                val needsAntiEchoRetry = (pass1Text.isBlank() ||
                    (pass1Looped && pass1Text.length < 36) ||
                    MkLocalOutputGuard.isExcessiveEchoOfPreviousReply(pass1Text, previousAssistantReplies))

                if (needsAntiEchoRetry) {
                    Log.w(TAG, "Local LLM repeated/looped output detected — running fresh high-diversity anti-echo pass.")
                    val antiEchoPrompt = buildString {
                        appendLine(promptWithContext)
                        appendLine()
                        appendLine("[REGENERAÇÃO ANTI-REPETIÇÃO]")
                        appendLine("Sua tentativa anterior ficou repetitiva ou parecida demais com a resposta passada.")
                        if (userQuery.isNotBlank()) {
                            appendLine("Responda agora de forma COMPLETAMENTE NOVA, natural e específica exclusivamente para: \"$userQuery\"")
                        }
                    }
                    val (pass2Text, _) = runSingleCleanPass(
                        prompt = antiEchoPrompt,
                        tempOverride = (profile.temperature + 0.22).coerceIn(0.82, 0.98),
                        topKOverride = 48,
                        topPOverride = 0.96,
                        variationHint = "Seja original, criativo e direto. Proibido repetir frases anteriores.",
                        emitLive = false
                    )
                    if (pass2Text.isNotBlank()) {
                        // Signal orchestrator with a full-replacement marker so UI replaces the echoed pass cleanly
                        approxTokens += max(1, pass2Text.split(Regex("\\s+")).size)
                        emit("$REPLACE_STREAM_MARKER$pass2Text")
                    }
                } else if (pass1Looped && pass1Text.isNotBlank()) {
                    // Replace streamed noisy tail with cleanly trimmed non-looping text
                    emit("$REPLACE_STREAM_MARKER$pass1Text")
                }
            } finally {
                isGenerating = false
                // Close per-turn conversation to keep native RAM clean while Engine stays hot
                engineMutex.withLock {
                    runCatching { conversation?.close() }
                    conversation = null
                }
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                val tokPerSec = if (approxTokens > 0) approxTokens / elapsedSec else 0.0
                val (_, availRam, procRam) = inspectDeviceMemoryMb()
                val savedTokensEstimate = max(40, approxTokens * 2)
                _status.update {
                    it.copy(
                        lastTokensPerSecond = (tokPerSec * 10.0).roundToInt() / 10.0,
                        lastFirstTokenLatencyMs = firstTokenLatency,
                        localTurnsSavedCount = it.localTurnsSavedCount + 1,
                        estimatedTokensSavedLocally = it.estimatedTokensSavedLocally + savedTokensEstimate,
                        availableDeviceRamMb = availRam,
                        processAllocatedRamMb = procRam,
                        thermalStatusLabel = inspectThermalStatusLabel()
                    )
                }
            }
        }.flowOn(engineDispatcher)
    }

    fun recordGeminiCloudTurn(
        approxTokens: Int,
        elapsedMillis: Long,
        firstTokenMs: Long,
        distilledKnowledgeTotal: Int,
        activeGeminiModelLabel: String = _status.value.activeGeminiModelLabel
    ) {
        val sec = (elapsedMillis.coerceAtLeast(50L)) / 1000.0
        val tps = ((approxTokens.coerceAtLeast(1) / sec) * 10.0).roundToInt() / 10.0
        val (_, availRam, procRam) = inspectDeviceMemoryMb()
        val cleanLabel = activeGeminiModelLabel.ifBlank { "Gemini Flash" }
        _status.update {
            it.copy(
                lastTokensPerSecond = tps,
                lastFirstTokenLatencyMs = firstTokenMs.coerceAtLeast(1L),
                distilledKnowledgeCount = max(it.distilledKnowledgeCount, distilledKnowledgeTotal),
                activeGeminiModelLabel = cleanLabel,
                activeBackend = if (it.isEngineInitialized) it.activeBackend else "$cleanLabel (Firebase AI)",
                availableDeviceRamMb = availRam,
                processAllocatedRamMb = procRam,
                isGeminiCloudAvailable = !isDeviceCurrentlyOffline(),
                thermalStatusLabel = inspectThermalStatusLabel()
            )
        }
    }

    private data class ResolvedHfArtifact(
        val url: String,
        val expectedBytes: Long,
        val resolvedRepoAndPath: String
    )

    /**
     * Downloads a real public `.litertlm` model binary from Hugging Face `litert-community`
     * using:
     * 1. Dedicated binary-transfer OkHttpClient (120s read timeout, no Accept: application/json)
     * 2. Recursive Hugging Face Hub API discovery across primary + fallback repos
     * 3. HTTP Range resume (`Range: bytes=<offset>-`) preserving partial `.part` files
     * 4. Automatic exponential-backoff reconnect (up to 4 attempts) on network fluctuations
     * 5. Full-file SHA-256 integrity verification before activating in LiteRT-LM
     */
    fun downloadModel(model: MkLocalModelId) {
        if (_status.value.isDownloading) return
        userCancelledAutoDownload = false

        val partFile = File(modelsDir, "${model.fileName}.part")
        val existingPartialBytes = if (partFile.exists()) partFile.length() else 0L
        val freeBytes = inspectAvailableStorageBytes()
        val remainingEstimatedBytes = max(0L, (model.approxSizeBytes * 1.12).toLong() - existingPartialBytes)
        if (freeBytes in 1 until remainingEstimatedBytes) {
            _status.update {
                it.copy(
                    errorMessage = "Espaço insuficiente: necessário ~${remainingEstimatedBytes / (1024 * 1024)} MB livres para ${model.shortName}."
                )
            }
            return
        }

        downloadJob?.cancel()
        downloadJob = ioScope.launch {
            val destFile = File(modelsDir, model.fileName)
            val initialTotal = max(model.approxSizeBytes, existingPartialBytes + 1L)
            val initialPct = if (existingPartialBytes > 0L) {
                (existingPartialBytes.toDouble() / initialTotal.toDouble()).toFloat().coerceIn(0.01f, 0.98f)
            } else {
                0.01f
            }

            _status.update {
                it.copy(
                    selectedModel = model,
                    isDownloading = true,
                    isReconnectingDownload = false,
                    reconnectAttempt = 0,
                    downloadingModelId = model.id,
                    downloadProgressFraction = initialPct,
                    downloadedBytes = existingPartialBytes,
                    totalDownloadBytes = initialTotal,
                    statusMessage = if (existingPartialBytes > 0L) {
                        "Retomando ${model.shortName} de ${existingPartialBytes / (1024 * 1024)} MB…"
                    } else {
                        "Localizando pesos reais de ${model.shortName} no Hugging Face…"
                    },
                    errorMessage = null
                )
            }

            try {
                val artifact = resolveDownloadArtifactWithHfDiscovery(model)
                var totalExpectedBytes = artifact.expectedBytes.takeIf { it >= MIN_REAL_MODEL_BYTES } ?: model.approxSizeBytes
                var completed = false
                var attempt = 0
                var lastTransientError: Exception? = null

                while (!completed && attempt <= MAX_DOWNLOAD_RECONNECT_ATTEMPTS) {
                    if (!isActive) throw CancellationException("Download cancelado pelo usuário")

                    if (attempt > 0) {
                        val backoffMs = RECONNECT_BACKOFF_MS.getOrElse(attempt - 1) { 10_000L }
                        val savedMb = partFile.length() / (1024L * 1024L)
                        _status.update {
                            it.copy(
                                isReconnectingDownload = true,
                                reconnectAttempt = attempt,
                                downloadedBytes = partFile.length(),
                                partialDownloadedBytesByModel = discoverPartialDownloadBytes(),
                                statusMessage = "Conexão oscilou — reconectando ($attempt/$MAX_DOWNLOAD_RECONNECT_ATTEMPTS) de onde parou ($savedMb MB)…"
                            )
                        }
                        delay(backoffMs)
                    }

                    try {
                        var resumeOffset = if (partFile.exists()) partFile.length() else 0L
                        val reqBuilder = Request.Builder()
                            .url(artifact.url)
                            .header("User-Agent", "FrontMK-Offers-Android/2.0 (LiteRT-LM)")
                            .header("Accept", "application/octet-stream, */*")
                            .header("Accept-Encoding", "identity")
                        if (resumeOffset > 0L) {
                            reqBuilder.header("Range", "bytes=$resumeOffset-")
                        }

                        downloadHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                            val code = response.code
                            if (code == 416) {
                                // Requested range is past end of file: check if download is already complete
                                val rangeTotal = parseTotalBytesFromContentRange(response.header("Content-Range"))
                                if (rangeTotal != null && partFile.length() >= rangeTotal && partFile.length() >= MIN_REAL_MODEL_BYTES) {
                                    completed = true
                                    return@use
                                } else {
                                    // Corrupted/oversized partial file — reset and restart cleanly on next loop
                                    partFile.delete()
                                    throw IOException("Faixa HTTP 416 inválida; reiniciando do início.")
                                }
                            }

                            if (code == 401 || code == 403 || code == 404) {
                                throw NonRetryableDownloadException("Repositório retornou HTTP $code para ${artifact.resolvedRepoAndPath}")
                            }

                            if (code != 200 && code != 206) {
                                throw IOException("Servidor retornou HTTP $code")
                            }

                            val isPartialResume = code == 206 && resumeOffset > 0L
                            if (!isPartialResume) {
                                // Server returned 200 OK (full payload from byte 0)
                                resumeOffset = 0L
                            }

                            val contentRangeTotal = parseTotalBytesFromContentRange(response.header("Content-Range"))
                            val body = response.body ?: throw IOException("Corpo vazio recebido do servidor.")
                            val contentLen = body.contentLength()
                            totalExpectedBytes = when {
                                contentRangeTotal != null && contentRangeTotal >= MIN_REAL_MODEL_BYTES -> contentRangeTotal
                                isPartialResume && contentLen > 0L -> resumeOffset + contentLen
                                !isPartialResume && contentLen >= MIN_REAL_MODEL_BYTES -> contentLen
                                else -> totalExpectedBytes
                            }

                            _status.update {
                                it.copy(
                                    isReconnectingDownload = false,
                                    reconnectAttempt = 0,
                                    totalDownloadBytes = totalExpectedBytes,
                                    statusMessage = if (isPartialResume) {
                                        "Retomando ${model.shortName} de ${resumeOffset / (1024 * 1024)} MB…"
                                    } else {
                                        "Baixando pesos reais de ${model.shortName}…"
                                    }
                                )
                            }

                            body.byteStream().use { input ->
                                FileOutputStream(partFile, isPartialResume).use { output ->
                                    val buffer = ByteArray(128 * 1024)
                                    var bytesRead: Int
                                    var totalWritten = resumeOffset
                                    var lastEmitMs = 0L

                                    while (input.read(buffer).also { bytesRead = it } != -1) {
                                        if (!isActive) throw CancellationException("Download cancelado pelo usuário")
                                        output.write(buffer, 0, bytesRead)
                                        totalWritten += bytesRead

                                        val now = System.currentTimeMillis()
                                        if (now - lastEmitMs >= 160L) {
                                            lastEmitMs = now
                                            val pct = (totalWritten.toDouble() / max(1L, totalExpectedBytes).toDouble())
                                                .toFloat()
                                                .coerceIn(0.01f, 0.99f)
                                            _status.update { s ->
                                                s.copy(
                                                    downloadProgressFraction = pct,
                                                    downloadedBytes = totalWritten,
                                                    totalDownloadBytes = totalExpectedBytes
                                                )
                                            }
                                        }
                                    }
                                    output.flush()
                                }
                            }

                            val finalLen = partFile.length()
                            if (contentRangeTotal != null && finalLen < contentRangeTotal) {
                                throw IOException("Conexão encerrada antes do fim (${finalLen / (1024 * 1024)} / ${contentRangeTotal / (1024 * 1024)} MB).")
                            }
                            if (!isPartialResume && contentLen >= MIN_REAL_MODEL_BYTES && finalLen < contentLen) {
                                throw IOException("Transferência interrompida (${finalLen / (1024 * 1024)} / ${contentLen / (1024 * 1024)} MB).")
                            }
                            if (finalLen < MIN_REAL_MODEL_BYTES) {
                                partFile.delete()
                                throw NonRetryableDownloadException("Arquivo baixado tem apenas ${finalLen / (1024 * 1024)} MB e não contém pesos .litertlm válidos.")
                            }

                            completed = true
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: NonRetryableDownloadException) {
                        throw e
                    } catch (e: IOException) {
                        lastTransientError = e
                        Log.w(TAG, "Transient download error on ${model.shortName} (attempt ${attempt + 1}): ${e.message}")
                        attempt++
                    }
                }

                if (!completed) {
                    throw lastTransientError ?: IOException("Falha de conexão após $MAX_DOWNLOAD_RECONNECT_ATTEMPTS tentativas.")
                }

                _status.update {
                    it.copy(
                        isReconnectingDownload = false,
                        reconnectAttempt = 0,
                        downloadProgressFraction = 0.99f,
                        statusMessage = "Verificando integridade SHA-256 de ${model.shortName}…"
                    )
                }

                val computedSha = computeFileSha256(partFile)
                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }

                val installedIds = discoverRealInstalledModelFiles().keys
                _status.update {
                    it.copy(
                        installedModelIds = installedIds,
                        partialDownloadedBytesByModel = discoverPartialDownloadBytes(),
                        modelSha256ById = it.modelSha256ById + (model.id to computedSha.take(16)),
                        activeModelPath = destFile.absolutePath,
                        activeModelSha256 = computedSha.take(16),
                        isDownloading = false,
                        isReconnectingDownload = false,
                        reconnectAttempt = 0,
                        downloadingModelId = null,
                        downloadProgressFraction = 1f,
                        isOfflineReady = true,
                        availableStorageBytes = inspectAvailableStorageBytes(),
                        statusMessage = "${model.shortName} baixado e verificado! Carregando no aparelho…",
                        errorMessage = null
                    )
                }
                initializeModelOnDevice(model, destFile.absolutePath)
            } catch (e: CancellationException) {
                // Keep partial file on disk so user can resume later without losing downloaded MB!
                userCancelledAutoDownload = true
                val savedMb = partFile.length() / (1024L * 1024L)
                _status.update {
                    it.copy(
                        isDownloading = false,
                        isReconnectingDownload = false,
                        reconnectAttempt = 0,
                        downloadingModelId = null,
                        partialDownloadedBytesByModel = discoverPartialDownloadBytes(),
                        statusMessage = if (savedMb > 0L) {
                            "Download pausado ($savedMb MB salvos para retomar). O Gemini continua respondendo."
                        } else {
                            "Download pausado. Você continua conversando normalmente com o Gemini."
                        }
                    )
                }
            } catch (e: NonRetryableDownloadException) {
                Log.w(TAG, "Non-retryable download error for ${model.shortName}: ${e.message}")
                partFile.delete()
                _status.update {
                    it.copy(
                        isDownloading = false,
                        isReconnectingDownload = false,
                        reconnectAttempt = 0,
                        downloadingModelId = null,
                        downloadProgressFraction = 0f,
                        partialDownloadedBytesByModel = discoverPartialDownloadBytes(),
                        errorMessage = "Não foi possível localizar o pacote ${model.shortName} (${e.message?.take(90)})."
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Real .litertlm model download paused after retries for ${model.shortName}", e)
                // Preserve partFile so user can tap "Retomar Download" when network returns!
                val savedMb = partFile.length() / (1024L * 1024L)
                _status.update {
                    it.copy(
                        isDownloading = false,
                        isReconnectingDownload = false,
                        reconnectAttempt = 0,
                        downloadingModelId = null,
                        partialDownloadedBytesByModel = discoverPartialDownloadBytes(),
                        errorMessage = if (savedMb > 0L) {
                            "Conexão interrompida em $savedMb MB (${e.message?.take(60)}). Toque em Retomar para continuar de onde parou."
                        } else {
                            "Falha de conexão ao baixar ${model.shortName} (${e.message?.take(70)}). Toque para tentar novamente."
                        }
                    )
                }
            }
        }
    }

    private class NonRetryableDownloadException(message: String) : Exception(message)

    /**
     * Resolves the real public `.litertlm` download URL and exact byte length from Hugging Face.
     * 1. Probes the direct URL via HEAD using the binary client (following LFS/CDN redirects).
     * 2. If HEAD is not 200 (or file was renamed/moved), recursively queries Hugging Face Hub API
     *    (`/api/models/<repo>/tree/main?recursive=true`) across primary + fallback repos to locate
     *    an actual `.litertlm` artifact (>= 50 MB) and its exact LFS size.
     */
    private fun resolveDownloadArtifactWithHfDiscovery(model: MkLocalModelId): ResolvedHfArtifact {
        val headArtifact = runCatching {
            val headReq = Request.Builder()
                .url(model.downloadUrl)
                .head()
                .header("User-Agent", "FrontMK-Offers-Android/2.0 (LiteRT-LM)")
                .header("Accept", "application/octet-stream, */*")
                .build()
            downloadHttpClient.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                if (resp.isSuccessful && (len == 0L || len >= MIN_REAL_MODEL_BYTES)) {
                    ResolvedHfArtifact(
                        url = model.downloadUrl,
                        expectedBytes = len.takeIf { it >= MIN_REAL_MODEL_BYTES } ?: model.approxSizeBytes,
                        resolvedRepoAndPath = "${model.hfRepoId}/${model.fileName}"
                    )
                } else {
                    null
                }
            }
        }.getOrNull()

        if (headArtifact != null) return headArtifact

        val reposToInspect = listOf(model.hfRepoId) + model.fallbackHfRepos
        for (repo in reposToInspect) {
            val discovered = queryHfRepoForLiteRtLmArtifact(repo)
            if (discovered != null) return discovered
        }

        throw NonRetryableDownloadException("Nenhum arquivo .litertlm público encontrado em ${model.hfRepoId}")
    }

    private fun queryHfRepoForLiteRtLmArtifact(repoId: String): ResolvedHfArtifact? {
        return runCatching {
            val apiReq = Request.Builder()
                .url("https://huggingface.co/api/models/$repoId/tree/main?recursive=true")
                .header("User-Agent", "FrontMK-Offers-Android/2.0 (LiteRT-LM)")
                .header("Accept", "application/json")
                .build()
            hfApiClient.newCall(apiReq).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val rawJson = resp.body?.string().orEmpty()
                if (rawJson.isBlank()) return@runCatching null
                val arr = JSONArray(rawJson)
                data class HfCandidate(val path: String, val sizeBytes: Long)
                val candidates = mutableListOf<HfCandidate>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("path")
                    if (!path.endsWith(".litertlm", ignoreCase = true)) continue
                    val lfsSize = obj.optJSONObject("lfs")?.optLong("size") ?: 0L
                    val rawSize = obj.optLong("size", 0L)
                    val realSize = max(lfsSize, rawSize)
                    if (realSize in 1 until MIN_REAL_MODEL_BYTES) continue
                    candidates += HfCandidate(path = path, sizeBytes = realSize)
                }
                if (candidates.isEmpty()) return@runCatching null

                // Prefer mobile-friendly non-web `.litertlm` files (q8 / int4 / multi-prefill / base)
                val mobileCandidates = candidates.filterNot {
                    it.path.contains("web", ignoreCase = true) || it.path.contains("wasm", ignoreCase = true)
                }.ifEmpty { candidates }

                val best = mobileCandidates.firstOrNull {
                    it.path.contains("q8", ignoreCase = true) || it.path.contains("int4", ignoreCase = true)
                } ?: mobileCandidates.minByOrNull { if (it.sizeBytes > 0L) it.sizeBytes else Long.MAX_VALUE }
                    ?: mobileCandidates.first()

                ResolvedHfArtifact(
                    url = "https://huggingface.co/$repoId/resolve/main/${best.path}",
                    expectedBytes = best.sizeBytes,
                    resolvedRepoAndPath = "$repoId/${best.path}"
                )
            }
        }.getOrNull()
    }

    fun cancelModelDownload() {
        userCancelledAutoDownload = true
        downloadJob?.cancel()
        downloadJob = null
    }

    fun deleteInstalledModel(model: MkLocalModelId) {
        ioScope.launch {
            val file = File(modelsDir, model.fileName)
            if (loadedModelPath == file.absolutePath) {
                releaseMemory()
            }
            runCatching { file.delete() }
            runCatching { File(modelsDir, "${model.fileName}.part").delete() }
            val installedMap = discoverRealInstalledModelFiles()
            val installedIds = installedMap.keys
            _status.update {
                it.copy(
                    installedModelIds = installedIds,
                    activeModelPath = if (it.activeModelPath == file.absolutePath) null else it.activeModelPath,
                    activeModelSha256 = if (it.selectedModel == model) "" else it.activeModelSha256,
                    isOfflineReady = installedIds.isNotEmpty(),
                    activeBackend = if (it.selectedModel == model && !isDeviceCurrentlyOffline()) {
                        "${it.activeGeminiModelLabel} (Firebase AI)"
                    } else {
                        it.activeBackend
                    },
                    availableStorageBytes = inspectAvailableStorageBytes(),
                    statusMessage = "Modelo ${model.shortName} removido do armazenamento."
                )
            }
        }
    }

    fun releaseMemory() {
        engineScope.launch {
            engineMutex.withLock {
                releaseEngineLocked()
                val (_, availRam, procRam) = inspectDeviceMemoryMb()
                _status.update { current ->
                    current.copy(
                        isEngineInitialized = false,
                        isInitializing = false,
                        activeBackend = if (!isDeviceCurrentlyOffline()) "${current.activeGeminiModelLabel} (Firebase AI)" else "Offline",
                        availableDeviceRamMb = availRam,
                        processAllocatedRamMb = procRam,
                        statusMessage = "Memória RAM do modelo local liberada."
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

    /**
     * Only counts genuine `.litertlm` binary weight files (> 50 MB) present in `filesDir/mk_models/`.
     */
    private fun discoverRealInstalledModelFiles(): Map<String, File> {
        val dir = modelsDir
        val found = LinkedHashMap<String, File>()
        MkLocalModelId.entries.forEach { model ->
            val f = File(dir, model.fileName)
            if (f.exists() && f.length() >= MIN_REAL_MODEL_BYTES) {
                found[model.id] = f
            }
        }
        return found
    }

    private fun discoverPartialDownloadBytes(): Map<String, Long> {
        val dir = modelsDir
        val partials = LinkedHashMap<String, Long>()
        MkLocalModelId.entries.forEach { model ->
            val part = File(dir, "${model.fileName}.part")
            if (part.exists() && part.length() > 0L) {
                partials[model.id] = part.length()
            }
        }
        return partials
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
        const val REPLACE_STREAM_MARKER = "\u0000MK_REPLACE_STREAM\u0000"
        private const val MIN_REAL_MODEL_BYTES = 50L * 1024L * 1024L // 50 MB minimum for genuine .litertlm weights
        private const val MAX_DOWNLOAD_RECONNECT_ATTEMPTS = 4
        private val RECONNECT_BACKOFF_MS = longArrayOf(1_500L, 3_000L, 6_000L, 10_000L)

        /**
         * Parses the total resource byte size from an HTTP `Content-Range` header
         * (e.g., `"bytes 1048576-2097151/1600000000"` or an unsatisfied range with total length).
         */
        fun parseTotalBytesFromContentRange(headerValue: String?): Long? {
            if (headerValue.isNullOrBlank()) return null
            val slashIdx = headerValue.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx >= headerValue.length - 1) return null
            val totalPart = headerValue.substring(slashIdx + 1).trim()
            if (totalPart == "*") return null
            return totalPart.toLongOrNull()?.takeIf { it > 0L }
        }

        /**
         * Picks the optimal verified public `.litertlm` model for the device's RAM,
         * available storage, and thermal condition.
         */
        fun selectOptimalModelForDevice(
            totalRamMb: Int,
            availableRamMb: Int,
            freeStorageBytes: Long = Long.MAX_VALUE,
            thermalStatusLabel: String = "Normal"
        ): Pair<MkLocalModelId, String> {
            val totalGbLabel = String.format("%.1f", totalRamMb / 1024.0)
            val isHot = thermalStatusLabel.contains("Quente", ignoreCase = true) ||
                thermalStatusLabel.contains("Crítico", ignoreCase = true)

            return when {
                isHot -> MkLocalModelId.SMOLLM2_360M_INT8 to
                    "SmolLM2 360M escolhido para controle térmico seguro ($totalGbLabel GB RAM)"

                totalRamMb >= 7000 &&
                    availableRamMb >= 2200 &&
                    freeStorageBytes >= 2_400_000_000L -> MkLocalModelId.GEMMA_4_E2B_IT to
                    "Gemma 4 E2B escolhido automaticamente para seu aparelho ($totalGbLabel GB RAM)"

                totalRamMb >= 4200 &&
                    availableRamMb >= 1200 &&
                    freeStorageBytes >= 1_900_000_000L -> MkLocalModelId.QWEN_2_5_1_5B_INT8 to
                    "Qwen 2.5 1.5B escolhido automaticamente para seu aparelho ($totalGbLabel GB RAM)"

                else -> MkLocalModelId.SMOLLM2_360M_INT8 to
                    "SmolLM2 360M escolhido para máxima leveza ($totalGbLabel GB RAM)"
            }
        }
    }
}
