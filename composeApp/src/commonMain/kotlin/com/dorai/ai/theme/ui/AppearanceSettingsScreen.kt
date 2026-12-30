package com.dorai.ai.theme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.theme.ThemeViewModel
import com.dorai.ai.theme.ui.components.ThemeSwatchCard
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.settings.SettingsCard
import com.dorai.ai.ui.settings.SettingsSpacing
import com.dorai.ai.ui.settings.ToggleableHeadline
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.appearance_match_device
import dorai.composeapp.generated.resources.appearance_match_device_desc
import dorai.composeapp.generated.resources.appearance_presets
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Appearance tab content for the 2027 premium theme engine: Match Device switch and the
 * built-in preset grid. Selecting a preset persists instantly and recomposes the whole app —
 * no restart.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DoraiAppearanceSettings(
    viewModel: ThemeViewModel = koinViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsSpacing.cardGap),
    ) {
        SettingsCard {
            ToggleableHeadline(
                title = stringResource(Res.string.appearance_match_device),
                description = stringResource(Res.string.appearance_match_device_desc),
                checked = state.matchDevice,
                onCheckedChange = viewModel::setMatchDevice,
            )
        }

        SettingsCard {
            Text(
                text = stringResource(Res.string.appearance_presets),
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .semantics { heading() },
            )
            FlowRow(
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                state.availablePresets.forEach { palette ->
                    ThemeSwatchCard(
                        palette = palette,
                        selected = palette.id == state.selectedThemeId,
                        onClick = { viewModel.selectTheme(palette.id) },
                    )
                }
            }
        }
    }
}
