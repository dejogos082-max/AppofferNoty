package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class NotificationFrequency(
    val label: String,
    val description: String,
    val minCooldownMillis: Long,
    val urgentOnly: Boolean = false
) {
    REALTIME(
        label = "Tempo real",
        description = "Receber avisos assim que surgirem",
        minCooldownMillis = 0L
    ),
    EVERY_3_HOURS(
        label = "A cada 3h",
        description = "Agrupa alertas com intervalo mínimo de 3 horas",
        minCooldownMillis = 3L * 60L * 60L * 1000L
    ),
    DAILY_DIGEST(
        label = "Resumo diário",
        description = "Um aviso consolidado por dia",
        minCooldownMillis = 20L * 60L * 60L * 1000L
    ),
    URGENT_ONLY(
        label = "Só urgentes",
        description = "Apenas quedas de preço e ofertas relâmpago",
        minCooldownMillis = 0L,
        urgentOnly = true
    );

    companion object {
        fun fromStoredName(raw: String?): NotificationFrequency =
            entries.firstOrNull { it.name == raw } ?: REALTIME
    }
}

data class AppPreferences(
    val themeMode: LumeThemeMode = LumeThemeMode.PURE_WHITE_MINIMAL,
    val accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL,
    val mercadoLivreBearerToken: String = "",
    val lastNotifiedTimestampMillis: Long = 0L,
    val guestInterestCategories: Set<String> = emptySet(),
    // Notification settings
    val notificationsMasterEnabled: Boolean = true,
    val notificationFrequency: NotificationFrequency = NotificationFrequency.REALTIME,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7,
    val priceDropAlertsEnabled: Boolean = true,
    // Privacy ID explicit opt-in consent
    val privacyIdConsentGranted: Boolean = false,
    val privacyAnonymousId: String = "",
    // Open MCP connection settings
    val publicMcpServerUrl: String = "",
    val localMcpMirrorEnabled: Boolean = false,
    // Visual performance mode (false = Modo Fluido GPU 60+ FPS default, true = Blur Total em Tempo Real)
    val realtimeBackdropBlurEnabled: Boolean = false
) {
    /**
     * Checks whether a given 24-hour clock hour falls inside the configured quiet hours window.
     * Supports overnight windows (e.g. 22h -> 07h) and daytime windows (e.g. 13h -> 15h).
     */
    fun isWithinQuietHours(currentHour24: Int): Boolean {
        if (!quietHoursEnabled) return false
        val h = currentHour24.coerceIn(0, 23)
        val start = quietStartHour.coerceIn(0, 23)
        val end = quietEndHour.coerceIn(0, 23)
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            h >= start || h < end
        }
    }

    /**
     * Pure gate deciding whether a notification can be dispatched right now according to
     * master switch, quiet hours, frequency cooldown, and urgency mode.
     */
    fun shouldDispatchNotification(
        isUrgent: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        currentHour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean {
        if (!notificationsMasterEnabled) return false
        if (isWithinQuietHours(currentHour24)) return false
        if (notificationFrequency.urgentOnly && !isUrgent) return false
        val cooldown = notificationFrequency.minCooldownMillis
        if (cooldown > 0L && lastNotifiedTimestampMillis > 0L) {
            if ((nowMillis - lastNotifiedTimestampMillis) < cooldown) return false
        }
        return true
    }

    fun maskedPrivacyId(): String {
        if (!privacyIdConsentGranted || privacyAnonymousId.isBlank()) return "Coleta desativada"
        return if (privacyAnonymousId.length > 14) {
            "${privacyAnonymousId.take(9)}…${privacyAnonymousId.takeLast(4)}"
        } else {
            privacyAnonymousId
        }
    }
}

@Singleton
class ThemePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val ML_TOKEN = stringPreferencesKey("ml_bearer_token")
        val LAST_NOTIFIED_MS = longPreferencesKey("last_notified_ms")
        val GUEST_INTERESTS = stringSetPreferencesKey("guest_interest_categories")
        val NOTIF_MASTER = booleanPreferencesKey("notif_master_enabled")
        val NOTIF_FREQUENCY = stringPreferencesKey("notif_frequency")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val PRICE_DROP_ALERTS = booleanPreferencesKey("price_drop_alerts_enabled")
        val PRIVACY_ID_CONSENT = booleanPreferencesKey("privacy_id_consent_granted")
        val PRIVACY_ANONYMOUS_ID = stringPreferencesKey("privacy_anonymous_id")
        val PUBLIC_MCP_URL = stringPreferencesKey("public_mcp_server_url")
        val LOCAL_MCP_MIRROR = booleanPreferencesKey("local_mcp_mirror_enabled")
        val REALTIME_BACKDROP_BLUR = booleanPreferencesKey("realtime_backdrop_blur_enabled")
    }

    val preferencesFlow: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val mode = LumeThemeMode.fromStoredName(prefs[Keys.THEME_MODE])
        val accent = LumeAccentPreset.entries.firstOrNull { it.name == prefs[Keys.ACCENT_PRESET] }
            ?: LumeAccentPreset.CORAL
        AppPreferences(
            themeMode = mode,
            accentPreset = accent,
            mercadoLivreBearerToken = prefs[Keys.ML_TOKEN].orEmpty(),
            lastNotifiedTimestampMillis = prefs[Keys.LAST_NOTIFIED_MS] ?: 0L,
            guestInterestCategories = prefs[Keys.GUEST_INTERESTS].orEmpty(),
            notificationsMasterEnabled = prefs[Keys.NOTIF_MASTER] ?: true,
            notificationFrequency = NotificationFrequency.fromStoredName(prefs[Keys.NOTIF_FREQUENCY]),
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartHour = (prefs[Keys.QUIET_START_HOUR] ?: 22).coerceIn(0, 23),
            quietEndHour = (prefs[Keys.QUIET_END_HOUR] ?: 7).coerceIn(0, 23),
            priceDropAlertsEnabled = prefs[Keys.PRICE_DROP_ALERTS] ?: true,
            privacyIdConsentGranted = prefs[Keys.PRIVACY_ID_CONSENT] ?: false,
            privacyAnonymousId = prefs[Keys.PRIVACY_ANONYMOUS_ID].orEmpty(),
            publicMcpServerUrl = prefs[Keys.PUBLIC_MCP_URL].orEmpty(),
            localMcpMirrorEnabled = prefs[Keys.LOCAL_MCP_MIRROR] ?: false,
            realtimeBackdropBlurEnabled = prefs[Keys.REALTIME_BACKDROP_BLUR] ?: false
        )
    }

    suspend fun getPreferencesOnce(): AppPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: LumeThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(accent: LumeAccentPreset) {
        dataStore.edit { it[Keys.ACCENT_PRESET] = accent.name }
    }

    suspend fun setMercadoLivreToken(token: String) {
        dataStore.edit { it[Keys.ML_TOKEN] = token.trim() }
    }

    suspend fun getMercadoLivreToken(): String =
        dataStore.data.first()[Keys.ML_TOKEN].orEmpty()

    suspend fun getLastNotifiedMillis(): Long =
        dataStore.data.first()[Keys.LAST_NOTIFIED_MS] ?: 0L

    suspend fun updateLastNotifiedMillis(millis: Long) {
        dataStore.edit { it[Keys.LAST_NOTIFIED_MS] = millis }
    }

    suspend fun setGuestInterestCategories(categories: Set<String>) {
        dataStore.edit { it[Keys.GUEST_INTERESTS] = categories.take(12).toSet() }
    }

    suspend fun setNotificationsMasterEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_MASTER] = enabled }
    }

    suspend fun setNotificationFrequency(frequency: NotificationFrequency) {
        dataStore.edit { it[Keys.NOTIF_FREQUENCY] = frequency.name }
    }

    suspend fun setQuietHours(enabled: Boolean, startHour: Int, endHour: Int) {
        dataStore.edit {
            it[Keys.QUIET_HOURS_ENABLED] = enabled
            it[Keys.QUIET_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_END_HOUR] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setPriceDropAlertsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PRICE_DROP_ALERTS] = enabled }
    }

    suspend fun setPrivacyIdConsent(granted: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.PRIVACY_ID_CONSENT] = granted
            if (granted) {
                if (prefs[Keys.PRIVACY_ANONYMOUS_ID].isNullOrBlank()) {
                    prefs[Keys.PRIVACY_ANONYMOUS_ID] = "mkid_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                }
            } else {
                prefs.remove(Keys.PRIVACY_ANONYMOUS_ID)
            }
        }
    }

    suspend fun regeneratePrivacyId() {
        dataStore.edit { prefs ->
            if (prefs[Keys.PRIVACY_ID_CONSENT] == true) {
                prefs[Keys.PRIVACY_ANONYMOUS_ID] = "mkid_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            }
        }
    }

    suspend fun setPublicMcpServerUrl(url: String) {
        dataStore.edit { it[Keys.PUBLIC_MCP_URL] = url.trim().trimEnd('/') }
    }

    suspend fun setLocalMcpMirrorEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCAL_MCP_MIRROR] = enabled }
    }

    suspend fun setRealtimeBackdropBlurEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.REALTIME_BACKDROP_BLUR] = enabled }
    }
}
