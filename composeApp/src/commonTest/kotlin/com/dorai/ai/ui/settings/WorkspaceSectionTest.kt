package com.dorai.ai.ui.settings

import com.dorai.ai.source.GitHubConnectionStatus
import com.dorai.ai.source.GitHubDeviceFlowError
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.settings_workspace_error_network
import dorai.composeapp.generated.resources.settings_workspace_error_session_expired
import dorai.composeapp.generated.resources.settings_workspace_no_repositories
import dorai.composeapp.generated.resources.settings_workspace_no_repositories_hint
import dorai.composeapp.generated.resources.settings_workspace_reconnect
import dorai.composeapp.generated.resources.settings_workspace_repositories_error
import dorai.composeapp.generated.resources.settings_workspace_repositories_not_connected
import dorai.composeapp.generated.resources.settings_workspace_retry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The repository-list empty copy follows the connection status: only a list that actually
 * loaded may read as "no repositories found". While not connected there is nothing to find
 * yet, and after a failed connection that copy contradicts the "Connection failed" card —
 * the screen used to blame the account for what is really a connection error.
 */
class WorkspaceSectionTest {

    @Test
    fun `connected but empty explains the missing installation`() {
        assertEquals(
            Res.string.settings_workspace_no_repositories_hint,
            repositoryEmptyMessageRes(GitHubConnectionStatus.Connected),
        )
    }

    @Test
    fun `error state points at retry instead of claiming no repositories`() {
        assertEquals(
            Res.string.settings_workspace_repositories_error,
            repositoryEmptyMessageRes(GitHubConnectionStatus.Error),
        )
    }

    @Test
    fun `error state never reuses the empty-list copy`() {
        assertNotEquals(
            Res.string.settings_workspace_no_repositories,
            repositoryEmptyMessageRes(GitHubConnectionStatus.Error),
        )
    }

    @Test
    fun `not connected tells the user to connect first`() {
        assertEquals(
            Res.string.settings_workspace_repositories_not_connected,
            repositoryEmptyMessageRes(GitHubConnectionStatus.NotConnected),
        )
    }

    @Test
    fun `waiting for device authorization keeps the connect-first copy`() {
        assertEquals(
            Res.string.settings_workspace_repositories_not_connected,
            repositoryEmptyMessageRes(GitHubConnectionStatus.WaitingForDevice),
        )
    }

    @Test
    fun `workspace section composable is exposed`() {
        val reference: Any = ::WorkspaceSection
        assertTrue(reference.toString().contains("WorkspaceSection"))
    }

    @Test
    fun `session expired renders its dedicated message instead of generic network copy`() {
        assertEquals(
            Res.string.settings_workspace_error_session_expired,
            workspaceErrorMessageRes(GitHubDeviceFlowError.SessionExpired),
        )
        assertNotEquals(
            Res.string.settings_workspace_error_network,
            workspaceErrorMessageRes(GitHubDeviceFlowError.SessionExpired),
        )
    }

    @Test
    fun `session expired offers a Reconnect CTA while missing client id has no action`() {
        assertEquals(
            Res.string.settings_workspace_reconnect,
            workspaceErrorActionRes(GitHubDeviceFlowError.SessionExpired),
        )
        assertNull(workspaceErrorActionRes(GitHubDeviceFlowError.MissingClientId))
        assertEquals(
            Res.string.settings_workspace_retry,
            workspaceErrorActionRes(GitHubDeviceFlowError.Network("failed")),
        )
    }
}
