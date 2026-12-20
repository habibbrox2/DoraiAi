package com.dorai.ai.source

import android.content.Context
import org.koin.java.KoinJavaComponent.inject
import java.io.File
import java.util.UUID

actual fun createGitCredentialBroker(): GitCredentialBroker = AndroidGitCredentialBroker()

private class AndroidGitCredentialBroker : GitCredentialBroker {

    private val context: Context by inject(Context::class.java)

    override fun credentialGitConfigArgs(command: List<String>): GitCredentialBroker.CredentialContext {
        val vault = createGitHubTokenVault()
        val token = vault.readAccessToken() ?: error("No GitHub access token in vault")

        val dir = context.cacheDir
        val random = UUID.randomUUID().toString().substring(0, 8)

        val tFile = File(dir, "git-credential-token-$random")
        ownerOnly(tFile)
        tFile.writeText(token)

        val hFile = File(dir, "git-credential-helper-$random.sh")
        // Same host check as the desktop helper: answer only for github.com, so a repo
        // `insteadOf` redirect or proxy target cannot siphon the token.
        hFile.writeText(
            """#!/bin/sh
host=""
while IFS='=' read -r key value; do
    case "${'$'}key" in
        host) host="${'$'}value" ;;
    esac
done
if [ "${'$'}host" != "github.com" ]; then
    exit 0
fi
printf 'username=x-access-token\n'
printf 'password=%s\n' "$(cat '${tFile.absolutePath}')"
            """.trimIndent(),
        )

        // chmod 0600 equivalent: owner read/write/execute only.
        ownerOnly(hFile)
        hFile.setExecutable(true, false)

        val gitArgs = listOf("-c", "credential.helper=!${hFile.absolutePath}")

        return GitCredentialBroker.CredentialContext(
            gitArgs = gitArgs,
            release = {
                // Only this call's files: concurrent git commands own separate pairs.
                hFile.delete()
                tFile.delete()
            },
        )
    }

    private fun ownerOnly(file: File) {
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }
}
