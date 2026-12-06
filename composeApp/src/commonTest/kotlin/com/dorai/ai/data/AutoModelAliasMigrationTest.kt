package com.dorai.ai.data

import com.dorai.ai.data.AppSettings.Companion.KEY_AUTO_MODEL_ALIAS_MIGRATION_COMPLETE
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * "Auto" moved out of the model catalog into the picker. A saved alias must never reach
 * a provider as a literal model id: it is replaced by the service's concrete default, or
 * cleared when no default exists so discovery picks a concrete model from the provider.
 */
class AutoModelAliasMigrationTest {

    @Test
    fun `cloud auto alias becomes a concrete model`() {
        val store = MapSettings()
        val settings = AppSettings(store)
        settings.setConfiguredServiceInstances(
            listOf(ServiceInstance(instanceId = "cloud-1", serviceId = Service.DoraiCloudAuto.id)),
        )
        settings.setInstanceModelId("cloud-1", "auto")

        settings.migrateAutoModelAliasesIfNeeded()

        assertEquals(Service.DoraiCloudAuto.defaultModel, settings.getInstanceModelId("cloud-1"))
        assertTrue(store.getBoolean(KEY_AUTO_MODEL_ALIAS_MIGRATION_COMPLETE, false))
    }

    @Test
    fun `openrouter alias is cleared so discovery picks a concrete model`() {
        val store = MapSettings()
        val settings = AppSettings(store)
        settings.setConfiguredServiceInstances(
            listOf(ServiceInstance(instanceId = "or-1", serviceId = Service.OpenRouter.id)),
        )
        settings.setInstanceModelId("or-1", "openrouter/auto")
        store.putString(Service.OpenRouter.modelIdKey, "openrouter/auto")

        settings.migrateAutoModelAliasesIfNeeded()

        assertEquals("", settings.getInstanceModelId("or-1"))
        assertEquals("", store.getString(Service.OpenRouter.modelIdKey, "sentinel"))
    }

    @Test
    fun `custom model alias is migrated while concrete ids stay untouched`() {
        val store = MapSettings()
        val settings = AppSettings(store)
        settings.setConfiguredServiceInstances(
            listOf(
                ServiceInstance(instanceId = "or-1", serviceId = Service.OpenRouter.id),
                ServiceInstance(instanceId = "or-2", serviceId = Service.OpenRouter.id),
            ),
        )
        settings.setInstanceCustomModelId("or-1", "openrouter/auto")
        settings.setInstanceModelId("or-2", "kimi-k2.5")

        settings.migrateAutoModelAliasesIfNeeded()

        assertEquals("", settings.getInstanceCustomModelId("or-1"))
        assertEquals("kimi-k2.5", settings.getInstanceModelId("or-2"))
    }

    @Test
    fun `migration runs only once`() {
        val store = MapSettings()
        val settings = AppSettings(store)
        settings.setConfiguredServiceInstances(
            listOf(ServiceInstance(instanceId = "cloud-1", serviceId = Service.DoraiCloudAuto.id)),
        )
        settings.setInstanceModelId("cloud-1", "auto")
        settings.migrateAutoModelAliasesIfNeeded()

        settings.setInstanceModelId("cloud-1", "auto")
        settings.migrateAutoModelAliasesIfNeeded()

        assertEquals("auto", settings.getInstanceModelId("cloud-1"))
    }
}
