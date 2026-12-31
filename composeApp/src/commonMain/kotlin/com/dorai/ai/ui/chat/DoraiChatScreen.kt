package com.dorai.ai.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.Platform
import com.dorai.ai.data.SmsDraft
import com.dorai.ai.network.UiError
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.adaptive.DoraiListDetailPaneScaffold
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.dynamicui.FrozenSubmission
import dorai.composeapp.generated.resources.Res
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/**
 * UI v2 Chat screen featuring:
 * - Adaptive list-detail scaffold (History pane + Conversation pane)
 * - Empty state with mode-dependent quick starts
 * - Message timeline with Markdown, code highlighting, tool cards, and dynamic UI blocks
 * - Collapsible reasoning/thinking blocks
 * - Multimodal user attachments rendering
 * - Text-to-speech audio playback action
 * - Data-driven mode selector & multiline composer with file attachment preview chips
 * - Model picker sheet
 */
@Composable
fun DoraiChatScreen(
    messages: List<ChatMessageItem>,
    conversations: List<ChatConversationSummary>,
    currentModelName: String,
    isModelLocal: Boolean,
    selectedModeId: String,
    onModeSelected: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenConversation: (String) -> Unit,
    modifier: Modifier = Modifier,
    activeConversationId: String? = null,
    isStreaming: Boolean = false,
    onStopStreaming: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onOpenModelPicker: (() -> Unit)? = null,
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
    onTogglePinConversation: ((String) -> Unit)? = null,
    onDeleteConversation: ((String) -> Unit)? = null,
    onRenameConversation: ((String, String) -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    onNavigateToWorkspace: (() -> Unit)? = null,
    maxContextTokens: Int? = null,
    warning: StringResource? = null,
    error: UiError? = null,
    showFreeProviderSuggestions: Boolean = false,
    onRetryError: (() -> Unit)? = null,
    onDismissError: (() -> Unit)? = null,
    /** Optional composer focus handle; used by callers that open modal sheets over chat. */
    composerFocusRequester: FocusRequester? = null,
    /** True while the conversation is being restored from storage at cold start. */
    isRestoringConversation: Boolean = false,
    recentPrompts: List<String> = emptyList(),
    /** Installed skills, surfaced in the composer's `/` autocomplete. */
    skills: ImmutableList<com.dorai.ai.skills.SkillManifest> = persistentListOf(),
    /** False when no provider/model is configured; the header status reads "not set up". */
    hasConfiguredModel: Boolean = true,
) {
    val widthClass = LocalDoraiWindowWidthClass.current
    val colors = LocalDoraiColors.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    if (widthClass.isCompact) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        // The drawer is 300dp wide on a normal phone, but never wider
                        // than the screen itself on a small device.
                        .fillMaxWidth()
                        .widthIn(max = 300.dp)
                        .background(colors.surface),
                ) {
                    ChatHistoryPane(
                        conversations = conversations,
                        activeConversationId = activeConversationId,
                        onOpenConversation = { id ->
                            onOpenConversation(id)
                            scope.launch { drawerState.close() }
                        },
                        onNewChat = {
                            onNewChat()
                            scope.launch { drawerState.close() }
                        },
                        onCloseDrawer = { scope.launch { drawerState.close() } },
                        onTogglePin = onTogglePinConversation,
                        onDelete = onDeleteConversation,
                        onRename = onRenameConversation,
                        autoFocusSearch = drawerState.isOpen,
                    )
                }
            },
        ) {
            ChatDetailPane(
                messages = messages,
                currentModelName = currentModelName,
                isModelLocal = isModelLocal,
                selectedModeId = selectedModeId,
                onModeSelected = onModeSelected,
                onSendMessage = onSendMessage,
                onNewChat = onNewChat,
                isStreaming = isStreaming,
                onStopStreaming = onStopStreaming,
                onRegenerate = onRegenerate,
                onOpenModelPicker = onOpenModelPicker,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                conversations = conversations,
                onOpenConversation = onOpenConversation,
                onAllowOnce = onAllowOnce,
                onAllowSession = onAllowSession,
                onDeny = onDeny,
                onRetryTool = onRetryTool,
                onAskFixTool = onAskFixTool,
                onDynamicUiOptionSelected = onDynamicUiOptionSelected,
                onDynamicUiSubmit = onDynamicUiSubmit,
                isInteractiveMode = isInteractiveMode,
                frozenByAssistantId = frozenByAssistantId,
                onUiCallback = onUiCallback,
                composerPrefill = composerPrefill,
                onConsumeComposerPrefill = onConsumeComposerPrefill,
                onRunPlan = onRunPlan,
                onSpeak = onSpeak,
                files = files,
                onRemoveFile = onRemoveFile,
                documents = documents,
                onRemoveDocument = onRemoveDocument,
                onAttachFile = onAttachFile,
                onAttachImage = onAttachImage,
                onMicClick = onMicClick,
                isVoiceRecording = isVoiceRecording,
                voiceStatusText = voiceStatusText,
                onStopVoice = onStopVoice,
                onCancelVoice = onCancelVoice,
                hasUnreadHeartbeat = hasUnreadHeartbeat,
                onHeartbeatTap = onHeartbeatTap,
                onHeartbeatDismiss = onHeartbeatDismiss,
                smsDrafts = smsDrafts,
                onSendSms = onSendSms,
                onDiscardSms = onDiscardSms,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToWorkspace = onNavigateToWorkspace,
                maxContextTokens = maxContextTokens,
                warning = warning,
                error = error,
                showFreeProviderSuggestions = showFreeProviderSuggestions,
                onRetryError = onRetryError,
                onDismissError = onDismissError,
                composerFocusRequester = composerFocusRequester,
                isRestoringConversation = isRestoringConversation,
                recentPrompts = recentPrompts,
                skills = skills,
                hasConfiguredModel = hasConfiguredModel,
            )
        }
    } else {
        DoraiListDetailPaneScaffold(
            listPane = {
                ChatHistoryPane(
                    conversations = conversations,
                    activeConversationId = activeConversationId,
                    onOpenConversation = onOpenConversation,
                    onNewChat = onNewChat,
                    onCloseDrawer = null,
                    onTogglePin = onTogglePinConversation,
                    onDelete = onDeleteConversation,
                    onRename = onRenameConversation,
                )
            },
            detailPane = {
                ChatDetailPane(
                    messages = messages,
                    currentModelName = currentModelName,
                    isModelLocal = isModelLocal,
                    selectedModeId = selectedModeId,
                    onModeSelected = onModeSelected,
                    onSendMessage = onSendMessage,
                    onNewChat = onNewChat,
                    isStreaming = isStreaming,
                    onStopStreaming = onStopStreaming,
                    onRegenerate = onRegenerate,
                    onOpenModelPicker = onOpenModelPicker,
                    onOpenDrawer = null,
                    conversations = conversations,
                    onOpenConversation = onOpenConversation,
                    onAllowOnce = onAllowOnce,
                    onAllowSession = onAllowSession,
                    onDeny = onDeny,
                    onRetryTool = onRetryTool,
                    onAskFixTool = onAskFixTool,
                    onDynamicUiOptionSelected = onDynamicUiOptionSelected,
                    onDynamicUiSubmit = onDynamicUiSubmit,
                    isInteractiveMode = isInteractiveMode,
                    frozenByAssistantId = frozenByAssistantId,
                    onUiCallback = onUiCallback,
                    composerPrefill = composerPrefill,
                    onConsumeComposerPrefill = onConsumeComposerPrefill,
                    onRunPlan = onRunPlan,
                    onSpeak = onSpeak,
                    files = files,
                    onRemoveFile = onRemoveFile,
                    documents = documents,
                    onRemoveDocument = onRemoveDocument,
                    onAttachFile = onAttachFile,
                    onAttachImage = onAttachImage,
                    onMicClick = onMicClick,
                    hasUnreadHeartbeat = hasUnreadHeartbeat,
                    onHeartbeatTap = onHeartbeatTap,
                    onHeartbeatDismiss = onHeartbeatDismiss,
                    smsDrafts = smsDrafts,
                    onSendSms = onSendSms,
                    onDiscardSms = onDiscardSms,
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToWorkspace = onNavigateToWorkspace,
                    maxContextTokens = maxContextTokens,
                    warning = warning,
                    error = error,
                    showFreeProviderSuggestions = showFreeProviderSuggestions,
                    onRetryError = onRetryError,
                    onDismissError = onDismissError,
                    isVoiceRecording = isVoiceRecording,
                    voiceStatusText = voiceStatusText,
                    onStopVoice = onStopVoice,
                    onCancelVoice = onCancelVoice,
                    composerFocusRequester = composerFocusRequester,
                    isRestoringConversation = isRestoringConversation,
                    recentPrompts = recentPrompts,
                    skills = skills,
                    hasConfiguredModel = hasConfiguredModel,
                )
            },
            modifier = modifier,
        )
    }
}
