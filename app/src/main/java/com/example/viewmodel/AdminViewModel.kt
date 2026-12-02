package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountStatus
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.AnalyticsEvent
import com.example.data.model.CustomerSegment
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.OfferCategory
import com.example.data.model.OrderStatus
import com.example.data.model.PromoCampaign
import com.example.data.model.TrackedOrder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.paging.OffersPagingRepository
import com.example.data.remote.LinkPhotoExtractor
import com.example.data.remote.LinkPreviewUiState
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.FrontMkCatalogRefreshSignal
import com.example.data.repository.LumeFirestoreRepository
import com.example.data.repository.MediaAssetRecord
import com.example.data.repository.MediaFolder
import com.example.data.repository.OfferCutoutRepository
import com.example.data.repository.OfflineCacheRepository
import com.example.domain.imaging.BackgroundRemovalUiState
import com.example.domain.imaging.LocalBackgroundRemover
import com.example.util.AffiliateUrlValidator
import com.example.worker.PromoNotificationHelper
import java.io.File
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val firestoreRepository: LumeFirestoreRepository,
    private val offersPagingRepository: OffersPagingRepository,
    private val offlineCacheRepository: OfflineCacheRepository,
    private val catalogRefreshSignal: FrontMkCatalogRefreshSignal,
    private val linkPhotoExtractor: LinkPhotoExtractor,
    private val localBackgroundRemover: LocalBackgroundRemover,
    private val offerCutoutRepository: OfferCutoutRepository,
    private val r2MediaRepository: CloudflareR2MediaRepository,
    private val auth: FirebaseAuth,
    private val notificationHelper: PromoNotificationHelper
) : ViewModel() {

    private val _isAdminUnlocked = MutableStateFlow(false)
    val isAdminUnlocked: StateFlow<Boolean> = _isAdminUnlocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _isVerifyingPin = MutableStateFlow(false)
    val isVerifyingPin: StateFlow<Boolean> = _isVerifyingPin.asStateFlow()

    private val _adminFeedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val adminFeedback: SharedFlow<String> = _adminFeedback.asSharedFlow()

    private val _analyticsRangeDays = MutableStateFlow(30)
    val analyticsRangeDays: StateFlow<Int> = _analyticsRangeDays.asStateFlow()

    private val _linkPreviewState = MutableStateFlow<LinkPreviewUiState>(LinkPreviewUiState.Idle)
    val linkPreviewState: StateFlow<LinkPreviewUiState> = _linkPreviewState.asStateFlow()
    private var linkPreviewJob: Job? = null

    private val _backgroundRemovalState = MutableStateFlow<BackgroundRemovalUiState>(BackgroundRemovalUiState.Idle)
    val backgroundRemovalState: StateFlow<BackgroundRemovalUiState> = _backgroundRemovalState.asStateFlow()
    private var backgroundRemovalJob: Job? = null

    private val _isSavingOffer = MutableStateFlow(false)
    val isSavingOffer: StateFlow<Boolean> = _isSavingOffer.asStateFlow()

    private val _isSyncingMedia = MutableStateFlow(false)
    val isSyncingMedia: StateFlow<Boolean> = _isSyncingMedia.asStateFlow()

    fun isR2WorkerConfigured(): Boolean = r2MediaRepository.activeWorkerBaseUrl() != null

    fun setAnalyticsRangeDays(days: Int) {
        _analyticsRangeDays.value = days
    }

    fun previewOfferLink(rawUrl: String, forceRefresh: Boolean = false) {
        linkPreviewJob?.cancel()
        val trimmed = rawUrl.trim()
        if (!AffiliateUrlValidator.isSafeHttpsUrl(trimmed)) {
            _linkPreviewState.value = LinkPreviewUiState.Idle
            return
        }
        linkPreviewJob = viewModelScope.launch {
            _linkPreviewState.value = LinkPreviewUiState.Loading
            try {
                val result = linkPhotoExtractor.extract(trimmed, forceRefresh = forceRefresh)
                _linkPreviewState.value = if (
                    result.featuredImageUrl != null ||
                    result.suggestedTitle != null ||
                    result.suggestedPromoPrice != null
                ) {
                    LinkPreviewUiState.Ready(result)
                } else {
                    LinkPreviewUiState.Unavailable(
                        message = "Não foi possível ler a foto automaticamente deste link. Você pode salvar assim mesmo ou usar a opção manual abaixo.",
                        detectedPlatform = result.detectedPlatform
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _linkPreviewState.value = LinkPreviewUiState.Unavailable(
                    message = "A loja bloqueou a leitura automática agora. Tente novamente ou informe uma foto opcional.",
                    detectedPlatform = LinkPhotoExtractor.detectPlatform(trimmed)
                )
            }
        }
    }

    fun clearLinkPreview() {
        linkPreviewJob?.cancel()
        _linkPreviewState.value = LinkPreviewUiState.Idle
    }

    fun processOfferBackgroundRemoval(imageUrl: String, forceReprocess: Boolean = false) {
        val trimmed = imageUrl.trim()
        if (!AffiliateUrlValidator.isSafeHttpsUrl(trimmed)) {
            backgroundRemovalJob?.cancel()
            _backgroundRemovalState.value = BackgroundRemovalUiState.Idle
            return
        }

        // Prevent duplicate work when already processing or already ready for this exact image.
        val current = _backgroundRemovalState.value
        if (!forceReprocess) {
            if (current is BackgroundRemovalUiState.Processing && current.sourceUrl == trimmed) return
            if (current is BackgroundRemovalUiState.Ready &&
                current.sourceUrl == trimmed &&
                current.previewFile.exists()
            ) return
        }

        backgroundRemovalJob?.cancel()
        backgroundRemovalJob = viewModelScope.launch {
            _backgroundRemovalState.value = BackgroundRemovalUiState.Processing(
                sourceUrl = trimmed,
                progress = 0.10f,
                stepLabel = "Iniciando recorte no aparelho…"
            )
            val outcome = localBackgroundRemover.removeBackgroundFromUrl(
                imageUrl = trimmed,
                forceReprocess = forceReprocess,
                onProgress = { progress, label ->
                    _backgroundRemovalState.value = BackgroundRemovalUiState.Processing(
                        sourceUrl = trimmed,
                        progress = progress,
                        stepLabel = label
                    )
                }
            )
            outcome.onSuccess { ready ->
                _backgroundRemovalState.value = ready
            }.onFailure { err ->
                _backgroundRemovalState.value = BackgroundRemovalUiState.Error(
                    sourceUrl = trimmed,
                    message = err.message
                        ?: "Não foi possível remover o fundo desta imagem. Você pode continuar usando a imagem original."
                )
            }
        }
    }

    fun clearBackgroundRemovalState() {
        backgroundRemovalJob?.cancel()
        _backgroundRemovalState.value = BackgroundRemovalUiState.Idle
    }

    private val adminActiveUid: StateFlow<String> = _isAdminUnlocked.map { unlocked ->
        if (unlocked) auth.currentUser?.uid.orEmpty() else ""
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    fun syncAuthState(uid: String?) {
        if (uid.isNullOrBlank()) {
            _isAdminUnlocked.value = false
            _pinError.value = null
            return
        }
        viewModelScope.launch {
            _isAdminUnlocked.value = firestoreRepository.hasActiveAdminSession(uid)
        }
    }

    fun checkExistingAdminSession() {
        syncAuthState(auth.currentUser?.uid)
    }

    fun submitAdminPin(pin: String) {
        viewModelScope.launch {
            _isVerifyingPin.value = true
            _pinError.value = null
            firestoreRepository.unlockAdminWithPin(pin)
                .onSuccess {
                    _isAdminUnlocked.value = true
                    _adminFeedback.tryEmit("Painel Administrativo desbloqueado com sucesso")
                }
                .onFailure { err ->
                    _pinError.value = err.message ?: "PIN incorreto. Verifique o código de 6 dígitos."
                }
            _isVerifyingPin.value = false
        }
    }

    fun clearPinError() {
        _pinError.value = null
    }

    fun lockAdmin() {
        val uid = auth.currentUser?.uid.orEmpty()
        viewModelScope.launch {
            if (uid.isNotBlank()) {
                firestoreRepository.lockAdminSession(uid)
            }
            _isAdminUnlocked.value = false
            _adminFeedback.tryEmit("Sessão administrativa encerrada")
        }
    }

    val allOffers: StateFlow<UiState<List<AffiliateOffer>>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(UiState.Success(emptyList()))
            else firestoreRepository.observeAllOffersAdmin(uid)
                .map<List<AffiliateOffer>, UiState<List<AffiliateOffer>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapOrRethrow(error)
                    Log.w(TAG, "Admin offers error", root)
                    emit(UiState.Error(root.message ?: "Falha ao carregar ofertas"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allUsers: StateFlow<List<UserProfile>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeAllUsersAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allOrders: StateFlow<List<TrackedOrder>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeAllOrdersAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allCampaigns: StateFlow<List<PromoCampaign>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeAllCampaignsAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allCategories: StateFlow<List<OfferCategory>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeAllCategoriesAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mediaAssets: StateFlow<List<MediaAssetRecord>> = adminActiveUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else r2MediaRepository.observeAllMediaAssetsAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val globalAnalytics: StateFlow<AnalyticsDashboardModel> = combine(
        adminActiveUid.flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList<AnalyticsEvent>())
            else firestoreRepository.observeGlobalAnalyticsAdmin(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        },
        _analyticsRangeDays,
        allOrders
    ) { events, rangeDays, orders ->
        MainAppViewModel.buildAnalyticsModel(events, rangeDays = rangeDays, trackedOrdersCount = orders.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AnalyticsDashboardModel())

    val segmentUserCounts: StateFlow<Map<CustomerSegment, Int>> = allUsers
        .map { users ->
            CustomerSegment.userAssignable.associateWith { seg ->
                users.count { it.segment == seg.name }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    fun saveOffer(offer: AffiliateOffer) {
        saveOfferWithCutout(
            offer = offer,
            confirmedCutoutFile = null,
            cutoutSourceUrl = "",
            onCompleted = {}
        )
    }

    /**
     * Saves a new or edited product. Only persists the transparent PNG cutout to cloud
     * and local storage when the admin explicitly confirmed using the cutout image.
     */
    fun saveOfferWithCutout(
        offer: AffiliateOffer,
        confirmedCutoutFile: File?,
        cutoutSourceUrl: String,
        onCompleted: () -> Unit
    ) {
        if (_isSavingOffer.value) return
        viewModelScope.launch {
            _isSavingOffer.value = true
            try {
                var offerToPersist = offer
                if (confirmedCutoutFile != null) {
                    val savedCutout = offerCutoutRepository.saveConfirmedCutout(
                        previewPngFile = confirmedCutoutFile,
                        sourceImageUrl = cutoutSourceUrl
                    )
                    val cutoutUri = savedCutout.getOrElse { err ->
                        _adminFeedback.tryEmit(
                            err.message ?: "Não foi possível salvar a imagem sem fundo. Tente novamente ou use a original."
                        )
                        return@launch
                    }
                    offerToPersist = offer.copy(imageUrl = cutoutUri)
                }

                val resolvedOffer = if (
                    offerToPersist.imageUrl.isBlank() &&
                    AffiliateUrlValidator.isSafeHttpsUrl(offerToPersist.affiliateUrl)
                ) {
                    val extracted = runCatching { linkPhotoExtractor.extract(offerToPersist.affiliateUrl) }.getOrNull()
                    val extractedImage = extracted?.featuredImageUrl
                    if (!extractedImage.isNullOrBlank()) {
                        offerToPersist.copy(imageUrl = extractedImage)
                    } else {
                        offerToPersist
                    }
                } else {
                    offerToPersist
                }

                val isCreating = resolvedOffer.id.isBlank()
                val previousOffer = if (!isCreating) {
                    (allOffers.value as? UiState.Success)?.data?.firstOrNull { it.id == resolvedOffer.id }
                } else {
                    null
                }
                val persistedIdResult: Result<String> = if (isCreating) {
                    firestoreRepository.createOfferAdmin(resolvedOffer)
                } else {
                    firestoreRepository.updateOfferAdmin(resolvedOffer).map { resolvedOffer.id }
                }
                persistedIdResult.onSuccess { persistedId ->
                    // Dual-write previous baseline + new price immediately to local Room so Price History updates right away
                    runCatching {
                        val nowMillis = System.currentTimeMillis()
                        if (previousOffer != null &&
                            previousOffer.promoPrice > 0.0 &&
                            kotlin.math.abs(previousOffer.promoPrice - resolvedOffer.promoPrice) > 0.01
                        ) {
                            val prevOrig = previousOffer.originalPrice.coerceAtLeast(previousOffer.promoPrice)
                            val prevDiscount = if (prevOrig > previousOffer.promoPrice && prevOrig > 0.0) {
                                (((prevOrig - previousOffer.promoPrice) / prevOrig) * 100.0)
                                    .toInt()
                                    .coerceIn(0, 99)
                            } else {
                                previousOffer.discountPercent.toInt().coerceIn(0, 99)
                            }
                            val prevTs = (previousOffer.updatedAt?.toDate()?.time
                                ?: previousOffer.createdAt?.toDate()?.time
                                ?: (nowMillis - 60_000L))
                                .coerceAtMost(nowMillis - 10_000L)
                                .coerceAtLeast(1_000L)
                            offlineCacheRepository.recordPricePoint(
                                offerId = persistedId,
                                promoPrice = previousOffer.promoPrice,
                                originalPrice = prevOrig,
                                discountPercent = prevDiscount,
                                source = "SYNC",
                                recordedAtMillis = prevTs
                            )
                        }
                        val computedDiscount = if (resolvedOffer.originalPrice > resolvedOffer.promoPrice && resolvedOffer.originalPrice > 0.0) {
                            (((resolvedOffer.originalPrice - resolvedOffer.promoPrice) / resolvedOffer.originalPrice) * 100.0)
                                .toInt()
                                .coerceIn(0, 99)
                        } else {
                            resolvedOffer.discountPercent.toInt().coerceIn(0, 99)
                        }
                        offlineCacheRepository.recordPricePoint(
                            offerId = persistedId,
                            promoPrice = resolvedOffer.promoPrice,
                            originalPrice = resolvedOffer.originalPrice.coerceAtLeast(resolvedOffer.promoPrice),
                            discountPercent = computedDiscount,
                            source = if (isCreating) "ADMIN_CREATE" else "ADMIN_UPDATE",
                            recordedAtMillis = nowMillis
                        )
                    }
                    // Immediately notify Vitrine to refresh the catalog after admin save
                    catalogRefreshSignal.notifyCatalogMutated(if (isCreating) "admin_create" else "admin_update")

                    _adminFeedback.tryEmit(
                        when {
                            confirmedCutoutFile != null && isCreating ->
                                "Produto publicado com imagem sem fundo!"
                            confirmedCutoutFile != null ->
                                "Produto atualizado com imagem sem fundo!"
                            isCreating ->
                                "Oferta publicada no catálogo!"
                            else ->
                                "Oferta atualizada!"
                        }
                    )
                    if (resolvedOffer.flashDeal && resolvedOffer.active) {
                        notificationHelper.showNotification(
                            channelId = PromoNotificationHelper.CHANNEL_FLASH_DEALS,
                            notificationId = 4001,
                            title = "Oferta Relâmpago Publicada!",
                            body = "${resolvedOffer.title} (${resolvedOffer.discountPercent}% OFF) • ${resolvedOffer.platformEnum().displayName}"
                        )
                    }
                    onCompleted()
                }.onFailure { err ->
                    _adminFeedback.tryEmit(err.message ?: "Erro ao salvar oferta")
                }
            } finally {
                _isSavingOffer.value = false
            }
        }
    }

    fun importMercadoLivreItem(
        item: LiveMercadoLivreItem,
        affiliateUrl: String,
        category: String,
        targetSegment: CustomerSegment,
        flashDeal: Boolean,
        commissionRate: Double
    ) {
        val now = System.currentTimeMillis()
        val offer = AffiliateOffer(
            title = item.title.take(150),
            description = if (item.freeShipping) "Importado via API Mercado Livre • Frete Grátis" else "Importado ao vivo via API Mercado Livre (MLB)",
            platform = AffiliatePlatform.MERCADO_LIVRE.name,
            category = category,
            originalPrice = item.originalPrice.coerceAtLeast(item.price),
            promoPrice = item.price,
            discountPercent = item.discountPercent.toLong(),
            imageUrl = item.thumbnailUrl,
            affiliateUrl = affiliateUrl.trim().ifBlank { item.permalink },
            couponCode = "",
            stockCount = item.availableQuantity.toLong().coerceAtLeast(1L),
            flashDeal = flashDeal,
            flashEndsAtMillis = if (flashDeal) now + 6 * 3_600_000L else 0L,
            targetSegment = targetSegment.name,
            active = true,
            commissionRate = commissionRate,
            externalId = item.id
        )
        saveOffer(offer)
    }

    fun adjustStock(offerId: String, newStock: Long) {
        viewModelScope.launch {
            firestoreRepository.updateOfferStockAdmin(offerId, newStock)
                .onSuccess {
                    runCatching { offersPagingRepository.updateCachedStock(offerId, newStock) }
                    catalogRefreshSignal.notifyCatalogMutated("admin_stock")
                    _adminFeedback.tryEmit("Estoque atualizado para $newStock un.")
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao ajustar estoque") }
        }
    }

    fun toggleOfferActive(offerId: String, active: Boolean) {
        viewModelScope.launch {
            firestoreRepository.toggleOfferActiveAdmin(offerId, active)
                .onSuccess {
                    runCatching { offersPagingRepository.updateCachedActive(offerId, active) }
                    catalogRefreshSignal.notifyCatalogMutated("admin_toggle_active")
                    _adminFeedback.tryEmit(if (active) "Oferta ativada" else "Oferta pausada")
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao alterar status") }
        }
    }

    fun deleteOffer(offerId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteOfferAdmin(offerId)
                .onSuccess {
                    runCatching { offersPagingRepository.deleteCachedOffer(offerId) }
                    catalogRefreshSignal.notifyCatalogMutated("admin_delete")
                    _adminFeedback.tryEmit("Oferta removida do catálogo")
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao excluir oferta") }
        }
    }

    fun sendCampaign(
        title: String,
        message: String,
        targetSegment: CustomerSegment,
        offerId: String,
        platform: AffiliatePlatform
    ) {
        viewModelScope.launch {
            firestoreRepository.createCampaignAdmin(title, message, targetSegment, offerId, platform)
                .onSuccess {
                    _adminFeedback.tryEmit("Campanha disparada para ${targetSegment.displayName}!")
                    notificationHelper.showNotification(
                        channelId = PromoNotificationHelper.CHANNEL_CAMPAIGNS,
                        notificationId = 4100 + (title.hashCode() and 0xFF),
                        title = title,
                        body = "[${targetSegment.displayName}] $message"
                    )
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao disparar campanha") }
        }
    }

    fun deleteCampaign(campaignId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteCampaignAdmin(campaignId)
                .onSuccess { _adminFeedback.tryEmit("Campanha removida") }
        }
    }

    fun updateUser(userId: String, segment: CustomerSegment, status: AccountStatus) {
        viewModelScope.launch {
            firestoreRepository.updateUserAdmin(userId, segment, status)
                .onSuccess { _adminFeedback.tryEmit("Usuário atualizado com sucesso") }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao atualizar usuário") }
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus, note: String) {
        viewModelScope.launch {
            firestoreRepository.updateOrderStatusAdmin(orderId, status, note)
                .onSuccess { _adminFeedback.tryEmit("Pedido atualizado para ${status.displayName}") }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao atualizar pedido") }
        }
    }

    fun advanceOrderStatus(order: TrackedOrder) {
        val next = when (order.statusEnum()) {
            OrderStatus.PENDING -> OrderStatus.CONFIRMED to "Pedido confirmado pelo painel administrativo."
            OrderStatus.CONFIRMED -> OrderStatus.SHIPPED to "Pedido despachado e em transporte."
            OrderStatus.SHIPPED -> OrderStatus.DELIVERED to "Pedido entregue ao cliente."
            OrderStatus.DELIVERED, OrderStatus.CANCELLED -> return
        }
        updateOrderStatus(order.id, next.first, next.second)
    }

    fun duplicateOffer(offer: AffiliateOffer) {
        val suffix = " (Cópia)"
        val copyTitle = (offer.title.take(160 - suffix.length) + suffix).trim()
        val cloned = offer.copy(
            id = "",
            title = copyTitle,
            active = true,
            clickCount = 0L,
            conversionCount = 0L,
            createdBy = "",
            createdAt = null,
            updatedAt = null
        )
        saveOffer(cloned)
    }

    fun toggleOfferFlash(offer: AffiliateOffer) {
        viewModelScope.launch {
            val nextFlash = !offer.flashDeal
            val nextEnds = if (nextFlash) System.currentTimeMillis() + 6L * 3_600_000L else 0L
            firestoreRepository.toggleOfferFlashAdmin(offer.id, nextFlash, nextEnds)
                .onSuccess {
                    _adminFeedback.tryEmit(
                        if (nextFlash) "Oferta marcada como Relâmpago (6h)" else "Modo Relâmpago desativado"
                    )
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao alterar modo Relâmpago") }
        }
    }

    fun pauseOutOfStockOffers(offers: List<AffiliateOffer>) {
        val targets = offers.filter { it.active && it.stockCount <= 0L }
        if (targets.isEmpty()) {
            _adminFeedback.tryEmit("Nenhuma oferta ativa sem estoque encontrada.")
            return
        }
        viewModelScope.launch {
            var paused = 0
            targets.forEach { item ->
                val res = firestoreRepository.toggleOfferActiveAdmin(item.id, false)
                if (res.isSuccess) {
                    paused++
                    runCatching { offersPagingRepository.updateCachedActive(item.id, false) }
                }
            }
            _adminFeedback.tryEmit("$paused oferta(s) esgotada(s) pausada(s).")
        }
    }

    fun saveCategory(category: OfferCategory) {
        viewModelScope.launch {
            val isNew = category.id.isBlank() || category.id.startsWith("default_")
            val result = if (isNew) {
                firestoreRepository.createCategoryAdmin(
                    name = category.name,
                    iconKey = category.iconKey,
                    active = category.active,
                    displayOrder = category.displayOrder
                ).map { Unit }
            } else {
                firestoreRepository.updateCategoryAdmin(
                    categoryId = category.id,
                    name = category.name,
                    iconKey = category.iconKey,
                    active = category.active,
                    displayOrder = category.displayOrder
                )
            }
            result.onSuccess {
                _adminFeedback.tryEmit(
                    if (isNew) "Categoria '${category.name.trim()}' criada e sincronizada!"
                    else "Categoria '${category.name.trim()}' atualizada!"
                )
            }.onFailure { err ->
                _adminFeedback.tryEmit(err.message ?: "Erro ao salvar categoria")
            }
        }
    }

    fun toggleCategoryActive(categoryId: String, active: Boolean) {
        viewModelScope.launch {
            firestoreRepository.toggleCategoryActiveAdmin(categoryId, active)
                .onSuccess {
                    _adminFeedback.tryEmit(if (active) "Categoria ativada" else "Categoria ocultada da vitrine")
                }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao atualizar categoria") }
        }
    }

    fun reorderCategory(category: OfferCategory, delta: Long) {
        val nextOrder = (category.displayOrder + delta).coerceIn(0L, 1000L)
        if (nextOrder == category.displayOrder) return
        viewModelScope.launch {
            firestoreRepository.updateCategoryOrderAdmin(category.id, nextOrder)
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao reordenar categoria") }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            firestoreRepository.deleteCategoryAdmin(categoryId)
                .onSuccess { _adminFeedback.tryEmit("Categoria removida da nuvem") }
                .onFailure { _adminFeedback.tryEmit(it.message ?: "Erro ao excluir categoria") }
        }
    }

    fun uploadAdminAttachment(uri: Uri) {
        if (_isSyncingMedia.value) return
        viewModelScope.launch {
            _isSyncingMedia.value = true
            try {
                r2MediaRepository.uploadContentUri(uri = uri, folder = MediaFolder.ADMIN_ATTACHMENTS)
                    .onSuccess { asset ->
                        _adminFeedback.tryEmit(
                            if (asset.isSyncedToR2()) "Anexo enviado para o bucket privado appoffer-media (R2)!"
                            else "Anexo salvo no cache local e aguardando sincronia com o Worker R2."
                        )
                    }
                    .onFailure { err ->
                        _adminFeedback.tryEmit(err.message ?: "Erro ao enviar anexo administrativo.")
                    }
            } finally {
                _isSyncingMedia.value = false
            }
        }
    }

    fun syncPendingMediaUploads() {
        if (_isSyncingMedia.value) return
        viewModelScope.launch {
            _isSyncingMedia.value = true
            try {
                r2MediaRepository.syncPendingUploads()
                    .onSuccess { count ->
                        _adminFeedback.tryEmit(
                            if (count > 0) "$count arquivo(s) sincronizado(s) com Cloudflare R2!"
                            else "Todos os arquivos locais já estão sincronizados."
                        )
                    }
                    .onFailure { err ->
                        _adminFeedback.tryEmit(err.message ?: "Não foi possível sincronizar pendentes com o R2.")
                    }
            } finally {
                _isSyncingMedia.value = false
            }
        }
    }

    fun deleteMediaAsset(asset: MediaAssetRecord) {
        viewModelScope.launch {
            r2MediaRepository.deleteMediaAsset(asset)
                .onSuccess { _adminFeedback.tryEmit("Arquivo removido do registro e do cache.") }
                .onFailure { err -> _adminFeedback.tryEmit(err.message ?: "Erro ao remover arquivo.") }
        }
    }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    companion object {
        private const val TAG = "AdminVM"
    }
}
