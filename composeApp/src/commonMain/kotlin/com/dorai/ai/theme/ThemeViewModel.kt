package com.dorai.ai.theme

import androidx.lifecycle.ViewModel
import com.dorai.ai.theme.data.ThemeSettingsRepository
import com.dorai.ai.theme.data.ThemeState
import kotlinx.coroutines.flow.StateFlow

/**
 * State holder for the Appearance screen. All reads go through [ThemeSettingsRepository], so the
 * Appearance UI and the app root stay in sync; mutations apply immediately, with no restart.
 */
class ThemeViewModel(private val repository: ThemeSettingsRepository) : ViewModel() {

    val state: StateFlow<ThemeState> = repository.state

    /** Select a built-in preset by id. */
    fun selectTheme(id: String) = repository.setSelectedThemeId(id)

    /** Match Device — follow the OS light/dark setting while retaining the selected accent. */
    fun setMatchDevice(enabled: Boolean) = repository.setMatchDevice(enabled)
}
