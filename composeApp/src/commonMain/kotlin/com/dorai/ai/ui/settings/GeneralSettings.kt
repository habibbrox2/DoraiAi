package com.dorai.ai.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dorai.ai.data.AppLanguage
import com.dorai.ai.data.AppSettings
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.components.v2.AppSlider
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.settings_daemon_mode
import dorai.composeapp.generated.resources.settings_daemon_mode_description
import dorai.composeapp.generated.resources.settings_general_behavior
import dorai.composeapp.generated.resources.settings_general_language_region
import dorai.composeapp.generated.resources.settings_general_privacy_notice
import dorai.composeapp.generated.resources.settings_general_updates
import dorai.composeapp.generated.resources.settings_general_voice_tts
import dorai.composeapp.generated.resources.settings_language
import dorai.composeapp.generated.resources.settings_language_description
import dorai.composeapp.generated.resources.settings_restore_last_chat
import dorai.composeapp.generated.resources.settings_restore_last_chat_description
import dorai.composeapp.generated.resources.settings_ui_scale
import dorai.composeapp.generated.resources.settings_voice_mode
import dorai.composeapp.generated.resources.tts_description
import dorai.composeapp.generated.resources.tts_speech_speed
import dorai.composeapp.generated.resources.tts_tip
import dorai.composeapp.generated.resources.tts_title
import dorai.composeapp.generated.resources.tts_voice_pitch
import dorai.composeapp.generated.resources.tts_volume
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
private fun GeneralSectionHeading(text: String) {
    SettingsDetailSectionHeading(text = text)
}

@Composable
internal fun GeneralContent(
    uiState: SettingsUiState,
    actions: SettingsActions,
    androidUpdateContent: (@Composable () -> Unit)? = null,
) {
    StaggeredSettingsColumns(
        splitOnWide = androidUpdateContent != null,
        start = {
            // Professional IA: Language/Region → Voice & TTS → Behavior.
            GeneralSectionHeading(stringResource(Res.string.settings_general_language_region))
            SettingsCard {
                LanguageSwitch(
                    appLanguage = uiState.appLanguage,
                    onChangeAppLanguage = actions.onChangeAppLanguage,
                )
            }
            GeneralSectionHeading(stringResource(Res.string.settings_general_voice_tts))
            SettingsCard {
                TtsSettingsSection(appLanguage = uiState.appLanguage)
            }
            if (uiState.showVoiceSection) {
                // F12: three independent cards instead of one bundled Voice block.
                SettingsCard {
                    VoiceModeSection(uiState = uiState, actions = actions)
                }
                SettingsCard {
                    VoiceModelsSection(uiState = uiState, actions = actions)
                }
                if (uiState.voiceModels.isNotEmpty()) {
                    SettingsCard {
                        VoiceMobileDataSection(uiState = uiState, actions = actions)
                    }
                }
            }
            GeneralSectionHeading(stringResource(Res.string.settings_general_behavior))
            SettingsCard {
                RestoreLastChatToggle(
                    isRestoreLastChatEnabled = uiState.isRestoreLastChatEnabled,
                    onToggleRestoreLastChat = actions.onToggleRestoreLastChat,
                )
            }
            if (uiState.showDaemonToggle) {
                SettingsCard {
                    DaemonModeToggle(
                        isDaemonEnabled = uiState.isDaemonEnabled,
                        onToggleDaemon = actions.onToggleDaemon,
                    )
                }
            }
            if (uiState.showUiScale) {
                SettingsCard {
                    UiScaleSection(
                        uiScale = uiState.uiScale,
                        onChangeUiScale = actions.onChangeUiScale,
                    )
                }
            }
        },
        end = {
            if (androidUpdateContent != null) {
                // Professional IA: Updates → Data & Storage.
                GeneralSectionHeading(stringResource(Res.string.settings_general_updates))
                androidUpdateContent.invoke()
            }
            SettingsInfoCard(
                message = stringResource(Res.string.settings_general_privacy_notice),
            )
        },
    )
}

@Composable
private fun DaemonModeToggle(
    isDaemonEnabled: Boolean,
    onToggleDaemon: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_daemon_mode),
            description = stringResource(Res.string.settings_daemon_mode_description),
            checked = isDaemonEnabled,
            onCheckedChange = onToggleDaemon,
        )
    }
}

@Composable
private fun RestoreLastChatToggle(
    isRestoreLastChatEnabled: Boolean,
    onToggleRestoreLastChat: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_restore_last_chat),
            description = stringResource(Res.string.settings_restore_last_chat_description),
            checked = isRestoreLastChatEnabled,
            onCheckedChange = onToggleRestoreLastChat,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LanguageSwitch(
    appLanguage: AppLanguage,
    onChangeAppLanguage: (AppLanguage) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.settings_language),
            style = DoraiTypography.titleMedium,
            color = LocalDesignColorTokens.current.textPrimary,
        )
        Text(
            text = stringResource(Res.string.settings_language_description),
            style = DoraiTypography.bodyMedium,
            color = LocalDesignColorTokens.current.textSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppLanguage.entries.forEach { language ->
                ThemeModeButton(
                    label = language.displayName,
                    isSelected = language == appLanguage,
                    onClick = { onChangeAppLanguage(language) },
                )
            }
        }
    }
}

@Composable
private fun ThemeModeButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    // Selected state uses the theme's semantic primary token (canonical cyan on the
    // dark presets) with its paired onPrimary text. Avoids the off-contract magenta
    // and keeps text contrast valid when the accent changes per preset.
    val semanticColors = LocalDoraiColors.current
    val selectedBg = semanticColors.primary
    val selectedText = semanticColors.onPrimary
    val unselectedBg = LocalDesignColorTokens.current.surfaceRaised
    val unselectedText = LocalDesignColorTokens.current.textPrimary
    val unselectedBorder = LocalDesignColorTokens.current.borderSubtle
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(SettingsShapes.pill)
            .handCursor()
            .background(if (isSelected) selectedBg else unselectedBg, SettingsShapes.pill)
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (isSelected || focused) semanticColors.primary else unselectedBorder,
                ),
                SettingsShapes.pill,
            )
            .doraiHoverSurface(
                shape = SettingsShapes.pill,
                interactionSource = interactionSource,
                hoverColor = if (isSelected) androidx.compose.ui.graphics.Color.Transparent else unselectedBg.copy(alpha = 0.7f),
            )
            // Selectable after the fill/border so the ripple and focus state draw on top.
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = DoraiTypography.labelLarge,
            fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
            color = if (isSelected) selectedText else unselectedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun UiScaleSection(
    uiScale: Float,
    onChangeUiScale: (Float) -> Unit,
) {
    var sliderValue by remember(uiScale) { mutableStateOf(uiScale) }
    val steps = 14 // 16 snap points from 50% to 200% in 10% increments (14 intermediate)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.settings_ui_scale),
            style = DoraiTypography.titleMedium,
            color = LocalDesignColorTokens.current.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        AppSlider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = { onChangeUiScale(sliderValue) },
            valueRange = 0.5f..2.0f,
            steps = steps,
            valueLabel = "${(sliderValue * 100).roundToInt()}%",
            contentDescription = stringResource(Res.string.settings_ui_scale),
            minRangeLabel = "50%",
            maxRangeLabel = "200%",
        )
    }
}

@Composable
private fun TtsSettingsSection(appLanguage: AppLanguage) {
    val appSettings: AppSettings = koinInject()
    var rate by remember { mutableFloatStateOf(appSettings.getTtsRate()) }
    var pitch by remember { mutableFloatStateOf(appSettings.getTtsPitch()) }
    var volume by remember { mutableFloatStateOf(appSettings.getTtsVolume()) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.tts_title),
            style = DoraiTypography.titleMedium,
            color = LocalDesignColorTokens.current.textPrimary,
        )
        Text(
            text = stringResource(Res.string.tts_description),
            style = DoraiTypography.bodyMedium,
            color = LocalDesignColorTokens.current.textSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )

        Text(text = stringResource(Res.string.tts_speech_speed), style = DoraiTypography.labelLarge, color = LocalDesignColorTokens.current.textPrimary)
        AppSlider(
            value = rate,
            onValueChange = { rate = it },
            onValueChangeFinished = { appSettings.setTtsRate(rate) },
            valueRange = 0.7f..1.3f,
            valueLabel = "${(rate * 100).roundToInt()}%",
            contentDescription = stringResource(Res.string.tts_speech_speed),
            minRangeLabel = "70%",
            maxRangeLabel = "130%",
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        Text(text = stringResource(Res.string.tts_voice_pitch), style = DoraiTypography.labelLarge, color = LocalDesignColorTokens.current.textPrimary)
        AppSlider(
            value = pitch,
            onValueChange = { pitch = it },
            onValueChangeFinished = { appSettings.setTtsPitch(pitch) },
            valueRange = 0.8f..1.2f,
            valueLabel = "${(pitch * 100).roundToInt()}%",
            contentDescription = stringResource(Res.string.tts_voice_pitch),
            minRangeLabel = "80%",
            maxRangeLabel = "120%",
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        Text(text = stringResource(Res.string.tts_volume), style = DoraiTypography.labelLarge, color = LocalDesignColorTokens.current.textPrimary)
        AppSlider(
            value = volume,
            onValueChange = { volume = it },
            onValueChangeFinished = { appSettings.setTtsVolume(volume) },
            valueRange = 0.0f..1.0f,
            valueLabel = "${(volume * 100).roundToInt()}%",
            contentDescription = stringResource(Res.string.tts_volume),
            minRangeLabel = "0%",
            maxRangeLabel = "100%",
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.tts_tip),
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
        )
    }
}
