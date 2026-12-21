package com.dorai.ai.ui.settings

import androidx.compose.runtime.Immutable
import com.dorai.ai.data.AppLanguage
import com.dorai.ai.data.EmailAccount
import com.dorai.ai.data.EmailSyncState
import com.dorai.ai.data.HeartbeatLogEntry
import com.dorai.ai.data.MemoryEntry
import com.dorai.ai.data.RoutingMode
import com.dorai.ai.data.ScheduledTask
import com.dorai.ai.data.Service
import com.dorai.ai.data.ServiceEntry
import com.dorai.ai.data.SmsSyncState
import com.dorai.ai.inference.DownloadError
import com.dorai.ai.inference.LocalModel
import com.dorai.ai.inference.ModelImportError
import com.dorai.ai.mcp.PopularMcpServer
import com.dorai.ai.network.dtos.SponsorsResponseDto
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.skills.RegistrySkillEntry
import com.dorai.ai.skills.SkillManifest
import com.dorai.ai.voice.VoiceModelEntry
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import org.jetbrains.compose.resources.StringResource

@Immutable
data class ConfiguredServiceEntry(
    val instanceId: String,
    val service: Service,
    val connectionStatus: ConnectionStatus = ConnectionStatus.Unknown,
    val apiKey: String = "",
    val baseUrl: String = "",
    val selectedModel: SettingsModel? = null,
    val models: ImmutableList<SettingsModel> = persistentListOf(),
    val isFetchingModels: Boolean = false,
    val modelFetchError: StringResource? = null,
    val modelFetchErrorText: String? = null,
    /** OpenAI-Compatible only: when true, [customModelId] is used for chat instead of [selectedModel]. */
    val useCustomModel: Boolean = false,
    val customModelId: String = "",
    /** Custom display name for this instance (custom gateways), e.g. "My LiteLLM proxy". Blank means show the service's own name. */
    val customName: String = "",
    /** Cloudflare AI Gateway id for this instance. Blank means the account's gateway named "default" (auto-created by Cloudflare). Only surfaced for Service.CloudflareAIGateway. */
    val cloudflareGatewayId: String = "",
)

enum class ConnectionStatus {
    Unknown,
    Checking,
    Connected,
    ErrorInvalidKey,
    ErrorQuotaExhausted,
    ErrorRateLimited,
    ErrorConnectionFailed,
    ErrorLocalNetworkDenied,
    Error,
}

@Immutable
data class SettingsUiState(
    val configuredServices: ImmutableList<ConfiguredServiceEntry> = persistentListOf(),
    val expandedServiceId: String? = null,
    val availableServicesToAdd: ImmutableList<Service> = persistentListOf(),
    val tools: ImmutableList<ToolInfo> = persistentListOf(),
    val soulText: String = "",
    /** true — reopen last conversation on launch; false — start a fresh chat. */
    val isRestoreLastChatEnabled: Boolean = true,
    /** true — keep data local-only without cloud sync. */
    val isLocalOnlyStorage: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.Bengali,
    val isMemoryEnabled: Boolean = true,
    val memoryInstructions: String = "",
    val memories: ImmutableList<MemoryEntry> = persistentListOf(),
    val isSchedulingEnabled: Boolean = true,
    val scheduledTasks: ImmutableList<ScheduledTask> = persistentListOf(),
    val isDaemonEnabled: Boolean = false,
    val showDaemonToggle: Boolean = false,
    val isHeartbeatEnabled: Boolean = true,
    val heartbeatIntervalMinutes: Int = 30,
    val heartbeatActiveHoursStart: Int = 8,
    val heartbeatActiveHoursEnd: Int = 22,
    val heartbeatPrompt: String = "",
    val heartbeatLog: ImmutableList<HeartbeatLogEntry> = persistentListOf(),
    val heartbeatServiceEntries: ImmutableList<ServiceEntry> = persistentListOf(),
    val heartbeatSelectedInstanceId: String? = null,
    val isRefreshingHeartbeat: Boolean = false,
    val isEmailEnabled: Boolean = true,
    val showEmailToggle: Boolean = false,
    val emailAccounts: ImmutableList<EmailAccount> = persistentListOf(),
    val emailPollIntervalMinutes: Int = 15,
    val emailPendingCount: Int = 0,
    val emailSyncStates: ImmutableMap<String, EmailSyncState> = persistentMapOf(),
    val refreshingEmailAccountIds: ImmutableSet<String> = persistentSetOf(),
    val showSmsSection: Boolean = false,
    val isSmsEnabled: Boolean = false,
    /** True on platforms that can run a voice turn; the section is hidden elsewhere. */
    val showVoiceSection: Boolean = false,
    val isVoiceModeEnabled: Boolean = false,
    /** Models from VOICE_MODEL_CATALOG joined with their manifest state. */
    val voiceModels: ImmutableList<VoiceModelEntry> = persistentListOf(),
    val isVoiceMobileDataAllowed: Boolean = false,
    val smsPermissionGranted: Boolean = false,
    val smsPollIntervalMinutes: Int = 15,
    val smsPendingCount: Int = 0,
    val smsSyncState: SmsSyncState = SmsSyncState(),
    val isRefreshingSms: Boolean = false,
    val isSmsSendEnabled: Boolean = false,
    val smsSendPermissionGranted: Boolean = false,
    val showNotificationsSection: Boolean = false,
    val isNotificationsEnabled: Boolean = false,
    val isFirebaseAlertsEnabled: Boolean = false,
    val fcmDeviceToken: String? = null,
    val firebaseProjectId: String = "",
    val firebaseApiKey: String = "",
    val isSendingTestAlert: Boolean = false,
    val testAlertResult: Result<String?>? = null,
    val notificationListenerAccessGranted: Boolean = false,
    val notificationListenerBound: Boolean = false,
    val notificationPendingCount: Int = 0,
    val isFreeFallbackEnabled: Boolean = true,
    val uiScale: Float = 1.0f,
    val showUiScale: Boolean = false,
    val mcpServers: ImmutableList<McpServerUiState> = persistentListOf(),
    val showAddMcpServerDialog: Boolean = false,
    /**
     * Popular connector picked with (+) whose endpoint does not advertise OAuth:
     * the UI opens the manual connection screen for it instead of the OAuth flow.
     */
    val pendingManualMcpConnect: PopularMcpServer? = null,
    /** Name of the popular connector currently probing/OAuth-starting from its (+) row. */
    val connectingPopularMcpName: String? = null,
    val skills: ImmutableList<SkillManifest> = persistentListOf(),
    val showAddSkillDialog: Boolean = false,
    val isInstallingSkill: Boolean = false,
    val skillInstallError: String? = null,
    val browsableSkills: ImmutableList<RegistrySkillEntry> = persistentListOf(),
    val isBrowsingSkills: Boolean = false,
    val browseSkillsFailed: Boolean = false,
    val localAvailableModels: ImmutableList<LocalModel> = persistentListOf(),
    val localImportedModels: ImmutableList<LocalModel> = persistentListOf(),
    val totalDeviceMemoryBytes: Long = Long.MAX_VALUE,
    val localFreeSpaceBytes: Long = 0L,
    val localDownloadingModelId: String? = null,
    val localDownloadProgress: Float? = null,
    val localDownloadError: DownloadError? = null,
    val localImportingFileName: String? = null,
    val localImportProgress: Float? = null,
    val localImportError: ModelImportError? = null,
    val modelContextTokens: ImmutableMap<String, Int> = persistentMapOf(),
    val routingMode: RoutingMode = RoutingMode.MANUAL,
    val currentSponsors: ImmutableList<SponsorsResponseDto.Sponsor> = persistentListOf(),
    val pastSponsors: ImmutableList<SponsorsResponseDto.Sponsor> = persistentListOf(),
    val pendingDeletion: PendingDeletion? = null,
)

@Immutable
data class McpServerUiState(
    val id: String,
    val name: String,
    val url: String,
    val isEnabled: Boolean,
    val connectionStatus: McpConnectionStatus,
    val tools: ImmutableList<ToolInfo>,
    /** Non-null when the server carries an OAuth session (authorized); null until authorized. */
    val oauthAuthorized: Boolean = false,
)

enum class McpConnectionStatus {
    Unknown,
    Connecting,
    Connected,
    Error,
}

sealed interface PendingDeletion {
    data class Memory(val key: String) : PendingDeletion
    data class Task(val id: String) : PendingDeletion
    data class EmailAccount(val id: String) : PendingDeletion
    data class Service(val instanceId: String) : PendingDeletion
    data class McpServer(val serverId: String) : PendingDeletion
    data class Skill(val id: String) : PendingDeletion
}

sealed interface ImportResult {
    data object Success : ImportResult
    data class PartialSuccess(val errorCount: Int) : ImportResult
    data object Failure : ImportResult
}

@Immutable
data class SettingsModel(
    val id: String,
    val subtitle: String,
    val description: String? = null,
    val descriptionRes: StringResource? = null,
    val isSelected: Boolean = false,
    /** Human-readable name to display in place of [id], when the provider exposes one. */
    val displayName: String? = null,
    /** Max context window in tokens, from the API or the curated catalog. */
    val contextWindow: Long? = null,
    /** Release date as "YYYY-MM" or "YYYY-MM-DD", from the API or the curated catalog. */
    val releaseDate: String? = null,
    /** Parameter count, pre-formatted for display (e.g. "70B", "8B", "3.3B"). */
    val parameterCount: String? = null,
    /** LMArena Elo score, or null when unknown. */
    val arenaScore: Int? = null,
    /**
     * True when this model is on the provider's free tier according to the
     * curated [com.dorai.ai.data.FreeTierModels] catalog
     * (currently Ollama Cloud and OpenRouter only).
     */
    val isFreeTier: Boolean = false,
    /**
     * True when this entry was typed by the user and is not (yet) present in the
     * provider's model list. At most one manual entry is kept; retyping replaces it
     * instead of accumulating intermediate keystrokes in the picker.
     */
    val isManualEntry: Boolean = false,
)
