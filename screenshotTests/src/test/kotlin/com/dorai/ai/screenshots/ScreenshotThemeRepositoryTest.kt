package com.dorai.ai.screenshots

import com.dorai.ai.theme.data.ThemePresets
import com.dorai.ai.theme.data.resolve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotThemeRepositoryTest {

    @Test
    fun darkPresetIsExplicitAndIndependentOfSystemTheme() {
        val repository = screenshotThemeRepository(ThemePresets.dark)

        assertEquals(ThemePresets.DARK_ID, repository.state.value.selectedThemeId)
        assertFalse(repository.state.value.isSystemTheme)
        assertEquals(ThemePresets.dark.id, repository.state.value.resolve(systemInDark = false).id)
    }

    @Test
    fun lightPresetIsExplicitAndIndependentOfSystemTheme() {
        val repository = screenshotThemeRepository(ThemePresets.light)

        assertEquals(ThemePresets.LIGHT_ID, repository.state.value.selectedThemeId)
        assertFalse(repository.state.value.isSystemTheme)
        assertEquals(ThemePresets.light.id, repository.state.value.resolve(systemInDark = true).id)
    }

    @Test
    fun midnightPresetCanBeSelectedDeterministically() {
        val repository = screenshotThemeRepository(ThemePresets.midnight)

        assertEquals(ThemePresets.MIDNIGHT_ID, repository.state.value.selectedThemeId)
        assertFalse(repository.state.value.isSystemTheme)
        assertEquals(ThemePresets.midnight.id, repository.state.value.resolve(systemInDark = false).id)
    }

    @Test
    fun unknownPaletteFallsBackToBrandPreset() {
        val unknown = ThemePresets.midnight.copy(id = "unknown_screenshot_palette")
        val repository = screenshotThemeRepository(unknown)

        assertEquals(ThemePresets.OG_SHINE_ID, repository.state.value.selectedThemeId)
        assertFalse(repository.state.value.isSystemTheme)
    }

    @Test
    fun matchDeviceModeUsesExplicitSystemThemeInput() {
        val repository = screenshotThemeRepository(ThemePresets.dark, matchDevice = true)

        assertTrue(repository.state.value.isSystemTheme)
        assertEquals(ThemePresets.light.id, repository.state.value.resolve(systemInDark = false).id)
        assertEquals(ThemePresets.dark.id, repository.state.value.resolve(systemInDark = true).id)
    }
}
