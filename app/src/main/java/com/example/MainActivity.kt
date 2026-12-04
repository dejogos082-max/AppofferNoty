package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.example.core.designsystem.FrontMkMotionMath
import com.example.core.designsystem.LumeAtmosphericBackdrop
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.rememberReducedMotionEnabled
import com.example.data.model.AffiliateOffer
import com.example.data.model.AffiliatePlatform
import com.example.data.model.CustomerSegment
import com.example.data.model.LiveMercadoLivreItem
import com.example.data.model.UiState
import com.example.data.remote.LinkPhotoExtractor
import com.example.ui.components.FrontMkStoreRedirectOverlay
import com.example.ui.components.FrontMkStoreRedirectRequest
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
        configureEndToEndGpuPipeline()
        setContent {
            LumeOfertasRoot(
                incomingDeepLinkUri = incomingDeepLinkUri.value,
                onDeepLinkConsumed = { incomingDeepLinkUri.value = null }
            )
        }
    }

    /**
     * Enables full hardware-accelerated GPU rendering across the Activity window and selects the
     * highest native refresh rate matching the display's current resolution (e.g., 120Hz on S23)
     * so scrolling, transitions, and animations remain consistently fluid.
     */
    @Suppress("DEPRECATION")
    private fun configureEndToEndGpuPipeline() {
        window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                windowManager.defaultDisplay
            } ?: return
            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && bestMode.modeId != currentMode.modeId) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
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
    val view = androidx.compose.ui.platform.LocalView.current
    val isDarkTheme = prefs.themeMode.isDark
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDarkTheme
            controller.isAppearanceLightNavigationBars = !isDarkTheme
        }
    }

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

    // 5-second secure store redirect overlay with animated blur aura orb & ad-ready cards
    var pendingStoreRedirect by remember { mutableStateOf<FrontMkStoreRedirectRequest?>(null) }

    fun requestStoreRedirect(request: FrontMkStoreRedirectRequest) {
        if (AffiliateUrlValidator.isSafeHttpsUrl(request.targetUrl)) {
            pendingStoreRedirect = request
        } else {
            AffiliateUrlValidator.openSafeAffiliateLink(context, request.targetUrl)
        }
    }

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

    // Only collect lightweight global shell state at the root so per-tab streams (e.g. MK streaming
    // or live Mercado Livre updates) NEVER recompose MainAppShell, FloatingBlurScaffold, or other tabs.
    val appPreferences by themeViewModel.preferences.collectAsStateWithLifecycle()
    val cartTotalCount by mainViewModel.cartTotalCount.collectAsStateWithLifecycle()
    val deepLinkOffer by mainViewModel.deepLinkOffer.collectAsStateWithLifecycle()
    val tabStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(incomingDeepLinkUri) {
        val uri = incomingDeepLinkUri ?: return@LaunchedEffect
        mainViewModel.handleDeepLinkUri(uri)
        onDeepLinkConsumed()
    }

    LaunchedEffect(deepLinkOffer?.id) {
        if (deepLinkOffer != null) {
            showAdminArea = false
            showSettingsScreen = false
            activeTab = MainTab.VITRINE
        }
    }

    val reducedMotion = rememberReducedMotionEnabled()
    var lastRedirectRequest by remember { mutableStateOf<FrontMkStoreRedirectRequest?>(null) }
    LaunchedEffect(pendingStoreRedirect) {
        if (pendingStoreRedirect != null) {
            lastRedirectRequest = pendingStoreRedirect
        }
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

    Box(modifier = Modifier.fillMaxSize()) {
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
                realtimeBlurEnabled = appPreferences.realtimeBackdropBlurEnabled,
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
                        // GPU-accelerated directional M3 Expressive tab transition + SaveableStateHolder
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(animationSpec = tween(durationMillis = 120))
                                        .togetherWith(fadeOut(animationSpec = tween(durationMillis = 80)))
                                } else {
                                    val dir = FrontMkMotionMath.tabSlideDirection(
                                        initialState.ordinal,
                                        targetState.ordinal
                                    )
                                    (slideInHorizontally(animationSpec = LumeMotionTokens.tabSlideSpatial()) { width ->
                                        dir * (width / 16)
                                    } + scaleIn(
                                        initialScale = 0.985f,
                                        animationSpec = LumeMotionTokens.tabSlideSpatial()
                                    ) + fadeIn(
                                        animationSpec = LumeMotionTokens.gentleEffects()
                                    )).togetherWith(
                                        slideOutHorizontally(animationSpec = LumeMotionTokens.tabSlideSpatial()) { width ->
                                            -dir * (width / 22)
                                        } + scaleOut(
                                            targetScale = 0.985f,
                                            animationSpec = LumeMotionTokens.tabSlideSpatial()
                                        ) + fadeOut(
                                            animationSpec = tween(durationMillis = 120)
                                        )
                                    )
                                }
                            },
                            contentKey = { it.route },
                            label = "mainTabTransition"
                        ) { tab ->
                            tabStateHolder.SaveableStateProvider(key = tab.route) {
                                when (tab) {
                                    MainTab.VITRINE -> VitrineTabHost(
                                        isSignedIn = isSignedIn,
                                        deepLinkOffer = deepLinkOffer,
                                        mainViewModel = mainViewModel,
                                        onRequireSignIn = ::requireGoogleSignIn,
                                        onOpenAlertSheet = ::openTargetPriceAlertSheet,
                                        onRequestStoreRedirect = ::requestStoreRedirect,
                                        onRequestSignIn = {
                                            pendingAuthAction = null
                                            signInPromptReason = "Entre para sincronizar favoritos, carrinho e alertas."
                                        },
                                        onNavigateToSearch = { activeTab = MainTab.SEARCH },
                                        onOpenMkIntelligence = { prefillPrompt ->
                                            activeTab = MainTab.MK_AI
                                            if (!prefillPrompt.isNullOrBlank()) {
                                                mainViewModel.submitMkQuery(prefillPrompt)
                                            }
                                        }
                                    )

                                    MainTab.MK_AI -> MkIntelligenceTabHost(
                                        mainViewModel = mainViewModel,
                                        onRequireSignIn = ::requireGoogleSignIn,
                                        onOpenAlertSheet = ::openTargetPriceAlertSheet,
                                        onRequestStoreRedirect = ::requestStoreRedirect
                                    )

                                    MainTab.SEARCH -> SearchTabHost(
                                        isSignedIn = isSignedIn,
                                        mainViewModel = mainViewModel,
                                        adminViewModel = adminViewModel,
                                        onRequireSignIn = ::requireGoogleSignIn,
                                        onOpenAlertSheet = ::openTargetPriceAlertSheet,
                                        onRequestStoreRedirect = ::requestStoreRedirect
                                    )

                                    MainTab.SAVED -> SavedTabHost(
                                        isSignedIn = isSignedIn,
                                        mainViewModel = mainViewModel,
                                        onAuthSuccess = onRefreshUser,
                                        onExploreDeals = { activeTab = MainTab.VITRINE },
                                        onOpenAlertSheet = ::openTargetPriceAlertSheet,
                                        onRequestStoreRedirect = ::requestStoreRedirect
                                    )

                                    MainTab.PROFILE -> ProfileTabHost(
                                        isSignedIn = isSignedIn,
                                        userEmail = userEmail,
                                        userDisplayName = userDisplayName,
                                        userPhotoUrl = userPhotoUrl,
                                        appPreferences = appPreferences,
                                        notificationsGranted = notificationsGranted,
                                        mainViewModel = mainViewModel,
                                        adminViewModel = adminViewModel,
                                        themeViewModel = themeViewModel,
                                        onAuthSuccess = onRefreshUser,
                                        onRequireSignIn = ::requireGoogleSignIn,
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
                                        onOpenSettings = { showSettingsScreen = true },
                                        onSignOut = { signOutUser(credentialManager, scope) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Settings Overlay (preserves tab state underneath without hard cut)
        AnimatedVisibility(
            visible = showSettingsScreen,
            enter = if (reducedMotion) {
                fadeIn(tween(120))
            } else {
                slideInHorizontally(animationSpec = LumeMotionTokens.overlaySpatial()) { it / 5 } +
                    fadeIn(animationSpec = LumeMotionTokens.gentleEffects())
            },
            exit = if (reducedMotion) {
                fadeOut(tween(90))
            } else {
                slideOutHorizontally(animationSpec = LumeMotionTokens.overlaySpatial()) { it / 5 } +
                    fadeOut(animationSpec = tween(140))
            }
        ) {
            SettingsOverlayHost(
                appPreferences = appPreferences,
                notificationsGranted = notificationsGranted,
                mainViewModel = mainViewModel,
                themeViewModel = themeViewModel,
                snackbarHostState = snackbarHostState,
                onBack = { showSettingsScreen = false },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        // Animated Admin Overlay
        AnimatedVisibility(
            visible = showAdminArea && isSignedIn,
            enter = if (reducedMotion) {
                fadeIn(tween(120))
            } else {
                slideInHorizontally(animationSpec = LumeMotionTokens.overlaySpatial()) { it / 5 } +
                    fadeIn(animationSpec = LumeMotionTokens.gentleEffects())
            },
            exit = if (reducedMotion) {
                fadeOut(tween(90))
            } else {
                slideOutHorizontally(animationSpec = LumeMotionTokens.overlaySpatial()) { it / 5 } +
                    fadeOut(animationSpec = tween(140))
            }
        ) {
            AdminOverlayHost(
                appPreferences = appPreferences,
                mainViewModel = mainViewModel,
                adminViewModel = adminViewModel,
                themeViewModel = themeViewModel,
                onBack = { showAdminArea = false }
            )
        }

        // Full-screen 5-second Store Redirect Overlay with moving blur aura orb & expressive enter/exit
        AnimatedVisibility(
            visible = pendingStoreRedirect != null,
            enter = if (reducedMotion) {
                fadeIn(tween(140))
            } else {
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = LumeMotionTokens.expressiveSpatial()
                ) + fadeIn(animationSpec = LumeMotionTokens.gentleEffects())
            },
            exit = if (reducedMotion) {
                fadeOut(tween(100))
            } else {
                scaleOut(
                    targetScale = 0.96f,
                    animationSpec = LumeMotionTokens.fastSpatial()
                ) + fadeOut(animationSpec = tween(150))
            }
        ) {
            val activeRedirect = pendingStoreRedirect ?: lastRedirectRequest
            if (activeRedirect != null) {
                val spotlightOffersState by mainViewModel.offersState.collectAsStateWithLifecycle()
                val spotlightList = (spotlightOffersState as? UiState.Success)?.data.orEmpty()
                FrontMkStoreRedirectOverlay(
                    request = activeRedirect,
                    spotlightOffers = spotlightList,
                    onConfirmRedirect = {
                        val targetUrl = activeRedirect.targetUrl
                        pendingStoreRedirect = null
                        AffiliateUrlValidator.openSafeAffiliateLink(context, targetUrl)
                    },
                    onCancel = {
                        pendingStoreRedirect = null
                    }
                )
            }
        }
    }

    // Target-Price Alert Modal Bottom Sheet
    val targetOffer = alertSheetOffer
    if (targetOffer != null) {
        TargetPriceAlertSheetHost(
            offer = targetOffer,
            mainViewModel = mainViewModel,
            onDismiss = { alertSheetOffer = null }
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

@Composable
private fun SettingsOverlayHost(
    appPreferences: com.example.data.local.AppPreferences,
    notificationsGranted: Boolean,
    mainViewModel: MainAppViewModel,
    themeViewModel: ThemeViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val userProfile by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val remoteFlags by mainViewModel.remoteFlags.collectAsStateWithLifecycle()
    val mcpMirrorStatus by mainViewModel.mcpMirrorStatus.collectAsStateWithLifecycle()
    val mcpTestResult by mainViewModel.mcpTestResult.collectAsStateWithLifecycle()
    val isTestingMcp by mainViewModel.isTestingMcp.collectAsStateWithLifecycle()
    val defaultWorkerBaseUrl = remoteFlags.r2MediaWorkerUrl.ifBlank { BuildConfig.R2_MEDIA_WORKER_URL }

    SettingsScreen(
        appPreferences = appPreferences,
        userProfile = userProfile,
        notificationsPermitted = notificationsGranted,
        defaultWorkerBaseUrl = defaultWorkerBaseUrl,
        mcpMirrorStatus = mcpMirrorStatus,
        mcpTestResult = mcpTestResult,
        isTestingMcp = isTestingMcp,
        onBack = onBack,
        onRequestNotificationPermission = onRequestNotificationPermission,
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
        onSetRealtimeBackdropBlurEnabled = themeViewModel::setRealtimeBackdropBlurEnabled,
        onShowMessage = mainViewModel::emitSnackbarMessage,
        snackbarHostState = snackbarHostState
    )
}

@Composable
private fun AdminOverlayHost(
    appPreferences: com.example.data.local.AppPreferences,
    mainViewModel: MainAppViewModel,
    adminViewModel: AdminViewModel,
    themeViewModel: ThemeViewModel,
    onBack: () -> Unit
) {
    val isAdminUnlocked by adminViewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val isVerifyingPin by adminViewModel.isVerifyingPin.collectAsStateWithLifecycle()
    val pinError by adminViewModel.pinError.collectAsStateWithLifecycle()

    if (!isAdminUnlocked) {
        AdminPinGateScreen(
            isVerifying = isVerifyingPin,
            pinError = pinError,
            onSubmitPin = adminViewModel::submitAdminPin,
            onClearError = adminViewModel::clearPinError,
            onBack = onBack,
            themeMode = appPreferences.themeMode,
            accentPreset = appPreferences.accentPreset
        )
    } else {
        val adminOffers by adminViewModel.allOffers.collectAsStateWithLifecycle()
        val adminUsers by adminViewModel.allUsers.collectAsStateWithLifecycle()
        val adminOrders by adminViewModel.allOrders.collectAsStateWithLifecycle()
        val adminCampaigns by adminViewModel.allCampaigns.collectAsStateWithLifecycle()
        val adminCategories by adminViewModel.allCategories.collectAsStateWithLifecycle()
        val availableCategories by mainViewModel.availableCategories.collectAsStateWithLifecycle()
        val appCheckStatus by mainViewModel.appCheckStatus.collectAsStateWithLifecycle()
        val remoteConfigDiagnostics by mainViewModel.remoteConfigDiagnostics.collectAsStateWithLifecycle()
        val offlineCacheStats by mainViewModel.offlineCacheStats.collectAsStateWithLifecycle()
        val lastCacheSyncMillis by mainViewModel.lastCacheSyncMillis.collectAsStateWithLifecycle()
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
            onBack = onBack,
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
}

@Composable
private fun VitrineTabHost(
    isSignedIn: Boolean,
    deepLinkOffer: AffiliateOffer?,
    mainViewModel: MainAppViewModel,
    onRequireSignIn: (String, () -> Unit) -> Unit,
    onOpenAlertSheet: (AffiliateOffer) -> Unit,
    onRequestStoreRedirect: (FrontMkStoreRedirectRequest) -> Unit,
    onRequestSignIn: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onOpenMkIntelligence: (String?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mainViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mainViewModel.setVitrineForegroundActive(true)
                Lifecycle.Event.ON_PAUSE -> mainViewModel.setVitrineForegroundActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mainViewModel.setVitrineForegroundActive(false)
        }
    }

    val offersState by mainViewModel.offersState.collectAsStateWithLifecycle()
    val vitrineLastUpdatedMillis by mainViewModel.vitrineLastUpdatedMillis.collectAsStateWithLifecycle()
    val isVitrineRefreshing by mainViewModel.isVitrineRefreshing.collectAsStateWithLifecycle()
    val vitrinePagedOffers = mainViewModel.vitrinePagedOffers.collectAsLazyPagingItems()
    val isOfflineCacheMode by mainViewModel.isOfflineCacheMode.collectAsStateWithLifecycle()
    val remoteFlags by mainViewModel.remoteFlags.collectAsStateWithLifecycle()
    val userProfile by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val favoriteIds by mainViewModel.favoriteIds.collectAsStateWithLifecycle()
    val cartItemIds by mainViewModel.cartItemIds.collectAsStateWithLifecycle()
    val alertOfferIds by mainViewModel.alertOfferIds.collectAsStateWithLifecycle()
    val selectedHomePlatform by mainViewModel.selectedHomePlatform.collectAsStateWithLifecycle()
    val activeCampaigns by mainViewModel.activeCampaigns.collectAsStateWithLifecycle()
    val availableCategories by mainViewModel.availableCategories.collectAsStateWithLifecycle()
    val personalizedOffers by mainViewModel.personalizedOffers.collectAsStateWithLifecycle()
    val interestOrderedOffers by mainViewModel.interestOrderedVitrineOffers.collectAsStateWithLifecycle()
    val hasActiveInterestSignals by mainViewModel.hasActiveInterestSignals.collectAsStateWithLifecycle()
    val selectedInterestCategories by mainViewModel.selectedInterestCategories.collectAsStateWithLifecycle()
    val productAlerts by mainViewModel.productAlerts.collectAsStateWithLifecycle()
    val inspectedPriceHistory by mainViewModel.inspectedPriceHistory.collectAsStateWithLifecycle()
    val inspectedPriceStats by mainViewModel.inspectedPriceStats.collectAsStateWithLifecycle()
    val inspectedMarketContext by mainViewModel.inspectedMarketContext.collectAsStateWithLifecycle()
    // Collect ONLY the lightweight captured events counter so MK AI chat/streaming NEVER recomposes Vitrine
    val mkCapturedEventsCount by remember(mainViewModel) {
        mainViewModel.mkIntelligenceState
            .map { it.telemetry.totalCapturedEvents }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0L)

    val productAlertsByOfferId = remember(productAlerts) { productAlerts.associateBy { it.offerId } }

    VitrineScreen(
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
            onRequestStoreRedirect(
                FrontMkStoreRedirectRequest(
                    targetUrl = offer.affiliateUrl,
                    storeName = offer.platformEnum().displayName,
                    productTitle = offer.title,
                    promoPrice = offer.promoPrice,
                    discountPercent = offer.discountPercent,
                    imageUrl = offer.imageUrl,
                    platform = offer.platformEnum()
                )
            )
        },
        onAddToCart = { offer ->
            onRequireSignIn("Entre para adicionar itens ao carrinho.") {
                mainViewModel.onAddToCart(offer)
            }
        },
        onRegisterOrder = { offer ->
            onRequireSignIn("Entre para registrar e acompanhar pedidos.") {
                mainViewModel.onRegisterOrder(offer, isStoredCatalogOffer = true)
            }
        },
        onToggleFavorite = { offer ->
            onRequireSignIn("Entre para salvar favoritos.") {
                mainViewModel.onToggleFavorite(offer)
            }
        },
        onToggleAlert = onOpenAlertSheet,
        onTriggerAlertSync = {
            onRequireSignIn("Entre para ativar alertas de preço.") {
                mainViewModel.triggerImmediateAlertSync()
            }
        },
        onRequestSignIn = onRequestSignIn,
        onNavigateToSearch = onNavigateToSearch,
        availableCategories = availableCategories,
        personalizedOffers = personalizedOffers,
        interestOrderedOffers = interestOrderedOffers,
        hasActiveInterestSignals = hasActiveInterestSignals,
        selectedInterestCategories = selectedInterestCategories,
        onToggleInterestCategory = mainViewModel::toggleInterestCategory,
        onClearInterestCategories = mainViewModel::clearInterestCategories,
        productAlertsByOfferId = productAlertsByOfferId,
        inspectedPriceHistory = inspectedPriceHistory,
        inspectedPriceStats = inspectedPriceStats,
        inspectedMarketContext = inspectedMarketContext,
        onInspectOffer = mainViewModel::setInspectedOffer,
        onShareOffer = { offer -> OfferShareHelper.shareOffer(context, offer) },
        externalSelectedOffer = deepLinkOffer,
        onConsumeExternalOffer = mainViewModel::consumeDeepLinkOffer,
        mkCapturedEventsCount = mkCapturedEventsCount,
        onOpenMkIntelligence = onOpenMkIntelligence,
        lastUpdatedMillis = vitrineLastUpdatedMillis,
        isRefreshing = isVitrineRefreshing,
        onManualRefresh = { mainViewModel.refreshVitrineOffers(manual = true, reason = "pull_to_refresh") }
    )
}

@Composable
private fun MkIntelligenceTabHost(
    mainViewModel: MainAppViewModel,
    onRequireSignIn: (String, () -> Unit) -> Unit,
    onOpenAlertSheet: (AffiliateOffer) -> Unit,
    onRequestStoreRedirect: (FrontMkStoreRedirectRequest) -> Unit
) {
    val mkIntelligenceState by mainViewModel.mkIntelligenceState.collectAsStateWithLifecycle()
    val favoriteIds by mainViewModel.favoriteIds.collectAsStateWithLifecycle()
    val cartItemIds by mainViewModel.cartItemIds.collectAsStateWithLifecycle()
    val alertOfferIds by mainViewModel.alertOfferIds.collectAsStateWithLifecycle()

    MkIntelligenceScreen(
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
            onRequestStoreRedirect(
                FrontMkStoreRedirectRequest(
                    targetUrl = offer.affiliateUrl,
                    storeName = offer.platformEnum().displayName,
                    productTitle = offer.title,
                    promoPrice = offer.promoPrice,
                    discountPercent = offer.discountPercent,
                    imageUrl = offer.imageUrl,
                    platform = offer.platformEnum()
                )
            )
        },
        onToggleFavorite = { offer ->
            onRequireSignIn("Entre para salvar favoritos.") {
                mainViewModel.onToggleFavorite(offer)
            }
        },
        onAddToCart = { offer ->
            onRequireSignIn("Entre para adicionar itens ao carrinho.") {
                mainViewModel.onAddToCart(offer)
            }
        },
        onToggleAlert = onOpenAlertSheet,
        onCancelGeneration = mainViewModel::cancelMkActiveGeneration,
        onSelectReasoningDisplayMode = mainViewModel::selectMkReasoningDisplayMode,
        onSelectGeminiTransportMode = mainViewModel::selectMkGeminiTransportMode,
        onSubmitMessageFeedback = mainViewModel::submitMkMessageFeedback
    )
}

@Composable
private fun SearchTabHost(
    isSignedIn: Boolean,
    mainViewModel: MainAppViewModel,
    adminViewModel: AdminViewModel,
    onRequireSignIn: (String, () -> Unit) -> Unit,
    onOpenAlertSheet: (AffiliateOffer) -> Unit,
    onRequestStoreRedirect: (FrontMkStoreRedirectRequest) -> Unit
) {
    val context = LocalContext.current
    val searchFilters by mainViewModel.searchFilters.collectAsStateWithLifecycle()
    val filteredCatalogOffers by mainViewModel.filteredCatalogOffers.collectAsStateWithLifecycle()
    val searchPagedOffers = mainViewModel.searchPagedOffers.collectAsLazyPagingItems()
    val remoteFlags by mainViewModel.remoteFlags.collectAsStateWithLifecycle()
    val favoriteIds by mainViewModel.favoriteIds.collectAsStateWithLifecycle()
    val cartItemIds by mainViewModel.cartItemIds.collectAsStateWithLifecycle()
    val alertOfferIds by mainViewModel.alertOfferIds.collectAsStateWithLifecycle()
    val mlCategories by mainViewModel.mlCategories.collectAsStateWithLifecycle()
    val mlLiveState by mainViewModel.mlLiveState.collectAsStateWithLifecycle()
    val isAdminUnlocked by adminViewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val availableCategories by mainViewModel.availableCategories.collectAsStateWithLifecycle()
    val searchHistory by mainViewModel.searchHistory.collectAsStateWithLifecycle()
    val searchSuggestions by mainViewModel.searchSuggestions.collectAsStateWithLifecycle()
    val productAlerts by mainViewModel.productAlerts.collectAsStateWithLifecycle()
    val inspectedPriceHistory by mainViewModel.inspectedPriceHistory.collectAsStateWithLifecycle()
    val inspectedPriceStats by mainViewModel.inspectedPriceStats.collectAsStateWithLifecycle()
    val inspectedMarketContext by mainViewModel.inspectedMarketContext.collectAsStateWithLifecycle()

    val productAlertsByOfferId = remember(productAlerts) { productAlerts.associateBy { it.offerId } }

    SearchScreen(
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
            onRequestStoreRedirect(
                FrontMkStoreRedirectRequest(
                    targetUrl = offer.affiliateUrl,
                    storeName = offer.platformEnum().displayName,
                    productTitle = offer.title,
                    promoPrice = offer.promoPrice,
                    discountPercent = offer.discountPercent,
                    imageUrl = offer.imageUrl,
                    platform = offer.platformEnum()
                )
            )
        },
        onAddToCart = { offer ->
            onRequireSignIn("Entre para adicionar itens ao carrinho.") {
                mainViewModel.onAddToCart(offer)
            }
        },
        onRegisterOrder = { offer ->
            onRequireSignIn("Entre para registrar e acompanhar pedidos.") {
                mainViewModel.onRegisterOrder(offer, isStoredCatalogOffer = true)
            }
        },
        onToggleFavorite = { offer ->
            onRequireSignIn("Entre para salvar favoritos.") {
                mainViewModel.onToggleFavorite(offer)
            }
        },
        onToggleAlert = onOpenAlertSheet,
        onOpenMercadoLivreItem = { item ->
            val asOffer = item.toAffiliateOffer()
            if (isSignedIn) {
                mainViewModel.onTrackAffiliateClick(asOffer, isStoredCatalogOffer = false)
            }
            onRequestStoreRedirect(
                FrontMkStoreRedirectRequest(
                    targetUrl = item.permalink,
                    storeName = AffiliatePlatform.MERCADO_LIVRE.displayName,
                    productTitle = item.title,
                    promoPrice = item.price,
                    discountPercent = item.discountPercent.toLong(),
                    imageUrl = item.thumbnailUrl,
                    platform = AffiliatePlatform.MERCADO_LIVRE
                )
            )
        },
        onToggleFavoriteMlItem = { item ->
            onRequireSignIn("Entre para salvar favoritos.") {
                mainViewModel.onToggleFavorite(item.toAffiliateOffer())
            }
        },
        onAddToCartMlItem = { item ->
            onRequireSignIn("Entre para adicionar itens ao carrinho.") {
                mainViewModel.onAddToCart(item.toAffiliateOffer())
            }
        },
        onToggleAlertMlItem = { item ->
            onOpenAlertSheet(item.toAffiliateOffer())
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
}

@Composable
private fun SavedTabHost(
    isSignedIn: Boolean,
    mainViewModel: MainAppViewModel,
    onAuthSuccess: () -> Unit,
    onExploreDeals: () -> Unit,
    onOpenAlertSheet: (AffiliateOffer) -> Unit,
    onRequestStoreRedirect: (FrontMkStoreRedirectRequest) -> Unit
) {
    val favorites by mainViewModel.favorites.collectAsStateWithLifecycle()
    val cartItems by mainViewModel.cartItems.collectAsStateWithLifecycle()
    val productAlerts by mainViewModel.productAlerts.collectAsStateWithLifecycle()
    val historyEntries by mainViewModel.historyEntries.collectAsStateWithLifecycle()
    val userOrders by mainViewModel.userOrders.collectAsStateWithLifecycle()
    val isOfflineCacheMode by mainViewModel.isOfflineCacheMode.collectAsStateWithLifecycle()
    val offersState by mainViewModel.offersState.collectAsStateWithLifecycle()
    val liveOffersById = remember(offersState) {
        (offersState as? UiState.Success)?.data.orEmpty().associateBy { it.id }
    }

    SavedAndOrdersScreen(
        isSignedIn = isSignedIn,
        favorites = favorites,
        cartItems = cartItems,
        productAlerts = productAlerts,
        historyEntries = historyEntries,
        orders = userOrders,
        onAuthSuccess = onAuthSuccess,
        onOpenUrl = { url ->
            val detected = LinkPhotoExtractor.detectPlatform(url)
            onRequestStoreRedirect(
                FrontMkStoreRedirectRequest(
                    targetUrl = url,
                    storeName = detected?.displayName ?: "Loja Parceira",
                    platform = detected
                )
            )
        },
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
        onRemoveProductAlert = { alert -> mainViewModel.onRemoveProductAlert(alert.offerId) },
        onDeleteHistory = mainViewModel::onDeleteHistory,
        onCancelOrder = mainViewModel::onCancelOrder,
        onExploreDeals = onExploreDeals,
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
            onOpenAlertSheet(liveOffer)
        }
    )
}

@Composable
private fun ProfileTabHost(
    isSignedIn: Boolean,
    userEmail: String,
    userDisplayName: String,
    userPhotoUrl: String?,
    appPreferences: com.example.data.local.AppPreferences,
    notificationsGranted: Boolean,
    mainViewModel: MainAppViewModel,
    adminViewModel: AdminViewModel,
    themeViewModel: ThemeViewModel,
    onAuthSuccess: () -> Unit,
    onRequireSignIn: (String, () -> Unit) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    val userProfile by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val isAdminUnlocked by adminViewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val availableCategories by mainViewModel.availableCategories.collectAsStateWithLifecycle()
    val selectedInterestCategories by mainViewModel.selectedInterestCategories.collectAsStateWithLifecycle()
    val isUploadingProfilePhoto by mainViewModel.isUploadingProfilePhoto.collectAsStateWithLifecycle()

    ProfileScreen(
        isSignedIn = isSignedIn,
        userProfile = userProfile,
        userEmail = userEmail,
        userDisplayName = userDisplayName,
        userPhotoUrl = userPhotoUrl,
        appPreferences = appPreferences,
        isAdminUnlocked = isAdminUnlocked,
        notificationsPermitted = notificationsGranted,
        onAuthSuccess = onAuthSuccess,
        onSetThemeMode = themeViewModel::setThemeMode,
        onSetAccentPreset = themeViewModel::setAccentPreset,
        onUpdateAlertPreferences = { flash, orders, promos ->
            onRequireSignIn("Entre para salvar preferências de alerta.") {
                mainViewModel.onUpdateAlertPreferences(flash, orders, promos)
            }
        },
        onRequestNotificationPermission = onRequestNotificationPermission,
        onOpenAdminPanel = onOpenAdminPanel,
        onOpenSettings = onOpenSettings,
        onSignOut = onSignOut,
        availableCategories = availableCategories,
        selectedInterestCategories = selectedInterestCategories,
        onToggleInterestCategory = mainViewModel::toggleInterestCategory,
        isUploadingProfilePhoto = isUploadingProfilePhoto,
        onUploadProfilePhoto = mainViewModel::uploadProfilePhoto
    )
}

@Composable
private fun TargetPriceAlertSheetHost(
    offer: AffiliateOffer,
    mainViewModel: MainAppViewModel,
    onDismiss: () -> Unit
) {
    val productAlerts by mainViewModel.productAlerts.collectAsStateWithLifecycle()
    val alertKey = remember(offer.id, offer.externalId) {
        offer.id.ifBlank { offer.externalId }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
    }
    val existingAlert = remember(productAlerts, alertKey) {
        productAlerts.firstOrNull { it.offerId == alertKey }
    }

    TargetPriceAlertSheet(
        offer = offer,
        existingAlert = existingAlert,
        onDismiss = onDismiss,
        onSaveAlert = { targetPrice, notifyDrop, notifyFlash, notifyLowStock ->
            mainViewModel.onSaveTargetPriceAlert(
                offer = offer,
                targetPrice = targetPrice,
                notifyPriceDrop = notifyDrop,
                notifyFlashDeal = notifyFlash,
                notifyLowStock = notifyLowStock
            )
            onDismiss()
        },
        onRemoveAlert = {
            mainViewModel.onRemoveProductAlert(alertKey)
            onDismiss()
        }
    )
}
