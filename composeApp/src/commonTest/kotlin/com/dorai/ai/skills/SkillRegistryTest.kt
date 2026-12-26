package com.dorai.ai.skills

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkillRegistryTest {

    @Test
    fun `root skill fetches SKILL md without a double slash`() = runTest {
        val requested = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                val url = request.url.toString()
                requested += url
                when {
                    url.endsWith("/SKILL.md") -> respond(
                        content = "---\nname: root-skill\ndescription: A root skill\n---\nBody",
                        status = HttpStatusCode.OK,
                    )

                    url.contains("/git/trees/") -> respond(content = """{"tree":[]}""", status = HttpStatusCode.OK)

                    else -> respond(content = "", status = HttpStatusCode.NotFound)
                }
            },
        )
        val registry = SkillRegistry(client)

        val result = registry.fetchSkillFiles(SkillSource.GitHub("owner", "repo", "main", ""))

        assertTrue(result.isSuccess)
        assertFalse(requested.any { it.contains("//SKILL.md") }, "requested URLs: $requested")
    }

    @Test
    fun `unsafe skill path is rejected before fetch`() = runTest {
        val client = HttpClient(MockEngine { error("network should not be called for unsafe path") })
        val registry = SkillRegistry(client)

        val result = registry.fetchSkillFiles(SkillSource.GitHub("owner", "repo", "main", "../evil"))

        assertTrue(result.isFailure)
    }
}
