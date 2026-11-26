package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppPreferences(
    val themeMode: LumeThemeMode = LumeThemeMode.SYSTEM,
    val accentPreset: LumeAccentPreset = LumeAccentPreset.CORAL,
    val mercadoLivreBearerToken: String = "",
    val lastNotifiedTimestampMillis: Long = 0L,
    val guestInterestCategories: Set<String> = emptySet()
)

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
    }

    val preferencesFlow: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val mode = LumeThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] }
            ?: LumeThemeMode.SYSTEM
        val accent = LumeAccentPreset.entries.firstOrNull { it.name == prefs[Keys.ACCENT_PRESET] }
            ?: LumeAccentPreset.CORAL
        AppPreferences(
            themeMode = mode,
            accentPreset = accent,
            mercadoLivreBearerToken = prefs[Keys.ML_TOKEN].orEmpty(),
            lastNotifiedTimestampMillis = prefs[Keys.LAST_NOTIFIED_MS] ?: 0L,
            guestInterestCategories = prefs[Keys.GUEST_INTERESTS].orEmpty()
        )
    }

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
}
