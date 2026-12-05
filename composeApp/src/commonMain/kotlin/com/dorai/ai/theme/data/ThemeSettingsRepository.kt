package com.dorai.ai.theme.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Multiplatform (multiplatform-settings) persistence for the theme engine.
 *
 * The two engine keys — `selected_theme_id` and `is_system_theme` — are the source of truth.
 * The legacy `theme_mode` key (`System` / `Light` / `Dark`) is written in tandem so Android
 * system-bar styling and any remaining legacy consumers keep behaving; on first launch the
 * repository migrates an existing `theme_mode` into the new keys instead of discarding it.
 */
class ThemeSettingsRepository(private val settings: Settings) {

    private val _state = MutableStateFlow(loadInitial())

    /** Live engine state. Collected by the theme root and the Appearance screen. */
    val state: StateFlow<ThemeState> = _state.asStateFlow()

    init {
        migrateLegacyThemeModeIfNeeded()
        // Persist the migrated / default state so subsequent launches skip migration.
        persist()
        syncLegacyThemeMode()
    }

    fun setSelectedThemeId(id: String) {
        if (ThemePresets.find(id) == null) return
        settings.putString(KEY_SELECTED_THEME_ID, id)
        _state.update { it.copy(selectedThemeId = id) }
        syncLegacyThemeMode()
    }

    fun setMatchDevice(enabled: Boolean) {
        settings.putBoolean(KEY_IS_SYSTEM_THEME, enabled)
        _state.update { it.copy(isSystemTheme = enabled) }
        syncLegacyThemeMode()
    }

    private fun loadInitial(): ThemeState {
        val storedId = settings.getStringOrNull(KEY_SELECTED_THEME_ID)
        // A stale id from a removed custom theme (or an unknown value) falls back to the brand preset.
        val selectedId = if (storedId != null && ThemePresets.find(storedId) != null) {
            storedId
        } else {
            ThemePresets.OG_SHINE_ID
        }
        return ThemeState(
            selectedThemeId = selectedId,
            isSystemTheme = settings.getBoolean(KEY_IS_SYSTEM_THEME, false),
        )
    }

    /** One-time migration: honor an existing legacy `theme_mode` instead of ignoring it. */
    private fun migrateLegacyThemeModeIfNeeded() {
        if (settings.getStringOrNull(KEY_SELECTED_THEME_ID) != null) return
        when (settings.getStringOrNull(KEY_THEME_MODE)) {
            "Light" -> {
                settings.putString(KEY_SELECTED_THEME_ID, ThemePresets.LIGHT_ID)
                settings.putBoolean(KEY_IS_SYSTEM_THEME, false)
                _state.update { it.copy(selectedThemeId = ThemePresets.LIGHT_ID, isSystemTheme = false) }
            }

            "Dark" -> {
                settings.putString(KEY_SELECTED_THEME_ID, ThemePresets.DARK_ID)
                settings.putBoolean(KEY_IS_SYSTEM_THEME, false)
                _state.update { it.copy(selectedThemeId = ThemePresets.DARK_ID, isSystemTheme = false) }
            }

            // Legacy "System" means Match Device was on — honor it (selected accent stays OG Shine).
            "System" -> {
                settings.putBoolean(KEY_IS_SYSTEM_THEME, true)
                _state.update { it.copy(isSystemTheme = true) }
            }
            // Anything unreadable keeps the premium default: OG Shine, Match Device off.
        }
    }

    /** Keep the legacy `theme_mode` key coherent so system-bar logic and legacy readers stay correct. */
    private fun syncLegacyThemeMode() {
        val mode = when {
            _state.value.isSystemTheme -> "System"
            _state.value.basePalette().isDark -> "Dark"
            else -> "Light"
        }
        settings.putString(KEY_THEME_MODE, mode)
    }

    private fun persist() {
        val current = _state.value
        settings.putString(KEY_SELECTED_THEME_ID, current.selectedThemeId)
        settings.putBoolean(KEY_IS_SYSTEM_THEME, current.isSystemTheme)
    }

    companion object {
        const val KEY_SELECTED_THEME_ID = "selected_theme_id"
        const val KEY_IS_SYSTEM_THEME = "is_system_theme"
        const val KEY_THEME_MODE = "theme_mode"
    }
}
