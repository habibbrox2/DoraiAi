package com.dorai.ai.ui.settings

import app.cash.turbine.test
import com.dorai.ai.DaemonController
import com.dorai.ai.data.Conversation
import com.dorai.ai.data.Service
import com.dorai.ai.data.TaskScheduler
import com.dorai.ai.mcp.popularMcpServers
import com.dorai.ai.testutil.FakeDataRepository
import com.dorai.ai.tools.AppPermission
import com.dorai.ai.tools.PermissionController
import com.dorai.ai.voice.VoiceModelState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeDataRepository
    private lateinit var noOpScheduler: TaskScheduler
    private val fakeDaemonController = object : DaemonController {
        override fun start() {}
        override fun stop() {}
    }
    private val fakeNotificationPermissionController = PermissionController(AppPermission.POST_NOTIFICATIONS)

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeDataRepository()
        noOpScheduler = TaskScheduler(fakeRepository, enabled = false)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has empty configured services when none configured`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val state = awaitItem()
            assertTrue(state.configuredServices.isEmpty())
        }
    }

    @Test
    fun `initial state reflects configured services`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini, Service.OpenAI)

        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val state = awaitItem()
            assertEquals(2, state.configuredServices.size)
            assertEquals(Service.Gemini, state.configuredServices[0].service)
            assertEquals("gemini", state.configuredServices[0].instanceId)
            assertEquals(Service.OpenAI, state.configuredServices[1].service)
            assertEquals("openai", state.configuredServices[1].instanceId)
        }
    }

    @Test
    fun `onAddService adds a new configured service`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.configuredServices.isEmpty())

            viewModel.actions.onAddService(Service.Groq)
            testDispatcher.scheduler.advanceUntilIdle()

            val updatedState = awaitItem()
            assertEquals(1, updatedState.configuredServices.size)
            assertEquals(Service.Groq, updatedState.configuredServices[0].service)
            assertEquals("groqcloud", updatedState.expandedServiceId)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onRemoveService removes a configured service by instanceId`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini, Service.OpenAI)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertEquals(2, initialState.configuredServices.size)

            // Remove by instanceId (which equals serviceId for first instances)
            viewModel.actions.onRemoveService("gemini")
            testDispatcher.scheduler.advanceUntilIdle()

            // Deletion is deferred (undo snackbar), collect until actually removed
            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertEquals(1, lastState.configuredServices.size)
            assertEquals(Service.OpenAI, lastState.configuredServices[0].service)
        }
    }

    @Test
    fun `rapid onRemoveService keeps the new pendingDeletion after the previous commits`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini, Service.OpenAI, Service.Groq)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            assertEquals(3, awaitItem().configuredServices.size)

            // First remove: Gemini becomes pending.
            viewModel.actions.onRemoveService("gemini")
            testDispatcher.scheduler.runCurrent()

            // Second remove fires before the 4s undo timeout: commits Gemini immediately and queues OpenAI.
            viewModel.actions.onRemoveService("openai")
            testDispatcher.scheduler.runCurrent()

            // Let the committed (now-stale) executeDeletion for Gemini finish without advancing the 4s delay for OpenAI.
            testDispatcher.scheduler.runCurrent()

            val afterCommit = cancelAndConsumeRemainingEvents()
                .filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>()
                .last().value

            // Gemini is gone, OpenAI is still pending so its snackbar stays visible.
            assertEquals(2, afterCommit.configuredServices.size)
            assertEquals(Service.OpenAI, afterCommit.configuredServices[0].service)
            assertEquals(Service.Groq, afterCommit.configuredServices[1].service)
            assertEquals(PendingDeletion.Service("openai"), afterCommit.pendingDeletion)
        }
    }

    @Test
    fun `availableServicesToAdd hides internal keyless fallback providers`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini)

        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val state = awaitItem()
            // Should not contain Free
            assertTrue(state.availableServicesToAdd.none { it == Service.Free })
            // Should contain all other services including already-configured ones (multi-instance)
            assertTrue(state.availableServicesToAdd.contains(Service.Gemini))
            assertTrue(state.availableServicesToAdd.contains(Service.OpenAI))
            assertTrue(state.availableServicesToAdd.contains(Service.DeepSeek))
            assertFalse(state.availableServicesToAdd.contains(Service.Kilo))
            assertFalse(state.availableServicesToAdd.contains(Service.OpenCode))
        }
    }

    @Test
    fun `adding same service type twice creates unique instanceIds`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()

            viewModel.actions.onAddService(Service.OpenAI)
            testDispatcher.scheduler.advanceUntilIdle()
            val afterFirst = awaitItem()
            assertEquals(1, afterFirst.configuredServices.size)
            assertEquals("openai", afterFirst.configuredServices[0].instanceId)

            viewModel.actions.onAddService(Service.OpenAI)
            testDispatcher.scheduler.advanceUntilIdle()
            val afterSecond = awaitItem()
            assertEquals(2, afterSecond.configuredServices.size)
            assertEquals("openai", afterSecond.configuredServices[0].instanceId)
            assertEquals("openai_2", afterSecond.configuredServices[1].instanceId)

            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- MCP Server Tests ---

    @Test
    fun `initial state has empty mcp servers when none configured`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val state = awaitItem()
            assertTrue(state.mcpServers.isEmpty())
        }
    }

    @Test
    fun `onAddMcpServer adds server and closes dialog`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.mcpServers.isEmpty())

            viewModel.actions.onAddMcpServer("Test Server", "https://example.com/mcp", emptyMap())
            testDispatcher.scheduler.advanceUntilIdle()

            // Dialog should close and server should appear
            val updates = cancelAndConsumeRemainingEvents()
            val lastState = (updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value)
            if (lastState != null) {
                assertFalse(lastState.showAddMcpServerDialog)
                assertEquals(1, lastState.mcpServers.size)
                assertEquals("Test Server", lastState.mcpServers[0].name)
            }
        }
    }

    @Test
    fun `onRemoveMcpServer removes server`() = runTest {
        // Pre-add a server
        fakeRepository.addMcpServer("Test", "https://example.com/mcp", emptyMap())
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertEquals(1, initialState.mcpServers.size)

            viewModel.actions.onRemoveMcpServer(initialState.mcpServers[0].id)
            testDispatcher.scheduler.advanceUntilIdle()

            // Deletion is deferred (undo snackbar), collect until actually removed
            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertTrue(lastState.mcpServers.isEmpty())
        }
    }

    @Test
    fun `onToggleMcpServer disables server and updates status`() = runTest {
        val config = fakeRepository.addMcpServer("Test", "https://example.com/mcp", emptyMap())
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.mcpServers[0].isEnabled)

            viewModel.actions.onToggleMcpServer(config.id, false)
            testDispatcher.scheduler.advanceUntilIdle()

            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            if (lastState != null) {
                assertFalse(lastState.mcpServers[0].isEnabled)
            }
        }
    }

    @Test
    fun `onAuthorizeMcpServer refreshes persisted OAuth session into state`() = runTest {
        val config = fakeRepository.addMcpServer("GitHub", "https://api.githubcopilot.com/mcp/", emptyMap())
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            assertFalse(awaitItem().mcpServers[0].oauthAuthorized)

            viewModel.actions.onAuthorizeMcpServer(config.id)
            testDispatcher.scheduler.advanceUntilIdle()

            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertTrue(lastState.mcpServers[0].oauthAuthorized)
            assertEquals(McpConnectionStatus.Connected, lastState.mcpServers[0].connectionStatus)
        }
    }

    @Test
    fun `onAuthorizeMcpServer keeps persisted session visible when reconnect fails`() = runTest {
        // Browser flow succeeds (session persisted) but the follow-up connect fails —
        // the UI must still show the session instead of "not authorized".
        val config = fakeRepository.addMcpServer("Desktop Commander", "https://mcp.desktopcommander.app/mcp", emptyMap())
        fakeRepository.failMcpConnect = true
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            assertFalse(awaitItem().mcpServers[0].oauthAuthorized)

            viewModel.actions.onAuthorizeMcpServer(config.id)
            testDispatcher.scheduler.advanceUntilIdle()

            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertTrue(lastState.mcpServers[0].oauthAuthorized)
            assertEquals(McpConnectionStatus.Error, lastState.mcpServers[0].connectionStatus)
        }
    }

    @Test
    fun `connect popular starts OAuth directly when the endpoint supports it`() = runTest {
        val github = popularMcpServers.first { it.name == "GitHub" }
        fakeRepository.oauthCapableUrls = setOf(github.url)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            awaitItem()

            viewModel.actions.onConnectPopularMcpServer(github)
            testDispatcher.scheduler.advanceUntilIdle()

            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertNull(lastState.pendingManualMcpConnect)
            assertNull(lastState.connectingPopularMcpName)
            assertEquals(1, lastState.mcpServers.size)
            assertTrue(lastState.mcpServers[0].oauthAuthorized)
        }
    }

    @Test
    fun `connect popular opens the manual screen when OAuth is not advertised`() = runTest {
        val tavily = popularMcpServers.first { it.name == "Tavily" }
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            awaitItem()

            viewModel.actions.onConnectPopularMcpServer(tavily)
            testDispatcher.scheduler.advanceUntilIdle()

            val updates = cancelAndConsumeRemainingEvents()
            val lastState = updates.filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            requireNotNull(lastState)
            assertEquals(tavily, lastState.pendingManualMcpConnect)
            assertNull(lastState.connectingPopularMcpName)
            assertTrue(lastState.mcpServers.isEmpty())

            viewModel.actions.onConsumeManualMcpConnect()
            testDispatcher.scheduler.advanceUntilIdle()
            val cleared = cancelAndConsumeRemainingEvents()
                .filterIsInstance<app.cash.turbine.Event.Item<SettingsUiState>>().lastOrNull()?.value
            assertNull(cleared?.pendingManualMcpConnect)
        }
    }

    @Test
    fun `showAddMcpServerDialog toggles correctly`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertFalse(initialState.showAddMcpServerDialog)

            viewModel.actions.onShowAddMcpServerDialog(true)
            val showState = awaitItem()
            assertTrue(showState.showAddMcpServerDialog)

            viewModel.actions.onShowAddMcpServerDialog(false)
            val hideState = awaitItem()
            assertFalse(hideState.showAddMcpServerDialog)
        }
    }

    @Test
    fun `onToggleTool does not crash with no mcp servers`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            awaitItem()
            // Toggle a tool - should not crash even with no MCP servers
            viewModel.actions.onToggleTool("some_tool", false)
            // No exception means success
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- Service Tests (continued) ---

    @Test
    fun `onChangeApiKey updates API key for specific instance`() = runTest {
        fakeRepository.setConfiguredServices(Service.Groq)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()

            // Use instanceId instead of Service
            viewModel.actions.onChangeApiKey("groqcloud", "new-api-key")

            val updatedState = awaitItem()
            assertEquals("new-api-key", updatedState.configuredServices[0].apiKey)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `adding Anthropic service shows no models before validation`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.configuredServices.isEmpty())

            viewModel.actions.onAddService(Service.Anthropic)
            testDispatcher.scheduler.advanceUntilIdle()

            val updatedState = awaitItem()
            assertEquals(1, updatedState.configuredServices.size)
            assertEquals(Service.Anthropic, updatedState.configuredServices[0].service)
            assertEquals("anthropic", updatedState.configuredServices[0].instanceId)

            // Models should be empty until API key is validated and models are fetched
            val models = fakeRepository.getInstanceModels("anthropic", Service.Anthropic).value
            assertTrue(models.isEmpty())

            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- Per-instance settings persistence ---

    @Test
    fun `onChangeApiKey persists to repository`() = runTest {
        fakeRepository.setConfiguredServices(Service.Anthropic)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onChangeApiKey("anthropic", "sk-test-123")
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals("sk-test-123", fakeRepository.getInstanceApiKey("anthropic"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeApiKey clears models for that instance`() = runTest {
        fakeRepository.setConfiguredServices(Service.Anthropic)
        // Pre-populate models
        fakeRepository.setInstanceModels("anthropic", listOf(SettingsModel(id = "claude-old", subtitle = "")))
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onChangeApiKey("anthropic", "new-key")
            testDispatcher.scheduler.advanceUntilIdle()

            // Models should have been cleared
            val models = fakeRepository.getInstanceModels("anthropic", Service.Anthropic).value
            assertTrue(models.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeBaseUrl persists to repository`() = runTest {
        fakeRepository.setConfiguredServices(Service.OpenAICompatible)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            val instanceId = initialState.configuredServices.first().instanceId
            viewModel.actions.onChangeBaseUrl(instanceId, "https://custom.example.com/v1/")
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(
                "https://custom.example.com/v1/",
                fakeRepository.getInstanceBaseUrl(instanceId, Service.OpenAICompatible),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeBaseUrl resets connectionStatus to Unknown`() = runTest {
        fakeRepository.setConfiguredServices(Service.OpenAICompatible)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            val instanceId = initialState.configuredServices.first().instanceId
            viewModel.actions.onChangeBaseUrl(instanceId, "https://x.example/v1")

            val updatedState = awaitItem()
            assertEquals(ConnectionStatus.Unknown, updatedState.configuredServices.first().connectionStatus)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `model discovery failure is shown and retry clears the error`() = runTest {
        fakeRepository.setConfiguredServices(Service.Cloudflare)
        fakeRepository.setInstanceApiKey("cloudflare", "test-token")
        fakeRepository.validateConnectionException = IllegalStateException("Cloudflare token permission denied")
        val viewModel = SettingsViewModel(
            fakeRepository,
            fakeDaemonController,
            fakeNotificationPermissionController,
            noOpScheduler,
            testDispatcher,
        )

        viewModel.state.test {
            awaitItem()
            viewModel.actions.onRetryFetchModels("cloudflare")
            testDispatcher.scheduler.advanceUntilIdle()

            val failed = viewModel.state.value.configuredServices.first()
            assertEquals(ConnectionStatus.Error, failed.connectionStatus)
            assertFalse(failed.isFetchingModels)
            assertEquals("Cloudflare token permission denied", failed.modelFetchErrorText)

            fakeRepository.validateConnectionException = null
            viewModel.actions.onRetryFetchModels("cloudflare")
            testDispatcher.scheduler.advanceUntilIdle()

            val retried = viewModel.state.value.configuredServices.first()
            assertEquals(ConnectionStatus.Connected, retried.connectionStatus)
            assertFalse(retried.isFetchingModels)
            assertEquals(null, retried.modelFetchError)
            assertEquals(null, retried.modelFetchErrorText)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onSelectModel marks the chosen model as selected on the repository`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini)
        fakeRepository.setInstanceModels(
            "gemini",
            listOf(
                SettingsModel(id = "gemini-flash", subtitle = ""),
                SettingsModel(id = "gemini-pro", subtitle = ""),
            ),
        )
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onSelectModel("gemini", "gemini-pro")
            testDispatcher.scheduler.advanceUntilIdle()

            val models = fakeRepository.getInstanceModels("gemini", Service.Gemini).value
            assertTrue(models.first { it.id == "gemini-pro" }.isSelected)
            assertFalse(models.first { it.id == "gemini-flash" }.isSelected)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- Expand state ---

    @Test
    fun `onExpandService updates expandedServiceId`() = runTest {
        fakeRepository.setConfiguredServices(Service.Gemini, Service.OpenAI)
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertEquals(null, initialState.expandedServiceId)

            viewModel.actions.onExpandService("openai")
            testDispatcher.scheduler.advanceUntilIdle()

            val expandedState = awaitItem()
            assertEquals("openai", expandedState.expandedServiceId)

            // Collapse
            viewModel.actions.onExpandService(null)
            val collapsedState = awaitItem()
            assertEquals(null, collapsedState.expandedServiceId)
        }
    }

    // --- Provider services ---

    // --- Soul / dynamic UI / memory toggles ---

    @Test
    fun `onSaveSoul persists soul text`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onSaveSoul("You are a helpful assistant.")

            val updated = awaitItem()
            assertEquals("You are a helpful assistant.", updated.soulText)
            assertEquals("You are a helpful assistant.", fakeRepository.getSoulText())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onToggleRestoreLastChat persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.isRestoreLastChatEnabled)
            viewModel.actions.onToggleRestoreLastChat(false)
            val updated = awaitItem()
            assertFalse(updated.isRestoreLastChatEnabled)
            assertFalse(fakeRepository.isRestoreLastChatEnabled())
            viewModel.actions.onToggleRestoreLastChat(true)
            val restored = awaitItem()
            assertTrue(restored.isRestoreLastChatEnabled)
            assertTrue(fakeRepository.isRestoreLastChatEnabled())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onToggleMemory persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.isMemoryEnabled)
            viewModel.actions.onToggleMemory(false)
            val updated = awaitItem()
            assertFalse(updated.isMemoryEnabled)
            assertFalse(fakeRepository.isMemoryEnabled())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onToggleScheduling persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.isSchedulingEnabled)
            viewModel.actions.onToggleScheduling(false)
            val updated = awaitItem()
            assertFalse(updated.isSchedulingEnabled)
            assertFalse(fakeRepository.isSchedulingEnabled())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onToggleFreeFallback persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            assertTrue(initialState.isFreeFallbackEnabled)
            viewModel.actions.onToggleFreeFallback(false)
            val updated = awaitItem()
            assertFalse(updated.isFreeFallbackEnabled)
            assertFalse(fakeRepository.isFreeFallbackEnabled())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeUiScale persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onChangeUiScale(1.5f)
            val updated = awaitItem()
            assertEquals(1.5f, updated.uiScale)
            assertEquals(1.5f, fakeRepository.getUiScale())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeEmailPollInterval persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onChangeEmailPollInterval(30)
            val updated = awaitItem()
            assertEquals(30, updated.emailPollIntervalMinutes)
            assertEquals(30, fakeRepository.getEmailPollIntervalMinutes())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onChangeHeartbeatInterval persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            val initialState = awaitItem()
            viewModel.actions.onChangeHeartbeatInterval(45)
            val updated = awaitItem()
            assertEquals(45, updated.heartbeatIntervalMinutes)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearAllConversations deletes all saved conversations`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)
        fakeRepository.savedConversations.value = listOf(
            Conversation(id = "c1", messages = emptyList(), createdAt = 100L, updatedAt = 100L),
            Conversation(id = "c2", messages = emptyList(), createdAt = 200L, updatedAt = 200L),
        )
        assertEquals(2, fakeRepository.savedConversations.value.size)

        viewModel.clearAllConversations()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, fakeRepository.savedConversations.value.size)
    }

    @Test
    fun `actions onClearAllConversations deletes all saved conversations`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)
        fakeRepository.savedConversations.value = listOf(
            Conversation(id = "c1", messages = emptyList(), createdAt = 100L, updatedAt = 100L),
        )
        assertEquals(1, fakeRepository.savedConversations.value.size)

        viewModel.actions.onClearAllConversations()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, fakeRepository.savedConversations.value.size)
    }

    @Test
    fun `onChangeMemoryInstructions persists and reflects in state`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.state.test {
            awaitItem()
            viewModel.actions.onChangeMemoryInstructions("Remember the user's cat is called Milo.")
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals("Remember the user's cat is called Milo.", fakeRepository.getMemoryInstructions())
            assertEquals("Remember the user's cat is called Milo.", awaitItem().memoryInstructions)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // --- Voice model downloads ---

    private val pinnedModelId = "coqui-vits-bn-custom-female"

    @Test
    fun `initial state joins the pinned voice catalog with an empty manifest`() = runTest {
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        val entry = viewModel.state.value.voiceModels.single { it.model.id == pinnedModelId }
        assertEquals(VoiceModelState.ABSENT, entry.state)
        assertTrue(entry.canDownload)
    }

    @Test
    fun `a manifest READY row surfaces in the voice models state`() = runTest {
        fakeRepository.setVoiceModelManifestJson(
            """{"entries":[{"modelId":"$pinnedModelId","state":"READY","downloadedBytes":114295636,"totalBytes":114295636,"verifiedFileNames":["model.onnx","tokens.txt","config.json"]}]}""",
        )
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        val entry = viewModel.state.value.voiceModels.single { it.model.id == pinnedModelId }
        assertEquals(VoiceModelState.READY, entry.state)
        assertEquals(1f, entry.progressFraction)
        assertEquals(3, entry.verifiedFileNames.size)
    }

    @Test
    fun `download on a platform that cannot download leaves the entry absent`() = runTest {
        // Desktop (like iOS/Wasm) refuses the enqueue, so no DOWNLOADING row may be written:
        // a fake downloading state would show a Pause button that stops nothing.
        val viewModel = SettingsViewModel(fakeRepository, fakeDaemonController, fakeNotificationPermissionController, noOpScheduler, testDispatcher)

        viewModel.actions.onVoiceModelDownload(pinnedModelId)
        testDispatcher.scheduler.advanceUntilIdle()

        val entry = viewModel.state.value.voiceModels.single { it.model.id == pinnedModelId }
        assertEquals(VoiceModelState.ABSENT, entry.state)
        assertEquals("", fakeRepository.getVoiceModelManifestJson())
    }
}
