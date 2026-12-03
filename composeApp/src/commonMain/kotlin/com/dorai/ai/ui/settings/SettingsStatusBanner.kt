package com.dorai.ai.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dorai.ai.ui.DoraiTypography

/** Severity of an inline settings status banner. */
enum class SettingsBannerSeverity {
    /** Neutral informational message. */
    Info,

    /** Something is progressing (install, sync, download). */
    Progress,

    /** Something needs the user's attention but is not fatal. */
    Warning,

    /** An action failed; the message explains what went wrong. */
    Error,
}

/**
 * Inline status banner shown inside a settings card (Plan 2, Phase 4).
 *
 * Makes progress, installation, sync, and error states explicit where they happen
 * rather than surfacing a transient snackbar, so the state stays attached to the
 * affected card until it resolves.
 */
@Composable
fun SettingsStatusBanner(
    message: String,
    severity: SettingsBannerSeverity,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val tokens = com.dorai.ai.ui.theme.LocalDesignColorTokens.current
    val container = when (severity) {
        SettingsBannerSeverity.Info -> tokens.info
        SettingsBannerSeverity.Progress -> tokens.primary
        SettingsBannerSeverity.Warning -> tokens.warning
        SettingsBannerSeverity.Error -> tokens.error
    }
    val content = tokens.textPrimary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(SettingsShapes.row)
            .background(container.copy(alpha = 0.14f))
            .border(BorderStroke(1.dp, container.copy(alpha = 0.45f)), SettingsShapes.row)
            .then(
                if (severity == SettingsBannerSeverity.Error || severity == SettingsBannerSeverity.Warning) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(SettingsSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SettingsSpacing.sm),
        ) {
            if (severity == SettingsBannerSeverity.Progress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = container,
                )
            } else {
                val statusIcon = when (severity) {
                    SettingsBannerSeverity.Info -> Icons.Default.Info
                    SettingsBannerSeverity.Warning -> Icons.Default.WarningAmber
                    SettingsBannerSeverity.Error -> Icons.Default.ErrorOutline
                    SettingsBannerSeverity.Progress -> null
                }
                statusIcon?.let {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = container,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = message,
                style = DoraiTypography.bodyMedium,
                color = content,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (action != null) action()
        }
    }
}
