package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.core.model.RemoteConfigDiagnostics
import com.example.core.model.RemoteFeatureFlags
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteConfigRepository @Inject constructor(
    private val remoteConfig: FirebaseRemoteConfig
) {
    private val defaults = RemoteFeatureFlags()

    private val _diagnostics = MutableStateFlow(
        RemoteConfigDiagnostics(
            flags = defaults,
            sourceLabel = "Padrão local embutido"
        )
    )
    val diagnostics: StateFlow<RemoteConfigDiagnostics> = _diagnostics.asStateFlow()

    private val _flags = MutableStateFlow(defaults)
    val flags: StateFlow<RemoteFeatureFlags> = _flags.asStateFlow()

    init {
        configureDefaults()
    }

    private fun configureDefaults() {
        runCatching {
            val settings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = if (BuildConfig.DEBUG) 30L else 3600L
                fetchTimeoutInSeconds = 12L
            }
            remoteConfig.setConfigSettingsAsync(settings)
            remoteConfig.setDefaultsAsync(
                mapOf(
                    KEY_FLASH_BANNER_ENABLED to defaults.flashBannerEnabled,
                    KEY_FLASH_BANNER_HEADLINE to defaults.flashBannerHeadline,
                    KEY_ML_LIVE_SEARCH_ENABLED to defaults.mlLiveSearchEnabled,
                    KEY_PAGING_PAGE_SIZE to defaults.pagingPageSize.toLong(),
                    KEY_HOT_DEAL_MIN_DISCOUNT to defaults.hotDealMinDiscount.toLong(),
                    KEY_SYNC_INTERVAL_MINUTES to defaults.syncIntervalMinutes,
                    KEY_RIVE_BADGE_URL to defaults.riveBadgeUrl,
                    KEY_R2_MEDIA_WORKER_URL to defaults.r2MediaWorkerUrl
                )
            )
            publishCurrentSnapshot(sourceLabel = "Padrão local + cache RC", error = null)
        }.onFailure { err ->
            Log.d(TAG, "Remote Config default setup fallback: ${err.message}")
        }
    }

    suspend fun fetchAndActivate(): Result<RemoteFeatureFlags> {
        _diagnostics.update { it.copy(isRefreshing = true, lastError = null) }
        return try {
            val activated = remoteConfig.fetchAndActivate().await()
            val label = if (activated) "Sincronizado da nuvem Firebase" else "Cache Remote Config atualizado"
            val updated = publishCurrentSnapshot(sourceLabel = label, error = null)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Remote Config offline fallback (${e.javaClass.simpleName}): using safe defaults")
            publishCurrentSnapshot(
                sourceLabel = "Offline — usando padrões seguros",
                error = null
            )
            Result.failure(e)
        }
    }

    private fun publishCurrentSnapshot(sourceLabel: String, error: String?): RemoteFeatureFlags {
        val parsed = RemoteFeatureFlags(
            flashBannerEnabled = remoteConfig.getBoolean(KEY_FLASH_BANNER_ENABLED),
            flashBannerHeadline = remoteConfig.getString(KEY_FLASH_BANNER_HEADLINE)
                .ifBlank { defaults.flashBannerHeadline },
            mlLiveSearchEnabled = remoteConfig.getBoolean(KEY_ML_LIVE_SEARCH_ENABLED),
            pagingPageSize = remoteConfig.getLong(KEY_PAGING_PAGE_SIZE).toInt().coerceIn(6, 40),
            hotDealMinDiscount = remoteConfig.getLong(KEY_HOT_DEAL_MIN_DISCOUNT).toInt().coerceIn(5, 80),
            syncIntervalMinutes = remoteConfig.getLong(KEY_SYNC_INTERVAL_MINUTES).coerceIn(15L, 240L),
            riveBadgeUrl = remoteConfig.getString(KEY_RIVE_BADGE_URL).trim(),
            r2MediaWorkerUrl = remoteConfig.getString(KEY_R2_MEDIA_WORKER_URL).trim()
        )
        _flags.value = parsed
        _diagnostics.value = RemoteConfigDiagnostics(
            flags = parsed,
            sourceLabel = sourceLabel,
            lastFetchMillis = remoteConfig.info.fetchTimeMillis.coerceAtLeast(0L),
            isRefreshing = false,
            lastError = error
        )
        return parsed
    }

    companion object {
        private const val TAG = "RemoteConfigRepo"
        const val KEY_FLASH_BANNER_ENABLED = "flash_banner_enabled"
        const val KEY_FLASH_BANNER_HEADLINE = "flash_banner_headline"
        const val KEY_ML_LIVE_SEARCH_ENABLED = "ml_live_search_enabled"
        const val KEY_PAGING_PAGE_SIZE = "paging_page_size"
        const val KEY_HOT_DEAL_MIN_DISCOUNT = "hot_deal_min_discount"
        const val KEY_SYNC_INTERVAL_MINUTES = "sync_interval_minutes"
        const val KEY_RIVE_BADGE_URL = "rive_badge_url"
        const val KEY_R2_MEDIA_WORKER_URL = "r2_media_worker_url"
    }
}
