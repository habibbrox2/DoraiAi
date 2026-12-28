package com.dorai.ai.screenshots

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.dorai.ai.data.Service
import com.dorai.ai.mcp.popularMcpServers
import com.dorai.ai.theme.data.ThemePalette
import com.dorai.ai.theme.data.ThemePresets
import com.dorai.ai.theme.engine.DoraiTheme
import com.dorai.ai.ui.adaptive.DoraiAdaptiveScaffold
import com.dorai.ai.ui.adaptive.DoraiDestination
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.adaptive.calculateDoraiWindowWidthClass
import com.dorai.ai.ui.chat.DoraiChatScreen
import com.dorai.ai.ui.home.DoraiHomeScreen
import com.dorai.ai.ui.home.HomeChatSummary
import com.dorai.ai.ui.home.HomeProjectSummary
import com.dorai.ai.ui.home.HomeUiState
import com.dorai.ai.ui.settings.ConfiguredServiceEntry
import com.dorai.ai.ui.settings.ConnectionStatus
import com.dorai.ai.ui.settings.DoraiSettingsScreen
import com.dorai.ai.ui.settings.McpConnectionStatus
import com.dorai.ai.ui.settings.McpServerUiState
import com.dorai.ai.ui.settings.NewMcpConnectionContent
import com.dorai.ai.ui.settings.SettingsActions
import com.dorai.ai.ui.settings.SettingsCategory
import com.dorai.ai.ui.settings.SettingsModel
import com.dorai.ai.ui.settings.SettingsUiState
import com.dorai.ai.ui.workspace.DoraiWorkspaceScreen
import com.dorai.ai.ui.workspace.ProjectFile
import com.dorai.ai.ui.workspace.WorkspaceProjectItem
import com.dorai.ai.ui.workspace.WorkspaceProjectsExplorer
import com.dorai.ai.voice.VOICE_MODEL_CATALOG
import com.dorai.ai.voice.VoiceModelEntry
import com.dorai.ai.voice.VoiceModelState
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.setResourceReaderAndroidContext
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * Paparazzi screenshot test suite for all DORAI AI UI v2 screens and components.
 * Captures both phone (Compact, Pixel 9a) and tablet (Expanded/Large, Pixel Tablet)
 * layouts using the prototype's signature OG Shine theme and full adaptive scaffold.
 */
@OptIn(ExperimentalResourceApi::class)
class DoraiUiV2ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_9A.copy(softButtons = false),
        showSystemUi = true,
        maxPercentDifference = 0.1,
    )

    @Before
    fun setup() {
        setResourceReaderAndroidContext(paparazzi.context)
    }

    // -------------------------------------------------------------------------
    // 1. Home / Dashboard Screen
    // -------------------------------------------------------------------------

    @Test
    fun home_compact_ogshine() = snap(
        destination = DoraiDestination.Home,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiHomeScreen(
            state = sampleHomeState(),
            onNavigateToChat = {},
            onNavigateToWorkspace = {},
            onOpenConversation = {},
            onOpenModels = {},
            onStartSandbox = {},
            onCancelSandbox = {},
        )
    }

    @Test
    fun home_compact_light() = snap(
        destination = DoraiDestination.Home,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.light,
    ) {
        DoraiHomeScreen(
            state = sampleHomeState(),
            onNavigateToChat = {},
            onNavigateToWorkspace = {},
            onOpenConversation = {},
            onOpenModels = {},
            onStartSandbox = {},
            onCancelSandbox = {},
        )
    }

    @Test
    fun home_tablet_ogshine() = snap(
        destination = DoraiDestination.Home,
        device = DeviceConfig.PIXEL_TABLET,
        palette = ThemePresets.ogShine,
    ) {
        DoraiHomeScreen(
            state = sampleHomeState(),
            onNavigateToChat = {},
            onNavigateToWorkspace = {},
            onOpenConversation = {},
            onOpenModels = {},
            onStartSandbox = {},
            onCancelSandbox = {},
        )
    }

    // -------------------------------------------------------------------------
    // 2. Chat Screen
    // -------------------------------------------------------------------------

    @Test
    fun chat_compact_empty_state_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = emptyList(),
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "ask",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
        )
    }

    @Test
    fun chat_compact_conversation_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = ScreenshotTestData.v2Messages,
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
        )
    }

    @Test
    fun chat_compact_conversation_fontscale_14() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.4f,
    ) {
        DoraiChatScreen(
            messages = ScreenshotTestData.v2Messages,
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
        )
    }

    @Test
    fun chat_tablet_conversation_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_TABLET,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = ScreenshotTestData.v2Messages,
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
        )
    }

    @Test
    fun chat_compact_streaming_tail_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = listOf(
                com.dorai.ai.ui.chat.ChatMessageItem(
                    id = "user-1",
                    isUser = true,
                    text = "Summarize my build output.",
                ),
            ),
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "ask",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
            isStreaming = true,
        )
    }

    @Test
    fun chat_compact_error_badge_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = ScreenshotTestData.v2Messages,
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
            error = com.dorai.ai.network.UiError.Text("Rate limit exceeded. Please try again later."),
            onRetryError = {},
            onDismissError = {},
        )
    }

    @Test
    fun chat_compact_free_provider_suggestions_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiChatScreen(
            messages = ScreenshotTestData.v2Messages,
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
            error = com.dorai.ai.network.UiError.Text("Rate limit exceeded. Please try again later."),
            showFreeProviderSuggestions = true,
            onRetryError = {},
            onDismissError = {},
        )
    }

    @Test
    fun chat_compact_frozen_interactive_ogshine() = snap(
        destination = DoraiDestination.Chat,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        val interactiveAnswer = """Here is the short version:

```dorai-ui
{"type":"column","children":[{"type":"text","value":"Pick one:","style":"title"},{"type":"button","label":"Keep it","action":{"type":"callback","event":"submit","data":{"choice":"keep"}}},{"type":"button","label":"Drop it","action":{"type":"callback","event":"submit","data":{"choice":"drop"}}}]}
```"""
        DoraiChatScreen(
            messages = listOf(
                com.dorai.ai.ui.chat.ChatMessageItem(
                    id = "frozen-1",
                    isUser = true,
                    text = "Give me the short version.",
                ),
                com.dorai.ai.ui.chat.ChatMessageItem(
                    id = "frozen-2",
                    isUser = false,
                    text = interactiveAnswer,
                    modelName = "Google Gemini",
                    isModelLocal = false,
                ),
            ),
            conversations = ScreenshotTestData.v2Conversations,
            currentModelName = "Google Gemini",
            isModelLocal = false,
            selectedModeId = "build",
            onModeSelected = {},
            onSendMessage = {},
            onNewChat = {},
            onOpenConversation = {},
            isInteractiveMode = true,
            frozenByAssistantId = mapOf(
                "frozen-2" to com.dorai.ai.ui.dynamicui.FrozenSubmission(
                    values = mapOf("choice" to "keep"),
                    pressedEvent = "submit",
                ),
            ),
        )
    }

    // -------------------------------------------------------------------------
    // 3. Workspace Screen
    // -------------------------------------------------------------------------

    @Test
    fun workspace_setup_compact_ogshine() = snap(
        destination = DoraiDestination.Workspace,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiWorkspaceScreen(
            isSetupCompleted = false,
            activeProject = null,
            projects = emptyList(),
            isSandboxReady = false,
            onStartSandbox = {},
            onCompleteSetup = {},
            onOpenProject = {},
            onCloseProject = {},
        )
    }

    @Test
    fun workspace_projects_compact_ogshine() = snap(
        destination = DoraiDestination.Workspace,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiWorkspaceScreen(
            isSetupCompleted = true,
            activeProject = null,
            projects = sampleProjects(),
            isSandboxReady = true,
            onStartSandbox = {},
            onCompleteSetup = {},
            onOpenProject = {},
            onCloseProject = {},
        )
    }

    @Test
    fun workspace_active_project_compact_ogshine() = snap(
        destination = DoraiDestination.Workspace,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        waitingApprovalsCount = 2,
    ) {
        DoraiWorkspaceScreen(
            isSetupCompleted = true,
            activeProject = sampleProjects().first(),
            projects = sampleProjects(),
            isSandboxReady = true,
            onStartSandbox = {},
            onCompleteSetup = {},
            onOpenProject = {},
            onCloseProject = {},
            fileExplorerContent = { _ -> SampleExplorerContent() },
        )
    }

    @Test
    fun workspace_active_project_tablet_ogshine() = snap(
        destination = DoraiDestination.Workspace,
        device = DeviceConfig.PIXEL_TABLET,
        palette = ThemePresets.ogShine,
        waitingApprovalsCount = 2,
    ) {
        DoraiWorkspaceScreen(
            isSetupCompleted = true,
            activeProject = sampleProjects().first(),
            projects = sampleProjects(),
            isSandboxReady = true,
            onStartSandbox = {},
            onCompleteSetup = {},
            onOpenProject = {},
            onCloseProject = {},
            fileExplorerContent = { _ -> SampleExplorerContent() },
        )
    }

    // -------------------------------------------------------------------------
    // 4. Settings Screen (All 9 Categories on Compact Phone + Tablet)
    // -------------------------------------------------------------------------

    @Test
    fun settings_home_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = null,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_general_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_general_voice_empty_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(
                isVoiceModeEnabled = true,
                voiceModels = persistentListOf(),
            ),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_general_voice_downloading_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        val model = VOICE_MODEL_CATALOG.first()
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(
                isVoiceModeEnabled = true,
                voiceModels = persistentListOf(
                    VoiceModelEntry(
                        model = model,
                        state = VoiceModelState.DOWNLOADING,
                        downloadedBytes = (model.totalSizeBytes * 0.42).toLong(),
                        totalBytes = model.totalSizeBytes,
                        verifiedFileNames = emptyList(),
                        failedReason = null,
                    ),
                ),
            ),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_general_voice_failed_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        val model = VOICE_MODEL_CATALOG.first()
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(
                isVoiceModeEnabled = true,
                voiceModels = persistentListOf(
                    VoiceModelEntry(
                        model = model,
                        state = VoiceModelState.FAILED,
                        downloadedBytes = 0L,
                        totalBytes = model.totalSizeBytes,
                        verifiedFileNames = emptyList(),
                        failedReason = "Network error",
                    ),
                ),
            ),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_appearance_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Appearance,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_agent_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Agent,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_providers_custom_gateway_expanded_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = customGatewayState(),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_providers_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_providers_empty_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(configuredServices = persistentListOf()),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_providers_error_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(
                configuredServices = persistentListOf(
                    ConfiguredServiceEntry(
                        instanceId = "openai-error",
                        service = Service.OpenAI,
                        connectionStatus = ConnectionStatus.ErrorConnectionFailed,
                        apiKey = "sk-test",
                        selectedModel = SettingsModel(id = "gpt-4o-mini", subtitle = "gpt-4o-mini", displayName = "gpt-4o-mini", isSelected = true),
                        models = persistentListOf(
                            SettingsModel(id = "gpt-4o-mini", subtitle = "gpt-4o-mini", isSelected = true),
                        ),
                    ),
                ),
                expandedServiceId = "openai-error",
            ),
            actions = SettingsActions.NoOp,
        )
    }

    @Test
    fun settings_tools_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Tools,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_mcp_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Mcp,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_mcp_error_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Mcp,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(
                mcpServers = persistentListOf(
                    McpServerUiState(
                        id = "mcp-error",
                        name = "Local Files",
                        url = "https://localhost:3333/mcp",
                        isEnabled = false,
                        connectionStatus = McpConnectionStatus.Error,
                        tools = persistentListOf(),
                        oauthAuthorized = false,
                    ),
                ),
            ),
            actions = SettingsActions.NoOp,
        )
    }

    // The manual connection sheet in both security states. Rendered via its content
    // composable: ModalBottomSheet itself does not render under Paparazzi/layoutlib.
    @Test
    fun settings_mcp_new_connection_api_key_compact_ogshine() = snap(
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        NewMcpConnectionContent(
            server = popularMcpServers.first { it.name == "Firecrawl" },
            onDismiss = {},
            onConnectApiKey = { _, _, _ -> },
            onConnectOAuth = { _, _ -> },
            initialApiKey = "fc-1234567890abcdef",
        )
    }

    @Test
    fun settings_mcp_new_connection_oauth2_compact_ogshine() = snap(
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        NewMcpConnectionContent(
            server = popularMcpServers.first { it.name == "Tavily" },
            onDismiss = {},
            onConnectApiKey = { _, _, _ -> },
            onConnectOAuth = { _, _ -> },
            initialUseOAuth = true,
        )
    }

    @Test
    fun settings_account_compact_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Account,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_tablet_ogshine() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_TABLET,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_appearance_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Appearance)

    @Test
    fun settings_agent_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Agent)

    @Test
    fun settings_providers_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Providers)

    @Test
    fun settings_tools_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Tools)

    @Test
    fun settings_mcp_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Mcp)

    @Test
    fun settings_account_tablet_ogshine() = snapshotSettingsTablet(SettingsCategory.Account)

    private fun snapshotSettingsTablet(category: SettingsCategory) = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_TABLET,
        palette = ThemePresets.ogShine,
    ) {
        DoraiSettingsScreen(
            activeCategory = category,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
            uiState = SettingsUiState(),
            actions = SettingsActions.NoOp,
        )
    }

    // 5. Bengali Font-Scale Stress Tests (default + 200%)
    // -------------------------------------------------------------------------
    @Test
    fun settings_general_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_general_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.General,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_appearance_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Appearance,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_appearance_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Appearance,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_agent_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Agent,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_agent_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Agent,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_providers_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_providers_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Providers,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_tools_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Tools,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_tools_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Tools,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_mcp_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Mcp,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_mcp_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Mcp,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_account_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Account,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_account_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = SettingsCategory.Account,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_home_compact_bn_default() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 1.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = null,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    @Test
    fun settings_home_compact_bn_200pct() = snap(
        destination = DoraiDestination.Settings,
        device = DeviceConfig.PIXEL_9A,
        palette = ThemePresets.ogShine,
        fontScale = 2.0f,
        locale = "bn",
    ) {
        DoraiSettingsScreen(
            activeCategory = null,
            onCategoryChanged = {},
            selectedThemeId = "og_shine",
            onThemeSelected = {},
        )
    }

    // -------------------------------------------------------------------------
    // -------------------------------------------------------------------------

    private fun snap(
        destination: DoraiDestination? = null,
        device: DeviceConfig = DeviceConfig.PIXEL_9A,
        palette: ThemePalette = ThemePresets.ogShine,
        waitingApprovalsCount: Int = 2,
        fontScale: Float = 1.0f,
        locale: String = "en",
        content: @Composable () -> Unit,
    ) {
        val theme = if (palette.isDark) {
            "android:Theme.Material.NoActionBar"
        } else {
            "android:Theme.Material.Light.NoActionBar"
        }

        paparazzi.unsafeUpdateConfig(
            deviceConfig = device.copy(softButtons = false, locale = locale),
            theme = theme,
        )

        val originalLocale = Locale.getDefault()
        Locale.setDefault(Locale(locale))
        try {
            paparazzi.snapshot {
                WithScreenshotTestKoin {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        DoraiTheme(repository = screenshotThemeRepository(palette)) {
                            // Optional font-scale override (font-scale stress tests) without touching device density.
                            val baseDensity = LocalDensity.current
                            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale)) {
                                if (destination != null) {
                                    DoraiAdaptiveScaffold(
                                        selectedDestination = destination,
                                        onDestinationSelected = {},
                                        waitingApprovalsCount = waitingApprovalsCount,
                                    ) {
                                        content()
                                    }
                                } else {
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        val widthClass = calculateDoraiWindowWidthClass(maxWidth)
                                        CompositionLocalProvider(LocalDoraiWindowWidthClass provides widthClass) {
                                            content()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // -------------------------------------------------------------------------
    // Sample Test Data
    // -------------------------------------------------------------------------

    private fun sampleHomeState() = HomeUiState(
        isWorkspaceSetupDone = true,
        activeProject = HomeProjectSummary(
            name = "dorai-notes",
            branch = "main",
            changesCount = 3,
        ),
        runningCount = 1,
        waitingApprovalCount = 2,
        currentModelName = "Google Gemini",
        isModelLocal = false,
        isSandboxRunning = true,
        recentChats = listOf(
            HomeChatSummary(
                id = "1",
                title = "কোডিং সহায়তা",
                snippet = "প্রথম চ্যাটে কোডিং সহায়তা পান",
            ),
            HomeChatSummary(
                id = "2",
                title = "ডকুমেন্টেশন সংক্ষেপণ",
                snippet = "দীর্ঘ ডকুমেন্টের সংক্ষেপ তৈরি করুন",
            ),
            HomeChatSummary(
                id = "3",
                title = "বাংলা অনুবাদ",
                snippet = "ইংরেজি থেকে বাংলা অনুবাদ করুন",
            ),
        ),
    )

    private fun customGatewayState() = SettingsUiState(
        configuredServices = persistentListOf(
            ConfiguredServiceEntry(
                instanceId = "custom-gateway",
                service = Service.OpenAICompatible,
                connectionStatus = ConnectionStatus.Connected,
                apiKey = "sk-â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢",
                baseUrl = "https://litellm.example.com/v1",
                selectedModel = SettingsModel(id = "gpt-4o-mini", subtitle = "gpt-4o-mini", displayName = "gpt-4o-mini", isSelected = true),
                models = persistentListOf(
                    SettingsModel(id = "gpt-4o-mini", subtitle = "gpt-4o-mini"),
                    SettingsModel(id = "gpt-4o", subtitle = "gpt-4o"),
                ),
                customName = "My LiteLLM proxy",
            ),
        ),
        expandedServiceId = "custom-gateway",
    )

    @Composable
    private fun SampleExplorerContent() {
        WorkspaceProjectsExplorer(
            currentProject = "dorai-notes",
            projects = sampleProjects().map { it.name },
            files = listOf(
                ProjectFile(path = "/root/projects/dorai-notes", name = "dorai-notes", isDirectory = true, gitStatus = null),
                ProjectFile(path = "/root/projects/dorai-notes/src", name = "src", isDirectory = true, gitStatus = com.dorai.ai.workspace.WorkspaceGitStatus.Untracked),
                ProjectFile(path = "/root/projects/dorai-notes/src/Main.kt", name = "Main.kt", isDirectory = false, gitStatus = com.dorai.ai.workspace.WorkspaceGitStatus.Modified),
                ProjectFile(path = "/root/projects/dorai-notes/README.md", name = "README.md", isDirectory = false, gitStatus = null),
            ),
            onOpenProject = {},
            onCreateProject = {},
            onOpenFile = {},
            onRefresh = {},
        )
    }

    private fun sampleProjects() = listOf(
        WorkspaceProjectItem(
            name = "dorai-notes",
            path = "~/projects/dorai-notes",
            branch = "main",
            lastUpdatedText = "২ ঘণ্টা আগে",
            changesCount = 3,
        ),
        WorkspaceProjectItem(
            name = "weather-app",
            path = "~/projects/weather-app",
            branch = "dev",
            lastUpdatedText = "গতকাল",
            changesCount = 0,
        ),
        WorkspaceProjectItem(
            name = "landing-page",
            path = "~/projects/landing-page",
            branch = "main",
            lastUpdatedText = "গত সপ্তাহ",
            changesCount = 0,
        ),
    )
}
