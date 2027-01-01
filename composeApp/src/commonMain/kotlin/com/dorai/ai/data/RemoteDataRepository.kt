@file:OptIn(ExperimentalEncodingApi::class, ExperimentalTime::class, ExperimentalUuidApi::class)

package com.dorai.ai.data

import com.dorai.ai.SandboxController
import com.dorai.ai.compressImageBytes
import com.dorai.ai.currentPlatform
import com.dorai.ai.data.ModelCapabilityPipeline
import com.dorai.ai.data.providers.buildAnthropicMessages
import com.dorai.ai.data.providers.buildOpenAIMessages
import com.dorai.ai.data.providers.toResponsesInput
import com.dorai.ai.documents.DocumentChunk
import com.dorai.ai.documents.DocumentEmbedder
import com.dorai.ai.documents.DocumentPipeline
import com.dorai.ai.documents.DocumentPromptRenderer
import com.dorai.ai.documents.DocumentRecord
import com.dorai.ai.documents.DocumentRetriever
import com.dorai.ai.documents.DocumentStore
import com.dorai.ai.email.EmailPoller
import com.dorai.ai.formatFileSize
import com.dorai.ai.getAvailableTools
import com.dorai.ai.getPlatformToolDefinitions
import com.dorai.ai.httpClient
import com.dorai.ai.inference.DownloadError
import com.dorai.ai.inference.DownloadedModel
import com.dorai.ai.inference.EngineState
import com.dorai.ai.inference.InferenceMessage
import com.dorai.ai.inference.LocalInferenceEngine
import com.dorai.ai.inference.LocalModel
import com.dorai.ai.inference.LocalRuntimeId
import com.dorai.ai.inference.LocalRuntimeRegistry
import com.dorai.ai.inference.LocalTool
import com.dorai.ai.inference.ModelImportError
import com.dorai.ai.inference.ModelImportResult
import com.dorai.ai.inference.NoModelDownloadedException
import com.dorai.ai.inference.RuntimeAvailability
import com.dorai.ai.inference.getTotalMemoryBytes
import com.dorai.ai.linux.LinuxDistro
import com.dorai.ai.mcp.McpServerConfig
import com.dorai.ai.mcp.McpServerManager
import com.dorai.ai.network.AllServicesFailedException
import com.dorai.ai.network.AnthropicInsufficientCreditsException
import com.dorai.ai.network.AnthropicInvalidApiKeyException
import com.dorai.ai.network.AnthropicRateLimitExceededException
import com.dorai.ai.network.CloudflareEmbeddingClient
import com.dorai.ai.network.ContextWindowExceededException
import com.dorai.ai.network.FileTooLargeException
import com.dorai.ai.network.GeminiInvalidApiKeyException
import com.dorai.ai.network.GeminiRateLimitExceededException
import com.dorai.ai.network.OpenAICompatibleBadRequestException
import com.dorai.ai.network.OpenAICompatibleContentModerationException
import com.dorai.ai.network.OpenAICompatibleEmptyResponseException
import com.dorai.ai.network.OpenAICompatibleGenericException
import com.dorai.ai.network.OpenAICompatibleInvalidApiKeyException
import com.dorai.ai.network.OpenAICompatibleModelNotFoundException
import com.dorai.ai.network.OpenAICompatibleQuotaExhaustedException
import com.dorai.ai.network.OpenAICompatibleRateLimitExceededException
import com.dorai.ai.network.OpenAICompatibleRequestTooLargeException
import com.dorai.ai.network.Requests
import com.dorai.ai.network.ServiceCredentials
import com.dorai.ai.network.UiError
import com.dorai.ai.network.UnsupportedFileTypeException
import com.dorai.ai.network.dtos.anthropic.extractText
import com.dorai.ai.network.dtos.gemini.extractText
import com.dorai.ai.network.dtos.openaicompatible.extractInlineToolCalls
import com.dorai.ai.network.dtos.openairesponses.OpenAIResponsesResponseDto
import com.dorai.ai.network.dtos.supabase.SupabaseMatchMemoryResultDto
import com.dorai.ai.network.firebase.FirebaseConfig
import com.dorai.ai.network.firebase.FirebaseMessagingClient
import com.dorai.ai.network.modeldiscovery.ModelDiscoveryRegistry
import com.dorai.ai.network.supabase.SupabaseConfig
import com.dorai.ai.network.supabase.SupabaseRestClient
import com.dorai.ai.network.toUiError
import com.dorai.ai.network.tools.Tool
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.skills.RegistrySkillEntry
import com.dorai.ai.skills.SkillManager
import com.dorai.ai.skills.SkillManifest
import com.dorai.ai.sms.SmsPoller
import com.dorai.ai.sms.SmsReader
import com.dorai.ai.sms.SmsSendResult
import com.dorai.ai.sms.SmsSender
import com.dorai.ai.tools.NotificationListenerController
import com.dorai.ai.tools.PermissionController
import com.dorai.ai.ui.chat.History
import com.dorai.ai.ui.chat.ToolCallInfo
import com.dorai.ai.ui.chat.toGeminiMessageDto
import com.dorai.ai.ui.settings.SettingsModel
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.default_soul
import dorai.composeapp.generated.resources.error_service_unavailable
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.mimeType
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.jetbrains.compose.resources.getString
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private const val MAX_TOOL_ITERATIONS = 15
private const val MIN_TOOL_DISPLAY_MS = 400L
private const val MAX_REPEATED_TOOL_CALLS = 3
private const val MAX_API_RETRIES = 2
private const val MAX_HEARTBEAT_MESSAGES = 50
private const val ESTIMATED_CHARS_PER_TOKEN = 4
private const val COMPACTION_THRESHOLD = 0.7 // Compact when history exceeds 70% of context window
private const val COMPACTION_KEEP_RECENT = 4 // Number of recent user exchanges to keep verbatim

/**
 * Minimum gap between streamed history writes. A fast model can emit dozens of deltas per
 * second; coalescing to ~20 updates/s keeps the timeline smooth without re-deriving the whole
 * chat state on every token.
 */
private const val STREAM_FLUSH_INTERVAL_MS = 24L

// Explicit allowlist of tools exposed to the on-device (LiteRT) model. We use a
// hardcoded name list rather than a structural filter because small Gemma models hit
// litert-lm's strict ANTLR function-call parser hard on anything more complex than
// a couple of string parameters. Excluded by design: memory_learn (4 params + enum),
// schedule_task / list_tasks / cancel_task (datetime + cron), the entire email family,
// the heartbeat config tools, and MCP tools.
internal val LOCAL_TOOL_ALLOWLIST = setOf(
    "get_local_time",
    "get_location_from_ip",
    "web_search",
    "open_url",
    "memory_store",
    "memory_forget",
    "memory_reinforce",
    "execute_shell_command",
    // Device actions ported from Google AI Edge Gallery mobile-actions.
    "flashlight_on",
    "flashlight_off",
    "create_contact",
    "send_email",
    "show_location_on_map",
    "open_wifi_settings",
    "create_calendar_event",
)

/**
 * The Responses API reports a failed turn inside a 200 body (`status: "failed"`), which would
 * otherwise read as an empty answer. Surface OpenAI's message instead of a generic empty-response
 * error.
 */
private fun OpenAIResponsesResponseDto.throwIfFailed(service: Service) {
    val message = error?.message ?: return
    throw OpenAICompatibleGenericException("${service.displayName}: $message")
}

private data class LoopChatResult(
    val textContent: String,
    val reasoningContent: String? = null,
    val isThinkingContent: Boolean = false,
    val toolCalls: List<ToolCallInfo>,
)

/** Final answer from a single assistant turn — text and (optionally) the reasoning trace
 * that produced it. Returned from [askWithService] so the caller can persist both. */
private data class AssistantTurn(
    val content: String,
    val reasoningContent: String? = null,
    /** Display name of the service that actually produced this answer. */
    val answeredByService: String? = null,
    /** Display name of the model that actually produced this answer. */
    val answeredByModel: String? = null,
    /** True when the answer came from a fallback (another service or model) instead of the selection. */
    val isFallbackAnswer: Boolean = false,
)

/** Which service/model produced an answer, so the chat can attribute the response row. */
private data class AnsweredBy(
    val serviceName: String,
    val modelName: String,
    val isFallback: Boolean,
)

private enum class BailoutReason { LIMIT_REACHED, REPEATING }

private fun bailoutPrompt(reason: BailoutReason): String = when (reason) {
    BailoutReason.LIMIT_REACHED -> "You have reached the tool call limit. Please respond with the best answer you have so far based on the information gathered. ${PromptLanguageRules.FOLLOW_MARKER}"
    BailoutReason.REPEATING -> "You are repeating the same tool calls. Please respond with the best answer you have so far. ${PromptLanguageRules.FOLLOW_MARKER}"
}

private interface ToolLoopStrategy {
    suspend fun chat(history: List<History>, systemPrompt: String?): LoopChatResult
    suspend fun bailout(history: List<History>, systemPrompt: String?, reason: BailoutReason): String

    /**
     * Context budget used to trim the request copy of the history each tool round. Providers that
     * send the history as-is (Gemini, Anthropic) declare their window here; the OpenAI-compatible
     * strategy trims the built message list inside [chat] instead and leaves this null.
     */
    val historyContextWindowTokens: Int? get() = null
}

class RemoteDataRepository(
    private val requests: Requests,
    private val appSettings: AppSettings,
    private val conversationStorage: ConversationStorage,
    private val toolExecutor: ToolExecutor,
    private val memoryStore: MemoryStore,
    private val taskStore: TaskStore,
    private val heartbeatManager: HeartbeatManager,
    private val emailStore: EmailStore,
    private val emailPoller: EmailPoller,
    private val smsStore: SmsStore,
    private val smsPoller: SmsPoller,
    private val smsReader: SmsReader,
    private val smsPermissionController: PermissionController,
    private val smsSendPermissionController: PermissionController,
    private val smsSender: SmsSender,
    private val smsDraftStore: SmsDraftStore,
    private val notificationStore: NotificationStore,
    private val notificationListenerController: NotificationListenerController,
    private val mcpServerManager: McpServerManager,
    private val skillManager: SkillManager,
    private val sandboxController: SandboxController,
    private val localInferenceEngine: LocalInferenceEngine? = null,
    private val localRuntimeRegistry: LocalRuntimeRegistry? = null,
    private val routingPolicy: RoutingPolicy = RoutingPolicy(),
    private val modelDiscovery: ModelDiscoveryRegistry = ModelDiscoveryRegistry.create(httpClient()),
    private val supabaseVectorStore: SupabaseVectorStore = SupabaseVectorStore(
        supabaseRestClient = SupabaseRestClient(httpClient()),
        embeddingClient = CloudflareEmbeddingClient(httpClient()),
    ),
    private val documentStore: DocumentStore? = null,
    private val documentEmbedder: DocumentEmbedder? = null,
) : DataRepository {

    private val documentPipeline: DocumentPipeline? =
        if (documentStore != null && documentEmbedder != null) DocumentPipeline(documentStore, documentEmbedder) else null
    private val documentRetriever: DocumentRetriever? =
        if (documentStore != null && documentEmbedder != null) DocumentRetriever(documentStore, documentEmbedder) else null
    private var pendingActiveDocumentIds: List<String> = emptyList()

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        memoryStore.onMemoryStored = { entry ->
            if (appSettings.isSupabaseVectorMemoryEnabled()) {
                val cfAccountId = appSettings.getCloudflareAccountId()
                val cfToken = appSettings.getCloudflareApiToken()
                val supaUrl = appSettings.getSupabaseUrl()
                val supaKey = appSettings.getSupabaseAnonKey()
                val supaConfig = SupabaseConfig(url = supaUrl, anonKey = supaKey)

                if (cfAccountId.isNotBlank() && cfToken.isNotBlank() && supaConfig.isValid) {
                    repositoryScope.launch {
                        runCatching {
                            supabaseVectorStore.saveMemory(
                                config = supaConfig,
                                entry = entry,
                                cloudflareAccountId = cfAccountId,
                                cloudflareToken = cfToken,
                            )
                        }
                    }
                }
            }
        }

        memoryStore.onMemoryForgotten = { key ->
            if (appSettings.isSupabaseVectorMemoryEnabled()) {
                val supaUrl = appSettings.getSupabaseUrl()
                val supaKey = appSettings.getSupabaseAnonKey()
                val supaConfig = SupabaseConfig(url = supaUrl, anonKey = supaKey)

                if (supaConfig.isValid) {
                    repositoryScope.launch {
                        runCatching {
                            supabaseVectorStore.forgetMemory(
                                config = supaConfig,
                                key = key,
                            )
                        }
                    }
                }
            }
        }
    }

    private val toolPermissionManager = ToolPermissionManager(appSettings, mcpServerManager)

    private val _lastRouteDecision = MutableStateFlow<RouteDecision?>(null)
    override val lastRouteDecision: StateFlow<RouteDecision?> = _lastRouteDecision.asStateFlow()

    override fun getRoutingMode(): RoutingMode = appSettings.getRoutingMode()

    override fun setRoutingMode(mode: RoutingMode) {
        appSettings.setRoutingMode(mode)
    }

    private data class PendingToolExecution(
        val deferred: CompletableDeferred<ToolConfirmationResult>,
        val toolName: String,
        val arguments: String,
        val callId: String,
        val scope: String? = null,
    )

    private data class ToolConfirmationResult(
        val approved: Boolean,
        val allowOnce: Boolean = false,
        val alwaysAllow: Boolean = false,
    )

    private val pendingToolExecutions = mutableMapOf<String, PendingToolExecution>()

    private val prettyJson = Json { prettyPrint = true }

    /**
     * Returns the tools exposed to the on-device (LiteRT) model. Filtered by name against
     * [LOCAL_TOOL_ALLOWLIST]. Tools the user has disabled in settings (e.g. shell command,
     * which is gated behind `isToolEnabled("execute_shell_command")`) won't appear in
     * `getAvailableTools()` in the first place, so they're naturally excluded.
     */
    private fun getLocalSafeTools(): List<Tool> {
        // On-device (LiteRT) tools are exposed only from [LOCAL_TOOL_ALLOWLIST].
        // Everything else is off the table for small on-device models.
        return getAvailableTools().filter { it.schema.name in LOCAL_TOOL_ALLOWLIST }
    }

    /**
     * Whether the on-device model file for [modelId] carries a tool section in its chat
     * template. A model that doesn't isn't merely worse at tools — it answers *instead* of
     * calling them, inventing whatever the tool would have returned, which is how Qwen3
     * 0.6B reports a fictional time rather than calling `get_local_time`. Withholding the
     * tools makes it a plain chat model, which is what it actually is.
     *
     * The engine reports null when it cannot read the declaration (iOS, or a bundle whose
     * metadata predates it). That is *unknown*, not *no*: keep offering the allowlist there
     * so existing setups behave exactly as before.
     */
    private suspend fun localModelDeclaresTools(modelId: String): Boolean = localInferenceEngine?.modelCapabilities(modelId)?.supportsFunctionCalling != false

    // Per-instance model storage: instanceId -> models flow
    private val modelsByInstance: MutableMap<String, MutableStateFlow<List<SettingsModel>>> = mutableMapOf()

    /** Build credentials from per-instance settings */
    private fun instanceCredentials(instanceId: String, service: Service): ServiceCredentials = ServiceCredentials(
        apiKey = appSettings.getInstanceApiKey(instanceId),
        modelId = if (service == Service.Free) {
            appSettings.getFreeMode().modelId
        } else {
            appSettings.getInstanceEffectiveModelId(instanceId).ifEmpty { appSettings.getSelectedModelId(service) }
        },
        baseUrl = getInstanceBaseUrl(instanceId, service),
        cloudflareGatewayId = if (service == Service.CloudflareAIGateway) appSettings.getInstanceCloudflareGatewayId(instanceId) else "",
    )

    override val chatHistory: MutableStateFlow<List<History>> = MutableStateFlow(emptyList())

    private val _currentConversationId = MutableStateFlow<String?>(null)
    override val currentConversationId: StateFlow<String?> = _currentConversationId

    private val _fallbackStatus = MutableStateFlow<FallbackStatus?>(null)
    override val fallbackStatus: StateFlow<FallbackStatus?> = _fallbackStatus

    override val savedConversations: StateFlow<List<Conversation>> = conversationStorage.conversations

    override fun getConfiguredServiceInstances(): List<ServiceInstance> = appSettings.getConfiguredServiceInstances()
        .filter { instance ->
            val service = Service.fromIdOrNull(instance.serviceId) ?: return@filter false
            service != Service.Free && !KeylessFreeTierFallback.isInternalService(service)
        }

    override fun addConfiguredService(serviceId: String): ServiceInstance {
        val instanceId = appSettings.generateInstanceId(serviceId)
        val instance = ServiceInstance(instanceId = instanceId, serviceId = serviceId)
        val current = appSettings.getConfiguredServiceInstances().toMutableList()
        current.add(instance)
        appSettings.setConfiguredServiceInstances(current)
        appSettings.setFreeServicePrimary(false)
        return instance
    }

    override fun removeConfiguredService(instanceId: String) {
        val current = appSettings.getConfiguredServiceInstances().toMutableList()
        current.removeAll { it.instanceId == instanceId }
        appSettings.setConfiguredServiceInstances(current)
        appSettings.removeInstanceSettings(instanceId)
        modelsByInstance.remove(instanceId)
    }

    override fun reorderConfiguredServices(orderedInstanceIds: List<String>) {
        val current = appSettings.getConfiguredServiceInstances()
        val byId = current.associateBy { it.instanceId }
        val reordered = orderedInstanceIds.mapNotNull { byId[it] }
        appSettings.setConfiguredServiceInstances(reordered)
    }

    override fun getServiceEntries(): List<ServiceEntry> {
        val warnedIds = mutableSetOf<String>()
        return getConfiguredServiceInstances().mapNotNull { instance ->
            // A corrupt/unknown serviceId (e.g. after a botched restore) must not
            // silently degrade to the Free service with wrong credentials — surface
            // it once and skip the entry instead.
            val service = Service.fromIdOrNull(instance.serviceId)
            if (service == null) {
                if (warnedIds.add(instance.serviceId)) {
                    println("Unknown serviceId '${instance.serviceId}' in configured services; skipping entry ${instance.instanceId}")
                }
                return@mapNotNull null
            }
            val modelId = appSettings.getInstanceEffectiveModelId(instance.instanceId).ifEmpty {
                appSettings.getSelectedModelId(service)
            }
            val customName = appSettings.getInstanceCustomName(instance.instanceId)
            ServiceEntry(
                instanceId = instance.instanceId,
                serviceId = service.id,
                serviceName = customName.ifBlank { service.displayName },
                modelId = modelId,
                icon = service.icon,
                executionLocation = Service.resolveExecutionLocation(service, getInstanceBaseUrl(instance.instanceId, service)),
            )
        }
    }

    override fun isFreeFallbackEnabled(): Boolean = appSettings.isFreeFallbackEnabled()

    override fun setFreeFallbackEnabled(enabled: Boolean) {
        appSettings.setFreeFallbackEnabled(enabled)
    }

    override fun getFreeMode(): FreeMode = appSettings.getFreeMode()

    override fun setFreeMode(mode: FreeMode) {
        appSettings.setFreeMode(mode)
    }

    override fun isFreeServicePrimary(): Boolean = appSettings.isFreeServicePrimary()

    override fun setFreeServicePrimary(primary: Boolean) {
        appSettings.setFreeServicePrimary(primary)
    }

    // Per-instance settings
    override fun getInstanceApiKey(instanceId: String): String = appSettings.getInstanceApiKey(instanceId)

    override fun updateInstanceApiKey(instanceId: String, apiKey: String) {
        appSettings.setInstanceApiKey(instanceId, apiKey)
    }

    override fun getInstanceBaseUrl(instanceId: String, service: Service): String {
        val url = appSettings.getInstanceBaseUrl(instanceId)
        return url.ifBlank { if (service is Service.OpenAICompatible) Service.DEFAULT_OPENAI_COMPATIBLE_BASE_URL else "" }
    }

    override fun getInstanceBaseUrlRaw(instanceId: String): String = appSettings.getInstanceBaseUrl(instanceId)

    override fun getInstanceConnectionStatus(instanceId: String): String = appSettings.getInstanceConnectionStatus(instanceId)

    override fun setInstanceConnectionStatus(instanceId: String, status: String) {
        appSettings.setInstanceConnectionStatus(instanceId, status)
    }

    override fun getInstanceCustomName(instanceId: String): String = appSettings.getInstanceCustomName(instanceId)

    override fun updateInstanceCustomName(instanceId: String, name: String) {
        appSettings.setInstanceCustomName(instanceId, name)
    }

    override fun getInstanceCloudflareGatewayId(instanceId: String): String = appSettings.getInstanceCloudflareGatewayId(instanceId)

    override fun updateInstanceCloudflareGatewayId(instanceId: String, gatewayId: String) {
        appSettings.setInstanceCloudflareGatewayId(instanceId, gatewayId.trim())
    }

    override fun updateInstanceBaseUrl(instanceId: String, baseUrl: String) {
        appSettings.setInstanceBaseUrl(instanceId, baseUrl)
    }

    override fun getInstanceModels(instanceId: String, service: Service): StateFlow<List<SettingsModel>> = modelsByInstance.getOrPut(instanceId) {
        val selectedModelId = appSettings.getInstanceModelId(instanceId)
        // The picker is populated from the provider's own /models endpoint after the key is
        // validated. Do not seed it from the curated `Service.defaultModels` catalog: those
        // hardcoded ids go stale and would appear before any request is made. Only an already
        // chosen id is shown so an existing selection stays visible while the fetch runs.
        val models = if (selectedModelId.isNotEmpty()) {
            listOf(
                SettingsModel(
                    id = selectedModelId,
                    subtitle = "",
                    isSelected = true,
                    isManualEntry = true,
                ),
            )
        } else {
            emptyList()
        }
        MutableStateFlow(models)
    }

    override fun updateInstanceSelectedModel(instanceId: String, service: Service, modelId: String) {
        appSettings.setInstanceModelId(instanceId, modelId)
        modelsByInstance[instanceId]?.update { models ->
            ensureSelectedModelPresent(models, modelId)
        }
        // Free the previously-loaded on-device model as soon as the user picks a new one.
        // Deferring until the next chat would briefly hold both models' GPU buffers resident
        // and the driver's lazy reclaim can push us past LMK thresholds on mid-range devices.
        if (service.isOnDevice && localInferenceEngine?.currentModelId?.let { it != modelId } == true) {
            localInferenceEngine.releaseInBackground()
        }
    }

    /**
     * Models one request may run for [instanceId], in the order they should be tried: the
     * user's own selection first, then every other model in the instance's Model List when
     * "Auto" is selected. A normal selection — or a list the provider has not exposed yet —
     * stays a single entry, so the request path is unchanged when Auto is off.
     */
    private fun instanceModelCandidates(instanceId: String, service: Service): List<String> {
        if (service == Service.Free || service.isOnDevice) {
            // Free walks the keyless target list and local inference runs one downloaded
            // model; neither has a Model List to expand.
            return listOf(instanceCredentials(instanceId, service).modelId)
        }
        val selected = appSettings.getInstanceEffectiveModelId(instanceId)
            .ifEmpty { appSettings.getSelectedModelId(service) }
        val listed = getInstanceModels(instanceId, service).value.map { it.id }
        // "Auto" walks the whole Model List (selection first); a pinned model stays single.
        return AutoModelSelection.ordered(
            selectedModelId = selected,
            autoEnabled = appSettings.getInstanceAutoModelEnabled(instanceId),
            listedModelIds = listed,
        )
    }

    /** Attribution for the chat row: which service/model actually produced the answer. */
    private fun answeredByFor(entry: FallbackEntry, modelId: String, isFallback: Boolean): AnsweredBy = AnsweredBy(
        serviceName = appSettings.getInstanceCustomName(entry.instanceId).ifBlank { entry.service.displayName },
        modelName = modelDisplayName(entry.instanceId, entry.service, modelId),
        isFallback = isFallback,
    )

    /** Human-readable model name: the provider list's display name when it is known. */
    private fun modelDisplayName(instanceId: String, service: Service, modelId: String): String {
        if (service == Service.Free) return KeylessFreeTierFallback.DISPLAY_NAME
        if (modelId.isBlank()) return appSettings.getInstanceCustomName(instanceId).ifBlank { service.displayName }
        val listed = getInstanceModels(instanceId, service).value.firstOrNull { it.id == modelId }
        return listed?.displayName?.takeIf { it.isNotBlank() } ?: modelId
    }

    override fun getInstanceUseCustomModel(instanceId: String): Boolean = appSettings.getInstanceUseCustomModel(instanceId)

    override fun getInstanceAutoModelEnabled(instanceId: String): Boolean = appSettings.getInstanceAutoModelEnabled(instanceId)

    override fun updateInstanceAutoModelEnabled(instanceId: String, enabled: Boolean) {
        appSettings.setInstanceAutoModelEnabled(instanceId, enabled)
    }

    override fun updateInstanceUseCustomModel(instanceId: String, useCustom: Boolean) {
        if (useCustom && appSettings.getInstanceCustomModelId(instanceId).isBlank()) {
            // Prefill from list selection so the field is not empty when the checkbox is first enabled.
            val listModelId = appSettings.getInstanceModelId(instanceId)
            if (listModelId.isNotBlank()) {
                appSettings.setInstanceCustomModelId(instanceId, listModelId)
            }
        }
        appSettings.setInstanceUseCustomModel(instanceId, useCustom)
    }

    override fun getInstanceCustomModelId(instanceId: String): String = appSettings.getInstanceCustomModelId(instanceId)

    override fun updateInstanceCustomModelId(instanceId: String, modelId: String) {
        appSettings.setInstanceCustomModelId(instanceId, modelId)
    }

    override fun clearInstanceModels(instanceId: String, service: Service) {
        modelsByInstance[instanceId]?.update { emptyList() }
    }

    override suspend fun validateConnection(service: Service, instanceId: String) {
        if (service.isOnDevice) {
            fetchInstanceModels(service, instanceId)
            return
        }
        // With adapter-based discovery, key validation happens at discovery time.
        // Collapse to fetchInstanceModels for all non-Free/LiteRT services.
        fetchInstanceModels(service, instanceId)
    }

    private suspend fun fetchInstanceModels(service: Service, instanceId: String) {
        if (service == Service.LiteRT) {
            val engine = localInferenceEngine ?: return
            val selectedModelId = appSettings.getInstanceModelId(instanceId)
            val downloaded = engine.getDownloadedModels()
            val models = downloaded.map {
                SettingsModel(
                    id = it.id,
                    subtitle = "${it.displayName} (${formatFileSize(it.sizeBytes)})",
                    isSelected = it.id == selectedModelId,
                )
            }
            updateModelsForInstance(instanceId, models, service)
            return
        }
        if (service == Service.Free) return

        val adapter = modelDiscovery.adapterFor(service)
        if (adapter == null) {
            // No adapter registered — fall back to defaultModels if available
            if (service.defaultModels.isNotEmpty()) {
                val selectedModelId = appSettings.getInstanceModelId(instanceId)
                val models = service.defaultModels.map {
                    SettingsModel(
                        id = it.id,
                        subtitle = it.subtitle,
                        descriptionRes = it.descriptionRes,
                        isSelected = it.id == selectedModelId,
                    )
                }
                updateModelsForInstance(instanceId, models, service)
            }
            return
        }

        val creds = instanceCredentials(instanceId, service)
        val selectedModelId = appSettings.getInstanceModelId(instanceId)
        val discovered = adapter.discoverModels(creds)
        val mapped = ModelCapabilityPipeline.toSettingsModels(service, discovered, selectedModelId)
        updateModelsForInstance(instanceId, mapped, service)
    }

    /**
     * Fetches [service]'s model list for [instanceId] and publishes it. [fetchAndMap] is the only
     * per-provider part: it issues the request and maps the response to [SettingsModel]s, given
     * the instance credentials and the currently selected model id.
     */
    private suspend fun fetchModelsForInstance(
        service: Service,
        instanceId: String,
        fetchAndMap: suspend (ServiceCredentials, String) -> List<SettingsModel>,
    ) {
        val creds = instanceCredentials(instanceId, service)
        val selectedModelId = appSettings.getInstanceModelId(instanceId)
        updateModelsForInstance(instanceId, fetchAndMap(creds, selectedModelId))
    }

    private fun updateModelsForInstance(instanceId: String, models: List<SettingsModel>, service: Service? = null) {
        val selectedModelId = appSettings.getInstanceModelId(instanceId)
        val withSelected = ensureSelectedModelPresent(models, selectedModelId)
        val flow = modelsByInstance.getOrPut(instanceId) { MutableStateFlow(emptyList()) }
        flow.update { withSelected }
        // Only auto-pick when nothing is stored yet — never overwrite a custom / unlisted model id.
        if (withSelected.isNotEmpty() && withSelected.none { it.isSelected }) {
            val default = pickDefaultModel(withSelected, service)
            if (default != null) {
                appSettings.setInstanceModelId(instanceId, default.id)
                flow.update { m -> m.map { it.copy(isSelected = it.id == default.id) } }
            }
        }
    }

    private fun pickDefaultModel(models: List<SettingsModel>, service: Service? = null): SettingsModel? {
        val defaultModel = service?.defaultModel
        if (defaultModel != null) {
            models.firstOrNull { it.id == defaultModel }?.let { return it }
        }
        // Respect the provider's own ordering (the Free tier relies on it); no model-id guessing.
        return models.firstOrNull()
    }

    private suspend fun askWithLocalEngine(
        messages: List<History>,
        systemPrompt: String?,
        instanceId: String,
        history: MutableStateFlow<List<History>> = chatHistory,
    ): String {
        val engine = localInferenceEngine
            ?: throw IllegalStateException("On-device inference not available on this platform")

        val modelId = appSettings.getInstanceModelId(instanceId)
        val downloadedModels = engine.getDownloadedModels()
        val model = downloadedModels.find { it.id == modelId }
            ?: downloadedModels.firstOrNull()
            ?: throw NoModelDownloadedException()

        val catalogModel = engine.getAvailableModels().find { it.id == model.id }
        val storedContext = appSettings.getModelContextTokens(model.id)
        val contextTokens = if (storedContext > 0) storedContext else catalogModel?.defaultContextTokens ?: 0

        val needsInit = engine.engineState.value != EngineState.READY || engine.currentModelId != model.id
        if (needsInit) {
            val statusEntry = History(
                role = History.Role.TOOL_EXECUTING,
                content = "",
                toolName = "Initializing ${model.displayName}",
                isStatusMessage = true,
                sentAt = Clock.System.now().toEpochMilliseconds(),
            )
            history.update { it + statusEntry }
            try {
                engine.initialize(model, contextTokens)
            } finally {
                history.update { h -> h.filter { it.id != statusEntry.id } }
            }
        } else {
            engine.initialize(model, contextTokens)
        }

        // Callers pass either a CHAT_LOCAL system prompt (chat + silent paths) or null
        // (Splinterlands via `askSilentlyWithInstance`, where the caller owns the full
        // prompt shape). We hand whichever one through to the engine unchanged.
        // Native litert-lm `automaticToolCalling` owns the tool loop — our allowlisted
        // tools are passed once via [localToolDescriptionJson] and the engine drives them.
        val localTools: List<LocalTool> = if (localModelDeclaresTools(model.id)) {
            getLocalSafeTools().map { tool ->
                LocalTool(
                    name = tool.schema.name,
                    descriptionJsonString = localToolDescriptionJson(tool),
                    execute = { jsonArgs -> runLocalToolWithUiFeedback(tool.schema.name, jsonArgs, history) },
                )
            }
        } else {
            emptyList()
        }

        val inferenceMessages = buildList {
            for (msg in messages) {
                when (msg.role) {
                    History.Role.USER ->
                        add(InferenceMessage(role = "user", content = msg.content))

                    History.Role.ASSISTANT ->
                        // A tool-call-only turn has empty content and would enter the local
                        // context as a blank assistant bubble — skip it entirely.
                        if (msg.content.isNotBlank()) {
                            add(InferenceMessage(role = "assistant", content = msg.content))
                        }

                    History.Role.TOOL ->
                        // The on-device engine has no notion of the OpenAI tool protocol;
                        // digest tool results as user turns so the model can see what the
                        // tools returned. Cap each one so one big shell dump doesn't flood
                        // the small context window.
                        add(
                            InferenceMessage(
                                role = "user",
                                content = "Tool result (${msg.toolName ?: "tool"}): ${msg.content.take(2000)}",
                            ),
                        )

                    else -> Unit // TOOL_EXECUTING / TOOL_CONFIRMATION never enter the context
                }
            }
        }

        return try {
            engine.chat(messages = inferenceMessages, systemPrompt = systemPrompt, tools = localTools)
        } catch (e: RuntimeException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // litert-lm's strict ANTLR function-call parser sometimes rejects malformed
            // tool-call output from small Gemma models, throwing INVALID_ARGUMENT from JNI.
            // Retry once without tools so the user gets *some* answer rather than a hard
            // error in the UI. With an empty tool list, LiteRTInferenceEngine sets
            // automaticToolCalling = false, so the parser is bypassed entirely on the retry.
            println("LiteRT: tool-call parser failed (${e.message?.take(200)}). Falling back to plain chat.")
            engine.chat(messages = inferenceMessages, systemPrompt = systemPrompt, tools = emptyList())
        }
    }

    /**
     * Cached OpenAPI/OpenAI-style JSON descriptions for local tools, keyed by tool name.
     * Schemas are static for allowlisted tools, so serializing them once per tool avoids
     * re-running the JSON builder on every message.
     */
    private val localToolDescriptionJsonCache = mutableMapOf<String, String>()

    /**
     * Returns the cached OpenAPI/OpenAI-style JSON description for [tool], building it on
     * first request. Shape mirrors `Tool.toRequestTool()` in `Requests.kt` without the
     * OpenAI `{type: "function", function: {…}}` wrapper, so litert-lm's `OpenApiTool`
     * adapter can forward it straight to the model. If a parameter has a `rawSchema`,
     * it's passed through verbatim — that preserves array/enum/nested-object shapes the
     * simple `{type, description}` form would lose.
     */
    private fun localToolDescriptionJson(tool: Tool): String = localToolDescriptionJsonCache.getOrPut(tool.schema.name) {
        buildJsonObject {
            put("name", tool.schema.name)
            put("description", tool.schema.description)
            putJsonObject("parameters") {
                put("type", "object")
                putJsonObject("properties") {
                    for ((paramName, param) in tool.schema.parameters) {
                        val raw = param.rawSchema
                        if (raw != null) {
                            put(paramName, raw)
                        } else {
                            putJsonObject(paramName) {
                                put("type", param.type)
                                put("description", param.description)
                            }
                        }
                    }
                }
                putJsonArray("required") {
                    tool.schema.parameters.filter { it.value.required }.keys.forEach { add(it) }
                }
            }
        }.toString()
    }

    /**
     * Runs a single tool invocation requested by the on-device engine, mirroring the UI
     * flow used by [executeToolCallsInParallel]: write the assistant tool-call row, show a
     * TOOL_EXECUTING indicator (with a 2 s minimum so it's visible), execute the tool, then
     * replace the indicator with a TOOL result row. Returns the raw result string for the
     * engine to feed back to the model.
     */
    private suspend fun runLocalToolWithUiFeedback(
        name: String,
        arguments: String,
        history: MutableStateFlow<List<History>>,
    ): String {
        val callId = "local-${Uuid.random()}"
        val executingId = Uuid.random().toString()
        val displayName = toolExecutor.getToolDisplayName(name)
        val nowMs = Clock.System.now().toEpochMilliseconds()
        // Append the assistant tool-call row and the executing indicator in a single
        // StateFlow update so the UI doesn't flash twice before the tool even starts.
        history.update {
            it.toMutableList().apply {
                add(
                    History(
                        role = History.Role.ASSISTANT,
                        content = "",
                        toolCalls = persistentListOf(
                            ToolCallInfo(id = callId, name = name, arguments = arguments),
                        ),
                        sentAt = nowMs,
                    ),
                )
                add(
                    History(
                        id = executingId,
                        role = History.Role.TOOL_EXECUTING,
                        content = name,
                        toolName = displayName,
                        toolCallId = callId,
                        sentAt = nowMs,
                    ),
                )
            }
        }
        val startTime = Clock.System.now().toEpochMilliseconds()
        // Background runs must not leak shell commands into whatever chat is open.
        val conversationIdForTool = activeConversationId()
        try {
            val argsMap = parseArgsToMap(arguments)
            val scope = toolPermissionManager.getScope(name, argsMap)
            if (toolPermissionManager.shouldAskForPermission(name, argsMap)) {
                // A confirmation deferred is answered only by the visible chat's UI (pendingToolExecutions
                // is drained by confirmToolExecution/denyToolExecution, shown from chatHistory). A detached
                // run (heartbeat, scheduled task, silent ask) would sit here forever and wedge the single
                // scheduler loop — refuse fast instead of awaiting a user who is never asked.
                val headless = history !== chatHistory
                if (headless) {
                    val result = toolErrorJson("Tool requires user approval, which is unavailable in background runs")
                    val refusalElapsed = Clock.System.now().toEpochMilliseconds() - startTime
                    if (refusalElapsed < MIN_TOOL_DISPLAY_MS) {
                        delay(MIN_TOOL_DISPLAY_MS.milliseconds - refusalElapsed.milliseconds)
                    }
                    history.update { h ->
                        buildList(h.size) {
                            for (entry in h) {
                                if (entry.id != executingId) add(entry)
                            }
                            add(
                                History(
                                    role = History.Role.TOOL,
                                    content = result,
                                    toolCallId = callId,
                                    toolName = name,
                                    sentAt = Clock.System.now().toEpochMilliseconds(),
                                ),
                            )
                        }
                    }
                    return result
                }
                val deferred = CompletableDeferred<ToolConfirmationResult>()
                pendingToolExecutions[callId] = PendingToolExecution(
                    deferred = deferred,
                    toolName = name,
                    arguments = arguments,
                    callId = callId,
                    scope = scope,
                )
                history.update { h ->
                    h.toMutableList().apply {
                        add(
                            History(
                                id = "confirm-$callId",
                                role = History.Role.TOOL_CONFIRMATION,
                                content = arguments,
                                toolName = name,
                                toolCallId = callId,
                                pendingToolConfirmation = true,
                                toolConfirmationId = callId,
                            ),
                        )
                    }
                }
                val confirmationResult = deferred.await()
                history.update { h ->
                    h.filter { it.role != History.Role.TOOL_CONFIRMATION }
                }
                if (!confirmationResult.approved) {
                    toolPermissionManager.consumeAllowOnce(name, scope)
                    val result = toolErrorJson("User denied tool execution")
                    val elapsed = Clock.System.now().toEpochMilliseconds() - startTime
                    if (elapsed < MIN_TOOL_DISPLAY_MS) {
                        delay(MIN_TOOL_DISPLAY_MS.milliseconds - elapsed.milliseconds)
                    }
                    history.update { h ->
                        buildList(h.size) {
                            for (entry in h) {
                                if (entry.id != executingId) add(entry)
                            }
                            add(
                                History(
                                    role = History.Role.TOOL,
                                    content = result,
                                    toolCallId = callId,
                                    toolName = name,
                                    sentAt = Clock.System.now().toEpochMilliseconds(),
                                ),
                            )
                        }
                    }
                    return result
                }
                if (confirmationResult.allowOnce) {
                    toolPermissionManager.consumeAllowOnce(name, scope)
                }
            } else {
                val perm = appSettings.getToolPermission(name, scope)
                if (perm?.policy == ToolPermissionPolicy.ALLOW_ONCE) {
                    toolPermissionManager.consumeAllowOnce(name, scope)
                } else if (perm?.policy == ToolPermissionPolicy.ALLOW_SESSION) {
                    toolPermissionManager.recordAllowSession(name, scope)
                }
            }
            val result = try {
                toolExecutor.executeTool(name, arguments, conversationIdForTool)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                toolErrorJson(e.message ?: "Tool execution failed")
            }
            val elapsed = Clock.System.now().toEpochMilliseconds() - startTime
            if (elapsed < MIN_TOOL_DISPLAY_MS) {
                delay(MIN_TOOL_DISPLAY_MS.milliseconds - elapsed.milliseconds)
            }
            history.update { h ->
                buildList(h.size) {
                    for (entry in h) {
                        if (entry.id != executingId) add(entry)
                    }
                    add(
                        History(
                            role = History.Role.TOOL,
                            content = result,
                            toolCallId = callId,
                            toolName = name,
                            sentAt = Clock.System.now().toEpochMilliseconds(),
                        ),
                    )
                }
            }
            return result
        } finally {
            // On cancellation the fused updates never ran — drop the stranded
            // indicator and any confirmation row that will now never be answered,
            // and make sure the pending-confirmation registry doesn't leak an entry
            // whose deferred nobody awaits.
            val confirmationId = "confirm-$callId"
            history.update { h ->
                if (h.any { it.id == executingId || it.id == confirmationId }) {
                    h.filter { it.id != executingId && it.id != confirmationId }
                } else {
                    h
                }
            }
            if (pendingToolExecutions.containsKey(callId)) {
                pendingToolExecutions.remove(callId)
            }
        }
    }

    private suspend fun askWithService(
        service: Service,
        messages: List<History>,
        systemPrompt: String?,
        instanceId: String,
        history: MutableStateFlow<List<History>> = chatHistory,
        credentialsOverride: ServiceCredentials? = null,
        /**
         * Model id to run instead of the instance's stored selection. Used by "Auto" to walk
         * the Model List; null keeps the stored selection.
         */
        modelIdOverride: String? = null,
        stream: StreamedAssistantRow? = null,
    ): AssistantTurn {
        if (service.isOnDevice) {
            // No retry: local-inference failures are deterministic, and this path mutates
            // chat history through tool execution, so a replay could re-run tools.
            // Re-fetch the system prompt with the CHAT_LOCAL variant — the caller
            // (`ask()`/`askWithTools()`) pre-fetched a CHAT_REMOTE prompt, but on-device
            // needs the trimmed variant.
            val localPrompt = getActiveSystemPrompt(SystemPromptVariant.CHAT_LOCAL)
            return AssistantTurn(askWithLocalEngine(messages, localPrompt, instanceId, history))
        }

        val baseCreds = credentialsOverride ?: instanceCredentials(instanceId, service)
        val creds = if (modelIdOverride.isNullOrBlank() || modelIdOverride == baseCreds.modelId) {
            baseCreds
        } else {
            baseCreds.copy(modelId = modelIdOverride)
        }
        val tools = if (supportsTools(creds.modelId)) getAvailableTools() else emptyList()

        if (tools.isEmpty()) {
            return plainChat(service, creds, messages, systemPrompt, strictEmptyResponse = true, stream = stream)
        }

        return when (service) {
            // Gemini and Anthropic still use their buffered response shape; only the
            // OpenAI-compatible family streams today (see openAICompatibleChatStream).
            Service.Gemini -> handleGeminiChatWithTools(creds, messages, tools, systemPrompt, history)

            Service.Anthropic -> handleAnthropicChatWithTools(creds, messages, tools, systemPrompt, history)

            else -> handleOpenAICompatibleChatWithTools(service, creds, messages, tools, systemPrompt, history, stream)
        }
    }

    /**
     * The conversation a request belongs to: an explicit coroutine-context id (set by
     * askWithTools for heartbeat / scheduled runs) wins over the globally active chat id, so
     * background runs aren't attributed to whatever chat the user is viewing. Null before any
     * conversation exists. Used as the upstream session id for providers that require one.
     */
    private suspend fun activeConversationId(): String? = currentConversationIdOrNull() ?: _currentConversationId.value

    /**
     * One assistant turn with no tools declared, dispatched to whichever API [service] speaks.
     * The three providers differ only in message shape and text extraction, so every caller
     * needing a plain completion — the no-tools path above, the silent asks, and the
     * Gemini/Anthropic tool-loop bailouts — funnels through here.
     *
     * [retry] wraps the call in [retryApiCall]; silent callers skip it because they run on a
     * caller-supplied deadline. [strictEmptyResponse] turns a missing OpenAI-compatible message
     * or content into [OpenAICompatibleEmptyResponseException] — the visible chat path wants that
     * error surfaced, silent callers prefer empty text.
     */
    private suspend fun plainChat(
        service: Service,
        rawCredentials: ServiceCredentials,
        messages: List<History>,
        systemPrompt: String?,
        requestTimeoutMs: Long? = null,
        retry: Boolean = true,
        strictEmptyResponse: Boolean = false,
        stream: StreamedAssistantRow? = null,
    ): AssistantTurn {
        suspend fun <T> call(block: suspend () -> T): T = if (retry) retryApiCall(block) else block()
        val credentials = if (service == Service.DoraiCloudAuto) {
            val token = com.dorai.ai.cloud.DoraiFirebaseAuth().getSession(forceRefresh = false).getOrNull()?.accessToken.orEmpty()
            rawCredentials.copy(apiKey = token)
        } else {
            rawCredentials
        }

        return when (service) {
            Service.Gemini -> {
                val response = call {
                    requests.geminiChat(
                        credentials = credentials,
                        messages = messages.map { it.toGeminiMessageDto() },
                        systemInstruction = systemPrompt,
                        requestTimeoutMs = requestTimeoutMs,
                    ).getOrThrow()
                }
                val text = response.extractText()
                if (text.isEmpty() && strictEmptyResponse) throw OpenAICompatibleEmptyResponseException()
                AssistantTurn(text)
            }

            Service.Anthropic -> {
                val response = call {
                    requests.anthropicChat(
                        credentials = credentials,
                        messages = buildAnthropicMessages(messages),
                        systemInstruction = systemPrompt,
                        requestTimeoutMs = requestTimeoutMs,
                    ).getOrThrow()
                }
                val text = response.extractText()
                if (text.isEmpty() && strictEmptyResponse) throw OpenAICompatibleEmptyResponseException()
                AssistantTurn(text)
            }

            else -> {
                // No tools on this request — strip any historic tool_calls so Groq's strict
                // validator doesn't see calls to tools we no longer declare.
                val openAIMessages = buildOpenAIMessages(service, messages, systemPrompt, credentials.modelId, declaredToolNames = emptySet())
                if (requiresResponsesApi(service, credentials.modelId, credentials.baseUrl)) {
                    val response = call {
                        requests.openAIResponses(service, credentials, toResponsesInput(openAIMessages), requestTimeoutMs = requestTimeoutMs).getOrThrow()
                    }
                    response.throwIfFailed(service)
                    val content = response.outputText
                    if (content == null && strictEmptyResponse) throw OpenAICompatibleEmptyResponseException()
                    return AssistantTurn(content.orEmpty(), response.reasoningSummary)
                }
                val sessionId = activeConversationId()
                val message = if (stream != null) {
                    // Deltas land in the visible row as they arrive; this only assembles the
                    // authoritative final message (and the reasoning trace) for persistence.
                    requests.openAICompatibleChatStream(
                        service = service,
                        credentials = credentials,
                        messages = openAIMessages,
                        sessionId = sessionId,
                        requestTimeoutMs = requestTimeoutMs,
                    ) { delta -> stream.append(delta) }
                        .getOrThrow()
                        .asMessage()
                } else {
                    call {
                        requests.openAICompatibleChat(service, credentials, openAIMessages, sessionId = sessionId, requestTimeoutMs = requestTimeoutMs).getOrThrow()
                    }.choices.firstOrNull()?.message
                }
                stream?.flush()
                val content = message?.effectiveContent
                if (content == null && strictEmptyResponse) throw OpenAICompatibleEmptyResponseException()
                AssistantTurn(content.orEmpty(), message?.reasoningTraceFor(content))
            }
        }
    }

    private fun hasValidInstanceApiKey(instanceId: String, service: Service): Boolean {
        if (service == Service.Free) return true
        if (service.isOnDevice) return true
        if (!service.requiresApiKey && !service.supportsOptionalApiKey) return true
        if (service.requiresApiKey) return appSettings.getInstanceApiKey(instanceId).isNotBlank()
        return true // Optional API key services are always valid
    }

    private data class FallbackEntry(val instanceId: String, val service: Service)

    private fun getOrderedFallbackEntries(): List<FallbackEntry> {
        val instances = getConfiguredServiceInstances()
        fun toEntry(instance: ServiceInstance): FallbackEntry? {
            // Corrupt/unknown ids are skipped rather than silently routed to Free.
            val service = Service.fromIdOrNull(instance.serviceId) ?: return null
            return FallbackEntry(instanceId = instance.instanceId, service = service)
        }
        val entries = instances.mapNotNull { toEntry(it) }
            .filter { it.service != Service.Free }
            .filter { !it.service.isOnDevice || localInferenceEngine != null }
            .filter { hasValidInstanceApiKey(it.instanceId, it.service) }
            // A custom-endpoint instance without a base URL would otherwise be routed to
            // the localhost default the user never configured (the settings screen and
            // chat both already refuse to fetch/route it).
            .filter { it.service !is Service.OpenAICompatible || getInstanceBaseUrlRaw(it.instanceId).isNotBlank() }
        val freeEntry = FallbackEntry(instanceId = "free", service = Service.Free)
        // The keyless Free provider is appended as an *automatic last-resort fallback*
        // only when the user kept the free-fallback control enabled (default: on). With
        // it disabled a failed primary turn must fail visibly instead of silently
        // shipping the prompt to a third-party keyless endpoint. Selecting Free as the
        // primary (isFreeServicePrimary) is an explicit user choice and stays unaffected.
        val freeFallbackAllowed = appSettings.isFreeFallbackEnabled()
        val freeAsPrimary = appSettings.isFreeServicePrimary()

        val localEntry = instances
            .mapNotNull { toEntry(it) }
            .firstOrNull { it.service.isOnDevice }
            ?: if (localInferenceEngine != null) FallbackEntry(instanceId = "local-default", service = Service.LiteRT) else null

        val localModelId = localEntry?.let { appSettings.getInstanceModelId(it.instanceId) }?.takeIf { it.isNotBlank() } ?: "gemma-4-e2b-it"
        val downloaded = localInferenceEngine?.getDownloadedModels().orEmpty()
        val hasLocalModel = downloaded.any { it.id == localModelId } || downloaded.isNotEmpty()
        val localEligible = localInferenceEngine != null && hasLocalModel

        val mode = getRoutingMode()
        when (mode) {
            RoutingMode.LOCAL_ONLY -> {
                _lastRouteDecision.value = RouteDecision(
                    mode = RoutingMode.LOCAL_ONLY,
                    runtimeId = localRuntimeRegistry?.runtimeFor(localModelId)?.id ?: LocalRuntimeId.LITERT_LM,
                    modelId = localModelId,
                    service = null,
                    localEligible = localEligible,
                    reason = if (localEligible) "Local Only: strictly on-device" else "Local Only: no local model ready",
                    usesCloud = false,
                )
                // Strict isolation: ZERO cloud entries returned. If no local engine, fails closed.
                return if (localEligible && localEntry != null) listOf(localEntry) else emptyList()
            }

            RoutingMode.LOCAL_FIRST -> {
                if (localEligible && localEntry != null) {
                    _lastRouteDecision.value = RouteDecision(
                        mode = RoutingMode.LOCAL_FIRST,
                        runtimeId = localRuntimeRegistry?.runtimeFor(localModelId)?.id ?: LocalRuntimeId.LITERT_LM,
                        modelId = localModelId,
                        service = null,
                        localEligible = true,
                        reason = "Local First: on-device model prioritized",
                        usesCloud = false,
                    )
                    val cloudEntries = entries.filter { !it.service.isOnDevice }
                    val fallbacks = if (freeAsPrimary) {
                        listOf(freeEntry) + cloudEntries
                    } else if (freeFallbackAllowed) {
                        cloudEntries + freeEntry
                    } else {
                        cloudEntries
                    }
                    return listOf(localEntry) + fallbacks
                } else {
                    val cloudEntries = entries.filter { !it.service.isOnDevice }
                    val orderedCloud = when {
                        // Free first is an explicit primary choice; with no configured
                        // cloud services Free is the de-facto primary either way (the
                        // picker shows it as the only option), so the fallback toggle
                        // does not apply to that case.
                        freeAsPrimary || cloudEntries.isEmpty() -> listOf(freeEntry) + cloudEntries

                        freeFallbackAllowed -> cloudEntries + freeEntry

                        else -> cloudEntries
                    }
                    _lastRouteDecision.value = RouteDecision(
                        mode = RoutingMode.LOCAL_FIRST,
                        runtimeId = null,
                        modelId = null,
                        service = orderedCloud.firstOrNull()?.service,
                        localEligible = false,
                        reason = "Local First: local unavailable; routed to cloud",
                        usesCloud = true,
                    )
                    return orderedCloud
                }
            }

            RoutingMode.CLOUD_FIRST -> {
                val cloudEntries = entries.filter { !it.service.isOnDevice }
                val orderedCloud = when {
                    // Free first is an explicit primary choice; with no configured
                    // cloud services Free is the de-facto primary either way.
                    freeAsPrimary || cloudEntries.isEmpty() -> listOf(freeEntry) + cloudEntries

                    freeFallbackAllowed -> cloudEntries + freeEntry

                    else -> cloudEntries
                }
                _lastRouteDecision.value = RouteDecision(
                    mode = RoutingMode.CLOUD_FIRST,
                    runtimeId = null,
                    modelId = null,
                    service = orderedCloud.firstOrNull()?.service,
                    localEligible = false,
                    reason = "Cloud First: cloud primary",
                    usesCloud = true,
                )
                return orderedCloud
            }

            RoutingMode.AUTOMATIC_HYBRID -> {
                val eligibility = LocalEligibility(
                    availability = if (localEligible) RuntimeAvailability.AVAILABLE else RuntimeAvailability.NEEDS_DOWNLOAD,
                    contextTokens = 1000,
                    maxContextTokens = 32768,
                    hasAttachments = false,
                    supportsVision = false,
                    hasActiveSkill = pendingActiveSkillId != null,
                    usesMcp = false,
                    usesEmailOrScheduling = false,
                    requiredTools = emptyList(),
                    modelSupportsTools = true,
                    isAgenticFlow = false,
                    thermalThrottled = false,
                    isForeground = true,
                    quotaExceeded = false,
                )
                val decision = routingPolicy.decide(
                    mode = RoutingMode.AUTOMATIC_HYBRID,
                    localRuntime = localRuntimeRegistry?.runtimeFor(localModelId),
                    localModel = localInferenceEngine?.getAvailableModels()?.firstOrNull { it.id == localModelId },
                    eligibility = eligibility,
                    configured = entries.map { it.service },
                )
                _lastRouteDecision.value = decision
                val cloudEntries = entries.filter { !it.service.isOnDevice }
                val fallbacks = if (freeAsPrimary) {
                    listOf(freeEntry) + cloudEntries
                } else if (freeFallbackAllowed) {
                    cloudEntries + freeEntry
                } else {
                    cloudEntries
                }
                return if (decision.localEligible && localEntry != null) {
                    listOf(localEntry) + fallbacks
                } else {
                    fallbacks
                }
            }

            RoutingMode.MANUAL -> {
                val ordered = when {
                    // Free first is an explicit primary choice; with no configured
                    // services Free is the de-facto primary either way (the picker
                    // shows it as the only option).
                    freeAsPrimary || entries.isEmpty() -> listOf(freeEntry) + entries

                    freeFallbackAllowed -> entries + freeEntry

                    else -> entries
                }
                val manualOrdered = ordered.filterIndexed { index, entry -> index == 0 || !entry.service.isOnDevice }
                val primaryService = manualOrdered.firstOrNull()?.service
                _lastRouteDecision.value = RouteDecision(
                    mode = RoutingMode.MANUAL,
                    runtimeId = if (primaryService?.isOnDevice == true) (localRuntimeRegistry?.runtimeFor(localModelId)?.id ?: LocalRuntimeId.LITERT_LM) else null,
                    modelId = if (primaryService?.isOnDevice == true) localModelId else null,
                    service = primaryService,
                    localEligible = primaryService?.isOnDevice == true,
                    reason = "Manual: configured service order",
                    usesCloud = primaryService?.isOnDevice != true,
                )
                return manualOrdered
            }
        }
    }

    override suspend fun ask(
        question: String?,
        files: List<PlatformFile>,
        uiSubmission: UiSubmission?,
        activeSkillId: String?,
        hiddenFromUi: Boolean,
        documentIds: List<String>,
    ) {
        // The active skill (if any) is consumed for this single turn only — stored in a
        // field rather than a parameter on getActiveSystemPrompt so the existing internal
        // callers (heartbeat, askWithTools, etc.) don't all need a new parameter. The
        // skill's files already live in the sandbox at ~/skills/<id>/, so nothing is
        // materialized here.
        val resolvedSkillId = activeSkillId?.takeIf { skillManager.getSkill(it) != null }
        pendingActiveSkillId = resolvedSkillId
        // Selected document ids are validated once and consumed for this single turn only.
        pendingActiveDocumentIds = if (documentIds.isEmpty() || documentStore == null) {
            emptyList()
        } else {
            documentIds.filter { id -> documentStore.getDocument(id) != null }
        }
        try {
            askInternal(question, files, uiSubmission, hiddenFromUi)
        } finally {
            pendingActiveDocumentIds = emptyList()
            pendingActiveSkillId = null
            // The create-skill flow writes a new /root/skills/<id>/SKILL.md via
            // execute_shell_command; rescan so it shows up in the slash menu and Settings
            // without a restart. Cheap (one listDirectory) and only runs on those turns.
            if (resolvedSkillId == createSkillId) {
                skillManager.load()
            }
        }
    }

    private var pendingActiveSkillId: String? = null

    /** Built-in skill id; matches the bundled SKILL.md under composeResources. */
    private val createSkillId = "create-skill"

    private suspend fun askInternal(question: String?, files: List<PlatformFile>, uiSubmission: UiSubmission?, hiddenFromUi: Boolean = false) {
        // Allocate a conversation id immediately for fresh chats. Without this,
        // the very first tool call lands here with _currentConversationId.value
        // still null, so per-conversation routing (e.g. the sandbox shell)
        // falls through to a shared default — which both makes the new chat
        // invisible in the Terminal session picker and lets unrelated callers
        // collide on the same shell mutex. Persistence is deferred to the
        // existing saveCurrentConversation() flow that runs after the response.
        if (_currentConversationId.value == null) {
            setCurrentConversationId(Uuid.random().toString())
        }
        // Process every attached file: classify, compress/encode, and build an Attachment.
        // readBytes() is suspend, so this happens before the StateFlow.update block.
        val attachments = files.map { file ->
            val fileMimeType = file.mimeType()?.toString()
            val fileName = file.name

            val category = classifyFile(fileMimeType, fileName)
            if (category == FileCategory.UNSUPPORTED) throw UnsupportedFileTypeException()

            // Reject oversized files by stat size before readBytes(), which would otherwise
            // allocate a ByteArray large enough to OOM the process on multi-GB inputs.
            val rawSizeLimit = when (category) {
                FileCategory.TEXT -> MAX_TEXT_FILE_BYTES.toLong()
                FileCategory.PDF -> MAX_PDF_BYTES.toLong()
                FileCategory.IMAGE -> MAX_RAW_IMAGE_BYTES.toLong()
                FileCategory.UNSUPPORTED -> 0L
            }
            if (file.size() > rawSizeLimit) throw FileTooLargeException()

            val rawBytes = file.readBytes()

            when (category) {
                FileCategory.IMAGE -> {
                    val compressed = compressImageBytes(rawBytes, fileMimeType ?: "image/jpeg")
                    // compressImageBytes can fall back to the original bytes on failure or on
                    // platforms without compression — guard against Base64 OOM for oversized input.
                    if (compressed.size > MAX_IMAGE_BYTES) throw FileTooLargeException()
                    Attachment(
                        data = Base64.encode(compressed),
                        mimeType = "image/jpeg",
                        fileName = null,
                    )
                }

                FileCategory.TEXT -> Attachment(
                    data = Base64.encode(rawBytes),
                    mimeType = fileMimeType ?: "text/plain",
                    fileName = fileName,
                )

                FileCategory.PDF -> Attachment(
                    data = Base64.encode(rawBytes),
                    mimeType = "application/pdf",
                    fileName = fileName,
                )

                FileCategory.UNSUPPORTED -> throw UnsupportedFileTypeException()
            }
        }.toImmutableList()

        if (question != null) {
            chatHistory.update {
                it.toMutableList().apply {
                    add(
                        History(
                            role = History.Role.USER,
                            content = question,
                            attachments = attachments,
                            uiSubmission = uiSubmission,
                            sentAt = Clock.System.now().toEpochMilliseconds(),
                            hiddenFromUi = hiddenFromUi,
                        ),
                    )
                }
            }
        }

        compactHistoryIfNeeded()

        val messages = chatHistory.value
        val systemPrompt = getActiveSystemPrompt(query = question)

        val entries = getOrderedFallbackEntries()
        // Renders the answer into a single in-place row while the provider is still generating.
        // Only the visible turn gets one; silent asks and tool-only runs pass null.
        val stream = StreamedAssistantRow(chatHistory)
        // Which service/model finally produced the answer, so the chat row can attribute it.
        var answeredBy: AnsweredBy? = null
        val turn = try {
            var successfulTurn: AssistantTurn? = null
            for ((index, entry) in entries.withIndex()) {
                val historyBeforeAttempt = chatHistory.value
                // "Auto" expands one entry into every model in its Model List; a normal
                // selection is a single-model list, so the request path is unchanged.
                val attemptModels = instanceModelCandidates(entry.instanceId, entry.service)
                var entryAnswered = false
                for ((modelIndex, modelId) in attemptModels.withIndex()) {
                    try {
                        successfulTurn = if (entry.service == Service.Free) {
                            askWithKeylessFreeTierFallback(
                                messages = messages,
                                systemPrompt = systemPrompt,
                                historyBeforeAttempt = historyBeforeAttempt,
                                stream = stream,
                            )
                        } else {
                            validateContextWindow(
                                service = entry.service,
                                instanceId = entry.instanceId,
                                modelId = modelId,
                                messages = messages,
                                systemPrompt = systemPrompt,
                            )
                            askWithService(
                                service = entry.service,
                                messages = messages,
                                systemPrompt = systemPrompt,
                                instanceId = entry.instanceId,
                                modelIdOverride = modelId,
                                stream = stream,
                            )
                        }
                        val isFallback = index > 0 || modelIndex > 0
                        answeredBy = successfulTurn.answeredByModel?.let { answeredModel ->
                            AnsweredBy(
                                serviceName = successfulTurn.answeredByService ?: entry.service.displayName,
                                modelName = answeredModel,
                                isFallback = successfulTurn.isFallbackAnswer || isFallback,
                            )
                        } ?: answeredByFor(entry, modelId, isFallback)
                        entryAnswered = true
                        break
                    } catch (failure: Exception) {
                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                        val nextEntry = entries.getOrNull(index + 1)
                        val nextModelId = attemptModels.getOrNull(modelIndex + 1)
                        // On-device failures fall through to the next chain entry exactly like any
                        // other provider's failures: LOCAL_FIRST/hybrid routing must not become a
                        // dead end. canContinueAfterFailure still vetoes a fallback when the failed
                        // attempt already ran tools (don't re-run them on another provider).
                        if (
                            (nextEntry == null && nextModelId == null) ||
                            !KeylessFreeTierFallback.canContinueAfterFailure(historyBeforeAttempt, chatHistory.value)
                        ) {
                            throw failure
                        }
                        // Another provider/model will answer from scratch: drop the partial text this
                        // one already streamed so the transcript does not show two half-answers.
                        stream.discard()
                        // The next attempt is the next model of this provider when "Auto" is
                        // walking the Model List, otherwise the next provider in the chain.
                        val nextServiceName = when {
                            nextModelId != null ->
                                if (entry.service == Service.Free) KeylessFreeTierFallback.DISPLAY_NAME else entry.service.displayName

                            nextEntry != null ->
                                if (nextEntry.service == Service.Free) KeylessFreeTierFallback.DISPLAY_NAME else nextEntry.service.displayName

                            else -> null
                        }
                        _fallbackStatus.value = FallbackStatus(
                            serviceName = if (entry.service == Service.Free) KeylessFreeTierFallback.DISPLAY_NAME else entry.service.displayName,
                            errorReason = if (entry.service == Service.Free) {
                                UiError.Resource(Res.string.error_service_unavailable)
                            } else {
                                failure.toUiError()
                            },
                            nextServiceName = nextServiceName,
                        )
                    }
                }
                if (entryAnswered) break
            }
            successfulTurn ?: throw AllServicesFailedException()
        } catch (failure: Throwable) {
            // A terminal failure or cancellation has no next provider to replace this partial
            // answer. Remove any streamed row so an incomplete response is never left in history.
            stream.discard()
            // Persist the user turn even though the reply failed — otherwise an app restart
            // loses the message the user already sent (and saw the error for). Best-effort:
            // a persistence failure must not mask the original provider error.
            runCatching { saveCurrentConversation() }
            throw failure
        } finally {
            _fallbackStatus.value = null
        }

        // If the reply streamed, the row is already on screen: finalize it in place (authoritative
        // text, reasoning trace and the id the timeline is keyed on) instead of appending a twin.
        val streamedEntryId = stream.takeEntryId()
        chatHistory.update {
            it.toMutableList().apply {
                val streamedIndex = streamedEntryId?.let { id -> indexOfFirst { entry -> entry.id == id } } ?: -1
                // The answer is attributed to the model that produced it, so a fallback (or an
                // "Auto" walk) names the model the user actually got instead of the selection.
                val answeredModelName = answeredBy?.modelName?.takeIf { it.isNotBlank() }
                val answeredFallbackName = answeredBy?.serviceName?.takeIf { answeredBy.isFallback && it.isNotBlank() }
                if (streamedIndex >= 0) {
                    this[streamedIndex] = this[streamedIndex].copy(
                        content = turn.content,
                        reasoningContent = turn.reasoningContent,
                        modelName = answeredModelName,
                        fallbackServiceName = answeredFallbackName,
                    )
                } else {
                    add(
                        History(
                            role = History.Role.ASSISTANT,
                            content = turn.content,
                            reasoningContent = turn.reasoningContent,
                            sentAt = Clock.System.now().toEpochMilliseconds(),
                            modelName = answeredModelName,
                            fallbackServiceName = answeredFallbackName,
                        ),
                    )
                }
            }
        }
        // Persisting the answer must not turn a fully-streamed, on-screen answer into a
        // user-visible request failure — the local SQLite write can be blocked by the OS
        // or the row budget for unrelated reasons. Swallow with a diagnostic print; the
        // answer is still visible for this session.
        runCatching { saveCurrentConversation() }
            .onFailure { println("RemoteDataRepository: saving the conversation after a successful reply failed (${it.message?.take(160)})") }
    }

    private suspend fun askWithKeylessFreeTierFallback(
        messages: List<History>,
        systemPrompt: String?,
        historyBeforeAttempt: List<History>,
        stream: StreamedAssistantRow? = null,
    ): AssistantTurn {
        // Which keyless target answered: the walk itself decides, so it is captured here
        // instead of guessed by the caller.
        var answeredTarget: KeylessFallbackTarget? = null
        val turn = KeylessFreeTierFallback.execute(
            canContinueAfterFailure = {
                KeylessFreeTierFallback.canContinueAfterFailure(historyBeforeAttempt, chatHistory.value)
            },
            onFailure = { _, failure, nextTarget ->
                if (nextTarget != null) {
                    // The next free target answers from scratch — drop this one's partial text.
                    stream?.discard()
                    _fallbackStatus.value = FallbackStatus(
                        serviceName = KeylessFreeTierFallback.DISPLAY_NAME,
                        errorReason = failure.toUiError(),
                        nextServiceName = KeylessFreeTierFallback.DISPLAY_NAME,
                    )
                }
            },
        ) { target ->
            answeredTarget = target
            validateContextWindow(
                service = target.service,
                instanceId = "keyless-auto",
                modelId = target.modelId,
                messages = messages,
                systemPrompt = systemPrompt,
            )
            askWithService(
                service = target.service,
                messages = messages,
                systemPrompt = systemPrompt,
                instanceId = "keyless-auto",
                credentialsOverride = KeylessFreeTierFallback.credentialsFor(target),
                stream = stream,
            )
        }
        return turn.copy(
            answeredByService = KeylessFreeTierFallback.DISPLAY_NAME,
            answeredByModel = answeredTarget?.modelId ?: KeylessFreeTierFallback.DISPLAY_NAME,
            isFallbackAnswer = answeredTarget != null && answeredTarget != KeylessFreeTierFallback.targets.firstOrNull(),
        )
    }

    private fun validateContextWindow(
        service: Service,
        instanceId: String,
        modelId: String? = null,
        messages: List<History>,
        systemPrompt: String?,
    ) {
        if (service.isOnDevice) return
        val effectiveModelId = modelId ?: instanceCredentials(instanceId, service).modelId
        val entryWindowChars = ModelCatalog.estimateContextWindow(effectiveModelId) * ESTIMATED_CHARS_PER_TOKEN
        val historyChars = estimatedHistoryChars(messages) + (systemPrompt?.length ?: 0)
        if (historyChars > entryWindowChars) {
            throw ContextWindowExceededException()
        }
    }

    /**
     * Effective context window for compaction/trim decisions. On-device (LiteRT) models run with
     * much smaller windows than the catalog default — honor the model's stored/catalog value
     * when one exists, instead of assuming the cloud default.
     */
    private fun effectiveContextWindowTokens(service: Service, modelId: String): Int {
        val stored = appSettings.getModelContextTokens(modelId)
        if (stored > 0) return stored
        if (service.isOnDevice) {
            val catalogModel = localInferenceEngine?.getAvailableModels()?.firstOrNull { it.id == modelId }
            val fallback = catalogModel?.defaultContextTokens ?: 0
            if (fallback > 0) return fallback
        }
        return ModelCatalog.estimateContextWindow(modelId)
    }

    private suspend fun handleOpenAICompatibleChatWithTools(
        service: Service,
        rawCredentials: ServiceCredentials,
        @Suppress("UNUSED_PARAMETER") messages: List<History>,
        tools: List<Tool>,
        systemPrompt: String? = null,
        history: MutableStateFlow<List<History>> = chatHistory,
        stream: StreamedAssistantRow? = null,
    ): AssistantTurn {
        val credentials = if (service == Service.DoraiCloudAuto) {
            val token = com.dorai.ai.cloud.DoraiFirebaseAuth().getSession(forceRefresh = false).getOrNull()?.accessToken.orEmpty()
            rawCredentials.copy(apiKey = token)
        } else {
            rawCredentials
        }
        val contextWindowTokens = effectiveContextWindowTokens(service, credentials.modelId)
        val declaredToolNames = tools.map { it.schema.name }.toSet()
        // GPT-5.6 and friends reject function tools on chat completions; the same messages are
        // translated to Responses API items instead. Everything before the wire call — prompt
        // assembly, tool-call pairing, context trimming — is shared.
        val useResponsesApi = service != Service.DoraiCloudAuto && requiresResponsesApi(service, credentials.modelId, credentials.baseUrl)
        val strategy = object : ToolLoopStrategy {
            override suspend fun chat(history: List<History>, systemPrompt: String?): LoopChatResult {
                val msgs = trimMessagesForContext(buildOpenAIMessages(service, history, systemPrompt, credentials.modelId, declaredToolNames), contextWindowTokens)
                if (useResponsesApi) {
                    val response = retryApiCall {
                        requests.openAIResponses(service, credentials, toResponsesInput(msgs), tools).getOrThrow()
                    }
                    response.throwIfFailed(service)
                    val text = response.outputText
                    val calls = response.functionCalls.map { fc ->
                        ToolCallInfo(
                            id = fc.callId ?: Uuid.random().toString(),
                            name = fc.name.orEmpty(),
                            arguments = fc.arguments ?: "{}",
                        )
                    }
                    if (text == null && calls.isEmpty()) throw OpenAICompatibleEmptyResponseException()
                    return LoopChatResult(
                        textContent = text.orEmpty(),
                        reasoningContent = response.reasoningSummary,
                        toolCalls = calls,
                    )
                }
                val sessionId = activeConversationId()
                // One wire call, two possible shapes: streamed deltas (assembled into a message)
                // or the buffered JSON response. Everything below — tool-call mapping, inline
                // <tool_call> extraction, thinking detection — is shared between them.
                val message = if (stream != null) {
                    requests.openAICompatibleChatStream(
                        service = service,
                        credentials = credentials,
                        messages = msgs,
                        tools = tools,
                        sessionId = sessionId,
                    ) { delta -> stream.append(delta) }
                        .getOrThrow()
                        .asMessage()
                } else {
                    retryApiCall {
                        requests.openAICompatibleChat(service, credentials, msgs, tools, sessionId = sessionId).getOrThrow()
                    }.choices.firstOrNull()?.message ?: throw OpenAICompatibleEmptyResponseException()
                }
                stream?.flush()
                var calls = message.toolCalls.orEmpty().map { tc ->
                    ToolCallInfo(id = tc.id, name = tc.function.name, arguments = tc.function.arguments)
                }
                var textContent = message.effectiveContent ?: ""
                if (calls.isEmpty() && textContent.contains("<tool_call>")) {
                    val extracted = extractInlineToolCalls(textContent, tools)
                    if (extracted.calls.isNotEmpty()) {
                        textContent = extracted.cleanedText
                        calls = extracted.calls.map {
                            ToolCallInfo(
                                id = "inline-${Uuid.random()}",
                                name = it.name,
                                arguments = it.arguments,
                            )
                        }
                    }
                }
                return LoopChatResult(
                    textContent = textContent,
                    reasoningContent = message.reasoningTraceFor(textContent),
                    isThinkingContent = message.isContentFromReasoning,
                    toolCalls = calls,
                )
            }

            override suspend fun bailout(history: List<History>, systemPrompt: String?, reason: BailoutReason): String {
                // Bailout sends no tools — strip historic tool_calls to satisfy strict validators.
                val msgs = trimMessagesForContext(buildOpenAIMessages(service, history, systemPrompt, credentials.modelId, declaredToolNames = emptySet()), contextWindowTokens)
                return makeFinalCallWithoutTools(service, credentials, msgs, reason, useResponsesApi)
            }
        }
        return runToolLoop(strategy, systemPrompt, history, stream)
    }

    private suspend fun handleGeminiChatWithTools(
        credentials: ServiceCredentials,
        @Suppress("UNUSED_PARAMETER") messages: List<History>,
        tools: List<Tool>,
        systemPrompt: String? = null,
        history: MutableStateFlow<List<History>> = chatHistory,
    ): AssistantTurn {
        val contextWindowTokens = effectiveContextWindowTokens(Service.Gemini, credentials.modelId)
        val strategy = object : ToolLoopStrategy {
            override suspend fun chat(history: List<History>, systemPrompt: String?): LoopChatResult {
                val geminiMessages = history.map { it.toGeminiMessageDto() }
                val response = retryApiCall {
                    requests.geminiChat(
                        credentials = credentials,
                        messages = geminiMessages,
                        tools = tools,
                        systemInstruction = systemPrompt,
                    ).getOrThrow()
                }
                val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
                val partsWithFunctionCalls = parts.filter { it.functionCall != null }
                val toolCallInfos = partsWithFunctionCalls.map { part ->
                    val fc = part.functionCall!!
                    val argsJson = fc.args?.let { JsonObject(it).toString() } ?: "{}"
                    ToolCallInfo(
                        id = "gemini-${Uuid.random()}",
                        name = fc.name,
                        arguments = argsJson,
                        thoughtSignature = part.thoughtSignature,
                    )
                }
                val textContent = parts.filterNot { it.isThought }.mapNotNull { it.text }.joinToString("\n")
                return LoopChatResult(textContent = textContent, toolCalls = toolCallInfos)
            }

            override suspend fun bailout(history: List<History>, systemPrompt: String?, reason: BailoutReason): String = plainChat(Service.Gemini, credentials, history, "${bailoutPrompt(reason)} $systemPrompt").content

            override val historyContextWindowTokens = contextWindowTokens
        }
        return runToolLoop(strategy, systemPrompt, history)
    }

    private suspend fun handleAnthropicChatWithTools(
        credentials: ServiceCredentials,
        @Suppress("UNUSED_PARAMETER") messages: List<History>,
        tools: List<Tool>,
        systemPrompt: String? = null,
        history: MutableStateFlow<List<History>> = chatHistory,
    ): AssistantTurn {
        val contextWindowTokens = effectiveContextWindowTokens(Service.Anthropic, credentials.modelId)
        val strategy = object : ToolLoopStrategy {
            override suspend fun chat(history: List<History>, systemPrompt: String?): LoopChatResult {
                val msgs = buildAnthropicMessages(history)
                val response = retryApiCall {
                    requests.anthropicChat(
                        credentials = credentials,
                        messages = msgs,
                        tools = tools,
                        systemInstruction = systemPrompt,
                    ).getOrThrow()
                }
                val toolUseBlocks = response.content.filter { it.type == "tool_use" }
                val toolCallInfos = toolUseBlocks.map { block ->
                    val argsJson = block.input?.toString() ?: "{}"
                    ToolCallInfo(
                        id = block.id ?: "anthropic-${Uuid.random()}",
                        name = block.name ?: "unknown",
                        arguments = argsJson,
                    )
                }
                val textContent = response.content.filter { it.type == "text" }.mapNotNull { it.text }.joinToString("\n")
                return LoopChatResult(textContent = textContent, toolCalls = toolCallInfos)
            }

            override suspend fun bailout(history: List<History>, systemPrompt: String?, reason: BailoutReason): String = plainChat(Service.Anthropic, credentials, history, "${bailoutPrompt(reason)} $systemPrompt").content

            override val historyContextWindowTokens = contextWindowTokens
        }
        return runToolLoop(strategy, systemPrompt, history)
    }

    private suspend fun runToolLoop(
        strategy: ToolLoopStrategy,
        systemPrompt: String?,
        history: MutableStateFlow<List<History>>,
        stream: StreamedAssistantRow? = null,
    ): AssistantTurn {
        var iteration = 0
        val recentSignatures = mutableListOf<String>()
        while (true) {
            iteration++
            val visible = history.value.filter { it.role != History.Role.TOOL_EXECUTING }.let { full ->
                // Trim a request copy only — the history flow is the visible, persisted conversation.
                strategy.historyContextWindowTokens
                    ?.let { trimHistoryForContext(full, systemPrompt?.length ?: 0, it).ifEmpty { full } }
                    ?: full
            }
            if (iteration > MAX_TOOL_ITERATIONS) {
                return AssistantTurn(strategy.bailout(visible, systemPrompt, BailoutReason.LIMIT_REACHED))
            }
            val result = strategy.chat(visible, systemPrompt)
            if (result.toolCalls.isEmpty()) {
                // For thinking-only turns, the reasoning text already became the content via
                // `isContentFromReasoning`, so don't surface it again as a reasoning trace.
                val reasoning = result.reasoningContent?.takeIf { !result.isThinkingContent }
                return AssistantTurn(result.textContent, reasoning)
            }

            val signatures = result.toolCalls.map { "${it.name}:${it.arguments.hashCode()}" }
            if (isRepeatingToolCalls(recentSignatures, signatures)) {
                return AssistantTurn(strategy.bailout(visible, systemPrompt, BailoutReason.REPEATING))
            }
            recentSignatures.addAll(signatures)

            // If this round's text already streamed into a row, turn that row into the
            // tool-call turn rather than appending a twin with the same answer text.
            val streamedId = stream?.takeEntryId()
            val now = Clock.System.now().toEpochMilliseconds()
            history.update {
                it.toMutableList().apply {
                    val entry = History(
                        role = History.Role.ASSISTANT,
                        content = result.textContent,
                        isThinking = result.isThinkingContent,
                        toolCalls = result.toolCalls.toImmutableList(),
                        reasoningContent = result.reasoningContent,
                        sentAt = now,
                    )
                    val mergeIndex = streamedId?.let { id -> indexOfFirst { existing -> existing.id == id } } ?: -1
                    if (mergeIndex >= 0) {
                        this[mergeIndex] = entry.copy(
                            id = this[mergeIndex].id,
                            sentAt = this[mergeIndex].sentAt ?: now,
                        )
                    } else {
                        add(entry)
                    }
                }
            }

            val toolResults = executeToolCallsInParallel(
                result.toolCalls.map { Triple(it.id, it.name, it.arguments) },
                history,
            )

            history.update { h ->
                buildList(h.size + toolResults.size) {
                    for (entry in h) {
                        if (entry.role != History.Role.TOOL_EXECUTING) add(entry)
                    }
                    for ((callId, name, content) in toolResults) {
                        add(
                            History(
                                role = History.Role.TOOL,
                                content = content,
                                toolCallId = callId,
                                toolName = name,
                                sentAt = Clock.System.now().toEpochMilliseconds(),
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Detects if the current batch of tool calls is repeating a recent pattern.
     */
    private fun isRepeatingToolCalls(recentSignatures: List<String>, currentSignatures: List<String>): Boolean {
        if (currentSignatures.isEmpty()) return false
        // Count how many consecutive times the same signature set appeared at the tail
        val batchSize = currentSignatures.size
        var consecutiveCount = 0
        var i = recentSignatures.size - batchSize
        while (i >= 0) {
            val slice = recentSignatures.subList(i, i + batchSize)
            if (slice == currentSignatures) {
                consecutiveCount++
                i -= batchSize
            } else {
                break
            }
        }
        // +1 for the current batch that's about to be executed
        return consecutiveCount + 1 >= MAX_REPEATED_TOOL_CALLS
    }

    /**
     * Makes a final OpenAI-compatible API call without tools, asking the model to summarize.
     */
    private suspend fun makeFinalCallWithoutTools(
        service: Service,
        credentials: ServiceCredentials,
        messages: List<com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message>,
        reason: BailoutReason,
        useResponsesApi: Boolean = false,
    ): String {
        val bailoutMessages = messages.toMutableList().apply {
            add(
                com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message(
                    role = "user",
                    content = JsonPrimitive(bailoutPrompt(reason)),
                ),
            )
        }
        if (useResponsesApi) {
            val response = retryApiCall {
                requests.openAIResponses(service, credentials, toResponsesInput(bailoutMessages)).getOrThrow()
            }
            response.throwIfFailed(service)
            return response.outputText.orEmpty()
        }
        val sessionId = activeConversationId()
        val response = retryApiCall {
            requests.openAICompatibleChat(service, credentials, bailoutMessages, sessionId = sessionId).getOrThrow()
        }
        return response.choices.firstOrNull()?.message?.effectiveContent ?: ""
    }

    /**
     * Executes tool calls in parallel, showing TOOL_EXECUTING indicators in [history] — the run's
     * own flow, so background runs (heartbeat, scheduled tasks) don't leak rows into the open chat.
     * Returns a list of (callId, toolName, result).
     */
    private fun parseArgsToMap(args: String): Map<String, Any> = try {
        val jsonElement = Json.parseToJsonElement(args)
        if (jsonElement is JsonObject) {
            jsonElement.entries.associate { (k, v) ->
                k to when (v) {
                    is JsonPrimitive -> {
                        when {
                            v.isString -> v.content
                            v.content == "true" -> true
                            v.content == "false" -> false
                            v.content.toLongOrNull() != null -> v.content.toLong()
                            v.content.toDoubleOrNull() != null -> v.content.toDouble()
                            else -> v.content
                        }
                    }

                    else -> v.toString()
                }
            }
        } else {
            emptyMap()
        }
    } catch (_: Exception) {
        emptyMap()
    }

    private suspend fun executeToolCallsInParallel(
        toolCalls: List<Triple<String, String, String>>,
        history: MutableStateFlow<List<History>>,
    ): List<Triple<String, String, String>> {
        // Add all TOOL_EXECUTING indicators first
        val executingIds = toolCalls.map { Uuid.random().toString() }
        for ((index, toolCall) in toolCalls.withIndex()) {
            val (_, name, _) = toolCall
            val toolDisplayName = toolExecutor.getToolDisplayName(name)
            history.update {
                it.toMutableList().apply {
                    add(
                        History(
                            id = executingIds[index],
                            role = History.Role.TOOL_EXECUTING,
                            content = name,
                            toolName = toolDisplayName,
                            toolCallId = toolCall.first,
                            sentAt = Clock.System.now().toEpochMilliseconds(),
                        ),
                    )
                }
            }
        }

        // Execute all tools concurrently, ensuring indicators show for at least 2 seconds.
        // Snapshot the conversation id once so all parallel tool calls in this batch
        // see a stable value even if the user switches conversations mid-flight.
        val conversationIdSnapshot = activeConversationId()
        val startTime = Clock.System.now().toEpochMilliseconds()
        try {
            val results = coroutineScope {
                toolCalls.map { (callId, name, arguments) ->
                    async {
                        val argsMap = parseArgsToMap(arguments)
                        val scope = toolPermissionManager.getScope(name, argsMap)
                        if (toolPermissionManager.shouldAskForPermission(name, argsMap)) {
                            // Detached runs (heartbeat, scheduled task, silent ask) have no UI to answer a
                            // confirmation — awaiting here hangs forever and wedges the scheduler loop.
                            if (history !== chatHistory) {
                                return@async Triple(callId, name, toolErrorJson("Tool requires user approval, which is unavailable in background runs"))
                            }
                            val deferred = CompletableDeferred<ToolConfirmationResult>()
                            pendingToolExecutions[callId] = PendingToolExecution(
                                deferred = deferred,
                                toolName = name,
                                arguments = arguments,
                                callId = callId,
                                scope = scope,
                            )
                            // Add confirmation card to history
                            history.update { h ->
                                h.toMutableList().apply {
                                    add(
                                        History(
                                            id = "confirm-$callId",
                                            role = History.Role.TOOL_CONFIRMATION,
                                            content = arguments,
                                            toolName = name,
                                            toolCallId = callId,
                                            pendingToolConfirmation = true,
                                            toolConfirmationId = callId,
                                        ),
                                    )
                                }
                            }
                            val confirmationResult = deferred.await()
                            if (!confirmationResult.approved) {
                                toolPermissionManager.consumeAllowOnce(name, scope)
                                return@async Triple(callId, name, toolErrorJson("User denied tool execution"))
                            }
                            if (confirmationResult.allowOnce) {
                                toolPermissionManager.consumeAllowOnce(name, scope)
                            }
                        } else {
                            // Check if there's an ALLOW_ONCE permission to consume
                            val perm = appSettings.getToolPermission(name, scope)
                            if (perm?.policy == ToolPermissionPolicy.ALLOW_ONCE) {
                                toolPermissionManager.consumeAllowOnce(name, scope)
                            } else if (perm?.policy == ToolPermissionPolicy.ALLOW_SESSION) {
                                toolPermissionManager.recordAllowSession(name, scope)
                            }
                        }
                        val result = toolExecutor.executeTool(name, arguments, conversationIdSnapshot)
                        Triple(callId, name, result)
                    }
                }.awaitAll()
            }
            val elapsed = Clock.System.now().toEpochMilliseconds() - startTime
            if (elapsed < MIN_TOOL_DISPLAY_MS) {
                delay((MIN_TOOL_DISPLAY_MS - elapsed).milliseconds)
            }
            // Remove confirmation entries
            history.update { h ->
                h.filter { it.role != History.Role.TOOL_CONFIRMATION }
            }
            return results
        } finally {
            // Remove all TOOL_EXECUTING indicators — also on cancellation, so stopping a
            // run doesn't strand spinner rows in the chat. Non-suspending, safe in finally.
            history.update { h ->
                h.filter { it.id !in executingIds && it.role != History.Role.TOOL_CONFIRMATION }
            }
            // If the run died before every tool call answered, the confirmation deferreds are
            // stranded (nobody awaits them) — drop the registry entries so a stray tap on an
            // invisible card can't complete a deferred nobody consumes.
            pendingToolExecutions.keys
                .filter { key -> toolCalls.any { (callId, _, _) -> callId == key } }
                .forEach { pendingToolExecutions.remove(it) }
        }
    }

    /**
     * Failures that a retry a second later cannot fix: exhausted credit, rejected credentials, and
     * requests the provider refused as malformed, too large or disallowed. Retrying these only
     * delays the fallback chain (~3 s per service). Unknown/generic errors stay retryable.
     */
    private fun isNonRetryableException(e: Exception): Boolean = when (e) {
        is AnthropicInsufficientCreditsException,
        is OpenAICompatibleQuotaExhaustedException,
        is AnthropicInvalidApiKeyException,
        is GeminiInvalidApiKeyException,
        is OpenAICompatibleInvalidApiKeyException,
        is OpenAICompatibleModelNotFoundException,
        is OpenAICompatibleRequestTooLargeException,
        is OpenAICompatibleContentModerationException,
        is OpenAICompatibleBadRequestException,
        is ContextWindowExceededException,
        is UnsupportedFileTypeException,
        is FileTooLargeException,
        -> true

        else -> false
    }

    /**
     * Retries an API call with simple exponential backoff (1s, 2s, capped by any Retry-After hint).
     * Rate-limit errors carrying a `Retry-After` hint are honored: the delay becomes
     * `max(backoff, retryAfter)` so a provider that says "wait 30s" isn't retried one second later.
     * Streaming completions never reach this path (a truncated stream is not retried after
     * tokens were already rendered).
     */
    private suspend fun <T> retryApiCall(block: suspend () -> T): T {
        var lastException: Exception? = null
        for (attempt in 0..MAX_API_RETRIES) {
            try {
                return block()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (isNonRetryableException(e)) throw e
                lastException = e
                if (attempt < MAX_API_RETRIES) {
                    val backoffSeconds = (attempt + 1).toLong()
                    val hintSeconds = when (e) {
                        is OpenAICompatibleRateLimitExceededException -> e.retryAfterSeconds
                        is GeminiRateLimitExceededException -> e.retryAfterSeconds
                        is AnthropicRateLimitExceededException -> e.retryAfterSeconds
                        else -> null
                    }
                    val delaySeconds = maxOf(backoffSeconds, hintSeconds ?: 0L)
                    delay(delaySeconds.seconds)
                }
            }
        }
        throw lastException!!
    }

    /** Rough char-based context-cost estimate for history entries, including attachments
     * (base64 shrinks at most 4x into tokens via the /4 heuristic) and tool-call payloads. */
    private fun estimatedHistoryChars(messages: List<History>): Int = messages.sumOf { msg ->
        msg.content.length +
            (msg.reasoningContent?.length ?: 0) +
            (msg.toolCalls?.sumOf { it.arguments.length + it.name.length } ?: 0) +
            msg.attachments.sumOf { (it.data.length + 3) / 4 }
    }

    private fun estimateMessageChars(msg: com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message): Int {
        val contentChars = when (val content = msg.content) {
            is JsonArray -> {
                // Vision messages: only count text parts, not base64 image data
                content.sumOf { element ->
                    val obj = element as? JsonObject
                    val type = (obj?.get("type") as? JsonPrimitive)?.content
                    if (type == "text") {
                        (obj["text"] as? JsonPrimitive)?.content?.length ?: 0
                    } else {
                        100 // Fixed small cost for image references
                    }
                }
            }

            is JsonPrimitive -> content.content.length

            else -> content?.toString()?.length ?: 0
        }
        val toolCallChars = msg.tool_calls?.sumOf { call ->
            call.function.name.length + call.function.arguments.length
        } ?: 0
        return contentChars + msg.role.length + toolCallChars + (msg.reasoningContent?.length ?: 0)
    }

    /**
     * Trims messages to fit within the estimated context window by dropping oldest messages
     * (keeping the system prompt and most recent messages).
     */
    private fun trimMessagesForContext(
        messages: List<com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message>,
        contextWindowTokens: Int = ModelCatalog.DEFAULT_CONTEXT_WINDOW_TOKENS,
    ): List<com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message> {
        val maxChars = contextWindowTokens * ESTIMATED_CHARS_PER_TOKEN
        val totalChars = messages.sumOf { estimateMessageChars(it) }
        if (totalChars <= maxChars) return messages

        // Keep system prompt (first message if role is "system") and trim from oldest non-system
        val systemMessages = messages.takeWhile { it.role == "system" }
        val nonSystemMessages = messages.drop(systemMessages.size)

        val systemChars = systemMessages.sumOf { estimateMessageChars(it) }
        val availableChars = maxChars - systemChars

        // Group each assistant tool-call turn together with the tool responses that follow it so
        // trimming never strands one without the other. Strict OpenAI-compatible providers (e.g.
        // DeepSeek via OpenCode Zen) reject an assistant `tool_calls` message that isn't followed
        // by its tool responses, and a `tool` message without a preceding `tool_calls`.
        val groups = mutableListOf<List<com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message>>()
        var index = 0
        while (index < nonSystemMessages.size) {
            val msg = nonSystemMessages[index]
            if (msg.role == "assistant" && !msg.tool_calls.isNullOrEmpty()) {
                var end = index + 1
                while (end < nonSystemMessages.size && nonSystemMessages[end].role == "tool") {
                    end++
                }
                groups.add(nonSystemMessages.subList(index, end).toList())
                index = end
            } else {
                groups.add(listOf(msg))
                index++
            }
        }

        // Keep whole groups from the end until we exceed the budget.
        val kept = mutableListOf<com.dorai.ai.network.dtos.openaicompatible.OpenAICompatibleChatRequestDto.Message>()
        var usedChars = 0
        for (group in groups.asReversed()) {
            val groupChars = group.sumOf { estimateMessageChars(it) }
            if (usedChars + groupChars > availableChars) break
            kept.addAll(0, group)
            usedChars += groupChars
        }

        val merged = systemMessages + kept
        // Strict providers require the conversation to begin with a user message. Drop any
        // leading non-user entries (assistant tool-call turns whose user message was trimmed)
        // — the tool-call grouping above keeps every surviving tool round internally consistent.
        val firstUser = merged.indexOfFirst { it.role == "user" }
        return if (firstUser <= 0) merged else merged.drop(firstUser)
    }

    /**
     * Trims History entries to fit within the estimated context window by dropping oldest messages
     * (keeping the most recent). Used by Gemini and Anthropic tool loops where the system prompt
     * is sent separately (not as a message).
     */
    private fun trimHistoryForContext(
        history: List<History>,
        systemPromptChars: Int = 0,
        contextWindowTokens: Int = ModelCatalog.DEFAULT_CONTEXT_WINDOW_TOKENS,
    ): List<History> {
        val maxChars = contextWindowTokens * ESTIMATED_CHARS_PER_TOKEN
        val totalChars = estimatedHistoryChars(history) + systemPromptChars
        if (totalChars <= maxChars) return history

        val availableChars = maxChars - systemPromptChars

        // Keep messages from the end until we exceed the budget
        val kept = mutableListOf<History>()
        var usedChars = 0
        for (msg in history.reversed()) {
            val msgChars = msg.content.length + (msg.reasoningContent?.length ?: 0) +
                (msg.toolCalls?.sumOf { it.arguments.length + it.name.length } ?: 0) +
                msg.attachments.sumOf { (it.data.length + 3) / 4 }
            if (usedChars + msgChars > availableChars) break
            kept.add(0, msg)
            usedChars += msgChars
        }

        // Dropping from the front can cut a tool round in half; a tool result whose assistant
        // tool call was trimmed away is an orphan that strict providers reject. Strict providers
        // also require the conversation to begin with a USER message, so the kept window must
        // be coaxed back to one.
        return kept.dropWhile { it.role != History.Role.USER }
            .ifEmpty { listOfNotNull(history.lastOrNull { it.role == History.Role.USER } ?: history.lastOrNull()) }
    }

    /**
     * Compacts chat history by summarizing older messages via an LLM call when the history
     * exceeds a percentage of the context window. Keeps recent exchanges verbatim and replaces
     * older ones with a single summary. If summarization fails, drops the older turns only when the
     * history no longer fits the context window; cancellation propagates without touching history.
     */
    private suspend fun compactHistoryIfNeeded() {
        // Use primary service's context window for compaction decisions
        val firstInstance = getConfiguredServiceInstances().firstOrNull() ?: return
        val service = Service.fromId(firstInstance.serviceId)
        val modelId = appSettings.getSelectedModelId(service)
        val contextWindowTokens = effectiveContextWindowTokens(service, modelId)

        val history = chatHistory.value.filter { it.role != History.Role.TOOL_EXECUTING }
        val systemPromptChars = getActiveSystemPrompt()?.length ?: 0
        val totalChars = estimatedHistoryChars(history) + systemPromptChars
        val maxChars = contextWindowTokens * ESTIMATED_CHARS_PER_TOKEN
        if (totalChars <= (maxChars * COMPACTION_THRESHOLD).toInt()) return

        // Split history: older messages to summarize, recent to keep verbatim
        val userIndices = history.mapIndexedNotNull { index, h ->
            if (h.role == History.Role.USER) index else null
        }
        if (userIndices.size <= COMPACTION_KEEP_RECENT) return
        // Never start the kept window mid-tool-round: a TOOL row without the assistant
        // tool_calls that initiated it violates the provider pairing contract.
        var cutoffIndex = userIndices[userIndices.size - COMPACTION_KEEP_RECENT]
        while (cutoffIndex < history.size && history[cutoffIndex].role == History.Role.TOOL) {
            cutoffIndex++
        }
        val olderMessages = history.subList(0, cutoffIndex)
        val recentMessages = history.subList(cutoffIndex, history.size)

        if (olderMessages.isEmpty()) return

        // Build a transcript of the older messages for summarization
        val transcript = buildString {
            for (msg in olderMessages) {
                if (msg.role == History.Role.USER || msg.role == History.Role.ASSISTANT) {
                    val role = if (msg.role == History.Role.USER) "User" else "Assistant"
                    appendLine("$role: ${msg.content}")
                }
            }
        }

        val summaryPrompt = "Summarize this conversation concisely, preserving key facts, decisions, and any information the assistant would need to continue helping. Write the summary in the same language the conversation is primarily in (or the active app language). ${PromptLanguageRules.FOLLOW_MARKER} Be brief but complete:\n\n$transcript"

        val summary = try {
            askSilently(summaryPrompt)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Summarization failed (offline, rate limit, …). While the history still fits the
            // context window, keep every turn — a transient error must not erase the conversation.
            // Only when it no longer fits at all, drop the older turns so the chat can continue.
            if (totalChars > maxChars) chatHistory.value = recomputedWindow(previousHistory = history, originalFirstKeptId = recentMessages.firstOrNull()?.id, recentCount = recentMessages.size)
            return
        }

        // An empty summary is not usable — keep the old turns rather than replacing the
        // older half of the conversation with a blank marker.
        if (summary.isBlank()) {
            println("RemoteDataRepository: compaction produced an empty summary; keeping the existing history")
            if (totalChars > maxChars) chatHistory.value = recomputedWindow(previousHistory = history, originalFirstKeptId = recentMessages.firstOrNull()?.id, recentCount = recentMessages.size)
            return
        }

        val summaryEntry = History(
            role = History.Role.ASSISTANT,
            content = "[Conversation summary: $summary]",
            sentAt = Clock.System.now().toEpochMilliseconds(),
        )

        // Re-anchor the kept window onto the *current* history: the summarizer suspended and
        // another turn may have landed (or the user cleared the chat) while it ran. Writing
        // the stale snapshot would resurrect cleared state or drop fresh turns.
        val kept = recomputedWindow(previousHistory = history, originalFirstKeptId = recentMessages.firstOrNull()?.id, recentCount = recentMessages.size)
        chatHistory.value = listOf(summaryEntry) + kept
    }

    /**
     * Recompute the kept tail against the current history: the slice of [previousHistory]
     * starting at the entry whose id matches [originalFirstKeptId], extended to everything
     * appended to the real history since — so concurrent changes made while a suspension
     * was in flight are not clobbered. Falls back to the plain tail if the anchor vanished
     * (e.g. the user cleared the chat).
     */
    private fun recomputedWindow(previousHistory: List<History>, originalFirstKeptId: String?, recentCount: Int): List<History> {
        val current = chatHistory.value.filter { it.role != History.Role.TOOL_EXECUTING }
        val firstKeptId = originalFirstKeptId ?: return current
        val start = current.indexOfFirst { it.id == firstKeptId }
        if (start >= 0) return current.subList(start, current.size)
        // Anchor is gone (e.g. Clear history ran during suspension): take the plain tail,
        // or the current history if nothing matched.
        return current.takeLast(recentCount)
    }

    private fun trimToRecentExchanges(history: List<History>, maxExchanges: Int): List<History> {
        val userIndices = history.mapIndexedNotNull { index, h ->
            if (h.role == History.Role.USER) index else null
        }
        if (userIndices.size <= maxExchanges) return history
        val dropped = userIndices.size - maxExchanges
        println("RemoteDataRepository: trimming the persisted conversation by $dropped older exchange(s) to respect the $maxExchanges-exchange cap")
        // The cut always lands on a USER index by construction, and ASSISTANT tool-call
        // bundles live after the users who asked for them, so no tool round is split here.
        return history.subList(userIndices[dropped], history.size)
    }

    private suspend fun saveCurrentConversation() {
        // Hidden system turns ([SYSTEM]-prefixed interactive retries) are context for the turn,
        // not content the user authored — they must not be persisted or counted toward the cap.
        val history = trimToRecentExchanges(chatHistory.value.filterNot { it.hiddenFromUi }, 20)
        if (history.isEmpty()) return

        val now = Clock.System.now().toEpochMilliseconds()
        val conversationId = _currentConversationId.value ?: Uuid.random().toString().also {
            setCurrentConversationId(it)
        }

        val existingConversation = savedConversations.value.find { it.id == conversationId }

        val title = existingConversation?.title?.ifEmpty { null }
            ?: deriveTitle(history)
        val conversation = Conversation(
            id = conversationId,
            messages = history
                .filter { it.role != History.Role.TOOL_EXECUTING && it.role != History.Role.TOOL_CONFIRMATION }
                .map { h ->
                    Conversation.Message(
                        id = h.id,
                        role = when (h.role) {
                            History.Role.USER -> "user"

                            History.Role.ASSISTANT -> "assistant"

                            History.Role.TOOL -> "tool"

                            History.Role.TOOL_EXECUTING -> "tool"

                            // Should not happen due to filter
                            History.Role.TOOL_CONFIRMATION -> "assistant"
                        },
                        content = h.content,
                        attachments = h.attachments,
                        uiSubmission = h.uiSubmission,
                        isThinking = h.isThinking,
                        reasoningContent = h.reasoningContent,
                        sentAt = h.sentAt,
                        toolCalls = h.toolCalls?.map { tc ->
                            ConversationToolCall(id = tc.id, name = tc.name, arguments = tc.arguments, thoughtSignature = tc.thoughtSignature)
                        },
                        toolCallId = h.toolCallId,
                        toolName = h.toolName,
                    )
                },
            createdAt = existingConversation?.createdAt ?: now,
            updatedAt = now,
            title = title,
            type = if (interactiveModeFlag) Conversation.TYPE_INTERACTIVE else Conversation.TYPE_CHAT,
        )

        conversationStorage.saveConversation(conversation)
    }

    override fun clearHistory() {
        chatHistory.update {
            emptyList()
        }
    }

    override fun isUsingSharedKey(): Boolean = false

    override fun supportedFileExtensions(): List<String> {
        val service = currentService()
        if (service.isOnDevice) return emptyList()
        // Images are offered only when both the service and the active model accept them —
        // mixed services (e.g. Z.AI) pair text-only models with multimodal ones.
        val imagesSupported = service.supportsImages && modelSupportsImages(currentModelId())
        val base = if (imagesSupported) supportedFileExtensions else supportedFileExtensions - imageExtensions
        return if (service.supportsPdf) base + "pdf" else base
    }

    override fun currentService(): Service {
        if (appSettings.isFreeServicePrimary()) return Service.Free
        val instances = getConfiguredServiceInstances()
        return instances.firstOrNull()?.let { Service.fromId(it.serviceId) } ?: Service.Free
    }

    /** Model id of the active (first configured, non-Free) instance, or "" when none. */
    private fun currentModelId(): String {
        val instance = getConfiguredServiceInstances().firstOrNull() ?: return ""
        val service = Service.fromId(instance.serviceId)
        return appSettings.getInstanceEffectiveModelId(instance.instanceId).ifEmpty { appSettings.getSelectedModelId(service) }
    }

    private fun setCurrentConversationId(id: String?) {
        _currentConversationId.value = id
        appSettings.setCurrentConversationId(id)
    }

    // Conversation management
    override fun loadConversations() {
        conversationStorage.loadConversations()
    }

    override fun loadConversation(id: String) {
        val conversation = savedConversations.value.find { it.id == id } ?: return

        setCurrentConversationId(id)
        chatHistory.value = conversation.messages.map { m ->
            // Prefer the modern `attachments` field. Fall back to the legacy single-file
            // fields for conversations saved before multi-attachment support.
            val attachments = when {
                m.attachments.isNotEmpty() -> m.attachments.toImmutableList()

                m.data != null && m.mimeType != null ->
                    persistentListOf(Attachment(data = m.data, mimeType = m.mimeType, fileName = m.fileName))

                else -> persistentListOf()
            }
            History(
                id = m.id,
                role = when (m.role) {
                    "user" -> History.Role.USER
                    "tool" -> History.Role.TOOL
                    else -> History.Role.ASSISTANT
                },
                content = m.content,
                attachments = attachments,
                uiSubmission = m.uiSubmission,
                isThinking = m.isThinking,
                reasoningContent = m.reasoningContent,
                sentAt = m.sentAt,
                toolCalls = m.toolCalls?.map { t ->
                    ToolCallInfo(id = t.id, name = t.name, arguments = t.arguments, thoughtSignature = t.thoughtSignature)
                }?.toImmutableList(),
                toolCallId = m.toolCallId,
                toolName = m.toolName,
            )
        }
    }

    override fun clearRecentChatPrompts() {
        appSettings.clearRecentChatPrompts()
    }

    override suspend fun deleteConversation(id: String) {
        if (_currentConversationId.value == id) {
            setCurrentConversationId(null)
            chatHistory.value = emptyList()
        }
        conversationStorage.deleteConversation(id)
        // Drop the per-conversation shell session so a future conversation reusing
        // this id (very unlikely — random uuids) doesn't inherit stale state, and
        // memory is freed.
        sandboxController.closeSession(id)
    }

    override fun renameConversation(id: String, title: String) {
        conversationStorage.renameConversation(id, title)
    }

    override fun togglePinConversation(id: String) {
        conversationStorage.togglePinConversation(id)
    }

    override fun regenerate() {
        chatHistory.update { history ->
            val lastUserIndex = history.indexOfLast { it.role == History.Role.USER && !it.hiddenFromUi }
            if (lastUserIndex >= 0) {
                history.subList(0, lastUserIndex + 1)
            } else {
                history
            }
        }
    }

    override fun startNewChat() {
        setCurrentConversationId(null)
        chatHistory.value = emptyList()
    }

    override fun popLastExchange() {
        chatHistory.update { history ->
            val lastUserIndex = history.indexOfLast { it.role == History.Role.USER && !it.hiddenFromUi }
            if (lastUserIndex >= 0) history.take(lastUserIndex) else history
        }
    }

    override fun truncateFrom(messageId: String) {
        chatHistory.update { history ->
            val index = history.indexOfFirst { it.id == messageId }
            if (index >= 0) history.take(index) else history
        }
    }

    override fun restoreCurrentConversation() {
        // One-time migration for existing users: pin the latest conversation as the new
        // "current" pointer so the upgrade is non-disruptive.
        if (!appSettings.isCurrentConversationMigrated()) {
            val latest = savedConversations.value.maxByOrNull { it.updatedAt }
            if (latest != null) {
                loadConversation(latest.id)
            }
            appSettings.markCurrentConversationMigrated()
            return
        }

        // Already-loaded guard (covers re-entry from refreshSettings)
        val currentId = _currentConversationId.value
        if (currentId != null && chatHistory.value.isNotEmpty() &&
            savedConversations.value.any { it.id == currentId }
        ) {
            return
        }

        val persistedId = appSettings.getCurrentConversationId()
        if (persistedId != null && savedConversations.value.any { it.id == persistedId }) {
            loadConversation(persistedId)
        }
        // else: null id or stale id → leave history empty (this is the new-empty-chat state)
    }

    // Tool management
    override fun getToolDefinitions(): List<ToolInfo> = getPlatformToolDefinitions()
        .filter { it.userToggleable }
        .map { it.copy(isEnabled = appSettings.isToolEnabled(it.id, defaultEnabled = !it.isHighRisk)) }

    override fun setToolEnabled(toolId: String, enabled: Boolean) {
        appSettings.setToolEnabled(toolId, enabled)
    }

    // MCP servers
    override fun getMcpServers(): List<McpServerConfig> = mcpServerManager.getServers()

    override suspend fun addMcpServer(name: String, url: String, headers: Map<String, String>): McpServerConfig = mcpServerManager.addServer(name, url, headers)

    override fun removeMcpServer(serverId: String) {
        mcpServerManager.removeServer(serverId)
    }

    override fun setMcpServerEnabled(serverId: String, enabled: Boolean) {
        mcpServerManager.setServerEnabled(serverId, enabled)
    }

    override suspend fun connectMcpServer(serverId: String): Result<List<ToolInfo>> {
        val result = mcpServerManager.connectAndDiscoverTools(serverId)
        return result.map { mcpServerManager.getToolsForServer(serverId) }
    }

    override fun getMcpToolsForServer(serverId: String): List<ToolInfo> = mcpServerManager.getToolsForServer(serverId)

    override fun isMcpServerConnected(serverId: String): Boolean = mcpServerManager.isConnected(serverId)

    override suspend fun connectEnabledMcpServers() {
        mcpServerManager.connectEnabledServers()
    }

    override suspend fun authorizeMcpServer(serverId: String): Result<Unit> = mcpServerManager.authorize(serverId)

    override suspend fun supportsMcpOAuth(url: String): Boolean = mcpServerManager.supportsOAuth(url)
    override fun revokeMcpServerOAuth(serverId: String) = mcpServerManager.revokeOAuth(serverId)

    // Skills
    override fun getInstalledSkills(): List<SkillManifest> = skillManager.getInstalled()

    override suspend fun uninstallSkill(id: String) {
        skillManager.uninstall(id)
    }

    override suspend fun browseSkillMarketplaces(): Result<List<RegistrySkillEntry>> = skillManager.browseMarketplaces()

    override suspend fun installBrowsedSkill(entry: RegistrySkillEntry): Result<SkillManifest> = skillManager.installFromRegistryEntry(entry)

    override suspend fun installGitHubSkill(owner: String, repo: String, ref: String, path: String): Result<SkillManifest> = skillManager.installFromGitHub(owner, repo, ref, path)

    // Document Intelligence (local plain-text pipeline)
    override suspend fun listDocuments(): List<DocumentRecord> = documentStore?.listDocuments().orEmpty()

    override suspend fun ingestDocument(
        documentId: String,
        fileName: String?,
        mimeType: String?,
        bytes: ByteArray,
    ): Result<DocumentRecord> = documentPipeline?.ingest(documentId, fileName, mimeType, bytes)
        ?: Result.failure(IllegalStateException("Document intelligence is unavailable."))

    override suspend fun deleteDocument(documentId: String) {
        documentStore?.deleteDocument(documentId)
    }

    override suspend fun getDocumentChunks(documentId: String): List<DocumentChunk> = documentStore?.getChunks(documentId).orEmpty()

    // Soul (system prompt)
    override fun getSoulText(): String = appSettings.getSoulText()

    override fun setSoulText(text: String) {
        appSettings.setSoulText(text)
    }

    override suspend fun getActiveSystemPrompt(variant: SystemPromptVariant, query: String?): String? {
        val baseSoul = appSettings.getSoulText().ifEmpty { getString(Res.string.default_soul) }
        val languageRules = PromptLanguageRules.languageRulesFor(appSettings.getAppLanguage())
        val soul = if (!baseSoul.contains("DORAI AI")) {
            "You are DORAI AI. If asked \"তুমি কে\" or who you are, introduce yourself gracefully and beautifully as DORAI AI, state the current model name you are running on (provided in ## Context), and describe your capabilities warmly and politely in the user's language (Bengali if asked in Bengali, English if asked in English).\n\n$languageRules\n\n$baseSoul"
        } else {
            // Never drop the language rules just because the soul is customized.
            "$languageRules\n\n$baseSoul"
        }
        val memoryEnabled = appSettings.isMemoryEnabled()
        val schedulingEnabled = appSettings.isSchedulingEnabled()

        val memoryInstructions = if (memoryEnabled) {
            appSettings.getMemoryInstructions().ifEmpty { null }
        } else {
            null
        }

        val memories = if (memoryEnabled) memoryStore.getAllMemories() else emptyList()
        val byCategory = memories.groupBy { it.category }

        val tasksSplit = if (schedulingEnabled) taskStore.getPendingTasksPartitioned() else PendingTaskPartition(emptyList(), emptyList())
        val pendingTasks = tasksSplit.scheduled
        val heartbeatAdditions = tasksSplit.heartbeatAdditions

        // Surface connected email accounts so the AI knows they exist in regular chat,
        // not just during heartbeats. Only the remote variant uses this — email tools
        // aren't in the local allowlist. Gated on the email toggle: if the user has email
        // off, the AI shouldn't reference the accounts.
        val emailAccounts = if (variant == SystemPromptVariant.CHAT_REMOTE && appSettings.isEmailEnabled()) {
            emailStore.getAccounts().map { account ->
                val state = emailStore.getSyncState(account.id)
                EmailAccountSummary(
                    email = account.email,
                    unreadCount = state.unreadCount,
                    lastSyncEpochMs = state.lastSyncEpochMs,
                    lastError = state.lastError,
                )
            }
        } else {
            emptyList()
        }

        val service = currentService()
        // On-device services store the active model ID per-instance, not globally, so
        // `getSelectedModelId` comes back blank for LiteRT. Fall back to the first
        // configured on-device instance's model ID in that case.
        val modelId = appSettings.getSelectedModelId(service).ifBlank {
            if (service.isOnDevice) {
                getConfiguredServiceInstances()
                    .firstOrNull { Service.fromId(it.serviceId).isOnDevice }
                    ?.let { appSettings.getInstanceModelId(it.instanceId) }
                    .orEmpty()
            } else {
                ""
            }
        }
        val now = Clock.System.now()
        val timeZone = TimeZone.currentSystemDefault()
        val localDateTime = now.toLocalDateTime(timeZone)
        val offset = timeZone.offsetAt(now)
        val runtime = ChatPromptRuntimeContext(
            nowLocalIsoWithOffset = "$localDateTime$offset",
            timeZoneId = timeZone.id,
            nowUtcIsoString = now.toString(),
            platform = currentPlatform.displayName,
            modelId = modelId,
            providerName = service.displayName,
        )

        val isLimited = !supportsTools(modelId)
        val uiMode = when {
            interactiveModeFlag -> ChatPromptUiMode.INTERACTIVE_UI
            appSettings.isDynamicUiEnabled() && !isLimited -> ChatPromptUiMode.DYNAMIC_UI
            else -> ChatPromptUiMode.NONE
        }

        // Tool-use guidance is only worth sending when the model is actually given tools.
        // Mirror the tool list the request will carry: remote uses the full set (when the
        // model supports tools), local uses the allowlist-filtered set.
        val hasTools = when (variant) {
            SystemPromptVariant.CHAT_REMOTE -> !isLimited && getAvailableTools().isNotEmpty()
            SystemPromptVariant.CHAT_LOCAL -> getLocalSafeTools().isNotEmpty() && localModelDeclaresTools(modelId)
        }

        val activeSkill = pendingActiveSkillId?.let { skillManager.getSkill(it) }

        val documentQaSection: String = if (
            variant == SystemPromptVariant.CHAT_REMOTE &&
            pendingActiveDocumentIds.isNotEmpty() &&
            !query.isNullOrBlank() &&
            documentRetriever != null
        ) {
            val chunks = withTimeoutOrNull(2500) {
                documentRetriever.retrieve(
                    query = query,
                    documentIds = pendingActiveDocumentIds,
                    topK = 4,
                    minSimilarity = 0.0f,
                ).getOrNull()
            }.orEmpty()
            DocumentPromptRenderer.renderDocumentQaSection(chunks)
        } else {
            ""
        }

        val retrievedMemories: List<SupabaseMatchMemoryResultDto> = if (
            memoryEnabled &&
            appSettings.isSupabaseVectorMemoryEnabled() &&
            !query.isNullOrBlank()
        ) {
            val cfAccountId = appSettings.getCloudflareAccountId()
            val cfToken = appSettings.getCloudflareApiToken()
            val supaUrl = appSettings.getSupabaseUrl()
            val supaKey = appSettings.getSupabaseAnonKey()
            val supaConfig = SupabaseConfig(url = supaUrl, anonKey = supaKey)

            if (cfAccountId.isNotBlank() && cfToken.isNotBlank() && supaConfig.isValid) {
                withTimeoutOrNull(1500) {
                    supabaseVectorStore.searchMemories(
                        config = supaConfig,
                        query = query,
                        cloudflareAccountId = cfAccountId,
                        cloudflareToken = cfToken,
                        threshold = 0.5f,
                        limit = 3,
                    ).getOrNull()
                }.orEmpty()
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        return buildChatSystemPrompt(
            variant = variant,
            soul = soul,
            hasTools = hasTools,
            memoryEnabled = memoryEnabled,
            schedulingEnabled = schedulingEnabled,
            memoryInstructions = memoryInstructions,
            generalMemories = byCategory[MemoryCategory.GENERAL].orEmpty(),
            preferenceMemories = byCategory[MemoryCategory.PREFERENCE].orEmpty(),
            learningMemories = byCategory[MemoryCategory.LEARNING].orEmpty(),
            errorMemories = byCategory[MemoryCategory.ERROR].orEmpty(),
            pendingTasks = pendingTasks,
            heartbeatAdditions = heartbeatAdditions,
            emailAccounts = emailAccounts,
            runtime = runtime,
            uiMode = uiMode,
            activeSkill = activeSkill,
            agentMode = getActiveAgentMode(),
            retrievedMemories = retrievedMemories,
            documentQaSection = documentQaSection,
        ).ifEmpty { null }
    }

    override fun isDynamicUiEnabled(): Boolean = appSettings.isDynamicUiEnabled()

    private val agentModeFlow = MutableStateFlow("build")
    override fun getActiveAgentMode(): String = agentModeFlow.value
    override fun getDefaultAgentMode(): String = appSettings.getDefaultAgentMode().takeIf { it in setOf("ask", "plan", "build", "review") } ?: "build"
    override fun setActiveAgentMode(mode: String) {
        val normalized = if (mode in setOf("ask", "plan", "build", "review")) mode else "build"
        agentModeFlow.value = normalized
    }

    override fun setDynamicUiEnabled(enabled: Boolean) {
        appSettings.setDynamicUiEnabled(enabled)
    }

    override fun isRestoreLastChatEnabled(): Boolean = appSettings.isRestoreLastChatEnabled()

    override fun setRestoreLastChatEnabled(enabled: Boolean) {
        appSettings.setRestoreLastChatEnabled(enabled)
    }

    override fun isLocalOnlyStorage(): Boolean = appSettings.isLocalOnlyStorage()

    override fun setLocalOnlyStorage(enabled: Boolean) {
        appSettings.setLocalOnlyStorage(enabled)
    }

    override fun getAppLanguage(): AppLanguage = appSettings.getAppLanguage()

    override fun setAppLanguage(language: AppLanguage) {
        appSettings.setAppLanguage(language)
    }

    private var interactiveModeFlag = appSettings.getCurrentInteractiveMode()

    override fun setInteractiveMode(enabled: Boolean) {
        interactiveModeFlag = enabled
        appSettings.setCurrentInteractiveMode(enabled)
    }

    override fun isInteractiveModeActive(): Boolean = interactiveModeFlag

    override fun isMemoryEnabled(): Boolean = appSettings.isMemoryEnabled()

    override fun setMemoryEnabled(enabled: Boolean) {
        appSettings.setMemoryEnabled(enabled)
    }

    override fun getMemoryInstructions(): String = appSettings.getMemoryInstructions()

    override fun setMemoryInstructions(instructions: String) {
        appSettings.setMemoryInstructions(instructions)
    }

    override fun getMemories(): List<MemoryEntry> = memoryStore.getAllMemories()

    override suspend fun deleteMemory(key: String) {
        memoryStore.forget(key)
    }

    override suspend fun updateMemoryContent(key: String, content: String) {
        memoryStore.updateContent(key, content)
    }

    override fun isSchedulingEnabled(): Boolean = appSettings.isSchedulingEnabled()

    override fun setSchedulingEnabled(enabled: Boolean) {
        appSettings.setSchedulingEnabled(enabled)
    }

    override fun getScheduledTasks(): List<ScheduledTask> = taskStore.getAllTasks()

    override suspend fun cancelScheduledTask(id: String) {
        taskStore.removeTask(id)
    }

    override fun isDaemonEnabled(): Boolean = appSettings.isDaemonEnabled()

    override fun setDaemonEnabled(enabled: Boolean) {
        appSettings.setDaemonEnabled(enabled)
    }

    override fun isSandboxEnabled(): Boolean = appSettings.isSandboxEnabled()

    override fun setSandboxEnabled(enabled: Boolean) {
        appSettings.setSandboxEnabled(enabled)
    }

    override fun getSandboxDistro(): LinuxDistro = appSettings.getSandboxDistro()

    override fun setSandboxDistro(distro: LinuxDistro) {
        appSettings.setSandboxDistro(distro)
    }

    override fun getWorkspaceLaunchAgent(): String? = appSettings.getWorkspaceLaunchAgent()

    override fun setWorkspaceLaunchAgent(agentId: String?) {
        appSettings.setWorkspaceLaunchAgent(agentId)
    }

    override fun getHeartbeatConfig(): HeartbeatConfig = heartbeatManager.getConfig()

    override fun setHeartbeatEnabled(enabled: Boolean) {
        val config = heartbeatManager.getConfig()
        heartbeatManager.saveConfig(config.copy(enabled = enabled))
    }

    override fun setHeartbeatIntervalMinutes(minutes: Int) {
        val config = heartbeatManager.getConfig()
        heartbeatManager.saveConfig(config.copy(intervalMinutes = minutes))
    }

    override fun setHeartbeatActiveHours(start: Int, end: Int) {
        val config = heartbeatManager.getConfig()
        heartbeatManager.saveConfig(config.copy(activeHoursStart = start, activeHoursEnd = end))
    }

    override fun getHeartbeatPrompt(): String = appSettings.getHeartbeatPrompt()

    override fun setHeartbeatPrompt(text: String) {
        appSettings.setHeartbeatPrompt(text)
    }

    override fun getHeartbeatLog(): List<HeartbeatLogEntry> = heartbeatManager.getHeartbeatLog()

    override fun getHeartbeatInstanceId(): String? = heartbeatManager.getConfig().heartbeatInstanceId

    override fun setHeartbeatInstanceId(instanceId: String?) {
        val config = heartbeatManager.getConfig()
        heartbeatManager.saveConfig(config.copy(heartbeatInstanceId = instanceId))
    }

    override fun isFirebaseAlertsEnabled(): Boolean = appSettings.isFirebaseAlertsEnabled()

    override fun setFirebaseAlertsEnabled(enabled: Boolean) {
        appSettings.setFirebaseAlertsEnabled(enabled)
    }

    override fun getFirebaseProjectId(): String = appSettings.getFirebaseProjectId()

    override fun setFirebaseProjectId(id: String) {
        appSettings.setFirebaseProjectId(id.trim())
    }

    override fun getFirebaseApiKey(): String = appSettings.getFirebaseApiKey()

    override fun setFirebaseApiKey(key: String) {
        appSettings.setFirebaseApiKey(key.trim())
    }

    override fun getFcmDeviceToken(): String = appSettings.getFcmDeviceToken()

    override fun setFcmDeviceToken(token: String) {
        appSettings.setFcmDeviceToken(token.trim())
    }

    // Auth state is mirrored into AppSettings by the Firebase-backed Dorai Cloud settings UI.
    override fun isUserLoggedIn(): Boolean = appSettings.isUserLoggedIn()

    override fun getUserEmail(): String = appSettings.getUserEmail()

    override fun getUserDisplayName(): String = appSettings.getUserDisplayName()

    override suspend fun login(email: String, password: String): Result<Unit> = try {
        // Legacy local profile fields; Dorai Cloud sign-in uses Firebase Auth in the settings UI.
        appSettings.setUserLoggedIn(true)
        appSettings.setUserId(Random.nextLong().toString(36))
        appSettings.setUserEmail(email)
        appSettings.setUserDisplayName(email.split("@").firstOrNull()?.capitalize() ?: "User")
        appSettings.setSupabaseAccessToken("")
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun logout(): Result<Unit> = try {
        appSettings.setUserLoggedIn(false)
        appSettings.setUserId("")
        appSettings.setUserEmail("")
        appSettings.setUserDisplayName("")
        appSettings.setSupabaseAccessToken("")
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun sendTestFirebaseAlert(): Result<String?> {
        val config = FirebaseConfig(
            projectId = appSettings.getFirebaseProjectId(),
            apiKey = appSettings.getFirebaseApiKey(),
        )
        val deviceToken = appSettings.getFcmDeviceToken()
        return FirebaseMessagingClient(httpClient()).sendTaskCompletionNotification(
            config = config,
            oauthAccessToken = config.apiKey,
            deviceToken = deviceToken,
            taskId = "test-alert",
            taskTitle = "Test Alert",
            taskSummary = "DORAI AI test alert",
        )
    }

    override fun isEmailEnabled(): Boolean = appSettings.isEmailEnabled()

    override fun setEmailEnabled(enabled: Boolean) {
        appSettings.setEmailEnabled(enabled)
    }

    override fun getEmailAccounts(): List<EmailAccount> = emailStore.getAccounts()

    override suspend fun removeEmailAccount(id: String) {
        emailStore.removeAccount(id)
    }

    override fun getEmailPollIntervalMinutes(): Int = appSettings.getEmailPollIntervalMinutes()

    override fun getPendingEmailCount(): Int = emailStore.getPending().size

    override fun getEmailSyncStates(): Map<String, EmailSyncState> = emailStore.getAllSyncStates()

    override suspend fun pollEmailAccount(accountId: String) {
        val account = emailStore.getAccount(accountId) ?: return
        emailPoller.poll(account)
    }

    override fun setEmailPollIntervalMinutes(minutes: Int) {
        appSettings.setEmailPollIntervalMinutes(minutes)
    }

    override fun isSmsEnabled(): Boolean = appSettings.isSmsEnabled()

    override fun setSmsEnabled(enabled: Boolean) {
        appSettings.setSmsEnabled(enabled)
    }

    override fun isVoiceModeEnabled(): Boolean = appSettings.isVoiceModeEnabled()

    override fun setVoiceModeEnabled(enabled: Boolean) {
        appSettings.setVoiceModeEnabled(enabled)
    }

    override fun getVoiceModelManifestJson(): String = appSettings.getVoiceModelManifestJson()

    override fun setVoiceModelManifestJson(json: String) {
        appSettings.setVoiceModelManifestJson(json)
    }

    override fun isVoiceMobileDataAllowed(): Boolean = appSettings.isVoiceMobileDataAllowed()

    override fun setVoiceMobileDataAllowed(enabled: Boolean) {
        appSettings.setVoiceMobileDataAllowed(enabled)
    }

    override fun getSmsPollIntervalMinutes(): Int = appSettings.getSmsPollIntervalMinutes()

    override fun setSmsPollIntervalMinutes(minutes: Int) {
        appSettings.setSmsPollIntervalMinutes(minutes)
    }

    override fun getPendingSmsCount(): Int = smsStore.getPending().size

    override fun getSmsSyncState(): SmsSyncState = smsStore.getSyncState()

    override fun hasSmsPermission(): Boolean = smsReader.hasPermission()

    override suspend fun requestSmsPermission(): Boolean = smsPermissionController.requestPermission()

    override suspend fun pollSms() {
        smsPoller.poll()
    }

    override fun isSmsSendEnabled(): Boolean = appSettings.isSmsSendEnabled()

    override fun setSmsSendEnabled(enabled: Boolean) {
        appSettings.setSmsSendEnabled(enabled)
    }

    override fun hasSmsSendPermission(): Boolean = smsSender.hasPermission()

    override suspend fun requestSmsSendPermission(): Boolean = smsSendPermissionController.requestPermission()

    override val smsDrafts: StateFlow<List<SmsDraft>> = smsDraftStore.drafts

    // Flips the draft to SENDING, delegates to SmsSender, then updates to SENT/FAILED.
    // Explicit user-triggered (never AI-triggered) — the banner is the gate.
    override suspend fun sendSmsDraft(draftId: String): Boolean {
        val draft = smsDraftStore.getDraft(draftId) ?: return false
        if (draft.status != SmsDraftStatus.PENDING) return false
        smsDraftStore.updateStatus(draftId, SmsDraftStatus.SENDING)
        return when (val result = smsSender.send(draft.address, draft.body)) {
            is SmsSendResult.Success -> {
                smsDraftStore.updateStatus(draftId, SmsDraftStatus.SENT)
                true
            }

            is SmsSendResult.Failure -> {
                smsDraftStore.updateStatus(draftId, SmsDraftStatus.FAILED, result.message)
                false
            }
        }
    }

    override suspend fun discardSmsDraft(draftId: String) {
        smsDraftStore.removeDraft(draftId)
    }

    override fun isNotificationsEnabled(): Boolean = appSettings.isNotificationsEnabled()

    override fun setNotificationsEnabled(enabled: Boolean) {
        appSettings.setNotificationsEnabled(enabled)
    }

    override fun isNotificationListenerAccessGranted(): Boolean = notificationListenerController.isAccessGranted()

    override fun openNotificationListenerSettings() {
        notificationListenerController.openAccessSettings()
    }

    override fun getPendingNotificationCount(): Int = notificationStore.getPending().size

    override fun getNotificationSyncState(): NotificationSyncState = notificationStore.getSyncState()

    override suspend fun clearPendingNotifications() {
        notificationStore.clearPending()
    }

    override fun getUiScale(): Float = appSettings.getUiScale()

    override fun setUiScale(scale: Float) {
        appSettings.setUiScale(scale)
    }

    /** Fresh-install defaults for tools, used by settings export/import and reset. */
    private fun defaultEnabledByTool(): (String) -> Boolean {
        val highRiskIds = getPlatformToolDefinitions().filter { it.isHighRisk }.map { it.id }.toSet()
        return { it !in highRiskIds }
    }

    override fun exportSettingsToJson(sections: Set<ImportSection>): String {
        val toolIds = getPlatformToolDefinitions().map { it.id }
        val jsonObject = appSettings.exportToJson(toolIds, sections, conversationStorage.conversations.value, defaultEnabledByTool())
        return prettyJson.encodeToString(JsonObject.serializer(), jsonObject)
    }

    override fun getExportPreview(): Map<ImportSection, String?> {
        val toolIds = getPlatformToolDefinitions().map { it.id }
        val jsonObject = appSettings.exportToJson(toolIds, conversations = conversationStorage.conversations.value, defaultEnabledByTool = defaultEnabledByTool())
        return detectExportableSections(jsonObject)
    }

    override fun importSettingsFromJson(json: String, sections: Set<ImportSection>, replace: Boolean): Int {
        val jsonObject = SharedJson.parseToJsonElement(json).jsonObject
        val toolIds = getPlatformToolDefinitions().map { it.id }
        return appSettings.importFromJson(jsonObject, toolIds, sections, replace, defaultEnabledByTool())
    }

    override suspend fun askWithTools(prompt: String, instanceId: String?, conversationIdOverride: String?): String {
        // Selection: explicit instance > first remote > first on-device. The simple-tool
        // allowlist works at any context size, so on-device is always eligible for fallback.
        val instances = getConfiguredServiceInstances()
        val targetInstance = instanceId?.let { id -> instances.find { it.instanceId == id } }
            ?: instances.firstOrNull { !Service.fromId(it.serviceId).isOnDevice }
            ?: instances.firstOrNull { Service.fromId(it.serviceId).isOnDevice }
            ?: return ""
        val service = Service.fromId(targetInstance.serviceId)
        val messages = listOf(History(role = History.Role.USER, content = prompt))
        val systemPrompt = getActiveSystemPrompt()
        // Use a local history to avoid polluting the current conversation's chatHistory
        val localHistory = MutableStateFlow(messages)
        // When a conversation override is set (heartbeat / scheduled tasks), bind any
        // tool calls in this run to that conversation's sandbox session via the
        // coroutine context — otherwise tool dispatch would inherit `_currentConversationId`
        // (the chat the user is viewing), routing the heartbeat's shell commands into
        // that chat's persistent bash session.
        return if (conversationIdOverride != null) {
            withContext(ConversationIdElement(conversationIdOverride)) {
                askWithService(service, messages, systemPrompt, targetInstance.instanceId, localHistory).content
            }
        } else {
            askWithService(service, messages, systemPrompt, targetInstance.instanceId, localHistory).content
        }
    }

    override suspend fun askSilently(question: String): String {
        val service = currentService()
        val firstInstance = getConfiguredServiceInstances().firstOrNull() ?: return ""
        val messages = listOf(History(role = History.Role.USER, content = question))

        if (service.isOnDevice) {
            // Throwaway history — we don't want tool-execution rows leaking into the
            // visible chatHistory for a "silent" call. LOCAL variant of the system
            // prompt so small on-device models get the right section set.
            val localPrompt = getActiveSystemPrompt(SystemPromptVariant.CHAT_LOCAL)
            return askWithLocalEngine(messages, localPrompt, firstInstance.instanceId, MutableStateFlow(messages))
        }

        val systemPrompt = getActiveSystemPrompt()
        val creds = instanceCredentials(firstInstance.instanceId, service)

        return plainChat(service, creds, messages, systemPrompt, retry = false).content
    }

    override suspend fun askSilentlyWithInstance(instanceId: String, prompt: String, timeoutMs: Long): String {
        val instance = getConfiguredServiceInstances().find { it.instanceId == instanceId }
            ?: return askSilently(prompt)
        val service = Service.fromId(instance.serviceId)
        val messages = listOf(History(role = History.Role.USER, content = prompt))

        if (service.isOnDevice) {
            return askWithLocalEngine(messages, null, instanceId, MutableStateFlow(messages))
        }

        val creds = instanceCredentials(instanceId, service)

        return plainChat(
            service = service,
            rawCredentials = creds,
            messages = messages,
            systemPrompt = null,
            requestTimeoutMs = timeoutMs.takeIf { it > 0 },
            retry = false,
        ).content
    }

    private val _hasUnreadHeartbeat = MutableStateFlow(false)
    override val hasUnreadHeartbeat: StateFlow<Boolean> = _hasUnreadHeartbeat

    override fun clearUnreadHeartbeat() {
        _hasUnreadHeartbeat.value = false
    }

    private val _openHeartbeatRequested = MutableStateFlow(false)
    override val openHeartbeatRequested: StateFlow<Boolean> = _openHeartbeatRequested

    override fun requestOpenHeartbeat() {
        _openHeartbeatRequested.value = true
    }

    override fun consumeOpenHeartbeatRequest() {
        _openHeartbeatRequested.value = false
    }

    private val _openAssistRequested = MutableStateFlow(false)
    override val openAssistRequested: StateFlow<Boolean> = _openAssistRequested

    override fun requestOpenAssist() {
        _openAssistRequested.value = true
    }

    override fun consumeOpenAssistRequest() {
        _openAssistRequested.value = false
    }

    private val _openMcpSettingsRequested = MutableStateFlow(false)
    override val openMcpSettingsRequested: StateFlow<Boolean> = _openMcpSettingsRequested

    override fun requestOpenMcpSettings() {
        _openMcpSettingsRequested.value = true
    }

    override fun consumeOpenMcpSettingsRequest() {
        _openMcpSettingsRequested.value = false
    }

    private val _openGitHubSettingsRequested = MutableStateFlow(false)
    override val openGitHubSettingsRequested: StateFlow<Boolean> = _openGitHubSettingsRequested

    override fun requestOpenGitHubSettings() {
        _openGitHubSettingsRequested.value = true
    }

    override fun consumeOpenGitHubSettingsRequest() {
        _openGitHubSettingsRequested.value = false
    }

    private val _pendingCloudAuthUri = MutableStateFlow<String?>(null)
    override val pendingCloudAuthUri: StateFlow<String?> = _pendingCloudAuthUri

    override fun requestCloudAuthCallback(uri: String) {
        _pendingCloudAuthUri.value = uri
    }

    override fun consumeCloudAuthCallback() {
        _pendingCloudAuthUri.value = null
    }

    override fun confirmToolExecution(toolCallId: String, allowOnce: Boolean, alwaysAllow: Boolean, allowSession: Boolean) {
        val pending = pendingToolExecutions[toolCallId]
        if (pending != null) {
            if (alwaysAllow) {
                toolPermissionManager.recordAlwaysAllow(pending.toolName, pending.scope)
            } else if (allowSession) {
                toolPermissionManager.recordAllowSession(pending.toolName, pending.scope)
            } else if (allowOnce) {
                toolPermissionManager.recordAllowOnce(pending.toolName, pending.scope)
            }
            pending.deferred.complete(ToolConfirmationResult(approved = true, allowOnce = allowOnce, alwaysAllow = alwaysAllow))
            pendingToolExecutions.remove(toolCallId)
        }
    }

    override fun denyToolExecution(toolCallId: String) {
        val pending = pendingToolExecutions[toolCallId]
        if (pending != null) {
            pending.deferred.complete(ToolConfirmationResult(approved = false))
            pendingToolExecutions.remove(toolCallId)
        }
    }

    private val _pendingShareText = MutableStateFlow<String?>(null)
    override val pendingShareText: StateFlow<String?> = _pendingShareText

    override fun requestOpenShare(text: String) {
        _pendingShareText.value = text
    }

    override fun consumeOpenShareRequest() {
        _pendingShareText.value = null
    }

    override suspend fun addAssistantMessage(content: String) {
        val now = Clock.System.now().toEpochMilliseconds()

        val existing = savedConversations.value.find { it.type == Conversation.TYPE_HEARTBEAT }
        val heartbeatId = existing?.id ?: getOrCreateHeartbeatConversationId()

        val newMessage = Conversation.Message(
            id = Uuid.random().toString(),
            role = "assistant",
            content = content,
            sentAt = now,
        )

        val messages = ((existing?.messages ?: emptyList()) + newMessage).takeLast(MAX_HEARTBEAT_MESSAGES)

        val conversation = Conversation(
            id = heartbeatId,
            messages = messages,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            type = Conversation.TYPE_HEARTBEAT,
        )

        _hasUnreadHeartbeat.value = true
        conversationStorage.saveConversation(conversation)
    }

    override suspend fun getOrCreateHeartbeatConversationId(): String {
        val existing = savedConversations.value.find { it.type == Conversation.TYPE_HEARTBEAT }
        if (existing != null) return existing.id
        val now = Clock.System.now().toEpochMilliseconds()
        val id = Uuid.random().toString()
        conversationStorage.saveConversation(
            Conversation(
                id = id,
                messages = emptyList(),
                createdAt = now,
                updatedAt = now,
                type = Conversation.TYPE_HEARTBEAT,
            ),
        )
        return id
    }

    private fun deriveTitle(history: List<History>): String {
        val firstUserMessage = history.firstOrNull { it.role == History.Role.USER }?.content ?: return ""
        return if (firstUserMessage.length <= 50) {
            firstUserMessage
        } else {
            val truncated = firstUserMessage.take(50)
            val lastSpace = truncated.lastIndexOf(' ')
            if (lastSpace > 20) truncated.substring(0, lastSpace) + "..." else truncated + "..."
        }
    }

    // On-device inference (LiteRT)

    override fun isLocalInferenceAvailable(): Boolean = localInferenceEngine != null

    override fun getLocalEngineState(): StateFlow<EngineState>? = localInferenceEngine?.engineState

    override fun getLocalDownloadingModelId(): StateFlow<String?>? = localInferenceEngine?.downloadingModelId

    override fun getLocalDownloadProgress(): StateFlow<Float?>? = localInferenceEngine?.downloadProgress

    override fun getLocalDownloadError(): StateFlow<DownloadError?>? = localInferenceEngine?.downloadError

    override fun getLocalDownloadedModels(): List<DownloadedModel> = localInferenceEngine?.getDownloadedModels() ?: emptyList()

    override fun getLocalAvailableModels(): List<LocalModel> = localInferenceEngine?.getAvailableModels() ?: emptyList()

    override fun getLocalImportedModels(): List<LocalModel> = localInferenceEngine?.getImportedLocalModels() ?: emptyList()

    override fun getLocalFreeSpaceBytes(): Long = localInferenceEngine?.getFreeSpaceBytes() ?: 0L

    override fun getTotalDeviceMemoryBytes(): Long = getTotalMemoryBytes()

    override fun getModelContextTokens(modelId: String): Int = appSettings.getModelContextTokens(modelId)

    override fun setModelContextTokens(modelId: String, contextTokens: Int) {
        appSettings.setModelContextTokens(modelId, contextTokens)
    }

    override suspend fun releaseLocalEngine() {
        localInferenceEngine?.release()
    }

    override fun getLocalImportingFileName(): StateFlow<String?>? = localInferenceEngine?.importingFileName

    override fun getLocalImportProgress(): StateFlow<Float?>? = localInferenceEngine?.importProgress

    override fun getLocalImportError(): StateFlow<ModelImportError?>? = localInferenceEngine?.importError

    override fun startLocalModelDownload(model: LocalModel) {
        localInferenceEngine?.startDownload(model)
    }

    override fun cancelLocalModelDownload() {
        localInferenceEngine?.cancelDownload()
    }

    override suspend fun importLocalModel(source: PlatformFile): ModelImportResult {
        val engine = localInferenceEngine
            ?: return ModelImportResult.Failure(ModelImportError.COPY_FAILED, "On-device inference not available")
        return engine.importModel(source)
    }

    override fun cancelLocalModelImport() {
        localInferenceEngine?.cancelImport()
    }

    override suspend fun deleteLocalModel(modelId: String) {
        localInferenceEngine?.deleteModel(modelId)
    }
}

/**
 * Streams assistant text into a single in-place [History] row so the chat timeline renders the
 * reply while it is still being generated.
 *
 * One instance per visible turn. [append] is called from the provider's SSE loop:
 *
 * - the first delta creates the assistant row (`sentAt` = first-token time, so the
 *   "Worked for Xs" indicator measures the real generation span);
 * - later deltas update that row's `content`, which is exactly what the timeline already keys
 *   on, so the message grows in place instead of being appended after the turn;
 * - [takeEntryId] hands the row to the authoritative final write (tool-call turn or completed
 *   answer) so it is finalized rather than duplicated;
 * - [discard] removes it when the fallback chain moves on to another provider.
 *
 * Writes are coalesced to one update per [STREAM_FLUSH_INTERVAL_MS]. `MutableStateFlow.update`
 * is atomic, so this is safe alongside tool-row writes from other coroutines.
 */
internal class StreamedAssistantRow(
    private val history: MutableStateFlow<List<History>>,
) {
    private var entryId: String? = null
    private val pending = StringBuilder()
    private var lastFlushAtMs = 0L

    /** Queues [delta] and publishes it immediately or once the coalescing window elapses. */
    fun append(delta: String) {
        if (delta.isEmpty()) return
        pending.append(delta)
        val now = Clock.System.now().toEpochMilliseconds()
        if (entryId == null || now - lastFlushAtMs >= STREAM_FLUSH_INTERVAL_MS) flush(now)
    }

    /** Publishes queued text right now — used at end of stream, before finalization. */
    fun flush() = flush(Clock.System.now().toEpochMilliseconds())

    private fun flush(now: Long) {
        if (pending.isEmpty()) return
        val chunk = pending.toString()
        pending.clear()
        lastFlushAtMs = now
        val id = entryId
        if (id == null) {
            val entry = History(
                role = History.Role.ASSISTANT,
                content = chunk,
                sentAt = now,
            )
            entryId = entry.id
            history.update { current -> current + entry }
        } else {
            history.update { current ->
                current.map { entry -> if (entry.id == id) entry.copy(content = entry.content + chunk) else entry }
            }
        }
    }

    /**
     * Flushes, detaches and returns the streamed row's id (null when nothing streamed). After
     * this call the row belongs to the final write; a later delta would start a new row.
     */
    fun takeEntryId(): String? {
        flush()
        val id = entryId
        entryId = null
        return id
    }

    /** Drops the streamed row and its queued text (another provider will answer instead). */
    fun discard() {
        pending.clear()
        val id = entryId ?: return
        entryId = null
        history.update { current -> current.filterNot { it.id == id } }
    }
}
