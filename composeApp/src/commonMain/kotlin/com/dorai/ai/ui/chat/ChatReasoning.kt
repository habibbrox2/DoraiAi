package com.dorai.ai.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.prefersReducedMotion
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.markdown.withSoftBreakOpportunities
import com.dorai.ai.ui.rememberCopyToClipboard
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.bot_message_thinking_expand_content_description
import dorai.composeapp.generated.resources.bot_message_thinking_label
import dorai.composeapp.generated.resources.chat_copy_thoughts
import dorai.composeapp.generated.resources.chat_plan_run_build
import dorai.composeapp.generated.resources.chat_plan_title
import dorai.composeapp.generated.resources.chat_reasoning_label
import dorai.composeapp.generated.resources.chat_thought_steps
import dorai.composeapp.generated.resources.chat_worked_for
import dorai.composeapp.generated.resources.duration_format_hours_minutes
import dorai.composeapp.generated.resources.duration_format_minutes_seconds
import dorai.composeapp.generated.resources.duration_format_seconds
import dorai.composeapp.generated.resources.state_collapsed
import dorai.composeapp.generated.resources.state_expanded
import org.jetbrains.compose.resources.stringResource

/**
 * UI v2 Plan Card:
 * Displays an ordered step-by-step plan with a primary CTA button to run in Build mode.
 */
@Composable
internal fun DoraiPlanCard(
    items: List<String>,
    onRunPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDoraiColors.current
    val shape = ChatShapes.composer

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Rule,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.chat_plan_title),
                color = colors.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.height(ChatSpacing.sm))

        Column(
            modifier = Modifier.padding(start = ChatSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(ChatSpacing.xs),
        ) {
            items.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = "${idx + 1}. ",
                        color = colors.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = item,
                        color = colors.text,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onRunPlan,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Build,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.chat_plan_run_build),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun DoraiReasoningBlock(
    segments: List<String>,
    isComplete: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDoraiColors.current
    val copyToClipboard = rememberCopyToClipboard()
    var userToggled by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(!isComplete) }
    LaunchedEffect(isComplete) {
        if (!userToggled && isComplete) {
            expanded = false
        }
    }
    val preview = remember(segments) {
        segments.lastOrNull()
            ?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.isNotEmpty() }
            .orEmpty()
    }

    val blockShape = ChatShapes.statusCard
    val reasoningHover = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(blockShape)
            .background(colors.surface2.copy(alpha = 0.6f))
            .border(1.dp, colors.line.copy(alpha = 0.7f), blockShape),
    ) {
        // Compact Activity Summary Bar (min-height 48dp touch target)
        val expandedStateDescription = stringResource(Res.string.state_expanded)
        val collapsedStateDescription = stringResource(Res.string.state_collapsed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .doraiHoverSurface(
                    shape = blockShape,
                    interactionSource = reasoningHover,
                    hoverColor = colors.surface2.copy(alpha = 0.85f),
                )
                .clickable(role = Role.Button) {
                    userToggled = true
                    expanded = !expanded
                }
                .semantics {
                    stateDescription = if (expanded) expandedStateDescription else collapsedStateDescription
                }
                .padding(horizontal = ChatSpacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(12.dp),
                )
            }
            Spacer(Modifier.width(ChatSpacing.sm))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (!isComplete) stringResource(Res.string.bot_message_thinking_label) else stringResource(Res.string.chat_reasoning_label),
                    color = colors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (segments.size > 1) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.primary.copy(alpha = 0.12f))
                            .padding(horizontal = ChatSpacing.xs, vertical = 1.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.chat_thought_steps, segments.size),
                            color = colors.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (!expanded && preview.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(ChatSpacing.sm))
                    Text(
                        text = "· $preview",
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
            if (expanded) {
                val fullThought = segments.joinToString("\n\n")
                IconButton(
                    onClick = { copyToClipboard(fullThought) },
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(Res.string.chat_copy_thoughts),
                        tint = colors.muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(Res.string.bot_message_thinking_expand_content_description),
                tint = colors.muted,
                modifier = Modifier.size(16.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (prefersReducedMotion()) fadeIn() else expandVertically(),
            exit = if (prefersReducedMotion()) fadeOut() else shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
                    .background(colors.surface)
                    .padding(horizontal = ChatSpacing.md, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                segments.forEachIndexed { index, segment ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = colors.line.copy(alpha = 0.4f),
                            thickness = 1.dp,
                        )
                    }
                    SelectionContainer {
                        Text(
                            text = segment.withSoftBreakOpportunities(),
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

/** Format an elapsed span like "45s" / "2m 32s" / "1h 5m". */
@Composable
private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(1L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> stringResource(
            Res.string.duration_format_hours_minutes,
            hours.toString(),
            minutes.toString(),
        )

        minutes > 0 -> stringResource(
            Res.string.duration_format_minutes_seconds,
            minutes.toString(),
            seconds.toString(),
        )

        else -> stringResource(Res.string.duration_format_seconds, seconds.toString())
    }
}

/** True for tool names that represent shell/terminal execution. */
internal fun isShellToolName(name: String): Boolean {
    val n = name.lowercase()
    return n.contains("shell") || n.contains("bash") || n.contains("terminal") ||
        n.contains("cmd") || n.contains("zsh") || n == "execute_shell_command"
}

/**
 * Subtle, non-intrusive execution-time indicator shown at the very top of an agent's
 * response block (e.g. "Worked for 2m 32s"). Hidden for fast/complete replies.
 */
@Composable
internal fun WorkedForIndicator(durationMs: Long, modifier: Modifier = Modifier) {
    val colors = LocalDoraiColors.current
    Row(
        modifier = modifier.padding(bottom = ChatSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.chat_worked_for, formatDuration(durationMs)),
            color = colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/**
 * Collapsible processing block (accordion) for agent background work: reasoning,
 * tool calls, sandbox actions. Collapsed by default; header always shows the
 * human-readable title and an expand chevron. Minimum 48dp header touch target,
 * button-role semantics with expanded/collapsed state description.
 */
@Composable
internal fun DoraiAccordionBlock(
    title: String,
    icon: ImageVector,
    defaultExpanded: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalDoraiColors.current
    var expanded by remember(defaultExpanded) { mutableStateOf(defaultExpanded) }
    val expandedStateDescription = stringResource(Res.string.state_expanded)
    val collapsedStateDescription = stringResource(Res.string.state_collapsed)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ChatShapes.statusCard)
            .background(colors.surface2.copy(alpha = 0.6f))
            .border(1.dp, colors.line.copy(alpha = 0.7f), ChatShapes.statusCard),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    stateDescription = if (expanded) expandedStateDescription else collapsedStateDescription
                }
                .padding(horizontal = ChatSpacing.md, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                color = colors.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
        if (expanded) {
            HorizontalDivider(color = colors.line.copy(alpha = 0.4f), thickness = 1.dp)
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(ChatSpacing.xs),
            ) {
                content()
            }
        }
    }
}
