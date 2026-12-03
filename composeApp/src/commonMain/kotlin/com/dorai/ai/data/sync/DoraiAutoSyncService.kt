package com.dorai.ai.data.sync

import com.dorai.ai.cloud.DoraiCloudClient
import com.dorai.ai.cloud.DoraiCloudSettingsSnapshotDto
import com.dorai.ai.data.AppSettings
import com.dorai.ai.data.DataRepository
import com.dorai.ai.data.ImportSection
import com.dorai.ai.data.exportToJson
import com.dorai.ai.data.importFromJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Coordinates the opt-in, client-side encrypted Dorai Cloud settings snapshot. */
class DoraiAutoSyncService(
    private val appSettings: AppSettings,
    private val dataRepository: DataRepository?,
    private val cloudClient: DoraiCloudClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun sync(token: String, userId: String): Result<SyncOutcome> = runCatching {
        val passphrase = appSettings.getDoraiCloudSyncPassphrase(userId)
            ?: error("Cloud sync passphrase is not configured")
        val payload = dataRepository?.exportSettingsToJson()?.let { json.parseToJsonElement(it).jsonObject }
            ?: appSettings.exportToJson(toolIds = emptyList(), sections = ImportSection.entries.toSet())
        val plaintext = json.encodeToString(JsonObject.serializer(), payload).encodeToByteArray()
        val envelope = encryptAesGcm(plaintext, deriveKeyFromPassphrase(passphrase), kotlin.time.Clock.System.now().toEpochMilliseconds())
        val checksum = envelope.checksum
        val lastHash = appSettings.getDoraiCloudSyncLastHash(userId)
        val remote = cloudClient.getSettings(token).getOrThrow().snapshot
        if (remote != null && remote.checksum != checksum && (remote.updatedAt ?: 0L) > appSettings.getDoraiCloudSyncRemoteTimestamp(userId)) {
            val remotePlaintext = decryptAesGcm(
                EncryptedSyncEnvelope(
                    iv = remote.iv,
                    ciphertext = remote.ciphertext,
                    checksum = remote.checksum,
                    updatedAt = remote.updatedAt ?: 0L,
                ),
                deriveKeyFromPassphrase(passphrase),
            )
            val remotePayload = json.decodeFromString(JsonObject.serializer(), remotePlaintext.decodeToString())
            if (dataRepository != null) {
                dataRepository.importSettingsFromJson(
                    json = json.encodeToString(JsonObject.serializer(), remotePayload),
                    sections = ImportSection.entries.toSet(),
                    replace = true,
                )
            } else {
                appSettings.importFromJson(remotePayload, toolIds = emptyList(), sections = ImportSection.entries.toSet())
            }
            appSettings.setDoraiCloudSyncLastHash(userId, remote.checksum)
            appSettings.setDoraiCloudSyncRemoteTimestamp(userId, remote.updatedAt ?: 0L)
            appSettings.setDoraiCloudSyncNeedsResolution(userId, false)
            return@runCatching SyncOutcome.Downloaded
        }
        if (checksum == lastHash) return@runCatching SyncOutcome.NoChanges
        cloudClient.putSettings(
            token,
            DoraiCloudSettingsSnapshotDto(
                iv = envelope.iv,
                ciphertext = envelope.ciphertext,
                checksum = envelope.checksum,
                updatedAt = envelope.updatedAt,
            ),
        ).getOrThrow()
        appSettings.setDoraiCloudSyncLastHash(userId, checksum)
        appSettings.setDoraiCloudSyncRemoteTimestamp(userId, envelope.updatedAt)
        appSettings.setDoraiCloudSyncNeedsResolution(userId, false)
        SyncOutcome.Uploaded
    }

    suspend fun inspectRemote(token: String, userId: String): Result<SyncOutcome> = runCatching {
        val remote = cloudClient.getSettings(token).getOrThrow()
        val snapshot = remote.snapshot ?: return@runCatching SyncOutcome.NoRemoteSnapshot
        val localHash = appSettings.getDoraiCloudSyncLastHash(userId)
        if (snapshot.checksum != localHash && (snapshot.updatedAt ?: 0L) > appSettings.getDoraiCloudSyncRemoteTimestamp(userId)) {
            appSettings.setDoraiCloudSyncNeedsResolution(userId, true)
            SyncOutcome.Conflict
        } else {
            SyncOutcome.NoChanges
        }
    }
}

enum class SyncOutcome { Uploaded, Downloaded, NoChanges, NoRemoteSnapshot, Conflict }
