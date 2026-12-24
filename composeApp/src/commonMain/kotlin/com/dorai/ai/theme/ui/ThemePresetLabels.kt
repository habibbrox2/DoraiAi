package com.dorai.ai.theme.ui

import androidx.compose.runtime.Composable
import com.dorai.ai.theme.data.ThemePalette
import com.dorai.ai.theme.data.ThemePresets
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.settings_theme_preset_carbon
import dorai.composeapp.generated.resources.settings_theme_preset_dark
import dorai.composeapp.generated.resources.settings_theme_preset_daybreak
import dorai.composeapp.generated.resources.settings_theme_preset_dusk
import dorai.composeapp.generated.resources.settings_theme_preset_graphite
import dorai.composeapp.generated.resources.settings_theme_preset_light
import dorai.composeapp.generated.resources.settings_theme_preset_lilac
import dorai.composeapp.generated.resources.settings_theme_preset_midnight
import dorai.composeapp.generated.resources.settings_theme_preset_og_shine
import dorai.composeapp.generated.resources.settings_theme_preset_paper
import dorai.composeapp.generated.resources.settings_theme_preset_peach
import dorai.composeapp.generated.resources.settings_theme_preset_seafoam
import dorai.composeapp.generated.resources.settings_theme_preset_sherbet
import org.jetbrains.compose.resources.stringResource

/**
 * Localized display name for a built-in theme preset.
 *
 * [ThemePalette.displayName] stays a stable English literal for data/serialization
 * (custom palettes and round-tripped JSON keep their own name); the UI resolves the
 * localized label by preset id here so Bengali (and every other locale) can show
 * translated preset names. Unknown/custom ids fall back to the palette's own name.
 */
@Composable
fun ThemePalette.localizedDisplayName(): String = when (id) {
    ThemePresets.DARK_ID -> stringResource(Res.string.settings_theme_preset_dark)
    ThemePresets.LIGHT_ID -> stringResource(Res.string.settings_theme_preset_light)
    ThemePresets.OG_SHINE_ID -> stringResource(Res.string.settings_theme_preset_og_shine)
    ThemePresets.PEACH_ID -> stringResource(Res.string.settings_theme_preset_peach)
    ThemePresets.MIDNIGHT_ID -> stringResource(Res.string.settings_theme_preset_midnight)
    ThemePresets.LILAC_ID -> stringResource(Res.string.settings_theme_preset_lilac)
    ThemePresets.DUSK_ID -> stringResource(Res.string.settings_theme_preset_dusk)
    ThemePresets.SEAFOAM_ID -> stringResource(Res.string.settings_theme_preset_seafoam)
    ThemePresets.GRAPHITE_ID -> stringResource(Res.string.settings_theme_preset_graphite)
    ThemePresets.DAYBREAK_ID -> stringResource(Res.string.settings_theme_preset_daybreak)
    ThemePresets.SHERBET_ID -> stringResource(Res.string.settings_theme_preset_sherbet)
    ThemePresets.PAPER_ID -> stringResource(Res.string.settings_theme_preset_paper)
    ThemePresets.CARBON_ID -> stringResource(Res.string.settings_theme_preset_carbon)
    else -> displayName
}
