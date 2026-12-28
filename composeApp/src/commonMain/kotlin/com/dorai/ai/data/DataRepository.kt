package com.dorai.ai.data

import com.dorai.ai.documents.DocumentChunk
import com.dorai.ai.documents.DocumentRecord
import com.dorai.ai.inference.DownloadError
import com.dorai.ai.inference.DownloadedModel
import com.dorai.ai.inference.EngineState
import com.dorai.ai.inference.LocalModel
import com.dorai.ai.inference.ModelImportError
import com.dorai.ai.inference.ModelImportResult
import com.dorai.ai.linux.LinuxDistro
import com.dorai.ai.mcp.McpServerConfig
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.skills.RegistrySkillEntry
import com.dorai.ai.skills.SkillManifest
import com.dorai.ai.ui.chat.History
import com.dorai.ai.ui.settings.SettingsModel
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.StateFlow

interface DataRepository {
    val chatHistory: StateFlow<List<History>>
    val currentConversationId: StateFlow<String?>
    val fallbackStatus: StateFlow<FallbackStatus?>

    // Configured services management
    fun getConfiguredServiceInstances(): List<ServiceInstance>
    fun addConfiguredService(serviceId: String): ServiceInstance
    fun removeConfiguredService(instanceId: String)
    fun reorderConfiguredServices(orderedInstanceIds: List<String>)
    fun getServiceEntries(): List<ServiceEntry>
    fun isFreeFallbackEnabled(): Boolean
    fun setFreeFallbackEnabled(enabled: Boolean)
    fun getFreeMode(): FreeMode
    fun setFreeMode(mode: FreeMode)
    fun isFreeServicePrimary(): Boolean
    fun setFreeServicePrimary(primary: Boolean)

    // Per-instance settings
    fun getInstanceApiKey(instanceId: String): String
    fun updateInstanceApiKey(instanceId: String, apiKey: String)
    fun getInstanceBaseUrl(instanceId: String, service: Service): String
    fun updateInstanceBaseUrl(instanceId: String, baseUrl: String)

    /** Raw per-instance base URL without any provider-specific default (e.g. no Ollama localhost fallback). Blank when unset. */
    fun getInstanceBaseUrlRaw(instanceId: String): String = ""

    /** Persisted last-known connection status string for an instance ("" when never validated). Terminal values only. */
    fun getInstanceConnectionStatus(instanceId: String): String

    /** Persists the observed connection status. Only terminal values should be written; use [clearInstanceConnectionStatus] to erase. */
    fun setInstanceConnectionStatus(instanceId: String, status: String)

    /** Erases any persisted connection status — call on credential/endpoint changes. */
    fun clearInstanceConnectionStatus(instanceId: String) = setInstanceConnectionStatus(instanceId, "")
    fun getInstanceCustomName(instanceId: String): String
    fun updateInstanceCustomName(instanceId: String, name: String)

    /** Per-instance Cloudflare AI Gateway id. Blank means the account's gateway named "default" (auto-created by Cloudflare). */
    fun getInstanceCloudflareGatewayId(instanceId: String): String
    fun updateInstanceCloudflareGatewayId(instanceId: String, gatewayId: String)
    fun getInstanceModels(instanceId: String, service: Service): StateFlow<List<SettingsModel>>
    fun updateInstanceSelectedModel(instanceId: String, service: Service, modelId: String)
    fun getInstanceUseCustomModel(instanceId: String): Boolean
    fun updateInstanceUseCustomModel(instanceId: String, useCustom: Boolean)

    /** True when "Auto" is selected for this instance: try every model in the Model List. */
    fun getInstanceAutoModelEnabled(instanceId: String): Boolean
    fun updateInstanceAutoModelEnabled(instanceId: String, enabled: Boolean)
    fun getInstanceCustomModelId(instanceId: String): String
    fun updateInstanceCustomModelId(instanceId: String, modelId: String)
    fun clearInstanceModels(instanceId: String, service: Service)
    suspend fun validateConnection(service: Service, instanceId: String)

    suspend fun ask(
        question: String?,
        files: List<PlatformFile>,
        uiSubmission: UiSubmission? = null,
        activeSkillId: String? = null,
        /**
         * Marks the resulting USER turn as hidden from the UI (and from persisted history).
         * Used for the interactive-mode "[SYSTEM] ..." retry turn, which must reach the model
         * but is not something the user authored or wants to see.
         */
        hiddenFromUi: Boolean = false,
        /** Local document ids to ground this turn's answer (Document Intelligence). */
        documentIds: List<String> = emptyList(),
    )
    fun clearHistory()
    fun currentService(): Service
    fun isUsingSharedKey(): Boolean
    fun supportedFileExtensions(): List<String>

    // Conversation management
    val savedConversations: StateFlow<List<Conversation>>
    fun loadConversations()
    fun loadConversation(id: String)
    suspend fun deleteConversation(id: String)
    fun clearRecentChatPrompts()
    fun renameConversation(id: String, title: String)
    fun togglePinConversation(id: String)
    fun startNewChat()
    fun regenerate()
    fun popLastExchange()
    fun truncateFrom(messageId: String)
    fun restoreCurrentConversation()

    // Tool management
    fun getToolDefinitions(): List<ToolInfo>
    fun setToolEnabled(toolId: String, enabled: Boolean)

    // MCP servers
    fun getMcpServers(): List<McpServerConfig>
    suspend fun addMcpServer(name: String, url: String, headers: Map<String, String>): McpServerConfig
    fun removeMcpServer(serverId: String)
    fun setMcpServerEnabled(serverId: String, enabled: Boolean)
    suspend fun connectMcpServer(serverId: String): Result<List<ToolInfo>>
    fun getMcpToolsForServer(serverId: String): List<ToolInfo>
    fun isMcpServerConnected(serverId: String): Boolean
    suspend fun connectEnabledMcpServers()

    /** OAuth flow for an MCP server; opens the system browser. Result reports success/failure to the user. */
    suspend fun authorizeMcpServer(serverId: String): Result<Unit>

    /** True when the MCP endpoint at [url] advertises OAuth (discovery succeeds). */
    suspend fun supportsMcpOAuth(url: String): Boolean

    /** Drop the OAuth session for [serverId]; the server stays but its tools fail until re-authorized. */
    fun revokeMcpServerOAuth(serverId: String)

    // Skills (stored in the Linux sandbox at ~/skills/<id>/; Android-only)
    fun getInstalledSkills(): List<SkillManifest>
    suspend fun uninstallSkill(id: String)
    suspend fun browseSkillMarketplaces(): Result<List<RegistrySkillEntry>>
    suspend fun installBrowsedSkill(entry: RegistrySkillEntry): Result<SkillManifest>
    suspend fun installGitHubSkill(owner: String, repo: String, ref: String, path: String): Result<SkillManifest>

    // Document Intelligence (local plain-text pipeline)
    suspend fun listDocuments(): List<DocumentRecord> = emptyList()
    suspend fun ingestDocument(
        documentId: String,
        fileName: String?,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<DocumentRecord> = Result.failure(IllegalStateException("Document intelligence is unavailable."))
    suspend fun deleteDocument(documentId: String) {}
    suspend fun getDocumentChunks(documentId: String): List<DocumentChunk> = emptyList()

    // Soul (system prompt)
    fun getSoulText(): String
    fun setSoulText(text: String)
    suspend fun getActiveSystemPrompt(variant: SystemPromptVariant = SystemPromptVariant.CHAT_REMOTE, query: String? = null): String?

    // Memory management
    fun isMemoryEnabled(): Boolean
    fun setMemoryEnabled(enabled: Boolean)
    fun getMemoryInstructions(): String
    fun setMemoryInstructions(instructions: String)
    fun getMemories(): List<MemoryEntry>
    suspend fun deleteMemory(key: String)
    suspend fun updateMemoryContent(key: String, content: String)

    // Scheduling management
    fun isSchedulingEnabled(): Boolean
    fun setSchedulingEnabled(enabled: Boolean)
    fun getScheduledTasks(): List<ScheduledTask>
    suspend fun cancelScheduledTask(id: String)

    // Dynamic UI
    fun isDynamicUiEnabled(): Boolean
    fun setDynamicUiEnabled(enabled: Boolean)

    // Active agent mode for chat conversations ("ask" | "plan" | "build" | "review").
    // Heartbeat and background runs ignore this and behave as "build".
    fun getActiveAgentMode(): String
    fun setActiveAgentMode(mode: String)

    /** The persisted default for new conversations (Settings → Agent). */
    fun getDefaultAgentMode(): String

    // Chat restore behavior: true (default) — reopen last conversation on app launch
    fun isRestoreLastChatEnabled(): Boolean
    fun setRestoreLastChatEnabled(enabled: Boolean)

    // Account local-only storage preference
    fun isLocalOnlyStorage(): Boolean = true
    fun setLocalOnlyStorage(enabled: Boolean) {}

    // App language
    fun getAppLanguage(): AppLanguage
    fun setAppLanguage(language: AppLanguage)

    // Interactive mode
    fun setInteractiveMode(enabled: Boolean)
    fun isInteractiveModeActive(): Boolean

    // Daemon mode
    fun isDaemonEnabled(): Boolean
    fun setDaemonEnabled(enabled: Boolean)

    // Linux Sandbox
    fun isSandboxEnabled(): Boolean
    fun setSandboxEnabled(enabled: Boolean)

    /** Distro a fresh sandbox install would use. An existing install keeps its own. */
    fun getSandboxDistro(): LinuxDistro
    fun setSandboxDistro(distro: LinuxDistro)

    // Workspace

    /** Agent a freshly opened Workspace project starts with; null is a plain shell. */
    fun getWorkspaceLaunchAgent(): String?
    fun setWorkspaceLaunchAgent(agentId: String?)

    // Heartbeat
    fun getHeartbeatConfig(): HeartbeatConfig
    fun setHeartbeatEnabled(enabled: Boolean)
    fun setHeartbeatIntervalMinutes(minutes: Int)
    fun setHeartbeatActiveHours(start: Int, end: Int)
    fun getHeartbeatPrompt(): String
    fun setHeartbeatPrompt(text: String)
    fun getHeartbeatLog(): List<HeartbeatLogEntry>
    fun getHeartbeatInstanceId(): String?
    fun setHeartbeatInstanceId(instanceId: String?)

    // Firebase remote alerts. Defaults keep stubs/fakes harmless; the real repository delegates
    // these to AppSettings and performs a genuine FCM v1 send for the test action.
    fun isFirebaseAlertsEnabled(): Boolean = false
    fun setFirebaseAlertsEnabled(enabled: Boolean) = Unit
    fun getFirebaseProjectId(): String = ""
    fun setFirebaseProjectId(id: String) = Unit
    fun getFirebaseApiKey(): String = ""
    fun setFirebaseApiKey(key: String) = Unit
    fun getFcmDeviceToken(): String = ""
    fun setFcmDeviceToken(token: String) = Unit
    suspend fun sendTestFirebaseAlert(): Result<String?> = Result.failure(IllegalStateException("Firebase remote alerts are not configured"))

    // Auth
    fun isUserLoggedIn(): Boolean
    fun getUserEmail(): String
    fun getUserDisplayName(): String
    suspend fun login(email: String, password: String): Result<Unit>
    suspend fun logout(): Result<Unit>

    // Email
    fun isEmailEnabled(): Boolean
    fun setEmailEnabled(enabled: Boolean)
    fun getEmailAccounts(): List<EmailAccount>
    suspend fun removeEmailAccount(id: String)
    fun getEmailPollIntervalMinutes(): Int
    fun setEmailPollIntervalMinutes(minutes: Int)
    fun getPendingEmailCount(): Int
    fun getEmailSyncStates(): Map<String, EmailSyncState>
    suspend fun pollEmailAccount(accountId: String)

    // SMS (FOSS-only on Android; other platforms return stub values).
    // Read and send are independent opt-ins with separate runtime permissions.
    fun isSmsEnabled(): Boolean
    fun setSmsEnabled(enabled: Boolean)
    fun getSmsPollIntervalMinutes(): Int
    fun setSmsPollIntervalMinutes(minutes: Int)
    fun getPendingSmsCount(): Int
    fun getSmsSyncState(): SmsSyncState
    fun hasSmsPermission(): Boolean
    suspend fun requestSmsPermission(): Boolean
    suspend fun pollSms()

    fun isSmsSendEnabled(): Boolean
    fun setSmsSendEnabled(enabled: Boolean)
    fun hasSmsSendPermission(): Boolean
    suspend fun requestSmsSendPermission(): Boolean

    // Voice Mode (Android-only for now; other platforms keep the toggle hidden).
    fun isVoiceModeEnabled(): Boolean
    fun setVoiceModeEnabled(enabled: Boolean)

    // Voice model manifest (downloaded models + integrity state) and mobile-data policy.
    fun getVoiceModelManifestJson(): String
    fun setVoiceModelManifestJson(json: String)
    fun isVoiceMobileDataAllowed(): Boolean
    fun setVoiceMobileDataAllowed(enabled: Boolean)
    val smsDrafts: StateFlow<List<SmsDraft>>
    suspend fun sendSmsDraft(draftId: String): Boolean
    suspend fun discardSmsDraft(draftId: String)

    // Notifications (FOSS-only on Android; other platforms return stub values).
    // Per-app filtering is delegated to the system Notification Access "Apps" picker.
    fun isNotificationsEnabled(): Boolean
    fun setNotificationsEnabled(enabled: Boolean)
    fun isNotificationListenerAccessGranted(): Boolean
    fun openNotificationListenerSettings()
    fun getPendingNotificationCount(): Int
    fun getNotificationSyncState(): NotificationSyncState
    suspend fun clearPendingNotifications()

    // UI Scale
    fun getUiScale(): Float
    fun setUiScale(scale: Float)

    // Export/Import
    fun exportSettingsToJson(sections: Set<ImportSection> = ImportSection.entries.toSet()): String
    fun getExportPreview(): Map<ImportSection, String?>
    fun importSettingsFromJson(json: String, sections: Set<ImportSection>, replace: Boolean): Int

    // Tool confirmation
    fun confirmToolExecution(toolCallId: String, allowOnce: Boolean = false, alwaysAllow: Boolean = false, allowSession: Boolean = false)
    fun denyToolExecution(toolCallId: String)

    // Background ask with tools (no chat history update, supports tool-calling loop).
    // When `conversationIdOverride` is set, tool calls during this run route to that
    // conversation's sandbox session instead of inheriting the active chat's id —
    // used by the heartbeat / scheduled tasks so their shell commands don't land
    // in the user's currently-viewed chat shell.
    suspend fun askWithTools(prompt: String, instanceId: String? = null, conversationIdOverride: String? = null): String

    // Silent ask (no tools, no chat history update)
    suspend fun askSilently(question: String): String
    suspend fun askSilentlyWithInstance(instanceId: String, prompt: String, timeoutMs: Long = 0L): String
    suspend fun addAssistantMessage(content: String)

    /**
     * Resolve the persistent heartbeat conversation's id, creating an empty
     * [Conversation] with [Conversation.TYPE_HEARTBEAT] if none exists yet.
     * Used by the scheduler to bind the heartbeat / scheduled-task tool calls
     * to a stable sandbox session before the AI starts emitting tool calls.
     */
    suspend fun getOrCreateHeartbeatConversationId(): String

    // Heartbeat notification
    val hasUnreadHeartbeat: StateFlow<Boolean>
    fun clearUnreadHeartbeat()

    /**
     * Pulse that fires when the user taps a heartbeat push notification while the app is
     * not already on the heartbeat conversation. `true` means "load the heartbeat
     * conversation now, then call [consumeOpenHeartbeatRequest]". Collected by
     * `ChatViewModel` in its init block.
     */
    val openHeartbeatRequested: StateFlow<Boolean>
    fun requestOpenHeartbeat()
    fun consumeOpenHeartbeatRequest()

    /**
     * Pulse that fires when the app is launched via the Android assist gesture
     * (long-press home / power button) with `ACTION_ASSIST`. `true` means "start a
     * fresh chat now, then call [consumeOpenAssistRequest]". Collected by
     * `ChatViewModel` in its init block.
     */
    val openAssistRequested: StateFlow<Boolean>
    fun requestOpenAssist()
    fun consumeOpenAssistRequest()

    /**
     * Pulse that fires when the app is re-opened from the MCP OAuth hand-off page (the
     * `dorai://oauth/done` deep link). `true` means "show the Integrations / MCP settings
     * now", then call [consumeOpenMcpSettingsRequest]. Collected by the app shell so the
     * user lands on the connector they just authorized instead of the home screen.
     */
    val openMcpSettingsRequested: StateFlow<Boolean>
    fun requestOpenMcpSettings()
    fun consumeOpenMcpSettingsRequest()

    /**
     * Pulse that fires when the app is re-opened after a GitHub authorization completed
     * (the `dorai://workspace/done` deep link). `true` means "show the GitHub settings now",
     * then call [consumeOpenGitHubSettingsRequest].
     */
    val openGitHubSettingsRequested: StateFlow<Boolean>
    fun requestOpenGitHubSettings()
    fun consumeOpenGitHubSettingsRequest()

    /**
     * The pending Dorai Cloud sign-in callback (the `dorai://cloud/auth` deep link).
     *
     * Non-null means "the browser finished a social sign-in; redeem the
     * authorization code", then call [consumeCloudAuthCallback]. The URI carries
     * an authorization code and PKCE state, never a credential.
     */
    val pendingCloudAuthUri: StateFlow<String?>
    fun requestCloudAuthCallback(uri: String)
    fun consumeCloudAuthCallback()

    /**
     * Pulse that fires when another app shares plain text into DORAI AI via Android
     * `ACTION_SEND`. Non-null means "start a fresh chat, put this text in the
     * composer, then call [consumeOpenShareRequest]". Collected by `ChatViewModel`
     * in its init block. The text is not sent until the user taps send.
     */
    val pendingShareText: StateFlow<String?>
    fun requestOpenShare(text: String)
    fun consumeOpenShareRequest()

    // On-device inference (LiteRT)
    fun isLocalInferenceAvailable(): Boolean
    fun getLocalEngineState(): StateFlow<EngineState>?
    fun getLocalDownloadedModels(): List<DownloadedModel>
    fun getLocalAvailableModels(): List<LocalModel>
    fun getLocalImportedModels(): List<LocalModel>
    fun getLocalFreeSpaceBytes(): Long
    fun getTotalDeviceMemoryBytes(): Long
    fun getModelContextTokens(modelId: String): Int
    fun setModelContextTokens(modelId: String, contextTokens: Int)
    suspend fun releaseLocalEngine()
    fun getLocalDownloadingModelId(): StateFlow<String?>?
    fun getLocalDownloadProgress(): StateFlow<Float?>?
    fun getLocalDownloadError(): StateFlow<DownloadError?>?
    fun getLocalImportingFileName(): StateFlow<String?>?
    fun getLocalImportProgress(): StateFlow<Float?>?
    fun getLocalImportError(): StateFlow<ModelImportError?>?
    fun startLocalModelDownload(model: LocalModel)
    fun cancelLocalModelDownload()
    suspend fun importLocalModel(source: PlatformFile): ModelImportResult
    fun cancelLocalModelImport()
    suspend fun deleteLocalModel(modelId: String)

    // Hybrid routing and policy
    fun getRoutingMode(): RoutingMode
    fun setRoutingMode(mode: RoutingMode)
    val lastRouteDecision: StateFlow<RouteDecision?>
}
