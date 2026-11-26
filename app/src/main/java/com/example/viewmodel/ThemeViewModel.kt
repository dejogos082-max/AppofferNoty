package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.ThemePreferencesRepository
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val prefsRepository: ThemePreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = prefsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppPreferences()
        )

    fun setThemeMode(mode: LumeThemeMode) {
        viewModelScope.launch {
            prefsRepository.setThemeMode(mode)
        }
    }

    fun setAccentPreset(preset: LumeAccentPreset) {
        viewModelScope.launch {
            prefsRepository.setAccentPreset(preset)
        }
    }

    fun setMercadoLivreToken(token: String) {
        viewModelScope.launch {
            prefsRepository.setMercadoLivreToken(token)
        }
    }
}
