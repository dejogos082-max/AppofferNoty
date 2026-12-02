package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.core.designsystem.FloatingBlurScaffold
import com.example.core.designsystem.FloatingNavItem
import com.example.core.designsystem.LumeAtmosphericBackdrop
import com.example.core.designsystem.LumeMotionTokens
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.UiState
import com.example.ui.components.TargetPriceAlertSheet
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminPinGateScreen
import com.example.ui.screens.GoogleSignInPromptSheet
import com.example.ui.screens.MkIntelligenceScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedAndOrdersScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VitrineScreen
import com.example.ui.theme.LumeOfertasTheme
import com.example.ui.theme.resolveAtmosphericPalette
import com.example.ui.theme.resolveAtmosphericPosture
import com.example.util.AffiliateUrlValidator
import com.example.util.OfferShareHelper
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ThemeViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.merge

private enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    VITRINE("vitrine", "Vitrine", Icons.Filled.LocalOffer, Icons.Outlined.LocalOffer),
    MK_AI("mk_ai", "MK IA", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    SEARCH("search", "Buscar", Icons.Filled.Search, Icons.Outlined.Search),
    SAVED("saved", "Salvos", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    PROFILE("profile", "Perfil", Icons.Filled.Person, Icons.Outlined.Person)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val incomingDeepLinkUri = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)
        incomingDeepLinkUri.value = intent?.dataString
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        setContent {
            LumeOfertasRoot(
                incomingDeepLinkUri = incomingDeepLinkUri.value,
                onDeepLinkConsumed = { incomingDeepLinkUri.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingDeepLinkUri.value = intent.dataString
    }
}

@Composable
fun LumeOfertasRoot(
    incomingDeepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    themeViewModel: ThemeViewModel = hiltViewModel()
) {
    val prefs by themeViewModel.preferences.collectAsStateWithLifecycle()

    LumeOfertasTheme(
        themeMode = prefs.themeMode,
        accentPreset = prefs.accentPreset
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }

        var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

        DisposableEffect(Unit) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }

        // Silent auto sign-in for returning users only; never blocks guest browsing
        LaunchedEffect(Unit) {
            if (Firebase.auth.currentUser == null) {
                attemptAutoSignIn(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                    onUnauthenticated = { /* Browse freely as guest */ }
                )
            }
        }

        LumeOfertasAppShell(
            currentUid = currentUser?.uid,
            userEmail = currentUser?.email.orEmpty(),
            userDisplayName = currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "Membro FrontMK",
            userPhotoUrl = currentUser?.photoUrl?.toString(),
            onRefreshUser = { currentUser = Firebase.auth.currentUser },
            incomingDeepLinkUri = incomingDeepLinkUri,
            onDeepLinkConsumed = onDeepLinkConsumed,
            themeViewModel = themeViewModel
        )
    }
}

private fun LiveMercadoLivreItem.toAffiliateOffer(): AffiliateOffer = AffiliateOffer(
    id = "",
    externalId = id,
    title = title,
    platform = AffiliatePlatform.MERCADO_LIVRE.name,
    category = "Mercado Livre",
    originalPrice = originalPrice.coerceAtLeast(price),
    promoPrice = price,
    discountPercent = discountPercent.toLong(),
    imageUrl = thumbnailUrl,
    affiliateUrl = permalink
)

@Composable
private fun LumeOfertasAppShell(
    currentUid: String?,
    userEmail: String,
    userDisplayName: String,
    userPhotoUrl: String?,
    onRefreshUser: () -> Unit,
    incomingDeepLinkUri: String?,
    onDeepLinkConsumed: () -> Unit,
    themeViewModel: ThemeViewModel,
    mainViewModel: MainAppViewModel = hiltViewModel(),
    adminViewModel: AdminViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val isSignedIn = !currentUid.isNullOrBlank()
    var activeTab by remember { mutableStateOf(MainTab.VITRINE) }
    var showAdminArea by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }

    // Contextual on-demand Google Sign-In prompt for guest-restricted actions
    var signInPromptReason by remember { mutableStateOf<String?>(null) }
    var pendingAuthAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Modal Bottom Sheet target-price alert state
    var alertSheetOffer by remember { mutableStateOf<AffiliateOffer?>(null) }

    fun requireGoogleSignIn(reason: String, action: () -> Unit) {
        if (Firebase.auth.currentUser != null) {
            action()
        } else {
            pendingAuthAction = action
            signInPromptReason = reason
        }
    }

    fun openTargetPriceAlertSheet(offer: AffiliateOffer) {
        requireGoogleSignIn(
            reason = "Entre na sua conta ou cadastre-se para configurar alertas de preço-alvo e notificações de queda."
        ) {
            alertSheetOffer = offer
        }
    }

    var notificationsGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
    }

    LaunchedEffect(currentUid) {
        mainViewModel.syncAuthUser(currentUid)
        adminViewModel.syncAuthState(currentUid)
        if (!currentUid.isNullOrBlank()) {
            Log.i("GOOGLE_LOGIN", "navegação concluída")
            // Ensure sign-in prompt sheet always closes and runs pending action once authenticated
            if (signInPromptReason != null) {
                val actionToRun = pendingAuthAction
                signInPromptReason = null
                pendingAuthAction = null
                actionToRun?.invoke()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            showAdminArea = false
        }
    }

    LaunchedEffect(mainViewModel, adminViewModel) {
        merge(mainViewModel.snackbarMessages, adminViewModel.adminFeedback).collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val appPreferences by themeViewModel.preferences.collectAsStateWithLifecycle()
    val userProfile by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val isUploadingProfilePhoto by mainViewModel.isUploadingProfilePhoto.collectAsStateWithLifecycle()
    val offersState by mainViewModel.offersState.collectAsStateWithLifecycle()
    val availableCategories by mainViewModel.availableCategories.collectAsStateWithLifecycle()
    val vitrinePagedOffers = mainViewModel.vitrinePagedOffers.collectAsLazyPagingItems()
    val searchPagedOffers = mainViewModel.searchPagedOffers.collectAsLazyPagingItems()
    val remoteFlags by mainViewModel.remoteFlags.collectAsStateWithLifecycle()
    val remoteConfigDiagnostics by mainViewModel.remoteConfigDiagnostics.collectAsStateWithLifecycle()
    val appCheckStatus by mainViewModel.appCheckStatus.collectAsStateWithLifecycle()
    val isOfflineCacheMode by mainViewModel.isOfflineCacheMode.collectAsStateWithLifecycle()
    val cachedOffersCount by mainViewModel.cachedOffersCount.collectAsStateWithLifecycle()
    val offlineCacheStats by mainViewModel.offlineCacheStats.collectAsStateWithLifecycle()
    val lastCacheSyncMillis by mainViewModel.lastCacheSyncMillis.collectAsStateWithLifecycle()

    val favoriteIds by mainViewModel.favoriteIds.collectAsStateWithLifecycle()
    val favorites by mainViewModel.favorites.collectAsStateWithLifecycle()
    val cartItems by mainViewModel.cartItems.collectAsStateWithLifecycle()
    val cartItemIds by mainViewModel.cartItemIds.collectAsStateWithLifecycle()
    val cartTotalCount by mainViewModel.cartTotalCount.collectAsStateWithLifecycle()
    val productAlerts by mainViewModel.productAlerts.collectAsStateWithLifecycle()
    val alertOfferIds by mainViewModel.alertOfferIds.collectAsStateWithLifecycle()
    val historyEntries by mainViewModel.historyEntries.collectAsStateWithLifecycle()
    val userOrders by mainViewModel.userOrders.collectAsStateWithLifecycle()
    val activeCampaigns by mainViewModel.activeCampaigns.collectAsStateWithLifecycle()
    val selectedHomePlatform by mainViewModel.selectedHomePlatform.collectAsStateWithLifecycle()
    val searchFilters by mainViewModel.searchFilters.collectAsStateWithLifecycle()
    val filteredCatalogOffers by mainViewModel.filteredCatalogOffers.collectAsStateWithLifecycle()
    val searchHistory by mainViewModel.searchHistory.collectAsStateWithLifecycle()
    val searchSuggestions by mainViewModel.searchSuggestions.collectAsStateWithLifecycle()
    val selectedInterestCategories by mainViewModel.selectedInterestCategories.collectAsStateWithLifecycle()
    val personalizedOffers by mainViewModel.personalizedOffers.collectAsStateWithLifecycle()
    val inspectedPriceHistory by mainViewModel.inspectedPriceHistory.collectAsStateWithLifecycle()
    val inspectedPriceStats by mainViewModel.inspectedPriceStats.collectAsStateWithLifecycle()
    val inspectedMarketContext by mainViewModel.inspectedMarketContext.collectAsStateWithLifecycle()
    val deepLinkOffer by mainViewModel.deepLinkOffer.collectAsStateWithLifecycle()
    val mlCategories by mainViewModel.mlCategories.collectAsStateWithLifecycle()
    val mlLiveState by mainViewModel.mlLiveState.collectAsStateWithLifecycle()
    val mkIntelligenceState by mainViewModel.mkIntelligenceState.collectAsStateWithLifecycle()
    val mcpMirrorStatus by mainViewModel.mcpMirrorStatus.collectAsStateWithLifecycle()
    val mcpTestResult by mainViewModel.mcpTestResult.collectAsStateWithLifecycle()
    val isTestingMcp by mainViewModel.isTestingMcp.collectAsStateWithLifecycle()

    val productAlertsByOfferId = remember(productAlerts) { productAlerts.associateBy { it.offerId } }
    val liveOffersById = remember(offersState) {
        (offersState as? UiState.Success)?.data.orEmpty().associateBy { it.id }
    }

    LaunchedEffect(incomingDeepLinkUri) {
        val uri = incomingDeepLinkUri ?: return@LaunchedEffect
        mainViewModel.handleDeepLinkUri(uri)
        onDeepLinkConsumed()
    }

    LaunchedEffect(deepLinkOffer?.id) {
        if (deepLinkOffer != null) {
            showAdminArea = false
            activeTab = MainTab.VITRINE
        }
    }

    val isAdminUnlocked by adminViewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val isVerifyingPin by adminViewModel.isVerifyingPin.collectAsStateWithLifecycle()
    val pinError by adminViewModel.pinError.collectAsStateWithLifecycle()

    if (showSettingsScreen) {
        val defaultWorkerBaseUrl = remoteFlags.r2MediaWorkerUrl.ifBlank { BuildConfig.R2_MEDIA_WORKER_URL }
        SettingsScreen(
            appPreferences = appPreferences,
            userProfile = userProfile,
            notificationsPermitted = notificationsGranted,
            defaultWorkerBaseUrl = defaultWorkerBaseUrl,
            mcpMirrorStatus = mcpMirrorStatus,
            mcpTestResult = mcpTestResult,
            isTestingMcp = isTestingMcp,
            onBack = { showSettingsScreen = false },
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onSetNotificationsMasterEnabled = themeViewModel::setNotificationsMasterEnabled,
            onSetNotificationFrequency = themeViewModel::setNotificationFrequency,
            onSetQuietHours = themeViewModel::setQuietHours,
            onSetPriceDropAlertsEnabled = themeViewModel::setPriceDropAlertsEnabled,
            onUpdateAlertPreferences = { flash, orders, promos ->
                if (Firebase.auth.currentUser != null) {
                    mainViewModel.onUpdateAlertPreferences(flash, orders, promos)
                } else {
                    mainViewModel.emitSnackbarMessage("Entre na sua conta pelo Perfil para sincronizar alertas na nuvem.")
                }
            },
            onSetPrivacyIdConsent = themeViewModel::setPrivacyIdConsent,
            onRegeneratePrivacyId = themeViewModel::regeneratePrivacyId,
            onSetPublicMcpUrl = themeViewModel::setPublicMcpServerUrl,
            onToggleLocalMcpMirror = mainViewModel::toggleLocalMcpMirror,
            onTestMcpEndpoint = mainViewModel::testMcpEndpoint,
            onShowMessage = mainViewModel::emitSnackbarMessage,
            snackbarHostState = snackbarHostState
        )
        return
    }

    if (showAdminArea && isSignedIn) {
        if (!isAdminUnlocked) {
            AdminPinGateScreen(
                isVerifying = isVerifyingPin,
                pinError = pinError,
                onSubmitPin = adminViewModel::submitAdminPin,
                onClearError = adminViewModel::clearPinError,
                onBack = { showAdminArea = false },
                themeMode = appPreferences.themeMode,
                accentPreset = appPreferences.accentPreset
            )
        } else {
            val adminOffers by adminViewModel.allOffers.collectAsStateWithLifecycle()
            val adminUsers by adminViewModel.allUsers.collectAsStateWithLifecycle()
            val adminOrders by adminViewModel.allOrders.collectAsStateWithLifecycle()
            val adminCampaigns by adminViewModel.allCampaigns.collectAsStateWithLifecycle()
            val adminCategories by adminViewModel.allCategories.collectAsStateWithLifecycle()
            val globalAnalytics by adminViewModel.globalAnalytics.collectAsStateWithLifecycle()
            val adminAnalyticsRangeDays by adminViewModel.analyticsRangeDays.collectAsStateWithLifecycle()
            val segmentCounts by adminViewModel.segmentUserCounts.collectAsStateWithLifecycle()
            val linkPreviewState by adminViewModel.linkPreviewState.collectAsStateWithLifecycle()
            val backgroundRemovalState by adminViewModel.backgroundRemovalState.collectAsStateWithLifecycle()
            val isSavingOffer by adminViewModel.isSavingOffer.collectAsStateWithLifecycle()
            val adminMediaAssets by adminViewModel.mediaAssets.collectAsStateWithLifecycle()
            val isSyncingMedia by adminViewModel.isSyncingMedia.collectAsStateWithLifecycle()

            AdminDashboardScreen(
                offersState = adminOffers,
                users = adminUsers,
                orders = adminOrders,
                campaigns = adminCampaigns,
                globalAnalytics = globalAnalytics,
                analyticsRangeDays = adminAnalyticsRangeDays,
                segmentUserCounts = segmentCounts,
                mercadoLivreToken = appPreferences.mercadoLivreBearerToken,
                appCheckStatus = appCheckStatus,
                remoteConfigDiagnostics = remoteConfigDiagnostics,
                offlineCacheStats = offlineCacheStats,
                lastCacheSyncMillis = lastCacheSyncMillis,
                linkPreviewState = linkPreviewState,
                backgroundRemovalState = backgroundRemovalState,
                isSavingOffer = isSavingOffer,
                onPreviewOfferLink = adminViewModel::previewOfferLink,
                onClearLinkPreview = adminViewModel::clearLinkPreview,
                onProcessBackgroundRemoval = adminViewModel::processOfferBackgroundRemoval,
                onClearBackgroundRemoval = adminViewModel::clearBackgroundRemovalState,
                onSelectAnalyticsRangeDays = adminViewModel::setAnalyticsRangeDays,
                onRefreshRemoteConfig = mainViewModel::refreshRemoteConfig,
                onClearOfflineCache = mainViewModel::clearOfflineCache,
                onTriggerWorkerSync = mainViewModel::triggerImmediateAlertSync,
                onSaveOfferWithCutout = adminViewModel::saveOfferWithCutout,
                onAdjustStock = adminViewModel::adjustStock,
                onToggleOfferActive = adminViewModel::toggleOfferActive,
                onDeleteOffer = adminViewModel::deleteOffer,
                onSendCampaign = adminViewModel::sendCampaign,
                onDeleteCampaign = adminViewModel::deleteCampaign,
                onUpdateUser = adminViewModel::updateUser,
                onUpdateOrderStatus = adminViewModel::updateOrderStatus,
                onSaveMercadoLivreToken = themeViewModel::setMercadoLivreToken,
                onLockAdmin = adminViewModel::lockAdmin,
                onBack = { showAdminArea = false },
                themeMode = appPreferences.themeMode,
                accentPreset = appPreferences.accentPreset,
                categories = adminCategories,
                availableCategories = availableCategories,
                onSaveCategory = adminViewModel::saveCategory,
                onToggleCategoryActive = adminViewModel::toggleCategoryActive,
                onReorderCategory = adminViewModel::reorderCategory,
                onDeleteCategory = adminViewModel::deleteCategory,
                onDuplicateOffer = adminViewModel::duplicateOffer,
                onToggleOfferFlash = adminViewModel::toggleOfferFlash,
                onPauseOutOfStockOffers = adminViewModel::pauseOutOfStockOffers,
                onAdvanceOrderStatus = adminViewModel::advanceOrderStatus,
                mediaAssets = adminMediaAssets,
                isSyncingMedia = isSyncingMedia,
                isR2WorkerConfigured = adminViewModel.isR2WorkerConfigured(),
                onUploadAdminAttachment = adminViewModel::uploadAdminAttachment,
                onSyncPendingMedia = adminViewModel::syncPendingMediaUploads,
                onDeleteMediaAsset = adminViewModel::deleteMediaAsset
            )
        }
        return
    }

    val floatingNavItems = remember(isSignedIn, cartTotalCount) {
        MainTab.entries.map { tab ->
            FloatingNavItem(
                id = tab.route,
                label = tab.label,
                selectedIcon = tab.selectedIcon,
                unselectedIcon = tab.unselectedIcon,
                badgeCount = if (tab == MainTab.SAVED && isSignedIn) cartTotalCount else 0,
                testTag = "nav_${tab.route}"
            )
        }
    }

    val atmosphericPosture = resolveAtmosphericPosture(appPreferences.themeMode)
    val atmosphericPalette = resolveAtmosphericPalette(appPreferences.accentPreset, atmosphericPosture)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        FloatingBlurScaffold(
            items = floatingNavItems,
            selectedId = activeTab.route,
            onSelect = { selectedRoute ->
                MainTab.entries.firstOrNull { it.route == selectedRoute }?.let { activeTab = it }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LumeAtmosphericBackdrop(
                    posture = atmosphericPosture,
                    activeTabIndex = activeTab.ordinal,
                    palette = atmosphericPalette
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val movingRight = targetState.ordinal > initialState.ordinal
                        val slideOffset: (Int) -> Int = { width ->
                            val shift = (width * 0.08f).toInt().coerceAtLeast(24)
                            if (movingRight) shift else -shift
                        }
                        val exitOffset: (Int) -> Int = { width ->
                            val shift = (width * 0.06f).toInt().coerceAtLeast(18)
                            if (movingRight) -shift else shift
                        }
                        (slideInHorizontally(
                            animationSpec = LumeMotionTokens.navPillSpring(),
                            initialOffsetX = slideOffset
                        ) + fadeIn(LumeMotionTokens.gentleEffects()) + scaleIn(
                            initialScale = 0.985f,
                            animationSpec = LumeMotionTokens.defaultSpatial()
                        )).togetherWith(
                            slideOutHorizontally(
                                animationSpec = LumeMotionTokens.defaultSpatial(),
                                targetOffsetX = exitOffset
                            ) + fadeOut(LumeMotionTokens.gentleEffects()) + scaleOut(
                                targetScale = 0.985f,
                                animationSpec = LumeMotionTokens.fastSpatial()
                            )
                        )
                    },
                    label = "mainTabTransition"
                ) { tab ->
                    when (tab) {
                        MainTab.VITRINE -> VitrineScreen(
                            isSignedIn = isSignedIn,
                            offersState = offersState,
                            pagedOffers = vitrinePagedOffers,
                            isOfflineCacheMode = isOfflineCacheMode,
                            remoteFlags = remoteFlags,
                            userProfile = userProfile,
                            favoriteIds = favoriteIds,
                            cartItemIds = cartItemIds,
                            alertOfferIds = alertOfferIds,
                            selectedPlatform = selectedHomePlatform,
                            campaigns = activeCampaigns,
                            onSelectPlatform = mainViewModel::selectHomePlatform,
                            onOpenAffiliateOffer = { offer ->
                                if (isSignedIn) {
                                    mainViewModel.onTrackAffiliateClick(offer, isStoredCatalogOffer = true)
                                }
                                AffiliateUrlValidator.openSafeAffiliateLink(context, offer.affiliateUrl)
                            },
                            onAddToCart = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para adicionar itens ao carrinho."
                                ) {
                                    mainViewModel.onAddToCart(offer)
                                }
                            },
                            onRegisterOrder = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para registrar e acompanhar pedidos."
                                ) {
                                    mainViewModel.onRegisterOrder(offer, isStoredCatalogOffer = true)
                                }
                            },
                            onToggleFavorite = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para salvar favoritos."
                                ) {
                                    mainViewModel.onToggleFavorite(offer)
                                }
                            },
                            onToggleAlert = { offer ->
                                openTargetPriceAlertSheet(offer)
                            },
                            onTriggerAlertSync = {
                                requireGoogleSignIn(
                                    reason = "Entre para ativar alertas de preço."
                                ) {
                                    mainViewModel.triggerImmediateAlertSync()
                                }
                            },
                            onRequestSignIn = {
                                pendingAuthAction = null
                                signInPromptReason = "Entre para sincronizar favoritos, carrinho e alertas."
                            },
                            onNavigateToSearch = { activeTab = MainTab.SEARCH },
                            availableCategories = availableCategories,
                            personalizedOffers = personalizedOffers,
                            selectedInterestCategories = selectedInterestCategories,
                            onToggleInterestCategory = mainViewModel::toggleInterestCategory,
                            productAlertsByOfferId = productAlertsByOfferId,
                            inspectedPriceHistory = inspectedPriceHistory,
                            inspectedPriceStats = inspectedPriceStats,
                            inspectedMarketContext = inspectedMarketContext,
                            onInspectOffer = mainViewModel::setInspectedOffer,
                            onShareOffer = { offer -> OfferShareHelper.shareOffer(context, offer) },
                            externalSelectedOffer = deepLinkOffer,
                            onConsumeExternalOffer = mainViewModel::consumeDeepLinkOffer,
                            mkCapturedEventsCount = mkIntelligenceState.telemetry.totalCapturedEvents,
                            onOpenMkIntelligence = { prefillPrompt ->
                                activeTab = MainTab.MK_AI
                                if (!prefillPrompt.isNullOrBlank()) {
                                    mainViewModel.submitMkQuery(prefillPrompt)
                                }
                            }
                        )

                        MainTab.MK_AI -> MkIntelligenceScreen(
                            state = mkIntelligenceState,
                            favoriteIds = favoriteIds,
                            cartItemIds = cartItemIds,
                            alertOfferIds = alertOfferIds,
                            onSubmitQuery = mainViewModel::submitMkQuery,
                            onTeachPreference = mainViewModel::teachMkPreference,
                            onDeletePersonalMemory = mainViewModel::deleteMkPersonalMemory,
                            onSelectKnowledgePackTier = mainViewModel::selectMkKnowledgePackTier,
                            onClearKnowledgePack = mainViewModel::clearMkKnowledgePack,
                            onResetConversation = mainViewModel::resetMkConversation,
                            onOpenRecommendation = { offer, isLiveMl ->
                                mainViewModel.onMkRecommendationClicked(offer, isLiveMl)
                                AffiliateUrlValidator.openSafeAffiliateLink(context, offer.affiliateUrl)
                            },
                            onToggleFavorite = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para salvar favoritos."
                                ) {
                                    mainViewModel.onToggleFavorite(offer)
                                }
                            },
                            onAddToCart = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para adicionar itens ao carrinho."
                                ) {
                                    mainViewModel.onAddToCart(offer)
                                }
                            },
                            onToggleAlert = { offer ->
                                openTargetPriceAlertSheet(offer)
                            },
                            onCancelGeneration = mainViewModel::cancelMkActiveGeneration,
                            onSelectReasoningDisplayMode = mainViewModel::selectMkReasoningDisplayMode,
                            onSubmitMessageFeedback = mainViewModel::submitMkMessageFeedback
                        )

                        MainTab.SEARCH -> SearchScreen(
                            filters = searchFilters,
                            filteredCatalogOffers = filteredCatalogOffers,
                            pagedCatalogOffers = searchPagedOffers,
                            remoteFlags = remoteFlags,
                            favoriteIds = favoriteIds,
                            cartItemIds = cartItemIds,
                            alertOfferIds = alertOfferIds,
                            mlCategories = mlCategories,
                            mlLiveState = mlLiveState,
                            isAdminUnlocked = isAdminUnlocked,
                            onUpdateFilters = mainViewModel::updateSearchFilters,
                            onResetFilters = mainViewModel::resetSearchFilters,
                            onSearchMercadoLivre = mainViewModel::searchMercadoLivreLive,
                            onOpenAffiliateOffer = { offer ->
                                if (isSignedIn) {
                                    mainViewModel.onTrackAffiliateClick(offer, isStoredCatalogOffer = true)
                                }
                                AffiliateUrlValidator.openSafeAffiliateLink(context, offer.affiliateUrl)
                            },
                            onAddToCart = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para adicionar itens ao carrinho."
                                ) {
                                    mainViewModel.onAddToCart(offer)
                                }
                            },
                            onRegisterOrder = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para registrar e acompanhar pedidos."
                                ) {
                                    mainViewModel.onRegisterOrder(offer, isStoredCatalogOffer = true)
                                }
                            },
                            onToggleFavorite = { offer ->
                                requireGoogleSignIn(
                                    reason = "Entre para salvar favoritos."
                                ) {
                                    mainViewModel.onToggleFavorite(offer)
                                }
                            },
                            onToggleAlert = { offer ->
                                openTargetPriceAlertSheet(offer)
                            },
                            onOpenMercadoLivreItem = { item ->
                                if (isSignedIn) {
                                    mainViewModel.onTrackAffiliateClick(item.toAffiliateOffer(), isStoredCatalogOffer = false)
                                }
                                AffiliateUrlValidator.openSafeAffiliateLink(context, item.permalink)
                            },
                            onToggleFavoriteMlItem = { item ->
                                requireGoogleSignIn(
                                    reason = "Entre para salvar favoritos."
                                ) {
                                    mainViewModel.onToggleFavorite(item.toAffiliateOffer())
                                }
                            },
                            onAddToCartMlItem = { item ->
                                requireGoogleSignIn(
                                    reason = "Entre para adicionar itens ao carrinho."
                                ) {
                                    mainViewModel.onAddToCart(item.toAffiliateOffer())
                                }
                            },
                            onToggleAlertMlItem = { item ->
                                openTargetPriceAlertSheet(item.toAffiliateOffer())
                            },
                            onImportMercadoLivreItem = { item ->
                                adminViewModel.importMercadoLivreItem(
                                    item = item,
                                    affiliateUrl = item.permalink,
                                    category = "Tecnologia",
                                    targetSegment = CustomerSegment.ALL,
                                    flashDeal = item.discountPercent >= 20,
                                    commissionRate = 0.08
                                )
                            },
                            availableCategories = availableCategories,
                            searchHistory = searchHistory,
                            searchSuggestions = searchSuggestions,
                            onRecordSearchQuery = mainViewModel::recordSearchQuery,
                            onDeleteSearchHistory = mainViewModel::deleteSearchHistory,
                            onClearSearchHistory = mainViewModel::clearSearchHistory,
                            productAlertsByOfferId = productAlertsByOfferId,
                            inspectedPriceHistory = inspectedPriceHistory,
                            inspectedPriceStats = inspectedPriceStats,
                            inspectedMarketContext = inspectedMarketContext,
                            onInspectOffer = mainViewModel::setInspectedOffer,
                            onShareOffer = { offer -> OfferShareHelper.shareOffer(context, offer) }
                        )

                        MainTab.SAVED -> SavedAndOrdersScreen(
                            isSignedIn = isSignedIn,
                            favorites = favorites,
                            cartItems = cartItems,
                            productAlerts = productAlerts,
                            historyEntries = historyEntries,
                            orders = userOrders,
                            onAuthSuccess = onRefreshUser,
                            onOpenUrl = { url -> AffiliateUrlValidator.openSafeAffiliateLink(context, url) },
                            onRemoveFavorite = { fav ->
                                mainViewModel.onToggleFavorite(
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
                                )
                            },
                            onUpdateCartQuantity = mainViewModel::onUpdateCartQuantity,
                            onRemoveCartItem = mainViewModel::onRemoveCartItem,
                            onCheckoutCart = mainViewModel::onCheckoutCart,
                            onRemoveProductAlert = { alert ->
                                mainViewModel.onRemoveProductAlert(alert.offerId)
                            },
                            onDeleteHistory = mainViewModel::onDeleteHistory,
                            onCancelOrder = mainViewModel::onCancelOrder,
                            onExploreDeals = { activeTab = MainTab.VITRINE },
                            isOfflineMode = isOfflineCacheMode,
                            liveOffersById = liveOffersById,
                            evaluateAlert = mainViewModel::evaluateAlert,
                            onEditProductAlert = { alert ->
                                val liveOffer = liveOffersById[alert.offerId] ?: AffiliateOffer(
                                    id = alert.offerId,
                                    title = alert.title,
                                    platform = alert.platform,
                                    category = alert.category,
                                    promoPrice = alert.watchedPrice,
                                    originalPrice = alert.originalPrice,
                                    imageUrl = alert.imageUrl,
                                    affiliateUrl = alert.affiliateUrl
                                )
                                openTargetPriceAlertSheet(liveOffer)
                            }
                        )

                        MainTab.PROFILE -> ProfileScreen(
                            isSignedIn = isSignedIn,
                            userProfile = userProfile,
                            userEmail = userEmail,
                            userDisplayName = userDisplayName,
                            userPhotoUrl = userPhotoUrl,
                            appPreferences = appPreferences,
                            isAdminUnlocked = isAdminUnlocked,
                            notificationsPermitted = notificationsGranted,
                            onAuthSuccess = onRefreshUser,
                            onSetThemeMode = themeViewModel::setThemeMode,
                            onSetAccentPreset = themeViewModel::setAccentPreset,
                            onUpdateAlertPreferences = { flash, orders, promos ->
                                requireGoogleSignIn(
                                    reason = "Entre para salvar preferências de alerta."
                                ) {
                                    mainViewModel.onUpdateAlertPreferences(flash, orders, promos)
                                }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenAdminPanel = {
                                requireGoogleSignIn(
                                    reason = "Entre para acessar o painel administrativo."
                                ) {
                                    showAdminArea = true
                                }
                            },
                            onOpenSettings = {
                                showSettingsScreen = true
                            },
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            },
                            availableCategories = availableCategories,
                            selectedInterestCategories = selectedInterestCategories,
                            onToggleInterestCategory = mainViewModel::toggleInterestCategory,
                            isUploadingProfilePhoto = isUploadingProfilePhoto,
                            onUploadProfilePhoto = mainViewModel::uploadProfilePhoto
                        )
                    }
                }
            }
            }
        }
    }

    // Target-Price Alert Modal Bottom Sheet
    val targetOffer = alertSheetOffer
    if (targetOffer != null) {
        val alertKey = targetOffer.id.ifBlank { targetOffer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        TargetPriceAlertSheet(
            offer = targetOffer,
            existingAlert = productAlertsByOfferId[alertKey],
            onDismiss = { alertSheetOffer = null },
            onSaveAlert = { targetPrice, notifyDrop, notifyFlash, notifyLowStock ->
                mainViewModel.onSaveTargetPriceAlert(
                    offer = targetOffer,
                    targetPrice = targetPrice,
                    notifyPriceDrop = notifyDrop,
                    notifyFlashDeal = notifyFlash,
                    notifyLowStock = notifyLowStock
                )
                alertSheetOffer = null
            },
            onRemoveAlert = {
                mainViewModel.onRemoveProductAlert(alertKey)
                alertSheetOffer = null
            }
        )
    }

    // Contextual Google Sign-In Modal Bottom Sheet when guest taps a protected action
    val activeReason = signInPromptReason
    if (activeReason != null && !isSignedIn) {
        GoogleSignInPromptSheet(
            reason = activeReason,
            onDismiss = {
                signInPromptReason = null
                pendingAuthAction = null
            },
            onAuthSuccess = {
                onRefreshUser()
                val actionToRun = pendingAuthAction
                signInPromptReason = null
                pendingAuthAction = null
                val uid = Firebase.auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    mainViewModel.syncAuthUser(uid)
                    adminViewModel.syncAuthState(uid)
                    Log.i("GOOGLE_LOGIN", "navegação concluída")
                    actionToRun?.invoke()
                }
            }
        )
    }
}
