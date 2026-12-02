package com.example.data.repository

import android.util.Log
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.AnalyticsEvent
import com.example.data.model.CartItem
import com.example.data.model.CustomerSegment
import com.example.data.model.FavoriteOffer
import com.example.data.model.HistoryActionType
import com.example.data.model.HistoryEntry
import com.example.data.model.OfferCategory
import com.example.data.model.OrderStatus
import com.example.data.model.PriceHistorySnapshot
import com.example.data.model.ProductAlert
import com.example.data.model.PromoCampaign
import com.example.data.model.TrackedOrder
import com.example.data.model.UserProfile
import com.example.data.model.ValidCategoryIconKeys
import com.example.util.AdminPinHasher
import com.example.util.AffiliateUrlValidator
import com.example.util.FrontMkProductVideoParser
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

@Singleton
class LumeFirestoreRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Usuário precisa estar autenticado antes de acessar o Firestore.")

    private fun currentDayBucket(): Long = (System.currentTimeMillis() / 86_400_000L).coerceIn(18000L, 50000L)

    private fun sanitizeStoredOfferImageUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("https://") -> trimmed.take(600)
            CloudflareR2MediaRepository.isR2Uri(trimmed) -> trimmed.take(600)
            OfferCutoutRepository.isCutoutUri(trimmed) -> trimmed.take(600)
            else -> ""
        }
    }

    // --- USER PROFILE & AUTO-SEGMENTATION ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "Membro FrontMK").take(100)
                val safeEmail = user.email.orEmpty().take(200)
                val safePhoto = user.photoUrl?.toString()?.takeIf { it.startsWith("https://") }?.take(600)
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    put("email", safeEmail)
                    if (safePhoto != null) put("photoUrl", safePhoto)
                    put("segment", CustomerSegment.NEW.name)
                    put("accountStatus", AccountStatus.ACTIVE.name)
                    put("totalClicks", 0L)
                    put("totalConversions", 0L)
                    put("favoriteCategory", "Tecnologia")
                    put("flashAlertsEnabled", true)
                    put("orderAlertsEnabled", true)
                    put("promoAlertsEnabled", true)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateAlertPreferences(
        userId: String,
        flashEnabled: Boolean,
        orderEnabled: Boolean,
        promoEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "flashAlertsEnabled" to flashEnabled,
                    "orderAlertsEnabled" to orderEnabled,
                    "promoAlertsEnabled" to promoEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateInterestCategories(userId: String, categories: List<String>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleaned = categories.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(12)
            db.collection("users").document(uid).update(
                mapOf(
                    "interestCategories" to cleaned,
                    "favoriteCategory" to (cleaned.firstOrNull() ?: "Tecnologia").take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPhotoUrl(userId: String, photoUri: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val safePhoto = sanitizeStoredOfferImageUrl(photoUri)
            db.collection("users").document(uid).update(
                mapOf(
                    "photoUrl" to safePhoto,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN PIN SESSION ---

    suspend fun unlockAdminWithPin(pin: String): Result<Unit> {
        if (!AdminPinHasher.isValidPin(pin)) {
            return Result.failure(IllegalArgumentException("PIN administrativo inválido."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "admin_sessions/$uid"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "pinDigest" to AdminPinHasher.computeDigest(pin),
                "grantedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admin_sessions").document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun hasActiveAdminSession(userId: String): Boolean {
        return try {
            if (userId.isBlank()) return false
            val snap = db.collection("admin_sessions").document(userId).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admin_sessions/$userId")
            false
        }
    }

    suspend fun lockAdminSession(userId: String): Result<Unit> {
        val path = "admin_sessions/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("admin_sessions").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- OFFERS CATALOG ---

    fun observeActiveOffers(userId: String? = null): Flow<List<AffiliateOffer>> = flow {
        val path = "offers"
        emitAll(
            db.collection("offers")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AffiliateOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    /**
     * One-shot fetch of active catalog offers used by the Vitrine's controlled refresh cycle
     * (first entry, 1-minute background tick, pull-to-refresh, and post-mutation reload) to avoid
     * continuous real-time snapshot recompositions during scrolling.
     */
    suspend fun fetchActiveOffersOnce(userId: String? = null): Result<List<AffiliateOffer>> {
        val path = "offers"
        return try {
            val snap = db.collection("offers")
                .whereEqualTo("active", true)
                .get()
                .await()
            val items = snap.toObjects(AffiliateOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logStreamError(e, OperationType.LIST, path, userId)
            Result.failure(e)
        }
    }

    fun observeAllOffersAdmin(userId: String): Flow<List<AffiliateOffer>> = flow {
        require(userId.isNotBlank())
        val path = "offers"
        emitAll(
            db.collection("offers")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AffiliateOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createOfferAdmin(offer: AffiliateOffer): Result<String> {
        val path = "offers"
        return try {
            val uid = requireUserId()
            val title = offer.title.trim().take(160)
            require(title.length >= 2) { "Título precisa ter ao menos 2 caracteres." }
            require(offer.originalPrice > 0.0 && offer.promoPrice > 0.0 && offer.promoPrice <= offer.originalPrice) {
                "Preço promocional deve ser maior que zero e menor ou igual ao preço original."
            }
            require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl)) {
                "O link afiliado deve ser uma URL HTTPS válida."
            }
            val discount = if (offer.originalPrice > offer.promoPrice) {
                (((offer.originalPrice - offer.promoPrice) / offer.originalPrice) * 100.0).roundToLong().coerceIn(0L, 99L)
            } else {
                offer.discountPercent.coerceIn(0L, 99L)
            }
            val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
            val safeVideo = FrontMkProductVideoParser.normalizeCanonicalUrl(offer.videoUrl)
            val docRef = db.collection("offers").document()
            val payload = mapOf(
                "title" to title,
                "description" to offer.description.trim().take(600),
                "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                "originalPrice" to offer.originalPrice.coerceAtMost(1_000_000.0),
                "promoPrice" to offer.promoPrice.coerceAtMost(offer.originalPrice),
                "discountPercent" to discount,
                "imageUrl" to safeImage,
                "videoUrl" to safeVideo,
                "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                "couponCode" to offer.couponCode.trim().uppercase().take(40),
                "stockCount" to offer.stockCount.coerceIn(0L, 1_000_000L),
                "flashDeal" to offer.flashDeal,
                "flashEndsAtMillis" to offer.flashEndsAtMillis.coerceAtLeast(0L),
                "targetSegment" to CustomerSegment.fromRaw(offer.targetSegment).name,
                "active" to offer.active,
                "clickCount" to 0L,
                "conversionCount" to 0L,
                "commissionRate" to offer.commissionRate.coerceIn(0.0, 0.5),
                "externalId" to offer.externalId.trim().take(80),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            runCatching {
                recordPriceHistorySnapshot(
                    offerId = docRef.id,
                    promoPrice = offer.promoPrice.coerceAtMost(offer.originalPrice),
                    originalPrice = offer.originalPrice.coerceAtMost(1_000_000.0),
                    discountPercent = discount,
                    source = "ADMIN_CREATE",
                    offerActive = offer.active
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Failed to persist cloud price_history snapshot on create (${docRef.id}): ${err.message}")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOfferAdmin(offer: AffiliateOffer): Result<Unit> {
        val path = "offers/${offer.id}"
        return try {
            requireUserId()
            require(offer.id.isNotBlank()) { "ID da oferta inválido." }
            require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl)) {
                "O link afiliado deve ser uma URL HTTPS válida."
            }
            val safeOriginal = offer.originalPrice.coerceAtLeast(offer.promoPrice).coerceIn(0.01, 1_000_000.0)
            val safePromo = offer.promoPrice.coerceIn(0.01, safeOriginal)
            val discount = if (safeOriginal > safePromo) {
                (((safeOriginal - safePromo) / safeOriginal) * 100.0).roundToLong().coerceIn(0L, 99L)
            } else {
                offer.discountPercent.coerceIn(0L, 99L)
            }
            val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
            val safeVideo = FrontMkProductVideoParser.normalizeCanonicalUrl(offer.videoUrl)

            // Snapshot previous price before overwriting so legacy offers or first edits immediately get a real 2-point curve
            val previousOffer = runCatching { fetchOfferByIdOnce(offer.id) }.getOrNull()

            db.collection("offers").document(offer.id).update(
                mapOf(
                    "title" to offer.title.trim().take(160),
                    "description" to offer.description.trim().take(600),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                    "originalPrice" to safeOriginal,
                    "promoPrice" to safePromo,
                    "discountPercent" to discount,
                    "imageUrl" to safeImage,
                    "videoUrl" to safeVideo,
                    "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                    "couponCode" to offer.couponCode.trim().uppercase().take(40),
                    "stockCount" to offer.stockCount.coerceIn(0L, 1_000_000L),
                    "flashDeal" to offer.flashDeal,
                    "flashEndsAtMillis" to offer.flashEndsAtMillis.coerceAtLeast(0L),
                    "targetSegment" to CustomerSegment.fromRaw(offer.targetSegment).name,
                    "active" to offer.active,
                    "commissionRate" to offer.commissionRate.coerceIn(0.0, 0.5),
                    "externalId" to offer.externalId.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                if (previousOffer != null &&
                    previousOffer.promoPrice > 0.0 &&
                    kotlin.math.abs(previousOffer.promoPrice - safePromo) > 0.01
                ) {
                    val existingHistory = db.collection("offers")
                        .document(offer.id)
                        .collection("price_history")
                        .get()
                        .await()
                        .toObjects(PriceHistorySnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.recordedAt ?: Timestamp(0, 0) }
                    val latestRecorded = existingHistory.lastOrNull()
                    val needsPreviousBaseline = latestRecorded == null ||
                        kotlin.math.abs(latestRecorded.promoPrice - previousOffer.promoPrice) > 0.01
                    if (needsPreviousBaseline) {
                        val safeMaxPastMillis = System.currentTimeMillis() - 10_000L
                        val rawPrevMillis = previousOffer.updatedAt?.toDate()?.time
                            ?: previousOffer.createdAt?.toDate()?.time
                            ?: (safeMaxPastMillis - 50_000L)
                        val baselineMillis = rawPrevMillis.coerceAtMost(safeMaxPastMillis).coerceAtLeast(1_000L)
                        val prevOrig = previousOffer.originalPrice.coerceAtLeast(previousOffer.promoPrice)
                        val prevDiscount = if (prevOrig > previousOffer.promoPrice) {
                            (((prevOrig - previousOffer.promoPrice) / prevOrig) * 100.0).roundToLong().coerceIn(0L, 99L)
                        } else {
                            previousOffer.discountPercent.coerceIn(0L, 99L)
                        }
                        recordPriceHistorySnapshot(
                            offerId = offer.id,
                            promoPrice = previousOffer.promoPrice,
                            originalPrice = prevOrig,
                            discountPercent = prevDiscount,
                            source = "SYNC",
                            offerActive = offer.active,
                            recordedAtOverride = Timestamp(java.util.Date(baselineMillis))
                        )
                    }
                }
                recordPriceHistorySnapshot(
                    offerId = offer.id,
                    promoPrice = safePromo,
                    originalPrice = safeOriginal,
                    discountPercent = discount,
                    source = "ADMIN_UPDATE",
                    offerActive = offer.active
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Failed to persist cloud price_history snapshot on update (${offer.id}): ${err.message}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun recordPriceHistorySnapshot(
        offerId: String,
        promoPrice: Double,
        originalPrice: Double,
        discountPercent: Long,
        source: String,
        offerActive: Boolean,
        recordedAtOverride: Timestamp? = null
    ) {
        if (offerId.isBlank() || promoPrice <= 0.0) return
        val safeOriginal = originalPrice.coerceAtLeast(promoPrice).coerceAtMost(1_000_000.0)
        val snapRef = db.collection("offers").document(offerId).collection("price_history").document()
        snapRef.set(
            mapOf(
                "offerId" to offerId,
                "promoPrice" to promoPrice.coerceIn(0.01, safeOriginal),
                "originalPrice" to safeOriginal,
                "discountPercent" to discountPercent.coerceIn(0L, 99L),
                "source" to source,
                "offerActive" to offerActive,
                "recordedAt" to (recordedAtOverride ?: FieldValue.serverTimestamp())
            )
        ).await()
    }

    fun observePriceHistory(offerId: String): Flow<List<PriceHistorySnapshot>> = flow {
        if (offerId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "offers/$offerId/price_history"
        emitAll(
            db.collection("offers")
                .document(offerId)
                .collection("price_history")
                .whereEqualTo("offerActive", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PriceHistorySnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.recordedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, null)
                    emit(emptyList())
                }
        )
    }

    suspend fun fetchOfferByIdOnce(offerId: String): AffiliateOffer? {
        if (offerId.isBlank()) return null
        return try {
            val snap = db.collection("offers").document(offerId).get().await()
            if (snap.exists()) {
                snap.toObject(AffiliateOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "offers/$offerId")
            null
        }
    }

    suspend fun updateOfferStockAdmin(offerId: String, newStock: Long): Result<Unit> {
        val path = "offers/$offerId"
        return try {
            requireUserId()
            require(offerId.isNotBlank())
            db.collection("offers").document(offerId).update(
                mapOf(
                    "stockCount" to newStock.coerceIn(0L, 1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleOfferActiveAdmin(offerId: String, active: Boolean): Result<Unit> {
        val path = "offers/$offerId"
        return try {
            requireUserId()
            require(offerId.isNotBlank())
            db.collection("offers").document(offerId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (active) {
                runCatching {
                    val refreshed = fetchOfferByIdOnce(offerId)
                    if (refreshed != null && refreshed.promoPrice > 0.0) {
                        recordPriceHistorySnapshot(
                            offerId = offerId,
                            promoPrice = refreshed.promoPrice,
                            originalPrice = refreshed.originalPrice.coerceAtLeast(refreshed.promoPrice),
                            discountPercent = refreshed.discountPercent,
                            source = "ADMIN_UPDATE",
                            offerActive = true
                        )
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Failed to record active price snapshot on activation ($offerId): ${err.message}")
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleOfferFlashAdmin(
        offerId: String,
        flashDeal: Boolean,
        flashEndsAtMillis: Long
    ): Result<Unit> {
        val path = "offers/$offerId"
        return try {
            requireUserId()
            require(offerId.isNotBlank())
            db.collection("offers").document(offerId).update(
                mapOf(
                    "flashDeal" to flashDeal,
                    "flashEndsAtMillis" to flashEndsAtMillis.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOfferAdmin(offerId: String): Result<Unit> {
        val path = "offers/$offerId"
        return try {
            requireUserId()
            require(offerId.isNotBlank())
            db.collection("offers").document(offerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- CLICK TRACKING, CONVERSIONS, FAVORITES & HISTORY ---

    suspend fun trackAffiliateClick(
        offer: AffiliateOffer,
        currentProfile: UserProfile?,
        isStoredCatalogOffer: Boolean = true
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl)) {
            return Result.failure(IllegalArgumentException("Link afiliado inválido."))
        }
        val safeOfferId = offer.id.ifBlank { offer.externalId.ifBlank { "ext_${System.currentTimeMillis()}" } }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return try {
            val batch = db.batch()

            // 1. Append history entry
            val historyRef = db.collection("users").document(uid).collection("history").document()
            batch.set(
                historyRef,
                mapOf(
                    "offerId" to safeOfferId,
                    "title" to offer.title.trim().take(160),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                    "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                    "actionType" to HistoryActionType.CLICK.name,
                    "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                    "visitedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. Append analytics click event
            val analyticsRef = db.collection("analytics_events").document()
            batch.set(
                analyticsRef,
                mapOf(
                    "userId" to uid,
                    "offerId" to safeOfferId,
                    "offerTitle" to offer.title.trim().take(160),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                    "eventType" to "CLICK",
                    "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                    "estimatedCommission" to 0.0,
                    "dayBucket" to currentDayBucket(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Increment catalog offer clickCount (+1) if stored in Firestore
            if (isStoredCatalogOffer && offer.id.isNotBlank()) {
                val offerRef = db.collection("offers").document(offer.id)
                batch.update(
                    offerRef,
                    mapOf(
                        "clickCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 4. Auto-segment user based on clicks & category affinity
            val newClicks = (currentProfile?.totalClicks ?: 0L) + 1L
            val conversions = currentProfile?.totalConversions ?: 0L
            val nextSegment = computeAutoSegment(
                clicks = newClicks,
                conversions = conversions,
                category = offer.category
            )
            val userRef = db.collection("users").document(uid)
            batch.update(
                userRef,
                mapOf(
                    "totalClicks" to FieldValue.increment(1L),
                    "favoriteCategory" to offer.category.trim().ifBlank { "Tecnologia" }.take(80),
                    "segment" to nextSegment.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "analytics_events")
            Result.failure(e)
        }
    }

    suspend fun registerOrderConversion(
        offer: AffiliateOffer,
        currentProfile: UserProfile?,
        isStoredCatalogOffer: Boolean = true
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val safeOfferId = offer.id.ifBlank { offer.externalId.ifBlank { "ext_${System.currentTimeMillis()}" } }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return try {
            val batch = db.batch()
            val orderRef = db.collection("orders").document()
            val estimatedCommission = (offer.promoPrice * offer.commissionRate.coerceIn(0.01, 0.5))
                .coerceAtMost(500_000.0)

            batch.set(
                orderRef,
                mapOf(
                    "userId" to uid,
                    "offerId" to safeOfferId,
                    "offerTitle" to offer.title.trim().take(160),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "amount" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                    "status" to OrderStatus.PENDING.name,
                    "trackingNote" to "Pedido registrado via link afiliado — aguardando confirmação",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val analyticsRef = db.collection("analytics_events").document()
            batch.set(
                analyticsRef,
                mapOf(
                    "userId" to uid,
                    "offerId" to safeOfferId,
                    "offerTitle" to offer.title.trim().take(160),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                    "eventType" to "CONVERSION",
                    "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                    "estimatedCommission" to estimatedCommission,
                    "dayBucket" to currentDayBucket(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val historyRef = db.collection("users").document(uid).collection("history").document()
            batch.set(
                historyRef,
                mapOf(
                    "offerId" to safeOfferId,
                    "title" to offer.title.trim().take(160),
                    "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                    "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                    "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                    "actionType" to HistoryActionType.CONVERSION.name,
                    "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                    "visitedAt" to FieldValue.serverTimestamp()
                )
            )

            if (isStoredCatalogOffer && offer.id.isNotBlank()) {
                val offerRef = db.collection("offers").document(offer.id)
                batch.update(
                    offerRef,
                    mapOf(
                        "conversionCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val nextSegment = computeAutoSegment(
                clicks = currentProfile?.totalClicks ?: 1L,
                conversions = (currentProfile?.totalConversions ?: 0L) + 1L,
                category = offer.category
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "totalConversions" to FieldValue.increment(1L),
                    "segment" to nextSegment.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "orders")
            Result.failure(e)
        }
    }

    private fun computeAutoSegment(clicks: Long, conversions: Long, category: String): CustomerSegment {
        if (conversions >= 2L || clicks >= 10L) return CustomerSegment.VIP
        val techCategories = setOf("Tecnologia", "Áudio", "Games", "Smartphones")
        if (category in techCategories && clicks >= 2L) return CustomerSegment.TECH
        return if (clicks >= 3L) CustomerSegment.GENERAL else CustomerSegment.NEW
    }

    // --- FAVORITES & HISTORY ---

    fun observeFavorites(userId: String): Flow<List<FavoriteOffer>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/favorites"
        emitAll(
            db.collection("users").document(userId).collection("favorites")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FavoriteOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.savedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun toggleFavorite(userId: String, offer: AffiliateOffer, currentlyFavorite: Boolean): Result<Unit> {
        val safeOfferId = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$userId/favorites/$safeOfferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("favorites").document(safeOfferId)
            if (currentlyFavorite) {
                ref.delete().await()
            } else {
                require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl))
                val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
                ref.set(
                    mapOf(
                        "offerId" to safeOfferId,
                        "title" to offer.title.trim().take(160),
                        "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                        "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                        "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                        "originalPrice" to offer.originalPrice.coerceIn(0.01, 1_000_000.0),
                        "discountPercent" to offer.discountPercent.coerceIn(0L, 99L),
                        "imageUrl" to safeImage,
                        "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- CART (AUTH-GATED) ---

    fun observeCart(userId: String): Flow<List<CartItem>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/cart"
        emitAll(
            db.collection("users").document(userId).collection("cart")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.addedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addOrIncrementCartItem(
        userId: String,
        offer: AffiliateOffer,
        existingItem: CartItem?
    ): Result<Unit> {
        val safeOfferId = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$userId/cart/$safeOfferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("cart").document(safeOfferId)
            if (existingItem != null) {
                val nextQty = (existingItem.quantity + 1L).coerceIn(1L, 99L)
                ref.update(
                    mapOf(
                        "quantity" to nextQty,
                        "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                        "originalPrice" to offer.originalPrice.coerceIn(offer.promoPrice, 1_000_000.0),
                        "discountPercent" to offer.discountPercent.coerceIn(0L, 99L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl))
                val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
                ref.set(
                    mapOf(
                        "offerId" to safeOfferId,
                        "title" to offer.title.trim().take(160),
                        "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                        "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                        "promoPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                        "originalPrice" to offer.originalPrice.coerceIn(offer.promoPrice, 1_000_000.0),
                        "discountPercent" to offer.discountPercent.coerceIn(0L, 99L),
                        "quantity" to 1L,
                        "imageUrl" to safeImage,
                        "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                        "addedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCartQuantity(userId: String, offerId: String, newQuantity: Long): Result<Unit> {
        val path = "users/$userId/cart/$offerId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("cart").document(offerId)
            if (newQuantity <= 0L) {
                ref.delete().await()
            } else {
                ref.update(
                    mapOf(
                        "quantity" to newQuantity.coerceIn(1L, 99L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeCartItem(userId: String, offerId: String): Result<Unit> {
        val path = "users/$userId/cart/$offerId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("cart").document(offerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PRODUCT ALERTS (AUTH-GATED) ---

    fun observeProductAlerts(userId: String): Flow<List<ProductAlert>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/product_alerts"
        emitAll(
            db.collection("users").document(userId).collection("product_alerts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ProductAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun toggleProductAlert(
        userId: String,
        offer: AffiliateOffer,
        currentlyWatching: Boolean
    ): Result<Unit> {
        val safeOfferId = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$userId/product_alerts/$safeOfferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val ref = db.collection("users").document(uid).collection("product_alerts").document(safeOfferId)
            if (currentlyWatching) {
                ref.delete().await()
            } else {
                require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl))
                val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
                ref.set(
                    mapOf(
                        "offerId" to safeOfferId,
                        "title" to offer.title.trim().take(160),
                        "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                        "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                        "watchedPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                        "targetPrice" to (offer.promoPrice * 0.90).coerceIn(0.01, 1_000_000.0),
                        "originalPrice" to offer.originalPrice.coerceIn(offer.promoPrice, 1_000_000.0),
                        "notifyPriceDrop" to true,
                        "notifyFlashDeal" to true,
                        "notifyLowStock" to true,
                        "imageUrl" to safeImage,
                        "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProductAlert(
        userId: String,
        offer: AffiliateOffer,
        targetPrice: Double,
        notifyPriceDrop: Boolean,
        notifyFlashDeal: Boolean,
        notifyLowStock: Boolean
    ): Result<Unit> {
        val safeOfferId = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$userId/product_alerts/$safeOfferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(AffiliateUrlValidator.isSafeHttpsUrl(offer.affiliateUrl))
            val safeTarget = targetPrice.coerceIn(0.01, 1_000_000.0)
            val safeImage = sanitizeStoredOfferImageUrl(offer.imageUrl)
            db.collection("users").document(uid).collection("product_alerts").document(safeOfferId)
                .set(
                    mapOf(
                        "offerId" to safeOfferId,
                        "title" to offer.title.trim().take(160),
                        "platform" to AffiliatePlatform.fromRaw(offer.platform).name,
                        "category" to offer.category.trim().ifBlank { "Tecnologia" }.take(60),
                        "watchedPrice" to offer.promoPrice.coerceIn(0.01, 1_000_000.0),
                        "targetPrice" to safeTarget,
                        "originalPrice" to offer.originalPrice.coerceIn(offer.promoPrice, 1_000_000.0),
                        "notifyPriceDrop" to notifyPriceDrop,
                        "notifyFlashDeal" to notifyFlashDeal,
                        "notifyLowStock" to notifyLowStock,
                        "imageUrl" to safeImage,
                        "affiliateUrl" to offer.affiliateUrl.trim().take(800),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProductAlert(userId: String, offerId: String): Result<Unit> {
        val safeOfferId = offerId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val path = "users/$userId/product_alerts/$safeOfferId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("product_alerts").document(safeOfferId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeHistory(userId: String): Flow<List<HistoryEntry>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/history"
        emitAll(
            db.collection("users").document(userId).collection("history")
                .snapshots()
                .map { snap ->
                    snap.toObjects(HistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.visitedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun deleteHistoryEntry(userId: String, entryId: String): Result<Unit> {
        val path = "users/$userId/history/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).collection("history").document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- ANALYTICS EVENTS ---

    fun observeUserAnalytics(userId: String): Flow<List<AnalyticsEvent>> = flow {
        require(userId.isNotBlank())
        val path = "analytics_events"
        emitAll(
            db.collection("analytics_events")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AnalyticsEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeGlobalAnalyticsAdmin(userId: String): Flow<List<AnalyticsEvent>> = flow {
        require(userId.isNotBlank())
        val path = "analytics_events"
        emitAll(
            db.collection("analytics_events")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AnalyticsEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    // --- ORDERS ---

    fun observeUserOrders(userId: String): Flow<List<TrackedOrder>> = flow {
        require(userId.isNotBlank())
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TrackedOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeAllOrdersAdmin(userId: String): Flow<List<TrackedOrder>> = flow {
        require(userId.isNotBlank())
        val path = "orders"
        emitAll(
            db.collection("orders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TrackedOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateOrderStatusAdmin(
        orderId: String,
        newStatus: OrderStatus,
        trackingNote: String
    ): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank())
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to newStatus.name,
                    "trackingNote" to trackingNote.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingOrder(orderId: String): Result<Unit> {
        val path = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to OrderStatus.CANCELLED.name,
                    "trackingNote" to "Cancelado pelo usuário",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN USERS & CAMPAIGNS ---

    fun observeAllUsersAdmin(userId: String): Flow<List<UserProfile>> = flow {
        require(userId.isNotBlank())
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.totalClicks }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateUserAdmin(
        targetUserId: String,
        segment: CustomerSegment,
        status: AccountStatus
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            require(targetUserId.isNotBlank())
            val validSegment = if (segment == CustomerSegment.ALL) CustomerSegment.GENERAL else segment
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "segment" to validSegment.name,
                    "accountStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveCampaigns(userId: String? = null): Flow<List<PromoCampaign>> = flow {
        val path = "campaigns"
        val query = if (userId.isNullOrBlank()) {
            db.collection("campaigns")
                .whereEqualTo("active", true)
                .whereEqualTo("targetSegment", CustomerSegment.ALL.name)
        } else {
            db.collection("campaigns")
                .whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(PromoCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeAllCampaignsAdmin(userId: String): Flow<List<PromoCampaign>> = flow {
        require(userId.isNotBlank())
        val path = "campaigns"
        emitAll(
            db.collection("campaigns")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PromoCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCampaignAdmin(
        title: String,
        message: String,
        targetSegment: CustomerSegment,
        offerId: String,
        platform: AffiliatePlatform
    ): Result<String> {
        val path = "campaigns"
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Título da campanha muito curto." }
            require(message.trim().length >= 2) { "Mensagem da campanha muito curta." }
            val docRef = db.collection("campaigns").document()
            docRef.set(
                mapOf(
                    "title" to title.trim().take(120),
                    "message" to message.trim().take(300),
                    "targetSegment" to targetSegment.name,
                    "offerId" to offerId.trim().take(128),
                    "platform" to platform.name,
                    "active" to true,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCampaignAdmin(campaignId: String): Result<Unit> {
        val path = "campaigns/$campaignId"
        return try {
            requireUserId()
            db.collection("campaigns").document(campaignId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- DYNAMIC OFFER CATEGORIES (CLOUD-SYNCED) ---

    fun observeActiveCategories(userId: String? = null): Flow<List<OfferCategory>> = flow {
        val path = "categories"
        emitAll(
            db.collection("categories")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OfferCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<OfferCategory> { it.displayOrder }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    emit(emptyList())
                }
        )
    }

    fun observeAllCategoriesAdmin(userId: String): Flow<List<OfferCategory>> = flow {
        require(userId.isNotBlank())
        val path = "categories"
        emitAll(
            db.collection("categories")
                .snapshots()
                .map { snap ->
                    snap.toObjects(OfferCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<OfferCategory> { it.displayOrder }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun createCategoryAdmin(
        name: String,
        iconKey: String,
        active: Boolean,
        displayOrder: Long
    ): Result<String> {
        val path = "categories"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.length >= 2) { "Nome da categoria precisa ter ao menos 2 caracteres." }
            val safeIcon = iconKey.trim().uppercase().takeIf { it in ValidCategoryIconKeys } ?: "LOCAL_OFFER"
            val docRef = db.collection("categories").document()
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "iconKey" to safeIcon,
                    "active" to active,
                    "displayOrder" to displayOrder.coerceIn(0L, 1000L),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCategoryAdmin(
        categoryId: String,
        name: String,
        iconKey: String,
        active: Boolean,
        displayOrder: Long
    ): Result<Unit> {
        val path = "categories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank()) { "ID da categoria inválido." }
            val cleanName = name.trim().take(40)
            require(cleanName.length >= 2) { "Nome da categoria precisa ter ao menos 2 caracteres." }
            val safeIcon = iconKey.trim().uppercase().takeIf { it in ValidCategoryIconKeys } ?: "LOCAL_OFFER"
            db.collection("categories").document(categoryId).update(
                mapOf(
                    "name" to cleanName,
                    "iconKey" to safeIcon,
                    "active" to active,
                    "displayOrder" to displayOrder.coerceIn(0L, 1000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCategoryActiveAdmin(categoryId: String, active: Boolean): Result<Unit> {
        val path = "categories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank())
            db.collection("categories").document(categoryId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCategoryOrderAdmin(categoryId: String, displayOrder: Long): Result<Unit> {
        val path = "categories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank())
            db.collection("categories").document(categoryId).update(
                mapOf(
                    "displayOrder" to displayOrder.coerceIn(0L, 1000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategoryAdmin(categoryId: String): Result<Unit> {
        val path = "categories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank())
            db.collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- WORKMANAGER ONE-SHOT QUERIES (AUTH-GATED) ---

    data class WorkerSyncSnapshot(
        val activeOffers: List<AffiliateOffer> = emptyList(),
        val campaigns: List<PromoCampaign> = emptyList(),
        val orders: List<TrackedOrder> = emptyList(),
        val productAlerts: List<ProductAlert> = emptyList()
    )

    suspend fun fetchWorkerSyncSnapshot(): WorkerSyncSnapshot {
        val uid = auth.currentUser?.uid ?: return WorkerSyncSnapshot()
        return try {
            val activeOffers = db.collection("offers")
                .whereEqualTo("active", true)
                .get()
                .await()
                .toObjects(AffiliateOffer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val campaigns = db.collection("campaigns")
                .whereEqualTo("active", true)
                .get()
                .await()
                .toObjects(PromoCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val orders = db.collection("orders")
                .whereEqualTo("userId", uid)
                .get()
                .await()
                .toObjects(TrackedOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val productAlerts = db.collection("users")
                .document(uid)
                .collection("product_alerts")
                .get()
                .await()
                .toObjects(ProductAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            WorkerSyncSnapshot(
                activeOffers = activeOffers,
                campaigns = campaigns,
                orders = orders,
                productAlerts = productAlerts
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "worker_sync")
            WorkerSyncSnapshot()
        }
    }

    suspend fun fetchUserProfileOnce(userId: String): UserProfile? {
        return try {
            db.collection("users").document(userId).get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            null
        }
    }

    private fun logStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String?
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && (expectedUid.isNullOrBlank() || auth.currentUser?.uid == expectedUid)) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private companion object {
        const val TAG = "LumeFirestoreRepository"
    }
}
