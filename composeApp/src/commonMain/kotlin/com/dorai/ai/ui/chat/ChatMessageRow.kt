package com.dorai.ai.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.data.Attachment
import com.dorai.ai.decodeToImageBitmap
import com.dorai.ai.getBackgroundDispatcher
import com.dorai.ai.prefersReducedMotion
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.chat.ChatTypography
import com.dorai.ai.ui.chat.composables.MessageActionRow
import com.dorai.ai.ui.components.LocalShowFullScreenImage
import com.dorai.ai.ui.components.v2.DoraiDynamicUiBlock
import com.dorai.ai.ui.components.v2.DoraiProviderBadge
import com.dorai.ai.ui.components.v2.DoraiToolCard
import com.dorai.ai.ui.components.v2.DoraiToolCardCollapseAll
import com.dorai.ai.ui.components.v2.DoraiToolGroupSummary
import com.dorai.ai.ui.components.v2.ToolExecutionState
import com.dorai.ai.ui.dynamicui.FrozenSubmission
import com.dorai.ai.ui.markdown.MarkdownContent
import com.dorai.ai.ui.markdown.parseMarkdown
import com.dorai.ai.ui.rememberCopyToClipboard
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_attachment_image
import dorai.composeapp.generated.resources.chat_copy_message
import dorai.composeapp.generated.resources.chat_message_sent_at
import dorai.composeapp.generated.resources.ic_file
import dorai.composeapp.generated.resources.logo
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ChatMessageRow(
    message: ChatMessageItem,
    showHeader: Boolean = true,
    showStreamingCaret: Boolean = false,
    onRegenerate: (() -> Unit)?,
    onSpeak: ((String) -> Unit)? = null,
    onAllowOnce: ((String) -> Unit)? = null,
    onAllowSession: ((String) -> Unit)? = null,
    onDeny: ((String) -> Unit)? = null,
    onRetryTool: ((String) -> Unit)? = null,
    onAskFixTool: ((String) -> Unit)? = null,
    onDynamicUiOptionSelected: ((String) -> Unit)? = null,
    onDynamicUiSubmit: ((String) -> Unit)? = null,
    isInteractive: Boolean = false,
    frozen: FrozenSubmission? = null,
    onUiCallback: ((String, Map<String, String>) -> Unit)? = null,
    onRunPlan: (() -> Unit)? = null,
) {
    val colors = LocalDoraiColors.current
    val copyToClipboard = rememberCopyToClipboard()
    var isUserCopied by remember { mutableStateOf(false) }
    val sentAtCd = message.sentAt?.let { stringResource(Res.string.chat_message_sent_at, formatMessageTimestamp(it)) }
    // Tool-card expansion overrides for this message; the collapse-all footer writes here so a
    // group of tool cards can be opened/closed as one unit (prototype `.tfoot`).
    val expandedToolOverrides = remember(message.id) { mutableStateMapOf<String, Boolean>() }
    // Group-level visibility (affectUI ToolCallGroup): one quiet summary line hides or shows
    // the entire tool list. Its expanded state and toggles stay in sync with the per-card
    // overrides and the collapse-all footer so there is a single source of truth.
    var groupExpanded by remember(message.id) { mutableStateOf(true) }
    LaunchedEffect(isUserCopied) {
        if (isUserCopied) {
            delay(2000)
            isUserCopied = false
        }
    }

    if (message.isUser) {
        // F7: bubble and action row are stacked, so the copy button is attached to the
        // message instead of floating orphaned to the left of the bubble.
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
        ) {
            val userBubbleShape = ChatShapes.userBubble
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .clip(userBubbleShape)
                    .background(colors.surface2)
                    .border(1.dp, colors.line, userBubbleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Column {
                    // Image attachments
                    val images = message.attachments.filter { it.mimeType.startsWith("image/") }
                    val otherFiles = message.attachments.filter { !it.mimeType.startsWith("image/") }
                    for (att in images) {
                        // F20: prefer the real file name as alt text; fall back to the
                        // generic label only when the attachment has no name.
                        val imageAlt = att.fileName?.takeIf { it.isNotBlank() }
                            ?: stringResource(Res.string.chat_attachment_image)
                        AttachmentImage(
                            data = att.data,
                            contentDescription = imageAlt,
                        )
                    }
                    if (otherFiles.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 6.dp),
                        ) {
                            for (att in otherFiles) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.line),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = ChatSpacing.sm, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_file),
                                            contentDescription = null,
                                            tint = colors.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.width(ChatSpacing.xs))
                                        Text(
                                            text = att.fileName ?: att.mimeType,
                                            color = colors.text,
                                            fontSize = ChatTypography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (message.text.isNotEmpty()) {
                        SelectionContainer {
                            Text(
                                text = message.text,
                                color = colors.text,
                                fontSize = ChatTypography.bodyLarge,
                                lineHeight = ChatTypography.lineHeightBody,
                            )
                        }
                    }
                }
            }
            // Quiet meta row under the bubble: sent time beside Copy, so neither
            // clutters the message text itself. Copy keeps a 48dp hit target and
            // flips to a check while the confirmation window is showing.
            if (message.text.isNotEmpty() || message.sentAt != null) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(ChatSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.sentAt != null) {
                        Text(
                            text = formatMessageTimestamp(message.sentAt),
                            color = colors.muted,
                            fontSize = ChatTypography.labelXSmall,
                            // Explicit line height so Bengali digits/matras are not clipped.
                            lineHeight = 15.sp,
                            modifier = Modifier.semantics { if (sentAtCd != null) contentDescription = sentAtCd },
                        )
                    }
                    if (message.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                copyToClipboard(message.text)
                                isUserCopied = true
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (isUserCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = stringResource(Res.string.chat_copy_message),
                                tint = if (isUserCopied) colors.ok else colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    } else {
        // AI message full-width, clean modern layout
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ChatSpacing.xs),
        ) {
            // Who row: Brand Mark (20dp) + Badge. Consecutive assistant messages
            // omit it (see AssistantWhoRow).
            if (showHeader) {
                AssistantWhoRow(message = message)
            }

            // Time tracking — subtle indicator at the very top of the agent's response block
            if (!message.isThinking && (message.agentWorkedDurationMs ?: 0L) >= 2_000L) {
                WorkedForIndicator(durationMs = message.agentWorkedDurationMs!!)
            }

            // Reasoning / Thinking block
            if (message.reasoningSegments.isNotEmpty() || message.isThinking) {
                DoraiReasoningBlock(
                    segments = message.reasoningSegments,
                    isComplete = !message.isThinking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = ChatSpacing.sm),
                )
            }

            // Approval-required and failed tools must stay visible outside the accordion —
            // the agent turn is blocked until the user answers them.
            val attentionTools = message.toolExecutions.filter {
                it.state == ToolExecutionState.PendingApproval || it.state == ToolExecutionState.Failed
            }
            val backgroundTools = message.toolExecutions.filter {
                it.state != ToolExecutionState.PendingApproval && it.state != ToolExecutionState.Failed
            }
            attentionTools.forEach { tool ->
                Spacer(modifier = Modifier.height(ChatSpacing.xs))
                DoraiToolCard(
                    model = tool,
                    onAllowOnce = onAllowOnce?.let { cb -> { cb(tool.toolCallId) } },
                    onAllowSession = onAllowSession?.let { cb -> { cb(tool.toolCallId) } },
                    onDeny = onDeny?.let { cb -> { cb(tool.toolCallId) } },
                    onRetry = onRetryTool?.let { cb -> { cb(tool.toolCallId) } },
                    onAskFix = onAskFixTool?.let { cb -> { cb(tool.toolCallId) } },
                )
            }

            // Unified collapsible tool rows container (Meridian prototype `.tools`):
            // single bordered surface with hairline dividers between rows and `.tfoot` at the bottom.
            if (backgroundTools.isNotEmpty()) {
                // Single source of truth shared by the group summary header and the collapse-all
                // footer: the group counts as expanded only when every card is expanded.
                val groupCardsExpanded = backgroundTools.all { tool ->
                    expandedToolOverrides[tool.toolCallId] ?: (tool.state != ToolExecutionState.Completed)
                }
                val setAllCardsExpanded: (Boolean) -> Unit = { target ->
                    backgroundTools.forEach { tool ->
                        expandedToolOverrides[tool.toolCallId] = target
                    }
                }
                Spacer(modifier = Modifier.height(ChatSpacing.sm))
                Column(modifier = Modifier.fillMaxWidth()) {
                    DoraiToolGroupSummary(
                        tools = backgroundTools,
                        expanded = groupCardsExpanded,
                        onToggle = {
                            val target = !groupCardsExpanded
                            groupExpanded = target
                            setAllCardsExpanded(target)
                        },
                    )
                    AnimatedVisibility(
                        visible = groupExpanded,
                        enter = if (prefersReducedMotion()) fadeIn() else expandVertically(),
                        exit = if (prefersReducedMotion()) fadeOut() else shrinkVertically(),
                    ) {
                        // Unified collapsible tool rows container (Meridian prototype `.tools`):
                        // single bordered surface with hairline dividers between rows and `.tfoot` at the bottom.
                        val toolsContainerShape = ChatShapes.statusCard
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(toolsContainerShape)
                                .background(colors.surface)
                                .border(1.dp, colors.line, toolsContainerShape),
                        ) {
                            backgroundTools.forEachIndexed { index, tool ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = colors.line.copy(alpha = 0.6f),
                                        thickness = 1.dp,
                                    )
                                }
                                val toolExpanded: Boolean =
                                    expandedToolOverrides[tool.toolCallId] ?: (tool.state != ToolExecutionState.Completed)
                                DoraiToolCard(
                                    model = tool,
                                    grouped = true,
                                    expandedOverride = toolExpanded,
                                    onExpansionChange = { expanded -> expandedToolOverrides[tool.toolCallId] = expanded },
                                    onAllowOnce = onAllowOnce?.let { cb -> { cb(tool.toolCallId) } },
                                    onAllowSession = onAllowSession?.let { cb -> { cb(tool.toolCallId) } },
                                    onDeny = onDeny?.let { cb -> { cb(tool.toolCallId) } },
                                    onRetry = onRetryTool?.let { cb -> { cb(tool.toolCallId) } },
                                    onAskFix = onAskFixTool?.let { cb -> { cb(tool.toolCallId) } },
                                )
                            }
                            if (backgroundTools.size > 1) {
                                // [collapse-all convergence] Shares groupCardsExpanded with the header
                                // so both controls report and set one consistent group state.
                                HorizontalDivider(
                                    color = colors.line.copy(alpha = 0.6f),
                                    thickness = 1.dp,
                                )
                                DoraiToolCardCollapseAll(
                                    expanded = groupCardsExpanded,
                                    grouped = true,
                                    onToggleAll = { setAllCardsExpanded(!groupCardsExpanded) },
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(ChatSpacing.sm))
            }

            // Final human-readable output (bottom) — rich Markdown, below the processing blocks
            if (message.text.isNotEmpty()) {
                val document = remember(message.text) { parseMarkdown(message.text) }
                // Pin the v2 text token: without an explicit LocalContentColor the
                // markdown falls back to MaterialTheme onSurface, which can resolve
                // dark-on-dark in some presets — rendering the answer unreadable.
                // Selection is handled inside MarkdownContent per text-run segment
                // so interactive DORAI UI blocks stay outside any selection container.
                CompositionLocalProvider(LocalContentColor provides colors.text) {
                    MarkdownContent(
                        document = document,
                        modifier = Modifier.fillMaxWidth(),
                        isInteractive = isInteractive,
                        onUiCallback = onUiCallback ?: { _, _ -> },
                        frozen = frozen,
                    )
                }
            }

            // Streaming caret — trailing blink bar while this reply is generating
            if (showStreamingCaret && message.text.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = ChatSpacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StreamingCaret()
                }
            }

            // Plan Card (matching prototype planCard)
            if (message.planItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(ChatSpacing.sm))
                DoraiPlanCard(
                    items = message.planItems,
                    onRunPlan = { onRunPlan?.invoke() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Embedded Dynamic UI block
            if (message.dynamicUi != null) {
                Spacer(modifier = Modifier.height(ChatSpacing.sm))
                DoraiDynamicUiBlock(
                    model = message.dynamicUi,
                    onOptionSelected = { onDynamicUiOptionSelected?.invoke(it) },
                    onConfirm = { selectedId -> onDynamicUiSubmit?.invoke(selectedId) },
                )
            }

            // Action strip (copy / speak / regenerate) with chip hover-press feedback,
            // plus one quiet meta block at the trailing edge: model name over the sent
            // time. Metadata stays on the action row's line instead of stacking a
            // second full-width line under every reply.
            if (message.text.isNotEmpty() || message.sentAt != null) {
                Row(
                    modifier = Modifier.padding(top = ChatSpacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.text.isNotEmpty()) {
                        MessageActionRow(
                            onCopy = { copyToClipboard(message.text) },
                            onRetry = onRegenerate,
                            onSpeak = onSpeak?.let { speak -> { speak(message.id) } },
                            isSpeaking = message.isSpeaking,
                        )
                    }
                    val answeringModel = message.modelName?.takeIf { it.isNotBlank() }
                    if (answeringModel != null || message.sentAt != null) {
                        Spacer(modifier = Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            if (answeringModel != null) {
                                // Model name only — no "answered by" lead-in text.
                                Text(
                                    text = answeringModel,
                                    color = colors.muted,
                                    fontSize = ChatTypography.labelXSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 320.dp),
                                )
                            }
                            if (message.sentAt != null) {
                                Text(
                                    text = formatMessageTimestamp(message.sentAt),
                                    color = colors.muted,
                                    fontSize = ChatTypography.labelXSmall,
                                    // Explicit line height so Bengali digits/matras are not clipped.
                                    lineHeight = 15.sp,
                                    modifier = Modifier.semantics { contentDescription = sentAtCd ?: "" },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Assistant "who" row: brand mark + local badge. The model that answered is shown
 * beside the response actions instead; extracted so consecutive assistant
 * messages can omit it (see ChatMessageRow).
 */
@Composable
private fun AssistantWhoRow(message: ChatMessageItem) {
    val colors = LocalDoraiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp),
    ) {
        // Provider identity icon when known (matches the configured-service card in
        // settings); the generic app logo is the fallback for unknown/legacy paths.
        if (message.serviceIcon != null) {
            Icon(
                painter = painterResource(message.serviceIcon),
                contentDescription = null, // decorative — the model name text follows
                tint = Color.Unspecified,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Icon(
                painter = painterResource(Res.drawable.logo),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        DoraiProviderBadge(isLocal = message.isModelLocal, iconOnly = true)
    }
}

/** Formats an epoch-millis timestamp as HH:mm (24h, local zone). Returns "" on failure. */
private fun formatMessageTimestamp(epochMs: Long): String = try {
    val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    "${dt.hour.toString().padStart(2, '0')}:${dt.minute.toString().padStart(2, '0')}"
} catch (_: Exception) {
    ""
}

/** Blinking trailing bar shown on the in-flight assistant message. Static when reduced motion is on. */
@Composable
private fun StreamingCaret(modifier: Modifier = Modifier) {
    val colors = LocalDoraiColors.current
    if (prefersReducedMotion()) {
        Box(
            modifier
                .size(width = 8.dp, height = 18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.primary),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "streamingCaret")
    val alpha by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 550), RepeatMode.Reverse),
        label = "caretAlpha",
    )
    Box(
        modifier
            .size(width = 8.dp, height = 18.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.primary.copy(alpha = alpha)),
    )
}

/**
 * Renders a base64-encoded image attachment. Decoding (Base64 -> bytes -> ImageBitmap) happens
 * off the main thread via [getBackgroundDispatcher]; the composition only observes the result.
 */
@OptIn(ExperimentalEncodingApi::class)
@Composable
private fun AttachmentImage(
    data: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(data) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(data) {
        bitmap = withContext(getBackgroundDispatcher()) {
            try {
                decodeToImageBitmap(Base64.decode(data))
            } catch (_: Exception) {
                null
            }
        }
    }
    val image = bitmap ?: return
    // F20: tapping an attachment opens the same full-screen viewer used by markdown
    // images, instead of leaving a generic, non-interactive thumbnail.
    val showFullScreen = LocalShowFullScreenImage.current
    Image(
        bitmap = image,
        contentDescription = contentDescription,
        modifier = modifier
            .widthIn(max = 200.dp)
            .heightIn(max = 360.dp)
            .clip(RoundedCornerShape(10.dp))
            .doraiHoverSurface(
                shape = RoundedCornerShape(10.dp),
                interactionSource = remember { MutableInteractionSource() },
            )
            .clickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = { showFullScreen(image, contentDescription) },
            )
            .padding(bottom = 6.dp),
        contentScale = ContentScale.Fit,
    )
}
