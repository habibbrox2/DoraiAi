package com.dorai.ai.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dorai.ai.DaemonController
import com.dorai.ai.Platform
import com.dorai.ai.currentPlatform
import com.dorai.ai.data.AppLanguage
import com.dorai.ai.data.DataRepository
import com.dorai.ai.data.ImportSection
import com.dorai.ai.data.KeylessFreeTierFallback
import com.dorai.ai.data.RoutingMode
import com.dorai.ai.data.Service
import com.dorai.ai.data.ServiceInstance
import com.dorai.ai.data.TaskScheduler
import com.dorai.ai.data.supportsAgenticFlows
import com.dorai.ai.getBackgroundDispatcher
import com.dorai.ai.httpClient
import com.dorai.ai.inference.LocalModel
import com.dorai.ai.inference.ModelImportResult
import com.dorai.ai.isEmailSupported
import com.dorai.ai.isNotificationsSupported
import com.dorai.ai.isSmsSupported
import com.dorai.ai.isVoiceSupported
import com.dorai.ai.mcp.PopularMcpServer
import com.dorai.ai.network.AnthropicInsufficientCreditsException
import com.dorai.ai.network.AnthropicInvalidApiKeyException
import com.dorai.ai.network.AnthropicOverloadedException
import com.dorai.ai.network.AnthropicRateLimitExceededException
import com.dorai.ai.network.GeminiInvalidApiKeyException
import com.dorai.ai.network.GeminiRateLimitExceededException
import com.dorai.ai.network.OpenAICompatibleConnectionException
import com.dorai.ai.network.OpenAICompatibleInvalidApiKeyException
import com.dorai.ai.network.OpenAICompatibleQuotaExhaustedException
import com.dorai.ai.network.OpenAICompatibleRateLimitExceededException
import com.dorai.ai.network.dtos.SponsorsResponseDto
import com.dorai.ai.skills.parseGitHubSkillUrl
import com.dorai.ai.tools.AppPermission
import com.dorai.ai.tools.PermissionController
import com.dorai.ai.tools.isLocalNetworkUrl
import com.dorai.ai.voice.VoiceModelEntry
import com.dorai.ai.voice.VoiceModelRepository
import com.dorai.ai.voice.VoiceModelState
import com.dorai.ai.voice.cancelVoiceDownload
import com.dorai.ai.voice.deleteVoiceModelFiles
import com.dorai.ai.voice.enqueueVoiceDownload
import com.dorai.ai.voice.isDownloadable
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.error_unknown
import dorai.composeapp.generated.resources.error_unrecognized_github_repo
import dorai.composeapp.generated.resources.settings_provider_api_key_missing
import dorai.composeapp.generated.resources.settings_provider_base_url_missing
import dorai.composeapp.generated.resources.settings_provider_models_fetch_failed
import io.github.vinceglb.filekit.PlatformFile
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SettingsViewModel(
    private val dataRepository: DataRepository,
    private val daemonController: DaemonController,
    private val notificationPermissionController: PermissionController,
    private val taskScheduler: TaskScheduler,
    private val backgroundDispatcher: CoroutineContext = getBackgroundDispatcher(),
    private val localNetworkPermissionController: PermissionController = PermissionController(AppPermission.LOCAL_NETWORK),
) : ViewModel() {

    private var connectionCheckJobs: MutableMap<String, Job> = mutableMapOf()
    private var hasCheckedInitialConnection = false
    private var pendingDeleteJob: Job? = null

    /**
     * Backlog-facing view of the pinned voice model catalog joined with its manifest.
     * The worker writes the manifest through a separate repository instance, so the UI
     * polls while a download is active rather than relying on flow push.
     */
    private val voiceModelRepository = VoiceModelRepository(
        dataRepository::getVoiceModelManifestJson,
        dataRepository::setVoiceModelManifestJson,
    )

    private fun buildFullState(): SettingsUiState = SettingsUiState(
        configuredServices = buildConfiguredServiceEntries().toImmutableList(),
        availableServicesToAdd = computeAvailableServices().toImmutableList(),
        tools = dataRepository.getToolDefinitions().toImmutableList(),
        soulText = dataRepository.getSoulText(),
        isRestoreLastChatEnabled = dataRepository.isRestoreLastChatEnabled(),
        isLocalOnlyStorage = dataRepository.isLocalOnlyStorage(),
        appLanguage = dataRepository.getAppLanguage(),
        isMemoryEnabled = dataRepository.isMemoryEnabled(),
        memoryInstructions = dataRepository.getMemoryInstructions(),
        memories = dataRepository.getMemories().toImmutableList(),
        isSchedulingEnabled = dataRepository.isSchedulingEnabled(),
        scheduledTasks = dataRepository.getScheduledTasks().toImmutableList(),
        isDaemonEnabled = dataRepository.isDaemonEnabled(),
        showDaemonToggle = currentPlatform is Platform.Mobile.Android,
        isHeartbeatEnabled = dataRepository.getHeartbeatConfig().enabled,
        heartbeatIntervalMinutes = dataRepository.getHeartbeatConfig().intervalMinutes,
        heartbeatActiveHoursStart = dataRepository.getHeartbeatConfig().activeHoursStart,
        heartbeatActiveHoursEnd = dataRepository.getHeartbeatConfig().activeHoursEnd,
        heartbeatPrompt = dataRepository.getHeartbeatPrompt(),
        heartbeatLog = dataRepository.getHeartbeatLog().toImmutableList(),
        heartbeatServiceEntries = dataRepository.getServiceEntries()
            .filter { supportsAgenticFlows(it.serviceId, it.modelId) }
            .toImmutableList(),
        heartbeatSelectedInstanceId = dataRepository.getHeartbeatInstanceId()?.takeIf { id ->
            dataRepository.getServiceEntries().any { it.instanceId == id }
        }.also { validId ->
            val savedId = dataRepository.getHeartbeatInstanceId()
            if (savedId != null && validId == null) dataRepository.setHeartbeatInstanceId(null)
        },
        isEmailEnabled = dataRepository.isEmailEnabled(),
        showEmailToggle = isEmailSupported,
        emailAccounts = dataRepository.getEmailAccounts().toImmutableList(),
        emailPollIntervalMinutes = dataRepository.getEmailPollIntervalMinutes(),
        emailPendingCount = dataRepository.getPendingEmailCount(),
        emailSyncStates = dataRepository.getEmailSyncStates().toImmutableMap(),
        showSmsSection = isSmsSupported,
        isSmsEnabled = dataRepository.isSmsEnabled(),
        showVoiceSection = isVoiceSupported,
        isVoiceModeEnabled = dataRepository.isVoiceModeEnabled(),
        voiceModels = voiceModelRepository.models.value.toImmutableList(),
        isVoiceMobileDataAllowed = dataRepository.isVoiceMobileDataAllowed(),
        smsPermissionGranted = dataRepository.hasSmsPermission(),
        smsPollIntervalMinutes = dataRepository.getSmsPollIntervalMinutes(),
        smsPendingCount = dataRepository.getPendingSmsCount(),
        smsSyncState = dataRepository.getSmsSyncState(),
        isSmsSendEnabled = dataRepository.isSmsSendEnabled(),
        smsSendPermissionGranted = dataRepository.hasSmsSendPermission(),
        showNotificationsSection = isNotificationsSupported,
        isNotificationsEnabled = dataRepository.isNotificationsEnabled(),
        isFirebaseAlertsEnabled = dataRepository.isFirebaseAlertsEnabled(),
        fcmDeviceToken = dataRepository.getFcmDeviceToken().takeIf { it.isNotBlank() },
        firebaseProjectId = dataRepository.getFirebaseProjectId(),
        firebaseApiKey = dataRepository.getFirebaseApiKey(),
        notificationListenerAccessGranted = dataRepository.isNotificationListenerAccessGranted(),
        notificationListenerBound = dataRepository.getNotificationSyncState().listenerBound,
        notificationPendingCount = dataRepository.getPendingNotificationCount(),
        isFreeFallbackEnabled = dataRepository.isFreeFallbackEnabled(),
        uiScale = dataRepository.getUiScale(),
        showUiScale = currentPlatform is Platform.Desktop,
        mcpServers = buildMcpServerEntries().toImmutableList(),
        skills = dataRepository.getInstalledSkills().toImmutableList(),
        localAvailableModels = dataRepository.getLocalAvailableModels().toImmutableList(),
        localImportedModels = dataRepository.getLocalImportedModels().toImmutableList(),
        totalDeviceMemoryBytes = dataRepository.getTotalDeviceMemoryBytes(),
        localFreeSpaceBytes = dataRepository.getLocalFreeSpaceBytes(),
        localDownloadingModelId = dataRepository.getLocalDownloadingModelId()?.value,
        localDownloadProgress = dataRepository.getLocalDownloadProgress()?.value,
        localImportingFileName = dataRepository.getLocalImportingFileName()?.value,
        localImportProgress = dataRepository.getLocalImportProgress()?.value,
        modelContextTokens = buildModelContextTokensMap(),
        routingMode = dataRepository.getRoutingMode(),
    )

    // Bound once so downstream Compose skipping works — a new SettingsActions
    // instance on every state emission would defeat it.
    val actions: SettingsActions = SettingsActions(
        onAddService = ::onAddService,
        onRemoveService = ::onRemoveService,
        onReorderServices = ::onReorderServices,
        onExpandService = ::onExpandService,
        onChangeApiKey = ::onChangeApiKey,
        onChangeBaseUrl = ::onChangeBaseUrl,
        onChangeDisplayName = ::onChangeDisplayName,
        onSelectModel = ::onSelectModel,
        onRetryFetchModels = ::onRetryFetchModels,
        onToggleUseCustomModel = ::onToggleUseCustomModel,
        onChangeCustomModelId = ::onChangeCustomModelId,
        onChangeCloudflareGatewayId = ::onChangeCloudflareGatewayId,
        onToggleTool = ::onToggleTool,
        onSaveSoul = ::onSaveSoul,
        onToggleRestoreLastChat = ::onToggleRestoreLastChat,
        onToggleLocalOnlyStorage = ::onToggleLocalOnlyStorage,
        onChangeAppLanguage = ::onChangeAppLanguage,
        onToggleMemory = ::onToggleMemory,
        onDeleteMemory = ::onDeleteMemory,
        onUpdateMemory = ::onUpdateMemory,
        onChangeMemoryInstructions = ::onChangeMemoryInstructions,
        onToggleScheduling = ::onToggleScheduling,
        onCancelTask = ::onCancelTask,
        onToggleDaemon = ::onToggleDaemon,
        onToggleHeartbeat = ::onToggleHeartbeat,
        onChangeHeartbeatInterval = ::onChangeHeartbeatInterval,
        onChangeHeartbeatActiveHours = ::onChangeHeartbeatActiveHours,
        onSaveHeartbeatPrompt = ::onSaveHeartbeatPrompt,
        onChangeHeartbeatService = ::onChangeHeartbeatService,
        onRefreshHeartbeat = ::onRefreshHeartbeat,
        onToggleEmail = ::onToggleEmail,
        onRemoveEmailAccount = ::onRemoveEmailAccount,
        onChangeEmailPollInterval = ::onChangeEmailPollInterval,
        onRefreshEmailAccount = ::onRefreshEmailAccount,
        onToggleSms = ::onToggleSms,
        onToggleVoiceMode = ::onToggleVoiceMode,
        onToggleVoiceMobileData = ::onToggleVoiceMobileData,
        onVoiceModelDownload = ::onVoiceModelDownload,
        onVoiceModelPause = ::onVoiceModelPause,
        onVoiceModelDelete = ::onVoiceModelDelete,
        onVoiceModelReDownload = ::onVoiceModelReDownload,
        onVoiceModelsTick = ::refreshVoiceModels,
        onChangeSmsPollInterval = ::onChangeSmsPollInterval,
        onRefreshSms = ::onRefreshSms,
        onToggleSmsSend = ::onToggleSmsSend,
        onToggleNotifications = ::onToggleNotifications,
        onToggleFirebaseAlerts = ::onToggleFirebaseAlerts,
        onChangeFirebaseProjectId = ::onChangeFirebaseProjectId,
        onChangeFirebaseApiKey = ::onChangeFirebaseApiKey,
        onSendTestAlert = ::onSendTestAlert,
        onOpenNotificationListenerSettings = ::onOpenNotificationListenerSettings,
        onOpenAppPermissionSettings = ::onOpenAppPermissionSettings,
        onRecheckLocalNetworkPermission = ::onRecheckLocalNetworkPermission,
        onClearPendingNotifications = ::onClearPendingNotifications,
        onToggleFreeFallback = ::onToggleFreeFallback,
        onChangeUiScale = ::onChangeUiScale,
        onAddMcpServer = ::onAddMcpServer,
        onAddMcpServerWithOAuth = ::onAddMcpServerWithOAuth,
        onRemoveMcpServer = ::onRemoveMcpServer,
        onToggleMcpServer = ::onToggleMcpServer,
        onRefreshMcpServer = ::onRefreshMcpServer,
        onShowAddMcpServerDialog = ::onShowAddMcpServerDialog,
        onAddPopularMcpServer = ::onAddPopularMcpServer,
        onConnectPopularMcpServer = ::onConnectPopularMcpServer,
        onConsumeManualMcpConnect = ::onConsumeManualMcpConnect,
        onAuthorizeMcpServer = ::onAuthorizeMcpServer,
        onRevokeMcpServerOAuth = ::onRevokeMcpServerOAuth,
        onUninstallSkill = ::onUninstallSkill,
        onShowAddSkillDialog = ::onShowAddSkillDialog,
        onInstallGitHubSkill = ::onInstallGitHubSkill,
        onInstallBrowsedSkill = ::onInstallBrowsedSkill,
        onBrowseSkills = ::browseSkillMarketplaces,
        onDownloadLocalModel = ::onDownloadLocalModel,
        onCancelLocalModelDownload = ::onCancelLocalModelDownload,
        onImportLocalModel = ::onImportLocalModel,
        onCancelLocalModelImport = ::onCancelLocalModelImport,
        onDeleteLocalModel = ::onDeleteLocalModel,
        onChangeModelContextTokens = ::onChangeModelContextTokens,
        onExportSettings = ::onExportSettings,
        onPrepareExport = ::onPrepareExport,
        onImportSettings = ::onImportSettings,
        onUndoDelete = ::onUndoDelete,
        onClearAllConversations = ::clearAllConversations,
        onChangeRoutingMode = ::onChangeRoutingMode,
    )

    private val _state = MutableStateFlow(buildFullState())

    val state = _state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _state.value,
    )

    init {
        // Voice models: keep the UI render in sync with the worker-side manifest.
        // The worker writes through its own repository instance; refresh() is pulled
        // by the UI while a download is active (VoiceSettingsSection ticks) and after
        // every user action — an unconditional polling loop here would never let a
        // test dispatcher go idle and hang the whole desktop suite.

        // Startup note: visible-entry revalidation remains active inside onScreenVisible();
        // eagerly re-running it here would interleave with per-test schedulers and destabilize
        // emission ordering across unit tests.
        // Observe download state from the engine singleton (survives activity recreation)
        val downloadingFlow = dataRepository.getLocalDownloadingModelId() ?: flowOf(null)
        val progressFlow = dataRepository.getLocalDownloadProgress() ?: flowOf(null)
        val errorFlow = dataRepository.getLocalDownloadError() ?: flowOf(null)
        viewModelScope.launch {
            combine(downloadingFlow, progressFlow, errorFlow) { modelId, progress, error ->
                Triple(modelId, progress, error)
            }.collect { (modelId, progress, error) ->
                val wasDownloading = _state.value.localDownloadingModelId != null
                _state.update {
                    it.copy(
                        localDownloadingModelId = modelId,
                        localDownloadProgress = progress,
                        localDownloadError = error,
                    )
                }
                if (modelId == null && wasDownloading) {
                    // Download finished or cancelled — refresh
                    refreshLocalModelsAfterChange()
                }
            }
        }

        val importingFlow = dataRepository.getLocalImportingFileName() ?: flowOf(null)
        val importProgressFlow = dataRepository.getLocalImportProgress() ?: flowOf(null)
        val importErrorFlow = dataRepository.getLocalImportError() ?: flowOf(null)
        viewModelScope.launch {
            combine(importingFlow, importProgressFlow, importErrorFlow) { name, progress, error ->
                Triple(name, progress, error)
            }.collect { (name, progress, error) ->
                _state.update {
                    it.copy(
                        localImportingFileName = name,
                        localImportProgress = progress,
                        localImportError = error,
                    )
                }
            }
        }
    }

    private fun refreshLocalModelsAfterChange() {
        _state.update {
            it.copy(
                localFreeSpaceBytes = dataRepository.getLocalFreeSpaceBytes(),
                localImportedModels = dataRepository.getLocalImportedModels().toImmutableList(),
                modelContextTokens = buildModelContextTokensMap(),
            )
        }
        refreshServiceList()
        _state.value.configuredServices
            .filter { it.service.isOnDevice }
            .forEach { checkConnection(it.instanceId, it.service) }
    }

    fun onScreenVisible() {
        if (!hasCheckedInitialConnection) {
            hasCheckedInitialConnection = true
            connectEnabledMcpServers()
            fetchSponsors()
        }
        // Re-validate service/MCP connection status on every visit so stale
        // statuses don't persist after the user fixes a key or network issue.
        checkAllConnections()
        // Re-read notification listener state every time the screen becomes visible:
        // the user may have toggled access in system settings while we were backgrounded.
        if (isNotificationsSupported) {
            _state.update {
                it.copy(
                    notificationListenerAccessGranted = dataRepository.isNotificationListenerAccessGranted(),
                    notificationListenerBound = dataRepository.getNotificationSyncState().listenerBound,
                    notificationPendingCount = dataRepository.getPendingNotificationCount(),
                )
            }
        }
    }

    private fun fetchSponsors() {
        viewModelScope.launch(backgroundDispatcher) {
            try {
                val client = httpClient {
                    install(ContentNegotiation) {
                        json(Json { ignoreUnknownKeys = true })
                    }
                }
                val response = client.get("https://ghs.vercel.app/v3/sponsors/habibbrox2")
                if (response.status.isSuccess()) {
                    val dto = response.body<SponsorsResponseDto>()
                    _state.update {
                        it.copy(
                            currentSponsors = dto.sponsors.current.toImmutableList(),
                            pastSponsors = dto.sponsors.past.toImmutableList(),
                        )
                    }
                }
            } catch (_: Exception) {
                // Silently ignore - sponsors are non-critical
            }
        }
    }

    private fun restoredConnectionStatusFor(instance: ServiceInstance): ConnectionStatus {
        val service = Service.fromId(instance.serviceId)
        // Free auto-service is always available.
        if (service == Service.Free) return ConnectionStatus.Connected
        // Credential-blank or empty-endpoint instances should not claim a stale result.
        if (service.requiresApiKey && dataRepository.getInstanceApiKey(instance.instanceId).isBlank()) return ConnectionStatus.Unknown
        if (service is Service.OpenAICompatible && dataRepository.getInstanceBaseUrlRaw(instance.instanceId).isBlank()) return ConnectionStatus.Unknown
        if (service.isOnDevice && dataRepository.getLocalDownloadedModels().isEmpty()) return ConnectionStatus.Unknown
        val raw = dataRepository.getInstanceConnectionStatus(instance.instanceId)
        if (raw.isBlank()) return ConnectionStatus.Unknown
        return decodeConnectionStatus(raw)
    }

    private fun decodeConnectionStatus(raw: String): ConnectionStatus = ConnectionStatus.entries
        .firstOrNull { it.name == raw }
        ?: ConnectionStatus.Unknown

    private fun buildConfiguredServiceEntries(): List<ConfiguredServiceEntry> = dataRepository.getConfiguredServiceInstances().map { instance ->
        val service = Service.fromId(instance.serviceId)
        val models = dataRepository.getInstanceModels(instance.instanceId, service).value
        ConfiguredServiceEntry(
            instanceId = instance.instanceId,
            service = service,
            apiKey = dataRepository.getInstanceApiKey(instance.instanceId),
            baseUrl = dataRepository.getInstanceBaseUrl(instance.instanceId, service),
            selectedModel = models.firstOrNull { it.isSelected },
            models = models.toImmutableList(),
            useCustomModel = dataRepository.getInstanceUseCustomModel(instance.instanceId),
            customModelId = dataRepository.getInstanceCustomModelId(instance.instanceId),
            customName = dataRepository.getInstanceCustomName(instance.instanceId),
            cloudflareGatewayId = dataRepository.getInstanceCloudflareGatewayId(instance.instanceId),
            connectionStatus = restoredConnectionStatusFor(instance),
        )
    }

    private fun computeAvailableServices(): List<Service> {
        // Allow all non-Free services (multiple instances of same type are allowed)
        // Pin OpenAI-Compatible and LiteRT (Local Model) to the top, then the featured Atlas Cloud
        // provider, then sort the rest alphabetically
        // Hide on-device services on platforms that don't support them
        return Service.all
            .filter { it != Service.Free }
            .filterNot { KeylessFreeTierFallback.isInternalService(it) }
            .filter { !it.isOnDevice || dataRepository.isLocalInferenceAvailable() }
            .sortedWith(
                compareBy<Service> {
                    when {
                        it is Service.OpenAICompatible || it.isOnDevice -> 0
                        it is Service.AtlasCloud -> 1
                        else -> 2
                    }
                }.thenBy { it.displayName },
            )
    }

    private fun refreshServiceList() {
        _state.update { current ->
            val existingEntries = current.configuredServices.associateBy { it.instanceId }
            val newEntries = buildConfiguredServiceEntries().map { entry ->
                val existing = existingEntries[entry.instanceId]
                if (existing != null) {
                    entry.copy(
                        connectionStatus = existing.connectionStatus,
                        isFetchingModels = existing.isFetchingModels,
                        modelFetchError = existing.modelFetchError,
                    )
                } else {
                    entry
                }
            }
            current.copy(
                configuredServices = newEntries.toImmutableList(),
                availableServicesToAdd = computeAvailableServices().toImmutableList(),
            )
        }
    }

    private fun onAddService(service: Service) {
        val instance = dataRepository.addConfiguredService(service.id)
        refreshServiceList()
        _state.update { it.copy(expandedServiceId = instance.instanceId) }
        checkConnection(instance.instanceId, service)
    }

    private fun onRemoveService(instanceId: String) {
        commitPendingDeletion()
        _state.update {
            it.copy(
                expandedServiceId = if (it.expandedServiceId == instanceId) null else it.expandedServiceId,
                pendingDeletion = PendingDeletion.Service(instanceId),
            )
        }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.Service(instanceId))
        }
    }

    private fun onReorderServices(orderedIds: List<String>) {
        dataRepository.reorderConfiguredServices(orderedIds)
        refreshServiceList()
    }

    private fun onExpandService(instanceId: String?) {
        _state.update { it.copy(expandedServiceId = instanceId) }
        if (instanceId != null) {
            refreshInstanceModels(instanceId)
        }
    }

    private fun refreshInstanceModels(instanceId: String) {
        val entry = _state.value.configuredServices.find { it.instanceId == instanceId } ?: return
        val models = dataRepository.getInstanceModels(instanceId, entry.service).value
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) {
                        e.copy(
                            models = models.toImmutableList(),
                            selectedModel = models.firstOrNull { it.isSelected },
                            useCustomModel = dataRepository.getInstanceUseCustomModel(instanceId),
                        )
                    } else {
                        e
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onChangeApiKey(instanceId: String, apiKey: String) {
        val entry = _state.value.configuredServices.find { it.instanceId == instanceId } ?: return
        dataRepository.updateInstanceApiKey(instanceId, apiKey)
        dataRepository.clearInstanceModels(instanceId, entry.service)
        dataRepository.clearInstanceConnectionStatus(instanceId)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) {
                        e.copy(
                            apiKey = apiKey,
                            connectionStatus = ConnectionStatus.Unknown,
                            isFetchingModels = false,
                            modelFetchError = null,
                            modelFetchErrorText = null,
                            // The old provider's list no longer applies to the new
                            // credentials — don't keep showing it while re-validating.
                            models = persistentListOf(),
                            selectedModel = null,
                        )
                    } else {
                        e
                    }
                }.toImmutableList(),
            )
        }
        checkConnectionDebounced(instanceId, entry.service)
    }

    private fun onChangeDisplayName(instanceId: String, name: String) {
        dataRepository.updateInstanceCustomName(instanceId, name)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) {
                        e.copy(customName = name)
                    } else {
                        e
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onChangeCloudflareGatewayId(instanceId: String, gatewayId: String) {
        // Changing the gateway only changes which gateway routes the (unchanged) account
        // Workers AI models — the model list is the same, so no re-fetch or connection reset.
        dataRepository.updateInstanceCloudflareGatewayId(instanceId, gatewayId)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) {
                        e.copy(cloudflareGatewayId = gatewayId.trim())
                    } else {
                        e
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onChangeBaseUrl(instanceId: String, baseUrl: String) {
        val entry = _state.value.configuredServices.find { it.instanceId == instanceId } ?: return
        dataRepository.updateInstanceBaseUrl(instanceId, baseUrl)
        dataRepository.clearInstanceModels(instanceId, entry.service)
        dataRepository.clearInstanceConnectionStatus(instanceId)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) {
                        e.copy(
                            baseUrl = baseUrl,
                            connectionStatus = ConnectionStatus.Unknown,
                            isFetchingModels = false,
                            modelFetchError = null,
                            modelFetchErrorText = null,
                            // A different endpoint means a different provider behind it —
                            // the previous model list/selection is not applicable.
                            models = persistentListOf(),
                            selectedModel = null,
                        )
                    } else {
                        e
                    }
                }.toImmutableList(),
            )
        }
        checkConnectionDebounced(instanceId, entry.service)
    }

    private fun onSelectModel(instanceId: String, modelId: String) {
        val entry = _state.value.configuredServices.find { it.instanceId == instanceId } ?: return
        // A custom model id overrides the list selection (see getInstanceEffectiveModelId),
        // so picking from the list has to switch that off — mirroring ChatViewModel.selectModel.
        if (entry.useCustomModel) {
            dataRepository.updateInstanceUseCustomModel(instanceId, false)
        }
        dataRepository.updateInstanceSelectedModel(instanceId, entry.service, modelId)
        refreshInstanceModels(instanceId)
    }

    private fun onRetryFetchModels(instanceId: String) {
        val entry = _state.value.configuredServices.find { it.instanceId == instanceId } ?: return
        checkConnection(instanceId, entry.service)
    }

    private fun updateModelFetchState(
        instanceId: String,
        isFetching: Boolean,
        error: StringResource? = null,
        errorText: String? = null,
    ) {
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { entry ->
                    if (entry.instanceId == instanceId) {
                        entry.copy(
                            isFetchingModels = isFetching,
                            modelFetchError = error,
                            modelFetchErrorText = errorText,
                        )
                    } else {
                        entry
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onToggleUseCustomModel(instanceId: String, useCustom: Boolean) {
        dataRepository.updateInstanceUseCustomModel(instanceId, useCustom)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId != instanceId) {
                        e
                    } else {
                        e.copy(
                            useCustomModel = useCustom,
                            customModelId = dataRepository.getInstanceCustomModelId(instanceId),
                        )
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onChangeCustomModelId(instanceId: String, modelId: String) {
        dataRepository.updateInstanceCustomModelId(instanceId, modelId)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { e ->
                    if (e.instanceId == instanceId) e.copy(customModelId = modelId) else e
                }.toImmutableList(),
            )
        }
    }

    private fun onSaveSoul(text: String) {
        dataRepository.setSoulText(text)
        _state.update { it.copy(soulText = text) }
    }

    private fun onToggleRestoreLastChat(enabled: Boolean) {
        dataRepository.setRestoreLastChatEnabled(enabled)
        _state.update { it.copy(isRestoreLastChatEnabled = enabled) }
    }

    private fun onToggleLocalOnlyStorage(enabled: Boolean) {
        dataRepository.setLocalOnlyStorage(enabled)
        _state.update { it.copy(isLocalOnlyStorage = enabled) }
    }

    private fun onChangeAppLanguage(language: AppLanguage) {
        dataRepository.setAppLanguage(language)
        _state.update { it.copy(appLanguage = language) }
    }

    private fun onChangeRoutingMode(mode: RoutingMode) {
        dataRepository.setRoutingMode(mode)
        _state.update { it.copy(routingMode = mode) }
    }

    private fun onToggleMemory(enabled: Boolean) {
        dataRepository.setMemoryEnabled(enabled)
        _state.update { it.copy(isMemoryEnabled = enabled) }
    }

    private fun onChangeMemoryInstructions(instructions: String) {
        dataRepository.setMemoryInstructions(instructions)
        _state.update { it.copy(memoryInstructions = instructions) }
    }

    private fun onDeleteMemory(key: String) {
        commitPendingDeletion()
        _state.update { it.copy(pendingDeletion = PendingDeletion.Memory(key)) }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.Memory(key))
        }
    }

    private fun onUpdateMemory(key: String, content: String) {
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.updateMemoryContent(key, content)
            _state.update { it.copy(memories = dataRepository.getMemories().toImmutableList()) }
        }
    }

    private fun onToggleScheduling(enabled: Boolean) {
        dataRepository.setSchedulingEnabled(enabled)
        _state.update { it.copy(isSchedulingEnabled = enabled) }
    }

    private fun onCancelTask(id: String) {
        commitPendingDeletion()
        _state.update { it.copy(pendingDeletion = PendingDeletion.Task(id)) }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.Task(id))
        }
    }

    private fun onToggleDaemon(enabled: Boolean) {
        dataRepository.setDaemonEnabled(enabled)
        if (enabled) {
            viewModelScope.launch { notificationPermissionController.requestPermission() }
            daemonController.start()
        } else {
            daemonController.stop()
        }
        _state.update { it.copy(isDaemonEnabled = enabled) }
    }

    private fun onToggleHeartbeat(enabled: Boolean) {
        dataRepository.setHeartbeatEnabled(enabled)
        _state.update { it.copy(isHeartbeatEnabled = enabled) }
    }

    private fun onChangeHeartbeatInterval(minutes: Int) {
        dataRepository.setHeartbeatIntervalMinutes(minutes)
        _state.update { it.copy(heartbeatIntervalMinutes = minutes) }
    }

    private fun onChangeHeartbeatActiveHours(start: Int, end: Int) {
        dataRepository.setHeartbeatActiveHours(start, end)
        _state.update { it.copy(heartbeatActiveHoursStart = start, heartbeatActiveHoursEnd = end) }
    }

    private fun onSaveHeartbeatPrompt(text: String) {
        dataRepository.setHeartbeatPrompt(text)
        _state.update { it.copy(heartbeatPrompt = text) }
    }

    private fun onChangeHeartbeatService(instanceId: String?) {
        dataRepository.setHeartbeatInstanceId(instanceId)
        _state.update { it.copy(heartbeatSelectedInstanceId = instanceId) }
    }

    private fun onRefreshHeartbeat() {
        if (_state.value.isRefreshingHeartbeat) return
        _state.update { it.copy(isRefreshingHeartbeat = true) }
        viewModelScope.launch(backgroundDispatcher) {
            taskScheduler.triggerHeartbeatNow()
            _state.update {
                it.copy(
                    isRefreshingHeartbeat = false,
                    heartbeatLog = dataRepository.getHeartbeatLog().toImmutableList(),
                )
            }
        }
    }

    private fun onToggleEmail(enabled: Boolean) {
        dataRepository.setEmailEnabled(enabled)
        _state.update { it.copy(isEmailEnabled = enabled) }
    }

    private fun onRemoveEmailAccount(id: String) {
        commitPendingDeletion()
        _state.update { it.copy(pendingDeletion = PendingDeletion.EmailAccount(id)) }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.EmailAccount(id))
        }
    }

    private fun onChangeEmailPollInterval(minutes: Int) {
        dataRepository.setEmailPollIntervalMinutes(minutes)
        _state.update { it.copy(emailPollIntervalMinutes = minutes) }
    }

    private fun onRefreshEmailAccount(id: String) {
        if (id in _state.value.refreshingEmailAccountIds) return
        _state.update { it.copy(refreshingEmailAccountIds = (it.refreshingEmailAccountIds + id).toPersistentSet()) }
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.pollEmailAccount(id)
            _state.update {
                it.copy(
                    refreshingEmailAccountIds = (it.refreshingEmailAccountIds - id).toPersistentSet(),
                    emailSyncStates = dataRepository.getEmailSyncStates().toImmutableMap(),
                    emailPendingCount = dataRepository.getPendingEmailCount(),
                )
            }
        }
    }

    private fun onToggleSms(enabled: Boolean) {
        if (enabled && !dataRepository.hasSmsPermission()) {
            // Permission prompts must run on the main thread; keep only the I/O
            // work below on the background dispatcher.
            viewModelScope.launch {
                val granted = dataRepository.requestSmsPermission()
                _state.update { it.copy(smsPermissionGranted = granted, isSmsEnabled = granted) }
                if (granted) {
                    viewModelScope.launch(backgroundDispatcher) {
                        dataRepository.setSmsEnabled(true)
                        // First poll seeds lastSeenId to the current inbox max, so the AI
                        // isn't drowned in historical messages on opt-in.
                        dataRepository.pollSms()
                        _state.update {
                            it.copy(
                                smsSyncState = dataRepository.getSmsSyncState(),
                                smsPendingCount = dataRepository.getPendingSmsCount(),
                            )
                        }
                    }
                }
            }
        } else {
            dataRepository.setSmsEnabled(enabled)
            _state.update { it.copy(isSmsEnabled = enabled) }
        }
    }

    private fun onChangeSmsPollInterval(minutes: Int) {
        dataRepository.setSmsPollIntervalMinutes(minutes)
        _state.update { it.copy(smsPollIntervalMinutes = minutes) }
    }

    /**
     * Voice Mode is a plain user toggle: the microphone permission is requested later,
     * when a voice turn actually starts, not here.
     */
    private fun onToggleVoiceMode(enabled: Boolean) {
        dataRepository.setVoiceModeEnabled(enabled)
        _state.update { it.copy(isVoiceModeEnabled = enabled) }
    }

    private fun onToggleVoiceMobileData(enabled: Boolean) {
        dataRepository.setVoiceMobileDataAllowed(enabled)
        _state.update { it.copy(isVoiceMobileDataAllowed = enabled) }
    }

    private fun onVoiceModelDownload(modelId: String) {
        val entry = voiceModelRepository.entry(modelId) ?: return
        if (!entry.model.isDownloadable()) return
        // Platforms without a real downloader (desktop/iOS/Wasm) return false; JVM host
        // tests have no Android Context so the actual throws — treat both as "cannot
        // download" and keep the entry ABSENT so no phantom Pause button appears.
        val queued = runCatching { enqueueVoiceDownload(modelId, dataRepository.isVoiceMobileDataAllowed()) }.getOrDefault(false)
        if (queued) {
            // The worker only records its first DOWNLOADING write after ~1 MB (or when a
            // constraint like the default Wi-Fi-only network is unmet, not at all for a
            // while). Mark it here so the row offers Pause immediately instead of looking
            // like the Download button did nothing.
            voiceModelRepository.setModelState(modelId, VoiceModelState.DOWNLOADING, downloadedBytes = 0L)
        }
        refreshVoiceModels()
    }

    private fun onVoiceModelPause(modelId: String) {
        cancelVoiceDownload(modelId)
        refreshVoiceModels()
    }

    private fun onVoiceModelDelete(modelId: String) {
        deleteVoiceModelFiles(modelId)
        refreshVoiceModels()
    }

    private fun onVoiceModelReDownload(modelId: String) {
        val allowed = dataRepository.isVoiceMobileDataAllowed()
        deleteVoiceModelFiles(modelId)
        if (enqueueVoiceDownload(modelId, allowed)) {
            // Delete removed the manifest row, so the queued DOWNLOADING state must be
            // re-established here as well (same reason as onVoiceModelDownload).
            voiceModelRepository.setModelState(modelId, VoiceModelState.DOWNLOADING, downloadedBytes = 0L)
        }
        refreshVoiceModels()
    }

    /**
     * Re-reads the manifest and pushes the joined view into the UI state. Called
     * after every user action and, while a download is running, on a one-second
     * tick driven from the UI layer — never from an unbounded loop in this
     * ViewModel, which would keep test dispatchers busy forever.
     */
    private fun refreshVoiceModels() {
        voiceModelRepository.refresh()
        _state.update { it.copy(voiceModels = voiceModelRepository.models.value.toImmutableList()) }
    }

    private fun onRefreshSms() {
        if (_state.value.isRefreshingSms) return
        _state.update { it.copy(isRefreshingSms = true) }
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.pollSms()
            _state.update {
                it.copy(
                    isRefreshingSms = false,
                    smsSyncState = dataRepository.getSmsSyncState(),
                    smsPendingCount = dataRepository.getPendingSmsCount(),
                    smsPermissionGranted = dataRepository.hasSmsPermission(),
                )
            }
        }
    }

    private fun onToggleSmsSend(enabled: Boolean) {
        if (enabled && !dataRepository.hasSmsSendPermission()) {
            // Permission prompts must run on the main thread; keep only the I/O
            // work below on the background dispatcher.
            viewModelScope.launch {
                val granted = dataRepository.requestSmsSendPermission()
                _state.update { it.copy(smsSendPermissionGranted = granted, isSmsSendEnabled = granted) }
                if (granted) {
                    viewModelScope.launch(backgroundDispatcher) {
                        dataRepository.setSmsSendEnabled(true)
                    }
                }
            }
        } else {
            dataRepository.setSmsSendEnabled(enabled)
            _state.update { it.copy(isSmsSendEnabled = enabled) }
        }
    }

    private fun onToggleNotifications(enabled: Boolean) {
        // Listener access is granted via system Settings, not a runtime permission
        // dialog. Set the toggle, then if access is missing, deep-link the user out
        // so they can enable DORAI AI there. The toggle reflects the user's *intent*; the
        // listener still drops everything until access is granted.
        dataRepository.setNotificationsEnabled(enabled)
        _state.update {
            it.copy(
                isNotificationsEnabled = enabled,
                notificationListenerAccessGranted = dataRepository.isNotificationListenerAccessGranted(),
            )
        }
        if (enabled && !dataRepository.isNotificationListenerAccessGranted()) {
            dataRepository.openNotificationListenerSettings()
        }
    }

    private fun onToggleFirebaseAlerts(enabled: Boolean) {
        dataRepository.setFirebaseAlertsEnabled(enabled)
        _state.update { it.copy(isFirebaseAlertsEnabled = enabled, testAlertResult = null) }
    }

    private fun onChangeFirebaseProjectId(id: String) {
        dataRepository.setFirebaseProjectId(id)
        _state.update { it.copy(firebaseProjectId = id) }
    }

    private fun onChangeFirebaseApiKey(key: String) {
        dataRepository.setFirebaseApiKey(key)
        _state.update { it.copy(firebaseApiKey = key) }
    }

    private fun onSendTestAlert() {
        if (_state.value.isSendingTestAlert) return
        _state.update { it.copy(isSendingTestAlert = true, testAlertResult = null) }
        viewModelScope.launch(backgroundDispatcher) {
            val result = dataRepository.sendTestFirebaseAlert()
            _state.update { it.copy(isSendingTestAlert = false, testAlertResult = result) }
        }
    }

    private fun onOpenNotificationListenerSettings() {
        dataRepository.openNotificationListenerSettings()
    }

    private fun onOpenAppPermissionSettings() {
        localNetworkPermissionController.openAppSettings()
    }

    /**
     * Called when the app resumes while a connection sits in the local-network-denied state.
     * Re-validates only if the permission is now granted — never re-prompts, so a user who
     * denied and stayed on the screen isn't nagged with another dialog.
     */
    private fun onRecheckLocalNetworkPermission(instanceId: String) {
        if (!localNetworkPermissionController.hasPermission()) return
        val instance = dataRepository.getConfiguredServiceInstances().firstOrNull { it.instanceId == instanceId } ?: return
        validateConnectionWithStatus(instanceId, Service.fromId(instance.serviceId))
    }

    private fun onClearPendingNotifications() {
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.clearPendingNotifications()
            _state.update { it.copy(notificationPendingCount = 0) }
        }
    }

    private fun onToggleFreeFallback(enabled: Boolean) {
        dataRepository.setFreeFallbackEnabled(enabled)
        _state.update { it.copy(isFreeFallbackEnabled = enabled) }
    }

    private fun onDownloadLocalModel(model: LocalModel) {
        if (_state.value.localImportingFileName != null) return
        dataRepository.startLocalModelDownload(model)
    }

    private fun onCancelLocalModelDownload() {
        dataRepository.cancelLocalModelDownload()
    }

    private fun onImportLocalModel(file: PlatformFile) {
        if (_state.value.localDownloadingModelId != null || _state.value.localImportingFileName != null) return
        viewModelScope.launch(backgroundDispatcher) {
            when (val result = dataRepository.importLocalModel(file)) {
                is ModelImportResult.Success -> {
                    // Auto-select the imported model on every LiteRT instance.
                    _state.value.configuredServices
                        .filter { it.service.isOnDevice }
                        .forEach { entry ->
                            dataRepository.updateInstanceSelectedModel(
                                entry.instanceId,
                                entry.service,
                                result.modelId,
                            )
                        }
                    refreshLocalModelsAfterChange()
                }

                is ModelImportResult.Failure -> {
                    // importError flow already updated by the engine
                    _state.update { it.copy(localFreeSpaceBytes = dataRepository.getLocalFreeSpaceBytes()) }
                }
            }
        }
    }

    private fun onCancelLocalModelImport() {
        dataRepository.cancelLocalModelImport()
    }

    private fun onChangeModelContextTokens(modelId: String, contextTokens: Int) {
        if (_state.value.modelContextTokens[modelId] == contextTokens) return
        dataRepository.setModelContextTokens(modelId, contextTokens)
        _state.update {
            it.copy(modelContextTokens = it.modelContextTokens.toMutableMap().apply { put(modelId, contextTokens) }.toImmutableMap())
        }
        // Release engine so the next message re-initializes with the new context size
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.releaseLocalEngine()
        }
    }

    private fun buildModelContextTokensMap(): ImmutableMap<String, Int> {
        val models = dataRepository.getLocalAvailableModels() + dataRepository.getLocalImportedModels()
        return models.associate { model ->
            val stored = dataRepository.getModelContextTokens(model.id)
            model.id to if (stored > 0) stored else model.defaultContextTokens
        }.toImmutableMap()
    }

    private fun onDeleteLocalModel(modelId: String) {
        viewModelScope.launch(backgroundDispatcher) {
            dataRepository.deleteLocalModel(modelId)
            refreshLocalModelsAfterChange()
        }
    }

    private fun onChangeUiScale(scale: Float) {
        dataRepository.setUiScale(scale)
        _state.update { it.copy(uiScale = scale) }
    }

    private fun onExportSettings(sections: Set<ImportSection>): String = dataRepository.exportSettingsToJson(sections)

    private fun onPrepareExport(): Map<ImportSection, String?> = dataRepository.getExportPreview()

    private fun onImportSettings(bytes: ByteArray, sections: Set<ImportSection>, replace: Boolean): ImportResult = try {
        val errors = dataRepository.importSettingsFromJson(bytes.decodeToString(), sections, replace)
        // Import writes conversations to settings, but the chat list reads them from
        // ConversationStorage's in-memory flow — refresh it so imported chats appear
        // without an app restart.
        dataRepository.loadConversations()
        _state.value = buildFullState()
        checkAllConnections()
        connectEnabledMcpServers()
        if (errors == 0) ImportResult.Success else ImportResult.PartialSuccess(errors)
    } catch (_: Exception) {
        ImportResult.Failure
    }

    private fun onToggleTool(toolId: String, enabled: Boolean) {
        dataRepository.setToolEnabled(toolId, enabled)
        _state.update { state ->
            state.copy(
                tools = state.tools.map { tool ->
                    if (tool.id == toolId) tool.copy(isEnabled = enabled) else tool
                }.toImmutableList(),
                mcpServers = state.mcpServers.map { server ->
                    server.copy(
                        tools = server.tools.map { tool ->
                            if (tool.id == toolId) tool.copy(isEnabled = enabled) else tool
                        }.toImmutableList(),
                    )
                }.toImmutableList(),
            )
        }
    }

    // MCP server management
    private fun buildMcpServerEntries(): List<McpServerUiState> = dataRepository.getMcpServers().map { config ->
        McpServerUiState(
            id = config.id,
            name = config.name,
            url = config.url,
            isEnabled = config.isEnabled,
            connectionStatus = if (dataRepository.isMcpServerConnected(config.id)) {
                McpConnectionStatus.Connected
            } else {
                McpConnectionStatus.Unknown
            },
            tools = dataRepository.getMcpToolsForServer(config.id).toImmutableList(),
            oauthAuthorized = config.oauth != null,
        )
    }

    private fun refreshMcpServers() {
        _state.update { current ->
            val existingStatuses = current.mcpServers.associate { it.id to it.connectionStatus }
            current.copy(
                mcpServers = buildMcpServerEntries().map { entry ->
                    val preservedStatus = existingStatuses[entry.id]
                    // Only preserve transient statuses (Connecting/Error) — derive Connected/Unknown from actual state
                    if (preservedStatus == McpConnectionStatus.Connecting || preservedStatus == McpConnectionStatus.Error) {
                        entry.copy(connectionStatus = preservedStatus)
                    } else {
                        entry
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun onAddMcpServer(name: String, url: String, headers: Map<String, String>) {
        viewModelScope.launch(backgroundDispatcher) {
            val config = dataRepository.addMcpServer(name, url, headers)
            refreshMcpServers()
            connectMcpServerWithStatus(config.id)
        }
        _state.update { it.copy(showAddMcpServerDialog = false) }
    }

    private fun onAddMcpServerWithOAuth(name: String, url: String) {
        viewModelScope.launch(backgroundDispatcher) {
            addAndAuthorize(name, url)
        }
        _state.update { it.copy(showAddMcpServerDialog = false) }
    }

    /** Adds the server, then runs its OAuth flow and connects once authorized. */
    private suspend fun addAndAuthorize(name: String, url: String) {
        val config = dataRepository.addMcpServer(name, url, emptyMap())
        refreshMcpServers()
        updateMcpConnectionStatus(config.id, McpConnectionStatus.Connecting)
        val result = dataRepository.authorizeMcpServer(config.id)
        if (result.isSuccess) {
            connectMcpServerWithStatus(config.id)
        } else {
            updateMcpConnectionStatus(config.id, McpConnectionStatus.Error)
            refreshMcpServers()
        }
    }

    /**
     * (+) on a popular connector. Auth-required entries go straight to the OAuth
     * flow when the endpoint advertises one (discovery probe); when it does not,
     * the manual connection screen is requested via [SettingsUiState.pendingManualMcpConnect].
     * No-auth entries keep the existing one-tap add.
     */
    private fun onConnectPopularMcpServer(server: PopularMcpServer) {
        if (!server.requiresAuth) {
            onAddPopularMcpServer(server)
            return
        }
        if (_state.value.connectingPopularMcpName != null) return
        _state.update { it.copy(connectingPopularMcpName = server.name) }
        viewModelScope.launch(backgroundDispatcher) {
            try {
                if (dataRepository.supportsMcpOAuth(server.url)) {
                    addAndAuthorize(server.name, server.url)
                } else {
                    _state.update { it.copy(pendingManualMcpConnect = server) }
                }
            } finally {
                _state.update { it.copy(connectingPopularMcpName = null) }
            }
        }
    }

    private fun onConsumeManualMcpConnect() {
        _state.update { it.copy(pendingManualMcpConnect = null) }
    }

    private fun onRemoveMcpServer(serverId: String) {
        commitPendingDeletion()
        _state.update { it.copy(pendingDeletion = PendingDeletion.McpServer(serverId)) }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.McpServer(serverId))
        }
    }

    private fun onToggleMcpServer(serverId: String, enabled: Boolean) {
        dataRepository.setMcpServerEnabled(serverId, enabled)
        refreshMcpServers()
        if (enabled) {
            viewModelScope.launch(backgroundDispatcher) {
                connectMcpServerWithStatus(serverId)
            }
        }
    }

    private fun onRefreshMcpServer(serverId: String) {
        viewModelScope.launch(backgroundDispatcher) {
            connectMcpServerWithStatus(serverId)
        }
    }

    private fun onShowAddMcpServerDialog(show: Boolean) {
        _state.update { it.copy(showAddMcpServerDialog = show) }
    }

    private fun onAddPopularMcpServer(server: PopularMcpServer) {
        onAddMcpServer(server.name, server.url, server.headers)
    }

    private fun onAuthorizeMcpServer(serverId: String) {
        viewModelScope.launch(backgroundDispatcher) {
            updateMcpConnectionStatus(serverId, McpConnectionStatus.Connecting)
            val result = dataRepository.authorizeMcpServer(serverId)
            if (result.isSuccess) {
                connectMcpServerWithStatus(serverId)
            } else {
                updateMcpConnectionStatus(serverId, McpConnectionStatus.Error)
                refreshMcpServers()
            }
        }
    }

    private fun onRevokeMcpServerOAuth(serverId: String) {
        dataRepository.revokeMcpServerOAuth(serverId)
        refreshMcpServers()
    }

    // Skills ---------------------------------------------------------------

    private fun refreshSkills() {
        _state.update { it.copy(skills = dataRepository.getInstalledSkills().toImmutableList()) }
    }

    private fun onUninstallSkill(id: String) {
        commitPendingDeletion()
        _state.update { it.copy(pendingDeletion = PendingDeletion.Skill(id)) }
        pendingDeleteJob = viewModelScope.launch(backgroundDispatcher) {
            delay(4.seconds)
            executeDeletion(PendingDeletion.Skill(id))
        }
    }

    private fun onShowAddSkillDialog(show: Boolean) {
        _state.update {
            it.copy(
                showAddSkillDialog = show,
                skillInstallError = null,
                // Lazily fetch the marketplaces the first time the dialog opens.
                browseSkillsFailed = if (show) it.browseSkillsFailed else false,
            )
        }
        if (show && _state.value.browsableSkills.isEmpty() && !_state.value.isBrowsingSkills) {
            browseSkillMarketplaces()
        }
    }

    private fun browseSkillMarketplaces() {
        _state.update { it.copy(isBrowsingSkills = true, browseSkillsFailed = false) }
        viewModelScope.launch(backgroundDispatcher) {
            val result = dataRepository.browseSkillMarketplaces()
            _state.update { state ->
                state.copy(
                    isBrowsingSkills = false,
                    browsableSkills = result.getOrNull().orEmpty().toImmutableList(),
                    browseSkillsFailed = result.isFailure,
                )
            }
        }
    }

    private fun onInstallGitHubSkill(input: String) {
        val source = parseGitHubSkillUrl(input)
        if (source == null) {
            viewModelScope.launch(backgroundDispatcher) {
                _state.update { it.copy(skillInstallError = getString(Res.string.error_unrecognized_github_repo)) }
            }
            return
        }
        runSkillInstall { dataRepository.installGitHubSkill(source.owner, source.repo, source.ref, source.path) }
    }

    private fun onInstallBrowsedSkill(entry: com.dorai.ai.skills.RegistrySkillEntry) {
        runSkillInstall { dataRepository.installBrowsedSkill(entry) }
    }

    private inline fun runSkillInstall(crossinline install: suspend () -> Result<com.dorai.ai.skills.SkillManifest>) {
        _state.update { it.copy(isInstallingSkill = true, skillInstallError = null) }
        viewModelScope.launch(backgroundDispatcher) {
            val result = install()
            result.fold(
                onSuccess = {
                    refreshSkills()
                    _state.update { it.copy(isInstallingSkill = false, showAddSkillDialog = false) }
                },
                onFailure = { error ->
                    val message = error.message ?: getString(Res.string.error_unknown)
                    _state.update {
                        it.copy(
                            isInstallingSkill = false,
                            skillInstallError = message,
                        )
                    }
                },
            )
        }
    }

    private suspend fun connectMcpServerWithStatus(serverId: String) {
        updateMcpConnectionStatus(serverId, McpConnectionStatus.Connecting)
        val result = dataRepository.connectMcpServer(serverId)
        if (result.isSuccess) {
            updateMcpConnectionStatus(serverId, McpConnectionStatus.Connected)
        } else {
            updateMcpConnectionStatus(serverId, McpConnectionStatus.Error)
        }
        // A connect that fails after a successful OAuth handshake still leaves a persisted
        // session on the server — rebuild so the UI shows it (revoke/re-auth) instead of a
        // stale "not authorized" state.
        refreshMcpServers()
    }

    private fun updateMcpConnectionStatus(serverId: String, status: McpConnectionStatus) {
        _state.update { state ->
            state.copy(
                mcpServers = state.mcpServers.map { entry ->
                    if (entry.id == serverId) entry.copy(connectionStatus = status) else entry
                }.toImmutableList(),
            )
        }
    }

    private fun connectEnabledMcpServers() {
        val enabledServers = _state.value.mcpServers.filter { it.isEnabled && it.connectionStatus != McpConnectionStatus.Connected }
        for (server in enabledServers) {
            viewModelScope.launch(backgroundDispatcher) {
                connectMcpServerWithStatus(server.id)
            }
        }
    }

    private fun commitPendingDeletion() {
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        val deletion = _state.value.pendingDeletion ?: return
        _state.update { it.copy(pendingDeletion = null) }
        viewModelScope.launch(backgroundDispatcher) {
            executeDeletion(deletion)
        }
    }

    private suspend fun executeDeletion(deletion: PendingDeletion) {
        when (deletion) {
            is PendingDeletion.Memory -> {
                dataRepository.deleteMemory(deletion.key)
                _state.update { it.copy(memories = dataRepository.getMemories().toImmutableList()) }
            }

            is PendingDeletion.Task -> {
                dataRepository.cancelScheduledTask(deletion.id)
                _state.update { it.copy(scheduledTasks = dataRepository.getScheduledTasks().toImmutableList()) }
            }

            is PendingDeletion.EmailAccount -> {
                dataRepository.removeEmailAccount(deletion.id)
                _state.update {
                    it.copy(
                        emailAccounts = dataRepository.getEmailAccounts().toImmutableList(),
                        emailSyncStates = dataRepository.getEmailSyncStates().toImmutableMap(),
                        emailPendingCount = dataRepository.getPendingEmailCount(),
                    )
                }
            }

            is PendingDeletion.Service -> {
                val service = _state.value.configuredServices.find { it.instanceId == deletion.instanceId }?.service
                dataRepository.removeConfiguredService(deletion.instanceId)
                // If removing the last on-device service, delete all downloaded models
                if (service?.isOnDevice == true) {
                    val hasOtherOnDevice = dataRepository.getConfiguredServiceInstances().any {
                        Service.fromId(it.serviceId).isOnDevice
                    }
                    if (!hasOtherOnDevice) {
                        dataRepository.getLocalDownloadedModels().forEach {
                            dataRepository.deleteLocalModel(it.id)
                        }
                        _state.update { it.copy(localFreeSpaceBytes = dataRepository.getLocalFreeSpaceBytes()) }
                    }
                }
                refreshServiceList()
            }

            is PendingDeletion.McpServer -> {
                dataRepository.removeMcpServer(deletion.serverId)
                refreshMcpServers()
            }

            is PendingDeletion.Skill -> {
                dataRepository.uninstallSkill(deletion.id)
                refreshSkills()
            }
        }
        // Guard against a stale async deletion clobbering a newer pending one from a rapid second Remove click.
        _state.update { state ->
            if (state.pendingDeletion == deletion) state.copy(pendingDeletion = null) else state
        }
    }

    private fun onUndoDelete() {
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        _state.update { it.copy(pendingDeletion = null) }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            // A failing delete (permissions, DB locked by the OS) must not abort the batch -
            // the remaining conversations still get a chance to be deleted.
            for (c in dataRepository.savedConversations.value.toList()) {
                try {
                    dataRepository.deleteConversation(c.id)
                } catch (e: Exception) {
                    println("SettingsViewModel: failed to delete conversation ${c.id} (${e.message?.take(120)})")
                }
            }
            runCatching { dataRepository.clearRecentChatPrompts() }
        }
    }

    override fun onCleared() {
        pendingDeleteJob?.cancel()
        pendingDeleteJob = null
        val deletion = _state.value.pendingDeletion ?: run {
            super.onCleared()
            return
        }
        _state.update { it.copy(pendingDeletion = null) }
        CoroutineScope(SupervisorJob() + backgroundDispatcher).launch {
            runCatching { executeDeletion(deletion) }
                .onFailure { println("SettingsViewModel: flushing a pending deletion on clear failed (${it.message?.take(160)})") }
        }
        super.onCleared()
    }

    private fun checkAllConnections() {
        for (entry in _state.value.configuredServices) {
            checkConnection(entry.instanceId, entry.service)
        }
    }

    private fun checkConnectionDebounced(instanceId: String, service: Service) {
        connectionCheckJobs[instanceId]?.cancel()
        connectionCheckJobs[instanceId] = viewModelScope.launch {
            delay(800.milliseconds)
            checkConnection(instanceId, service)
        }
    }

    private fun checkConnection(instanceId: String, service: Service) {
        if (service == Service.Free) {
            updateConnectionStatus(instanceId, ConnectionStatus.Connected)
            return
        }
        if (service.isOnDevice) {
            validateConnectionWithStatus(instanceId, service)
            return
        }
        if (service.requiresApiKey && dataRepository.getInstanceApiKey(instanceId).isBlank()) {
            updateConnectionStatus(instanceId, ConnectionStatus.Unknown)
            if (service.modelsUrl != null) {
                updateModelFetchState(instanceId, isFetching = false, error = Res.string.settings_provider_api_key_missing)
            }
            return
        }
        // OpenAI-compatible custom gateway with no endpoint configured yet: don't fire a request
        // at the Ollama default — tell the user to enter the endpoint's base URL instead.
        if (service is Service.OpenAICompatible && dataRepository.getInstanceBaseUrlRaw(instanceId).isBlank()) {
            updateConnectionStatus(instanceId, ConnectionStatus.Unknown)
            updateModelFetchState(instanceId, isFetching = false, error = Res.string.settings_provider_base_url_missing)
            return
        }
        validateConnectionWithStatus(instanceId, service)
    }

    private fun updateConnectionStatus(instanceId: String, status: ConnectionStatus) {
        persistTerminalConnectionStatus(instanceId, status)
        _state.update { state ->
            state.copy(
                configuredServices = state.configuredServices.map { entry ->
                    if (entry.instanceId == instanceId) {
                        entry.copy(connectionStatus = status)
                    } else {
                        entry
                    }
                }.toImmutableList(),
            )
        }
    }

    private fun persistTerminalConnectionStatus(instanceId: String, status: ConnectionStatus) {
        when (status) {
            ConnectionStatus.Checking -> Unit
            ConnectionStatus.Unknown -> dataRepository.clearInstanceConnectionStatus(instanceId)
            else -> dataRepository.setInstanceConnectionStatus(instanceId, status.name)
        }
    }

    private fun validateConnectionWithStatus(instanceId: String, service: Service) {
        updateConnectionStatus(instanceId, ConnectionStatus.Checking)
        if (service.modelsUrl != null) {
            updateModelFetchState(instanceId, isFetching = true, error = null)
        }
        // Permission prompts must run on the main thread; keep the network I/O
        // work below on the background dispatcher.
        viewModelScope.launch {
            val baseUrl = dataRepository.getInstanceBaseUrl(instanceId, service)
            if (isLocalNetworkUrl(baseUrl) && !localNetworkPermissionController.requestPermission()) {
                updateConnectionStatus(instanceId, ConnectionStatus.ErrorLocalNetworkDenied)
                // The fetch was armed above — clear it, or the card spins forever with
                // no failure surfaced.
                if (service.modelsUrl != null) {
                    updateModelFetchState(
                        instanceId,
                        isFetching = false,
                        error = null,
                    )
                }
                return@launch
            }
            viewModelScope.launch(backgroundDispatcher) {
                try {
                    dataRepository.validateConnection(service, instanceId)
                    if (service.isOnDevice && dataRepository.getLocalDownloadedModels().isEmpty()) {
                        updateConnectionStatus(instanceId, ConnectionStatus.Unknown)
                    } else {
                        updateConnectionStatus(instanceId, ConnectionStatus.Connected)
                    }
                    if (service.modelsUrl != null) {
                        updateModelFetchState(instanceId, isFetching = false, error = null)
                    }
                    refreshInstanceModels(instanceId)
                } catch (e: Exception) {
                    val status = when (e) {
                        is OpenAICompatibleInvalidApiKeyException, is GeminiInvalidApiKeyException, is AnthropicInvalidApiKeyException ->
                            ConnectionStatus.ErrorInvalidKey

                        is OpenAICompatibleQuotaExhaustedException, is AnthropicInsufficientCreditsException ->
                            ConnectionStatus.ErrorQuotaExhausted

                        is OpenAICompatibleRateLimitExceededException, is GeminiRateLimitExceededException, is AnthropicRateLimitExceededException ->
                            ConnectionStatus.ErrorRateLimited

                        is AnthropicOverloadedException ->
                            ConnectionStatus.Error

                        is OpenAICompatibleConnectionException ->
                            ConnectionStatus.ErrorConnectionFailed

                        else -> ConnectionStatus.Error
                    }
                    updateConnectionStatus(instanceId, status)
                    if (service.modelsUrl != null) {
                        updateModelFetchState(
                            instanceId,
                            isFetching = false,
                            error = Res.string.settings_provider_models_fetch_failed,
                            errorText = e.message?.takeIf { it.isNotBlank() },
                        )
                    }
                }
            }
        }
    }
}
