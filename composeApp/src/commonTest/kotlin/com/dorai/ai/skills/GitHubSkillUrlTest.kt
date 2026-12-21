package com.dorai.ai.skills

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GitHubSkillUrlTest {

    @Test
    fun `parses owner slash repo`() {
        val source = parseGitHubSkillUrl("anthropics/skills")
        assertEquals(SkillSource.GitHub("anthropics", "skills", "main", ""), source)
    }

    @Test
    fun `parses owner repo path assuming main`() {
        val source = parseGitHubSkillUrl("anthropics/skills/skills/pdf")
        assertEquals(SkillSource.GitHub("anthropics", "skills", "main", "skills/pdf"), source)
    }

    @Test
    fun `parses full https url`() {
        val source = parseGitHubSkillUrl("https://github.com/anthropics/skills")
        assertEquals(SkillSource.GitHub("anthropics", "skills", "main", ""), source)
    }

    @Test
    fun `parses tree ref and path`() {
        val source = parseGitHubSkillUrl("https://github.com/owner/repo/tree/dev/path/to/skill")
        assertEquals(SkillSource.GitHub("owner", "repo", "dev", "path/to/skill"), source)
    }

    @Test
    fun `strips trailing slash`() {
        val source = parseGitHubSkillUrl("https://github.com/owner/repo/")
        assertEquals(SkillSource.GitHub("owner", "repo", "main", ""), source)
    }

    @Test
    fun `returns null for too few segments`() {
        assertNull(parseGitHubSkillUrl("onlyowner"))
        assertNull(parseGitHubSkillUrl(""))
        assertNull(parseGitHubSkillUrl("   "))
    }

    @Test
    fun `tree ref without a path parses as an empty path`() {
        val source = parseGitHubSkillUrl("https://github.com/owner/repo/tree/dev")
        assertEquals(SkillSource.GitHub("owner", "repo", "dev", ""), source)
    }

    @Test
    fun `foreign host is rejected`() {
        assertNull(parseGitHubSkillUrl("https://gitlab.com/owner/repo"))
    }

    @Test
    fun `query string is stripped from a pasted browser url`() {
        val source = parseGitHubSkillUrl("https://github.com/owner/repo?tab=readme")
        assertEquals(SkillSource.GitHub("owner", "repo", "main", ""), source)
    }

    @Test
    fun `traversal path is rejected`() {
        assertNull(parseGitHubSkillUrl("owner/repo/../evil"))
        assertNull(parseGitHubSkillUrl("owner/repo/tree/../evil"))
    }

    @Test
    fun `invalid owner segment is rejected`() {
        assertNull(parseGitHubSkillUrl("own er/repo"))
        assertNull(parseGitHubSkillUrl(".. /repo"))
    }
}
