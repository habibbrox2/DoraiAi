package com.dorai.ai.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.Platform
import com.dorai.ai.data.SmsDraft
import com.dorai.ai.documents.DocumentStatus
import com.dorai.ai.isPlatformMobile
import com.dorai.ai.network.UiError
import com.dorai.ai.prefersReducedMotion
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.chat.ChatTypography
import com.dorai.ai.ui.chat.composables.AnimatedTypingDots
import com.dorai.ai.ui.chat.composables.ChatCommandPalette
import com.dorai.ai.ui.chat.composables.FreeProviderSuggestionsPanel
import com.dorai.ai.ui.chat.composables.HeartbeatBanner
import com.dorai.ai.ui.chat.composables.PendingSmsBanners
import com.dorai.ai.ui.chat.composables.uiErrorText
import com.dorai.ai.ui.components.v2.DoraiComposer
import com.dorai.ai.ui.components.v2.DoraiModeSelector
import com.dorai.ai.ui.components.v2.DoraiProviderBadge
import com.dorai.ai.ui.dynamicui.FrozenSubmission
import com.dorai.ai.ui.sandbox.SandboxTabsContent
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.action_close
import dorai.composeapp.generated.resources.chat_account_settings
import dorai.composeapp.generated.resources.chat_choose_model
import dorai.composeapp.generated.resources.chat_dismiss
import dorai.composeapp.generated.resources.chat_history_cd
import dorai.composeapp.generated.resources.chat_jump_to_latest
import dorai.composeapp.generated.resources.chat_retry
import dorai.composeapp.generated.resources.chat_voice_cancel
import dorai.composeapp.generated.resources.chat_voice_stop_and_send
import dorai.composeapp.generated.resources.composer_remove_document
import dorai.composeapp.generated.resources.composer_stop
import dorai.composeapp.generated.resources.composer_stop_voice
import dorai.composeapp.generated.resources.document_status_failed
import dorai.composeapp.generated.resources.document_status_processing
import dorai.composeapp.generated.resources.document_status_ready
import dorai.composeapp.generated.resources.ic_file
import dorai.composeapp.generated.resources.logo
import dorai.composeapp.generated.resources.new_chat_content_description
import dorai.composeapp.generated.resources.status_active
import dorai.composeapp.generated.resources.status_not_set_up
import dorai.composeapp.generated.resources.status_working
import dorai.composeapp.generated.resources.waiting_thinking
import dorai.composeapp.generated.resources.workspace_tab_terminal
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatDetailPane(
    messages: List<ChatMessageItem>,
    currentModelName: String,
    isModelLocal: Boolean,
    selectedModeId: String,
    onModeSelected: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    isStreaming: Boolean,
    onStopStreaming: (() -> Unit)?,
    onRegenerate: (() -> Unit)?,
    onOpenModelPicker: (() -> Unit)?,
    onOpenDrawer: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onAllowOnce: ((String) -> Unit)? = null,
    onAllowSession: ((String) -> Unit)? = null,
    onDeny: ((String) -> Unit)? = null,
    onRetryTool: ((String) -> Unit)? = null,
    onAskFixTool: ((String) -> Unit)? = null,
    onDynamicUiOptionSelected: ((String) -> Unit)? = null,
    onDynamicUiSubmit: ((String) -> Unit)? = null,
    isInteractiveMode: Boolean = false,
    frozenByAssistantId: Map<String, FrozenSubmission> = emptyMap(),
    onUiCallback: ((String, Map<String, String>) -> Unit)? = null,
    /** True while the conversation is being restored from storage at cold start. */
    isRestoringConversation: Boolean = false,
    composerPrefill: String? = null,
    onConsumeComposerPrefill: (() -> Unit)? = null,
    onRunPlan: (() -> Unit)? = null,
    onSpeak: ((String) -> Unit)? = null,
    files: ImmutableList<PlatformFile> = persistentListOf(),
    onRemoveFile: ((PlatformFile) -> Unit)? = null,
    documents: ImmutableList<ChatDocumentItem> = persistentListOf(),
    onRemoveDocument: ((String) -> Unit)? = null,
    onAttachFile: (() -> Unit)? = null,
    onAttachImage: (() -> Unit)? = null,
    onMicClick: (() -> Unit)? = null,
    /** True while a voice turn is capturing speech; the mic button becomes a stop button. */
    isVoiceRecording: Boolean = false,
    /** Short status line shown under the composer while a voice turn is running. */
    voiceStatusText: String? = null,
    /** Stop-and-send for the voice surface; falls back to [onMicClick] when null. */
    onStopVoice: (() -> Unit)? = null,
    /** Discard-and-close for the voice surface; falls back to [onMicClick] when null. */
    onCancelVoice: (() -> Unit)? = null,
    hasUnreadHeartbeat: Boolean = false,
    onHeartbeatTap: (() -> Unit)? = null,
    onHeartbeatDismiss: (() -> Unit)? = null,
    smsDrafts: ImmutableList<SmsDraft> = persistentListOf(),
    onSendSms: ((String) -> Unit)? = null,
    onDiscardSms: ((String) -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    conversations: List<ChatConversationSummary> = emptyList(),
    onOpenConversation: ((String) -> Unit)? = null,
    onNavigateToWorkspace: (() -> Unit)? = null,
    maxContextTokens: Int? = null,
    warning: StringResource? = null,
    error: UiError? = null,
    showFreeProviderSuggestions: Boolean = false,
    onRetryError: (() -> Unit)? = null,
    onDismissError: (() -> Unit)? = null,
    /**
     * Optional focus handle for the composer. Callers that open modal sheets over the
     * chat (model picker, attach sheet) pass theirs so focus can return to the input
     * when the sheet closes. When null, the pane creates its own.
     */
    composerFocusRequester: FocusRequester? = null,
    recentPrompts: List<String> = emptyList(),
    /** Installed skills, surfaced in the composer's `/` autocomplete. */
    skills: ImmutableList<com.dorai.ai.skills.SkillManifest> = persistentListOf(),
    /** False when no provider/model is configured; the header dot reads "not set up" instead of "active". */
    hasConfiguredModel: Boolean = true,
) {
    val colors = LocalDoraiColors.current
    val widthClass = LocalDoraiWindowWidthClass.current
    val listState = rememberLazyListState()
    // Share/Assist/Design-chat prefill: seed the composer from the incoming prompt.
    var composerInput by remember { mutableStateOf(composerPrefill.orEmpty()) }
    // Focus handle for the composer text field. Callers (modal sheets closing, prefill
    // arriving) focus the input instead of leaving the screen without a focus target.
    val localComposerFocus = remember { FocusRequester() }
    val composerFocus = composerFocusRequester ?: localComposerFocus
    // Consume prefills that arrive after composition (e.g. a share intent that cold-started the app)
    // exactly once per distinct prefill value.
    LaunchedEffect(composerPrefill) {
        val prefill = composerPrefill ?: return@LaunchedEffect
        composerInput = prefill
        onConsumeComposerPrefill?.invoke()
        if (prefill.isNotBlank()) {
            runCatching { composerFocus.requestFocus() }
        }
    }
    var paletteVisible by remember { mutableStateOf(false) }
    // Inline sandbox surface (SAND-001): shown in place of the conversation when true.
    var sandboxVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Follow-the-tail state. `pinnedToTail` is durable "the user is following the newest output"
    // state rather than a layout snapshot sampled at a single instant
    // (docs/audit/chat-streaming-ui-invalidation-audit-2026-11-09.md, finding 3): dragging away from
    // the bottom unpins it, coming back (or tapping jump-to-latest) pins it again, and a prompt the
    // user just sent always re-pins. An answer therefore cannot be generated below the fold while
    // the user believes they are at the bottom.
    var pinnedToTail by remember { mutableStateOf(true) }
    // Opening a chat must not jump away from the restored position, so the follow effect skips its
    // first run and only starts following on the next content change (new prompt, new stream).
    var followingArmed by remember { mutableStateOf(false) }
    val lastMessage = messages.lastOrNull()
    // First-token card visibility, derived once and shared with the follow effect so both agree on
    // whether a trailing item exists below the messages.
    val showStreamingTail = isStreaming &&
        (
            lastMessage == null || lastMessage.isUser ||
                (
                    lastMessage.text.isEmpty() && lastMessage.reasoningSegments.isEmpty() &&
                        !lastMessage.isThinking && lastMessage.toolExecutions.isEmpty() &&
                        lastMessage.dynamicUi == null && lastMessage.planItems.isEmpty()
                    )
            )
    val followTextLength = lastMessage?.text?.length ?: 0
    // Reasoning and tool blocks change the newest item's height too (attached when the turn ends).
    val followExtraHeight = (lastMessage?.reasoningSegments?.size ?: 0) + (lastMessage?.toolExecutions?.size ?: 0)
    val lastUserId = messages.lastOrNull { it.isUser }?.id

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow true
            total == 0 || lastVisible >= total - 1
        }.collect { atBottom -> pinnedToTail = atBottom }
    }

    // Sending (or restoring) a prompt re-pins: the reply to it must be followed.
    LaunchedEffect(lastUserId) {
        if (lastUserId != null) pinnedToTail = true
    }

    // Follow the streaming tail while pinned. Keyed on the newest text length (not just message
    // count) so token-by-token growth keeps the list scrolled, and aligned to the newest item's end
    // so a message taller than the viewport shows its latest text instead of its first line.
    // Never scrolls while the list is being dragged or flung: the gesture wins, and the pin above
    // decides afterwards whether following continues.
    LaunchedEffect(messages.size, followTextLength, followExtraHeight, showStreamingTail) {
        if (!followingArmed) {
            followingArmed = true
            return@LaunchedEffect
        }
        if (messages.isEmpty() || !pinnedToTail || listState.isScrollInProgress) return@LaunchedEffect
        val targetIndex = if (showStreamingTail) messages.size else messages.lastIndex
        val info = listState.layoutInfo
        val viewport = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(0)
        val target = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        val endOffset = target?.let { (it.size - viewport).coerceAtLeast(0) } ?: 0
        listState.scrollToItem(targetIndex, endOffset)
        // Layout is one frame behind composition, so the item measured above may have grown since.
        // Settle once so text that arrived in the same frame is not left below the fold.
        withFrameNanos { }
        val settled = listState.layoutInfo
        val overflow = settled.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            ?.let { it.offset + it.size - settled.viewportEndOffset }
            ?: 0
        if (overflow > 0) listState.scrollBy(overflow.toFloat())
    }

    // imePadding is provided by DoraiAdaptiveScaffold at the shell level.
    // Do NOT add a second imePadding here (double keyboard offset).
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .onPreviewKeyEvent { keyEvent ->
                if (!isPlatformMobile &&
                    keyEvent.type == KeyEventType.KeyDown &&
                    (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) &&
                    keyEvent.key == Key.K
                ) {
                    paletteVisible = !paletteVisible
                    true
                } else {
                    false
                }
            },
    ) {
        val modelStatusDescription = stringResource(
            when {
                !hasConfiguredModel -> Res.string.status_not_set_up
                isStreaming -> Res.string.status_working
                else -> Res.string.status_active
            },
        )
        // Chat Top Bar (56dp minimum height matching prototype header.top; it grows with
        // the system font scale instead of clipping the controls).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = ChatSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (widthClass.isCompact && onOpenDrawer != null) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = stringResource(Res.string.chat_history_cd),
                        tint = colors.text,
                    )
                }
                Spacer(modifier = Modifier.width(ChatSpacing.xs))
            }

            // Model pill with dropdown chevron (matching prototype)
            val modelPillHover = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(CircleShape)
                    .background(colors.surface2)
                    .border(1.dp, colors.line, CircleShape)
                    .doraiHoverSurface(
                        shape = CircleShape,
                        interactionSource = modelPillHover,
                        hoverColor = colors.surface2.copy(alpha = 0.85f),
                    )
                    .clickable(onClickLabel = stringResource(Res.string.chat_choose_model), role = androidx.compose.ui.semantics.Role.Button) { onOpenModelPicker?.invoke() }
                    .semantics { stateDescription = modelStatusDescription }
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = ChatSpacing.md, vertical = ChatSpacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !hasConfiguredModel -> colors.muted
                                    isStreaming -> colors.primary
                                    else -> colors.ok
                                },
                            ),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = currentModelName,
                        color = colors.text,
                        fontSize = ChatTypography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    DoraiProviderBadge(isLocal = isModelLocal, iconOnly = true)
                    Spacer(modifier = Modifier.width(ChatSpacing.xs))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        // decorative — the pill's onClickLabel carries the action name
                        contentDescription = null,
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // The active-mode picker lives directly above the composer (see the
            // composer section below); the top bar keeps only the model pill and
            // icon actions so narrow screens do not truncate them.

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = onNewChat, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(Res.string.new_chat_content_description),
                    tint = colors.text,
                )
            }

            if (widthClass.isCompact && onNavigateToSettings != null) {
                IconButton(onClick = onNavigateToSettings, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = stringResource(Res.string.chat_account_settings),
                        tint = colors.text,
                    )
                }
            }
            if (sandboxVisible) {
                IconButton(onClick = { sandboxVisible = false }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.action_close),
                        tint = colors.text,
                    )
                }
            } else {
                IconButton(onClick = { sandboxVisible = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = stringResource(Res.string.workspace_tab_terminal),
                        tint = colors.text,
                    )
                }
            }
        }

        HorizontalDivider(color = colors.line.copy(alpha = 0.5f), thickness = 1.dp)

        // Proactive Heartbeat and SMS Banners
        if (hasUnreadHeartbeat && onHeartbeatTap != null && onHeartbeatDismiss != null) {
            HeartbeatBanner(
                visible = true,
                onTap = onHeartbeatTap,
                onDismiss = onHeartbeatDismiss,
            )
        }
        if (smsDrafts.isNotEmpty() && onSendSms != null && onDiscardSms != null) {
            PendingSmsBanners(
                drafts = smsDrafts,
                onSend = onSendSms,
                onDiscard = onDiscardSms,
            )
        }
        warning?.let { warningRes ->
            Text(
                text = stringResource(warningRes),
                color = colors.err,
                fontSize = ChatTypography.labelSmall,
                lineHeight = ChatTypography.lineHeightTight,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ChatSpacing.md, vertical = ChatSpacing.sm),
            )
        }

        // Main Messages / Empty State Area with quiet Meridian top aurora
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind {
                    val radius = (size.width.coerceAtLeast(size.height) * 0.65f).coerceAtLeast(1f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(colors.primary.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = radius,
                        ),
                    )
                },
        ) {
            if (sandboxVisible) {
                // Inline sandbox (Terminal/Files/Packages) over the conversation area (SAND-001).
                // Guarded like SandboxTabsContent itself: Koin is unavailable in previews/screenshots.
                if (LocalInspectionMode.current) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    val sandboxViewModel: com.dorai.ai.ui.settings.SandboxViewModel = koinViewModel()
                    val sandboxState by sandboxViewModel.state.collectAsStateWithLifecycle()
                    SandboxTabsContent(
                        sandboxState = sandboxState,
                        onSetupSandbox = sandboxViewModel::onSetupSandbox,
                        onCancelSandbox = sandboxViewModel::onCancelSandbox,
                        onSelectDistro = sandboxViewModel::onSelectDistro,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (isVoiceRecording) {
                VoiceOrbSurface(
                    statusText = voiceStatusText,
                    onStop = onStopVoice ?: onMicClick,
                    onCancel = onCancelVoice ?: onMicClick,
                )
            } else if (messages.isEmpty() && isRestoringConversation) {
                // Restore is still running: keep the shell quiet instead of flashing
                // the "start a conversation" empty state, then swapping content in.
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else if (messages.isEmpty()) {
                ChatEmptyState(
                    selectedModeId = selectedModeId,
                    onSelectQuickPrompt = { prompt: String ->
                        composerInput = prompt
                    },
                    onAttachImage = onAttachImage,
                    onAttachFile = onAttachFile,
                    onNavigateToWorkspace = onNavigateToWorkspace,
                    recentPrompts = recentPrompts,
                )
            } else {
                // Centered max-width column for large windows (was unbounded).
                val lastAssistantId = remember(messages) { messages.lastOrNull { !it.isUser }?.id }
                // Only the newest assistant answer accepts dorai-ui callbacks; anything older is
                // either read-only (batch replies) or already frozen by the user's recorded
                // submission (frozenByAssistantId).
                val lastAssistantIndex = remember(messages) { messages.indexOfLast { !it.isUser } }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // Scrollbar affordance for desktop — shows scroll position on hover/focus
                    val showScrollbar = !isPlatformMobile && listState.layoutInfo.visibleItemsInfo.isNotEmpty()
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .widthIn(max = ChatAdaptivePolicy.conversationColumnMax)
                                .fillMaxSize()
                                .padding(horizontal = ChatSpacing.md),
                            contentPadding = PaddingValues(top = 16.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                                // Consecutive assistant messages render as one continued block:
                                // hide the repeated logo + model header on follow-ups.
                                val showHeader = index == 0 || messages[index - 1].isUser
                                val frozenForMessage = frozenByAssistantId[msg.id]
                                // Visual connector for grouped assistant messages (no header = continuation)
                                val showConnector = !showHeader && !msg.isUser
                                if (showConnector) {
                                    // Thin vertical line connecting consecutive assistant messages
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = ChatSpacing.xxs, bottom = ChatSpacing.xxs, start = 26.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 2.dp, height = 16.dp)
                                                .background(colors.line.copy(alpha = 0.3f))
                                                .align(Alignment.TopStart),
                                        )
                                    }
                                }
                                ChatMessageRow(
                                    message = msg,
                                    showHeader = showHeader,
                                    showStreamingCaret = isStreaming && index == messages.lastIndex && !msg.isUser,
                                    onRegenerate = if (msg.id == lastAssistantId) onRegenerate else null,
                                    onSpeak = onSpeak,
                                    onAllowOnce = onAllowOnce,
                                    onAllowSession = onAllowSession,
                                    onDeny = onDeny,
                                    onRetryTool = onRetryTool,
                                    onAskFixTool = onAskFixTool,
                                    onDynamicUiOptionSelected = onDynamicUiOptionSelected,
                                    onDynamicUiSubmit = onDynamicUiSubmit,
                                    isInteractive = isInteractiveMode && !isStreaming && index == lastAssistantIndex && frozenForMessage == null,
                                    frozen = frozenForMessage,
                                    onUiCallback = onUiCallback,
                                    onRunPlan = onRunPlan,
                                )
                            }
                            if (isStreaming) {
                                if (showStreamingTail) {
                                    item(key = "streaming-tail") {
                                        // Meridian `.think` inline row: quiet typing dots + thinking label + stop.
                                        // No model or provider name here — attribution lives beside the response actions.
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = ChatSpacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            AnimatedTypingDots(dotColor = colors.primary)
                                            Text(
                                                text = stringResource(Res.string.waiting_thinking),
                                                color = colors.muted,
                                                fontSize = ChatTypography.labelSmall,
                                                lineHeight = ChatTypography.lineHeightTight,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (onStopStreaming != null) {
                                                IconButton(
                                                    onClick = onStopStreaming,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Stop,
                                                        contentDescription = stringResource(Res.string.composer_stop),
                                                        tint = colors.muted,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } // closes LazyColumn content lambda

            // Meridian `.jump` pill: icon + localized label
            androidx.compose.animation.AnimatedVisibility(
                visible = !pinnedToTail && messages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = ChatSpacing.sm),
            ) {
                Surface(
                    onClick = {
                        // Follow from here on, and let the next content change settle the scroll
                        // position; animating straight to the last index would hide the newest text
                        // of a message taller than the viewport.
                        pinnedToTail = true
                        scope.launch {
                            if (messages.isNotEmpty()) {
                                // The streaming "thinking" tail is an extra item after the
                                // messages; scrolling to messages.lastIndex would stop short
                                // of it while a reply is starting.
                                val targetIndex = if (isStreaming && showStreamingTail) messages.size else messages.lastIndex
                                listState.animateScrollToItem(targetIndex)
                                // Land on the newest text, not the top of a message taller
                                // than the viewport (same settle as the follow effect).
                                withFrameNanos { }
                                val info = listState.layoutInfo
                                val target = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                                val overflow = target?.let { it.offset + it.size - info.viewportEndOffset } ?: 0
                                if (overflow > 0) listState.scrollBy(overflow.toFloat())
                            }
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = colors.surface2,
                    contentColor = colors.muted,
                    border = BorderStroke(1.dp, colors.line),
                    shadowElevation = 2.dp,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(Res.string.chat_jump_to_latest),
                            color = colors.text,
                            fontSize = ChatTypography.labelSmall,
                            lineHeight = ChatTypography.lineHeightTight,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // Free-tier upsell: when the error qualifies (no configured services), show the
            // free-provider suggestions panel instead of the generic error badge.
            if (error != null && showFreeProviderSuggestions) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = ChatSpacing.lg)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(16.dp)),
                ) {
                    FreeProviderSuggestionsPanel(
                        error = error,
                        retry = { onRetryError?.invoke() },
                        onDismiss = { onDismissError?.invoke() },
                    )
                }
            } else if (error != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(ChatSpacing.lg)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .padding(horizontal = ChatSpacing.md, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ChatSpacing.sm),
                    ) {
                        Text(
                            text = uiErrorText(error),
                            color = colors.text,
                            fontSize = ChatTypography.labelSmall,
                            // Explicit line height keeps Bengali matras and conjuncts
                            // inside the line box instead of being clipped.
                            lineHeight = ChatTypography.lineHeightTight,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (onRetryError != null) {
                            IconButton(
                                onClick = onRetryError,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(Res.string.chat_retry),
                                    tint = colors.text,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (onDismissError != null) {
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(Res.string.chat_dismiss),
                                    tint = colors.muted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer Section at Bottom (centered to match the message column).
        // Hidden while a voice turn runs: the voice surface owns stop/cancel instead.
        if (!isVoiceRecording) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = ChatAdaptivePolicy.conversationColumnMax)
                        .fillMaxWidth()
                        .padding(horizontal = ChatSpacing.md, vertical = ChatSpacing.sm),
                ) {
                    DoraiModeSelector(
                        selectedModeId = selectedModeId,
                        onModeSelected = onModeSelected,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )

                    if (documents.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            documents.forEach { document ->
                                DocumentChip(
                                    document = document,
                                    onRemove = onRemoveDocument?.let { remove -> { remove(document.id) } },
                                )
                            }
                        }
                    }

                    DoraiComposer(
                        value = composerInput,
                        onValueChange = { composerInput = it },
                        onSend = {
                            val prompt = composerInput.trim()
                            if (prompt.isNotEmpty() || files.isNotEmpty()) {
                                composerInput = ""
                                onSendMessage(prompt)
                                // Keep the keyboard anchored to the input after a send so the
                                // user can keep typing without tapping the field again.
                                runCatching { composerFocus.requestFocus() }
                            }
                        },
                        isStreaming = isStreaming,
                        onStopStreaming = onStopStreaming,
                        onAttach = onAttachFile,
                        onMicClick = onMicClick,
                        isVoiceRecording = isVoiceRecording,
                        voiceStatusText = voiceStatusText,
                        files = files,
                        onRemoveFile = onRemoveFile,
                        maxContextTokens = maxContextTokens,
                        focusRequester = composerFocus,
                        skills = skills,
                        onSelectSkill = { skill ->
                            // Replace the composer content with the slash command and let
                            // the user type args before sending.
                            composerInput = "/${skill.id} "
                            runCatching { composerFocus.requestFocus() }
                        },
                    )
                }
            }
        }
    }
    if (paletteVisible) {
        ChatCommandPalette(
            conversations = conversations,
            currentModelName = currentModelName,
            onDismiss = { paletteVisible = false },
            onNewChat = onNewChat,
            onOpenModelPicker = onOpenModelPicker,
            onOpenSettings = onNavigateToSettings,
            onOpenConversation = { id -> onOpenConversation?.invoke(id) },
        )
    }
}

@Composable
private fun DocumentChip(
    document: ChatDocumentItem,
    onRemove: (() -> Unit)?,
) {
    val colors = LocalDoraiColors.current
    val statusText = when (document.status) {
        DocumentStatus.READY -> stringResource(Res.string.document_status_ready)
        DocumentStatus.FAILED -> stringResource(Res.string.document_status_failed)
        else -> stringResource(Res.string.document_status_processing)
    }
    val statusColor = if (document.status == DocumentStatus.FAILED) colors.err else colors.muted
    Surface(
        shape = ChatShapes.statusCard,
        color = colors.surface2,
        border = BorderStroke(1.dp, colors.line),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .padding(start = 10.dp, end = if (onRemove == null) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_file),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(14.dp),
            )
            Column(modifier = Modifier.widthIn(max = 180.dp)) {
                Text(
                    text = document.displayName,
                    color = colors.text,
                    fontSize = ChatTypography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = ChatTypography.labelXSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.composer_remove_document),
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * Full-pane surface shown while a voice turn runs: a gently pulsing orb in the
 * active theme's accent, the current turn status, and two round controls —
 * stop-and-send (keep what was heard) and close (discard the turn). The pulse is
 * dropped when the platform reports reduced motion.
 */
@Composable
private fun VoiceOrbSurface(
    statusText: String?,
    onStop: (() -> Unit)?,
    onCancel: (() -> Unit)?,
) {
    val colors = LocalDoraiColors.current
    val reducedMotion = prefersReducedMotion()
    val transition = rememberInfiniteTransition(label = "voiceOrbPulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "voiceOrbScale",
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .graphicsLayer {
                    val s = if (reducedMotion) 1f else scale
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.primary.copy(alpha = 0.95f),
                            colors.accent.copy(alpha = 0.55f),
                            colors.primary.copy(alpha = 0.12f),
                        ),
                    ),
                ),
        )
        Spacer(modifier = Modifier.height(ChatSpacing.lg))
        if (statusText != null) {
            Text(
                text = statusText,
                color = colors.text,
                style = DoraiTypography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(modifier = Modifier.height(ChatSpacing.xxl))
        Row(horizontalArrangement = Arrangement.spacedBy(ChatSpacing.lg)) {
            IconButton(
                onClick = { onCancel?.invoke() },
                enabled = onCancel != null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surface2),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(Res.string.chat_voice_cancel),
                    tint = colors.text,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = { onStop?.invoke() },
                enabled = onStop != null,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(Res.string.chat_voice_stop_and_send),
                    tint = colors.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(ChatSpacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(ChatSpacing.lg)) {
            Text(
                text = stringResource(Res.string.chat_voice_cancel),
                color = colors.muted,
                fontSize = ChatTypography.labelSmall,
                modifier = Modifier.widthIn(max = 64.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(Res.string.composer_stop_voice),
                color = colors.muted,
                fontSize = ChatTypography.labelSmall,
                modifier = Modifier.widthIn(max = 80.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}
