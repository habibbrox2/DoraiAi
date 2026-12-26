package com.dorai.ai.data

import com.dorai.ai.cloud.DORAI_CLOUD_DEFAULT_URL
import com.dorai.ai.cloud.DoraiCloudOAuthPending
import com.dorai.ai.cloud.DoraiCloudOAuthPendingDto
import com.dorai.ai.cloud.DoraiCloudSession
import com.dorai.ai.cloud.DoraiCloudSessionDto
import com.dorai.ai.defaultUiScale
import com.dorai.ai.linux.LinuxDistro
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class ImportSection {
    SERVICES,
    SOUL,
    MEMORY,
    SCHEDULING,
    HEARTBEAT,
    EMAIL,
    SMS,
    SPLINTERLANDS,
    TOOLS,
    MCP,
    CONVERSATIONS,
}

enum class AppLanguage(val code: String, val displayName: String) {
    Bengali("bn", "বাংলা"),
    English("en", "English"),
}

/**
 * Stricter than [detectImportSections]: only includes sections that contain actual user data,
 * skipping ones that exist purely because of default feature-toggle flags (e.g. `sms_enabled = false`,
 * `splinterlands_enabled = false`, `mcp_servers = []`). Used to drive the Export preview dialog.
 */
fun detectExportableSections(json: JsonObject): Map<ImportSection, String?> {
    val sections = mutableMapOf<ImportSection, String?>()

    val configured = json["configured_services"]?.jsonArray
    if (configured != null && configured.isNotEmpty()) {
        sections[ImportSection.SERVICES] = "${configured.size}"
    }

    if (json["soul_text"] != null) {
        sections[ImportSection.SOUL] = null
    }

    val memories = json["agent_memories"]?.jsonArray
    if (memories != null && memories.isNotEmpty()) {
        sections[ImportSection.MEMORY] = "${memories.size}"
    }

    val tasks = json["scheduled_tasks"]?.jsonArray
    if (tasks != null && tasks.isNotEmpty()) {
        sections[ImportSection.SCHEDULING] = "${tasks.size}"
    }

    val heartbeatHasPrompt = json["heartbeat_prompt"] != null
    val heartbeatHasConfig = json["heartbeat_config"] != null
    val heartbeatHasLog = json["heartbeat_log"]?.jsonArray?.isNotEmpty() == true
    if (heartbeatHasPrompt || heartbeatHasConfig || heartbeatHasLog) {
        sections[ImportSection.HEARTBEAT] = null
    }

    val emails = json["email_accounts"]?.jsonArray
    if (emails != null && emails.isNotEmpty()) {
        sections[ImportSection.EMAIL] = "${emails.size}"
    }

    val smsEnabled = json["sms_enabled"]?.jsonPrimitive?.content?.toBoolean() == true
    val smsSendEnabled = json["sms_send_enabled"]?.jsonPrimitive?.content?.toBoolean() == true
    if (smsEnabled || smsSendEnabled) {
        sections[ImportSection.SMS] = null
    }

    if (json["splinterlands_account"] != null) {
        sections[ImportSection.SPLINTERLANDS] = null
    }

    val toolOverrides = json["tool_overrides"]?.jsonObject
    if (toolOverrides != null && toolOverrides.isNotEmpty()) {
        val enabled = toolOverrides.count { (_, v) ->
            try {
                v.jsonPrimitive.content.toBoolean()
            } catch (_: Exception) {
                false
            }
        }
        sections[ImportSection.TOOLS] = "$enabled"
    }

    val mcp = json["mcp_servers"]?.jsonArray
    if (mcp != null && mcp.isNotEmpty()) {
        sections[ImportSection.MCP] = "${mcp.size}"
    }

    val conversations = json["conversations"]?.jsonArray
    if (conversations != null && conversations.isNotEmpty()) {
        sections[ImportSection.CONVERSATIONS] = "${conversations.size}"
    }

    return sections
}

fun detectImportSections(json: JsonObject): Map<ImportSection, String?> {
    val sections = mutableMapOf<ImportSection, String?>()
    if (json["configured_services"] != null || json["current_service_id"] != null || json["free_fallback_enabled"] != null || json["instance_settings"] != null) {
        val count = json["configured_services"]?.jsonArray?.size
        sections[ImportSection.SERVICES] = count?.let { "$it" }
    }
    if (json["soul_text"] != null) {
        sections[ImportSection.SOUL] = null
    }
    if (json["memory_enabled"] != null || json["agent_memories"] != null) {
        val count = json["agent_memories"]?.jsonArray?.size
        sections[ImportSection.MEMORY] = count?.let { "$it" }
    }
    if (json["scheduling_enabled"] != null || json["scheduled_tasks"] != null) {
        val count = json["scheduled_tasks"]?.jsonArray?.size
        sections[ImportSection.SCHEDULING] = count?.let { "$it" }
    }
    if (json["heartbeat_config"] != null || json["heartbeat_prompt"] != null || json["heartbeat_log"] != null) {
        sections[ImportSection.HEARTBEAT] = null
    }
    if (json["email_enabled"] != null || json["email_accounts"] != null) {
        val count = json["email_accounts"]?.jsonArray?.size
        sections[ImportSection.EMAIL] = count?.let { "$it" }
    }
    if (json["sms_enabled"] != null || json["sms_poll_interval"] != null || json["sms_send_enabled"] != null) {
        sections[ImportSection.SMS] = null
    }
    if (json["splinterlands_enabled"] != null || json["splinterlands_account"] != null) {
        sections[ImportSection.SPLINTERLANDS] = null
    }
    if (json["tool_overrides"] != null) {
        val enabled = json["tool_overrides"]?.jsonObject?.count { (_, v) ->
            try {
                v.jsonPrimitive.content.toBoolean()
            } catch (_: Exception) {
                false
            }
        }
        sections[ImportSection.TOOLS] = enabled?.let { "$it" }
    }
    if (json["mcp_servers"] != null) {
        val count = json["mcp_servers"]?.jsonArray?.size
        sections[ImportSection.MCP] = count?.let { "$it" }
    }
    if (json["conversations"] != null) {
        val count = try {
            json["conversations"]?.jsonArray?.size
        } catch (_: Exception) {
            null
        }
        sections[ImportSection.CONVERSATIONS] = count?.let { "$it" }
    }
    return sections
}

data class ServiceInstance(
    val instanceId: String,
    val serviceId: String,
)

class AppSettings(internal val settings: Settings) {

    private val cloudSessionJson = Json { ignoreUnknownKeys = true }
    private val _localOnlyStorageFlow = MutableStateFlow(isLocalOnlyStorage())
    val localOnlyStorageFlow: StateFlow<Boolean> = _localOnlyStorageFlow

    // App open tracking
    fun trackAppOpen(): Int {
        val currentCount = settings.getInt(KEY_APP_OPENS, 0)
        val newCount = currentCount + 1
        settings.putInt(KEY_APP_OPENS, newCount)
        return newCount
    }

    // Tool enable/disable settings
    fun isToolEnabled(toolId: String, defaultEnabled: Boolean = true): Boolean = settings.getBoolean("$KEY_TOOL_PREFIX$toolId", defaultEnabled)

    fun setToolEnabled(toolId: String, enabled: Boolean) {
        settings.putBoolean("$KEY_TOOL_PREFIX$toolId", enabled)
    }

    fun getToolPermissions(): List<ToolPermission> {
        val json = settings.getStringOrNull(KEY_TOOL_PERMISSIONS) ?: return emptyList()
        return try {
            Json.decodeFromString<List<ToolPermission>>(json)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setToolPermissions(permissions: List<ToolPermission>) {
        settings.putString(KEY_TOOL_PERMISSIONS, Json.encodeToString(permissions))
    }

    fun getToolPermission(toolName: String, scope: String? = null): ToolPermission? {
        val permissions = getToolPermissions()
        return permissions.firstOrNull { it.toolName == toolName && it.scope == scope }
            ?: permissions.firstOrNull { it.toolName == toolName && it.scope == null }
    }

    fun setToolPermission(permission: ToolPermission) {
        val permissions = getToolPermissions().toMutableList()
        permissions.removeAll { it.toolName == permission.toolName && it.scope == permission.scope }
        permissions.add(permission)
        setToolPermissions(permissions)
    }

    /**
     * Writes a single tool permission in one call, so callers never have to assemble a
     * [ToolPermission] by hand.
     *
     * [enabled] maps onto the policy enum: `true` means the tool may run without asking
     * ([ToolPermissionPolicy.ALWAYS_ALLOW]), `false` restores the default "ask every time"
     * behaviour ([ToolPermissionPolicy.ASK_ALWAYS]).
     */
    fun setToolPermission(toolName: String, scope: String?, enabled: Boolean) {
        val policy = if (enabled) ToolPermissionPolicy.ALWAYS_ALLOW else ToolPermissionPolicy.ASK_ALWAYS
        setToolPermission(ToolPermission(toolName = toolName, scope = scope, policy = policy))
    }

    fun getConversationsJson(): String? = settings.getStringOrNull(KEY_CONVERSATIONS)

    fun setConversationsJson(json: String) {
        settings.putString(KEY_CONVERSATIONS, json)
    }

    fun removeConversationsJson() {
        settings.remove(KEY_CONVERSATIONS)
    }

    fun getCurrentConversationId(): String? = settings.getStringOrNull(KEY_CURRENT_CONVERSATION_ID)

    fun setCurrentConversationId(id: String?) {
        if (id == null) {
            settings.remove(KEY_CURRENT_CONVERSATION_ID)
        } else {
            settings.putString(KEY_CURRENT_CONVERSATION_ID, id)
        }
    }

    fun getCurrentInteractiveMode(): Boolean = settings.getBoolean(KEY_CURRENT_INTERACTIVE_MODE, false)

    fun setCurrentInteractiveMode(enabled: Boolean) {
        settings.putBoolean(KEY_CURRENT_INTERACTIVE_MODE, enabled)
    }

    fun isCurrentConversationMigrated(): Boolean = settings.getBoolean(KEY_CURRENT_CONVERSATION_MIGRATED, false)

    fun markCurrentConversationMigrated() {
        settings.putBoolean(KEY_CURRENT_CONVERSATION_MIGRATED, true)
    }

    fun getEncryptionKey(): ByteArray? {
        val encoded = settings.getStringOrNull(KEY_ENCRYPTION_KEY) ?: return null
        return try {
            @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
            kotlin.io.encoding.Base64.decode(encoded)
        } catch (_: Exception) {
            null
        }
    }

    // Free fallback
    fun isFreeFallbackEnabled(): Boolean = settings.getBoolean(KEY_FREE_FALLBACK_ENABLED, true)

    fun setFreeFallbackEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_FREE_FALLBACK_ENABLED, enabled)
    }

    fun getFreeMode(): FreeMode {
        val stored = settings.getStringOrNull(KEY_FREE_MODE) ?: return FreeMode.FAST
        return FreeMode.entries.find { it.name == stored } ?: FreeMode.FAST
    }

    fun setFreeMode(mode: FreeMode) {
        settings.putString(KEY_FREE_MODE, mode.name)
    }

    fun isFreeServicePrimary(): Boolean = settings.getBoolean(KEY_FREE_SERVICE_PRIMARY, false)

    fun setFreeServicePrimary(primary: Boolean) {
        settings.putBoolean(KEY_FREE_SERVICE_PRIMARY, primary)
    }

    fun getRoutingMode(): RoutingMode {
        val name = settings.getString(KEY_ROUTING_MODE, RoutingMode.MANUAL.name)
        return try {
            RoutingMode.valueOf(name)
        } catch (_: Exception) {
            RoutingMode.MANUAL
        }
    }

    fun setRoutingMode(mode: RoutingMode) {
        settings.putString(KEY_ROUTING_MODE, mode.name)
    }

    // Soul (system prompt)
    fun getSoulText(): String = settings.getString(KEY_SOUL, "")

    fun setSoulText(text: String) {
        settings.putString(KEY_SOUL, text)
    }

    // Memory
    fun isMemoryEnabled(): Boolean = settings.getBoolean(KEY_MEMORY_ENABLED, true)

    fun setMemoryEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_MEMORY_ENABLED, enabled)
    }

    fun getMemoryInstructions(): String = settings.getString(KEY_MEMORY_INSTRUCTIONS, DEFAULT_MEMORY_INSTRUCTIONS)

    fun setMemoryInstructions(instructions: String) {
        settings.putString(KEY_MEMORY_INSTRUCTIONS, instructions)
    }

    // Supabase Vector Memory
    fun getSupabaseUrl(): String = settings.getString(KEY_SUPABASE_URL, "")
    fun setSupabaseUrl(url: String) {
        settings.putString(KEY_SUPABASE_URL, url)
    }

    fun getSupabaseAnonKey(): String = settings.getString(KEY_SUPABASE_ANON_KEY, "")
    fun setSupabaseAnonKey(key: String) {
        settings.putString(KEY_SUPABASE_ANON_KEY, key)
    }

    fun isSupabaseVectorMemoryEnabled(): Boolean = settings.getBoolean(KEY_SUPABASE_VECTOR_MEMORY_ENABLED, false)
    fun setSupabaseVectorMemoryEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SUPABASE_VECTOR_MEMORY_ENABLED, enabled)
    }

    // Dorai Cloud (first-party runtime backend)
    fun getDoraiCloudUrl(): String = settings.getString(KEY_DORAI_CLOUD_URL, DORAI_CLOUD_DEFAULT_URL)

    fun setDoraiCloudUrl(url: String) {
        settings.putString(KEY_DORAI_CLOUD_URL, url)
    }

    fun getDoraiCloudSession(): DoraiCloudSession? {
        val raw = settings.getString(KEY_DORAI_CLOUD_SESSION, "")
        if (raw.isBlank()) return null
        return try {
            val dto = cloudSessionJson.decodeFromString(DoraiCloudSessionDto.serializer(), raw)
            DoraiCloudSession(
                userId = dto.userId,
                email = dto.email,
                accessToken = dto.accessToken,
                refreshToken = dto.refreshToken,
                expiresAtEpochSeconds = dto.expiresAt,
            )
        } catch (e: Exception) {
            null
        }
    }

    fun setDoraiCloudSession(session: DoraiCloudSession?) {
        if (session == null) {
            settings.remove(KEY_DORAI_CLOUD_SESSION)
            return
        }
        val dto = DoraiCloudSessionDto(
            userId = session.userId,
            email = session.email,
            accessToken = session.accessToken,
            refreshToken = session.refreshToken,
            expiresAt = session.expiresAtEpochSeconds,
        )
        settings.putString(KEY_DORAI_CLOUD_SESSION, cloudSessionJson.encodeToString(DoraiCloudSessionDto.serializer(), dto))
    }

    // Dorai Cloud OAuth (PKCE) — the pending verifier is needed to redeem the
    // authorization code that arrives through the deep link.
    fun setDoraiCloudOAuthPending(pending: DoraiCloudOAuthPending?) {
        if (pending == null) {
            settings.remove(KEY_DORAI_CLOUD_OAUTH_PENDING)
            return
        }
        settings.putString(
            KEY_DORAI_CLOUD_OAUTH_PENDING,
            cloudSessionJson.encodeToString(
                DoraiCloudOAuthPendingDto.serializer(),
                DoraiCloudOAuthPendingDto(
                    code_verifier = pending.codeVerifier,
                    state = pending.state,
                    redirect_to = pending.redirectTo,
                ),
            ),
        )
    }

    fun getDoraiCloudOAuthPending(): DoraiCloudOAuthPending? {
        val raw = settings.getString(KEY_DORAI_CLOUD_OAUTH_PENDING, "")
        if (raw.isBlank()) return null
        return try {
            val dto = cloudSessionJson.decodeFromString(DoraiCloudOAuthPendingDto.serializer(), raw)
            DoraiCloudOAuthPending(
                codeVerifier = dto.code_verifier,
                state = dto.state,
                redirectTo = dto.redirect_to,
            )
        } catch (e: Exception) {
            null
        }
    }

    // Cloudflare Credentials for Embeddings / AI
    fun getCloudflareAccountId(): String {
        val direct = settings.getString(KEY_CLOUDFLARE_ACCOUNT_ID, "")
        if (direct.isNotBlank()) return direct
        val cfInstance = getConfiguredServiceInstances().firstOrNull {
            it.serviceId == "cloudflare" || it.serviceId == "cloudflare_ai_gateway"
        } ?: return ""
        return getInstanceBaseUrl(cfInstance.instanceId).trim()
    }

    fun setCloudflareAccountId(accountId: String) {
        settings.putString(KEY_CLOUDFLARE_ACCOUNT_ID, accountId)
    }

    fun getCloudflareApiToken(): String {
        val direct = settings.getString(KEY_CLOUDFLARE_API_TOKEN, "")
        if (direct.isNotBlank()) return direct
        val cfInstance = getConfiguredServiceInstances().firstOrNull {
            it.serviceId == "cloudflare" || it.serviceId == "cloudflare_ai_gateway"
        } ?: return ""
        return getInstanceApiKey(cfInstance.instanceId).trim()
    }

    fun setCloudflareApiToken(token: String) {
        settings.putString(KEY_CLOUDFLARE_API_TOKEN, token)
    }

    // Firebase Ops & Alerts
    fun getFirebaseProjectId(): String = settings.getString(KEY_FIREBASE_PROJECT_ID, "")
    fun setFirebaseProjectId(id: String) {
        settings.putString(KEY_FIREBASE_PROJECT_ID, id)
    }

    fun getFirebaseApiKey(): String = settings.getString(KEY_FIREBASE_API_KEY, "")
    fun setFirebaseApiKey(key: String) {
        settings.putString(KEY_FIREBASE_API_KEY, key)
    }

    fun getFcmDeviceToken(): String = settings.getString(KEY_FCM_DEVICE_TOKEN, "")
    fun setFcmDeviceToken(token: String) {
        settings.putString(KEY_FCM_DEVICE_TOKEN, token)
    }

    fun isFirebaseAlertsEnabled(): Boolean = settings.getBoolean(KEY_FIREBASE_ALERTS_ENABLED, false)
    fun setFirebaseAlertsEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_FIREBASE_ALERTS_ENABLED, enabled)
    }

    // Agent memories
    fun getMemoriesJson(): String = settings.getString(KEY_AGENT_MEMORIES, "[]")

    /**
     * Keeps a persisted JSON blob that no longer decodes (e.g. after a schema change without a
     * migration) under its own key, so the store's next write can't destroy the only copy.
     * Not part of settings export; recoverable by hand or by a later migration.
     */
    fun backupCorruptJson(label: String, raw: String) {
        settings.putString("$KEY_CORRUPT_JSON_BACKUP_PREFIX$label", raw)
    }

    fun setMemoriesJson(json: String) {
        settings.putString(KEY_AGENT_MEMORIES, json)
    }

    // Scheduling
    fun isSchedulingEnabled(): Boolean = settings.getBoolean(KEY_SCHEDULING_ENABLED, true)

    fun setSchedulingEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SCHEDULING_ENABLED, enabled)
    }

    // Dynamic UI
    fun isDynamicUiEnabled(): Boolean = settings.getBoolean(KEY_DYNAMIC_UI_ENABLED, true)

    fun setDynamicUiEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_DYNAMIC_UI_ENABLED, enabled)
    }

    // Chat restore behavior: true (default) — reopen the conversation that was
    // open when the app was closed; false — always start fresh.
    fun isRestoreLastChatEnabled(): Boolean = settings.getBoolean(KEY_RESTORE_LAST_CHAT, true)

    fun setRestoreLastChatEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_RESTORE_LAST_CHAT, enabled)
    }

    // Account privacy: true (default) — keep conversations/settings local-only unless sync is enabled.
    fun isLocalOnlyStorage(): Boolean = settings.getBoolean(KEY_LOCAL_ONLY_STORAGE, true)

    fun setLocalOnlyStorage(enabled: Boolean) {
        settings.putBoolean(KEY_LOCAL_ONLY_STORAGE, enabled)
        _localOnlyStorageFlow.value = enabled
    }

    /** Passphrase for end-to-end cloud sync, stored in the platform secure settings store. */
    fun getDoraiCloudSyncPassphrase(userId: String): String? = settings.getStringOrNull(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_PASSPHRASE_PREFIX, userId))

    fun setDoraiCloudSyncPassphrase(userId: String, passphrase: String?) {
        val key = doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_PASSPHRASE_PREFIX, userId)
        if (passphrase.isNullOrBlank()) settings.remove(key) else settings.putString(key, passphrase)
    }

    fun getDoraiCloudSyncLastHash(userId: String): String = settings.getString(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_HASH_PREFIX, userId), "")

    fun setDoraiCloudSyncLastHash(userId: String, hash: String) {
        settings.putString(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_HASH_PREFIX, userId), hash)
    }

    fun getDoraiCloudSyncRemoteTimestamp(userId: String): Long = settings.getLong(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_REMOTE_AT_PREFIX, userId), 0L)

    fun setDoraiCloudSyncRemoteTimestamp(userId: String, timestamp: Long) {
        settings.putLong(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_REMOTE_AT_PREFIX, userId), timestamp)
    }

    fun isDoraiCloudSyncNeedsResolution(userId: String): Boolean = settings.getBoolean(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_CONFLICT_PREFIX, userId), false)

    fun setDoraiCloudSyncNeedsResolution(userId: String, needed: Boolean) {
        settings.putBoolean(doraiCloudSyncKey(KEY_DORAI_CLOUD_SYNC_CONFLICT_PREFIX, userId), needed)
    }

    private fun doraiCloudSyncKey(prefix: String, userId: String): String = "$prefix${userId.trim()}"

    // App updates
    fun isAutoUpdateEnabled(): Boolean = settings.getBoolean(KEY_AUTO_UPDATE_ENABLED, false)

    fun setAutoUpdateEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_AUTO_UPDATE_ENABLED, enabled)
    }

    fun getLastAutoUpdateCheckMs(): Long = settings.getLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, 0L)

    fun setLastAutoUpdateCheckMs(value: Long) {
        settings.putLong(KEY_LAST_AUTO_UPDATE_CHECK_MS, value)
    }

    private val _appLanguageFlow = MutableStateFlow(loadInitialAppLanguage())
    val appLanguageFlow: StateFlow<AppLanguage> = _appLanguageFlow

    fun getAppLanguage(): AppLanguage = _appLanguageFlow.value

    fun setAppLanguage(language: AppLanguage) {
        settings.putString(KEY_APP_LANGUAGE, language.name)
        _appLanguageFlow.value = language
    }

    private fun loadInitialAppLanguage(): AppLanguage {
        val raw = settings.getString(KEY_APP_LANGUAGE, "")
        return AppLanguage.entries.firstOrNull { it.name == raw } ?: AppLanguage.Bengali
    }

    // Migration flags
    fun isMigrationComplete(): Boolean = settings.getBoolean(KEY_MIGRATION_COMPLETE, false)

    fun setMigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_MIGRATION_COMPLETE, complete)
    }

    fun isServicesMigrationComplete(): Boolean = settings.getBoolean(KEY_SERVICES_MIGRATION_COMPLETE, false)

    fun setServicesMigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_SERVICES_MIGRATION_COMPLETE, complete)
    }

    fun isInstanceMigrationComplete(): Boolean = settings.getBoolean(KEY_INSTANCE_MIGRATION_COMPLETE, false)

    fun setInstanceMigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_INSTANCE_MIGRATION_COMPLETE, complete)
    }

    fun isBaseUrlV1MigrationComplete(): Boolean = settings.getBoolean(KEY_BASE_URL_V1_MIGRATION_COMPLETE, false)

    fun setBaseUrlV1MigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_BASE_URL_V1_MIGRATION_COMPLETE, complete)
    }

    fun isCustomModelMigrationComplete(): Boolean = settings.getBoolean(KEY_CUSTOM_MODEL_MIGRATION_COMPLETE, false)

    fun setCustomModelMigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_CUSTOM_MODEL_MIGRATION_COMPLETE, complete)
    }

    fun isAutoModelAliasMigrationComplete(): Boolean = settings.getBoolean(KEY_AUTO_MODEL_ALIAS_MIGRATION_COMPLETE, false)

    fun setAutoModelAliasMigrationComplete(complete: Boolean) {
        settings.putBoolean(KEY_AUTO_MODEL_ALIAS_MIGRATION_COMPLETE, complete)
    }

    fun getTtsRate(): Float = settings.getFloat(KEY_TTS_RATE, 1.0f)
    fun setTtsRate(rate: Float) {
        settings.putFloat(KEY_TTS_RATE, rate.coerceIn(0.5f, 2.0f))
    }

    fun getTtsPitch(): Float = settings.getFloat(KEY_TTS_PITCH, 1.0f)
    fun setTtsPitch(pitch: Float) {
        settings.putFloat(KEY_TTS_PITCH, pitch.coerceIn(0.5f, 2.0f))
    }

    fun getTtsVolume(): Float = settings.getFloat(KEY_TTS_VOLUME, 1.0f)
    fun setTtsVolume(volume: Float) {
        settings.putFloat(KEY_TTS_VOLUME, volume.coerceIn(0.0f, 1.0f))
    }

    fun getTtsVoice(): String? = settings.getStringOrNull(KEY_TTS_VOICE)
    fun setTtsVoice(voice: String?) {
        if (voice == null) settings.remove(KEY_TTS_VOICE) else settings.putString(KEY_TTS_VOICE, voice)
    }

    // Voice model manifest (downloaded models + integrity state).
    fun getVoiceModelManifestJson(): String = settings.getString(KEY_VOICE_MODEL_MANIFEST, "")
    fun setVoiceModelManifestJson(json: String) {
        if (json.isBlank()) settings.remove(KEY_VOICE_MODEL_MANIFEST) else settings.putString(KEY_VOICE_MODEL_MANIFEST, json)
    }

    // Voice model downloads over mobile data. Default off: Voice Mode downloads
    // only over Wi-Fi unless the user opts in, and every mobile-data download
    // asks for confirmation first.
    fun isVoiceMobileDataAllowed(): Boolean = settings.getBoolean(KEY_VOICE_MOBILE_DATA_ALLOWED, false)

    fun setVoiceMobileDataAllowed(enabled: Boolean) {
        settings.putBoolean(KEY_VOICE_MOBILE_DATA_ALLOWED, enabled)
    }

    // Voice Mode. Off by default: the feature plan keeps it behind the toggle until
    // the on-device measurement gate has been signed off.
    private val _voiceModeEnabledFlow = MutableStateFlow(settings.getBoolean(KEY_VOICE_MODE_ENABLED, false))
    val voiceModeEnabledFlow: StateFlow<Boolean> = _voiceModeEnabledFlow

    fun isVoiceModeEnabled(): Boolean = settings.getBoolean(KEY_VOICE_MODE_ENABLED, false)

    fun setVoiceModeEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_VOICE_MODE_ENABLED, enabled)
        _voiceModeEnabledFlow.value = enabled
    }

    fun getTtsEnabled(): Boolean = settings.getBoolean(KEY_TTS_ENABLED, true)
    fun setTtsEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_TTS_ENABLED, enabled)
    }

    fun getTtsAutoPlay(): Boolean = settings.getBoolean(KEY_TTS_AUTO_PLAY, false)
    fun setTtsAutoPlay(enabled: Boolean) {
        settings.putBoolean(KEY_TTS_AUTO_PLAY, enabled)
    }

    // Daemon mode
    fun isDaemonEnabled(): Boolean = settings.getBoolean(KEY_DAEMON_ENABLED, false)

    fun setDaemonEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_DAEMON_ENABLED, enabled)
    }

    // Linux Sandbox
    fun isSandboxEnabled(): Boolean = settings.getBoolean(KEY_SANDBOX_ENABLED, true)

    fun setSandboxEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SANDBOX_ENABLED, enabled)
    }

    /**
     * Which distribution the shell integration runs in. Each keeps its own
     * install, so changing this points the sandbox at the other one rather than
     * replacing anything — and an install always records its own distro, which
     * is what everything downstream reads.
     */
    fun getSandboxDistro(): LinuxDistro = LinuxDistro.fromId(settings.getStringOrNull(KEY_SANDBOX_DISTRO))

    /**
     * The distribution the user actually picked, or null if they never have.
     * Sandboxes predating the picker never recorded one, and the default must
     * not be mistaken for a choice — it would point them away from the Linux
     * they have been using all along.
     */
    fun getSandboxDistroOrNull(): LinuxDistro? = settings.getStringOrNull(KEY_SANDBOX_DISTRO)
        ?.let { id -> LinuxDistro.entries.firstOrNull { it.id == id } }

    fun setSandboxDistro(distro: LinuxDistro) {
        settings.putString(KEY_SANDBOX_DISTRO, distro.id)
    }

    /**
     * Workspace's "Open with" choice — the agent a freshly opened project starts,
     * or null for a plain shell. Stored as an empty string so "never picked" and
     * "picked the shell" both come back as null.
     */
    fun getWorkspaceLaunchAgent(): String? = settings.getStringOrNull(KEY_WORKSPACE_LAUNCH_AGENT)?.takeIf { it.isNotEmpty() }

    fun setWorkspaceLaunchAgent(agentId: String?) {
        settings.putString(KEY_WORKSPACE_LAUNCH_AGENT, agentId.orEmpty())
    }

    fun getScheduledTasksJson(): String = settings.getString(KEY_SCHEDULED_TASKS, "[]")

    fun setScheduledTasksJson(json: String) {
        settings.putString(KEY_SCHEDULED_TASKS, json)
    }

    // Heartbeat config
    fun getHeartbeatConfigJson(): String = settings.getString(KEY_HEARTBEAT_CONFIG, "")

    fun setHeartbeatConfigJson(json: String) {
        settings.putString(KEY_HEARTBEAT_CONFIG, json)
    }

    // Heartbeat log
    fun getHeartbeatLogJson(): String = settings.getString(KEY_HEARTBEAT_LOG, "")

    fun setHeartbeatLogJson(json: String) {
        settings.putString(KEY_HEARTBEAT_LOG, json)
    }

    // Heartbeat prompt
    fun getHeartbeatPrompt(): String = settings.getString(KEY_HEARTBEAT_PROMPT, "")

    fun setHeartbeatPrompt(text: String) {
        settings.putString(KEY_HEARTBEAT_PROMPT, text)
    }

    // MCP Servers
    fun getMcpServersJson(): String = settings.getString(KEY_MCP_SERVERS, "")

    fun setMcpServersJson(json: String) {
        settings.putString(KEY_MCP_SERVERS, json)
    }

    // Recent chat prompt suggestions (local/device history for empty-state chips).
    fun getRecentChatPrompts(): List<String> {
        val raw = settings.getString(KEY_RECENT_CHAT_PROMPTS, "[]")
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray
                .mapNotNull { el ->
                    (el as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf(String::isNotEmpty)
                }
                .map { it.replace(Regex("\\s+"), " ") }
                .filter { it.length >= 3 }
                .distinctBy { it.lowercase() }
                .take(MAX_RECENT_CHAT_PROMPTS)
        }.getOrDefault(emptyList())
    }

    fun recordRecentChatPrompt(prompt: String) {
        val normalized = prompt.trim().replace(Regex("\\s+"), " ")
        if (normalized.length < 3 || normalized.length > 1000) return
        val existing = getRecentChatPrompts()
        if (existing.firstOrNull()?.equals(normalized, ignoreCase = true) == true) return
        val deduped = buildList {
            add(normalized)
            existing.forEach { item ->
                if (!item.equals(normalized, ignoreCase = true)) add(item)
            }
        }.take(MAX_RECENT_CHAT_PROMPTS)
        runCatching {
            settings.putString(KEY_RECENT_CHAT_PROMPTS, Json.encodeToString(deduped))
        }
    }

    fun clearRecentChatPrompts() {
        runCatching { settings.remove(KEY_RECENT_CHAT_PROMPTS) }
    }

    // UI Scale
    private val _uiScaleFlow = MutableStateFlow(settings.getFloat(KEY_UI_SCALE, defaultUiScale))
    val uiScaleFlow: StateFlow<Float> = _uiScaleFlow

    fun getUiScale(): Float = _uiScaleFlow.value

    fun setUiScale(scale: Float) {
        settings.putFloat(KEY_UI_SCALE, scale)
        _uiScaleFlow.value = scale
    }

    // UI v2 Migration Flag (cut-over enabled by default)
    // @deprecated UI v2 is now unconditional in App.kt; kept for persisted-settings compatibility only.
    @Deprecated("UI v2 is unconditional (App.kt); flag kept for migration compatibility")
    private val _uiV2Flow = MutableStateFlow(settings.getBoolean(KEY_UI_V2, true))

    @Deprecated("UI v2 is unconditional (App.kt); flag kept for migration compatibility")
    val uiV2Flow: StateFlow<Boolean> = _uiV2Flow

    @Deprecated("UI v2 is unconditional (App.kt); flag kept for migration compatibility")
    fun isUiV2Enabled(): Boolean = _uiV2Flow.value

    @Deprecated("UI v2 is unconditional (App.kt); flag kept for migration compatibility")
    fun setUiV2Enabled(enabled: Boolean) {
        settings.putBoolean(KEY_UI_V2, enabled)
        _uiV2Flow.value = enabled
    }

    // Agent Policy & Modes (UI v2)
    fun getDefaultAgentMode(): String = settings.getString(KEY_DEFAULT_AGENT_MODE, "build")

    fun setDefaultAgentMode(mode: String) {
        settings.putString(KEY_DEFAULT_AGENT_MODE, mode)
    }

    fun getApprovalPolicy(): String = settings.getString(KEY_APPROVAL_POLICY, "edits")

    fun setApprovalPolicy(policy: String) {
        settings.putString(KEY_APPROVAL_POLICY, policy)
    }

    fun isTimelineEnabled(): Boolean = settings.getBoolean(KEY_TIMELINE_ENABLED, true)

    fun setTimelineEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_TIMELINE_ENABLED, enabled)
    }

    fun isAutoReadEnabled(): Boolean = settings.getBoolean(KEY_AUTOREAD_ENABLED, true)

    fun setAutoReadEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_AUTOREAD_ENABLED, enabled)
    }

    // Email
    fun isEmailEnabled(): Boolean = settings.getBoolean(KEY_EMAIL_ENABLED, true)

    fun setEmailEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_EMAIL_ENABLED, enabled)
    }

    fun getEmailAccountsJson(): String = settings.getString(KEY_EMAIL_ACCOUNTS, "")

    fun setEmailAccountsJson(json: String) {
        settings.putString(KEY_EMAIL_ACCOUNTS, json)
    }

    fun getEmailPassword(accountId: String): String = settings.getString("${KEY_EMAIL_PASSWORD_PREFIX}$accountId", "")

    fun setEmailPassword(accountId: String, password: String) {
        settings.putString("${KEY_EMAIL_PASSWORD_PREFIX}$accountId", password)
    }

    fun removeEmailPassword(accountId: String) {
        settings.remove("${KEY_EMAIL_PASSWORD_PREFIX}$accountId")
    }

    fun getEmailSyncStateJson(accountId: String): String = settings.getString("${KEY_EMAIL_SYNC_PREFIX}$accountId", "")

    fun setEmailSyncStateJson(accountId: String, json: String) {
        settings.putString("${KEY_EMAIL_SYNC_PREFIX}$accountId", json)
    }

    fun getEmailPollIntervalMinutes(): Int = settings.getInt(KEY_EMAIL_POLL_INTERVAL, 15)

    fun setEmailPollIntervalMinutes(minutes: Int) {
        settings.putInt(KEY_EMAIL_POLL_INTERVAL, minutes)
    }

    fun getEmailPendingJson(): String = settings.getString(KEY_EMAIL_PENDING, "")

    fun setEmailPendingJson(json: String) {
        settings.putString(KEY_EMAIL_PENDING, json)
    }

    // SMS (FOSS-only, Android-only — settings layer is platform-agnostic, feature gate
    // is enforced by the READ_SMS permission being declared only in foss/AndroidManifest.xml)
    fun isSmsEnabled(): Boolean = settings.getBoolean(KEY_SMS_ENABLED, false)

    fun setSmsEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SMS_ENABLED, enabled)
    }

    fun getSmsPollIntervalMinutes(): Int = settings.getInt(KEY_SMS_POLL_INTERVAL, 15)

    fun setSmsPollIntervalMinutes(minutes: Int) {
        settings.putInt(KEY_SMS_POLL_INTERVAL, minutes)
    }

    fun getSmsPendingJson(): String = settings.getString(KEY_SMS_PENDING, "")

    fun setSmsPendingJson(json: String) {
        settings.putString(KEY_SMS_PENDING, json)
    }

    fun getSmsSyncStateJson(): String = settings.getString(KEY_SMS_SYNC_STATE, "")

    fun setSmsSyncStateJson(json: String) {
        settings.putString(KEY_SMS_SYNC_STATE, json)
    }

    fun isSmsSendEnabled(): Boolean = settings.getBoolean(KEY_SMS_SEND_ENABLED, false)

    fun setSmsSendEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SMS_SEND_ENABLED, enabled)
    }

    fun getSmsDraftsJson(): String = settings.getString(KEY_SMS_DRAFTS, "")

    fun setSmsDraftsJson(json: String) {
        settings.putString(KEY_SMS_DRAFTS, json)
    }

    // Notifications (FOSS-only, Android-only — settings layer is platform-agnostic, feature
    // gate is enforced by the listener service being declared only in foss/AndroidManifest.xml)
    fun isNotificationsEnabled(): Boolean = settings.getBoolean(KEY_NOTIFICATIONS_ENABLED, false)

    fun setNotificationsEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled)
    }

    fun getNotificationsPendingJson(): String = settings.getString(KEY_NOTIFICATIONS_PENDING, "")

    fun setNotificationsPendingJson(json: String) {
        settings.putString(KEY_NOTIFICATIONS_PENDING, json)
    }

    fun getNotificationsStoreJson(): String = settings.getString(KEY_NOTIFICATIONS_STORE, "")

    fun setNotificationsStoreJson(json: String) {
        settings.putString(KEY_NOTIFICATIONS_STORE, json)
    }

    fun getNotificationsSyncStateJson(): String = settings.getString(KEY_NOTIFICATIONS_SYNC_STATE, "")

    fun setNotificationsSyncStateJson(json: String) {
        settings.putString(KEY_NOTIFICATIONS_SYNC_STATE, json)
    }

    // Auth
    fun isUserLoggedIn(): Boolean = settings.getBoolean(KEY_IS_LOGGED_IN, false)

    fun setUserLoggedIn(loggedIn: Boolean) {
        settings.putBoolean(KEY_IS_LOGGED_IN, loggedIn)
    }

    fun getUserId(): String = settings.getString(KEY_USER_ID, "")

    fun setUserId(userId: String) {
        settings.putString(KEY_USER_ID, userId)
    }

    fun getUserEmail(): String = settings.getString(KEY_USER_EMAIL, "")

    fun setUserEmail(userEmail: String) {
        settings.putString(KEY_USER_EMAIL, userEmail)
    }

    fun getUserDisplayName(): String = settings.getString(KEY_USER_DISPLAY_NAME, "")

    fun setUserDisplayName(userDisplayName: String) {
        settings.putString(KEY_USER_DISPLAY_NAME, userDisplayName)
    }

    fun getSupabaseAccessToken(): String = settings.getString(KEY_SUPABASE_ACCESS_TOKEN, "")

    fun setSupabaseAccessToken(token: String) {
        settings.putString(KEY_SUPABASE_ACCESS_TOKEN, token)
    }

    // Local model context size
    fun getModelContextTokens(modelId: String): Int = settings.getInt("$KEY_MODEL_CONTEXT_PREFIX$modelId", 0)

    fun setModelContextTokens(modelId: String, contextTokens: Int) {
        settings.putInt("$KEY_MODEL_CONTEXT_PREFIX$modelId", contextTokens)
    }

    // Splinterlands
    fun isSplinterlandsEnabled(): Boolean = settings.getBoolean(KEY_SPLINTERLANDS_ENABLED, false)

    fun setSplinterlandsEnabled(enabled: Boolean) {
        settings.putBoolean(KEY_SPLINTERLANDS_ENABLED, enabled)
    }

    fun getSplinterlandsAccountJson(): String = settings.getString(KEY_SPLINTERLANDS_ACCOUNT, "")

    fun setSplinterlandsAccountJson(json: String) {
        settings.putString(KEY_SPLINTERLANDS_ACCOUNT, json)
    }

    fun getSplinterlandsPostingKey(): String = settings.getString(KEY_SPLINTERLANDS_POSTING_KEY, "")

    fun getSplinterlandsPostingKey(accountId: String): String = settings.getString("${KEY_SPLINTERLANDS_POSTING_KEY}_$accountId", "")
        .ifEmpty { getSplinterlandsPostingKey() } // fallback to legacy key

    fun setSplinterlandsPostingKey(accountId: String, key: String) {
        settings.putString("${KEY_SPLINTERLANDS_POSTING_KEY}_$accountId", key)
    }

    fun getSplinterlandsInstanceId(): String = settings.getString(KEY_SPLINTERLANDS_INSTANCE_ID, "")

    fun setSplinterlandsInstanceId(instanceId: String) {
        settings.putString(KEY_SPLINTERLANDS_INSTANCE_ID, instanceId)
    }

    fun getSplinterlandsInstanceIdsJson(): String = settings.getString(KEY_SPLINTERLANDS_INSTANCE_IDS, "")

    fun setSplinterlandsInstanceIdsJson(json: String) {
        settings.putString(KEY_SPLINTERLANDS_INSTANCE_IDS, json)
    }

    fun getSplinterlandsBattleLogJson(): String = settings.getString(KEY_SPLINTERLANDS_BATTLE_LOG, "")

    fun setSplinterlandsBattleLogJson(json: String) {
        settings.putString(KEY_SPLINTERLANDS_BATTLE_LOG, json)
    }

    companion object {
        const val KEY_CURRENT_SERVICE_ID = "current_service_id"
        const val KEY_APP_OPENS = "app_opens"

        const val KEY_CONVERSATIONS = "conversations_json"
        const val KEY_CURRENT_CONVERSATION_ID = "current_conversation_id"
        const val KEY_CURRENT_INTERACTIVE_MODE = "current_interactive_mode"
        const val KEY_CURRENT_CONVERSATION_MIGRATED = "current_conversation_migrated"
        const val KEY_ENCRYPTION_KEY = "encryption_key"
        const val KEY_MIGRATION_COMPLETE = "migration_complete_v1"
        const val KEY_TOOL_PREFIX = "tool_enabled_"
        const val KEY_SOUL = "soul_text"
        const val KEY_MEMORY_ENABLED = "memory_enabled"
        const val KEY_MEMORY_INSTRUCTIONS = "memory_instructions"
        const val KEY_AGENT_MEMORIES = "agent_memories"
        const val KEY_SUPABASE_URL = "supabase_url"
        const val KEY_SUPABASE_ANON_KEY = "supabase_anon_key"
        const val KEY_SUPABASE_VECTOR_MEMORY_ENABLED = "supabase_vector_memory_enabled"
        const val KEY_DORAI_CLOUD_URL = "dorai_cloud_url"
        const val KEY_DORAI_CLOUD_SESSION = "dorai_cloud_session"
        const val KEY_DORAI_CLOUD_OAUTH_PENDING = "dorai_cloud_oauth_pending"
        const val KEY_DORAI_CLOUD_SYNC_PASSPHRASE_PREFIX = "dorai_cloud_sync_passphrase."
        const val KEY_DORAI_CLOUD_SYNC_HASH_PREFIX = "dorai_cloud_sync_hash."
        const val KEY_DORAI_CLOUD_SYNC_REMOTE_AT_PREFIX = "dorai_cloud_sync_remote_at."
        const val KEY_DORAI_CLOUD_SYNC_CONFLICT_PREFIX = "dorai_cloud_sync_conflict."
        const val KEY_CLOUDFLARE_ACCOUNT_ID = "cloudflare_account_id"
        const val KEY_CLOUDFLARE_API_TOKEN = "cloudflare_api_token"
        const val KEY_FIREBASE_PROJECT_ID = "firebase_project_id"
        const val KEY_FIREBASE_API_KEY = "firebase_api_key"
        const val KEY_FCM_DEVICE_TOKEN = "fcm_device_token"
        const val KEY_FIREBASE_ALERTS_ENABLED = "firebase_alerts_enabled"
        const val KEY_CORRUPT_JSON_BACKUP_PREFIX = "corrupt_json_backup."
        const val KEY_SCHEDULED_TASKS = "scheduled_tasks"
        const val KEY_SCHEDULING_ENABLED = "scheduling_enabled"
        const val KEY_DYNAMIC_UI_ENABLED = "dynamic_ui_enabled"
        const val KEY_RESTORE_LAST_CHAT = "restore_last_chat"
        const val KEY_LOCAL_ONLY_STORAGE = "local_only_storage"
        const val KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled"
        const val KEY_LAST_AUTO_UPDATE_CHECK_MS = "last_auto_update_check_ms"
        const val KEY_APP_LANGUAGE = "app_language"
        const val KEY_DAEMON_ENABLED = "daemon_enabled"
        const val KEY_HEARTBEAT_CONFIG = "heartbeat_config"
        const val KEY_HEARTBEAT_PROMPT = "heartbeat_prompt"
        const val KEY_HEARTBEAT_LOG = "heartbeat_log"

        const val KEY_EMAIL_ENABLED = "email_enabled"
        const val KEY_EMAIL_ACCOUNTS = "email_accounts"
        const val KEY_EMAIL_PASSWORD_PREFIX = "email_password_"
        const val KEY_EMAIL_SYNC_PREFIX = "email_sync_"
        const val KEY_EMAIL_POLL_INTERVAL = "email_poll_interval"
        const val KEY_EMAIL_PENDING = "email_pending"

        const val KEY_SMS_ENABLED = "sms_enabled"
        const val KEY_SMS_POLL_INTERVAL = "sms_poll_interval"
        const val KEY_SMS_PENDING = "sms_pending"
        const val KEY_SMS_SYNC_STATE = "sms_sync_state"
        const val KEY_SMS_SEND_ENABLED = "sms_send_enabled"
        const val KEY_SMS_DRAFTS = "sms_drafts"

        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_NOTIFICATIONS_PENDING = "notifications_pending"
        const val KEY_NOTIFICATIONS_STORE = "notifications_store"
        const val KEY_NOTIFICATIONS_SYNC_STATE = "notifications_sync_state"

        // Auth
        const val KEY_IS_LOGGED_IN = "is_logged_in"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_USER_DISPLAY_NAME = "user_display_name"

// Supabase Auth token (for Dorai Cloud API calls)
        const val KEY_SUPABASE_ACCESS_TOKEN = "supabase_access_token"
        const val KEY_CONFIGURED_SERVICES = "configured_services"
        const val KEY_DEFAULT_SERVICES_SEEDED = "default_services_seeded_v1"
        const val KEY_FREE_FALLBACK_ENABLED = "free_fallback_enabled"
        const val KEY_FREE_MODE = "free_mode"
        const val KEY_FREE_SERVICE_PRIMARY = "free_service_primary"
        const val KEY_ROUTING_MODE = "routing_mode"
        const val KEY_SERVICES_MIGRATION_COMPLETE = "services_migration_complete_v1"
        const val KEY_UI_SCALE = "ui_scale"
        const val KEY_MCP_SERVERS = "mcp_servers"
        const val KEY_INSTANCE_MIGRATION_COMPLETE = "instance_migration_complete_v1"
        const val KEY_BASE_URL_V1_MIGRATION_COMPLETE = "base_url_v1_migration_complete"
        const val KEY_CUSTOM_MODEL_MIGRATION_COMPLETE = "custom_model_migration_complete_v1"
        const val KEY_AUTO_MODEL_ALIAS_MIGRATION_COMPLETE = "auto_model_alias_migration_complete_v1"

        const val KEY_TTS_RATE = "tts_rate"
        const val KEY_TTS_PITCH = "tts_pitch"
        const val KEY_TTS_VOLUME = "tts_volume"
        const val KEY_TTS_VOICE = "tts_voice"
        const val KEY_TTS_ENABLED = "tts_enabled"
        const val KEY_TTS_AUTO_PLAY = "tts_auto_play"

        const val KEY_VOICE_MODE_ENABLED = "voice_mode_enabled"
        const val KEY_VOICE_MODEL_MANIFEST = "voice_model_manifest"
        const val KEY_VOICE_MOBILE_DATA_ALLOWED = "voice_mobile_data_allowed"

        const val KEY_SPLINTERLANDS_ENABLED = "splinterlands_enabled"
        const val KEY_SPLINTERLANDS_ACCOUNT = "splinterlands_account"
        const val KEY_SPLINTERLANDS_POSTING_KEY = "splinterlands_posting_key"
        const val KEY_SPLINTERLANDS_BATTLE_LOG = "splinterlands_battle_log"
        const val KEY_SPLINTERLANDS_INSTANCE_ID = "splinterlands_instance_id"
        const val KEY_SPLINTERLANDS_INSTANCE_IDS = "splinterlands_instance_ids"

        const val KEY_MODEL_CONTEXT_PREFIX = "model_context_"

        const val KEY_SANDBOX_ENABLED = "sandbox_enabled"
        const val KEY_SANDBOX_DISTRO = "sandbox_distro"
        const val KEY_WORKSPACE_LAUNCH_AGENT = "workspace_launch_agent"
        const val KEY_RECENT_CHAT_PROMPTS = "recent_chat_prompts"
        const val MAX_RECENT_CHAT_PROMPTS = 12
        const val KEY_TOOL_PERMISSIONS = "tool_permissions"
        const val KEY_UI_V2 = "ui_v2_enabled"
        const val KEY_DEFAULT_AGENT_MODE = "default_agent_mode"
        const val KEY_APPROVAL_POLICY = "approval_policy"
        const val KEY_TIMELINE_ENABLED = "timeline_enabled"
        const val KEY_AUTOREAD_ENABLED = "autoread_enabled"

        // Basic memory guidance shared by every chat variant. The advanced `## Structured
        // Learning` block lives in `ChatSystemPromptBuilder.DEFAULT_STRUCTURED_LEARNING_SECTION`
        // and is composed in only for the remote variant.
        const val DEFAULT_MEMORY_INSTRUCTIONS =
            "You have persistent memory across conversations. " +
                "All your stored memories are listed in the system prompt grouped by category.\n\n" +
                "When you learn important information about the user (name, preferences, projects, goals, etc.), " +
                "proactively use the memory_store tool to save it.\n" +
                "Use the memory_forget tool to remove outdated or incorrect memories.\n" +
                "Do not store trivial or transient information."
    }
}
