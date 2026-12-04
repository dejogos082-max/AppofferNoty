package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsLoadOptions
import com.unity3d.ads.UnityAdsShowOptions
import com.unity3d.services.banners.BannerErrorInfo
import com.unity3d.services.banners.BannerView
import com.unity3d.services.banners.UnityBannerSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Public client-side configuration for the FrontMK Ads integration.
 * Uses [BuildConfig.DEBUG] automatically so debug builds stay in test mode
 * and release builds serve real ads with zero manual toggles.
 */
object FrontMkAdConfig {
    val projectId: String = BuildConfig.FRONTMK_AD_PROJECT_ID
    val gameId: String = BuildConfig.FRONTMK_AD_GAME_ID
    val bannerPlacementId: String = BuildConfig.FRONTMK_AD_BANNER_ID
    val interstitialPlacementId: String = BuildConfig.FRONTMK_AD_INTERSTITIAL_ID
    val rewardedPlacementId: String = BuildConfig.FRONTMK_AD_REWARDED_ID
    val isTestMode: Boolean = resolveTestMode(isDebugBuild = BuildConfig.DEBUG)

    const val BANNER_WIDTH_DP: Int = 320
    const val BANNER_HEIGHT_DP: Int = 50
    const val DEFAULT_INTERSTITIAL_COOLDOWN_MS: Long = 90_000L

    fun resolveTestMode(
        isDebugBuild: Boolean,
        forceTestOverride: Boolean? = null
    ): Boolean = forceTestOverride ?: isDebugBuild

    fun canShowInterstitial(
        lastShownAtMs: Long,
        nowMs: Long,
        cooldownMs: Long = DEFAULT_INTERSTITIAL_COOLDOWN_MS
    ): Boolean {
        if (lastShownAtMs <= 0L) return true
        val elapsed = nowMs - lastShownAtMs
        return elapsed >= cooldownMs.coerceAtLeast(0L)
    }
}

enum class FrontMkAdInitState {
    IDLE,
    INITIALIZING,
    READY,
    FAILED
}

enum class FrontMkAdLoadState {
    IDLE,
    LOADING,
    LOADED,
    FAILED
}

/**
 * Centralized FrontMK Ads SDK manager providing:
 * - Safe, idempotent global initialization on app startup.
 * - Discreet Banner creation (`Banner_Android`, 320x50) for the 5-second redirect countdown.
 * - Full Interstitial (`Interstitial_Android`) preload/show with frequency cooldown guard.
 * - Full Rewarded (`Rewarded_Android`) preload/show with verified completion callback.
 */
object FrontMkAdNetworkManager {
    private const val TAG = "FrontMkAds"

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _initState = MutableStateFlow(FrontMkAdInitState.IDLE)
    val initState: StateFlow<FrontMkAdInitState> = _initState.asStateFlow()

    private val _interstitialState = MutableStateFlow(FrontMkAdLoadState.IDLE)
    val interstitialState: StateFlow<FrontMkAdLoadState> = _interstitialState.asStateFlow()

    private val _rewardedState = MutableStateFlow(FrontMkAdLoadState.IDLE)
    val rewardedState: StateFlow<FrontMkAdLoadState> = _rewardedState.asStateFlow()

    @Volatile
    private var lastInterstitialShownAtMs: Long = 0L

    /**
     * Initializes the Ads SDK safely and asynchronously on the application context.
     * Calling this multiple times is a safe no-op once initialization is in flight or complete.
     */
    fun initialize(context: Context) {
        val current = _initState.value
        if (current == FrontMkAdInitState.INITIALIZING || current == FrontMkAdInitState.READY) {
            return
        }
        val appContext = context.applicationContext
        val gameId = FrontMkAdConfig.gameId.trim()
        if (gameId.isEmpty()) {
            _initState.value = FrontMkAdInitState.FAILED
            return
        }
        if (runCatching { UnityAds.isInitialized }.getOrDefault(false)) {
            _initState.value = FrontMkAdInitState.READY
            return
        }

        _initState.value = FrontMkAdInitState.INITIALIZING
        runCatching {
            UnityAds.initialize(
                appContext,
                gameId,
                FrontMkAdConfig.isTestMode,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        _initState.value = FrontMkAdInitState.READY
                        Log.i(
                            TAG,
                            "FrontMK Ads SDK ready (projectId=${FrontMkAdConfig.projectId}, testMode=${FrontMkAdConfig.isTestMode})"
                        )
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError?,
                        message: String?
                    ) {
                        _initState.value = FrontMkAdInitState.FAILED
                        Log.w(TAG, "FrontMK Ads SDK init failed: $error — $message")
                    }
                }
            )
        }.onFailure { throwable ->
            _initState.value = FrontMkAdInitState.FAILED
            Log.w(TAG, "FrontMK Ads SDK init exception", throwable)
        }
    }

    /**
     * Creates and begins loading a standard 320x50 [BannerView] bound to [activity].
     * Caller MUST invoke [BannerView.destroy] when leaving the screen/composition.
     */
    fun createAndLoadBanner(
        activity: Activity,
        placementId: String = FrontMkAdConfig.bannerPlacementId,
        onLoaded: () -> Unit,
        onFailed: (String) -> Unit,
        onClicked: () -> Unit = {}
    ): BannerView? {
        if (_initState.value != FrontMkAdInitState.READY &&
            !runCatching { UnityAds.isInitialized }.getOrDefault(false)
        ) {
            onFailed("SDK not initialized yet")
            return null
        }

        return runCatching {
            BannerView(
                activity,
                placementId,
                UnityBannerSize(FrontMkAdConfig.BANNER_WIDTH_DP, FrontMkAdConfig.BANNER_HEIGHT_DP)
            ).apply {
                listener = object : BannerView.Listener() {
                    override fun onBannerLoaded(bannerAdView: BannerView?) {
                        postToMain(onLoaded)
                    }

                    override fun onBannerFailedToLoad(
                        bannerAdView: BannerView?,
                        errorInfo: BannerErrorInfo?
                    ) {
                        val reason = errorInfo?.errorMessage ?: "Banner unavailable"
                        Log.d(TAG, "Banner failed ($placementId): $reason")
                        postToMain { onFailed(reason) }
                    }

                    override fun onBannerClick(bannerAdView: BannerView?) {
                        postToMain(onClicked)
                    }

                    override fun onBannerLeftApplication(bannerAdView: BannerView?) {
                        Log.d(TAG, "Banner opened external destination ($placementId)")
                    }
                }
                load()
            }
        }.onFailure { throwable ->
            Log.w(TAG, "Failed to create BannerView ($placementId)", throwable)
            postToMain { onFailed(throwable.message ?: "Banner creation error") }
        }.getOrNull()
    }

    /**
     * Preloads the configured Interstitial placement (`Interstitial_Android`) for instant display
     * whenever the app decides to enable interstitial transitions in the future.
     */
    fun preloadInterstitial(placementId: String = FrontMkAdConfig.interstitialPlacementId) {
        if (_initState.value != FrontMkAdInitState.READY) return
        if (_interstitialState.value == FrontMkAdLoadState.LOADING ||
            _interstitialState.value == FrontMkAdLoadState.LOADED
        ) {
            return
        }
        _interstitialState.value = FrontMkAdLoadState.LOADING
        runCatching {
            UnityAds.load(
                placementId,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(loadedPlacementId: String?) {
                        _interstitialState.value = FrontMkAdLoadState.LOADED
                    }

                    override fun onUnityAdsFailedToLoad(
                        failedPlacementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        _interstitialState.value = FrontMkAdLoadState.FAILED
                        Log.d(TAG, "Interstitial load failed ($failedPlacementId): $error — $message")
                    }
                }
            )
        }.onFailure {
            _interstitialState.value = FrontMkAdLoadState.FAILED
        }
    }

    /**
     * Displays a preloaded Interstitial ad if ready and outside cooldown.
     * Never blocks the caller: if unavailable, immediately calls [onFinished]`(false)`.
     */
    fun showInterstitial(
        activity: Activity,
        placementId: String = FrontMkAdConfig.interstitialPlacementId,
        enforceCooldown: Boolean = true,
        onFinished: (shown: Boolean) -> Unit = {}
    ) {
        val now = System.currentTimeMillis()
        val cooldownAllowed = !enforceCooldown ||
            FrontMkAdConfig.canShowInterstitial(lastInterstitialShownAtMs, now)

        if (_initState.value != FrontMkAdInitState.READY ||
            _interstitialState.value != FrontMkAdLoadState.LOADED ||
            !cooldownAllowed
        ) {
            if (_initState.value == FrontMkAdInitState.READY &&
                _interstitialState.value != FrontMkAdLoadState.LOADING
            ) {
                preloadInterstitial(placementId)
            }
            postToMain { onFinished(false) }
            return
        }

        _interstitialState.value = FrontMkAdLoadState.IDLE
        runCatching {
            UnityAds.show(
                activity,
                placementId,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowFailure(
                        adUnitId: String?,
                        error: UnityAds.UnityAdsShowError?,
                        message: String?
                    ) {
                        Log.d(TAG, "Interstitial show failed ($adUnitId): $error — $message")
                        postToMain { onFinished(false) }
                    }

                    override fun onUnityAdsShowStart(adUnitId: String?) {
                        lastInterstitialShownAtMs = System.currentTimeMillis()
                    }

                    override fun onUnityAdsShowClick(adUnitId: String?) = Unit

                    override fun onUnityAdsShowComplete(
                        adUnitId: String?,
                        state: UnityAds.UnityAdsShowCompletionState?
                    ) {
                        postToMain { onFinished(true) }
                    }
                }
            )
        }.onFailure {
            postToMain { onFinished(false) }
        }
    }

    /**
     * Preloads the configured Rewarded placement (`Rewarded_Android`).
     */
    fun preloadRewarded(placementId: String = FrontMkAdConfig.rewardedPlacementId) {
        if (_initState.value != FrontMkAdInitState.READY) return
        if (_rewardedState.value == FrontMkAdLoadState.LOADING ||
            _rewardedState.value == FrontMkAdLoadState.LOADED
        ) {
            return
        }
        _rewardedState.value = FrontMkAdLoadState.LOADING
        runCatching {
            UnityAds.load(
                placementId,
                UnityAdsLoadOptions(),
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(loadedPlacementId: String?) {
                        _rewardedState.value = FrontMkAdLoadState.LOADED
                    }

                    override fun onUnityAdsFailedToLoad(
                        failedPlacementId: String?,
                        error: UnityAds.UnityAdsLoadError?,
                        message: String?
                    ) {
                        _rewardedState.value = FrontMkAdLoadState.FAILED
                        Log.d(TAG, "Rewarded load failed ($failedPlacementId): $error — $message")
                    }
                }
            )
        }.onFailure {
            _rewardedState.value = FrontMkAdLoadState.FAILED
        }
    }

    /**
     * Displays a preloaded Rewarded ad and invokes [onRewardEarned] strictly when
     * the playback completes with [UnityAds.UnityAdsShowCompletionState.COMPLETED].
     */
    fun showRewarded(
        activity: Activity,
        placementId: String = FrontMkAdConfig.rewardedPlacementId,
        onRewardEarned: () -> Unit,
        onClosed: (completed: Boolean) -> Unit = {}
    ) {
        if (_initState.value != FrontMkAdInitState.READY ||
            _rewardedState.value != FrontMkAdLoadState.LOADED
        ) {
            if (_initState.value == FrontMkAdInitState.READY &&
                _rewardedState.value != FrontMkAdLoadState.LOADING
            ) {
                preloadRewarded(placementId)
            }
            postToMain { onClosed(false) }
            return
        }

        _rewardedState.value = FrontMkAdLoadState.IDLE
        runCatching {
            UnityAds.show(
                activity,
                placementId,
                UnityAdsShowOptions(),
                object : IUnityAdsShowListener {
                    override fun onUnityAdsShowFailure(
                        adUnitId: String?,
                        error: UnityAds.UnityAdsShowError?,
                        message: String?
                    ) {
                        Log.d(TAG, "Rewarded show failed ($adUnitId): $error — $message")
                        postToMain { onClosed(false) }
                    }

                    override fun onUnityAdsShowStart(adUnitId: String?) = Unit

                    override fun onUnityAdsShowClick(adUnitId: String?) = Unit

                    override fun onUnityAdsShowComplete(
                        adUnitId: String?,
                        state: UnityAds.UnityAdsShowCompletionState?
                    ) {
                        val completed = state == UnityAds.UnityAdsShowCompletionState.COMPLETED
                        postToMain {
                            if (completed) onRewardEarned()
                            onClosed(completed)
                        }
                    }
                }
            )
        }.onFailure {
            postToMain { onClosed(false) }
        }
    }

    private fun postToMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
