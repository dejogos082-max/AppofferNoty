package com.example.viewmodel

import android.net.Uri
import android.util.Log
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.AnalyticsEvent
import com.example.data.model.CartItem
import com.example.data.model.CustomerSegment
import com.example.data.model.FavoriteOffer
import com.example.data.model.HistoryEntry
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.MercadoLivreCategory
import com.example.data.model.ProductAlert
import com.example.data.model.PromoCampaign
import com.example.data.model.TrackedOrder
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.LumeOfertasApp
import com.example.core.database.SearchHistoryEntity
import com.example.core.designsystem.PerformanceTracker
import com.example.core.model.AlertEvaluationResult
import com.example.core.model.AppCheckStatusInfo
import com.example.core.model.ConversionFunnelData
import com.example.core.model.OfferMarketContext
import com.example.core.model.PriceHistoryPoint
import com.example.core.model.PriceHistoryStats
import com.example.core.model.ProductMarketSnapshot
import com.example.core.model.RemoteConfigDiagnostics
import com.example.core.model.RemoteFeatureFlags
import com.example.core.model.SearchSuggestion
import com.example.data.local.ThemePreferencesRepository
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.DefaultOfferCategories
import com.example.data.model.OfferCategory
import com.example.data.model.mergeOfferCategories
import com.example.data.paging.OffersPagingRepository
import com.example.data.remote.RemoteConfigRepository
import com.example.data.cache.FrontMkProductImagePreloader
import com.example.data.repository.CloudflareR2MediaRepository
import com.example.data.repository.FrontMkCatalogRefreshSignal
import com.example.data.repository.LumeFirestoreRepository
import com.example.data.repository.MarketIntelligenceRepository
import com.example.data.repository.MediaFolder
import com.example.data.repository.MercadoLivreRepository
import com.example.data.repository.MkMemoryRepository
import com.example.data.repository.OfflineCacheRepository
import com.example.data.repository.OfflineCacheStats
import com.example.domain.intelligence.MkBudgetTier
import com.example.domain.intelligence.MkChatMessage
import com.example.domain.intelligence.MkConversationalIntentType
import com.example.domain.intelligence.MkDefaultQuickFilterChips
import com.example.domain.intelligence.MkGeminiTransportMode
import com.example.domain.intelligence.MkGuidedFilterState
import com.example.domain.intelligence.MkIntelligenceEngine
import com.example.domain.intelligence.MkIntelligenceIntentParser
import com.example.domain.intelligence.MkIntelligenceUiState
import com.example.domain.intelligence.MkIntentPriority
import com.example.domain.intelligence.MkKnowledgePackTier
import com.example.domain.intelligence.MkLocalModelManager
import com.example.domain.intelligence.MkLocalToolOrchestrator
import com.example.domain.intelligence.MkReasoningDisplayMode
import com.example.domain.intelligence.MkSourceMode
import com.example.domain.mcp.McpCatalogSnapshot
import com.example.domain.mcp.McpEndpointTestResult
import com.example.domain.mcp.McpLocalMirrorStatus
import com.example.domain.mcp.MkOpenMcpServer
import com.example.domain.intelligence.MkThinkingStep
import com.example.domain.usecases.AnalyzePriceHistoryUseCase
import com.example.domain.usecases.BuildSearchSuggestionsUseCase
import com.example.domain.usecases.EvaluateTargetPriceAlertsUseCase
import com.example.domain.usecases.MergePriceHistoryWithPrecedenceUseCase
import com.example.domain.usecases.ParseOfferDeepLinkUseCase
import com.example.domain.usecases.RankPersonalizedFeedUseCase
import com.example.nativeengine.MetricsNativeBridge
import com.example.nativeengine.NativeAnalyticsSummary
import com.example.nativeengine.NativeInteractionEventType
import com.example.worker.DealsSyncWorker
import com.example.worker.PromoNotificationHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class OfferSortOption(val label: String) {
    HOTTEST("Destaque Editorial"),
    HIGHEST_DISCOUNT("Maior Desconto"),
    LOWEST_PRICE("Menor Preço"),
    MOST_CLICKED("Mais Clicadas")
}

data class SearchFilterState(
    val query: String = "",
    val selectedPlatform: AffiliatePlatform? = null,
    val selectedCategory: String? = null,
    val minPrice: Float = 0f,
    val maxPrice: Float = 10000f,
    val minDiscount: Int = 0,
    val flashOnly: Boolean = false,
    val sortOption: OfferSortOption = OfferSortOption.HOTTEST
)

data class DailySeriesPoint(
    val dayLabel: String,
    val clicks: Int,
    val conversions: Int,
    val movingAverage: Double
)

data class PlatformMetricBreakdown(
    val platform: AffiliatePlatform,
    val clicks: Int,
    val conversions: Int,
    val commission: Double
)

data class CategoryMetricBreakdown(
    val category: String,
    val clicks: Int,
    val conversions: Int
)

data class AnalyticsDashboardModel(
    val rangeDays: Int = 30,
    val totalClicks: Int = 0,
    val totalConversions: Int = 0,
    val nativeSummary: NativeAnalyticsSummary = NativeAnalyticsSummary(0.0, 0.0, 0.0, 0.0, 0.0, MetricsNativeBridge.isNativeCxxActive),
    val dailySeries: List<DailySeriesPoint> = emptyList(),
    val platformBreakdown: List<PlatformMetricBreakdown> = emptyList(),
    val categoryBreakdown: List<CategoryMetricBreakdown> = emptyList(),
    val funnel: ConversionFunnelData = ConversionFunnelData()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class MainAppViewModel @Inject constructor(
    private val firestoreRepository: LumeFirestoreRepository,
    private val mercadoLivreRepository: MercadoLivreRepository,
    private val marketIntelligenceRepository: MarketIntelligenceRepository,
    private val offersPagingRepository: OffersPagingRepository,
    private val offlineCacheRepository: OfflineCacheRepository,
    private val mkMemoryRepository: MkMemoryRepository,
    private val mkLocalModelManager: MkLocalModelManager,
    private val mkLocalToolOrchestrator: MkLocalToolOrchestrator,
    private val mkOpenMcpServer: MkOpenMcpServer,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val parseOfferDeepLink: ParseOfferDeepLinkUseCase,
    private val buildSearchSuggestions: BuildSearchSuggestionsUseCase,
    private val analyzePriceHistory: AnalyzePriceHistoryUseCase,
    private val mergePriceHistoryWithPrecedence: MergePriceHistoryWithPrecedenceUseCase,
    private val rankPersonalizedFeed: RankPersonalizedFeedUseCase,
    private val evaluateTargetPriceAlerts: EvaluateTargetPriceAlertsUseCase,
    private val r2MediaRepository: CloudflareR2MediaRepository,
    private val productImagePreloader: FrontMkProductImagePreloader,
    private val catalogRefreshSignal: FrontMkCatalogRefreshSignal,
    private val auth: FirebaseAuth,
    private val workManager: WorkManager,
    private val notificationHelper: PromoNotificationHelper
) : ViewModel() {

    private val activeUid = MutableStateFlow(auth.currentUser?.uid.orEmpty())

    private val _isUploadingProfilePhoto = MutableStateFlow(false)
    val isUploadingProfilePhoto: StateFlow<Boolean> = _isUploadingProfilePhoto.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _selectedHomePlatform = MutableStateFlow<AffiliatePlatform?>(null)
    val selectedHomePlatform: StateFlow<AffiliatePlatform?> = _selectedHomePlatform.asStateFlow()

    private val _searchFilters = MutableStateFlow(SearchFilterState())
    val searchFilters: StateFlow<SearchFilterState> = _searchFilters.asStateFlow()

    private val _analyticsRangeDays = MutableStateFlow(30)
    val analyticsRangeDays: StateFlow<Int> = _analyticsRangeDays.asStateFlow()

    // Live Mercado Livre Public API state
    private val _mlCategories = MutableStateFlow<List<MercadoLivreCategory>>(emptyList())
    val mlCategories: StateFlow<List<MercadoLivreCategory>> = _mlCategories.asStateFlow()

    private val _mlLiveState = MutableStateFlow<UiState<List<LiveMercadoLivreItem>>>(UiState.Success(emptyList()))
    val mlLiveState: StateFlow<UiState<List<LiveMercadoLivreItem>>> = _mlLiveState.asStateFlow()

    // MK Inteligence local AI state (backed by C++17 JNI ring buffer & scorer)
    private val _mkIntelligenceState = MutableStateFlow(createInitialMkState())
    val mkIntelligenceState: StateFlow<MkIntelligenceUiState> = _mkIntelligenceState.asStateFlow()

    // Remote Config, App Check, Open MCP, and Room Offline Cache states
    val remoteFlags: StateFlow<RemoteFeatureFlags> = remoteConfigRepository.flags
    val remoteConfigDiagnostics: StateFlow<RemoteConfigDiagnostics> = remoteConfigRepository.diagnostics
    val appCheckStatus: StateFlow<AppCheckStatusInfo> = LumeOfertasApp.appCheckStatus
    val isOfflineCacheMode: StateFlow<Boolean> = offersPagingRepository.isOfflineMode

    val mcpMirrorStatus: StateFlow<McpLocalMirrorStatus> = mkOpenMcpServer.mirrorStatus
    private val _mcpTestResult = MutableStateFlow<McpEndpointTestResult?>(null)
    val mcpTestResult: StateFlow<McpEndpointTestResult?> = _mcpTestResult.asStateFlow()
    private val _isTestingMcp = MutableStateFlow(false)
    val isTestingMcp: StateFlow<Boolean> = _isTestingMcp.asStateFlow()
    private var latestAppPreferences: com.example.data.local.AppPreferences = com.example.data.local.AppPreferences()

    val cachedOffersCount: StateFlow<Int> = offersPagingRepository.cachedOfferCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val offlineCacheStats: StateFlow<OfflineCacheStats> = offlineCacheRepository.observeStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), OfflineCacheStats())

    val lastCacheSyncMillis: StateFlow<Long?> = offersPagingRepository.lastSyncedAtMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // Controlled Vitrine Refresh Engine (1st entry + silent 60s foreground tick + manual pull-to-refresh + admin edits)
    private val _offersState = MutableStateFlow<UiState<List<AffiliateOffer>>>(UiState.Loading)
    val offersState: StateFlow<UiState<List<AffiliateOffer>>> = _offersState.asStateFlow()

    private val _vitrineLastUpdatedMillis = MutableStateFlow(0L)
    val vitrineLastUpdatedMillis: StateFlow<Long> = _vitrineLastUpdatedMillis.asStateFlow()

    private val _isVitrineRefreshing = MutableStateFlow(false)
    val isVitrineRefreshing: StateFlow<Boolean> = _isVitrineRefreshing.asStateFlow()

    private val _isVitrineForegroundActive = MutableStateFlow(true)
    private val vitrineRefreshMutex = kotlinx.coroutines.sync.Mutex()

    // Deep link target offer state
    private val _deepLinkOffer = MutableStateFlow<AffiliateOffer?>(null)
    val deepLinkOffer: StateFlow<AffiliateOffer?> = _deepLinkOffer.asStateFlow()

    // Currently inspected offer for Price History Comparator (auto-synced with latest catalog price)
    private val _inspectedOffer = MutableStateFlow<AffiliateOffer?>(null)
    private val _inspectedProductMarket = MutableStateFlow<Pair<String, ProductMarketSnapshot?>?>(null)

    // Paging 3 + RemoteMediator streams backed by Room SQLite
    val vitrinePagedOffers: Flow<PagingData<AffiliateOffer>> = combine(
        _selectedHomePlatform,
        remoteFlags.map { it.pagingPageSize }.distinctUntilChanged()
    ) { platform, pageSize ->
        platform?.name to pageSize
    }.flatMapLatest { (platformName, pageSize) ->
        offersPagingRepository.vitrinePagedOffers(platform = platformName, pageSize = pageSize)
    }.cachedIn(viewModelScope)

    val searchPagedOffers: Flow<PagingData<AffiliateOffer>> = combine(
        _searchFilters.debounce(150L),
        remoteFlags.map { it.pagingPageSize }.distinctUntilChanged()
    ) { filters, pageSize ->
        filters to pageSize
    }.flatMapLatest { (filters, pageSize) ->
        offersPagingRepository.searchPagedOffers(
            query = filters.query,
            platform = filters.selectedPlatform?.name,
            category = filters.selectedCategory,
            minPrice = filters.minPrice.toDouble(),
            maxPrice = filters.maxPrice.toDouble(),
            minDiscount = filters.minDiscount,
            flashOnly = filters.flashOnly,
            sortMode = filters.sortOption.name,
            pageSize = pageSize
        )
    }.cachedIn(viewModelScope)

    private var seenCampaignIds = mutableSetOf<String>()
    private var seenOrderStatusMap = mutableMapOf<String, String>()
    private var initializedRealtimeNotifications = false

    init {
        viewModelScope.launch {
            remoteConfigRepository.fetchAndActivate()
        }
        viewModelScope.launch {
            marketIntelligenceRepository.preloadMarketIndicators()
        }
        // Real-time collective + personal unlimited memory & expandable knowledge pack observers
        viewModelScope.launch {
            mkMemoryRepository.observeCollectiveMemories().collect { globalList ->
                _mkIntelligenceState.update { state ->
                    state.copy(
                        globalMemories = globalList,
                        totalMemoryCount = maxOf(state.totalMemoryCount, globalList.size + state.personalMemories.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            activeUid.flatMapLatest { uid ->
                mkMemoryRepository.observePersonalMemories(uid)
            }.collect { personalList ->
                _mkIntelligenceState.update { state ->
                    state.copy(
                        personalMemories = personalList,
                        totalMemoryCount = maxOf(state.totalMemoryCount, state.globalMemories.size + personalList.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            mkMemoryRepository.observeTotalLocalMemoryCount().collect { localCount ->
                _mkIntelligenceState.update { state ->
                    state.copy(
                        totalMemoryCount = maxOf(localCount, state.globalMemories.size + state.personalMemories.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            mkMemoryRepository.knowledgePackStatus.collect { packStatus ->
                _mkIntelligenceState.update { it.copy(knowledgePackStatus = packStatus) }
            }
        }
        viewModelScope.launch {
            mkLocalModelManager.status.collect { modelStatus ->
                val distilledCount = runCatching { mkMemoryRepository.getDistilledKnowledgeCount() }.getOrDefault(0)
                _mkIntelligenceState.update {
                    it.copy(
                        localModelStatus = modelStatus.copy(
                            distilledKnowledgeCount = maxOf(modelStatus.distilledKnowledgeCount, distilledCount)
                        ),
                        isDeviceOffline = mkLocalModelManager.isDeviceCurrentlyOffline()
                    )
                }
            }
        }
        // Keep latest preferences & optional local MCP mirror synced
        viewModelScope.launch {
            themePreferencesRepository.preferencesFlow.collect { prefs ->
                latestAppPreferences = prefs
                if (prefs.localMcpMirrorEnabled) {
                    mkOpenMcpServer.startLocalMirror()
                } else {
                    mkOpenMcpServer.stopLocalMirror()
                }
            }
        }
        // Controlled Vitrine Refresh lifecycle:
        // 1) Instant cold-frame render from local SQLite Room cache
        // 2) Single cloud fetch on first entry
        // 3) Silent 60-second foreground polling (zero real-time listener churn during scroll)
        // 4) Immediate refresh on admin catalog mutations
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                runCatching { offersPagingRepository.cachedActiveOffers.first() }.getOrDefault(emptyList())
            }
            if (cached.isNotEmpty() && _offersState.value !is UiState.Success) {
                _offersState.value = UiState.Success(cached)
                productImagePreloader.prefetchAllOffers(cached)
            }
            refreshVitrineOffers(manual = false, reason = "initial_entry")
        }
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(VITRINE_REFRESH_INTERVAL_MS)
                if (_isVitrineForegroundActive.value) {
                    refreshVitrineOffers(manual = false, reason = "periodic_60s")
                }
            }
        }
        viewModelScope.launch {
            catalogRefreshSignal.events.collect { reason ->
                refreshVitrineOffers(manual = false, reason = reason)
            }
        }
        loadMercadoLivreCategories()
        searchMercadoLivreLive("ofertas tecnologia", null)
    }

    fun setVitrineForegroundActive(active: Boolean) {
        val wasInactive = !_isVitrineForegroundActive.value
        _isVitrineForegroundActive.value = active
        if (active && wasInactive) {
            val elapsed = System.currentTimeMillis() - _vitrineLastUpdatedMillis.value
            if (elapsed >= VITRINE_REFRESH_INTERVAL_MS) {
                refreshVitrineOffers(manual = false, reason = "foreground_resume")
            }
        }
    }

    fun refreshVitrineOffers(manual: Boolean = false, reason: String = "manual") {
        viewModelScope.launch {
            if (!vitrineRefreshMutex.tryLock()) return@launch
            try {
                if (manual) {
                    _isVitrineRefreshing.value = true
                }
                val uid = activeUid.value.ifBlank { null }
                val fetchResult = withContext(Dispatchers.IO) {
                    firestoreRepository.fetchActiveOffersOnce(uid)
                }
                fetchResult.onSuccess { freshOffers ->
                    val currentList = (_offersState.value as? UiState.Success)?.data
                    if (currentList != freshOffers) {
                        _offersState.value = UiState.Success(freshOffers)
                    } else if (_offersState.value !is UiState.Success) {
                        _offersState.value = UiState.Success(freshOffers)
                    }
                    _vitrineLastUpdatedMillis.value = System.currentTimeMillis()

                    // Off-main-thread Room incremental cache mirror + automatic price-change logging + disk image preloading
                    withContext(Dispatchers.IO) {
                        runCatching { offersPagingRepository.mirrorActiveOffersToCache(freshOffers) }
                        runCatching { offlineCacheRepository.syncDetectedPriceChanges(freshOffers) }
                    }
                    productImagePreloader.prefetchAllOffers(freshOffers)
                }.onFailure { error ->
                    val root = unwrapOrRethrow(error)
                    Log.w(TAG, "Controlled Vitrine refresh ($reason) failed; falling back to Room cache", root)
                    if (_offersState.value !is UiState.Success) {
                        val cached = withContext(Dispatchers.IO) {
                            runCatching { offersPagingRepository.cachedActiveOffers.first() }.getOrDefault(emptyList())
                        }
                        if (cached.isNotEmpty()) {
                            _offersState.value = UiState.Success(cached)
                            productImagePreloader.prefetchAllOffers(cached)
                        } else {
                            _offersState.value = UiState.Error(root.message ?: "Falha ao carregar ofertas")
                        }
                    } else if (manual) {
                        _snackbarMessages.tryEmit("Sem conexão agora • exibindo catálogo salvo")
                    }
                }
            } finally {
                if (manual) {
                    _isVitrineRefreshing.value = false
                }
                vitrineRefreshMutex.unlock()
            }
        }
    }

    fun syncAuthUser(uid: String?) {
        val normalized = uid.orEmpty()
        if (activeUid.value != normalized) {
            seenCampaignIds.clear()
            seenOrderStatusMap.clear()
            initializedRealtimeNotifications = false
            activeUid.value = normalized
        }
        val currentUser = auth.currentUser
        if (normalized.isNotBlank() && currentUser != null && currentUser.uid == normalized) {
            viewModelScope.launch {
                firestoreRepository.ensureUserProfile(currentUser)
            }
        }
    }

    val userProfile: StateFlow<UserProfile?> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(null)
            else firestoreRepository.observeUserProfile(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // offersState is now managed by the controlled refresh engine (initial entry + 60s + manual pull-to-refresh)

    val availableCategories: StateFlow<List<OfferCategory>> = activeUid
        .flatMapLatest { uid ->
            firestoreRepository.observeActiveCategories(uid.ifBlank { null })
                .map { cloud -> mergeOfferCategories(cloud) }
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(DefaultCategorySpecs)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DefaultCategorySpecs)

    fun refreshRemoteConfig() {
        viewModelScope.launch {
            remoteConfigRepository.fetchAndActivate()
                .onSuccess { flags ->
                    _snackbarMessages.tryEmit("Remote Config sincronizado • Paging ${flags.pagingPageSize}/pág")
                }
                .onFailure {
                    _snackbarMessages.tryEmit("Remote Config em modo offline — padrões locais ativos")
                }
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            runCatching { offersPagingRepository.clearLocalCache() }
                .onSuccess { _snackbarMessages.tryEmit("Cache offline SQLite limpo com sucesso") }
                .onFailure { _snackbarMessages.tryEmit("Não foi possível limpar o cache local") }
        }
    }

    val offlineCachedFavorites: StateFlow<List<FavoriteOffer>> = offlineCacheRepository
        .observeOfflineFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val favorites: StateFlow<List<FavoriteOffer>> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) offlineCacheRepository.observeOfflineFavorites()
            else firestoreRepository.observeFavorites(uid)
                .onEach { liveFavs ->
                    runCatching { offlineCacheRepository.mirrorFavorites(liveFavs) }
                }
                .catch { error ->
                    unwrapOrRethrow(error)
                    val cached = runCatching { offlineCacheRepository.observeOfflineFavorites().first() }.getOrDefault(emptyList())
                    emit(cached)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val favoriteIds: StateFlow<Set<String>> = favorites
        .map { list -> list.map { it.offerId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    // Smart Search History (Room) & Real-Time Suggestions
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = offlineCacheRepository
        .observeRecentSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val searchSuggestions: StateFlow<List<SearchSuggestion>> = combine(
        _searchFilters.map { it.query }.distinctUntilChanged(),
        searchHistory,
        offersState,
        marketIntelligenceRepository.marketIndicators,
        availableCategories
    ) { query, recentEntities, catalogState, indicators, dynamicCategories ->
        val catalogItems = (catalogState as? UiState.Success)?.data.orEmpty().map { offer ->
            BuildSearchSuggestionsUseCase.CatalogSuggestionInput(
                id = offer.id,
                title = offer.title,
                category = offer.category,
                platformLabel = offer.platformEnum().displayName,
                discountPercent = offer.discountPercent.toInt()
            )
        }
        val mergedCategories = (dynamicCategories.map { it.name } + DefaultOfferCategories + indicators.entities.categories)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        buildSearchSuggestions.build(
            query = query,
            recentQueries = recentEntities.map { it.displayQuery },
            categories = mergedCategories,
            catalogItems = catalogItems
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Personalized Feed: user interest categories (DataStore + Firestore)
    val selectedInterestCategories: StateFlow<Set<String>> = combine(
        userProfile,
        themePreferencesRepository.preferencesFlow.map { it.guestInterestCategories }.distinctUntilChanged()
    ) { profile, guestSet ->
        val cloudSet = profile?.interestCategories?.filter { it.isNotBlank() }?.toSet().orEmpty()
        if (cloudSet.isNotEmpty()) cloudSet else guestSet
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    // Keeps the inspected offer continuously synchronized with the latest catalog price/fields
    private val activeInspectedOffer: StateFlow<AffiliateOffer?> = combine(
        _inspectedOffer,
        offersState
    ) { inspected, catalogState ->
        if (inspected == null) return@combine null
        val liveMatch = (catalogState as? UiState.Success)?.data?.firstOrNull { it.id == inspected.id }
        liveMatch ?: inspected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // Real-Time & Offline Price History Comparator stream for the currently inspected offer.
    // Official app & affiliate-link prices ALWAYS prevail over silent background data.
    val inspectedPriceHistory: StateFlow<List<PriceHistoryPoint>> = activeInspectedOffer
        .flatMapLatest { offer ->
            val id = offer?.id.orEmpty()
            if (id.isBlank()) return@flatMapLatest flowOf(emptyList())
            combine(
                firestoreRepository.observePriceHistory(id)
                    .onEach { snaps ->
                        if (snaps.isNotEmpty()) {
                            withContext(Dispatchers.IO) {
                                runCatching { offlineCacheRepository.mirrorPriceSnapshots(id, snaps) }
                            }
                        }
                    },
                offlineCacheRepository.observeCachedPriceHistory(id),
                _inspectedProductMarket
            ) { remoteSnaps, localPoints, bgEntry ->
                val remotePoints = remoteSnaps.map { snap ->
                    PriceHistoryPoint(
                        id = snap.id,
                        offerId = snap.offerId,
                        promoPrice = snap.promoPrice,
                        originalPrice = snap.originalPrice,
                        discountPercent = snap.discountPercent.toInt(),
                        source = snap.source,
                        recordedAtMillis = snap.recordedAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
                val externalPoints = if (bgEntry?.first == id) {
                    bgEntry.second?.dailyHistoryPoints.orEmpty()
                } else {
                    emptyList()
                }
                mergePriceHistoryWithPrecedence.mergeHistory(
                    offerId = id,
                    officialPromoPrice = offer?.promoPrice ?: 0.0,
                    officialOriginalPrice = offer?.originalPrice ?: 0.0,
                    officialDiscountPercent = offer?.discountPercent?.toInt() ?: 0,
                    officialUpdatedAtMillis = offer?.updatedAt?.toDate()?.time ?: 0L,
                    firestorePoints = remotePoints,
                    roomPoints = localPoints,
                    externalPoints = externalPoints
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inspectedPriceStats: StateFlow<PriceHistoryStats> = combine(
        activeInspectedOffer,
        inspectedPriceHistory
    ) { offer, points ->
        val currentPrice = offer?.promoPrice ?: 0.0
        analyzePriceHistory.analyze(
            history = points,
            currentPromoPrice = currentPrice,
            calculator = { prices, cur -> MetricsNativeBridge.computePriceStats(prices, cur) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PriceHistoryStats())

    val inspectedMarketContext: StateFlow<OfferMarketContext?> = combine(
        activeInspectedOffer,
        _inspectedProductMarket,
        marketIntelligenceRepository.marketIndicators
    ) { offer, bgEntry, indicators ->
        if (offer == null) return@combine null
        val snapshot = if (bgEntry?.first == offer.id) bgEntry.second else null
        mergePriceHistoryWithPrecedence.resolveOfferContext(
            offerTitle = offer.title,
            offerCategory = offer.category,
            officialPromoPrice = offer.promoPrice,
            productSnapshot = snapshot,
            indicators = indicators
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val cartItems: StateFlow<List<CartItem>> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeCart(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cartItemIds: StateFlow<Set<String>> = cartItems
        .map { list -> list.map { it.offerId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val cartTotalCount: StateFlow<Int> = cartItems
        .map { list -> list.sumOf { it.quantity.toInt() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val productAlerts: StateFlow<List<ProductAlert>> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeProductAlerts(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val alertOfferIds: StateFlow<Set<String>> = productAlerts
        .map { list -> list.map { it.offerId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private data class UserInterestSignals(
        val interestCategories: Set<String> = emptySet(),
        val favoriteCategories: Set<String> = emptySet(),
        val cartCategories: Set<String> = emptySet(),
        val alertCategories: Set<String> = emptySet(),
        val recentSearchQueries: List<String> = emptyList(),
        val preferredPlatforms: Set<String> = emptySet()
    ) {
        val hasSignals: Boolean
            get() = interestCategories.isNotEmpty() ||
                favoriteCategories.isNotEmpty() ||
                cartCategories.isNotEmpty() ||
                alertCategories.isNotEmpty() ||
                recentSearchQueries.isNotEmpty()
    }

    private val userInterestSignals: StateFlow<UserInterestSignals> = combine(
        selectedInterestCategories,
        favorites,
        cartItems,
        productAlerts,
        searchHistory
    ) { interests, favs, cart, alerts, recent ->
        val preferredPlatforms = buildSet {
            favs.forEach { if (it.platform.isNotBlank()) add(it.platform) }
            cart.forEach { if (it.platform.isNotBlank()) add(it.platform) }
            alerts.forEach { if (it.platform.isNotBlank()) add(it.platform) }
        }
        UserInterestSignals(
            interestCategories = interests,
            favoriteCategories = favs.map { it.category }.filter { it.isNotBlank() }.toSet(),
            cartCategories = cart.map { it.category }.filter { it.isNotBlank() }.toSet(),
            alertCategories = alerts.map { it.category }.filter { it.isNotBlank() }.toSet(),
            recentSearchQueries = recent.map { it.displayQuery }.filter { it.isNotBlank() }.take(8),
            preferredPlatforms = preferredPlatforms
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserInterestSignals())

    val hasActiveInterestSignals: StateFlow<Boolean> = userInterestSignals
        .map { it.hasSignals }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    // Full Vitrine product list organized by multi-signal user interest + C++17 NDK scoring
    val interestOrderedVitrineOffers: StateFlow<List<AffiliateOffer>> = combine(
        offersState,
        _selectedHomePlatform,
        userInterestSignals,
        marketIntelligenceRepository.marketIndicators
    ) { state, selectedPlatform, signals, indicators ->
        val rawOffers = (state as? UiState.Success)?.data.orEmpty()
        val offers = if (selectedPlatform == null) {
            rawOffers
        } else {
            rawOffers.filter { it.platform == selectedPlatform.name }
        }
        if (offers.isEmpty()) return@combine emptyList()

        val boostByOfferId = offers.associate { offer ->
            offer.id to mergePriceHistoryWithPrecedence.computeMarketDropAffinityBoost(offer.category, indicators)
        }
        val ranked = rankPersonalizedFeed.rank(
            offers = offers.map {
                RankPersonalizedFeedUseCase.OfferRankInput(
                    id = it.id,
                    category = it.category,
                    discountPercent = it.discountPercent.toInt(),
                    stockCount = it.stockCount.toInt(),
                    clickCount = it.clickCount,
                    isFlashDeal = it.flashDeal,
                    title = it.title,
                    description = it.description,
                    platform = it.platform
                )
            },
            interestCategories = signals.interestCategories,
            favoriteCategories = signals.favoriteCategories,
            cartCategories = signals.cartCategories,
            alertCategories = signals.alertCategories,
            recentSearchQueries = signals.recentSearchQueries,
            preferredPlatforms = signals.preferredPlatforms,
            marketBoostByOfferId = boostByOfferId,
            diversifyByCategory = true,
            scorer = { discount, stock, clicks, isFlash, affinity ->
                MetricsNativeBridge.computePersonalizedScore(
                    discountPercent = discount,
                    stockCount = stock,
                    clickCount = clicks,
                    isFlashDeal = isFlash,
                    categoryAffinity = affinity
                )
            }
        )
        val byId = offers.associateBy { it.id }
        ranked.mapNotNull { byId[it.offerId] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Curated "Para Você" top carousel synchronized with the same interest ranking & platform filter
    val personalizedOffers: StateFlow<List<AffiliateOffer>> = interestOrderedVitrineOffers
        .map { it.take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historyEntries: StateFlow<List<HistoryEntry>> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeHistory(uid)
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userOrders: StateFlow<List<TrackedOrder>> = activeUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) flowOf(emptyList())
            else firestoreRepository.observeUserOrders(uid)
                .map { orders ->
                    handleOrderStatusNotifications(orders)
                    orders
                }
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeCampaigns: StateFlow<List<PromoCampaign>> = activeUid
        .flatMapLatest { uid ->
            firestoreRepository.observeActiveCampaigns(uid.ifBlank { null })
                .map { campaigns ->
                    if (uid.isNotBlank()) {
                        handleNewCampaignNotifications(campaigns)
                    }
                    campaigns
                }
                .catch { error ->
                    unwrapOrRethrow(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        // Keep Open MCP Server snapshot synced AFTER offersState, availableCategories & activeCampaigns are initialized
        viewModelScope.launch {
            combine(
                offersState,
                availableCategories,
                activeCampaigns,
                _mkIntelligenceState.map { it.globalMemories }.distinctUntilChanged()
            ) { offersUi, cats, camps, memories ->
                McpCatalogSnapshot(
                    offers = (offersUi as? UiState.Success)?.data.orEmpty(),
                    categories = cats,
                    campaigns = camps,
                    globalMemories = memories
                )
            }.collect { snapshot ->
                mkOpenMcpServer.updateCatalogSnapshot(snapshot)
            }
        }
    }

    val filteredCatalogOffers: StateFlow<List<AffiliateOffer>> = combine(
        offersState,
        _searchFilters.debounce(120L)
    ) { state, filters ->
        val items = (state as? UiState.Success)?.data.orEmpty()
        val q = filters.query.trim().lowercase()
        val filtered = items.filter { offer ->
            val matchesQuery = q.isBlank() ||
                offer.title.lowercase().contains(q) ||
                offer.description.lowercase().contains(q) ||
                offer.category.lowercase().contains(q) ||
                offer.couponCode.lowercase().contains(q)
            val matchesPlatform = filters.selectedPlatform == null || offer.platform == filters.selectedPlatform.name
            val matchesCategory = filters.selectedCategory.isNullOrBlank() ||
                offer.category.equals(filters.selectedCategory, ignoreCase = true)
            val matchesPrice = offer.promoPrice >= filters.minPrice && offer.promoPrice <= filters.maxPrice
            val matchesDiscount = offer.discountPercent >= filters.minDiscount
            val matchesFlash = !filters.flashOnly || offer.flashDeal
            matchesQuery && matchesPlatform && matchesCategory && matchesPrice && matchesDiscount && matchesFlash
        }
        when (filters.sortOption) {
            OfferSortOption.HOTTEST -> filtered.sortedByDescending {
                MetricsNativeBridge.computeDealScore(
                    it.discountPercent.toInt(),
                    it.stockCount.toInt(),
                    it.clickCount,
                    it.flashDeal
                )
            }
            OfferSortOption.HIGHEST_DISCOUNT -> filtered.sortedByDescending { it.discountPercent }
            OfferSortOption.LOWEST_PRICE -> filtered.sortedBy { it.promoPrice }
            OfferSortOption.MOST_CLICKED -> filtered.sortedByDescending { it.clickCount }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val analyticsDashboard: StateFlow<UiState<AnalyticsDashboardModel>> = combine(
        activeUid.flatMapLatest { uid ->
            if (uid.isBlank()) flowOf<UiState<List<AnalyticsEvent>>>(UiState.Loading)
            else firestoreRepository.observeUserAnalytics(uid).toUiState("Falha ao carregar estatísticas")
        },
        _analyticsRangeDays,
        userOrders
    ) { eventsState, rangeDays, orders ->
        when (eventsState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(eventsState.message)
            is UiState.Success -> UiState.Success(buildAnalyticsModel(eventsState.data, rangeDays, orders.size))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    fun selectHomePlatform(platform: AffiliatePlatform?) {
        _selectedHomePlatform.value = platform
    }

    fun updateSearchFilters(transform: (SearchFilterState) -> SearchFilterState) {
        val start = android.os.SystemClock.elapsedRealtime()
        _searchFilters.update(transform)
        PerformanceTracker.recordSearchDuration(android.os.SystemClock.elapsedRealtime() - start)
    }

    fun resetSearchFilters() {
        _searchFilters.value = SearchFilterState()
    }

    fun recordSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val parsedCat = MkIntelligenceIntentParser.parse(
            rawQuery = trimmed,
            availableCategoryNames = availableCategories.value.map { it.name }
        ).detectedCategory.orEmpty()
        recordNativeEvent(
            type = NativeInteractionEventType.SEARCH_QUERY,
            category = parsedCat
        )
        viewModelScope.launch {
            runCatching {
                offlineCacheRepository.recordSearch(trimmed, filteredCatalogOffers.value.size)
            }
        }
    }

    fun deleteSearchHistory(query: String) {
        viewModelScope.launch {
            runCatching { offlineCacheRepository.deleteSearch(query) }
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            runCatching { offlineCacheRepository.clearSearchHistory() }
            _snackbarMessages.tryEmit("Histórico de buscas limpo")
        }
    }

    fun toggleInterestCategory(category: String) {
        val clean = category.trim()
        if (clean.isBlank()) return
        val current = selectedInterestCategories.value.toMutableSet()
        if (!current.add(clean)) {
            current.remove(clean)
        }
        viewModelScope.launch {
            themePreferencesRepository.setGuestInterestCategories(current)
            val uid = auth.currentUser?.uid.orEmpty()
            if (uid.isNotBlank()) {
                firestoreRepository.updateInterestCategories(uid, current.toList())
            }
        }
    }

    fun clearInterestCategories() {
        if (selectedInterestCategories.value.isEmpty()) return
        viewModelScope.launch {
            themePreferencesRepository.setGuestInterestCategories(emptySet())
            val uid = auth.currentUser?.uid.orEmpty()
            if (uid.isNotBlank()) {
                firestoreRepository.updateInterestCategories(uid, emptyList())
            }
        }
    }

    fun setInspectedOffer(offer: AffiliateOffer?) {
        val previousId = _inspectedOffer.value?.id
        _inspectedOffer.value = offer
        if (offer == null) {
            _inspectedProductMarket.value = null
            return
        }
        if (offer.id != previousId) {
            recordNativeEvent(
                type = NativeInteractionEventType.OFFER_VIEW,
                category = offer.category,
                platformOrdinal = offer.platformEnum().ordinal,
                price = offer.promoPrice,
                discountPercent = offer.discountPercent.toInt()
            )
        }
        if (offer.id.isNotBlank() && offer.promoPrice > 0.0) {
            viewModelScope.launch {
                runCatching {
                    offlineCacheRepository.recordLocalBaselinePriceIfMissing(
                        offerId = offer.id,
                        promoPrice = offer.promoPrice,
                        originalPrice = offer.originalPrice,
                        discountPercent = offer.discountPercent.toInt()
                    )
                }
            }
        }
        // Silently fetch 90-day history & store comparison in background without blocking UI
        val requestedId = offer.id
        viewModelScope.launch {
            val snapshot = marketIntelligenceRepository.getOrFetchProductSnapshot(offer)
            if (_inspectedOffer.value?.id == requestedId) {
                _inspectedProductMarket.value = requestedId to snapshot
            }
        }
    }

    fun handleDeepLinkUri(rawUri: String?) {
        val parsed = parseOfferDeepLink.parse(rawUri) ?: return
        val offerId = parsed.offerId
        viewModelScope.launch {
            // 1. Check already loaded live offers
            val fromLive = (offersState.value as? UiState.Success)?.data
                ?.firstOrNull { it.id == offerId || it.externalId == offerId }
            if (fromLive != null) {
                _deepLinkOffer.value = fromLive
                setInspectedOffer(fromLive)
                return@launch
            }
            // 2. Check Room offline cache
            val fromRoom = runCatching { offersPagingRepository.cachedActiveOffers.first() }
                .getOrDefault(emptyList())
                .firstOrNull { it.id == offerId || it.externalId == offerId }
            if (fromRoom != null) {
                _deepLinkOffer.value = fromRoom
                setInspectedOffer(fromRoom)
                return@launch
            }
            // 3. Fetch directly from Firestore
            val fromCloud = firestoreRepository.fetchOfferByIdOnce(offerId)
            if (fromCloud != null) {
                _deepLinkOffer.value = fromCloud
                setInspectedOffer(fromCloud)
            } else {
                _snackbarMessages.tryEmit("Oferta do link não encontrada ou encerrada.")
            }
        }
    }

    fun consumeDeepLinkOffer() {
        _deepLinkOffer.value = null
    }

    fun evaluateAlert(alert: ProductAlert, liveOffer: AffiliateOffer?): AlertEvaluationResult {
        val currentPrice = liveOffer?.promoPrice ?: alert.watchedPrice
        return evaluateTargetPriceAlerts.evaluate(
            EvaluateTargetPriceAlertsUseCase.AlertCheckInput(
                offerId = alert.offerId,
                watchedPrice = alert.watchedPrice,
                targetPrice = alert.effectiveTargetPrice(),
                currentPrice = currentPrice,
                notifyPriceDrop = alert.notifyPriceDrop,
                notifyFlashDeal = alert.notifyFlashDeal,
                notifyLowStock = alert.notifyLowStock,
                isFlashDeal = liveOffer?.flashDeal ?: false,
                stockCount = liveOffer?.stockCount?.toInt() ?: 10
            )
        )
    }

    fun onSaveTargetPriceAlert(
        offer: AffiliateOffer,
        targetPrice: Double,
        notifyPriceDrop: Boolean,
        notifyFlashDeal: Boolean,
        notifyLowStock: Boolean
    ) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.upsertProductAlert(
                userId = uid,
                offer = offer,
                targetPrice = targetPrice,
                notifyPriceDrop = notifyPriceDrop,
                notifyFlashDeal = notifyFlashDeal,
                notifyLowStock = notifyLowStock
            ).onSuccess {
                recordNativeEvent(
                    type = NativeInteractionEventType.PRICE_ALERT_SET,
                    category = offer.category,
                    platformOrdinal = offer.platformEnum().ordinal,
                    price = targetPrice,
                    discountPercent = offer.discountPercent.toInt()
                )
                _snackbarMessages.tryEmit(
                    "Alerta configurado! Avisaremos ao atingir ${com.example.util.Formatters.formatBrl(targetPrice)}."
                )
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao salvar alerta de preço-alvo")
            }
        }
    }

    fun onRemoveProductAlert(offerId: String) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.deleteProductAlert(uid, offerId).onSuccess {
                _snackbarMessages.tryEmit("Alerta de preço removido")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao remover alerta")
            }
        }
    }

    fun setAnalyticsRangeDays(days: Int) {
        _analyticsRangeDays.value = days
    }

    fun loadMercadoLivreCategories() {
        viewModelScope.launch {
            mercadoLivreRepository.fetchCategories().onSuccess { categories ->
                _mlCategories.value = categories.take(14)
            }
        }
    }

    fun searchMercadoLivreLive(query: String, categoryId: String? = null) {
        viewModelScope.launch {
            _mlLiveState.value = UiState.Loading
            mercadoLivreRepository.searchOffers(query = query, categoryId = categoryId)
                .onSuccess { items ->
                    _mlLiveState.value = UiState.Success(items)
                }
                .onFailure { err ->
                    _mlLiveState.value = UiState.Error(err.message ?: "Erro ao consultar API do Mercado Livre.")
                }
        }
    }

    fun onTrackAffiliateClick(offer: AffiliateOffer, isStoredCatalogOffer: Boolean = true) {
        recordNativeEvent(
            type = NativeInteractionEventType.AFFILIATE_CLICK,
            category = offer.category,
            platformOrdinal = offer.platformEnum().ordinal,
            price = offer.promoPrice,
            discountPercent = offer.discountPercent.toInt()
        )
        if (auth.currentUser == null) return
        viewModelScope.launch {
            firestoreRepository.trackAffiliateClick(
                offer = offer,
                currentProfile = userProfile.value,
                isStoredCatalogOffer = isStoredCatalogOffer
            ).onSuccess {
                _snackbarMessages.tryEmit("Clique afiliado rastreado • ${offer.platformEnum().displayName}")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Não foi possível registrar o clique.")
            }
        }
    }

    fun onRegisterOrder(offer: AffiliateOffer, isStoredCatalogOffer: Boolean = true) {
        if (auth.currentUser == null) return
        recordNativeEvent(
            type = NativeInteractionEventType.ORDER_CONVERSION,
            category = offer.category,
            platformOrdinal = offer.platformEnum().ordinal,
            price = offer.promoPrice,
            discountPercent = offer.discountPercent.toInt()
        )
        viewModelScope.launch {
            firestoreRepository.registerOrderConversion(
                offer = offer,
                currentProfile = userProfile.value,
                isStoredCatalogOffer = isStoredCatalogOffer
            ).onSuccess {
                _snackbarMessages.tryEmit("Pedido registrado! Você receberá alertas de status em tempo real.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao registrar pedido.")
            }
        }
    }

    fun onToggleFavorite(offer: AffiliateOffer) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        val key = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val isFav = favoriteIds.value.contains(key)
        if (!isFav) {
            recordNativeEvent(
                type = NativeInteractionEventType.FAVORITE_ADD,
                category = offer.category,
                platformOrdinal = offer.platformEnum().ordinal,
                price = offer.promoPrice,
                discountPercent = offer.discountPercent.toInt()
            )
        }
        viewModelScope.launch {
            firestoreRepository.toggleFavorite(uid, offer, isFav).onSuccess {
                _snackbarMessages.tryEmit(if (isFav) "Removido dos favoritos" else "Promoção salva nos seus favoritos")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao atualizar favorito")
            }
        }
    }

    fun onAddToCart(offer: AffiliateOffer) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        recordNativeEvent(
            type = NativeInteractionEventType.CART_ADD,
            category = offer.category,
            platformOrdinal = offer.platformEnum().ordinal,
            price = offer.promoPrice,
            discountPercent = offer.discountPercent.toInt()
        )
        val key = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val existing = cartItems.value.firstOrNull { it.offerId == key }
        viewModelScope.launch {
            firestoreRepository.addOrIncrementCartItem(uid, offer, existing).onSuccess {
                val msg = if (existing != null) "Quantidade atualizada no carrinho (${existing.quantity + 1})"
                else "Produto adicionado ao carrinho"
                _snackbarMessages.tryEmit(msg)
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao adicionar ao carrinho")
            }
        }
    }

    fun onUpdateCartQuantity(offerId: String, newQuantity: Long) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.updateCartQuantity(uid, offerId, newQuantity).onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao atualizar quantidade")
            }
        }
    }

    fun onRemoveCartItem(offerId: String) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.removeCartItem(uid, offerId).onSuccess {
                _snackbarMessages.tryEmit("Item removido do carrinho")
            }
        }
    }

    fun onCheckoutCart() {
        val uid = auth.currentUser?.uid.orEmpty()
        val items = cartItems.value
        if (uid.isBlank() || items.isEmpty()) return
        viewModelScope.launch {
            var created = 0
            items.forEach { item ->
                val offer = AffiliateOffer(
                    id = item.offerId,
                    title = if (item.quantity > 1) "${item.title} (${item.quantity}x)" else item.title,
                    platform = item.platform,
                    category = item.category,
                    originalPrice = item.originalPrice * item.quantity,
                    promoPrice = item.promoPrice * item.quantity,
                    discountPercent = item.discountPercent,
                    imageUrl = item.imageUrl,
                    affiliateUrl = item.affiliateUrl
                )
                val res = firestoreRepository.registerOrderConversion(
                    offer = offer,
                    currentProfile = userProfile.value,
                    isStoredCatalogOffer = false
                )
                if (res.isSuccess) {
                    created++
                    firestoreRepository.removeCartItem(uid, item.offerId)
                }
            }
            if (created > 0) {
                _snackbarMessages.tryEmit("$created pedido(s) do carrinho registrado(s) com rastreamento ativo!")
            }
        }
    }

    fun onToggleProductAlert(offer: AffiliateOffer) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return
        val key = offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        val watching = alertOfferIds.value.contains(key)
        viewModelScope.launch {
            firestoreRepository.toggleProductAlert(uid, offer, watching).onSuccess {
                _snackbarMessages.tryEmit(
                    if (watching) "Alerta de preço desativado"
                    else "Alerta ativado! Avisaremos se o preço cair ou entrar em relâmpago."
                )
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Erro ao configurar alerta")
            }
        }
    }

    fun onDeleteHistory(entryId: String) {
        val uid = activeUid.value
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.deleteHistoryEntry(uid, entryId)
        }
    }

    fun onCancelOrder(orderId: String) {
        viewModelScope.launch {
            firestoreRepository.cancelPendingOrder(orderId).onSuccess {
                _snackbarMessages.tryEmit("Pedido cancelado.")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Não foi possível cancelar este pedido.")
            }
        }
    }

    fun onUpdateAlertPreferences(flash: Boolean, orders: Boolean, promos: Boolean) {
        val uid = activeUid.value
        if (uid.isBlank()) return
        viewModelScope.launch {
            firestoreRepository.updateAlertPreferences(uid, flash, orders, promos).onSuccess {
                _snackbarMessages.tryEmit("Preferências de notificação atualizadas")
            }
        }
    }

    fun triggerImmediateAlertSync() {
        DealsSyncWorker.enqueueImmediateCheck(workManager)
        _snackbarMessages.tryEmit("Verificação de ofertas relâmpago e pedidos agendada via WorkManager")
    }

    // --- Open MCP & Settings Actions ---

    fun emitSnackbarMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun toggleLocalMcpMirror(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesRepository.setLocalMcpMirrorEnabled(enabled)
            if (enabled) {
                mkOpenMcpServer.startLocalMirror()
                _snackbarMessages.tryEmit("Espelho MCP local iniciado na porta 8787.")
            } else {
                mkOpenMcpServer.stopLocalMirror()
                _snackbarMessages.tryEmit("Espelho MCP local desativado.")
            }
        }
    }

    fun testMcpEndpoint(endpointUrl: String) {
        if (_isTestingMcp.value) return
        viewModelScope.launch {
            _isTestingMcp.value = true
            val res = mkOpenMcpServer.testMcpEndpointLive(endpointUrl)
            _mcpTestResult.value = res
            _isTestingMcp.value = false
            _snackbarMessages.tryEmit(res.message)
        }
    }

    override fun onCleared() {
        mkOpenMcpServer.stopLocalMirror()
        super.onCleared()
    }

    // --- MK Intelligence Deep Thinking (Firebase AI Logic + Gemini) & Unlimited Memory Actions ---

    private var activeMkGenerationJob: kotlinx.coroutines.Job? = null

    fun selectMkSourceMode(mode: MkSourceMode) {
        _mkIntelligenceState.update { it.copy(sourceMode = mode) }
    }

    fun selectMkReasoningDisplayMode(mode: MkReasoningDisplayMode) {
        _mkIntelligenceState.update { it.copy(reasoningDisplayMode = mode) }
    }

    fun selectMkGeminiTransportMode(mode: MkGeminiTransportMode) {
        _mkIntelligenceState.update { it.copy(geminiTransportMode = mode) }
    }

    fun cancelMkActiveGeneration() {
        mkLocalModelManager.cancelActiveGeneration()
        activeMkGenerationJob?.cancel()
        activeMkGenerationJob = null
        _mkIntelligenceState.update { state ->
            val updatedMessages = state.messages.map { msg ->
                if (msg.isStreaming) {
                    msg.copy(
                        text = if (msg.text.isBlank()) "Geração interrompida pelo usuário." else "${msg.text} [geração interrompida]",
                        isStreaming = false
                    )
                } else {
                    msg
                }
            }
            state.copy(
                messages = updatedMessages,
                isAnalyzing = false,
                isStreamingResponse = false,
                currentThinkingLabel = "",
                activeThinkingSteps = emptyList(),
                activeExecutedTools = emptyList()
            )
        }
    }

    fun submitMkMessageFeedback(messageId: String, isPositive: Boolean) {
        val currentMessages = _mkIntelligenceState.value.messages
        val targetIndex = currentMessages.indexOfFirst { it.id == messageId }
        if (targetIndex < 0) return
        val targetMsg = currentMessages[targetIndex]
        val previousUserPrompt = currentMessages.take(targetIndex).lastOrNull { it.isUser }?.text.orEmpty()
        val relatedCategory = targetMsg.recommendations.firstOrNull()?.offer?.category.orEmpty()

        mkMemoryRepository.recordResponseFeedback(
            userPrompt = previousUserPrompt,
            assistantResponse = targetMsg.text,
            isPositive = isPositive,
            relatedCategory = relatedCategory
        )

        val feedbackCode = if (isPositive) 1 else -1
        _mkIntelligenceState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == messageId) msg.copy(userFeedback = feedbackCode) else msg
                }
            )
        }
        _snackbarMessages.tryEmit(
            if (isPositive) {
                "Feedback registrado! A MK reforçou esse conhecimento na memória."
            } else {
                "Feedback registrado! Envie no chat como prefere para a MK corrigir na memória."
            }
        )
    }

    fun toggleMkQuickFilterChip(chipId: String) {
        if (_mkIntelligenceState.value.isAnalyzing) return
        val current = _mkIntelligenceState.value.activeQuickChipIds
        val updated = if (chipId in current) current - chipId else current + chipId
        _mkIntelligenceState.update { it.copy(activeQuickChipIds = updated) }
        if (updated.isNotEmpty()) {
            val naturalQuery = MkDefaultQuickFilterChips.buildNaturalQuery(updated)
            if (naturalQuery.isNotBlank()) {
                submitMkQuery(naturalQuery)
            }
        }
    }

    fun clearMkQuickFilterChips() {
        _mkIntelligenceState.update { it.copy(activeQuickChipIds = emptySet()) }
    }

    fun teachMkPreference(instruction: String) {
        viewModelScope.launch {
            mkMemoryRepository.teachOrCorrectWithContradictionCheck(
                rawInstruction = instruction,
                isExplicitCorrection = false
            )
                .onSuccess { (_, conflictNote) ->
                    _snackbarMessages.tryEmit(
                        conflictNote ?: "Conhecimento salvo na memória da MK Intelligence."
                    )
                }
                .onFailure { err ->
                    _snackbarMessages.tryEmit(err.message ?: "Não foi possível salvar a preferência.")
                }
        }
    }

    fun deleteMkPersonalMemory(memoryId: String) {
        viewModelScope.launch {
            mkMemoryRepository.deletePersonalMemory(memoryId)
            _snackbarMessages.tryEmit("Memória removida.")
        }
    }

    fun selectMkKnowledgePackTier(tier: MkKnowledgePackTier) {
        mkMemoryRepository.buildKnowledgePack(tier)
    }

    fun clearMkKnowledgePack() {
        mkMemoryRepository.clearKnowledgePack()
        _snackbarMessages.tryEmit("Espaço de conhecimento liberado.")
    }

    fun updateMkGuidedFilter(transform: (MkGuidedFilterState) -> MkGuidedFilterState) {
        _mkIntelligenceState.update { it.copy(guidedState = transform(it.guidedState)) }
    }

    fun runMkGuidedAssistant() {
        val guided = _mkIntelligenceState.value.guidedState
        val queryParts = buildList {
            when (guided.selectedPriority) {
                MkIntentPriority.BEST_VALUE -> add("Quero o melhor custo-benefício")
                MkIntentPriority.HIGHEST_DISCOUNT -> add("Quero a maior promoção com maior desconto")
                MkIntentPriority.LOWEST_PRICE -> add("Quero o produto mais barato")
                MkIntentPriority.PREMIUM_TOP -> add("Quero o modelo mais top premium")
                MkIntentPriority.FLASH_URGENT -> add("Quero ofertas relâmpago")
            }
            if (!guided.selectedCategory.isNullOrBlank()) {
                add("em ${guided.selectedCategory}")
            }
            when (guided.selectedBudget) {
                MkBudgetTier.ANY -> Unit
                MkBudgetTier.ABOVE_5000 -> add("acima de R$ 5.000")
                else -> add(guided.selectedBudget.label.lowercase())
            }
        }
        submitMkQuery(queryParts.joinToString(" "))
    }

    fun resetMkConversation() {
        cancelMkActiveGeneration()
        mkLocalModelManager.resetConversationSession()
        _mkIntelligenceState.update { current ->
            createInitialMkState().copy(
                sourceMode = current.sourceMode,
                reasoningDisplayMode = current.reasoningDisplayMode,
                telemetry = MetricsNativeBridge.getTelemetrySnapshot(),
                topLearnedCategoryName = MetricsNativeBridge.resolveCategoryName(
                    MetricsNativeBridge.getTelemetrySnapshot().topCategoryHash
                ),
                globalMemories = current.globalMemories,
                personalMemories = current.personalMemories,
                totalMemoryCount = current.totalMemoryCount,
                knowledgePackStatus = current.knowledgePackStatus,
                localModelStatus = current.localModelStatus,
                isDeviceOffline = mkLocalModelManager.isDeviceCurrentlyOffline()
            )
        }
    }

    fun onMkRecommendationClicked(offer: AffiliateOffer, isLiveMl: Boolean) {
        recordNativeEvent(
            type = NativeInteractionEventType.AI_RECOMMENDATION_CLICK,
            category = offer.category,
            platformOrdinal = offer.platformEnum().ordinal,
            price = offer.promoPrice,
            discountPercent = offer.discountPercent.toInt()
        )
        mkMemoryRepository.recordLearningFromOfferInteraction(offer)
        if (!isLiveMl) {
            onTrackAffiliateClick(offer, isStoredCatalogOffer = true)
        } else {
            onTrackAffiliateClick(offer, isStoredCatalogOffer = false)
        }
    }

    fun submitMkQuery(rawQuery: String) {
        val clean = rawQuery.trim()
        if (clean.isBlank()) return

        activeMkGenerationJob?.cancel()

        val now = System.currentTimeMillis()
        val userMessage = MkChatMessage(
            id = "u_${now}_${clean.hashCode()}",
            isUser = true,
            text = clean,
            timestampMillis = now
        )
        val streamingAiId = "ai_${now + 1}_${clean.hashCode()}"
        val placeholderAiMessage = MkChatMessage(
            id = streamingAiId,
            isUser = false,
            text = "",
            timestampMillis = now + 1,
            isStreaming = true,
            modelBackendLabel = _mkIntelligenceState.value.localModelStatus.activeBackend
        )

        val currentSourceMode = _mkIntelligenceState.value.sourceMode
        val effectiveSourceMode = if (clean.lowercase().contains("mercado livre") && currentSourceMode == MkSourceMode.CATALOG_MAX_DISCOUNT) {
            MkSourceMode.CATALOG_PLUS_ML
        } else {
            currentSourceMode
        }

        val previousHistory = _mkIntelligenceState.value.messages
        val preCategories = availableCategories.value.map { it.name }
        val predictedIntent = MkLocalToolOrchestrator.classifyIntentStatic(
            rawQuery = clean,
            hasRecentRecommendations = previousHistory.any { !it.isUser && it.recommendations.isNotEmpty() },
            availableCategoryNames = preCategories
        )
        val shouldFetchOffers = predictedIntent in setOf(
            MkConversationalIntentType.PRODUCT_SEARCH_OR_GENERAL,
            MkConversationalIntentType.GIFT_DISCOVERY,
            MkConversationalIntentType.COMPARE_PRODUCTS,
            MkConversationalIntentType.HIGHER_BUDGET_WHAT_IF,
            MkConversationalIntentType.PRICE_OR_HISTORY_ANALYSIS
        )

        _mkIntelligenceState.update { state ->
            state.copy(
                sourceMode = effectiveSourceMode,
                messages = state.messages + userMessage + placeholderAiMessage,
                isAnalyzing = true,
                isStreamingResponse = true,
                currentThinkingLabel = if (shouldFetchOffers) {
                    "Analisando seu pedido e buscando ofertas…"
                } else {
                    "Pensando na resposta…"
                },
                activeThinkingSteps = emptyList(),
                activeExecutedTools = emptyList(),
                isDeviceOffline = mkLocalModelManager.isDeviceCurrentlyOffline()
            )
        }

        activeMkGenerationJob = viewModelScope.launch {
            val categoryNames = availableCategories.value.map { it.name }
            val preParsed = MkIntelligenceIntentParser.parse(
                rawQuery = clean,
                availableCategoryNames = categoryNames,
                previousIntent = _mkIntelligenceState.value.lastParsedIntent
            )

            recordNativeEvent(
                type = NativeInteractionEventType.AI_QUERY,
                category = preParsed.detectedCategory.orEmpty(),
                platformOrdinal = preParsed.detectedPlatform?.ordinal ?: -1,
                price = preParsed.maxBudget
            )

            val catalogOffers = if (shouldFetchOffers) {
                (offersState.value as? UiState.Success)?.data
                    ?.takeIf { it.isNotEmpty() }
                    ?: runCatching { offersPagingRepository.cachedActiveOffers.first() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val isOfflineNow = mkLocalModelManager.isDeviceCurrentlyOffline()
            val liveMlItems: List<LiveMercadoLivreItem> =
                if (shouldFetchOffers && !isOfflineNow && (effectiveSourceMode == MkSourceMode.ALL_SOURCES || effectiveSourceMode == MkSourceMode.CATALOG_PLUS_ML)) {
                    val mlQuery = MkIntelligenceEngine.buildMercadoLivreSearchTerm(preParsed)
                    mercadoLivreRepository.searchOffers(query = mlQuery, categoryId = null)
                        .getOrElse {
                            (_mlLiveState.value as? UiState.Success)?.data.orEmpty()
                        }
                } else {
                    emptyList()
                }

            val favAsOffers = favorites.value.map { fav ->
                AffiliateOffer(
                    id = fav.offerId,
                    title = fav.title,
                    platform = fav.platform,
                    category = fav.category,
                    promoPrice = fav.promoPrice,
                    originalPrice = fav.originalPrice,
                    discountPercent = fav.discountPercent,
                    imageUrl = fav.imageUrl,
                    affiliateUrl = fav.affiliateUrl
                )
            }

            val currentState = _mkIntelligenceState.value
            val outcome = mkLocalToolOrchestrator.orchestrateTurn(
                rawQuery = clean,
                catalogOffers = catalogOffers,
                liveMercadoLivreItems = liveMlItems,
                sourceMode = effectiveSourceMode,
                favoriteOffers = favAsOffers,
                interestCategories = selectedInterestCategories.value,
                availableCategories = availableCategories.value,
                userProfile = userProfile.value,
                previousMessages = previousHistory,
                previousIntent = currentState.lastParsedIntent,
                globalMemories = currentState.globalMemories,
                personalMemories = currentState.personalMemories,
                geminiTransportMode = currentState.geminiTransportMode,
                onThinkingUpdate = { label, steps, tools ->
                    _mkIntelligenceState.update { s ->
                        s.copy(
                            currentThinkingLabel = label,
                            activeThinkingSteps = steps,
                            activeExecutedTools = tools
                        )
                    }
                },
                onPartialTokenStream = { partialText ->
                    _mkIntelligenceState.update { s ->
                        s.copy(
                            messages = s.messages.map { msg ->
                                if (msg.id == streamingAiId) {
                                    msg.copy(
                                        text = partialText,
                                        isStreaming = true,
                                        executedTools = s.activeExecutedTools,
                                        thinkingSteps = s.activeThinkingSteps
                                    )
                                } else {
                                    msg
                                }
                            }
                        )
                    }
                }
            )

            // Continuously learn from verified offer recommendations (local Room + optional Firebase sync)
            if (outcome.recommendations.isNotEmpty()) {
                mkMemoryRepository.recordLearningFromSearch(
                    intent = outcome.parsedIntent,
                    topOffer = outcome.recommendations.firstOrNull()?.offer
                )
            }

            val snapshot = MetricsNativeBridge.getTelemetrySnapshot()
            val finalAiMessage = MkChatMessage(
                id = streamingAiId,
                isUser = false,
                text = outcome.finalResponseText,
                intentSummary = outcome.intentSummaryLine,
                recommendations = outcome.recommendations,
                followUpPrompts = outcome.followUpPrompts,
                thinkingSteps = outcome.thinkingSteps,
                executedTools = outcome.executedTools,
                thinkingDurationMillis = outcome.thinkingDurationMillis,
                memoryHighlightsCount = outcome.memoryHighlightsCount,
                usedLiveMercadoLivre = outcome.usedLiveMercadoLivre,
                computeTimeMicros = outcome.computeTimeMicros,
                usedNativeCxx = outcome.usedNativeCxx,
                isStreaming = false,
                modelBackendLabel = outcome.modelBackendLabel,
                tokensPerSecond = outcome.tokensPerSecond,
                contradictionResolvedNote = outcome.contradictionResolvedNote
            )

            _mkIntelligenceState.update { state ->
                state.copy(
                    messages = state.messages.map { msg ->
                        if (msg.id == streamingAiId) finalAiMessage else msg
                    },
                    isAnalyzing = false,
                    isStreamingResponse = false,
                    currentThinkingLabel = "",
                    activeThinkingSteps = emptyList(),
                    activeExecutedTools = emptyList(),
                    telemetry = snapshot,
                    topLearnedCategoryName = MetricsNativeBridge.resolveCategoryName(snapshot.topCategoryHash),
                    lastParsedIntent = outcome.parsedIntent,
                    isDeviceOffline = mkLocalModelManager.isDeviceCurrentlyOffline()
                )
            }
        }
    }

    private fun recordNativeEvent(
        type: NativeInteractionEventType,
        category: String = "",
        platformOrdinal: Int = -1,
        price: Double = 0.0,
        discountPercent: Int = 0
    ) {
        MetricsNativeBridge.recordInteractionEvent(
            eventType = type,
            category = category,
            platformOrdinal = platformOrdinal,
            price = price,
            discountPercent = discountPercent
        )
        val snap = MetricsNativeBridge.getTelemetrySnapshot()
        _mkIntelligenceState.update {
            it.copy(
                telemetry = snap,
                topLearnedCategoryName = MetricsNativeBridge.resolveCategoryName(snap.topCategoryHash)
            )
        }
    }

    private fun createInitialMkState(): MkIntelligenceUiState {
        val snap = MetricsNativeBridge.getTelemetrySnapshot()
        val backendLabel = mkLocalModelManager.status.value.activeBackend
        return MkIntelligenceUiState(
            messages = listOf(
                MkChatMessage(
                    id = "mk_welcome",
                    isUser = false,
                    text = buildString {
                        appendLine("Olá! Sou a **MK Intelligence**, conectada ao **Firebase AI Logic (Gemini)** aqui no FrontMK Offers.")
                        appendLine("• Escolha automática: eu seleciono sozinha as melhores fontes, categorias, busca na web e ofertas do catálogo conforme o que você pedir.")
                        appendLine("• Conversa livre & compras: pode bater papo, perguntar a hora/notícias ou pedir promoções reais.")
                        append("Sobre o que você quer conversar ou pesquisar agora?")
                    },
                    intentSummary = null,
                    followUpPrompts = listOf(
                        "Olá, tudo bem?",
                        "Quero o melhor notebook em promoção",
                        "Celular custo-benefício até R$ 2.000",
                        "O que tem de melhor no catálogo hoje?"
                    ),
                    usedNativeCxx = MetricsNativeBridge.isNativeCxxActive,
                    modelBackendLabel = backendLabel
                )
            ),
            telemetry = snap,
            topLearnedCategoryName = MetricsNativeBridge.resolveCategoryName(snap.topCategoryHash)
        )
    }

    private fun handleNewCampaignNotifications(campaigns: List<PromoCampaign>) {
        if (!initializedRealtimeNotifications) {
            seenCampaignIds.addAll(campaigns.map { it.id })
            initializedRealtimeNotifications = true
            return
        }
        val profile = userProfile.value ?: return
        if (!profile.promoAlertsEnabled) return
        if (!latestAppPreferences.shouldDispatchNotification(isUrgent = false)) return
        val userSegment = profile.segmentEnum()

        campaigns.forEach { campaign ->
            if (campaign.id.isNotBlank() && seenCampaignIds.add(campaign.id)) {
                val matches = campaign.targetSegment == CustomerSegment.ALL.name ||
                    campaign.targetSegment == userSegment.name
                if (matches) {
                    notificationHelper.showNotification(
                        channelId = PromoNotificationHelper.CHANNEL_CAMPAIGNS,
                        notificationId = 3100 + (campaign.id.hashCode() and 0xFF),
                        title = campaign.title,
                        body = campaign.message
                    )
                }
            }
        }
    }

    private fun handleOrderStatusNotifications(orders: List<TrackedOrder>) {
        val profile = userProfile.value
        val alertsEnabled = profile?.orderAlertsEnabled != false
        val allowNow = latestAppPreferences.shouldDispatchNotification(isUrgent = false)
        orders.forEach { order ->
            val previous = seenOrderStatusMap[order.id]
            seenOrderStatusMap[order.id] = order.status
            if (previous != null && previous != order.status && alertsEnabled && allowNow) {
                notificationHelper.showNotification(
                    channelId = PromoNotificationHelper.CHANNEL_ORDERS,
                    notificationId = 3200 + (order.id.hashCode() and 0xFF),
                    title = "Pedido atualizado: ${order.statusEnum().displayName}",
                    body = "${order.offerTitle} • ${order.trackingNote.ifBlank { order.statusEnum().displayName }}"
                )
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapOrRethrow(error)
                Log.w(TAG, fallbackError, root)
                emit(UiState.Error(root.message ?: fallbackError))
            }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    fun uploadProfilePhoto(uri: Uri) {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) {
            _snackbarMessages.tryEmit("Entre na sua conta para atualizar a foto de perfil.")
            return
        }
        if (_isUploadingProfilePhoto.value) return
        viewModelScope.launch {
            _isUploadingProfilePhoto.value = true
            try {
                r2MediaRepository.uploadContentUri(uri = uri, folder = MediaFolder.USER_PROFILES)
                    .onSuccess { asset ->
                        firestoreRepository.updateUserPhotoUrl(uid, asset.r2Uri())
                            .onSuccess {
                                _snackbarMessages.tryEmit(
                                    if (asset.isSyncedToR2()) "Foto de perfil salva no Cloudflare R2!"
                                    else "Foto de perfil atualizada e salva no cache local!"
                                )
                            }
                            .onFailure { err ->
                                _snackbarMessages.tryEmit(err.message ?: "Erro ao vincular foto de perfil.")
                            }
                    }
                    .onFailure { err ->
                        _snackbarMessages.tryEmit(err.message ?: "Não foi possível enviar a foto de perfil.")
                    }
            } finally {
                _isUploadingProfilePhoto.value = false
            }
        }
    }

    fun saveAiProcessedMedia(file: File, sourceUrl: String = "") {
        if (auth.currentUser == null) return
        viewModelScope.launch {
            r2MediaRepository.uploadFile(
                file = file,
                folder = MediaFolder.AI_MEDIA,
                sourceImageUrl = sourceUrl
            ).onSuccess { asset ->
                _snackbarMessages.tryEmit(
                    if (asset.isSyncedToR2()) "Mídia da IA salva no Cloudflare R2."
                    else "Mídia da IA salva no cache local."
                )
            }
        }
    }

    companion object {
        private const val TAG = "MainAppVM"
        const val VITRINE_REFRESH_INTERVAL_MS = 60_000L

        fun buildAnalyticsModel(
            events: List<AnalyticsEvent>,
            rangeDays: Int,
            trackedOrdersCount: Int = 0
        ): AnalyticsDashboardModel {
            val todayBucket = System.currentTimeMillis() / 86_400_000L
            val minBucket = todayBucket - rangeDays.toLong() + 1L
            val inRange = events.filter { it.dayBucket >= minBucket }

            val types = IntArray(inRange.size) { i -> if (inRange[i].eventType == "CONVERSION") 1 else 0 }
            val prices = DoubleArray(inRange.size) { i -> inRange[i].promoPrice }
            val commissions = DoubleArray(inRange.size) { i -> inRange[i].estimatedCommission }
            val nativeSummary = MetricsNativeBridge.computeMetrics(types, prices, commissions)

            val totalClicks = inRange.count { it.eventType == "CLICK" }
            val totalConversions = inRange.count { it.eventType == "CONVERSION" }

            val chartDays = rangeDays.coerceAtMost(14)
            val startDay = todayBucket - chartDays + 1L
            val groupedByDay = inRange.groupBy { it.dayBucket }
            val rawClicks = DoubleArray(chartDays) { idx ->
                val day = startDay + idx
                (groupedByDay[day]?.count { it.eventType == "CLICK" } ?: 0).toDouble()
            }
            val movingAvg = MetricsNativeBridge.computeMovingAverage(rawClicks, windowSize = 3)
            val dailySeries = (0 until chartDays).map { idx ->
                val day = startDay + idx
                val dayEvents = groupedByDay[day].orEmpty()
                val daysAgo = (todayBucket - day).toInt()
                val label = if (daysAgo == 0) "Hoje" else "-${daysAgo}d"
                DailySeriesPoint(
                    dayLabel = label,
                    clicks = dayEvents.count { it.eventType == "CLICK" },
                    conversions = dayEvents.count { it.eventType == "CONVERSION" },
                    movingAverage = movingAvg.getOrElse(idx) { 0.0 }
                )
            }

            val platformBreakdown = AffiliatePlatform.entries.map { platform ->
                val pEvents = inRange.filter { it.platform == platform.name }
                PlatformMetricBreakdown(
                    platform = platform,
                    clicks = pEvents.count { it.eventType == "CLICK" },
                    conversions = pEvents.count { it.eventType == "CONVERSION" },
                    commission = pEvents.sumOf { it.estimatedCommission }
                )
            }.sortedByDescending { it.clicks + it.conversions * 3 }

            val categoryBreakdown = inRange.groupBy { it.category.ifBlank { "Outros" } }
                .map { (cat, list) ->
                    CategoryMetricBreakdown(
                        category = cat,
                        clicks = list.count { it.eventType == "CLICK" },
                        conversions = list.count { it.eventType == "CONVERSION" }
                    )
                }
                .sortedByDescending { it.clicks + it.conversions * 2 }
                .take(6)

            val effectiveOrders = maxOf(trackedOrdersCount, totalConversions)
            val funnel = ConversionFunnelData(
                totalViews = maxOf(totalClicks, inRange.size),
                totalClicks = totalClicks,
                totalOrders = effectiveOrders,
                totalConversions = totalConversions,
                clickThroughRate = if (inRange.isNotEmpty()) (totalClicks * 100.0 / inRange.size) else 0.0,
                orderConversionRate = nativeSummary.conversionRatePercent,
                totalEstimatedCommission = nativeSummary.totalEstimatedCommission
            )

            return AnalyticsDashboardModel(
                rangeDays = rangeDays,
                totalClicks = totalClicks,
                totalConversions = totalConversions,
                nativeSummary = nativeSummary,
                dailySeries = dailySeries,
                platformBreakdown = platformBreakdown,
                categoryBreakdown = categoryBreakdown,
                funnel = funnel
            )
        }
    }
}
