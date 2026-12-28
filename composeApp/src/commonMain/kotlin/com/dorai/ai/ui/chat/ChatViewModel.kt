package com.dorai.ai.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dorai.ai.data.AutoModelSelection
import com.dorai.ai.data.Conversation
import com.dorai.ai.data.DataRepository
import com.dorai.ai.data.FileCategory
import com.dorai.ai.data.KeylessFreeTierFallback
import com.dorai.ai.data.MAX_ATTACHMENT_FILES
import com.dorai.ai.data.MAX_PDF_BYTES
import com.dorai.ai.data.MAX_RAW_IMAGE_BYTES
import com.dorai.ai.data.MAX_TEXT_FILE_BYTES
import com.dorai.ai.data.MAX_TOTAL_ATTACHMENT_BYTES
import com.dorai.ai.data.Service
import com.dorai.ai.data.ServiceEntry
import com.dorai.ai.data.TaskScheduler
import com.dorai.ai.data.UiSubmission
import com.dorai.ai.data.classifyFile
import com.dorai.ai.documents.DocumentRecord
import com.dorai.ai.documents.DocumentRetentionSweeper
import com.dorai.ai.documents.DocumentStatus
import com.dorai.ai.documents.DocumentValidator
import com.dorai.ai.filereview.FileReviewActionResult
import com.dorai.ai.filereview.FileReviewController
import com.dorai.ai.filereview.NoOpFileReviewController
import com.dorai.ai.getBackgroundDispatcher
import com.dorai.ai.network.UiError
import com.dorai.ai.network.shouldShowFreeProviderSuggestions
import com.dorai.ai.network.toUiError
import com.dorai.ai.text.graphemeSafeTruncateWithEllipsis
import com.dorai.ai.tools.AppPermission
import com.dorai.ai.tools.PermissionController
import com.dorai.ai.tools.isLocalNetworkUrl
import com.dorai.ai.ui.markdown.DoraiUiBlock
import com.dorai.ai.ui.markdown.DoraiUiError
import com.dorai.ai.ui.markdown.parseMarkdown
import com.dorai.ai.voice.VoiceError
import com.dorai.ai.voice.VoiceModeController
import com.dorai.ai.voice.VoiceReply
import com.dorai.ai.voice.createSpeechToText
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_busy_waiting
import dorai.composeapp.generated.resources.conversation_untitled
import dorai.composeapp.generated.resources.error_attachment_too_large
import dorai.composeapp.generated.resources.error_document_too_large
import dorai.composeapp.generated.resources.error_local_network_permission
import dorai.composeapp.generated.resources.error_too_many_attachments
import dorai.composeapp.generated.resources.error_unknown
import dorai.composeapp.generated.resources.error_unsupported_document_type
import dorai.composeapp.generated.resources.error_unsupported_file_type
import dorai.composeapp.generated.resources.litert_no_model_warning
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.mimeType
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class ChatViewModel(
    private val dataRepository: DataRepository,
    private val taskScheduler: TaskScheduler,
    private val backgroundDispatcher: CoroutineContext = getBackgroundDispatcher(),
    private val localNetworkPermissionController: PermissionController = PermissionController(AppPermission.LOCAL_NETWORK),
    private val fileReviewController: FileReviewController = NoOpFileReviewController(),
    private val documentRetentionSweeper: DocumentRetentionSweeper? = null,
) : ViewModel() {

    private val actions = ChatActions(
        ask = ::ask,
        retry = ::retry,
        clearHistory = ::clearHistory,
        setIsSpeaking = ::setIsSpeaking,
        addFile = ::addFile,
        removeFile = ::removeFile,
        addDocument = ::addDocument,
        removeDocument = ::removeDocument,
        startNewChat = { startNewChat() },
        regenerate = ::regenerate,
        cancel = ::cancel,
        selectService = ::selectService,
        selectModel = ::selectModel,
        loadModels = ::loadModels,
        loadConversation = ::loadConversation,
        deleteConversation = ::deleteConversation,
        renameConversation = ::renameConversation,
        togglePinConversation = ::togglePinConversation,
        clearUnreadHeartbeat = ::clearUnreadHeartbeat,
        clearSnackbar = ::clearSnackbar,
        undoDeleteConversation = ::undoDeleteConversation,
        submitUiCallback = ::submitUiCallback,
        resubmit = ::resubmit,
        setInteractiveMode = ::setInteractiveMode,
        setAgentMode = ::setAgentMode,
        sendSmsDraft = ::sendSmsDraft,
        discardSmsDraft = ::discardSmsDraft,
        consumeComposerPrefill = ::consumeComposerPrefill,
        confirmToolExecution = { toolCallId, allowOnce, alwaysAllow, allowSession ->
            dataRepository.confirmToolExecution(toolCallId, allowOnce, alwaysAllow, allowSession)
        },
        denyToolExecution = { toolCallId ->
            dataRepository.denyToolExecution(toolCallId)
        },
        acceptFileChange = ::acceptFileChange,
        rejectFileChange = ::rejectFileChange,
        rollbackFileChange = ::rollbackFileChange,
        clearError = ::clearError,
        startVoiceInput = ::startVoiceInput,
        stopVoiceInput = ::stopVoiceInput,
        cancelVoiceInput = ::cancelVoiceInput,
        setVoiceSpeaking = ::setVoiceSpeaking,
        markVoiceReplySpoken = ::markVoiceReplySpoken,
    )
    private var currentJob: Job? = null
    private var pendingConversationDeleteJob: Job? = null

    /** The instance whose provider model list was already fetched in this session. */
    private val _state = MutableStateFlow(
        ChatUiState(
            actions = actions,
            showPrivacyInfo = dataRepository.isUsingSharedKey(),
            selectedAgentModeId = dataRepository.getDefaultAgentMode(),
        ),
    )

    /**
     * Drives the voice turn. Created lazily so platforms without a speech recognizer
     * never touch one.
     */
    private val voiceModeController: VoiceModeController by lazy {
        VoiceModeController(createSpeechToText(), viewModelScope)
    }

    /**
     * The history that existed when the last voice transcript was sent. The reply of
     * that turn is the assistant message that is not in this set.
     */
    private var voiceReplyBaseline: Set<String> = emptySet()

    /** True while a voice turn is waiting for its answer. */
    private var awaitingVoiceReply: Boolean = false

    init {
        // Bridge the UI-selected mode into the runtime agent before any prompt is built.
        dataRepository.setActiveAgentMode(_state.value.selectedAgentModeId)
        // ADR-003: sweep expired runtime document data at app start; never touches AI memory.
        documentRetentionSweeper?.let { sweeper ->
            viewModelScope.launch(backgroundDispatcher) {
                try {
                    sweeper.sweep()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Retention sweep is best-effort; the next launch retries.
                }
            }
        }
        updateAvailableServices()
        // Restore the configured provider's model list automatically after a cold start.
        // The selected model id is persisted separately; this refresh repopulates the
        // provider catalogue so users do not have to visit Settings and tap Retry.
        loadModels()

        viewModelScope.launch(backgroundDispatcher) {
            try {
                runCatching { fileReviewController.initialize() }
                fileReviewController.proposals.collect { proposals ->
                    val visible = proposals.sortedByDescending { it.updatedAtMs }.take(20)
                    _state.update { it.copy(fileReviewProposals = visible.toImmutableList()) }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                println("ChatViewModel: file review proposal collector failed (${e.message?.take(120)})")
            }
        }

        // Keep restoreCurrentConversation off the main thread; see issue #197 (large persisted
        // tool outputs caused ANRs when JSON-decoded synchronously during VM construction).
        // ChatScreen gates the interactive-mode branch on !isRestoring to avoid a flash.
        viewModelScope.launch(backgroundDispatcher) {
            try {
                dataRepository.loadConversations()
                // Share and assist both want a fresh chat. Skip restore so a slow
                // load cannot clobber startNewChat() when DORAI AI is cold-started from
                // ACTION_SEND or ACTION_ASSIST.
                val skipRestore = dataRepository.pendingShareText.value != null ||
                    dataRepository.openAssistRequested.value ||
                    !dataRepository.isRestoreLastChatEnabled()
                if (!skipRestore) {
                    dataRepository.restoreCurrentConversation()
                    presetInteractiveModeForCurrentConversation()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // A corrupt conversation must not wedge the shell on a "restoring" screen,
                // nor crash the app at startup. Restore will surface the empty/recovered state.
                println("ChatViewModel: loadConversations/restore failed (${e.message?.take(160)})")
            } finally {
                _state.update { it.copy(isRestoring = false) }
            }
        }

        viewModelScope.launch(backgroundDispatcher) {
            runCatching { dataRepository.connectEnabledMcpServers() }
                .onFailure { println("ChatViewModel: MCP server connect failed (${it.message?.take(120)})") }
        }
        viewModelScope.launch(backgroundDispatcher) {
            runCatching { dataRepository.listDocuments() }
                .onSuccess { docs ->
                    _state.update { it.copy(documents = docs.map(::toChatDocument).toImmutableList()) }
                }
                .onFailure { println("ChatViewModel: document list load failed (${it.message?.take(120)})") }
        }
        viewModelScope.launch {
            dataRepository.fallbackStatus.collect { status ->
                _state.update { it.copy(fallbackStatus = status) }
            }
        }
        taskScheduler.isLoadingCheck = { _state.value.isLoading }
        taskScheduler.start()

        viewModelScope.launch {
            dataRepository.smsDrafts.collect { drafts ->
                _state.update { it.copy(smsDrafts = drafts.toImmutableList()) }
            }
        }

        viewModelScope.launch {
            dataRepository.openHeartbeatRequested
                .filter { it }
                .collect {
                    val heartbeatId = dataRepository.savedConversations.value
                        .firstOrNull { it.type == Conversation.TYPE_HEARTBEAT }?.id
                    if (heartbeatId != null) {
                        loadConversation(heartbeatId)
                        clearUnreadHeartbeat()
                    }
                    dataRepository.consumeOpenHeartbeatRequest()
                }
        }

        viewModelScope.launch {
            dataRepository.openAssistRequested
                .filter { it }
                .collect {
                    startNewChat()
                    dataRepository.consumeOpenAssistRequest()
                }
        }

        viewModelScope.launch {
            dataRepository.pendingShareText
                .filterNotNull()
                .collect { text ->
                    startNewChat(composerPrefill = text)
                    dataRepository.consumeOpenShareRequest()
                }
        }

        // Voice turn plumbing. The transcript becomes an ordinary USER turn, so a
        // spoken message gets exactly the same tools, network access and persistence
        // as a typed one.
        viewModelScope.launch {
            voiceModeController.state.collect { voiceState ->
                _state.update { it.copy(voiceState = voiceState) }
            }
        }
        viewModelScope.launch {
            voiceModeController.error.collect { voiceError ->
                _state.update { it.copy(voiceError = voiceError) }
            }
        }
        viewModelScope.launch {
            voiceModeController.transcripts.collect { transcript ->
                // Remember the history before the transcript becomes a USER turn, so
                // the reply can be told apart from the answers that came before it.
                voiceReplyBaseline = dataRepository.chatHistory.value.map { it.id }.toSet()
                awaitingVoiceReply = true
                askInternal(transcript, null)
            }
        }
        viewModelScope.launch {
            combine(dataRepository.chatHistory, _state) { history, state -> history to state.isLoading }
                .collect { (history, isLoading) ->
                    if (!awaitingVoiceReply || isLoading) return@collect
                    val reply = history.lastRenderedAssistant()?.takeIf { it.id !in voiceReplyBaseline }
                    awaitingVoiceReply = false
                    if (reply != null) {
                        _state.update { it.copy(voiceReplyToSpeak = VoiceReply(reply.id, reply.content)) }
                    }
                }
        }
    }

    val state = combine(
        _state,
        dataRepository.chatHistory,
        dataRepository.savedConversations,
        dataRepository.currentConversationId,
        dataRepository.hasUnreadHeartbeat,
    ) { state, history, conversations, conversationId, hasUnreadHeartbeat ->
        val summaries = conversations
            .sortedByDescending { it.updatedAt }
            .map {
                val isHeartbeat = it.type == Conversation.TYPE_HEARTBEAT
                val isInteractive = it.type == Conversation.TYPE_INTERACTIVE
                val preview = it.messages
                    .lastOrNull { message -> message.content.isNotBlank() }
                    ?.content
                    ?.trim()
                    ?.replace(Regex("\\s+"), " ")
                    ?.let { text -> graphemeSafeTruncateWithEllipsis(text, 90) }
                    .orEmpty()
                ConversationSummary(
                    id = it.id,
                    title = if (isHeartbeat) "" else it.title.ifEmpty { getString(Res.string.conversation_untitled) },
                    updatedAt = it.updatedAt,
                    preview = preview,
                    isHeartbeat = isHeartbeat,
                    isInteractive = isInteractive,
                    isPinned = it.isPinned,
                )
            }
        // Derive pending tool confirmations from transient TOOL_CONFIRMATION history entries.
        // The confirmation rows are added when a tool blocks on user approval and removed once
        // the user answers (RemoteDataRepository), so this list is empty exactly when nothing
        // needs attention — it drives the shell's "waiting approval" badge.
        val pendingConfirmations = history
            .filter { it.role == History.Role.TOOL_CONFIRMATION }
            .map {
                PendingToolConfirmation(
                    id = it.id,
                    toolCallId = it.toolCallId ?: it.id,
                    toolName = it.toolName ?: "tool",
                    arguments = it.content,
                )
            }
            .toImmutableList()
        state.copy(
            history = history.toImmutableList(),
            supportedFileExtensions = dataRepository.supportedFileExtensions().toImmutableList(),
            savedConversations = summaries.toImmutableList(),
            currentConversationId = conversationId,
            hasUnreadHeartbeat = hasUnreadHeartbeat,
            installedSkills = dataRepository.getInstalledSkills().toImmutableList(),
            pendingToolConfirmations = pendingConfirmations,
        )
    }.distinctUntilChanged().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _state.value,
    )

    private fun submitUiCallback(event: String, data: Map<String, String>) {
        val message = if (data.isNotEmpty()) {
            val formattedData = data.entries.joinToString(", ") { "${it.key}: ${it.value}" }
            "Responded with: $formattedData"
        } else {
            formatUiActionLabel(event)
        }
        val lastAssistant = dataRepository.chatHistory.value.lastRenderedAssistant()
        val submission = lastAssistant?.let {
            UiSubmission(sourceContent = it.content, values = data, pressedEvent = event)
        }
        askInternal(message, submission)
    }

    private fun ask(question: String?) {
        askInternal(question, null)
    }

    /**
     * Starts a voice turn. The microphone permission is requested by the caller,
     * because the system prompt has to be raised from an Activity.
     */
    private fun startVoiceInput() {
        if (!dataRepository.isVoiceModeEnabled()) return
        if (!voiceModeController.isSupported) {
            _state.update { it.copy(voiceError = VoiceError.RECOGNIZER_UNAVAILABLE) }
            return
        }
        voiceModeController.start(dataRepository.getAppLanguage().code)
    }

    /** Ends the current voice turn, keeping whatever was recognised so far. */
    private fun stopVoiceInput() {
        voiceModeController.stop()
    }

    /** Cancels the current voice turn and discards any pending voice reply. */
    private fun cancelVoiceInput() {
        awaitingVoiceReply = false
        voiceReplyBaseline = emptySet()
        voiceModeController.cancel()
        _state.update { it.copy(voiceReplyToSpeak = null) }
    }

    /** Reports that the assistant's answer is being spoken, or has finished. */
    private fun setVoiceSpeaking(speaking: Boolean) {
        if (speaking) voiceModeController.markSpeaking() else voiceModeController.markIdle()
    }

    /** Marks the pending voice reply as spoken so it is not repeated. */
    private fun markVoiceReplySpoken() {
        _state.update { it.copy(voiceReplyToSpeak = null) }
    }

    private fun askInternal(question: String?, uiSubmission: UiSubmission?) {
        // Atomic check-and-set to prevent concurrent requests (race on double-send)
        val before = _state.value
        val files = before.files
        val selectedDocumentIds = before.documents
            .filter { it.status == DocumentStatus.READY }
            .map { it.id }
        val started = _state.updateAndGet { current ->
            if (current.isLoading) {
                current
            } else {
                current.copy(
                    isLoading = true,
                    error = null,
                    showFreeProviderSuggestions = false,
                    files = persistentListOf(),
                )
            }
        }
        if (started === before) {
            // Another call already won the race — the user's message was dropped silently.
            // Tell them instead of swallowing it.
            _state.update { it.copy(snackbarMessage = Res.string.chat_busy_waiting) }
            return // another call already won
        }

        val (strippedQuestion, activeSkillId) = parseSkillInvocation(question)

        currentJob = viewModelScope.launch(backgroundDispatcher) {
            // Android 17+ blocks LAN traffic without the local network permission — without
            // asking first, requests to self-hosted servers silently never leave the device.
            if (!ensureLocalNetworkPermission()) {
                _state.update {
                    it.copy(
                        error = UiError.Resource(Res.string.error_local_network_permission),
                        showFreeProviderSuggestions = false,
                        isLoading = false,
                    )
                }
                return@launch
            }
            try {
                dataRepository.ask(
                    strippedQuestion,
                    files,
                    uiSubmission,
                    activeSkillId,
                    documentIds = selectedDocumentIds,
                )

                // Auto-retry in interactive mode if the response has no valid dorai-ui
                if (_state.value.isInteractiveMode) {
                    retryIfNoValidDoraiUi()
                }

                _state.update {
                    it.copy(isLoading = false)
                }
            } catch (exception: Exception) {
                // CancellationException must be re-thrown to properly propagate coroutine cancellation
                if (exception is CancellationException) throw exception

                val showUpsell = shouldShowFreeProviderSuggestions(
                    noConfiguredServices = dataRepository.getConfiguredServiceInstances().isEmpty(),
                    exception = exception,
                )
                _state.update {
                    it.copy(
                        error = exception.toUiError(),
                        showFreeProviderSuggestions = showUpsell,
                        isLoading = false,
                    )
                }
            }
        }
    }

    /**
     * True unless the active service points at a local network host and the user
     * denied the local network permission. Cheap no-op on non-Android platforms.
     */
    private suspend fun ensureLocalNetworkPermission(): Boolean {
        val instance = dataRepository.getConfiguredServiceInstances().firstOrNull() ?: return true
        val baseUrl = dataRepository.getInstanceBaseUrl(instance.instanceId, Service.fromId(instance.serviceId))
        if (!isLocalNetworkUrl(baseUrl)) return true
        return localNetworkPermissionController.requestPermission()
    }

    private suspend fun retryIfNoValidDoraiUi(maxRetries: Int = 2) {
        repeat(maxRetries) {
            currentCoroutineContext().ensureActive()
            val historySnapshot = dataRepository.chatHistory.value
            val lastAssistant = historySnapshot.lastRenderedAssistant() ?: return
            // Only retry when the latest entry IS this assistant answer — a tool-call-only
            // turn leaves a different assistant as "lastRenderedAssistant", and the retry
            // feedback must not be misapplied to an up-to-date, unrelated message.
            val lastEntryId = historySnapshot.lastOrNull()?.id
            if (lastAssistant.id != lastEntryId) return

            val blocks = parseMarkdown(lastAssistant.content).blocks
            val hasValidUi = blocks.any { it is DoraiUiBlock }
            if (hasValidUi) return

            // Build error feedback for the AI
            val errorBlock = blocks.filterIsInstance<DoraiUiError>().firstOrNull()
            val errorDetail = if (errorBlock != null) {
                "JSON parse error in: ${errorBlock.rawJson.take(200)}"
            } else {
                "No dorai-ui code fence found in your response."
            }
            val retryMessage = "[SYSTEM] Your previous response failed to render as interactive UI. $errorDetail " +
                "Remember: respond with ONLY a single ```dorai-ui code fence containing valid JSON. No text outside the fence."

            // Hidden from the UI and from persistence: the retry prompt is scaffolding for the
            // model, not something the user authored. It stays in the in-memory context so the
            // retry itself is informed.
            dataRepository.ask(retryMessage, emptyList(), uiSubmission = null, activeSkillId = null, hiddenFromUi = true)
        }
    }

    private fun clearHistory() {
        dataRepository.clearHistory()
        _state.update {
            it.copy(error = null, showFreeProviderSuggestions = false)
        }
    }

    /**
     * If [text] begins with `/<skill-id>`, look up the skill among the currently-
     * installed-and-enabled skills and return its id alongside the verbatim user
     * text. The text is sent unchanged so the conversation visibly reflects what
     * the user typed; the skill's instructions in the system prompt tell the model
     * how to parse the args after the slash command. Falls through with null skill
     * id when no match — slash commands are opt-in.
     */
    private fun parseSkillInvocation(text: String?): Pair<String?, String?> {
        if (text == null) return null to null
        val trimmed = text.trimStart()
        if (!trimmed.startsWith('/')) return text to null
        val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
        val rawId = if (firstSpace < 0) trimmed.substring(1) else trimmed.substring(1, firstSpace)
        if (rawId.isEmpty()) return text to null
        val skill = dataRepository.getInstalledSkills().firstOrNull { it.id.equals(rawId, ignoreCase = true) }
            ?: return text to null
        return text to skill.id
    }

    private fun setIsSpeaking(isSpeaking: Boolean, contentId: String) {
        _state.update {
            it.copy(
                isSpeaking = isSpeaking,
                isSpeakingContentId = if (isSpeaking) {
                    contentId
                } else {
                    it.isSpeakingContentId
                },
            )
        }
    }

    private fun addFile(file: PlatformFile) {
        val ext = file.extension.lowercase()
        val supported = dataRepository.supportedFileExtensions()
        if (ext.isEmpty() || ext !in supported) {
            _state.update {
                it.copy(snackbarMessage = Res.string.error_unsupported_file_type)
            }
            return
        }
        // Cheap count cap first (no IO needed).
        if (_state.value.files.size >= MAX_ATTACHMENT_FILES) {
            _state.update {
                it.copy(snackbarMessage = Res.string.error_too_many_attachments)
            }
            return
        }
        // Size checks stat the filesystem, so keep them off the main thread.
        viewModelScope.launch(backgroundDispatcher) {
            val fileSize = runCatching { file.size() }.getOrDefault(-1L)
            val perFileLimit = when (classifyFile(file.mimeType()?.toString(), file.name)) {
                FileCategory.PDF -> MAX_PDF_BYTES.toLong()
                FileCategory.IMAGE -> MAX_RAW_IMAGE_BYTES.toLong()
                FileCategory.TEXT -> MAX_TEXT_FILE_BYTES.toLong()
                FileCategory.UNSUPPORTED -> 0L
            }
            if (fileSize > perFileLimit) {
                _state.update { it.copy(snackbarMessage = Res.string.error_attachment_too_large) }
                return@launch
            }
            val bufferedTotal = _state.value.files.sumOf { f ->
                runCatching { f.size() }.getOrDefault(0L)
            }
            if (fileSize >= 0 && bufferedTotal + fileSize > MAX_TOTAL_ATTACHMENT_BYTES) {
                _state.update { it.copy(snackbarMessage = Res.string.error_attachment_too_large) }
                return@launch
            }
            _state.update { current ->
                if (current.files.size >= MAX_ATTACHMENT_FILES) {
                    current.copy(snackbarMessage = Res.string.error_too_many_attachments)
                } else {
                    current.copy(files = (current.files + file).toImmutableList())
                }
            }
        }
    }

    private fun removeFile(file: PlatformFile) {
        _state.update {
            it.copy(files = it.files.filterNot { f -> f == file }.toImmutableList())
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun addDocument(file: PlatformFile) {
        val ext = file.extension.lowercase()
        if (ext.isEmpty() || ext !in DocumentValidator.supportedExtensions) {
            _state.update {
                it.copy(snackbarMessage = Res.string.error_unsupported_document_type)
            }
            return
        }
        val id = Uuid.random().toString()
        val displayName = DocumentValidator.sanitizeFileName(file.name)
        _state.update { current ->
            current.copy(
                documents = (current.documents + ChatDocumentItem(id, displayName, DocumentStatus.QUEUED)).toImmutableList(),
            )
        }
        viewModelScope.launch(backgroundDispatcher) {
            val fileSize = runCatching { file.size() }.getOrDefault(-1L)
            if (fileSize > DocumentValidator.MAX_DOCUMENT_BYTES) {
                _state.update { current ->
                    current.copy(
                        documents = current.documents.filterNot { it.id == id }.toImmutableList(),
                        snackbarMessage = Res.string.error_document_too_large,
                    )
                }
                return@launch
            }
            val result: Result<DocumentRecord> = try {
                val bytes = file.readBytes()
                if (bytes.size.toLong() > DocumentValidator.MAX_DOCUMENT_BYTES) {
                    Result.failure(IllegalArgumentException("Document too large"))
                } else {
                    dataRepository.ingestDocument(id, file.name, file.mimeType()?.toString(), bytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { record ->
                _state.update { current ->
                    current.copy(
                        documents = current.documents.map { item ->
                            if (item.id == id) toChatDocument(record) else item
                        }.toImmutableList(),
                        snackbarMessage = null,
                    )
                }
            }.onFailure { error ->
                _state.update { current ->
                    current.copy(
                        documents = current.documents.map { item ->
                            if (item.id == id) {
                                item.copy(status = DocumentStatus.FAILED, error = error.message ?: "Document processing failed")
                            } else {
                                item
                            }
                        }.toImmutableList(),
                    )
                }
            }
        }
    }

    private fun removeDocument(documentId: String) {
        _state.update { current ->
            current.copy(documents = current.documents.filterNot { it.id == documentId }.toImmutableList())
        }
        viewModelScope.launch(backgroundDispatcher) {
            runCatching { dataRepository.deleteDocument(documentId) }
        }
    }

    private fun toChatDocument(record: DocumentRecord): ChatDocumentItem = ChatDocumentItem(
        id = record.id,
        displayName = record.displayName,
        status = record.status,
        error = record.error,
    )

    private fun clearSnackbar() {
        _state.update {
            it.copy(snackbarMessage = null)
        }
    }

    private fun clearError() {
        _state.update {
            it.copy(error = null)
        }
    }

    private fun retry() {
        ask(null)
    }

    private fun cancel() {
        currentJob?.cancel()
        currentJob = null
        _state.update {
            it.copy(isLoading = false)
        }
    }

    private fun selectService(instanceId: String) {
        if (instanceId == FREE_AUTO_INSTANCE_ID) {
            dataRepository.setFreeServicePrimary(true)
            updateAvailableServices()
            return
        }

        dataRepository.setFreeServicePrimary(false)
        val instances = dataRepository.getConfiguredServiceInstances()
        val currentIds = instances.map { it.instanceId }
        if (instanceId !in currentIds) return
        val reordered = listOf(instanceId) + currentIds.filter { it != instanceId }
        dataRepository.reorderConfiguredServices(reordered)
        updateAvailableServices()
        _state.update { it.copy(modelsLoadedInstanceId = null) }
        loadModels()
    }

    private fun updateAvailableServices() {
        val configuredEntries = dataRepository.getServiceEntries()
        val freeIsPrimary = dataRepository.isFreeServicePrimary() || configuredEntries.isEmpty()

        val freeFallback = listOf(
            ServiceEntry(
                instanceId = FREE_AUTO_INSTANCE_ID,
                serviceId = Service.Free.id,
                serviceName = KeylessFreeTierFallback.DISPLAY_NAME,
                modelId = KeylessFreeTierFallback.AUTO_MODEL_ID,
                icon = Service.Free.icon,
            ),
        )

        val entries = if (freeIsPrimary) {
            freeFallback + configuredEntries
        } else {
            configuredEntries + freeFallback
        }.toImmutableList()

        val primaryService = entries.firstOrNull()?.let { Service.fromId(it.serviceId) }
        val warning = if (primaryService?.isOnDevice == true && dataRepository.getLocalDownloadedModels().isEmpty()) {
            Res.string.litert_no_model_warning
        } else {
            null
        }
        _state.update { it.copy(availableServices = entries, warning = warning, showPrivacyInfo = dataRepository.isUsingSharedKey()) }
        refreshModelsForPrimary()
    }

    /**
     * The service the chat currently talks to. Free modes are pseudo-services without a
     * model list, so they never carry models.
     */
    private fun primaryServiceInstance(): Pair<ServiceEntry, Service>? {
        val primary = _state.value.availableServices.firstOrNull() ?: return null
        val service = Service.fromId(primary.serviceId)
        if (service == Service.Free) return null
        return primary to service
    }

    /**
     * Keeps [ChatUiState.availableModels] in sync with the active instance, so the chat
     * shows the model that is loaded and can offer the alternatives.
     */
    private fun refreshModelsForPrimary() {
        val primaryWithService = primaryServiceInstance()
        if (primaryWithService == null) {
            _state.update { it.copy(availableModels = persistentListOf(), isAutoModelSelected = false) }
            return
        }
        val (primary, service) = primaryWithService
        val models = dataRepository.getInstanceModels(primary.instanceId, service).value
        _state.update {
            it.copy(
                availableModels = models.toImmutableList(),
                isAutoModelSelected = dataRepository.getInstanceAutoModelEnabled(primary.instanceId),
            )
        }
    }

    /**
     * Picks another model for the active service instance. The choice is stored per instance,
     * so it applies to the next message and survives a restart.
     */
    private fun selectModel(modelId: String) {
        val (primary, service) = primaryServiceInstance() ?: return
        if (modelId == AutoModelSelection.ID) {
            // "Auto" selects the whole Model List rather than one model: the stored selection
            // stays untouched (it is tried first) and the flag makes the request walk the list.
            dataRepository.updateInstanceAutoModelEnabled(primary.instanceId, true)
            updateAvailableServices()
            return
        }
        if (modelId.isBlank()) return
        // A custom model id overrides the list selection, so picking from the list has to
        // switch that off — otherwise the chat would keep running the custom model.
        if (dataRepository.getInstanceUseCustomModel(primary.instanceId)) {
            dataRepository.updateInstanceUseCustomModel(primary.instanceId, false)
        }
        // Pinning a concrete model leaves "Auto": the user picked one model again.
        if (dataRepository.getInstanceAutoModelEnabled(primary.instanceId)) {
            dataRepository.updateInstanceAutoModelEnabled(primary.instanceId, false)
        }
        dataRepository.updateInstanceSelectedModel(primary.instanceId, service, modelId)
        // The service entry carries the effective model id, so it has to be rebuilt for the
        // header to show the new model.
        updateAvailableServices()
    }

    /**
     * Loads the provider's model list for the active instance. The chat asks for it when the
     * model picker opens, so the list is only fetched when it is actually needed — and only
     * once per instance, so reopening the picker does not spend a request every time.
     */
    private fun loadModels() {
        val (primary, service) = primaryServiceInstance() ?: return
        // Missing credentials/configuration is a user setup state, not a transient
        // connection failure. Avoid pointless startup requests until the provider is ready.
        if (service.requiresApiKey && dataRepository.getInstanceApiKey(primary.instanceId).isBlank()) return
        if (service is Service.OpenAICompatible && dataRepository.getInstanceBaseUrlRaw(primary.instanceId).isBlank()) return
        if (_state.value.modelsLoadedInstanceId == primary.instanceId) {
            refreshModelsForPrimary()
            return
        }
        viewModelScope.launch(backgroundDispatcher) {
            _state.update { it.copy(isLoadingModels = true) }
            try {
                dataRepository.validateConnection(service, primary.instanceId)
                _state.update { it.copy(modelsLoadedInstanceId = primary.instanceId) }
            } catch (e: Exception) {
                // Keep the list we already have: the curated defaults are still selectable.
                println("ChatViewModel: model list refresh failed for ${primary.instanceId} (${e.message?.take(120)})")
            }
            _state.update { it.copy(isLoadingModels = false) }
            refreshModelsForPrimary()
        }
    }

    companion object {
        private const val FREE_AUTO_INSTANCE_ID = "free-auto"
    }

    private fun regenerate() {
        dataRepository.regenerate()
        ask(null)
    }

    fun loadConversation(id: String) {
        currentJob?.cancel()
        currentJob = null
        val conversation = dataRepository.savedConversations.value.find { it.id == id }
        val isInteractive = conversation?.type == Conversation.TYPE_INTERACTIVE
        dataRepository.setInteractiveMode(isInteractive)
        dataRepository.loadConversation(id)
        _state.update {
            it.copy(
                error = null,
                showFreeProviderSuggestions = false,
                isInteractiveMode = isInteractive,
                isLoading = false,
                composerPrefill = null,
            )
        }
    }

    private fun deleteConversation(id: String) {
        // If there's already a pending deletion, commit it first (don't silently discard).
        // This avoids the race where deleting A then B within 4s leaves A undeleted but
        // only B's undo works.
        if (_state.value.pendingConversationDeletion != null) {
            commitPendingConversationDeletion()
        }
        _state.update { it.copy(pendingConversationDeletion = id) }
        pendingConversationDeleteJob = launchGuarded(failureMessage = Res.string.error_unknown) {
            delay(4.seconds)
            dataRepository.deleteConversation(id)
            _state.update {
                if (it.pendingConversationDeletion == id) it.copy(pendingConversationDeletion = null) else it
            }
        }
    }

    private fun renameConversation(id: String, title: String) {
        launchGuarded(failureMessage = Res.string.error_unknown) {
            dataRepository.renameConversation(id, title)
        }
    }

    private fun togglePinConversation(id: String) {
        launchGuarded(failureMessage = Res.string.error_unknown) {
            dataRepository.togglePinConversation(id)
        }
    }

    private fun undoDeleteConversation() {
        pendingConversationDeleteJob?.cancel()
        pendingConversationDeleteJob = null
        _state.update { it.copy(pendingConversationDeletion = null) }
    }

    private fun commitPendingConversationDeletion() {
        pendingConversationDeleteJob?.cancel()
        pendingConversationDeleteJob = null
        val pendingId = _state.value.pendingConversationDeletion ?: return
        _state.update { it.copy(pendingConversationDeletion = null) }
        launchGuarded(failureMessage = Res.string.error_unknown) {
            dataRepository.deleteConversation(pendingId)
        }
    }

    /**
     * Fire-and-forget background work with a guard: a persistence/settings failure must never
     * crash the app or strand the user on a silently-failed action. CancellationException is
     * rethrown so coroutine cancellation works normally; other failures are logged and, when
     * [failureMessage] is given, surfaced as a snackbar.
     */
    private fun launchGuarded(
        failureMessage: StringResource? = null,
        block: suspend () -> Unit,
    ): Job = viewModelScope.launch(backgroundDispatcher) {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            println("ChatViewModel: background task failed (${e.message?.take(160)})")
            if (failureMessage != null) {
                _state.update { it.copy(snackbarMessage = failureMessage) }
            }
        }
    }

    override fun onCleared() {
        // viewModelScope is cancelled before onCleared runs, so the pending-deletion
        // job scheduled there would never complete. Flush it here with a dedicated
        // supervisor scope that is independent of the ViewModel lifecycle; without a
        // supervisor a failing delete would cancel every child of the scope, and an
        // unhandled failure would crash the app instead of logging.
        val pendingId = _state.value.pendingConversationDeletion
        if (pendingId != null) {
            CoroutineScope(SupervisorJob() + backgroundDispatcher).launch {
                try {
                    dataRepository.deleteConversation(pendingId)
                } catch (e: Exception) {
                    println("ChatViewModel: pending conversation deletion failed for $pendingId (" + e.message?.take(120) + ")")
                }
            }
        }
        // The scheduler lives longer than this ViewModel (it's a singleton driving the
        // Android foreground service). Reset the predicate so the daemon path keeps
        // running without a stale reference to a dead state flow. The foreground-visible
        // signal (`appInForeground`) is tracked separately via `ProcessLifecycleOwner`
        // on Android — ViewModel lifecycle is too narrow (survives backgrounding).
        taskScheduler.isLoadingCheck = { false }
        // Release the speech engine's platform resources with the ViewModel.
        voiceModeController.release()
        super.onCleared()
    }

    private fun clearUnreadHeartbeat() {
        dataRepository.clearUnreadHeartbeat()
    }

    private fun sendSmsDraft(draftId: String) {
        launchGuarded(failureMessage = Res.string.error_unknown) {
            dataRepository.sendSmsDraft(draftId)
        }
    }

    private fun discardSmsDraft(draftId: String) {
        launchGuarded(failureMessage = Res.string.error_unknown) {
            dataRepository.discardSmsDraft(draftId)
        }
    }

    /**
     * Dashboard Design card (Plan 6): a fresh chat whose composer opens with a
     * design-starter prompt. The composer is the whole Design destination
     * contract — there is no separate design workspace yet.
     */
    fun startDesignChat(prompt: String) {
        startNewChat(composerPrefill = prompt)
    }

    private fun startNewChat(composerPrefill: String? = null) {
        currentJob?.cancel()
        currentJob = null
        dataRepository.startNewChat()
        _state.update {
            it.copy(
                error = null,
                showFreeProviderSuggestions = false,
                isLoading = false,
                composerPrefill = composerPrefill,
            )
        }
    }

    private fun consumeComposerPrefill() {
        _state.update { it.copy(composerPrefill = null) }
    }

    /**
     * Turns the interactive-UI mode on or off for the current chat.
     *
     * The mode is a property of the chat, not a separate screen: the conversation keeps its
     * messages and an interactive answer renders inline with the rest of the timeline. The
     * stored flag decides which system prompt the next request uses.
     */
    private fun setInteractiveMode(enabled: Boolean) {
        if (_state.value.isInteractiveMode == enabled) return
        dataRepository.setInteractiveMode(enabled)
        _state.update {
            it.copy(
                isInteractiveMode = enabled,
                error = null,
                showFreeProviderSuggestions = false,
            )
        }
    }

    /**
     * Selects the UI v2 agent mode for the current chat session.
     *
     * Applies the mode to the runtime agent ([RemoteDataRepository.setActiveAgentMode]) so the
     * system prompt carries the matching work-mode section; keeps the interactive (agentic)
     * tool loop in sync — Build gets tools, Ask/Plan/Review run conversational/analysis flows.
     */
    private fun setAgentMode(modeId: String) {
        val validIds = listOf("ask", "plan", "build", "review")
        val normalized = modeId.takeIf { it in validIds } ?: "ask"
        if (_state.value.selectedAgentModeId == normalized) {
            // Keep the repository's mode in sync even if state already matches — a restored
            // session reaches the same mode via a different path.
            dataRepository.setActiveAgentMode(normalized)
            return
        }
        _state.update { it.copy(selectedAgentModeId = normalized) }
        dataRepository.setActiveAgentMode(normalized)
        // Build mode needs the agentic tool loop; other modes stay conversational.
        setInteractiveMode(normalized == "build")
    }

    private fun resubmit(messageId: String, event: String, data: Map<String, String>) {
        if (_state.value.isLoading) return
        dataRepository.truncateFrom(messageId)
        submitUiCallback(event, data)
    }

    fun refreshSettings() {
        updateAvailableServices()
        viewModelScope.launch(backgroundDispatcher) {
            runCatching {
                dataRepository.restoreCurrentConversation()
                presetInteractiveModeForCurrentConversation()
            }.onFailure { println("ChatViewModel: refreshSettings restore failed (${it.message?.take(160)})") }
        }
    }

    /** Lightweight services refresh — no conversation restore. Used on navigation. */
    fun refreshServices() {
        updateAvailableServices()
    }

    /**
     * Resolves the interactive mode flag from the currently-loaded conversation, or — when
     * there is no loaded conversation (new empty chat) — falls back to the persisted flag.
     */
    private fun presetInteractiveModeForCurrentConversation() {
        val currentId = dataRepository.currentConversationId.value
        val conversation = dataRepository.savedConversations.value.find { it.id == currentId }
        val isInteractive = if (conversation != null) {
            conversation.type == Conversation.TYPE_INTERACTIVE
        } else {
            dataRepository.isInteractiveModeActive()
        }
        dataRepository.setInteractiveMode(isInteractive)
        _state.update { it.copy(isInteractiveMode = isInteractive) }
    }
    private fun acceptFileChange(proposalId: String) = performFileReviewAction { fileReviewController.accept(proposalId) }
    private fun rejectFileChange(proposalId: String) = performFileReviewAction { fileReviewController.reject(proposalId) }
    private fun rollbackFileChange(proposalId: String) = performFileReviewAction { fileReviewController.rollback(proposalId) }

    private fun performFileReviewAction(action: suspend () -> FileReviewActionResult) {
        viewModelScope.launch(backgroundDispatcher) {
            val result = runCatching { action() }.getOrElse {
                FileReviewActionResult.Failure(it.message ?: "File Review action failed")
            }
            val message = when (result) {
                is FileReviewActionResult.Success -> "${result.proposal.path}: ${result.proposal.state.name.lowercase().replace('_', ' ')}"
                is FileReviewActionResult.Conflict -> "${result.proposal.path}: conflict — ${result.reason}"
                is FileReviewActionResult.Failure -> result.reason
                FileReviewActionResult.NotFound -> "File Review proposal was not found"
            }
            _state.update { it.copy(fileReviewActionMessage = message) }
        }
    }

    private fun formatUiActionLabel(event: String): String {
        val cleaned = event
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }
        return cleaned.ifBlank { "Selected action" }
    }
}
