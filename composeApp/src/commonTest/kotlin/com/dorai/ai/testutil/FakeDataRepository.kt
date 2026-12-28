package com.dorai.ai.testutil

import com.dorai.ai.data.AppLanguage
import com.dorai.ai.data.Conversation
import com.dorai.ai.data.DataRepository
import com.dorai.ai.data.EmailAccount
import com.dorai.ai.data.EmailSyncState
import com.dorai.ai.data.FallbackStatus
import com.dorai.ai.data.FreeMode
import com.dorai.ai.data.HeartbeatConfig
import com.dorai.ai.data.HeartbeatLogEntry
import com.dorai.ai.data.ImportSection
import com.dorai.ai.data.MemoryEntry
import com.dorai.ai.data.RouteDecision
import com.dorai.ai.data.RoutingMode
import com.dorai.ai.data.ScheduledTask
import com.dorai.ai.data.Service
import com.dorai.ai.data.ServiceEntry
import com.dorai.ai.data.ServiceInstance
import com.dorai.ai.data.SmsDraft
import com.dorai.ai.data.SmsSyncState
import com.dorai.ai.data.SystemPromptVariant
import com.dorai.ai.data.ensureSelectedModelPresent
import com.dorai.ai.documents.DocumentChunk
import com.dorai.ai.documents.DocumentRecord
import com.dorai.ai.documents.DocumentStatus
import com.dorai.ai.inference.DownloadError
import com.dorai.ai.inference.DownloadedModel
import com.dorai.ai.inference.EngineState
import com.dorai.ai.inference.LocalModel
import com.dorai.ai.inference.ModelImportError
import com.dorai.ai.inference.ModelImportResult
import com.dorai.ai.linux.LinuxDistro
import com.dorai.ai.mcp.McpOAuthSession
import com.dorai.ai.mcp.McpServerConfig
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.tools.CommonTools
import com.dorai.ai.ui.chat.History
import com.dorai.ai.ui.settings.SettingsModel
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock

class FakeDataRepository : DataRepository {

    private var currentService: Service = Service.Free

    private var loggedIn = false
    private var signedInEmail = ""
    private var signedInDisplayName = ""

    override fun isUserLoggedIn(): Boolean = loggedIn
    override fun getUserEmail(): String = signedInEmail
    override fun getUserDisplayName(): String = signedInDisplayName

    override suspend fun login(email: String, password: String): Result<Unit> {
        loggedIn = true
        signedInEmail = email
        signedInDisplayName = email.substringBefore("@")
        return Result.success(Unit)
    }

    override suspend fun logout(): Result<Unit> {
        loggedIn = false
        signedInEmail = ""
        signedInDisplayName = ""
        return Result.success(Unit)
    }

    override val chatHistory: MutableStateFlow<List<History>> = MutableStateFlow(emptyList())
    override val currentConversationId: MutableStateFlow<String?> = MutableStateFlow(null)
    override val fallbackStatus: MutableStateFlow<FallbackStatus?> = MutableStateFlow(null)

    val askCalls = mutableListOf<Pair<String?, List<PlatformFile>>>()
    val confirmToolExecutionCalls = mutableListOf<Triple<String, Boolean, Boolean>>()
    val denyToolExecutionCalls = mutableListOf<String>()
    var clearHistoryCalls = 0
    var askException: Exception? = null

    /**
     * When non-null, [ask] suspends on this gate before doing any work. Tests can use this
     * to keep an in-flight ask in progress while inspecting state (e.g., to verify
     * concurrent ask prevention or to test cancel behavior).
     */
    var askGate: CompletableDeferred<Unit>? = null
    var regenerateCalls = 0

    fun setCurrentService(service: Service) {
        currentService = service
    }

    // Configured services management (instance-based)
    private val configuredInstances = mutableListOf<ServiceInstance>()
    private val instanceApiKeys = mutableMapOf<String, String>()
    private val instanceBaseUrls = mutableMapOf<String, String>()
    private val instanceModels = mutableMapOf<String, MutableStateFlow<List<SettingsModel>>>()
    private var instanceCounter = 0

    override fun getConfiguredServiceInstances(): List<ServiceInstance> = configuredInstances.toList()

    override fun addConfiguredService(serviceId: String): ServiceInstance {
        val existingIds = configuredInstances.map { it.instanceId }.toSet()
        val instanceId = if (serviceId !in existingIds) {
            serviceId
        } else {
            var counter = 2
            while ("${serviceId}_$counter" in existingIds) counter++
            "${serviceId}_$counter"
        }
        val instance = ServiceInstance(instanceId = instanceId, serviceId = serviceId)
        configuredInstances.add(instance)
        freeServicePrimary = false
        return instance
    }

    override fun removeConfiguredService(instanceId: String) {
        configuredInstances.removeAll { it.instanceId == instanceId }
        instanceApiKeys.remove(instanceId)
        instanceBaseUrls.remove(instanceId)
        instanceModels.remove(instanceId)
        instanceConnectionStatuses.remove(instanceId)
    }

    override fun reorderConfiguredServices(orderedInstanceIds: List<String>) {
        val byId = configuredInstances.associateBy { it.instanceId }
        val reordered = orderedInstanceIds.mapNotNull { byId[it] }
        configuredInstances.clear()
        configuredInstances.addAll(reordered)
    }

    var fakeServiceEntries: List<ServiceEntry> = emptyList()
    override fun getServiceEntries(): List<ServiceEntry> = fakeServiceEntries

    private var freeFallbackEnabled = true

    override fun isFreeFallbackEnabled(): Boolean = freeFallbackEnabled

    override fun setFreeFallbackEnabled(enabled: Boolean) {
        freeFallbackEnabled = enabled
    }

    private var freeMode = FreeMode.FAST

    override fun getFreeMode(): FreeMode = freeMode

    override fun setFreeMode(mode: FreeMode) {
        freeMode = mode
    }

    private var freeServicePrimary = false

    override fun isFreeServicePrimary(): Boolean = freeServicePrimary

    override fun setFreeServicePrimary(primary: Boolean) {
        freeServicePrimary = primary
    }

    // Per-instance settings
    override fun getInstanceApiKey(instanceId: String): String = instanceApiKeys[instanceId] ?: ""

    override fun updateInstanceApiKey(instanceId: String, apiKey: String) {
        instanceApiKeys[instanceId] = apiKey
    }

    override fun getInstanceBaseUrl(instanceId: String, service: Service): String = instanceBaseUrls[instanceId] ?: if (service is Service.OpenAICompatible) Service.DEFAULT_OPENAI_COMPATIBLE_BASE_URL else ""

    override fun getInstanceBaseUrlRaw(instanceId: String): String = instanceBaseUrls[instanceId] ?: ""

    override fun updateInstanceBaseUrl(instanceId: String, baseUrl: String) {
        instanceBaseUrls[instanceId] = baseUrl
    }

    private val instanceDisplayNames = mutableMapOf<String, String>()

    override fun getInstanceCustomName(instanceId: String): String = instanceDisplayNames[instanceId] ?: ""

    override fun updateInstanceCustomName(instanceId: String, name: String) {
        instanceDisplayNames[instanceId] = name
    }

    private val instanceGatewayIds = mutableMapOf<String, String>()

    override fun getInstanceCloudflareGatewayId(instanceId: String): String = instanceGatewayIds[instanceId] ?: ""

    override fun updateInstanceCloudflareGatewayId(instanceId: String, gatewayId: String) {
        instanceGatewayIds[instanceId] = gatewayId.trim()
    }

    override fun getInstanceModels(instanceId: String, service: Service): StateFlow<List<SettingsModel>> = instanceModels.getOrPut(instanceId) {
        MutableStateFlow(
            service.defaultModels.map {
                SettingsModel(
                    id = it.id,
                    subtitle = it.subtitle,
                    descriptionRes = it.descriptionRes,
                )
            },
        )
    }

    override fun updateInstanceSelectedModel(instanceId: String, service: Service, modelId: String) {
        instanceModels[instanceId]?.update { models ->
            ensureSelectedModelPresent(models, modelId)
        }
    }

    private val instanceUseCustomModel = mutableMapOf<String, Boolean>()
    private val instanceCustomModelIds = mutableMapOf<String, String>()

    override fun getInstanceUseCustomModel(instanceId: String): Boolean = instanceUseCustomModel[instanceId] ?: false

    private val instanceAutoModel = mutableMapOf<String, Boolean>()

    override fun getInstanceAutoModelEnabled(instanceId: String): Boolean = instanceAutoModel[instanceId] ?: false

    override fun updateInstanceAutoModelEnabled(instanceId: String, enabled: Boolean) {
        instanceAutoModel[instanceId] = enabled
    }

    override fun updateInstanceUseCustomModel(instanceId: String, useCustom: Boolean) {
        if (useCustom && instanceCustomModelIds[instanceId].isNullOrBlank()) {
            // Prefill is handled by callers via updateInstanceCustomModelId in production;
            // tests rarely need it — leave blank unless set.
        }
        instanceUseCustomModel[instanceId] = useCustom
    }

    override fun getInstanceCustomModelId(instanceId: String): String = instanceCustomModelIds[instanceId] ?: ""

    override fun updateInstanceCustomModelId(instanceId: String, modelId: String) {
        instanceCustomModelIds[instanceId] = modelId
    }

    private val instanceConnectionStatuses = mutableMapOf<String, String>()

    override fun getInstanceConnectionStatus(instanceId: String): String = instanceConnectionStatuses[instanceId] ?: ""

    override fun setInstanceConnectionStatus(instanceId: String, status: String) {
        if (status.isBlank()) {
            instanceConnectionStatuses.remove(instanceId)
        } else {
            instanceConnectionStatuses[instanceId] = status
        }
    }

    override fun clearInstanceModels(instanceId: String, service: Service) {
        instanceModels[instanceId]?.value = emptyList()
    }

    var validateConnectionException: Exception? = null
    val validateConnectionCalls = mutableListOf<Pair<Service, String>>()

    override suspend fun validateConnection(service: Service, instanceId: String) {
        validateConnectionCalls += service to instanceId
        validateConnectionException?.let { throw it }
    }

    fun setConfiguredServices(vararg services: Service) {
        configuredInstances.clear()
        val usedIds = mutableSetOf<String>()
        for (service in services) {
            val instanceId = if (service.id !in usedIds) {
                service.id
            } else {
                var counter = 2
                while ("${service.id}_$counter" in usedIds) counter++
                "${service.id}_$counter"
            }
            usedIds.add(instanceId)
            configuredInstances.add(ServiceInstance(instanceId = instanceId, serviceId = service.id))
        }
    }

    fun setInstanceApiKey(instanceId: String, apiKey: String) {
        instanceApiKeys[instanceId] = apiKey
    }

    fun setInstanceModels(instanceId: String, models: List<SettingsModel>) {
        instanceModels.getOrPut(instanceId) { MutableStateFlow(emptyList()) }.value = models
    }

    var lastDocumentIds: List<String> = emptyList()
    var documents: List<DocumentRecord> = emptyList()
    val deleteDocumentCalls = mutableListOf<String>()
    var ingestDocumentError: Exception? = null

    override suspend fun listDocuments(): List<DocumentRecord> = documents

    override suspend fun ingestDocument(
        documentId: String,
        fileName: String?,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<DocumentRecord> {
        ingestDocumentError?.let { return Result.failure(it) }
        val record = DocumentRecord(
            id = documentId,
            displayName = fileName ?: "document.txt",
            mimeType = mimeType ?: "text/plain",
            sizeBytes = bytes.size.toLong(),
            sha256 = "a".repeat(64),
            status = DocumentStatus.READY,
            createdAt = 1_000L,
            updatedAt = 1_000L,
            lastAccessedAt = 1_000L,
        )
        documents = documents + record
        return Result.success(record)
    }

    override suspend fun deleteDocument(documentId: String) {
        deleteDocumentCalls += documentId
        documents = documents.filterNot { it.id == documentId }
    }

    override suspend fun getDocumentChunks(documentId: String): List<DocumentChunk> = emptyList()

    override suspend fun ask(
        question: String?,
        files: List<PlatformFile>,
        uiSubmission: com.dorai.ai.data.UiSubmission?,
        activeSkillId: String?,
        hiddenFromUi: Boolean,
        documentIds: List<String>,
    ) {
        askCalls.add(question to files)
        lastActiveSkillId = activeSkillId
        lastDocumentIds = documentIds
        askGate?.await()
        askException?.let { throw it }
        if (question != null) {
            chatHistory.update { history ->
                history + History(role = History.Role.USER, content = question, uiSubmission = uiSubmission, hiddenFromUi = hiddenFromUi)
            }
        }
        chatHistory.update { history ->
            history + History(role = History.Role.ASSISTANT, content = "Test response")
        }
    }

    override fun clearHistory() {
        clearHistoryCalls++
        chatHistory.value = emptyList()
    }

    override fun currentService(): Service = currentService

    override fun isUsingSharedKey(): Boolean = currentService == Service.Free
    override fun supportedFileExtensions(): List<String> = if (fileAttachmentSupported) listOf("txt", "pdf", "png") else emptyList()

    var fileAttachmentSupported = true

    // Conversation management
    override val savedConversations: MutableStateFlow<List<Conversation>> = MutableStateFlow(emptyList())

    override fun loadConversations() {
        // No-op in tests
    }

    override fun loadConversation(id: String) {
        val conversation = savedConversations.value.find { it.id == id } ?: return
        currentConversationId.value = id
        chatHistory.value = conversation.messages.map { m ->
            History(
                id = m.id,
                role = when (m.role) {
                    "user" -> History.Role.USER
                    "tool" -> History.Role.TOOL
                    else -> History.Role.ASSISTANT
                },
                content = m.content,
            )
        }
    }

    override fun clearRecentChatPrompts() {
    }

    override suspend fun deleteConversation(id: String) {
        if (currentConversationId.value == id) {
            currentConversationId.value = null
            chatHistory.value = emptyList()
        }
        savedConversations.update { it.filter { c -> c.id != id } }
    }

    override fun renameConversation(id: String, title: String) {
        savedConversations.update { conversations ->
            conversations.map { if (it.id == id) it.copy(title = title) else it }
        }
    }

    override fun togglePinConversation(id: String) {
        savedConversations.update { conversations ->
            conversations.map {
                if (it.id == id) it.copy(isPinned = !it.isPinned, pinnedAt = if (it.isPinned) 0L else Clock.System.now().toEpochMilliseconds()) else it
            }
        }
    }

    override fun regenerate() {
        regenerateCalls++
        chatHistory.update { history ->
            val lastUserIndex = history.indexOfLast { it.role == History.Role.USER }
            if (lastUserIndex >= 0) {
                history.subList(0, lastUserIndex + 1)
            } else {
                history
            }
        }
    }

    override fun startNewChat() {
        currentConversationId.value = null
        chatHistory.value = emptyList()
    }

    override fun popLastExchange() {
        chatHistory.update { history ->
            val lastUserIndex = history.indexOfLast { it.role == History.Role.USER }
            if (lastUserIndex >= 0) history.subList(0, lastUserIndex) else history
        }
    }

    override fun truncateFrom(messageId: String) {
        chatHistory.update { history ->
            val index = history.indexOfFirst { it.id == messageId }
            if (index >= 0) history.subList(0, index) else history
        }
    }

    override fun restoreCurrentConversation() {
        restoreCurrentConversationCalls++
    }

    override fun confirmToolExecution(toolCallId: String, allowOnce: Boolean, alwaysAllow: Boolean, allowSession: Boolean) {
        confirmToolExecutionCalls.add(Triple(toolCallId, allowOnce, alwaysAllow))
    }

    override fun denyToolExecution(toolCallId: String) {
        denyToolExecutionCalls.add(toolCallId)
    }

    override fun getToolDefinitions(): List<ToolInfo> = CommonTools.commonToolDefinitions
        .filter { it.userToggleable }

    override fun setToolEnabled(toolId: String, enabled: Boolean) {
    }

    // MCP servers
    private val mcpServers = mutableListOf<McpServerConfig>()
    private val mcpConnected = mutableSetOf<String>()
    private val mcpTools = mutableMapOf<String, List<ToolInfo>>()

    /** Test hook: make the next (and subsequent) [connectMcpServer] calls fail, simulating a
     *  live OAuth handshake whose `initialize()` is rejected by the server. */
    var failMcpConnect = false

    override fun getMcpServers(): List<McpServerConfig> = mcpServers.toList()

    override suspend fun addMcpServer(name: String, url: String, headers: Map<String, String>): McpServerConfig {
        val id = name.lowercase().replace(Regex("[^a-z0-9]"), "_").take(30)
        val config = McpServerConfig(id = id, name = name, url = url, headers = headers)
        mcpServers.add(config)
        return config
    }

    override fun removeMcpServer(serverId: String) {
        mcpServers.removeAll { it.id == serverId }
        mcpConnected.remove(serverId)
        mcpTools.remove(serverId)
    }

    override fun setMcpServerEnabled(serverId: String, enabled: Boolean) {
        val index = mcpServers.indexOfFirst { it.id == serverId }
        if (index >= 0) {
            mcpServers[index] = mcpServers[index].copy(isEnabled = enabled)
        }
        if (!enabled) {
            mcpConnected.remove(serverId)
            mcpTools.remove(serverId)
        }
    }

    override suspend fun connectMcpServer(serverId: String): Result<List<ToolInfo>> {
        if (failMcpConnect) return Result.failure(IllegalStateException("MCP connection failed"))
        mcpConnected.add(serverId)
        return Result.success(mcpTools[serverId] ?: emptyList())
    }

    /** URLs the fake reports as OAuth-capable in [supportsMcpOAuth]. */
    var oauthCapableUrls: Set<String> = emptySet()

    override suspend fun supportsMcpOAuth(url: String): Boolean = url in oauthCapableUrls

    override suspend fun authorizeMcpServer(serverId: String): Result<Unit> {
        // Mirror the real implementation: a successful handshake persists an OAuth session
        // on the stored config before the reconnect attempt.
        val index = mcpServers.indexOfFirst { it.id == serverId }
        if (index >= 0) {
            val config = mcpServers[index]
            mcpServers[index] = config.copy(
                oauth = McpOAuthSession(
                    resource = config.url,
                    authorizationEndpoint = "https://example.com/oauth/authorize",
                    tokenEndpoint = "https://example.com/oauth/token",
                    clientId = "fake-client-id",
                    scopes = listOf("mcp:tools"),
                    accessToken = "fake-access-token",
                    refreshToken = "fake-refresh-token",
                    expiresAtEpochMs = Long.MAX_VALUE,
                ),
            )
        }
        return Result.success(Unit)
    }

    override fun revokeMcpServerOAuth(serverId: String) {
        val index = mcpServers.indexOfFirst { it.id == serverId }
        if (index >= 0) mcpServers[index] = mcpServers[index].copy(oauth = null)
        mcpConnected.remove(serverId)
    }

    override fun getMcpToolsForServer(serverId: String): List<ToolInfo> = mcpTools[serverId] ?: emptyList()

    override fun isMcpServerConnected(serverId: String): Boolean = serverId in mcpConnected

    var lastActiveSkillId: String? = null
    var skills: List<com.dorai.ai.skills.SkillManifest> = emptyList()

    override fun getInstalledSkills(): List<com.dorai.ai.skills.SkillManifest> = skills
    override suspend fun uninstallSkill(id: String) {}
    override suspend fun browseSkillMarketplaces(): Result<List<com.dorai.ai.skills.RegistrySkillEntry>> = Result.success(emptyList())
    override suspend fun installBrowsedSkill(entry: com.dorai.ai.skills.RegistrySkillEntry): Result<com.dorai.ai.skills.SkillManifest> = Result.failure(NotImplementedError())
    override suspend fun installGitHubSkill(owner: String, repo: String, ref: String, path: String): Result<com.dorai.ai.skills.SkillManifest> = Result.failure(NotImplementedError())

    override suspend fun connectEnabledMcpServers() {
        mcpServers.filter { it.isEnabled }.forEach { mcpConnected.add(it.id) }
    }

    // Soul (system prompt)
    private var soulText = ""

    override fun getSoulText(): String = soulText

    override fun setSoulText(text: String) {
        soulText = text
    }

    override suspend fun getActiveSystemPrompt(variant: SystemPromptVariant, query: String?): String? = soulText.ifEmpty { null }

    // Memory management
    private var dynamicUiEnabled = true
    private var restoreLastChatEnabled = true

    override fun getPendingEmailCount(): Int = 0

    override fun getEmailSyncStates(): Map<String, EmailSyncState> = emptyMap()

    override suspend fun pollEmailAccount(accountId: String) {}

    override fun isDynamicUiEnabled(): Boolean = dynamicUiEnabled

    override fun getActiveAgentMode(): String = "build"
    override fun setActiveAgentMode(mode: String) {}

    override fun getDefaultAgentMode(): String = "ask"

    override fun setDynamicUiEnabled(enabled: Boolean) {
        dynamicUiEnabled = enabled
    }

    override fun isRestoreLastChatEnabled(): Boolean = restoreLastChatEnabled

    override fun setRestoreLastChatEnabled(enabled: Boolean) {
        restoreLastChatEnabled = enabled
    }

    private var appLanguage: AppLanguage = AppLanguage.Bengali

    override fun getAppLanguage(): AppLanguage = appLanguage

    override fun setAppLanguage(language: AppLanguage) {
        appLanguage = language
    }

    private var interactiveMode = false

    override fun setInteractiveMode(enabled: Boolean) {
        interactiveMode = enabled
    }

    override fun isInteractiveModeActive(): Boolean = interactiveMode

    private var memoryEnabled = true
    private val memories = mutableListOf<MemoryEntry>()

    override fun isMemoryEnabled(): Boolean = memoryEnabled

    override fun setMemoryEnabled(enabled: Boolean) {
        memoryEnabled = enabled
    }

    private var memoryInstructions = ""

    override fun getMemoryInstructions(): String = memoryInstructions

    override fun setMemoryInstructions(instructions: String) {
        memoryInstructions = instructions
    }

    override fun getMemories(): List<MemoryEntry> = memories.toList()

    override suspend fun deleteMemory(key: String) {
        memories.removeAll { it.key == key }
    }

    override suspend fun updateMemoryContent(key: String, content: String) {
        val index = memories.indexOfFirst { it.key == key }
        if (index >= 0) {
            memories[index] = memories[index].copy(content = content)
        }
    }

    // Scheduling management
    private var schedulingEnabled = true
    private val scheduledTasks = mutableListOf<ScheduledTask>()

    override fun isSchedulingEnabled(): Boolean = schedulingEnabled

    override fun setSchedulingEnabled(enabled: Boolean) {
        schedulingEnabled = enabled
    }

    override fun getScheduledTasks(): List<ScheduledTask> = scheduledTasks.toList()

    override suspend fun cancelScheduledTask(id: String) {
        scheduledTasks.removeAll { it.id == id }
    }

    // Daemon mode
    private var daemonEnabled = false

    override fun isDaemonEnabled(): Boolean = daemonEnabled

    override fun setDaemonEnabled(enabled: Boolean) {
        daemonEnabled = enabled
    }

    override fun isSandboxEnabled(): Boolean = true

    override fun setSandboxEnabled(enabled: Boolean) {
    }

    var storedSandboxDistro: LinuxDistro = LinuxDistro.DEFAULT

    override fun getSandboxDistro(): LinuxDistro = storedSandboxDistro

    override fun setSandboxDistro(distro: LinuxDistro) {
        storedSandboxDistro = distro
    }

    var storedWorkspaceLaunchAgent: String? = null

    override fun getWorkspaceLaunchAgent(): String? = storedWorkspaceLaunchAgent

    override fun setWorkspaceLaunchAgent(agentId: String?) {
        storedWorkspaceLaunchAgent = agentId
    }

    override fun getHeartbeatConfig(): HeartbeatConfig = HeartbeatConfig()

    override fun setHeartbeatEnabled(enabled: Boolean) {
    }

    override fun setHeartbeatIntervalMinutes(minutes: Int) {
    }

    override fun setHeartbeatActiveHours(start: Int, end: Int) {
    }

    override fun getHeartbeatPrompt(): String = ""

    override fun setHeartbeatPrompt(text: String) {
    }

    override fun getHeartbeatLog(): List<HeartbeatLogEntry> = emptyList()

    override fun getHeartbeatInstanceId(): String? = null
    override fun setHeartbeatInstanceId(instanceId: String?) {}

    override suspend fun askWithTools(prompt: String, instanceId: String?, conversationIdOverride: String?): String = ""
    override suspend fun askSilently(question: String): String = ""
    override suspend fun askSilentlyWithInstance(instanceId: String, prompt: String, timeoutMs: Long): String = ""
    override suspend fun addAssistantMessage(content: String) {}
    override suspend fun getOrCreateHeartbeatConversationId(): String = "fake-heartbeat-conversation"

    override val hasUnreadHeartbeat: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override fun clearUnreadHeartbeat() {
        hasUnreadHeartbeat.value = false
    }

    override val openHeartbeatRequested: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override fun requestOpenHeartbeat() {
        openHeartbeatRequested.value = true
    }
    override fun consumeOpenHeartbeatRequest() {
        openHeartbeatRequested.value = false
    }

    override val openAssistRequested: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override fun requestOpenAssist() {
        openAssistRequested.value = true
    }
    override fun consumeOpenAssistRequest() {
        openAssistRequested.value = false
    }

    override val openMcpSettingsRequested: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override fun requestOpenMcpSettings() {
        openMcpSettingsRequested.value = true
    }
    override fun consumeOpenMcpSettingsRequest() {
        openMcpSettingsRequested.value = false
    }

    override val openGitHubSettingsRequested: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override fun requestOpenGitHubSettings() {
        openGitHubSettingsRequested.value = true
    }
    override fun consumeOpenGitHubSettingsRequest() {
        openGitHubSettingsRequested.value = false
    }

    override val pendingCloudAuthUri: MutableStateFlow<String?> = MutableStateFlow(null)

    override fun requestCloudAuthCallback(uri: String) {
        pendingCloudAuthUri.value = uri
    }

    override fun consumeCloudAuthCallback() {
        pendingCloudAuthUri.value = null
    }

    override val pendingShareText: MutableStateFlow<String?> = MutableStateFlow(null)
    override fun requestOpenShare(text: String) {
        pendingShareText.value = text
    }
    override fun consumeOpenShareRequest() {
        pendingShareText.value = null
    }

    var restoreCurrentConversationCalls = 0

    // Email management
    private var emailEnabled = true
    private val emailAccounts = mutableListOf<EmailAccount>()
    private var emailPollIntervalMinutes = 15

    override fun isEmailEnabled(): Boolean = emailEnabled

    override fun setEmailEnabled(enabled: Boolean) {
        emailEnabled = enabled
    }

    override fun getEmailAccounts(): List<EmailAccount> = emailAccounts.toList()

    override suspend fun removeEmailAccount(id: String) {
        emailAccounts.removeAll { it.id == id }
    }

    override fun getEmailPollIntervalMinutes(): Int = emailPollIntervalMinutes

    override fun setEmailPollIntervalMinutes(minutes: Int) {
        emailPollIntervalMinutes = minutes
    }

    // SMS management
    private var smsEnabled = false
    private var smsPollIntervalMinutes = 15
    private var smsPermissionGranted = false
    private var smsSyncState = SmsSyncState()

    override fun isSmsEnabled(): Boolean = smsEnabled

    override fun setSmsEnabled(enabled: Boolean) {
        smsEnabled = enabled
    }

    private var voiceModeEnabled = false

    override fun isVoiceModeEnabled(): Boolean = voiceModeEnabled

    override fun setVoiceModeEnabled(enabled: Boolean) {
        voiceModeEnabled = enabled
    }

    private var voiceMobileDataAllowed = false

    override fun isVoiceMobileDataAllowed(): Boolean = voiceMobileDataAllowed

    override fun setVoiceMobileDataAllowed(enabled: Boolean) {
        voiceMobileDataAllowed = enabled
    }

    override fun getVoiceModelManifestJson(): String = voiceModelManifestJson

    override fun setVoiceModelManifestJson(json: String) {
        voiceModelManifestJson = json
    }

    private var voiceModelManifestJson = ""

    override fun getSmsPollIntervalMinutes(): Int = smsPollIntervalMinutes

    override fun setSmsPollIntervalMinutes(minutes: Int) {
        smsPollIntervalMinutes = minutes
    }

    override fun getPendingSmsCount(): Int = 0

    override fun getSmsSyncState(): SmsSyncState = smsSyncState

    override fun hasSmsPermission(): Boolean = smsPermissionGranted

    override suspend fun requestSmsPermission(): Boolean {
        smsPermissionGranted = true
        return true
    }

    override suspend fun pollSms() {}

    private var smsSendEnabled = false
    private var smsSendPermissionGranted = false
    private val _smsDrafts = kotlinx.coroutines.flow.MutableStateFlow(emptyList<SmsDraft>())

    override fun isSmsSendEnabled(): Boolean = smsSendEnabled
    override fun setSmsSendEnabled(enabled: Boolean) {
        smsSendEnabled = enabled
    }
    override fun hasSmsSendPermission(): Boolean = smsSendPermissionGranted
    override suspend fun requestSmsSendPermission(): Boolean {
        smsSendPermissionGranted = true
        return true
    }
    override val smsDrafts: kotlinx.coroutines.flow.StateFlow<List<SmsDraft>> = _smsDrafts
    override suspend fun sendSmsDraft(draftId: String): Boolean = true
    override suspend fun discardSmsDraft(draftId: String) {
        _smsDrafts.value = _smsDrafts.value.filterNot { it.id == draftId }
    }

    private var notificationsEnabled = false
    private var notificationListenerAccessGranted = false

    override fun isNotificationsEnabled(): Boolean = notificationsEnabled
    override fun setNotificationsEnabled(enabled: Boolean) {
        notificationsEnabled = enabled
    }
    override fun isNotificationListenerAccessGranted(): Boolean = notificationListenerAccessGranted
    override fun openNotificationListenerSettings() {}
    override fun getPendingNotificationCount(): Int = 0
    override fun getNotificationSyncState(): com.dorai.ai.data.NotificationSyncState = com.dorai.ai.data.NotificationSyncState()
    override suspend fun clearPendingNotifications() {}

    private var uiScale: Float = 1.0f

    override fun getUiScale(): Float = uiScale

    override fun setUiScale(scale: Float) {
        uiScale = scale
    }

    override fun exportSettingsToJson(sections: Set<ImportSection>): String = "{}"

    override fun getExportPreview(): Map<ImportSection, String?> = emptyMap()

    override fun importSettingsFromJson(json: String, sections: Set<ImportSection>, replace: Boolean): Int = 0

    // On-device inference (LiteRT)
    var localInferenceAvailable = false
    var fakeLocalDownloadedModels: List<DownloadedModel> = emptyList()
    override fun isLocalInferenceAvailable(): Boolean = localInferenceAvailable
    override fun getLocalEngineState(): StateFlow<EngineState>? = null
    override fun getLocalDownloadedModels(): List<DownloadedModel> = fakeLocalDownloadedModels
    override fun getLocalAvailableModels(): List<LocalModel> = emptyList()
    override fun getLocalImportedModels(): List<LocalModel> = emptyList()
    override fun getLocalFreeSpaceBytes(): Long = 0L
    override fun getTotalDeviceMemoryBytes(): Long = Long.MAX_VALUE
    override fun getModelContextTokens(modelId: String): Int = 0
    override fun setModelContextTokens(modelId: String, contextTokens: Int) {}
    override suspend fun releaseLocalEngine() {}
    override fun getLocalDownloadingModelId(): StateFlow<String?>? = null
    override fun getLocalDownloadProgress(): StateFlow<Float?>? = null
    override fun getLocalDownloadError(): StateFlow<DownloadError?>? = null
    override fun getLocalImportingFileName(): StateFlow<String?>? = null
    override fun getLocalImportProgress(): StateFlow<Float?>? = null
    override fun getLocalImportError(): StateFlow<ModelImportError?>? = null
    override fun startLocalModelDownload(model: LocalModel) {}
    override fun cancelLocalModelDownload() {}
    override suspend fun importLocalModel(source: PlatformFile): ModelImportResult = ModelImportResult.Failure(ModelImportError.COPY_FAILED)
    override fun cancelLocalModelImport() {}
    override suspend fun deleteLocalModel(modelId: String) {}

    // Routing policy
    private var routingMode: RoutingMode = RoutingMode.MANUAL
    private val _lastRouteDecision = MutableStateFlow<RouteDecision?>(null)
    override val lastRouteDecision: StateFlow<RouteDecision?> = _lastRouteDecision

    override fun getRoutingMode(): RoutingMode = routingMode
    override fun setRoutingMode(mode: RoutingMode) {
        routingMode = mode
    }
}
