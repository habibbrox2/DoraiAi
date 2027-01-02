package com.dorai.ai.ui.chat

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.PlatformBackHandler
import com.dorai.ai.data.AppSettings
import com.dorai.ai.data.AutoModelSelection
import com.dorai.ai.data.ExecutionLocation
import com.dorai.ai.data.Service
import com.dorai.ai.data.imageExtensions
import com.dorai.ai.documents.DocumentValidator
import com.dorai.ai.exitApp
import com.dorai.ai.getBackgroundDispatcher
import com.dorai.ai.permissionQualifier
import com.dorai.ai.text.graphemeSafeTruncateWithEllipsis
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.tools.AppPermission
import com.dorai.ai.tools.PermissionController
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.components.DoraiSearchField
import com.dorai.ai.ui.components.v2.DoraiModalSheet
import com.dorai.ai.ui.components.v2.DoraiProviderBadge
import com.dorai.ai.ui.components.v2.DoraiStatusBadge
import com.dorai.ai.ui.dynamicui.toSpeakableText
import com.dorai.ai.ui.handCursor
import com.dorai.ai.voice.VoiceError
import com.dorai.ai.voice.VoiceModeState
import com.dorai.ai.voice.toVoiceSentences
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_active_badge
import dorai.composeapp.generated.resources.chat_attach_document
import dorai.composeapp.generated.resources.chat_attach_file
import dorai.composeapp.generated.resources.chat_attach_photo
import dorai.composeapp.generated.resources.chat_attach_title
import dorai.composeapp.generated.resources.chat_auto_model
import dorai.composeapp.generated.resources.chat_auto_model_hint
import dorai.composeapp.generated.resources.chat_auto_model_label
import dorai.composeapp.generated.resources.chat_manage_providers
import dorai.composeapp.generated.resources.chat_model_picker_empty
import dorai.composeapp.generated.resources.chat_model_picker_no_results
import dorai.composeapp.generated.resources.chat_model_picker_title
import dorai.composeapp.generated.resources.chat_picker_free_service
import dorai.composeapp.generated.resources.chat_press_back_to_exit
import dorai.composeapp.generated.resources.chat_privacy_cloud
import dorai.composeapp.generated.resources.chat_privacy_local
import dorai.composeapp.generated.resources.chat_prompt_fix_tool
import dorai.composeapp.generated.resources.chat_prompt_run_plan
import dorai.composeapp.generated.resources.chat_voice_busy
import dorai.composeapp.generated.resources.chat_voice_disabled
import dorai.composeapp.generated.resources.chat_voice_listening
import dorai.composeapp.generated.resources.chat_voice_network_required
import dorai.composeapp.generated.resources.chat_voice_no_speech
import dorai.composeapp.generated.resources.chat_voice_permission_denied
import dorai.composeapp.generated.resources.chat_voice_speaking
import dorai.composeapp.generated.resources.chat_voice_thinking
import dorai.composeapp.generated.resources.chat_voice_transcribing
import dorai.composeapp.generated.resources.chat_voice_unavailable
import dorai.composeapp.generated.resources.chat_voice_unknown_error
import dorai.composeapp.generated.resources.ic_file
import dorai.composeapp.generated.resources.ic_image
import dorai.composeapp.generated.resources.model_not_configured
import dorai.composeapp.generated.resources.settings_model_label
import dorai.composeapp.generated.resources.settings_model_loading
import dorai.composeapp.generated.resources.settings_model_search
import dorai.composeapp.generated.resources.snackbar_conversation_deleted
import dorai.composeapp.generated.resources.snackbar_undo
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import nl.marc_apps.tts.TextToSpeechInstance
import nl.marc_apps.tts.errors.TextToSpeechSynthesisInterruptedError
import nl.marc_apps.tts.experimental.ExperimentalVoiceApi
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Production-connected bridge that hooks the UI v2 [DoraiChatScreen] directly into [ChatViewModel].
 * This fully implements all Chat capabilities: multimodal attachments, Markdown formatting,
 * collapsible reasoning/thinking blocks, TTS speech, tool authorization approvals, dynamic UI,
 * proactive heartbeat & SMS banners, conversation management, and undo actions.
 */
@OptIn(ExperimentalVoiceApi::class)
@Composable
fun DoraiChatScreenConnected(
    viewModel: ChatViewModel,
    textToSpeech: TextToSpeechInstance? = null,
    onNavigateToDashboard: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToWorkspace: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val appSettings: AppSettings = koinInject()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Voice Mode. The microphone permission is raised from here because the system
    // prompt has to come from an Activity; the turn itself is driven by the ViewModel.
    val recordAudioPermission: PermissionController =
        koinInject(permissionQualifier(AppPermission.RECORD_AUDIO))
    val isVoiceModeEnabled by appSettings.voiceModeEnabledFlow.collectAsStateWithLifecycle()

    val selectedModeId = uiState.selectedAgentModeId
    var showModelPicker by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }

    // Precompute timeline relationships (reasoning blocks, frozen forms, etc.)
    val timelineData = remember(uiState.history, uiState.isLoading) {
        deriveChatTimelineData(uiState.history, uiState.isLoading)
    }
    val reasoningByAssistantId = timelineData.reasoningSegmentsByAssistantId

    val messages = remember(
        uiState.history,
        uiState.pendingToolConfirmations,
        uiState.isSpeaking,
        uiState.isSpeakingContentId,
        reasoningByAssistantId,
        uiState.availableServices,
    ) {
        groupHistoryToChatMessages(
            history = uiState.history,
            pendingToolConfirmations = uiState.pendingToolConfirmations,
            reasoningByAssistantId = reasoningByAssistantId,
            isSpeaking = uiState.isSpeaking,
            isSpeakingContentId = uiState.isSpeakingContentId,
            availableServices = uiState.availableServices,
        )
    }

    val conversations = remember(
        uiState.savedConversations,
        uiState.pendingConversationDeletion,
    ) {
        val pendingId = uiState.pendingConversationDeletion
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val oneDayMs = 24 * 60 * 60 * 1000L
        // Every summary carries its own last-message snippet, so search and row
        // previews are consistent across open and saved conversations.
        uiState.savedConversations
            .filter { it.id != pendingId }
            .map { conv ->
                ChatConversationSummary(
                    id = conv.id,
                    title = conv.title,
                    preview = conv.preview,
                    isToday = (now - conv.updatedAt) < oneDayMs,
                    isPinned = conv.isPinned,
                )
            }
    }

    val activeService = uiState.availableServices.firstOrNull()
    // Single source of truth for the header pill: it uses the exact same localized label as
    // the "Auto" row in the picker, so the pill always mirrors the sheet (F2).
    val currentModelName = if (uiState.isAutoModelSelected) {
        stringResource(Res.string.chat_auto_model_label)
    } else {
        activeService?.serviceName ?: stringResource(Res.string.model_not_configured)
    }
    val isModelLocal = activeService?.executionLocation == ExecutionLocation.LOCAL
    val maxContextTokens = remember(activeService) {
        val modelId = activeService?.modelId ?: activeService?.serviceId ?: ""
        if (modelId.isNotBlank()) com.dorai.ai.data.ModelCatalog.estimateContextWindow(modelId) else null
    }

    // File & image picker launchers for composer attachments
    val allowFileAttachment = uiState.supportedFileExtensions.isNotEmpty()
    val filePickerLauncher = if (allowFileAttachment) {
        rememberFilePickerLauncher(
            type = FileKitType.File(extensions = uiState.supportedFileExtensions),
        ) { file ->
            if (file != null) uiState.actions.addFile(file)
        }
    } else {
        null
    }

    val imagePickerLauncher = rememberFilePickerLauncher(
        type = FileKitType.File(extensions = imageExtensions.toList()),
    ) { file ->
        if (file != null) uiState.actions.addFile(file)
    }

    // Document Intelligence picker: plain-text family documents only in this slice.
    val documentPickerLauncher = rememberFilePickerLauncher(
        type = FileKitType.File(extensions = DocumentValidator.supportedExtensions.toList()),
    ) { file ->
        if (file != null) uiState.actions.addDocument(file)
    }

    // Snackbar notifications
    LaunchedEffect(uiState.snackbarMessage) {
        val resource = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(getString(resource))
        uiState.actions.clearSnackbar()
    }

    val deletedMessage = stringResource(Res.string.snackbar_conversation_deleted)
    val undoLabel = stringResource(Res.string.snackbar_undo)
    val doubleBackToExitMessage = stringResource(Res.string.chat_press_back_to_exit)

    // Voice status line shown under the composer while a voice turn is running.
    val voiceStatusText = when (uiState.voiceState) {
        VoiceModeState.LISTENING -> stringResource(Res.string.chat_voice_listening)
        VoiceModeState.TRANSCRIBING -> stringResource(Res.string.chat_voice_transcribing)
        VoiceModeState.THINKING -> stringResource(Res.string.chat_voice_thinking)
        VoiceModeState.SPEAKING -> stringResource(Res.string.chat_voice_speaking)
        VoiceModeState.IDLE -> null
    }

    val voiceDisabledMessage = stringResource(Res.string.chat_voice_disabled)
    val voicePermissionDeniedMessage = stringResource(Res.string.chat_voice_permission_denied)
    val voiceErrorMessage = when (uiState.voiceError) {
        VoiceError.PERMISSION_DENIED -> stringResource(Res.string.chat_voice_permission_denied)
        VoiceError.RECOGNIZER_UNAVAILABLE -> stringResource(Res.string.chat_voice_unavailable)
        VoiceError.NO_SPEECH_DETECTED -> stringResource(Res.string.chat_voice_no_speech)
        VoiceError.NETWORK_REQUIRED -> stringResource(Res.string.chat_voice_network_required)
        VoiceError.BUSY -> stringResource(Res.string.chat_voice_busy)
        VoiceError.CANCELLED -> null
        VoiceError.UNKNOWN -> stringResource(Res.string.chat_voice_unknown_error)
        null -> null
    }

    LaunchedEffect(uiState.voiceError) {
        val message = voiceErrorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
    }
    LaunchedEffect(uiState.pendingConversationDeletion) {
        val pendingId = uiState.pendingConversationDeletion ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = deletedMessage,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) {
            uiState.actions.undoDeleteConversation()
        }
    }

    // Ported from legacy ChatScreen: the plain error toast auto-dismisses after 6s.
    // The free-provider suggestions panel is a recovery surface, not a toast, so it
    // stays until the user dismisses it or retries successfully.
    LaunchedEffect(uiState.error) {
        if (uiState.error == null) return@LaunchedEffect
        if (uiState.showFreeProviderSuggestions) return@LaunchedEffect
        kotlinx.coroutines.delay(6000)
        uiState.actions.clearError()
    }

    // Double-back to exit handling
    var lastBackPressTime by remember { mutableStateOf(0L) }
    PlatformBackHandler(enabled = true) {
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (now - lastBackPressTime < 2000L) {
            exitApp()
        } else {
            lastBackPressTime = now
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = doubleBackToExitMessage,
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    // A voice turn speaks the answer back. The ViewModel decides which reply belongs
    // to the voice turn; this side only speaks it.
    LaunchedEffect(uiState.voiceReplyToSpeak) {
        val reply = uiState.voiceReplyToSpeak ?: return@LaunchedEffect
        uiState.actions.markVoiceReplySpoken()
        val engine = textToSpeech ?: return@LaunchedEffect
        uiState.actions.setVoiceSpeaking(true)
        scope.launch(getBackgroundDispatcher()) {
            try {
                speakAssistantReply(
                    textToSpeech = engine,
                    appSettings = appSettings,
                    rawText = reply.text,
                    onSpeaking = { speaking -> uiState.actions.setIsSpeaking(speaking, reply.id) },
                )
            } finally {
                uiState.actions.setVoiceSpeaking(false)
            }
        }
    }

    val composerFocusRequester = remember { FocusRequester() }
    // When a modal sheet over the chat closes (scrim tap, selection, or explicit
    // dismiss), put keyboard focus back on the composer so the user can keep typing.
    val refocusComposer: () -> Unit = {
        runCatching { composerFocusRequester.requestFocus() }
    }
    val fixToolPrompt = stringResource(Res.string.chat_prompt_fix_tool)
    val runPlanPrompt = stringResource(Res.string.chat_prompt_run_plan)
    val recentChatPrompts = if (messages.isEmpty()) appSettings.getRecentChatPrompts() else emptyList()

    Box(modifier = modifier.fillMaxSize()) {
        DoraiChatScreen(
            messages = messages,
            conversations = conversations,
            currentModelName = currentModelName,
            isModelLocal = isModelLocal,
            hasConfiguredModel = activeService != null,
            selectedModeId = selectedModeId,
            onModeSelected = { uiState.actions.setAgentMode(it) },
            onSendMessage = { prompt ->
                appSettings.recordRecentChatPrompt(prompt)
                uiState.actions.ask(prompt)
            },
            onNewChat = { uiState.actions.startNewChat() },
            onOpenConversation = { id -> uiState.actions.loadConversation(id) },
            activeConversationId = uiState.currentConversationId,
            isStreaming = uiState.isLoading,
            onStopStreaming = { uiState.actions.cancel() },
            onRegenerate = { uiState.actions.regenerate() },
            onOpenModelPicker = {
                showModelPicker = true
                // The provider's model list is fetched on demand; without this the picker (and
                // "Auto", which walks that list) would only ever show the stored selection.
                uiState.actions.loadModels()
            },
            onAllowOnce = { toolCallId ->
                uiState.actions.confirmToolExecution(toolCallId, true, false, false)
            },
            onAllowSession = { toolCallId ->
                uiState.actions.confirmToolExecution(toolCallId, false, false, true)
            },
            onDeny = { toolCallId ->
                uiState.actions.denyToolExecution(toolCallId)
            },
            onRetryTool = {
                uiState.actions.regenerate()
            },
            onAskFixTool = {
                uiState.actions.ask(fixToolPrompt)
            },
            onRunPlan = {
                uiState.actions.setAgentMode("build")
                uiState.actions.ask(runPlanPrompt)
            },
            onSpeak = { messageId ->
                val msg = messages.find { it.id == messageId }
                if (msg != null && textToSpeech != null) {
                    if (uiState.isSpeaking && uiState.isSpeakingContentId == messageId) {
                        textToSpeech.stop()
                        uiState.actions.setIsSpeaking(false, messageId)
                    } else {
                        scope.launch(getBackgroundDispatcher()) {
                            textToSpeech.stop()
                            uiState.actions.setIsSpeaking(true, messageId)
                            try {
                                try {
                                    textToSpeech.rate = appSettings.getTtsRate()
                                } catch (_: Exception) {}
                                try {
                                    textToSpeech.pitch = appSettings.getTtsPitch()
                                } catch (_: Exception) {}
                                try {
                                    textToSpeech.volume = (appSettings.getTtsVolume() * 100).toInt()
                                } catch (_: Exception) {}
                                // Bengali/English: pick a voice matching the app language when the
                                // engine's current voice doesn't speak it (Google TTS ships bn-IN voices).
                                try {
                                    val appLangCode = appSettings.getAppLanguage().code
                                    val currentVoiceLang = try {
                                        textToSpeech.language
                                    } catch (_: Exception) {
                                        ""
                                    }
                                    if (!currentVoiceLang.startsWith(appLangCode)) {
                                        val match = textToSpeech.voices.firstOrNull { voice ->
                                            voice.languageTag.startsWith(appLangCode)
                                        }
                                        if (match != null) textToSpeech.currentVoice = match
                                    }
                                } catch (_: Exception) {}
                                textToSpeech.say(msg.text.toSpeakableText())
                            } catch (_: TextToSpeechSynthesisInterruptedError) {
                            } catch (_: Exception) {
                            } finally {
                                uiState.actions.setIsSpeaking(false, messageId)
                            }
                        }
                    }
                }
            },
            files = uiState.files,
            onRemoveFile = { file -> uiState.actions.removeFile(file) },
            documents = uiState.documents,
            onRemoveDocument = { id -> uiState.actions.removeDocument(id) },
            onAttachFile = { showAttachSheet = true },
            onAttachImage = {
                showAttachSheet = false
                imagePickerLauncher.launch()
            },
            onMicClick = {
                when (uiState.voiceState) {
                    VoiceModeState.LISTENING,
                    VoiceModeState.TRANSCRIBING,
                    -> {
                        // Stop listening/transcribing and send whatever was heard.
                        uiState.actions.stopVoiceInput()
                    }

                    VoiceModeState.THINKING,
                    VoiceModeState.SPEAKING,
                    -> {
                        scope.launch {
                            try {
                                textToSpeech?.stop()
                            } catch (_: Exception) {
                            }
                        }
                        // Clear local speaking indicator immediately when cancelling a voice turn.
                        uiState.actions.setIsSpeaking(false, uiState.isSpeakingContentId)
                        uiState.actions.cancelVoiceInput()
                    }

                    VoiceModeState.IDLE -> {
                        if (!isVoiceModeEnabled) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    voiceDisabledMessage,
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        } else {
                            scope.launch {
                                if (recordAudioPermission.requestPermission()) {
                                    uiState.actions.startVoiceInput()
                                } else {
                                    snackbarHostState.showSnackbar(
                                        voicePermissionDeniedMessage,
                                        duration = SnackbarDuration.Short,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            isVoiceRecording = uiState.voiceState != VoiceModeState.IDLE,
            voiceStatusText = voiceStatusText,
            onStopVoice = { uiState.actions.stopVoiceInput() },
            onCancelVoice = {
                scope.launch {
                    try {
                        textToSpeech?.stop()
                    } catch (_: Exception) {
                    }
                }
                uiState.actions.setIsSpeaking(false, uiState.isSpeakingContentId)
                uiState.actions.cancelVoiceInput()
            },
            hasUnreadHeartbeat = uiState.hasUnreadHeartbeat,
            onHeartbeatTap = {
                uiState.heartbeatConversationId?.let { uiState.actions.loadConversation(it) }
                uiState.actions.clearUnreadHeartbeat()
            },
            onHeartbeatDismiss = { uiState.actions.clearUnreadHeartbeat() },
            smsDrafts = uiState.smsDrafts,
            onSendSms = { uiState.actions.sendSmsDraft(it) },
            onDiscardSms = { uiState.actions.discardSmsDraft(it) },
            onTogglePinConversation = { id -> uiState.actions.togglePinConversation(id) },
            onDeleteConversation = { id -> uiState.actions.deleteConversation(id) },
            onRenameConversation = { id, title -> uiState.actions.renameConversation(id, title) },
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToWorkspace = onNavigateToWorkspace,
            maxContextTokens = maxContextTokens,
            warning = uiState.warning,
            error = uiState.error,
            showFreeProviderSuggestions = uiState.showFreeProviderSuggestions,
            onRetryError = { uiState.actions.retry() },
            onDismissError = { uiState.actions.clearError() },
            isInteractiveMode = uiState.isInteractiveMode,
            frozenByAssistantId = timelineData.frozenByAssistantId,
            composerPrefill = uiState.composerPrefill,
            onConsumeComposerPrefill = { uiState.actions.consumeComposerPrefill() },
            composerFocusRequester = composerFocusRequester,
            isRestoringConversation = uiState.isRestoring,
            recentPrompts = recentChatPrompts,
            // dorai-ui blocks in interactive answers call back here; the action routes to the
            // VM with the submission so it can be recorded and the answer regenerated.
            onUiCallback = { event, data -> uiState.actions.submitUiCallback(event, data) },
            onDynamicUiSubmit = { optionId ->
                uiState.actions.submitUiCallback(optionId, mapOf("action" to optionId))
            },
            skills = uiState.installedSkills,
            modifier = Modifier.fillMaxSize(),
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 160.dp),
        ) { data ->
            Snackbar(snackbarData = data)
        }
    }

    if (showModelPicker) {
        val colors = LocalDoraiColors.current
        // "Auto" is a picker mode, never a model. Some providers still discover an "auto"
        // alias; hide those rows so the picker exposes exactly one labelled Auto entry.
        val pickerModels = remember(uiState.availableModels) {
            uiState.availableModels.filterNot { model ->
                model.id.equals("auto", ignoreCase = true) ||
                    model.id.equals("openrouter/auto", ignoreCase = true)
            }
        }
        // Same search the Settings model sheet offers: a provider with hundreds of
        // models (OpenRouter) is otherwise an endless scroll in this 420dp list.
        var modelSearchQuery by remember { mutableStateOf("") }
        val filteredModels = remember(pickerModels, modelSearchQuery) {
            if (modelSearchQuery.isBlank()) {
                pickerModels
            } else {
                pickerModels.filter { model ->
                    model.id.contains(modelSearchQuery, ignoreCase = true) ||
                        model.subtitle.contains(modelSearchQuery, ignoreCase = true) ||
                        model.displayName?.contains(modelSearchQuery, ignoreCase = true) == true
                }
            }
        }
        val autoSelected = uiState.isAutoModelSelected
        // Merge the two "Auto" rows into one: the keyless free pseudo-service is stored
        // as a provider named "Auto" (model id "auto"), which duplicated the Auto-mode
        // row below. When a configured provider exists, the free entry is folded into
        // that single Auto row (which stays selected while free is primary); only when
        // free is the sole service does its row remain, under the Free label above.
        val displayServices = remember(uiState.availableServices) {
            val configured = uiState.availableServices.filter { it.serviceId != Service.Free.id }
            if (configured.isNotEmpty()) configured else uiState.availableServices
        }
        val freeEntry = uiState.availableServices.firstOrNull { it.serviceId == Service.Free.id }
        val isFreeActive = activeService?.serviceId == Service.Free.id
        DoraiModalSheet(onDismissRequest = {
            showModelPicker = false
            refocusComposer()
        }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChatSpacing.lg),
            ) {
                Text(
                    text = stringResource(Res.string.chat_model_picker_title),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(ChatSpacing.md))

                if (pickerModels.size > 6) {
                    DoraiSearchField(
                        query = modelSearchQuery,
                        onQueryChange = { modelSearchQuery = it },
                        placeholder = stringResource(Res.string.settings_model_search),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(ChatSpacing.md))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(ChatSpacing.sm),
                ) {
                    if (uiState.availableServices.isEmpty()) {
                        // No provider configured: show an explicit empty state instead of
                        // an empty list with only the "Manage providers" action below.
                        item(key = "model-picker-empty") {
                            Text(
                                text = stringResource(Res.string.chat_model_picker_empty),
                                color = colors.muted,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = ChatSpacing.lg),
                            )
                        }
                    }
                    if (uiState.isLoadingModels && uiState.availableModels.isEmpty()) {
                        item(key = "model-picker-loading") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(Res.string.settings_model_loading),
                                    color = colors.muted,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    items(displayServices, key = { "service-" + it.instanceId }) { serviceEntry ->
                        val isSelected = serviceEntry.instanceId == activeService?.instanceId
                        val isLocal = serviceEntry.executionLocation == ExecutionLocation.LOCAL
                        // The keyless free entry is stored as a pseudo-service named
                        // "Auto" (model id "auto"), which reads as a second copy of the
                        // Auto picker row below. Label it by what it is instead.
                        val isFreeEntry = serviceEntry.serviceId == Service.Free.id
                        val providerDisplayName = if (isFreeEntry) {
                            stringResource(Res.string.chat_picker_free_service)
                        } else {
                            serviceEntry.serviceName
                        }
                        val shape = RoundedCornerShape(12.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(if (isSelected) colors.primary else colors.surface)
                                .border(1.dp, if (isSelected) colors.primary else colors.line, shape)
                                .doraiHoverSurface(
                                    shape = shape,
                                    interactionSource = remember { MutableInteractionSource() },
                                    hoverColor = if (isSelected) androidx.compose.ui.graphics.Color.Transparent else colors.surface2.copy(alpha = 0.6f),
                                )
                                .handCursor()
                                .selectable(selected = isSelected, role = Role.RadioButton) {
                                    uiState.actions.selectService(serviceEntry.instanceId)
                                    showModelPicker = false
                                    refocusComposer()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = providerDisplayName,
                                        color = if (isSelected) colors.onPrimary else colors.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    DoraiProviderBadge(isLocal = isLocal, iconOnly = true)
                                }
                                if (!isFreeEntry) {
                                    Text(
                                        text = serviceEntry.modelId,
                                        // Muted lavender on the cyan selected card was
                                        // unreadable; use onPrimary at 80% there.
                                        color = if (isSelected) colors.onPrimary.copy(alpha = 0.8f) else colors.muted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            // Single "Active" ownership (F2): the provider badge is shown only
                            // when no concrete model row can own it and Auto is off.
                            if (isSelected && !autoSelected &&
                                pickerModels.none { it.id == activeService?.modelId }
                            ) {
                                DoraiStatusBadge(text = stringResource(Res.string.chat_active_badge), color = colors.primary)
                            }
                        }
                    }

                    // "Auto" walks every model of the active provider instead of pinning
                    // one, so it only makes sense once the provider has a Model List.
                    // It also stays visible while the free service is primary: that
                    // service's own row is folded into this one (see displayServices).
                    // Keep Auto reachable whenever a provider is active, even before the
                    // model list finishes loading (it is the documented fallback mode).
                    if (isFreeActive || uiState.availableServices.isNotEmpty()) {
                        item(key = "model-auto") {
                            val autoShape = RoundedCornerShape(12.dp)
                            // The merged Auto row also stands for the free service while
                            // it is primary (its own provider row is folded away above).
                            val isAutoActive = autoSelected || isFreeActive

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(autoShape)
                                    .background(if (isAutoActive) colors.surface2 else colors.surface)
                                    .border(1.dp, if (isAutoActive) colors.primary else colors.line, autoShape)
                                    .doraiHoverSurface(
                                        shape = autoShape,
                                        interactionSource = remember { MutableInteractionSource() },
                                        hoverColor = if (isAutoActive) androidx.compose.ui.graphics.Color.Transparent else colors.surface2.copy(alpha = 0.6f),
                                    )
                                    .handCursor()
                                    .selectable(selected = isAutoActive, role = Role.RadioButton) {
                                        if (isFreeActive && freeEntry != null) {
                                            uiState.actions.selectService(freeEntry.instanceId)
                                        } else {
                                            uiState.actions.selectModel(AutoModelSelection.ID)
                                        }
                                        showModelPicker = false
                                        refocusComposer()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bolt,
                                            contentDescription = null,
                                            tint = if (isAutoActive) colors.primary else colors.muted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(Res.string.chat_auto_model_label),
                                            color = colors.text,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    if (isAutoActive) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = colors.ok,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        DoraiStatusBadge(
                                            text = stringResource(Res.string.chat_active_badge),
                                            color = colors.ok,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(Res.string.chat_auto_model_hint),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }

                        // Models of the active provider. The provider rows above switch
                        // services; these switch the model within the active one (or Auto for
                        // the whole list) so the user never has to leave chat for a model change.
                        if (pickerModels.isNotEmpty()) {
                            item(key = "models-header") {
                                Text(
                                    text = stringResource(Res.string.settings_model_label),
                                    color = colors.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (pickerModels.isNotEmpty() && filteredModels.isEmpty()) {
                            item(key = "model-picker-no-results") {
                                Text(
                                    text = stringResource(Res.string.chat_model_picker_no_results),
                                    color = colors.muted,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(vertical = ChatSpacing.md),
                                )
                            }
                        }
                        items(filteredModels, key = { "model-" + it.id }) { model ->
                            val isActiveModel = model.id == activeService?.modelId
                            val shape = RoundedCornerShape(12.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(if (isActiveModel) colors.surface2 else colors.surface)
                                    .border(1.dp, if (isActiveModel) colors.primary else colors.line, shape)
                                    .doraiHoverSurface(
                                        shape = shape,
                                        interactionSource = remember { MutableInteractionSource() },
                                        hoverColor = if (isActiveModel) androidx.compose.ui.graphics.Color.Transparent else colors.surface2.copy(alpha = 0.6f),
                                    )
                                    .handCursor()
                                    .selectable(selected = isActiveModel && !autoSelected, role = Role.RadioButton) {
                                        uiState.actions.selectModel(model.id)
                                        showModelPicker = false
                                        refocusComposer()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.displayName ?: model.id,
                                        color = colors.text,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (model.subtitle.isNotBlank() && model.subtitle != model.id) {
                                        Text(
                                            text = model.subtitle,
                                            color = colors.muted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                // Auto owns the single "Active" badge while it is selected (F2).
                                if (isActiveModel && !autoSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    DoraiStatusBadge(text = stringResource(Res.string.chat_active_badge), color = colors.primary)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(ChatSpacing.md))

                TextButton(
                    onClick = {
                        showModelPicker = false
                        onNavigateToSettings()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = ChatSpacing.minTouchTarget),
                ) {
                    Text(
                        text = stringResource(Res.string.chat_manage_providers),
                        color = colors.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showAttachSheet) {
        val colors = LocalDoraiColors.current
        DoraiModalSheet(onDismissRequest = {
            showAttachSheet = false
            refocusComposer()
        }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChatSpacing.lg),
            ) {
                Text(
                    text = stringResource(Res.string.chat_attach_title),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(ChatSpacing.md))

                // Photo row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .doraiHoverSurface(
                            shape = RoundedCornerShape(12.dp),
                            interactionSource = remember { MutableInteractionSource() },
                        )
                        .handCursor()
                        .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.chat_attach_photo)) {
                            showAttachSheet = false
                            imagePickerLauncher.launch()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_image),
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(Res.string.chat_attach_photo),
                        color = colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(ChatSpacing.sm))

                // File row — only offered when the active service accepts files and a
                // picker launcher exists; otherwise it would be a tap that does nothing.
                if (filePickerLauncher != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface2)
                            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                            .doraiHoverSurface(
                                shape = RoundedCornerShape(12.dp),
                                interactionSource = remember { MutableInteractionSource() },
                            )
                            .handCursor()
                            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.chat_attach_file)) {
                                showAttachSheet = false
                                filePickerLauncher?.launch()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_file),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(Res.string.chat_attach_file),
                            color = colors.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(ChatSpacing.sm))

                // Document row — adds a plain-text document to the local Document Intelligence
                // index (ask with citations). Separate from inline chat text attachments.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface2)
                        .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                        .doraiHoverSurface(
                            shape = RoundedCornerShape(12.dp),
                            interactionSource = remember { MutableInteractionSource() },
                        )
                        .handCursor()
                        .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.chat_attach_document)) {
                            showAttachSheet = false
                            documentPickerLauncher.launch()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_file),
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(Res.string.chat_attach_document),
                        color = colors.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(ChatSpacing.md))

                // Privacy disclosure footer from prototype
                Text(
                    text = if (isModelLocal) {
                        stringResource(Res.string.chat_privacy_local)
                    } else {
                        stringResource(Res.string.chat_privacy_cloud)
                    },
                    color = colors.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = ChatSpacing.xs),
                )
            }
        }
    }
}

/**
 * Speaks an assistant reply sentence by sentence.
 *
 * The markdown is flattened first, then the text is cleaned for speech and split into
 * sentences. Speaking sentence by sentence keeps the first sentence audible as soon as
 * it is synthesised instead of after the whole answer has been handed to the engine,
 * and it lets the synthesizer start on the first sentence while the next one is still
 * being prepared.
 */
private suspend fun speakAssistantReply(
    textToSpeech: TextToSpeechInstance,
    appSettings: AppSettings,
    rawText: String,
    onSpeaking: (Boolean) -> Unit,
) {
    val sentences = toVoiceSentences(rawText.toSpeakableText())
    if (sentences.isEmpty()) return
    onSpeaking(true)
    try {
        try {
            textToSpeech.rate = appSettings.getTtsRate()
        } catch (_: Exception) {
        }
        try {
            textToSpeech.pitch = appSettings.getTtsPitch()
        } catch (_: Exception) {
        }
        try {
            textToSpeech.volume = (appSettings.getTtsVolume() * 100).toInt()
        } catch (_: Exception) {
        }
        for (sentence in sentences) {
            textToSpeech.say(text = sentence)
        }
    } catch (_: TextToSpeechSynthesisInterruptedError) {
        // The user interrupted the playback.
    } catch (_: Exception) {
        // A missing engine or a failed synthesis must not take the chat down.
    } finally {
        onSpeaking(false)
    }
}
