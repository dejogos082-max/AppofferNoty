package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.core.database.MkMemoryDao
import com.example.core.database.MkMemoryEntity
import com.example.data.model.AffiliateOffer
import com.example.domain.intelligence.MkGlobalMemoryItem
import com.example.domain.intelligence.MkIntelligenceIntentParser
import com.example.domain.intelligence.MkKnowledgePackStatus
import com.example.domain.intelligence.MkKnowledgePackTier
import com.example.domain.intelligence.MkParsedIntent
import com.example.domain.intelligence.MkPersonalMemoryItem
import com.example.domain.intelligence.MkRichResponseFormatter
import com.example.nativeengine.MetricsNativeBridge
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Hybrid Unlimited Memory & Expandable 500 MB Knowledge Pack Repository for MK Intelligence.
 *
 * - Unlimited local persistence via Room ([MkMemoryDao]) — works 100% offline.
 * - Real-time collective cloud memory (`mk_global_memory`) shared across all users.
 * - Real-time personal cloud memory (`users/{uid}/mk_memories`) strictly scoped to the signed-in owner.
 * - On-demand binary knowledge base manager (`mk_knowledge_pack.bin`) expandable up to 500 MB
 *   directly on device storage using streaming 1 MB chunks in C++17.
 */
@Singleton
class MkMemoryRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val mkMemoryDao: MkMemoryDao,
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val knowledgePackFile: File
        get() = File(context.filesDir, "mk_knowledge_pack.bin")

    private val _knowledgePackStatus = MutableStateFlow(MkKnowledgePackStatus())
    val knowledgePackStatus: StateFlow<MkKnowledgePackStatus> = _knowledgePackStatus.asStateFlow()

    private var packBuildJob: Job? = null

    init {
        refreshKnowledgePackStatus()
    }

    fun activeKnowledgePackPathOrNull(): String? {
        val status = _knowledgePackStatus.value
        val file = knowledgePackFile
        return if (!status.isBuilding && status.installedBytes >= 64L && file.exists()) {
            file.absolutePath
        } else {
            null
        }
    }

    fun refreshKnowledgePackStatus() {
        scope.launch {
            val file = knowledgePackFile
            val inspection = MetricsNativeBridge.inspectLocalVectorPack(file.absolutePath)
            val tier = if (inspection.isValid) {
                MkKnowledgePackTier.entries.minByOrNull {
                    kotlin.math.abs(it.targetMb - inspection.targetMegabytes)
                }
            } else {
                null
            }
            _knowledgePackStatus.update { current ->
                if (current.isBuilding) current
                else MkKnowledgePackStatus(
                    activeTier = tier,
                    installedBytes = if (inspection.isValid) inspection.fileSizeBytes else 0L,
                    isBuilding = false,
                    progressFraction = if (inspection.isValid) 1f else 0f
                )
            }
        }
    }

    fun buildKnowledgePack(tier: MkKnowledgePackTier) {
        packBuildJob?.cancel()
        MetricsNativeBridge.cancelVectorPackBuild()

        packBuildJob = scope.launch {
            val file = knowledgePackFile
            val targetBytes = tier.targetMb.toLong() * 1024L * 1024L

            _knowledgePackStatus.value = MkKnowledgePackStatus(
                activeTier = _knowledgePackStatus.value.activeTier,
                installedBytes = _knowledgePackStatus.value.installedBytes,
                isBuilding = true,
                buildingTargetTier = tier,
                progressFraction = 0.02f,
                errorMessage = null
            )

            // Monitor real growing byte progress on disk while C++17 streams 1 MB blocks
            val progressMonitor = launch {
                while (isActive) {
                    delay(120L)
                    val currentLen = if (file.exists()) file.length() else 0L
                    val ratio = (currentLen.toDouble() / targetBytes.toDouble()).toFloat().coerceIn(0.02f, 0.98f)
                    _knowledgePackStatus.update { state ->
                        if (state.isBuilding) state.copy(progressFraction = ratio) else state
                    }
                }
            }

            val resultBytes = withContext(Dispatchers.IO) {
                MetricsNativeBridge.buildLocalVectorPack(file.absolutePath, tier.targetMb)
            }
            progressMonitor.cancel()

            when {
                resultBytes > 0L -> {
                    _knowledgePackStatus.value = MkKnowledgePackStatus(
                        activeTier = tier,
                        installedBytes = resultBytes,
                        isBuilding = false,
                        buildingTargetTier = null,
                        progressFraction = 1f,
                        errorMessage = null
                    )
                }
                resultBytes == -1L -> {
                    refreshKnowledgePackStatus()
                }
                else -> {
                    _knowledgePackStatus.update {
                        it.copy(
                            isBuilding = false,
                            buildingTargetTier = null,
                            progressFraction = 0f,
                            errorMessage = "Espaço insuficiente no aparelho para este nível."
                        )
                    }
                }
            }
        }
    }

    fun clearKnowledgePack() {
        packBuildJob?.cancel()
        MetricsNativeBridge.cancelVectorPackBuild()
        scope.launch {
            runCatching { knowledgePackFile.delete() }
            _knowledgePackStatus.value = MkKnowledgePackStatus(
                activeTier = null,
                installedBytes = 0L,
                isBuilding = false,
                progressFraction = 0f,
                errorMessage = null
            )
        }
    }

    /**
     * Real-time collective cloud memories combined with offline Room mirror.
     */
    fun observeCollectiveMemories(): Flow<List<MkGlobalMemoryItem>> {
        val cloudFlow: Flow<List<MkGlobalMemoryItem>> = db.collection("mk_global_memory")
            .whereEqualTo("active", true)
            .snapshots()
            .map { snap ->
                val items = snap.documents.mapNotNull { it.toGlobalMemoryItem() }
                    .sortedByDescending { it.usageCount * 10.0 + it.confidenceScore }
                // Mirror latest collective knowledge into Room for instant offline intelligence
                if (items.isNotEmpty()) {
                    scope.launch {
                        runCatching {
                            mkMemoryDao.upsertAll(items.map { it.toRoomEntity() })
                        }
                    }
                }
                items
            }
            .catch { err ->
                Log.w(TAG, "Offline fallback for collective memory", err)
                emit(emptyList())
            }

        val localMirrorFlow = mkMemoryDao.observeByScope(SCOPE_COLLECTIVE_MIRROR)
            .map { list -> list.map { it.toGlobalMemoryItem() } }

        return combine(cloudFlow, localMirrorFlow) { cloud, local ->
            if (cloud.isNotEmpty()) cloud else local
        }
    }

    /**
     * Unlimited local personal/taught memories merged with real-time cloud personal memories when signed in.
     */
    fun observePersonalMemories(userId: String): Flow<List<MkPersonalMemoryItem>> {
        val localFlow = mkMemoryDao.observePersonalAndTaught()
            .map { entities -> entities.map { it.toPersonalMemoryItem() } }

        if (userId.isBlank()) return localFlow

        val cloudFlow: Flow<List<MkPersonalMemoryItem>> = db.collection("users")
            .document(userId)
            .collection("mk_memories")
            .snapshots()
            .map { snap ->
                val items = snap.documents.mapNotNull { it.toPersonalMemoryItem() }
                if (items.isNotEmpty()) {
                    scope.launch {
                        runCatching {
                            mkMemoryDao.upsertAll(items.map { it.toRoomEntity(synced = true) })
                        }
                    }
                }
                items
            }
            .catch { err ->
                Log.w(TAG, "Offline fallback for personal memory", err)
                emit(emptyList())
            }

        return combine(localFlow, cloudFlow) { local, cloud ->
            val merged = LinkedHashMap<String, MkPersonalMemoryItem>()
            cloud.forEach { merged[it.id] = it }
            local.forEach { item ->
                val existing = merged[item.id]
                if (existing == null || item.updatedAtMillis > existing.updatedAtMillis) {
                    merged[item.id] = item
                }
            }
            merged.values.sortedWith(
                compareByDescending<MkPersonalMemoryItem> { it.memoryType == "TAUGHT_FACT" }
                    .thenByDescending { it.updatedAtMillis }
            )
        }
    }

    fun observeTotalLocalMemoryCount(): Flow<Int> = mkMemoryDao.observeTotalCount()

    /**
     * Learns automatically from every MK Intelligence search + best verified recommendation
     * and reinforces both unlimited local storage and real-time collective cloud memory.
     */
    fun recordLearningFromSearch(
        intent: MkParsedIntent,
        topOffer: AffiliateOffer?
    ) {
        scope.launch {
            try {
                val topicTokens = when {
                    intent.coreKeywords.isNotEmpty() -> intent.coreKeywords.take(3)
                    !intent.detectedCategory.isNullOrBlank() -> listOf(MkIntelligenceIntentParser.normalizeText(intent.detectedCategory))
                    else -> emptyList()
                }
                if (topicTokens.isEmpty()) return@launch

                val topicKey = topicTokens.joinToString("_")
                    .replace(Regex("[^a-z0-9_]"), "")
                    .take(64)
                if (topicKey.length < 2) return@launch

                val docId = "topic_$topicKey".take(96)
                val friendlyLabel = buildString {
                    append(topicTokens.joinToString(" ").replaceFirstChar { it.uppercase() })
                    if (intent.maxBudget > 0.0) {
                        append(" até R$ ${intent.maxBudget.roundToInt()}")
                    }
                }.take(120)
                val category = (intent.detectedCategory ?: topOffer?.category ?: "Geral").take(60)
                val terms = (intent.coreKeywords + intent.expandedTerms.take(6))
                    .map { it.take(32) }
                    .distinct()
                    .take(12)
                val now = System.currentTimeMillis()

                // 1. Save / reinforce locally in Room (unlimited, instant, offline-first)
                val existingLocal = mkMemoryDao.getById("local_$docId")
                val nextReinf = (existingLocal?.reinforcements ?: 0) + 1
                val localEntity = MkMemoryEntity(
                    id = "local_$docId",
                    scope = SCOPE_LOCAL_PERSONAL,
                    memoryType = "QUERY_OUTCOME",
                    topicKey = topicKey,
                    title = friendlyLabel,
                    content = if (topOffer != null) {
                        "Melhor opção encontrada: ${topOffer.title.take(100)}"
                    } else {
                        "Busca registrada em $category"
                    },
                    category = category,
                    keywordsCsv = terms.joinToString(","),
                    winningOfferId = topOffer?.id.orEmpty().take(128),
                    winningOfferTitle = topOffer?.title.orEmpty().take(160),
                    priceReference = topOffer?.promoPrice ?: intent.maxBudget,
                    avgDiscount = (topOffer?.discountPercent ?: 0L).toInt().coerceIn(0, 99),
                    reinforcements = nextReinf,
                    confidenceScore = (72.0 + nextReinf * 3.0).coerceAtMost(99.0),
                    syncedToCloud = false,
                    createdAtMillis = existingLocal?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
                mkMemoryDao.upsert(localEntity)

                // 2. Sync to real-time Cloud Collective + Personal Memory if signed in
                val uid = auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    reinforceCloudCollectiveMemory(
                        docId = docId,
                        topicKey = topicKey,
                        displayLabel = friendlyLabel,
                        category = category,
                        preferredTerms = terms,
                        winningOffer = topOffer,
                        priceFallback = intent.maxBudget,
                        contributorUid = uid
                    )
                    upsertCloudPersonalMemory(
                        uid = uid,
                        docId = "local_$docId",
                        memoryType = "QUERY_OUTCOME",
                        title = friendlyLabel,
                        content = localEntity.content,
                        category = category,
                        keywords = terms,
                        priceReference = localEntity.priceReference,
                        reinforcements = nextReinf
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist search learning", e)
            }
        }
    }

    /**
     * Reinforces collective & personal memory strongly whenever a user clicks/favorites an offer.
     */
    fun recordLearningFromOfferInteraction(offer: AffiliateOffer) {
        scope.launch {
            try {
                val normTitleTokens = MkIntelligenceIntentParser.normalizeText(offer.title)
                    .split(Regex("\\s+"))
                    .filter { it.length >= 3 }
                    .take(4)
                val catNorm = MkIntelligenceIntentParser.normalizeText(offer.category.ifBlank { "geral" })
                val topicKey = (listOf(catNorm) + normTitleTokens.take(2))
                    .joinToString("_")
                    .replace(Regex("[^a-z0-9_]"), "")
                    .take(64)
                if (topicKey.length < 2) return@launch

                val docId = "topic_$topicKey".take(96)
                val now = System.currentTimeMillis()
                val label = "${offer.category.ifBlank { "Oferta" }} • ${offer.title.take(60)}".take(120)

                val existingLocal = mkMemoryDao.getById("pref_$docId")
                val nextReinf = (existingLocal?.reinforcements ?: 0) + 1
                mkMemoryDao.upsert(
                    MkMemoryEntity(
                        id = "pref_$docId",
                        scope = SCOPE_LOCAL_PERSONAL,
                        memoryType = "CATEGORY_AFFINITY",
                        topicKey = topicKey,
                        title = "Interesse em ${offer.category.ifBlank { "ofertas" }}",
                        content = "Você demonstrou interesse em ${offer.title.take(120)}",
                        category = offer.category.take(60),
                        keywordsCsv = normTitleTokens.joinToString(","),
                        winningOfferId = offer.id.take(128),
                        winningOfferTitle = offer.title.take(160),
                        priceReference = offer.promoPrice,
                        avgDiscount = offer.discountPercent.toInt().coerceIn(0, 99),
                        reinforcements = nextReinf,
                        confidenceScore = (78.0 + nextReinf * 4.0).coerceAtMost(99.0),
                        syncedToCloud = false,
                        createdAtMillis = existingLocal?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                )

                val uid = auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    reinforceCloudCollectiveMemory(
                        docId = docId,
                        topicKey = topicKey,
                        displayLabel = label,
                        category = offer.category.take(60),
                        preferredTerms = normTitleTokens.take(10),
                        winningOffer = offer,
                        priceFallback = offer.promoPrice,
                        contributorUid = uid
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist interaction learning", e)
            }
        }
    }

    /**
     * Lets the user directly teach MK Intelligence a custom rule or preference
     * (e.g., "Prefiro notebooks com 16GB de RAM até R$ 4000").
     */
    suspend fun teachCustomPreference(rawInstruction: String): Result<MkPersonalMemoryItem> {
        val clean = rawInstruction.trim()
        if (clean.length < 3) {
            return Result.failure(IllegalArgumentException("Escreva uma preferência um pouco mais completa."))
        }
        return withContext(Dispatchers.IO) {
            try {
                val parsed = MkIntelligenceIntentParser.parse(clean)
                val now = System.currentTimeMillis()
                val docId = "taught_${now}_${kotlin.math.abs(clean.hashCode()) % 9999}"
                val title = (parsed.detectedCategory?.let { "Preferência em $it" } ?: "Preferência ensinada").take(120)
                val keywords = (parsed.coreKeywords + parsed.expandedTerms.take(4))
                    .map { it.take(32) }
                    .distinct()
                    .take(12)
                val category = parsed.detectedCategory.orEmpty().take(60)
                val priceRef = parsed.maxBudget.coerceIn(0.0, 1_000_000.0)

                val entity = MkMemoryEntity(
                    id = docId,
                    scope = SCOPE_TAUGHT_RULE,
                    memoryType = "TAUGHT_FACT",
                    topicKey = parsed.coreKeywords.take(3).joinToString("_").ifBlank { "regra_pessoal" }.take(64),
                    title = title,
                    content = clean.take(300),
                    category = category,
                    keywordsCsv = keywords.joinToString(","),
                    priceReference = priceRef,
                    reinforcements = 1,
                    confidenceScore = 98.0,
                    syncedToCloud = false,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                mkMemoryDao.upsert(entity)

                val uid = auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    upsertCloudPersonalMemory(
                        uid = uid,
                        docId = docId,
                        memoryType = "TAUGHT_FACT",
                        title = title,
                        content = clean.take(300),
                        category = category,
                        keywords = keywords,
                        priceReference = priceRef,
                        reinforcements = 1
                    )
                    mkMemoryDao.upsert(entity.copy(syncedToCloud = true))
                }

                Result.success(entity.toPersonalMemoryItem())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to teach preference", e)
                Result.failure(e)
            }
        }
    }

    suspend fun deletePersonalMemory(memoryId: String) {
        withContext(Dispatchers.IO) {
            runCatching { mkMemoryDao.deleteById(memoryId) }
            val uid = auth.currentUser?.uid
            if (!uid.isNullOrBlank()) {
                runCatching {
                    db.collection("users")
                        .document(uid)
                        .collection("mk_memories")
                        .document(memoryId)
                        .delete()
                        .await()
                }
            }
        }
    }

    /**
     * Real semantic memory retrieval using on-device 64-dim trained semantic embeddings
     * (never pseudo-random hashes). Returns memories ranked by cosine similarity + confidence + reinforcements.
     */
    suspend fun searchSemanticMemories(
        query: String,
        limit: Int = 8
    ): List<MkPersonalMemoryItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val pool = runCatching { mkMemoryDao.getTopMemories(limit = 160) }.getOrDefault(emptyList())
        if (pool.isEmpty()) return@withContext emptyList()
        if (clean.isBlank()) {
            return@withContext pool.take(limit).map { it.toPersonalMemoryItem() }
        }
        pool.map { entity ->
            val candidateText = "${entity.title} ${entity.content} ${entity.category} ${entity.keywordsCsv.replace(',', ' ')}"
            val cosine = MetricsNativeBridge.computeSemanticCosine(clean, candidateText)
            val trustBonus = when (entity.memoryType) {
                "TAUGHT_FACT" -> 0.24
                "PREFERENCE" -> 0.16
                "CATEGORY_AFFINITY" -> 0.10
                else -> 0.06
            }
            val confWeight = (entity.confidenceScore / 100.0).coerceIn(0.1, 1.0) * 0.15
            val reinfBonus = (kotlin.math.ln(1.0 + entity.reinforcements.toDouble()) * 0.04).coerceAtMost(0.15)
            val totalScore = cosine * 0.65 + trustBonus + confWeight + reinfBonus
            entity to totalScore
        }
            .filter { (entity, score) ->
                score >= 0.22 || entity.memoryType == "TAUGHT_FACT"
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first.toPersonalMemoryItem() }
    }

    /**
     * Progressive learning with contradiction detection.
     * Detects when a newly taught fact or user correction conflicts with an earlier memory
     * in the same category/topic (e.g., updated budget ceiling or changed preferred brand),
     * resolves the contradiction by superseding the outdated memory, and records the learning event.
     */
    suspend fun teachOrCorrectWithContradictionCheck(
        rawInstruction: String,
        isExplicitCorrection: Boolean = false
    ): Result<Pair<MkPersonalMemoryItem, String?>> = withContext(Dispatchers.IO) {
        val clean = rawInstruction.trim()
        if (clean.length < 3) {
            return@withContext Result.failure(IllegalArgumentException("Escreva um ensinamento ou correção um pouco mais completo."))
        }
        try {
            val parsed = MkIntelligenceIntentParser.parse(clean)
            val existingMemories = runCatching { mkMemoryDao.getTopMemories(120) }.getOrDefault(emptyList())
                .filter { it.scope == SCOPE_TAUGHT_RULE || it.scope == SCOPE_LOCAL_PERSONAL }

            var contradictionNote: String? = null
            val normCat = parsed.detectedCategory?.let { MkIntelligenceIntentParser.normalizeText(it) }.orEmpty()

            // Detect contradictory memories on the same category or overlapping core keywords
            for (old in existingMemories) {
                if (old.memoryType != "TAUGHT_FACT" && old.memoryType != "PREFERENCE") continue
                val oldCat = MkIntelligenceIntentParser.normalizeText(old.category)
                val oldKeywords = old.keywordsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                val sameCategory = normCat.isNotBlank() && oldCat == normCat
                val keywordOverlap = parsed.coreKeywords.any { it.lowercase() in oldKeywords }
                val semanticOverlap = MetricsNativeBridge.computeSemanticCosine(clean, "${old.title} ${old.content}") >= 0.56

                if (sameCategory || keywordOverlap || semanticOverlap) {
                    val budgetConflict = parsed.maxBudget > 0.0 && old.priceReference > 0.0 &&
                        kotlin.math.abs(parsed.maxBudget - old.priceReference) >= 150.0
                    val brandConflict = !parsed.detectedBrand.isNullOrBlank() &&
                        oldKeywords.any { it in setOf("samsung", "apple", "xiaomi", "motorola", "dell", "lenovo", "acer", "asus", "sony", "lg", "jbl") && it != parsed.detectedBrand }

                    if (budgetConflict || brandConflict || isExplicitCorrection) {
                        contradictionNote = buildString {
                            append("Atualizei meu conhecimento substituindo o registro anterior (\"")
                            append(old.content.take(70))
                            append("\") pela sua nova orientação.")
                        }
                        runCatching { mkMemoryDao.deleteById(old.id) }
                        val uid = auth.currentUser?.uid
                        if (!uid.isNullOrBlank()) {
                            runCatching {
                                db.collection("users").document(uid)
                                    .collection("mk_memories").document(old.id).delete().await()
                            }
                        }
                        break
                    }
                }
            }

            val taughtResult = teachCustomPreference(clean)
            taughtResult.map { savedItem ->
                if (isExplicitCorrection || contradictionNote != null) {
                    appendLoraFineTuningExample(
                        instruction = "Aplicar preferência ou correção do usuário em ${savedItem.category.ifBlank { "compras" }}",
                        contextSummary = contradictionNote ?: "Ensinamento direto do usuário",
                        response = savedItem.content
                    )
                }
                savedItem to contradictionNote
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to run contradiction check learning", e)
            Result.failure(e)
        }
    }

    /**
     * Reinforces or down-weights memories based on user feedback (+1 useful / -1 needs correction)
     * and exports verified positive interactions to the local LoRA JSONL fine-tuning dataset.
     */
    fun recordResponseFeedback(
        userPrompt: String,
        assistantResponse: String,
        isPositive: Boolean,
        relatedCategory: String = ""
    ) {
        scope.launch {
            try {
                val topMatches = searchSemanticMemories(userPrompt, limit = 3)
                for (mem in topMatches) {
                    val entity = mkMemoryDao.getById(mem.id) ?: continue
                    val deltaReinf = if (isPositive) 1 else 0
                    val deltaConf = if (isPositive) 3.5 else -12.0
                    val updatedConf = (entity.confidenceScore + deltaConf).coerceIn(15.0, 99.5)
                    mkMemoryDao.upsert(
                        entity.copy(
                            reinforcements = (entity.reinforcements + deltaReinf).coerceAtLeast(1),
                            confidenceScore = updatedConf,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
                if (isPositive && userPrompt.length >= 4 && assistantResponse.length >= 12) {
                    appendLoraFineTuningExample(
                        instruction = userPrompt,
                        contextSummary = "Categoria: ${relatedCategory.ifBlank { "Geral" }}",
                        response = assistantResponse
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to record response feedback", e)
            }
        }
    }

    /**
     * Teacher → Student knowledge distillation:
     * When Gemini (cloud teacher) answers a substantive user question, extract and store
     * a compact factual takeaway in local Room semantic memory + local JSONL dataset so
     * the on-device LiteRT-LM model can handle similar future turns locally with 0 cloud tokens.
     */
    fun recordDistilledKnowledgeFromGemini(
        userPrompt: String,
        geminiResponse: String,
        category: String = "Conhecimento Geral"
    ) {
        val cleanPrompt = userPrompt.trim()
        val cleanResp = MkRichResponseFormatter.toCleanPlainText(geminiResponse).trim()
        // Skip trivial 1-word greetings so we only distill genuine knowledge
        if (cleanPrompt.length < 8 || cleanResp.length < 28) return

        scope.launch {
            try {
                val parsed = MkIntelligenceIntentParser.parse(cleanPrompt)
                val keywords = (parsed.coreKeywords + parsed.normalizedQuery.split(" ").filter { it.length >= 4 })
                    .distinct()
                    .take(10)
                val topicHash = parsed.normalizedQuery.hashCode().toUInt().toString(16)
                val docId = "distilled_$topicHash"
                val firstSentence = cleanResp.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.length >= 16 }
                    ?.take(220)
                    ?: cleanResp.take(220)

                val existing = runCatching { mkMemoryDao.getById(docId) }.getOrNull()
                val entity = MkMemoryEntity(
                    id = docId,
                    scope = SCOPE_TAUGHT_RULE,
                    memoryType = "DISTILLED_GEMINI",
                    topicKey = parsed.normalizedQuery.take(80),
                    title = "Aprendido: ${cleanPrompt.take(72)}",
                    content = firstSentence,
                    category = category.ifBlank { parsed.detectedCategory ?: "Conhecimento Geral" },
                    keywordsCsv = keywords.joinToString(","),
                    winningOfferId = "",
                    winningOfferTitle = "",
                    priceReference = parsed.maxBudget,
                    avgDiscount = 0,
                    reinforcements = (existing?.reinforcements ?: 0) + 1,
                    confidenceScore = ((existing?.confidenceScore ?: 84.0) + 2.0).coerceAtMost(98.0),
                    updatedAtMillis = System.currentTimeMillis(),
                    syncedToCloud = false
                )
                mkMemoryDao.upsert(entity)

                appendLoraFineTuningExample(
                    instruction = cleanPrompt,
                    contextSummary = "Destilação Gemini → Modelo Local (${entity.category})",
                    response = cleanResp.take(600)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to distill Gemini knowledge into local memory", e)
            }
        }
    }

    suspend fun getDistilledKnowledgeCount(): Int = withContext(Dispatchers.IO) {
        runCatching {
            mkMemoryDao.getTopMemories(500).count { it.memoryType == "DISTILLED_GEMINI" }
        }.getOrDefault(0)
    }

    /**
     * Separates persistent memory / RAG from future model weight fine-tuning:
     * appends verified conversational pairs to a local JSONL dataset (`mk_lora_dataset.jsonl`)
     * ready for future LoRA fine-tuning without claiming that the local model weights were retrained in-place.
     */
    private fun appendLoraFineTuningExample(
        instruction: String,
        contextSummary: String,
        response: String
    ) {
        runCatching {
            val loraFile = File(this.context.filesDir, "mk_lora_dataset.jsonl")
            fun esc(s: String): String = s
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "")
                .take(600)
            val jsonLine = """{"instruction":"${esc(instruction)}","context":"${esc(contextSummary)}","response":"${esc(response)}","timestamp":${System.currentTimeMillis()}}""" + "\n"
            loraFile.appendText(jsonLine)
        }
    }

    fun getExportedLoraExamplesCount(): Int {
        return runCatching {
            val loraFile = File(context.filesDir, "mk_lora_dataset.jsonl")
            if (!loraFile.exists()) 0 else loraFile.readLines().count { it.isNotBlank() }
        }.getOrDefault(0)
    }

    fun getLoraDatasetFilePath(): String = File(context.filesDir, "mk_lora_dataset.jsonl").absolutePath


    private suspend fun reinforceCloudCollectiveMemory(
        docId: String,
        topicKey: String,
        displayLabel: String,
        category: String,
        preferredTerms: List<String>,
        winningOffer: AffiliateOffer?,
        priceFallback: Double,
        contributorUid: String
    ) {
        val docRef = db.collection("mk_global_memory").document(docId)
        val snap = runCatching { docRef.get().await() }.getOrNull()
        val offerPrice = (winningOffer?.promoPrice ?: priceFallback).coerceIn(0.0, 1_000_000.0)
        val offerDiscount = (winningOffer?.discountPercent ?: 0L).toInt().coerceIn(0, 99)

        if (snap != null && snap.exists()) {
            val prevCount = (snap.getLong("usageCount") ?: 1L).coerceAtLeast(1L)
            val prevAvgPrice = snap.getDouble("avgPrice") ?: offerPrice
            val prevTerms = (snap.get("preferredTerms") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            val mergedTerms = (prevTerms + preferredTerms).distinct().take(12)
            val nextCount = prevCount + 1L
            val nextAvgPrice = if (offerPrice > 0.0 && prevAvgPrice > 0.0) {
                ((prevAvgPrice * prevCount) + offerPrice) / nextCount
            } else {
                maxOf(prevAvgPrice, offerPrice)
            }
            val nextConfidence = (70.0 + kotlin.math.ln(1.0 + nextCount.toDouble()) * 9.0).coerceIn(0.0, 99.5)

            val updates = mapOf(
                "displayLabel" to displayLabel.take(120),
                "category" to category.take(60),
                "preferredTerms" to mergedTerms,
                "winningOfferId" to (winningOffer?.id ?: snap.getString("winningOfferId").orEmpty()).take(128),
                "winningOfferTitle" to (winningOffer?.title ?: snap.getString("winningOfferTitle").orEmpty()).take(160),
                "avgPrice" to nextAvgPrice.coerceIn(0.0, 1_000_000.0),
                "avgDiscount" to maxOf(offerDiscount, (snap.getLong("avgDiscount") ?: 0L).toInt()).coerceIn(0, 99),
                "usageCount" to nextCount,
                "confidenceScore" to nextConfidence,
                "lastContributorUid" to contributorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
        } else {
            val payload = mapOf(
                "topicKey" to topicKey.take(96),
                "displayLabel" to displayLabel.take(120),
                "category" to category.take(60),
                "preferredTerms" to preferredTerms.take(12),
                "winningOfferId" to winningOffer?.id.orEmpty().take(128),
                "winningOfferTitle" to winningOffer?.title.orEmpty().take(160),
                "avgPrice" to offerPrice,
                "avgDiscount" to offerDiscount,
                "usageCount" to 1L,
                "confidenceScore" to 76.0,
                "active" to true,
                "lastContributorUid" to contributorUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
        }
    }

    private suspend fun upsertCloudPersonalMemory(
        uid: String,
        docId: String,
        memoryType: String,
        title: String,
        content: String,
        category: String,
        keywords: List<String>,
        priceReference: Double,
        reinforcements: Int
    ) {
        val docRef = db.collection("users").document(uid).collection("mk_memories").document(docId)
        val snap = runCatching { docRef.get().await() }.getOrNull()
        val safeTitle = title.ifBlank { "Preferência" }.take(120)
        val safeContent = content.ifBlank { safeTitle }.take(300)
        val safePrice = priceReference.coerceIn(0.0, 1_000_000.0)
        val safeReinf = reinforcements.coerceIn(1, 1_000_000)

        if (snap != null && snap.exists()) {
            docRef.update(
                mapOf(
                    "memoryType" to memoryType,
                    "title" to safeTitle,
                    "content" to safeContent,
                    "category" to category.take(60),
                    "keywords" to keywords.take(12),
                    "priceReference" to safePrice,
                    "reinforcements" to safeReinf,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "memoryType" to memoryType,
                    "title" to safeTitle,
                    "content" to safeContent,
                    "category" to category.take(60),
                    "keywords" to keywords.take(12),
                    "priceReference" to safePrice,
                    "reinforcements" to safeReinf,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private fun DocumentSnapshot.toGlobalMemoryItem(): MkGlobalMemoryItem? {
        val topic = getString("topicKey") ?: return null
        val label = getString("displayLabel") ?: topic
        return MkGlobalMemoryItem(
            id = id,
            topicKey = topic,
            displayLabel = label,
            category = getString("category").orEmpty(),
            preferredTerms = (get("preferredTerms") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            winningOfferId = getString("winningOfferId").orEmpty(),
            winningOfferTitle = getString("winningOfferTitle").orEmpty(),
            avgPrice = getDouble("avgPrice") ?: 0.0,
            avgDiscount = (getLong("avgDiscount") ?: 0L).toInt(),
            usageCount = (getLong("usageCount") ?: 1L).toInt(),
            confidenceScore = getDouble("confidenceScore") ?: 75.0,
            updatedAtMillis = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    private fun DocumentSnapshot.toPersonalMemoryItem(): MkPersonalMemoryItem? {
        val title = getString("title") ?: return null
        val content = getString("content") ?: return null
        return MkPersonalMemoryItem(
            id = id,
            memoryType = getString("memoryType") ?: "PREFERENCE",
            title = title,
            content = content,
            category = getString("category").orEmpty(),
            keywords = (get("keywords") as? List<*>)?.filterIsInstance<String>().orEmpty(),
            priceReference = getDouble("priceReference") ?: 0.0,
            reinforcements = (getLong("reinforcements") ?: 1L).toInt(),
            updatedAtMillis = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    private fun MkGlobalMemoryItem.toRoomEntity(): MkMemoryEntity = MkMemoryEntity(
        id = "global_$id",
        scope = SCOPE_COLLECTIVE_MIRROR,
        memoryType = "QUERY_OUTCOME",
        topicKey = topicKey,
        title = displayLabel,
        content = if (winningOfferTitle.isNotBlank()) "Destaque coletivo: $winningOfferTitle" else displayLabel,
        category = category,
        keywordsCsv = preferredTerms.joinToString(","),
        winningOfferId = winningOfferId,
        winningOfferTitle = winningOfferTitle,
        priceReference = avgPrice,
        avgDiscount = avgDiscount,
        reinforcements = usageCount,
        confidenceScore = confidenceScore,
        syncedToCloud = true,
        updatedAtMillis = updatedAtMillis
    )

    private fun MkPersonalMemoryItem.toRoomEntity(synced: Boolean): MkMemoryEntity = MkMemoryEntity(
        id = id,
        scope = if (memoryType == "TAUGHT_FACT") SCOPE_TAUGHT_RULE else SCOPE_LOCAL_PERSONAL,
        memoryType = memoryType,
        topicKey = keywords.take(3).joinToString("_").ifBlank { "pessoal" },
        title = title,
        content = content,
        category = category,
        keywordsCsv = keywords.joinToString(","),
        priceReference = priceReference,
        reinforcements = reinforcements,
        confidenceScore = 92.0,
        syncedToCloud = synced,
        updatedAtMillis = updatedAtMillis
    )

    private fun MkMemoryEntity.toGlobalMemoryItem(): MkGlobalMemoryItem = MkGlobalMemoryItem(
        id = id.removePrefix("global_"),
        topicKey = topicKey,
        displayLabel = title,
        category = category,
        preferredTerms = keywordsCsv.split(",").filter { it.isNotBlank() },
        winningOfferId = winningOfferId,
        winningOfferTitle = winningOfferTitle,
        avgPrice = priceReference,
        avgDiscount = avgDiscount,
        usageCount = reinforcements,
        confidenceScore = confidenceScore,
        updatedAtMillis = updatedAtMillis
    )

    private fun MkMemoryEntity.toPersonalMemoryItem(): MkPersonalMemoryItem = MkPersonalMemoryItem(
        id = id,
        memoryType = memoryType,
        title = title,
        content = content,
        category = category,
        keywords = keywordsCsv.split(",").filter { it.isNotBlank() },
        priceReference = priceReference,
        reinforcements = reinforcements,
        updatedAtMillis = updatedAtMillis
    )

    companion object {
        private const val TAG = "MkMemoryRepo"
        const val SCOPE_LOCAL_PERSONAL = "LOCAL_PERSONAL"
        const val SCOPE_TAUGHT_RULE = "TAUGHT_RULE"
        const val SCOPE_COLLECTIVE_MIRROR = "COLLECTIVE_MIRROR"
    }
}
