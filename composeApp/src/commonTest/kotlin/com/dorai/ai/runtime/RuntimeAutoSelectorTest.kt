package com.dorai.ai.runtime

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RuntimeAutoSelectorTest {

    private val shellCaps = RuntimeCapabilities(shell = true, cancellation = true, streaming = true)
    private val ptyCaps = shellCaps.copy(interactivePty = true)

    private fun availability(
        id: RuntimeProviderId,
        available: Boolean = true,
        reason: RuntimeBlockReason? = null,
        caps: RuntimeCapabilities = shellCaps,
        freeQuotaVerified: Boolean = true,
        quotaExhausted: Boolean = false,
    ) = RuntimeAvailability(
        providerId = id,
        available = available,
        blockReason = reason,
        capabilities = if (available) caps else RuntimeCapabilities.NONE,
        freeQuotaVerified = freeQuotaVerified,
        quotaExhausted = quotaExhausted,
    )

    @Test
    fun codespacesWinsWhenAvailableCapableAndQuotaVerified() {
        val selection = RuntimeAutoSelector.select(
            listOf(
                availability(RuntimeProviderId.CODESPACES),
                availability(RuntimeProviderId.E2B),
                availability(RuntimeProviderId.LOCAL, caps = ptyCaps),
            ),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.CODESPACES), selection)
    }

    @Test
    fun fallsBackToE2bWhenCodespacesPermissionMissing() {
        val selection = RuntimeAutoSelector.select(
            listOf(
                availability(
                    RuntimeProviderId.CODESPACES,
                    available = false,
                    reason = RuntimeBlockReason.PERMISSION_MISSING,
                ),
                availability(RuntimeProviderId.E2B),
                availability(RuntimeProviderId.LOCAL, caps = ptyCaps),
            ),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.E2B), selection)
    }

    @Test
    fun unverifiedCloudQuotaFailsClosedToLocal() {
        val selection = RuntimeAutoSelector.select(
            listOf(
                availability(RuntimeProviderId.CODESPACES, freeQuotaVerified = false),
                availability(RuntimeProviderId.E2B, freeQuotaVerified = false),
                availability(RuntimeProviderId.LOCAL, caps = ptyCaps),
            ),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.LOCAL), selection)
    }

    @Test
    fun exhaustedQuotaBlocksCloudEvenWhenVerifiedBefore() {
        val selection = RuntimeAutoSelector.select(
            listOf(
                availability(RuntimeProviderId.CODESPACES, quotaExhausted = true),
                availability(RuntimeProviderId.E2B, quotaExhausted = true),
                availability(RuntimeProviderId.LOCAL, caps = ptyCaps),
            ),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.LOCAL), selection)
    }

    @Test
    fun capabilityMismatchSkipsProvider() {
        val selection = RuntimeAutoSelector.select(
            availabilities = listOf(
                availability(RuntimeProviderId.CODESPACES, caps = shellCaps),
                availability(RuntimeProviderId.E2B, caps = shellCaps),
                availability(RuntimeProviderId.LOCAL, caps = ptyCaps),
            ),
            requirements = RuntimeRequirements(interactivePty = true),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.LOCAL), selection)
    }

    @Test
    fun blockedWhenNothingUsableReportsPerProviderReasons() {
        val selection = RuntimeAutoSelector.select(
            listOf(
                availability(
                    RuntimeProviderId.CODESPACES,
                    available = false,
                    reason = RuntimeBlockReason.TRANSPORT_UNPROVEN,
                ),
                availability(RuntimeProviderId.E2B, freeQuotaVerified = false),
                availability(
                    RuntimeProviderId.LOCAL,
                    available = false,
                    reason = RuntimeBlockReason.NOT_INSTALLED,
                ),
            ),
        )
        val blocked = assertIs<RuntimeSelection.Blocked>(selection)
        assertEquals(RuntimeBlockReason.TRANSPORT_UNPROVEN, blocked.reasons[RuntimeProviderId.CODESPACES])
        assertEquals(RuntimeBlockReason.QUOTA_UNVERIFIED, blocked.reasons[RuntimeProviderId.E2B])
        assertEquals(RuntimeBlockReason.NOT_INSTALLED, blocked.reasons[RuntimeProviderId.LOCAL])
    }

    @Test
    fun missingProviderEntryIsUnavailableNotCrash() {
        val selection = RuntimeAutoSelector.select(
            listOf(availability(RuntimeProviderId.LOCAL, caps = ptyCaps)),
        )
        assertEquals(RuntimeSelection.Selected(RuntimeProviderId.LOCAL), selection)
    }
}

class RuntimePathSafetyTest {

    @Test
    fun acceptsOrdinaryRelativePaths() {
        assertEquals("src/main/App.kt", RuntimePathSafety.safeRelativePath("src/main/App.kt"))
        assertEquals("src/main/App.kt", RuntimePathSafety.safeRelativePath("./src/main/App.kt"))
        assertEquals("a/b.txt", RuntimePathSafety.safeRelativePath("a//b.txt"))
    }

    @Test
    fun rejectsTraversalAbsoluteAndDrivePaths() {
        assertEquals(null, RuntimePathSafety.safeRelativePath("../secret.txt"))
        assertEquals(null, RuntimePathSafety.safeRelativePath("a/../../secret.txt"))
        assertEquals(null, RuntimePathSafety.safeRelativePath("/etc/passwd"))
        assertEquals(null, RuntimePathSafety.safeRelativePath("C:/Users/x/secret.txt"))
        assertEquals(null, RuntimePathSafety.safeRelativePath(""))
        assertEquals(null, RuntimePathSafety.safeRelativePath("a\\b.txt"))
    }

    @Test
    fun secretFilesAreNeverSyncable() {
        assertTrue(RuntimePathSafety.isSecretPath(".env"))
        assertTrue(RuntimePathSafety.isSecretPath("config/.env.production"))
        assertTrue(RuntimePathSafety.isSecretPath("certs/server.pem"))
        assertTrue(RuntimePathSafety.isSecretPath("home/id_rsa"))
        assertTrue(RuntimePathSafety.isSecretPath(".git-credentials"))
        assertTrue(!RuntimePathSafety.isSyncable(".env"))
        assertTrue(RuntimePathSafety.isSyncable("src/App.kt"))
    }
}

class RuntimeSyncPlannerTest {

    @Test
    fun plansUploadsDownloadsAndUnchangedByHash() {
        val plan = RuntimeSyncPlanner.plan(
            localHashes = mapOf("a.kt" to "h1", "same.kt" to "hs", "only-local.kt" to "hl"),
            remoteHashes = mapOf("a.kt" to "h1", "same.kt" to "hs", "only-remote.kt" to "hr"),
        )
        assertEquals(listOf("only-local.kt"), plan.uploads)
        assertEquals(listOf("only-remote.kt"), plan.downloads)
        assertEquals(listOf("a.kt", "same.kt"), plan.unchanged)
        assertTrue(plan.conflicts.isEmpty())
        assertTrue(plan.skipped.isEmpty())
    }

    @Test
    fun divergentHashesAreConflictsNeverSilentOverwrites() {
        val plan = RuntimeSyncPlanner.plan(
            localHashes = mapOf("shared.kt" to "local"),
            remoteHashes = mapOf("shared.kt" to "remote"),
        )
        assertEquals(listOf("shared.kt"), plan.conflicts)
        assertTrue(plan.uploads.isEmpty())
        assertTrue(plan.downloads.isEmpty())
    }

    @Test
    fun secretsAndUnsafePathsAreSkipped() {
        val plan = RuntimeSyncPlanner.plan(
            localHashes = mapOf(".env" to "h", "../escape.kt" to "h", "ok.kt" to "h2"),
            remoteHashes = emptyMap(),
        )
        assertEquals(listOf("../escape.kt", ".env"), plan.skipped)
        assertEquals(listOf("ok.kt"), plan.uploads)
    }
}

class LocalShellCommandTest {

    private fun request(
        command: List<String>,
        workingDir: String = ".",
        env: Map<String, String> = emptyMap(),
    ) = RuntimeExecutionRequest(
        sessionId = "s1",
        command = command,
        workingDir = workingDir,
        env = env,
        idempotencyKey = "k1",
        attemptId = "a1",
    )

    @Test
    fun singleShellStringPassesThroughVerbatim() {
        val rendered = LocalShellCommand.render(request(listOf("cd /tmp && pwd")))
        assertEquals("cd /tmp && pwd", rendered.display)
        assertEquals("cd /tmp && pwd", rendered.wrapped)
    }

    @Test
    fun workingDirAndEnvBecomeQuotedPrefixDisplayStaysUnwrapped() {
        val rendered = LocalShellCommand.render(
            request(listOf("make test"), workingDir = "/root/projects/app", env = mapOf("CI" to "true")),
        )
        assertEquals("make test", rendered.display)
        assertEquals("cd '/root/projects/app' && CI='true' make test", rendered.wrapped)
    }

    @Test
    fun argvElementsAreSingleQuotedAndInvalidEnvKeysDropped() {
        val rendered = LocalShellCommand.render(
            request(
                command = listOf("echo", "it's fine"),
                env = mapOf("GOOD_KEY" to "v", "BAD-KEY" to "x"),
            ),
        )
        assertEquals("'echo' 'it'\\''s fine'", rendered.display)
        assertEquals("GOOD_KEY='v' 'echo' 'it'\\''s fine'", rendered.wrapped)
    }
}

class FailClosedProvidersTest {

    private fun request() = RuntimeExecutionRequest(
        sessionId = "s1",
        command = listOf("echo", "hi"),
        idempotencyKey = "k1",
        attemptId = "a1",
    )

    @Test
    fun codespacesDefaultsToPermissionMissingAndNeverExecutes() = runTest {
        val provider = CodespacesRuntimeProvider()
        val availability = provider.probe()
        assertTrue(!availability.available)
        assertEquals(RuntimeBlockReason.PERMISSION_MISSING, availability.blockReason)

        val result = provider.execute(request())
        assertTrue(!result.success)
        assertEquals(RuntimeBlockReason.PERMISSION_MISSING, result.blockedReason)
        assertEquals("a1", result.attemptId)
    }

    @Test
    fun codespacesPermissionWithoutTransportIsTransportUnproven() = runTest {
        val provider = CodespacesRuntimeProvider(
            CloudRuntimeProbeSource { CloudRuntimeProbe(permissionGranted = true) },
        )
        assertEquals(RuntimeBlockReason.TRANSPORT_UNPROVEN, provider.probe().blockReason)
    }

    @Test
    fun e2bDefaultsToCredentialsUnavailable() = runTest {
        val provider = E2BRuntimeProvider()
        val availability = provider.probe()
        assertTrue(!availability.available)
        assertEquals(RuntimeBlockReason.CREDENTIALS_UNAVAILABLE, availability.blockReason)
        assertTrue(!provider.execute(request()).success)
    }

    @Test
    fun e2bCredentialWithoutVerifiedCreditsIsCreditsUnverified() = runTest {
        val provider = E2BRuntimeProvider(
            CloudRuntimeProbeSource { CloudRuntimeProbe(credentialConfigured = true) },
        )
        assertEquals(RuntimeBlockReason.CREDITS_UNVERIFIED, provider.probe().blockReason)
    }

    @Test
    fun localUnwiredIsNotInstalledAndExecuteIsBlockedNotFaked() = runTest {
        val provider = LocalRuntimeProvider()
        assertEquals(RuntimeBlockReason.NOT_INSTALLED, provider.probe().blockReason)
        val result = provider.execute(request())
        assertTrue(!result.success)
        assertEquals(RuntimeBlockReason.NOT_INSTALLED, result.blockedReason)
    }

    @Test
    fun localDelegatesToHostExecutorWhenWired() = runTest {
        val provider = LocalRuntimeProvider(
            executor = LocalShellExecutor { req ->
                RuntimeExecutionResult(
                    providerId = RuntimeProviderId.LOCAL,
                    success = true,
                    stdout = "ok",
                    exitCode = 0,
                    attemptId = req.attemptId,
                )
            },
            installed = { true },
        )
        assertTrue(provider.probe().available)
        val result = provider.execute(request())
        assertTrue(result.success)
        assertEquals("ok", result.stdout)
    }

    @Test
    fun registryProbesFailClosedByDefaultAndSelectsNothing() = runTest {
        val registry = RuntimeProviderRegistry(
            listOf(CodespacesRuntimeProvider(), E2BRuntimeProvider(), LocalRuntimeProvider()),
        )
        val selection = registry.select()
        val blocked = assertIs<RuntimeSelection.Blocked>(selection)
        assertEquals(3, blocked.reasons.size)
    }

    @Test
    fun eventSequencerIsMonotonic() {
        var now = 100L
        val sequencer = RuntimeEventSequencer { now }
        val first = sequencer.next(RuntimeProviderId.LOCAL, "s", null, RuntimeEventType.TASK_STARTED)
        now = 200L
        val second = sequencer.next(RuntimeProviderId.LOCAL, "s", "t1", RuntimeEventType.TASK_COMPLETED)
        assertEquals(1L, first.sequence)
        assertEquals(2L, second.sequence)
        assertEquals(100L, first.timestampMs)
        assertEquals(200L, second.timestampMs)
        assertTrue(first.id != second.id)
    }
}
