package com.dorai.ai.ui.chat

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.ui.theme.DesignTokens
import com.dorai.ai.ui.theme.LocalDesignColorTokens

/**
 * Shared design tokens for the DORAI AI chat workspace.
 * Updated for Futuristic Midnight Glassmorphism design system.
 */
object ChatTypography {
    /** Display/medium — empty state hero title */
    val displayMedium = 26.sp

    /** Display/small — empty state title, section headers */
    val displaySmall = 20.sp

    /** Body/large — message text, composer input */
    val bodyLarge = 16.sp

    /** Body/medium — quick prompts, secondary text */
    val bodyMedium = 14.sp

    /** Label/small — timestamps, badges, token counter */
    val labelSmall = 12.sp

    /** Label/xsmall — metadata, caps */
    val labelXSmall = 11.sp

    val lineHeightBody = 24.sp
    val lineHeightTight = 20.sp
    val lineHeightRelaxed = 28.sp
    val lineHeightDisplay = 35.sp
}

/**
 * Shared design tokens for the DORAI AI chat workspace.
 * Updated for Futuristic Midnight Glassmorphism design system.
 */
object ChatSpacing {
    val xxs: Dp = DesignTokens.SpacingXxs
    val xs: Dp = DesignTokens.SpacingXs
    val sm: Dp = DesignTokens.SpacingSm
    val md: Dp = DesignTokens.SpacingMd
    val lg: Dp = DesignTokens.SpacingLg
    val xl: Dp = DesignTokens.SpacingXl
    val xxl: Dp = DesignTokens.SpacingXxl
    val xxxl: Dp = DesignTokens.SpacingXxxl

    /** Width of the centered conversation column on expanded windows. */
    val conversationColumnMax: Dp = ChatAdaptivePolicy.conversationColumnMax

    /** Minimum touch target enforced across the chat UI. */
    val minTouchTarget: Dp = 48.dp
}

object ChatShapes {
    /** User message bubble — soft all-round with a tight bottom-end "tail" corner. */
    val userBubble = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 4.dp,
    )

    /** Assistant message surface. */
    val assistantSurface = RoundedCornerShape(16.dp)

    /** Status card (streaming / tool / fallback / error). */
    val statusCard = RoundedCornerShape(12.dp)

    /** Quick-start card on the empty state. */
    val quickStartCard = RoundedCornerShape(16.dp)

    /** Composer container. */
    val composer = RoundedCornerShape(14.dp)

    /** Input box inside the composer column. */
    val composerInput = RoundedCornerShape(26.dp)

    /** Compact pill (status pills, chips). */
    val pill = RoundedCornerShape(999.dp)

    /** Panel / sheet heading container. */
    val panel = RoundedCornerShape(20.dp)
}

/**
 * Status colors used by timeline cards, status pills, and composer actions.
 * Unified cyan accent for all streaming/active states (per design-system drift D1).
 */
object ChatStatusColors {
    val streaming = DesignTokens.PrimaryCyan
    val toolActivity = DesignTokens.PrimaryCyan.copy(alpha = 0.8f)
    val fallback = DesignTokens.AgentViolet
    val error = DesignTokens.Error
    val retry = DesignTokens.Warning
    val success = DesignTokens.Success
    val glow = DesignTokens.PrimaryCyan

    /** Stop/streaming control accent — unified with streaming cyan for visual consistency. */
    val streamingControl = DesignTokens.PrimaryCyan
}

/**
 * Surface resolvers. Updated for glassmorphism design system.
 * Resolved from the active Dorai design tokens (theme preset aware) so light/dark
 * presets render pixel-faithful surfaces instead of legacy Material defaults.
 */
object ChatSurfaces {
    @Composable
    fun page(): Color = LocalDesignColorTokens.current.background

    @Composable
    fun elevated(): Color = LocalDesignColorTokens.current.surfaceElevated

    @Composable
    fun border(): Color = LocalDesignColorTokens.current.borderSoft

    @Composable
    fun assistantMessage(): Color = LocalDesignColorTokens.current.cardFill

    @Composable
    fun composer(): Color = LocalDesignColorTokens.current.surfaceElevated.copy(alpha = 0.9f)
}
