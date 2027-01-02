package com.dorai.ai.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.chat.ChatTypography
import com.dorai.ai.ui.components.LogoAnimation
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_empty_build_guidance
import dorai.composeapp.generated.resources.chat_empty_file
import dorai.composeapp.generated.resources.chat_empty_image
import dorai.composeapp.generated.resources.chat_empty_subtitle
import dorai.composeapp.generated.resources.chat_empty_workspace
import dorai.composeapp.generated.resources.chat_welcome_ask
import dorai.composeapp.generated.resources.chat_welcome_build
import dorai.composeapp.generated.resources.chat_welcome_plan
import dorai.composeapp.generated.resources.chat_welcome_review
import dorai.composeapp.generated.resources.ic_file
import dorai.composeapp.generated.resources.ic_image
import dorai.composeapp.generated.resources.qp_ask_1_prompt
import dorai.composeapp.generated.resources.qp_ask_1_tag
import dorai.composeapp.generated.resources.qp_ask_1_title
import dorai.composeapp.generated.resources.qp_ask_2_prompt
import dorai.composeapp.generated.resources.qp_ask_2_tag
import dorai.composeapp.generated.resources.qp_ask_2_title
import dorai.composeapp.generated.resources.qp_ask_3_prompt
import dorai.composeapp.generated.resources.qp_ask_3_tag
import dorai.composeapp.generated.resources.qp_ask_3_title
import dorai.composeapp.generated.resources.qp_ask_4_prompt
import dorai.composeapp.generated.resources.qp_ask_4_tag
import dorai.composeapp.generated.resources.qp_ask_4_title
import dorai.composeapp.generated.resources.qp_build_1_prompt
import dorai.composeapp.generated.resources.qp_build_1_tag
import dorai.composeapp.generated.resources.qp_build_1_title
import dorai.composeapp.generated.resources.qp_build_2_prompt
import dorai.composeapp.generated.resources.qp_build_2_tag
import dorai.composeapp.generated.resources.qp_build_2_title
import dorai.composeapp.generated.resources.qp_build_3_prompt
import dorai.composeapp.generated.resources.qp_build_3_tag
import dorai.composeapp.generated.resources.qp_build_3_title
import dorai.composeapp.generated.resources.qp_build_4_prompt
import dorai.composeapp.generated.resources.qp_build_4_tag
import dorai.composeapp.generated.resources.qp_build_4_title
import dorai.composeapp.generated.resources.qp_plan_1_prompt
import dorai.composeapp.generated.resources.qp_plan_1_tag
import dorai.composeapp.generated.resources.qp_plan_1_title
import dorai.composeapp.generated.resources.qp_plan_2_prompt
import dorai.composeapp.generated.resources.qp_plan_2_tag
import dorai.composeapp.generated.resources.qp_plan_2_title
import dorai.composeapp.generated.resources.qp_plan_3_prompt
import dorai.composeapp.generated.resources.qp_plan_3_tag
import dorai.composeapp.generated.resources.qp_plan_3_title
import dorai.composeapp.generated.resources.qp_plan_4_prompt
import dorai.composeapp.generated.resources.qp_plan_4_tag
import dorai.composeapp.generated.resources.qp_plan_4_title
import dorai.composeapp.generated.resources.qp_review_1_prompt
import dorai.composeapp.generated.resources.qp_review_1_tag
import dorai.composeapp.generated.resources.qp_review_1_title
import dorai.composeapp.generated.resources.qp_review_2_prompt
import dorai.composeapp.generated.resources.qp_review_2_tag
import dorai.composeapp.generated.resources.qp_review_2_title
import dorai.composeapp.generated.resources.qp_review_3_prompt
import dorai.composeapp.generated.resources.qp_review_3_tag
import dorai.composeapp.generated.resources.qp_review_3_title
import dorai.composeapp.generated.resources.qp_review_4_prompt
import dorai.composeapp.generated.resources.qp_review_4_tag
import dorai.composeapp.generated.resources.qp_review_4_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * A quick-start prompt, described by resource ids rather than resolved strings.
 *
 * Resolving the strings happens inside the card, so the empty state no longer
 * re-reads every localized string on each recomposition and the spec list can
 * be memoized as a constant.
 */
private data class QuickPromptSpec(
    val titleRes: StringResource,
    val promptRes: StringResource,
    val icon: ImageVector,
    val tagRes: StringResource,
)

private data class QuickPromptItem(
    val title: String,
    val prompt: String,
    val icon: ImageVector,
)

/**
 * Mixes local usage history (device/browser) + mode/session defaults.
 * Keeps order stable (personalized, then defaults) and de-dupes.
 */
internal fun buildChatSuggestions(
    defaults: List<String>,
    recentPrompts: List<String>,
    maxItems: Int = 4,
): List<String> {
    val out = LinkedHashSet<String>()
    fun addAll(items: List<String>, limit: Int = Int.MAX_VALUE) {
        var accepted = 0
        for (item in items) {
            val normalized = item.trim().replace(Regex("\\s+"), " ")
            if (normalized.length < 3) continue
            val exists = out.any { it.equals(normalized, ignoreCase = true) }
            if (!exists) {
                out.add(normalized)
                accepted++
                if (out.size >= maxItems) return
                if (accepted >= limit) return
            }
        }
    }

    addAll(recentPrompts, limit = 2)
    addAll(defaults)
    return out.take(maxItems)
}

@Composable
private fun QuickPromptCard(
    item: QuickPromptItem,
    onSelectPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDoraiColors.current
    val onClick = remember(item.prompt, onSelectPrompt) { { onSelectPrompt(item.prompt) } }
    val hoverSource = remember { MutableInteractionSource() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .doraiHoverSurface(
                    shape = RoundedCornerShape(0.dp),
                    interactionSource = hoverSource,
                )
                .clickable(onClick = onClick, role = Role.Button, onClickLabel = item.title)
                .minimumInteractiveComponentSize()
                .padding(horizontal = 4.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = item.prompt,
                color = colors.text,
                fontSize = ChatTypography.bodyMedium,
                lineHeight = ChatTypography.lineHeightTight,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = colors.line.copy(alpha = 0.6f), thickness = 1.dp)
    }
}

@Composable
private fun ActionShortcutPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
) {
    val colors = LocalDoraiColors.current
    val shape = ChatShapes.quickStartCard
    val hoverSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.surface2)
            .border(1.dp, colors.line, shape)
            .doraiHoverSurface(
                shape = shape,
                interactionSource = hoverSource,
                hoverColor = colors.surface2.copy(alpha = 0.6f),
            )
            .clickable(onClick = onClick, role = Role.Button)
            .minimumInteractiveComponentSize()
            .padding(horizontal = ChatSpacing.md, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        } else if (painter != null) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = colors.text,
            fontSize = ChatTypography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatEmptyState(
    selectedModeId: String,
    onSelectQuickPrompt: (String) -> Unit,
    onAttachImage: (() -> Unit)? = null,
    onAttachFile: (() -> Unit)? = null,
    onNavigateToWorkspace: (() -> Unit)? = null,
    recentPrompts: List<String> = emptyList(),
) {
    val colors = LocalDoraiColors.current

    val welcomeTitleRes = when (selectedModeId) {
        "plan" -> Res.string.chat_welcome_plan
        "build" -> Res.string.chat_welcome_build
        "review" -> Res.string.chat_welcome_review
        else -> Res.string.chat_welcome_ask
    }
    val welcomeTitle = stringResource(welcomeTitleRes)

    val activeMode = com.dorai.ai.ui.components.v2.DefaultAgentModes.firstOrNull { it.id == selectedModeId }
    val modeBadge = if (activeMode != null) {
        stringResource(activeMode.nameRes) + " · " + stringResource(activeMode.descRes)
    } else {
        selectedModeId
    }

    // The prompt list only depends on the selected mode, so it is built once per
    // mode instead of re-resolving twelve localized strings on every recomposition.
    val defaultSpecs = remember(selectedModeId) {
        when (selectedModeId) {
            "plan" -> listOf(
                QuickPromptSpec(Res.string.qp_plan_1_title, Res.string.qp_plan_1_prompt, Icons.AutoMirrored.Filled.Rule, Res.string.qp_plan_1_tag),
                QuickPromptSpec(Res.string.qp_plan_2_title, Res.string.qp_plan_2_prompt, Icons.Default.Security, Res.string.qp_plan_2_tag),
                QuickPromptSpec(Res.string.qp_plan_3_title, Res.string.qp_plan_3_prompt, Icons.Default.Build, Res.string.qp_plan_3_tag),
                QuickPromptSpec(Res.string.qp_plan_4_title, Res.string.qp_plan_4_prompt, Icons.Default.CheckCircle, Res.string.qp_plan_4_tag),
            )

            "build" -> listOf(
                QuickPromptSpec(Res.string.qp_build_1_title, Res.string.qp_build_1_prompt, Icons.Default.Widgets, Res.string.qp_build_1_tag),
                QuickPromptSpec(Res.string.qp_build_2_title, Res.string.qp_build_2_prompt, Icons.Default.Code, Res.string.qp_build_2_tag),
                QuickPromptSpec(Res.string.qp_build_3_title, Res.string.qp_build_3_prompt, Icons.Default.Terminal, Res.string.qp_build_3_tag),
                QuickPromptSpec(Res.string.qp_build_4_title, Res.string.qp_build_4_prompt, Icons.Default.Build, Res.string.qp_build_4_tag),
            )

            "review" -> listOf(
                QuickPromptSpec(Res.string.qp_review_1_title, Res.string.qp_review_1_prompt, Icons.Default.Speed, Res.string.qp_review_1_tag),
                QuickPromptSpec(Res.string.qp_review_2_title, Res.string.qp_review_2_prompt, Icons.Default.Security, Res.string.qp_review_2_tag),
                QuickPromptSpec(Res.string.qp_review_3_title, Res.string.qp_review_3_prompt, Icons.Default.Search, Res.string.qp_review_3_tag),
                QuickPromptSpec(Res.string.qp_review_4_title, Res.string.qp_review_4_prompt, Icons.Default.Visibility, Res.string.qp_review_4_tag),
            )

            else -> listOf(
                QuickPromptSpec(Res.string.qp_ask_1_title, Res.string.qp_ask_1_prompt, Icons.Default.Lightbulb, Res.string.qp_ask_1_tag),
                QuickPromptSpec(Res.string.qp_ask_2_title, Res.string.qp_ask_2_prompt, Icons.Default.Bolt, Res.string.qp_ask_2_tag),
                QuickPromptSpec(Res.string.qp_ask_3_title, Res.string.qp_ask_3_prompt, Icons.AutoMirrored.Filled.CompareArrows, Res.string.qp_ask_3_tag),
                QuickPromptSpec(Res.string.qp_ask_4_title, Res.string.qp_ask_4_prompt, Icons.Default.Extension, Res.string.qp_ask_4_tag),
            )
        }
    }

    val defaultItems = defaultSpecs.map { spec ->
        QuickPromptItem(
            title = stringResource(spec.titleRes),
            prompt = stringResource(spec.promptRes),
            icon = spec.icon,
        )
    }
    val prompts = remember(selectedModeId, recentPrompts, defaultItems) {
        val defaults = defaultItems.map { it.prompt }
        val mixed = buildChatSuggestions(
            defaults = defaults,
            recentPrompts = recentPrompts,
            maxItems = 4,
        )
        val byPrompt = defaultItems.associateBy { it.prompt.lowercase() }
        mixed.map { prompt ->
            byPrompt[prompt.lowercase()] ?: QuickPromptItem(
                title = prompt,
                prompt = prompt,
                icon = Icons.Default.History,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ChatSpacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = ChatAdaptivePolicy.conversationColumnMax)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = ChatSpacing.lg),
            horizontalAlignment = Alignment.Start,
        ) {
            // Compact Meridian hero header: subtle brand mark + active mode pill,
            // followed by the bold left-aligned headline and muted subtitle.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    LogoAnimation(
                        size = 20.dp,
                        animate = true,
                    )
                }

                Text(
                    text = modeBadge,
                    color = colors.primary,
                    fontSize = ChatTypography.labelSmall,
                    lineHeight = ChatTypography.lineHeightTight,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.primary.copy(alpha = 0.08f))
                        .border(1.dp, colors.primary.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = welcomeTitle,
                color = colors.text,
                fontSize = ChatTypography.displayMedium,
                lineHeight = ChatTypography.lineHeightDisplay,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(Res.string.chat_empty_subtitle),
                color = colors.muted,
                fontSize = ChatTypography.bodyLarge,
                lineHeight = ChatTypography.lineHeightRelaxed,
            )

            // F14: build mode needs explicit guidance — the quick prompts alone did
            // not explain that files are created/edited in the workspace.
            if (selectedModeId == "build") {
                Spacer(modifier = Modifier.height(ChatSpacing.xs))
                Text(
                    text = stringResource(Res.string.chat_empty_build_guidance),
                    color = colors.muted,
                    fontSize = ChatTypography.labelSmall,
                    lineHeight = ChatTypography.lineHeightTight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Meridian-style suggestion list: top border + full-width rows with
            // hairline dividers on every width class.
            HorizontalDivider(color = colors.line.copy(alpha = 0.6f), thickness = 1.dp)
            Column(modifier = Modifier.fillMaxWidth()) {
                prompts.forEach { item ->
                    QuickPromptCard(
                        item = item,
                        onSelectPrompt = onSelectQuickPrompt,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Quick Action Shortcuts Bar — wraps on narrow screens.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ChatSpacing.sm, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(ChatSpacing.xs),
            ) {
                if (onAttachImage != null) {
                    ActionShortcutPill(
                        label = stringResource(Res.string.chat_empty_image),
                        painter = painterResource(Res.drawable.ic_image),
                        onClick = onAttachImage,
                    )
                }
                if (onAttachFile != null) {
                    ActionShortcutPill(
                        label = stringResource(Res.string.chat_empty_file),
                        painter = painterResource(Res.drawable.ic_file),
                        onClick = onAttachFile,
                    )
                }
                if (onNavigateToWorkspace != null) {
                    ActionShortcutPill(
                        label = stringResource(Res.string.chat_empty_workspace),
                        icon = Icons.Default.Folder,
                        onClick = onNavigateToWorkspace,
                    )
                }
            }
        }
    }
}
