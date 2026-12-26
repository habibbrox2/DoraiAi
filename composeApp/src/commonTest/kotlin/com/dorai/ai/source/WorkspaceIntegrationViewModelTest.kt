package com.dorai.ai.source

import com.dorai.ai.NoOpWorkspaceController
import com.dorai.ai.WorkspaceController
import com.dorai.ai.source.GitHubOAuthFlow
import com.dorai.ai.workspace.WorkspaceGitError
import com.dorai.ai.workspace.WorkspaceGitResult
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceIntegrationViewModelTest {

    /** Vault that records store/clear calls and reports connection state. */
    private class FakeVault : GitHubTokenVault {
        var accessToken: String? = null
        var refreshToken: String? = null
        var accessExpiresAtEpochMs: Long? = null
        var refreshExpiresAtEpochMs: Long? = null
        var login: String? = null
        var cleared = false
        var storeCalls = 0

        /** When set, [store] throws this instead of persisting (simulates Keystore failure). */
        var storeException: Exception? = null

        override fun readAccessToken(): String? = accessToken
        override fun readRefreshToken(): String? = refreshToken
        override fun readAccessExpiresAtEpochMs(): Long? = accessExpiresAtEpochMs
        override fun readRefreshExpiresAtEpochMs(): Long? = refreshExpiresAtEpochMs
        override fun readLogin(): String? = login
        override fun store(
            accessToken: String,
            refreshToken: String?,
            expiresAtEpochMs: Long?,
            refreshExpiresAtEpochMs: Long?,
            login: String,
            installationIds: List<Long>,
        ) {
            storeException?.let { throw it }
            this.accessToken = accessToken
            this.refreshToken = refreshToken
            this.login = login
            storeCalls++
        }
        override fun clear() {
            accessToken = null
            refreshToken = null
            login = null
            cleared = true
        }
        override fun isConnected(): Boolean = accessToken != null && login != null
    }

    /** Device flow that returns canned states. */
    private class FakeDeviceFlow : GitHubDeviceFlow(clientId = "test-client-id") {
        var requestDeviceCodeResult: Result<GitHubDeviceFlowState.AwaitingUser> =
            Result.success(
                GitHubDeviceFlowState.AwaitingUser(
                    userCode = "ABCD-EFGH",
                    deviceCode = "DC-SECRET-ABCD-EFGH",
                    verificationUri = "https://github.com/login/device",
                    expiresIn = 900,
                    interval = 5,
                ),
            )
        var pollForTokenResult: GitHubDeviceFlowState =
            GitHubDeviceFlowState.Success(login = "dorai-user", accessToken = "ghs_default_token")

        var requestCalled = false

        override suspend fun requestDeviceCode(): Result<GitHubDeviceFlowState.AwaitingUser> {
            requestCalled = true
            return requestDeviceCodeResult
        }

        var lastPolledDeviceCode: String? = null

        override suspend fun pollForToken(
            deviceCode: String,
            intervalSeconds: Long,
            expiresAtEpochMs: Long,
            userCode: String,
        ): GitHubDeviceFlowState {
            lastPolledDeviceCode = deviceCode
            return pollForTokenResult
        }
    }

    /** API client that returns canned results. */
    private class FakeApiClient : WorkspaceApiClient(vault = FakeVault()) {
        var installations: List<GitHubInstallation>? = null
        var createPullRequestResult: WorkspaceApiResult<GitHubPullRequest> =
            WorkspaceApiResult.Success(
                GitHubPullRequest(
                    id = 42,
                    number = 7,
                    title = "My PR",
                    state = "open",
                    htmlUrl = "https://github.com/owner/repo/pull/7",
                ),
            )
        var createPullRequestCalls = 0
        var lastCreatePullRequestOwner: String? = null
        var lastCreatePullRequestRepo: String? = null
        var createPullRequestException: Exception? = null

        var listInstallationsResult: WorkspaceApiResult<List<GitHubInstallation>>? = null

        override suspend fun listInstallations(): WorkspaceApiResult<List<GitHubInstallation>> = listInstallationsResult
            ?: WorkspaceApiResult.Success(installations ?: defaultInstallations())

        private fun defaultInstallations() = listOf(
            GitHubInstallation(
                id = 1,
                account = GitHubInstallationAccount(login = "org-a", id = 10, type = "Organization"),
            ),
        )

        /** Records the call and returns the canned result. */
        override suspend fun createPullRequest(
            owner: String,
            repo: String,
            title: String,
            head: String,
            base: String,
            body: String,
            writeEnabled: Boolean,
        ): WorkspaceApiResult<GitHubPullRequest> {
            createPullRequestCalls += 1
            lastCreatePullRequestOwner = owner
            lastCreatePullRequestRepo = repo
            createPullRequestException?.let { throw it }
            return createPullRequestResult
        }

        var listRepositoriesResult: WorkspaceApiResult<List<GitHubRepository>> =
            WorkspaceApiResult.Success(emptyList())
        var repositoriesByInstallation: Map<Long, WorkspaceApiResult<List<GitHubRepository>>>? = null

        override suspend fun listInstallationRepositories(
            installationId: Long,
        ): WorkspaceApiResult<List<GitHubRepository>> = repositoriesByInstallation?.get(installationId) ?: listRepositoriesResult
    }

    /** Workspace controller that records git calls and returns canned results. */
    private class FakeWorkspaceController : WorkspaceController by NoOpWorkspaceController() {
        val gitCloneCalls = mutableListOf<Pair<String, String>>()
        val gitStatusCalls = mutableListOf<String>()
        val gitFetchCalls = mutableListOf<String>()
        val gitPullCalls = mutableListOf<String>()
        val gitCommitCalls = mutableListOf<Triple<String, List<String>, String>>()
        val gitPushCalls = mutableListOf<String>()
        var cloneResult: WorkspaceGitResult = WorkspaceGitResult(isRepository = true)
        var cloneException: Exception? = null
        var gitStatusResult: WorkspaceGitResult = WorkspaceGitResult()
        var fetchResult: WorkspaceGitResult = WorkspaceGitResult(isRepository = true)
        var pullResult: WorkspaceGitResult = WorkspaceGitResult(isRepository = true)
        var commitResult: WorkspaceGitResult = WorkspaceGitResult(isRepository = true)
        var pushResult: WorkspaceGitResult = WorkspaceGitResult(isRepository = true)

        override suspend fun gitClone(project: String, url: String): WorkspaceGitResult {
            gitCloneCalls += project to url
            cloneException?.let { throw it }
            return cloneResult
        }
        override suspend fun gitStatus(project: String): WorkspaceGitResult {
            gitStatusCalls += project
            return gitStatusResult
        }
        override suspend fun gitFetch(project: String): WorkspaceGitResult {
            gitFetchCalls += project
            return fetchResult
        }
        override suspend fun gitPullFfOnly(project: String): WorkspaceGitResult {
            gitPullCalls += project
            return pullResult
        }
        override suspend fun gitCommit(project: String, files: List<String>, message: String): WorkspaceGitResult {
            gitCommitCalls += Triple(project, files, message)
            return commitResult
        }
        override suspend fun gitPush(project: String): WorkspaceGitResult {
            gitPushCalls += project
            return pushResult
        }
    }

    private fun buildVm(
        vault: GitHubTokenVault = FakeVault(),
        deviceFlow: GitHubDeviceFlow = FakeDeviceFlow(),
        apiClient: WorkspaceApiClient = FakeApiClient(),
        workspaceController: WorkspaceController = FakeWorkspaceController(),
    ): WorkspaceIntegrationViewModel = WorkspaceIntegrationViewModel(vault, deviceFlow, apiClient, workspaceController, Dispatchers.Unconfined)

    @Test
    fun `vault initialization failure does not crash settings ViewModel`() {
        val brokenVault = object : GitHubTokenVault {
            override fun readAccessToken(): String? = null
            override fun readRefreshToken(): String? = null
            override fun readAccessExpiresAtEpochMs(): Long? = null
            override fun readRefreshExpiresAtEpochMs(): Long? = null
            override fun readLogin(): String? = null
            override fun store(
                accessToken: String,
                refreshToken: String?,
                expiresAtEpochMs: Long?,
                refreshExpiresAtEpochMs: Long?,
                login: String,
                installationIds: List<Long>,
            ) = Unit
            override fun clear() = Unit
            override fun isConnected(): Boolean = error("Keystore unavailable")
        }

        val vm = buildVm(vault = brokenVault)

        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `connect starts device flow and advances past NotConnected`() {
        val vault = FakeVault()
        val deviceFlow = FakeDeviceFlow()
        val vm = buildVm(vault, deviceFlow)

        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        vm.connect()

        assertNotEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `connect stores tokens and sets Connected when poll succeeds`() {
        val vault = FakeVault()
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(
            login = "dorai-user",
            accessToken = "ghs_token_123",
            refreshToken = "ghr_refresh_456",
        )
        val vm = buildVm(vault, deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.error)
        assertEquals("ghs_token_123", vault.accessToken)
        assertEquals("ghr_refresh_456", vault.refreshToken)
        assertEquals("dorai-user", vault.login)
        assertEquals(1, vault.storeCalls)
        // The poll must use the OAuth device code, never the user-facing user code.
        assertEquals("DC-SECRET-ABCD-EFGH", deviceFlow.lastPolledDeviceCode)
        // Device-flow codes are cleared once the flow terminates.
        assertNull(vm.state.value.userCode)
        assertNull(vm.state.value.verificationUri)
    }

    @Test
    fun `connect sets Error and stays unconnected when the vault write throws`() {
        val vault = FakeVault()
        vault.storeException = IllegalStateException("Keystore invalidated")
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(
            login = "dorai-user",
            accessToken = "ghs_token_123",
            refreshToken = null,
        )
        val vm = buildVm(vault = vault, deviceFlow = deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)
        assertIs<GitHubDeviceFlowError.Network>(vm.state.value.error)
        assertNull(vault.accessToken)
    }

    @Test
    fun `connect fails closed and never reaches the network when client id is missing`() {
        val deviceFlow = object : GitHubDeviceFlow(clientId = null) {
            var called = false
            override suspend fun requestDeviceCode(): Result<GitHubDeviceFlowState.AwaitingUser> {
                called = true
                return Result.failure(GitHubDeviceFlowException(GitHubDeviceFlowError.MissingClientId))
            }
        }
        val vm = buildVm(deviceFlow = deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)
        assertIs<GitHubDeviceFlowError.MissingClientId>(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
        assertFalse(deviceFlow.called)
    }

    @Test
    fun `cancel device flow resets waiting state to NotConnected`() {
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Polling(userCode = "", interval = 5)
        val vm = buildVm(deviceFlow = deviceFlow)

        vm.connect()
        assertEquals(GitHubConnectionStatus.WaitingForDevice, vm.state.value.connectionStatus)

        vm.cancelDeviceFlow()
        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.userCode)
        assertNull(vm.state.value.verificationUri)
    }

    @Test
    fun `successful installations load also loads repositories`() {
        val repo = GitHubRepository(
            id = 99,
            name = "repo",
            fullName = "org-a/repo",
            owner = GitHubRepositoryOwner(login = "org-a", id = 10, type = "Organization"),
            `private` = false,
            defaultBranch = "main",
            htmlUrl = "https://github.com/org-a/repo",
        )
        val apiClient = FakeApiClient()
        apiClient.listRepositoriesResult = WorkspaceApiResult.Success(listOf(repo))
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(
            login = "dorai-user",
            accessToken = "ghs_tok",
            refreshToken = null,
        )
        val vm = buildVm(apiClient = apiClient, deviceFlow = deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        assertEquals(listOf("org-a/repo"), vm.state.value.repositories.map { it.fullName })
    }

    @Test
    fun `refreshRepositories falls back to installations load when none known`() {
        val vault = FakeVault()
        vault.accessToken = "stored-token"
        vault.login = "dorai-user"
        val vm = buildVm(vault = vault)

        vm.refreshRepositories()

        assertEquals(listOf("org-a"), vm.state.value.installations.map { it.account.login })
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `rate limited repository refresh keeps session Connected with a dismissible error`() {
        val apiClient = FakeApiClient()
        apiClient.listRepositoriesResult = WorkspaceApiResult.RateLimited(0L)
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(
            login = "dorai-user",
            accessToken = "ghs_tok",
            refreshToken = null,
        )
        val vm = buildVm(apiClient = apiClient, deviceFlow = deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        assertIs<GitHubDeviceFlowError.Network>(vm.state.value.error)
        vm.dismissError()
        assertNull(vm.state.value.error)
    }

    @Test
    fun `connect sets Error when device code request fails`() {
        val vault = FakeVault()
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.requestDeviceCodeResult =
            Result.failure(GitHubDeviceFlowException(GitHubDeviceFlowError.MissingClientId))
        val vm = buildVm(vault, deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)
        assertIs<GitHubDeviceFlowError.MissingClientId>(vm.state.value.error)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun `disconnect clears vault and resets state`() {
        val vault = FakeVault()
        vault.accessToken = "stored-token"
        vault.login = "stored-user"
        val vm = buildVm(vault = vault)

        vm.disconnect()

        assertTrue(vault.cleared)
        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.selectedFullName)
        assertTrue(vm.state.value.repositories.isEmpty())
        assertTrue(vm.state.value.installations.isEmpty())
    }

    @Test
    fun `selectRepository stores full name`() {
        val vm = buildVm()
        vm.selectRepository("owner/repo")
        assertEquals("owner/repo", vm.state.value.selectedFullName)
    }

    @Test
    fun `refreshRepositories returns empty when no installations`() {
        val vm = buildVm()
        vm.refreshRepositories()
        assertTrue(vm.state.value.repositories.isEmpty())
    }

    @Test
    fun `retry restarts connect from error state`() {
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.requestDeviceCodeResult =
            Result.failure(GitHubDeviceFlowException(GitHubDeviceFlowError.MissingClientId))
        val vm = buildVm(deviceFlow = deviceFlow)

        vm.connect()
        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)

        deviceFlow.requestDeviceCodeResult = Result.success(
            GitHubDeviceFlowState.AwaitingUser(
                userCode = "NEW-CODE",
                deviceCode = "DC-SECRET-NEW-CODE",
                verificationUri = "https://github.com/login/device",
                expiresIn = 900,
                interval = 5,
            ),
        )
        vm.retry()
        assertNotEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertNull(vm.state.value.error)
    }

    private fun testRepo() = GitHubRepository(
        id = 1,
        name = "repo",
        fullName = "owner/repo",
        owner = GitHubRepositoryOwner(login = "owner", id = 1, type = "Organization"),
        `private` = false,
        defaultBranch = "main",
        htmlUrl = "https://github.com/owner/repo",
    )

    private fun connectedVm(
        controller: FakeWorkspaceController = FakeWorkspaceController(),
    ): Pair<WorkspaceIntegrationViewModel, FakeWorkspaceController> {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val vm = buildVm(vault = vault, workspaceController = controller)
        return vm to controller
    }

    @Test
    fun `selectAndClone clones repository and marks success`() {
        val (vm, controller) = connectedVm()
        val repo = testRepo()

        vm.selectAndClone(repo, "myproject")

        assertEquals(repo, vm.state.value.selectedRepository)
        assertIs<CloneState.Success>(vm.state.value.cloneState)
        assertEquals("myproject", (vm.state.value.cloneState as CloneState.Success).project)
        assertNotNull(vm.state.value.lastSync)
        assertNull(vm.state.value.lastError)
        assertEquals(listOf("myproject" to "https://github.com/owner/repo.git"), controller.gitCloneCalls)
    }

    @Test
    fun `selectAndClone rejects invalid project name`() {
        val controller = FakeWorkspaceController()
        val vm = buildVm(workspaceController = controller)
        val repo = testRepo()

        vm.selectAndClone(repo, "../evil")

        assertIs<CloneState.Failure>(vm.state.value.cloneState)
        assertNotNull(vm.state.value.lastError)
        assertNull(vm.state.value.selectedRepository)
        assertTrue(controller.gitCloneCalls.isEmpty())
    }

    @Test
    fun `selectAndClone fails when not connected`() {
        val controller = FakeWorkspaceController()
        val vm = buildVm(workspaceController = controller)
        val repo = testRepo()

        vm.selectAndClone(repo, "myproject")

        assertIs<CloneState.Failure>(vm.state.value.cloneState)
        assertEquals("Not connected to Workspace", vm.state.value.lastError)
        assertNull(vm.state.value.selectedRepository)
        assertTrue(controller.gitCloneCalls.isEmpty())
    }

    @Test
    fun `clone failure rolls back selected repository and sets error`() {
        val controller = FakeWorkspaceController().apply {
            cloneResult = WorkspaceGitResult(error = WorkspaceGitError.Failed)
        }
        val (vm, _) = connectedVm(controller)
        val repo = testRepo()

        vm.selectAndClone(repo, "myproject")

        assertIs<CloneState.Failure>(vm.state.value.cloneState)
        assertNotNull(vm.state.value.lastError)
        assertNull(vm.state.value.selectedRepository)
        assertEquals(1, controller.gitCloneCalls.size)
    }

    @Test
    fun `sync stamps lastSync on fetch and pull success`() {
        val controller = FakeWorkspaceController()
        val (vm, _) = connectedVm(controller)
        val repo = testRepo()

        vm.selectAndClone(repo, "myproject")
        vm.sync()

        // Actions target the folder actually cloned (the user-edited name), not the repo name.
        assertEquals(listOf("myproject"), controller.gitFetchCalls)
        assertEquals(listOf("myproject"), controller.gitPullCalls)
        assertNotNull(vm.state.value.lastSync)
        assertNull(vm.state.value.lastError)
    }

    @Test
    fun `refreshGitStatus records error when git status fails`() {
        val controller = FakeWorkspaceController().apply {
            gitStatusResult = WorkspaceGitResult(error = WorkspaceGitError.NotRepository)
        }
        val (vm, _) = connectedVm(controller)
        val repo = testRepo()

        vm.selectAndClone(repo, "myproject")
        vm.refreshGitStatus()

        assertEquals(listOf("myproject"), controller.gitStatusCalls)
        assertEquals("NotRepository", vm.state.value.lastError)
    }

    private fun writeVm(
        writePermission: Boolean,
    ): Triple<WorkspaceIntegrationViewModel, FakeApiClient, FakeWorkspaceController> {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val api = FakeApiClient().apply {
            installations = listOf(
                GitHubInstallation(
                    id = 1,
                    account = GitHubInstallationAccount(login = "org-a", id = 10, type = "Organization"),
                    permissions = if (writePermission) {
                        mapOf("pull_requests" to "write")
                    } else {
                        mapOf("pull_requests" to "read")
                    },
                ),
            )
        }
        val controller = FakeWorkspaceController()
        val vm = buildVm(vault = vault, apiClient = api, workspaceController = controller)
        return Triple(vm, api, controller)
    }

    @Test
    fun `write operations are refused by default`() {
        val (vm, controller) = connectedVm()
        vm.selectAndClone(testRepo(), "myproject")

        vm.gitCommit(listOf("file.txt"), "fix")
        vm.gitPush()

        assertTrue(controller.gitCommitCalls.isEmpty())
        assertTrue(controller.gitPushCalls.isEmpty())
        assertEquals("Write operations are disabled", vm.state.value.lastError)
    }

    @Test
    fun `gitCommit stages only explicit files after opt-in`() {
        val (vm, controller) = connectedVm()
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.gitCommit(listOf("file.txt", "src/Main.kt"), "feat: thing")

        assertEquals(listOf(Triple("myproject", listOf("file.txt", "src/Main.kt"), "feat: thing")), controller.gitCommitCalls)
        assertNull(vm.state.value.lastError)
    }

    @Test
    fun `gitPush pushes after opt-in`() {
        val (vm, controller) = connectedVm()
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.gitPush()

        assertEquals(listOf("myproject"), controller.gitPushCalls)
    }

    @Test
    fun `commit with blank message refused even when enabled`() {
        val (vm, controller) = connectedVm()
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.gitCommit(listOf("file.txt"), "   ")

        assertTrue(controller.gitCommitCalls.isEmpty())
        assertNotNull(vm.state.value.lastError)
    }

    @Test
    fun `commit with over-200-char message refused`() {
        val (vm, controller) = connectedVm()
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.gitCommit(listOf("file.txt"), "x".repeat(201))

        assertTrue(controller.gitCommitCalls.isEmpty())
        assertNotNull(vm.state.value.lastError)
    }

    @Test
    fun `createPullRequest refused by default`() {
        val (vm, api, _) = writeVm(writePermission = true)
        vm.selectAndClone(testRepo(), "myproject")

        vm.createPullRequest("Title", "feat/branch", "main", "body")

        assertEquals(0, api.createPullRequestCalls)
        assertEquals("Write operations are disabled", vm.state.value.lastError)
    }

    @Test
    fun `createPullRequest refused without installation write permission`() {
        val (vm, api, _) = writeVm(writePermission = false)
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.createPullRequest("Title", "feat/branch", "main", "body")

        assertEquals(0, api.createPullRequestCalls)
        assertNotNull(vm.state.value.lastError)
        assertTrue(vm.state.value.lastError!!.contains("Grant write permission"))
    }

    @Test
    fun `createPullRequest posts when enabled and permitted`() {
        val (vm, api, _) = writeVm(writePermission = true)
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.createPullRequest("My PR", "feat/branch", "main", "body")

        assertEquals(1, api.createPullRequestCalls)
        assertEquals("https://github.com/owner/repo/pull/7", vm.state.value.lastPullRequestUrl)
        assertNull(vm.state.value.lastError)
    }

    @Test
    fun `createPullRequest without repository selection refuses`() {
        val (vm, api, _) = writeVm(writePermission = true)
        vm.setWriteOperationsEnabled(true)

        vm.createPullRequest("Title", "feat/branch", "main", "body")

        assertEquals(0, api.createPullRequestCalls)
        assertEquals("Select a repository first", vm.state.value.lastError)
    }

    @Test
    fun `createPullRequest network exception surfaces an error instead of crashing`() {
        val (vm, api, _) = writeVm(writePermission = true)
        api.createPullRequestException = IllegalStateException("network down")
        vm.selectAndClone(testRepo(), "myproject")
        vm.setWriteOperationsEnabled(true)

        vm.createPullRequest("My PR", "feat/branch", "main", "body")

        assertEquals(1, api.createPullRequestCalls)
        assertEquals("Failed to create pull request", vm.state.value.lastError)
    }

    @Test
    fun `cancelDeviceFlow after a successful connect keeps the connected state`() {
        val vault = FakeVault()
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(
            login = "dorai-user",
            accessToken = "ghs_token_123",
            refreshToken = null,
        )
        val vm = buildVm(vault, deviceFlow)

        vm.connect()
        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)

        // The waiting card's dispose handler fires when the flow finishes; it must not
        // reset the terminal state the flow just reached.
        vm.cancelDeviceFlow()

        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        assertEquals("ghs_token_123", vault.accessToken)
    }

    @Test
    fun `cancelDeviceFlow keeps a terminal error visible`() {
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Error(GitHubDeviceFlowError.AccessDenied)
        val vm = buildVm(deviceFlow = deviceFlow)

        vm.connect()
        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)

        vm.cancelDeviceFlow()

        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)
        assertIs<GitHubDeviceFlowError.AccessDenied>(vm.state.value.error)
    }

    @Test
    fun `success without an access token never marks connected`() {
        val vault = FakeVault()
        val deviceFlow = FakeDeviceFlow()
        deviceFlow.pollForTokenResult = GitHubDeviceFlowState.Success(login = "dorai-user", accessToken = null)
        val vm = buildVm(vault, deviceFlow)

        vm.connect()

        assertEquals(GitHubConnectionStatus.Error, vm.state.value.connectionStatus)
        assertNull(vault.accessToken)
    }

    @Test
    fun `workspace controller exception during clone surfaces failure instead of staying in Cloning`() {
        val controller = FakeWorkspaceController().apply {
            cloneException = IllegalStateException("runner crashed")
        }
        val (vm, _) = connectedVm(controller)

        vm.selectAndClone(testRepo(), "myproject")

        assertIs<CloneState.Failure>(vm.state.value.cloneState)
        assertNull(vm.state.value.selectedRepository)
    }

    @Test
    fun `refreshRepositories merges all installations and createPullRequest uses selected repo installation permission`() {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val repo1 = testRepo().copy(
            id = 1,
            name = "repo1",
            fullName = "owner/repo1",
            htmlUrl = "https://github.com/owner/repo1",
        )
        val repo2 = testRepo().copy(
            id = 2,
            name = "repo2",
            fullName = "owner/repo2",
            htmlUrl = "https://github.com/owner/repo2",
        )
        val api = FakeApiClient().apply {
            installations = listOf(
                GitHubInstallation(1, GitHubInstallationAccount("org-a", 10, "Organization"), permissions = mapOf("pull_requests" to "read")),
                GitHubInstallation(2, GitHubInstallationAccount("org-b", 20, "Organization"), permissions = mapOf("pull_requests" to "write")),
            )
            repositoriesByInstallation = mapOf(
                1L to WorkspaceApiResult.Success(listOf(repo1)),
                2L to WorkspaceApiResult.Success(listOf(repo2)),
            )
        }
        val vm = buildVm(vault = vault, apiClient = api)
        vm.refreshInstallations()

        assertEquals(listOf("owner/repo1", "owner/repo2"), vm.state.value.repositories.map { it.fullName })

        vm.selectAndClone(repo2, "repo2")
        vm.setWriteOperationsEnabled(true)
        vm.createPullRequest("My PR", "feat/branch", "main", "body")

        assertEquals(1, api.createPullRequestCalls)
        assertEquals("owner", api.lastCreatePullRequestOwner)
        assertEquals("repo2", api.lastCreatePullRequestRepo)
        assertNull(vm.state.value.lastError)
        assertEquals("https://github.com/owner/repo/pull/7", vm.state.value.lastPullRequestUrl)
    }

    @Test
    fun `createPullRequest is denied for repo from read-only installation when another installation can write`() {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val repo1 = testRepo().copy(id = 1, name = "repo1", fullName = "owner/repo1", htmlUrl = "https://github.com/owner/repo1")
        val repo2 = testRepo().copy(id = 2, name = "repo2", fullName = "owner/repo2", htmlUrl = "https://github.com/owner/repo2")
        val api = FakeApiClient().apply {
            installations = listOf(
                GitHubInstallation(1, GitHubInstallationAccount("org-a", 10, "Organization"), permissions = mapOf("pull_requests" to "read")),
                GitHubInstallation(2, GitHubInstallationAccount("org-b", 20, "Organization"), permissions = mapOf("pull_requests" to "write")),
            )
            repositoriesByInstallation = mapOf(
                1L to WorkspaceApiResult.Success(listOf(repo1)),
                2L to WorkspaceApiResult.Success(listOf(repo2)),
            )
        }
        val vm = buildVm(vault = vault, apiClient = api)
        vm.refreshInstallations()
        vm.selectAndClone(repo1, "repo1")
        vm.setWriteOperationsEnabled(true)

        vm.createPullRequest("My PR", "feat/branch", "main", "body")

        assertEquals(0, api.createPullRequestCalls)
        assertEquals("Grant write permission in GitHub App settings (Pull requests: Write), then try again", vm.state.value.lastError)
    }

    @Test
    fun `selectRepository resolves loaded repo and clears stale selection when not found`() {
        val (vm, _) = connectedVm()
        val repo = testRepo()
        vm.selectAndClone(repo, "myproject")

        vm.selectRepository("owner/missing")

        assertEquals("owner/missing", vm.state.value.selectedFullName)
        assertNull(vm.state.value.selectedRepository)
    }

    @Test
    fun `refreshInstallations with no installations clears repos without looping`() {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val api = FakeApiClient().apply { installations = emptyList() }
        val vm = buildVm(vault = vault, apiClient = api)

        vm.refreshInstallations()

        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        assertTrue(vm.state.value.repositories.isEmpty())
        assertNull(vm.state.value.selectedRepository)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `unauthorized installations refresh clears dead session and asks user to reconnect`() {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val api = FakeApiClient()
        val vm = buildVm(vault = vault, apiClient = api)
        api.listInstallationsResult = WorkspaceApiResult.Unauthorized

        vm.refreshInstallations()

        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertTrue(vault.cleared)
        assertNull(vault.accessToken)
        assertTrue(vm.state.value.installations.isEmpty())
        assertTrue(vm.state.value.repositories.isEmpty())
        assertNull(vm.state.value.selectedRepository)
        assertNull(vm.state.value.selectedFullName)
        val error = vm.state.value.error
        assertIs<GitHubDeviceFlowError.Network>(error)
        assertTrue(error.message.contains("session expired"))
    }

    @Test
    fun `unauthorized repository refresh clears dead session and asks user to reconnect`() {
        val vault = FakeVault().apply {
            accessToken = "ghs_tok_123"
            login = "dorai-user"
        }
        val api = FakeApiClient()
        val vm = buildVm(vault = vault, apiClient = api)
        vm.refreshInstallations()
        assertEquals(GitHubConnectionStatus.Connected, vm.state.value.connectionStatus)
        api.listRepositoriesResult = WorkspaceApiResult.Unauthorized

        vm.refreshRepositories()

        assertEquals(GitHubConnectionStatus.NotConnected, vm.state.value.connectionStatus)
        assertTrue(vault.cleared)
        assertNull(vault.accessToken)
        assertTrue(vm.state.value.installations.isEmpty())
        assertTrue(vm.state.value.repositories.isEmpty())
        assertNull(vm.state.value.selectedRepository)
        assertNull(vm.state.value.selectedFullName)
        val error = vm.state.value.error
        assertIs<GitHubDeviceFlowError.Network>(error)
        assertTrue(error.message.contains("session expired"))
    }
}
