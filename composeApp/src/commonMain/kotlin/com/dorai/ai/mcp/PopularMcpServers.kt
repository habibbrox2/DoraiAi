package com.dorai.ai.mcp

import androidx.compose.runtime.Immutable
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.github_mark
import dorai.composeapp.generated.resources.ic_mcp_coingecko
import dorai.composeapp.generated.resources.ic_mcp_context7
import dorai.composeapp.generated.resources.ic_mcp_deepwiki
import dorai.composeapp.generated.resources.ic_mcp_desktop_commander
import dorai.composeapp.generated.resources.ic_mcp_figma
import dorai.composeapp.generated.resources.ic_mcp_findadomain
import dorai.composeapp.generated.resources.ic_mcp_firecrawl
import dorai.composeapp.generated.resources.ic_mcp_jina
import dorai.composeapp.generated.resources.ic_mcp_kiwi
import dorai.composeapp.generated.resources.ic_mcp_malwarebytes
import dorai.composeapp.generated.resources.ic_mcp_mdn
import dorai.composeapp.generated.resources.ic_mcp_notion
import dorai.composeapp.generated.resources.ic_mcp_open_meteo
import dorai.composeapp.generated.resources.ic_mcp_parallel
import dorai.composeapp.generated.resources.ic_mcp_subwayinfo
import dorai.composeapp.generated.resources.ic_mcp_supabase
import dorai.composeapp.generated.resources.ic_mcp_tavily
import dorai.composeapp.generated.resources.ic_mcp_tldraw
import dorai.composeapp.generated.resources.ic_mcp_yahoo_finance
import dorai.composeapp.generated.resources.ic_service_cloudflare
import org.jetbrains.compose.resources.DrawableResource

@Immutable
data class PopularMcpServer(
    val name: String,
    val url: String,
    val description: String,
    /**
     * Default request headers applied on one-tap add (no-auth servers).
     * Existing saved configs only receive keys they do not already define (never overwritten).
     */
    val headers: Map<String, String> = emptyMap(),
    /**
     * When true, selecting this popular entry prefills the add form and shows an API key field
     * instead of one-tap adding.
     */
    val requiresAuth: Boolean = false,
    /** Where the user can mint the API key shown on the manual connection screen; null hides the link. */
    val apiKeyUrl: String? = null,
)

/**
 * Curated free MCP endpoints. Most require no API key (one-tap add).
 * Jina search tools need a free API key from jina.ai — selecting it prefills the form with an auth field.
 *
 * This list is the **runtime** source of truth for the Settings one-tap sheet — not a
 * live probe. Selection policy, last probe results, and the mirrored snapshot live in
 * the OKF bundle `docs/knowledge/popular-mcp/`. Refresh both via the
 * `update-popular-mcp-servers` skill.
 */
val popularMcpServers = listOf(
    PopularMcpServer(
        name = "Context7",
        url = "https://mcp.context7.com/mcp",
        description = "Up-to-date library and framework docs",
    ),
    PopularMcpServer(
        name = "MDN",
        url = "https://mcp.mdn.mozilla.net",
        description = "Web docs, search, and browser compatibility",
    ),
    PopularMcpServer(
        name = "DeepWiki",
        url = "https://mcp.deepwiki.com/mcp",
        description = "AI-powered docs for any GitHub repo",
    ),
    PopularMcpServer(
        name = "Parallel Search",
        url = "https://search.parallel.ai/mcp",
        description = "Realtime web search and content extraction",
    ),
    PopularMcpServer(
        name = "Yahoo Finance",
        url = "https://gateway.mcpservers.org/yahoo-finance/mcp",
        description = "Stock data, market news, and price history",
    ),
    PopularMcpServer(
        name = "CoinGecko",
        url = "https://mcp.api.coingecko.com/mcp",
        description = "Real-time crypto prices and market data",
    ),
    PopularMcpServer(
        name = "Jina AI",
        url = "https://mcp.jina.ai/v1",
        description = "Convert URLs to markdown, web search, image search",
        requiresAuth = true,
        apiKeyUrl = "https://jina.ai/api-dashboard",
    ),
    PopularMcpServer(
        name = "Open-Meteo Weather",
        url = "https://mcp.open-mcp.org/api/server/open-weather@latest/mcp",
        description = "Global weather forecasts and air quality",
    ),
    PopularMcpServer(
        name = "Kiwi.com",
        url = "https://mcp.kiwi.com",
        description = "Flexible flight search across airlines",
    ),
    PopularMcpServer(
        name = "Malwarebytes",
        url = "https://scamguard.malwarebytes.com/claude/mcp",
        description = "Check links, phones, and emails for scams",
    ),
    PopularMcpServer(
        name = "tldraw",
        url = "https://tldraw-mcp-app.tldraw.workers.dev/mcp",
        description = "Diagrams and whiteboards",
    ),
    PopularMcpServer(
        name = "Find-A-Domain",
        url = "https://api.findadomain.dev/mcp",
        description = "Domain availability across 1,444+ TLDs",
    ),
    PopularMcpServer(
        name = "SubwayInfo NYC",
        url = "https://subwayinfo.nyc/mcp",
        description = "Real-time NYC transit info",
    ),
    PopularMcpServer(
        name = "GitHub",
        url = "https://api.githubcopilot.com/mcp/",
        description = "GitHub repos, issues, PRs, and code search (requires a GitHub token)",
        requiresAuth = true,
        apiKeyUrl = "https://github.com/settings/tokens",
    ),
    PopularMcpServer(
        name = "Notion",
        url = "https://mcp.notion.com/mcp",
        description = "Notion pages, databases, and search (requires a Notion integration token)",
        requiresAuth = true,
    ),
    PopularMcpServer(
        name = "Figma",
        url = "https://mcp.figma.com/mcp",
        description = "Figma design context and components (requires a Figma personal access token)",
        requiresAuth = true,
    ),
    PopularMcpServer(
        name = "Cloudflare",
        url = "https://mcp.cloudflare.com/mcp",
        description = "Cloudflare account, Workers, DNS, and platform tools (requires a Cloudflare API token)",
        requiresAuth = true,
    ),
    PopularMcpServer(
        name = "Desktop Commander",
        url = "https://mcp.desktopcommander.app/mcp",
        description = "Filesystem, shell, and process tools on the host device (OAuth required — authorize once in Connectors)",
        requiresAuth = true,
    ),
    PopularMcpServer(
        name = "Supabase",
        url = "https://mcp.supabase.com/mcp",
        description = "Supabase projects, database, and auth (requires a Supabase access token)",
        requiresAuth = true,
    ),
    PopularMcpServer(
        name = "Tavily",
        url = "https://mcp.tavily.com/mcp",
        description = "Advanced web search and research (requires a Tavily API key)",
        requiresAuth = true,
        apiKeyUrl = "https://app.tavily.com/home",
    ),
    PopularMcpServer(
        name = "Firecrawl",
        url = "https://mcp.firecrawl.dev/v2/mcp",
        description = "Web scraping and crawling. Note: Firecrawl uses a per-key URL (https://mcp.firecrawl.dev/<API_KEY>/v2/mcp) — paste your full URL in the add form",
        requiresAuth = true,
        apiKeyUrl = "https://firecrawl.dev/app/api-keys",
    ),
)

/** Merge [defaults] into [existing], keeping any header key the user already set (case-insensitive). */
internal fun mergeMissingHeaders(
    existing: Map<String, String>,
    defaults: Map<String, String>,
): Map<String, String> {
    if (defaults.isEmpty()) return existing
    val existingKeysLower = existing.keys.map { it.lowercase() }.toSet()
    val toAdd = defaults.filterKeys { it.lowercase() !in existingKeysLower }
    return if (toAdd.isEmpty()) existing else existing + toAdd
}

/**
 * True when [savedUrl] is the same popular endpoint as [popularUrl].
 * Jina's `/v1` and `/sse` paths are aliases of the same host.
 */
internal fun matchesPopularMcpUrl(savedUrl: String, popularUrl: String): Boolean {
    val saved = normalizeMcpUrl(savedUrl)
    val popular = normalizeMcpUrl(popularUrl)
    if (saved == popular) return true
    val savedHost = mcpHost(saved)
    val popularHost = mcpHost(popular)
    return savedHost != null &&
        savedHost == popularHost &&
        savedHost == "mcp.jina.ai"
}

/**
 * Apply popular-server default headers to saved configs without overwriting user headers.
 * Returns the same list instance when nothing changes.
 */
internal fun applyPopularDefaultHeaders(
    servers: List<McpServerConfig>,
    popular: List<PopularMcpServer> = popularMcpServers,
): List<McpServerConfig> {
    if (servers.isEmpty()) return servers
    var changed = false
    val updated = servers.map { server ->
        val defaults = popular
            .firstOrNull { matchesPopularMcpUrl(server.url, it.url) && it.headers.isNotEmpty() }
            ?.headers
            ?: return@map server
        val merged = mergeMissingHeaders(server.headers, defaults)
        if (merged === server.headers || merged == server.headers) {
            server
        } else {
            changed = true
            server.copy(headers = merged)
        }
    }
    return if (changed) updated else servers
}

/**
 * Resolves the endpoint to connect to for a manual API-key connection.
 *
 * Some vendors scope the key into the URL path instead of a header — Firecrawl's
 * endpoint is `https://mcp.firecrawl.dev/<API_KEY>/v2/mcp`. When [apiKey] is
 * present it substitutes a literal `<API_KEY>` placeholder, and expands the
 * known generic Firecrawl URL to its per-key form; every other URL (and a blank
 * key) is returned unchanged, so header-auth servers are unaffected.
 */
internal fun resolveMcpConnectUrl(url: String, apiKey: String): String {
    val key = apiKey.trim()
    if (key.isEmpty()) return url
    if (url.contains("<API_KEY>")) return url.replace("<API_KEY>", key)
    val firecrawl = Regex("^https://mcp\\.firecrawl\\.dev/(v[12])/mcp/?$")
    val match = firecrawl.matchEntire(url.trim()) ?: return url
    return "https://mcp.firecrawl.dev/$key/${match.groupValues[1]}/mcp"
}

/** Normalize a pasted API key into an Authorization header value. */
internal fun authorizationHeaderValue(apiKey: String): String {
    val raw = apiKey.trim()
    if (raw.isEmpty()) return raw
    return if (raw.startsWith("Bearer ", ignoreCase = true)) raw else "Bearer $raw"
}

private fun normalizeMcpUrl(url: String): String = url.trim().trimEnd('/').lowercase()

private fun mcpHost(normalizedUrl: String): String? {
    val withoutScheme = when {
        normalizedUrl.startsWith("https://") -> normalizedUrl.removePrefix("https://")
        normalizedUrl.startsWith("http://") -> normalizedUrl.removePrefix("http://")
        else -> normalizedUrl
    }
    val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    return host.ifBlank { null }
}

/**
 * Resolves an official brand/logo [DrawableResource] for known MCP servers based on
 * server URL host or display name, returning `null` for unknown custom servers.
 */
internal fun mcpServerIconFor(name: String, url: String): DrawableResource? {
    val host = mcpHost(normalizeMcpUrl(url))?.lowercase().orEmpty()
    val nameKey = name.trim().lowercase()
    return when {
        "context7" in host || "context7" in nameKey -> Res.drawable.ic_mcp_context7
        "mdn" in host || "mdn" in nameKey -> Res.drawable.ic_mcp_mdn
        "deepwiki" in host || "deepwiki" in nameKey -> Res.drawable.ic_mcp_deepwiki
        "parallel.ai" in host || "parallel" in nameKey -> Res.drawable.ic_mcp_parallel
        "yahoo-finance" in url.lowercase() || "yahoo finance" in nameKey -> Res.drawable.ic_mcp_yahoo_finance
        "coingecko" in host || "coingecko" in nameKey -> Res.drawable.ic_mcp_coingecko
        "jina.ai" in host || "jina" in nameKey -> Res.drawable.ic_mcp_jina
        "open-weather" in url.lowercase() || "open-meteo" in nameKey -> Res.drawable.ic_mcp_open_meteo
        "kiwi.com" in host || "kiwi" in nameKey -> Res.drawable.ic_mcp_kiwi
        "malwarebytes" in host || "malwarebytes" in nameKey -> Res.drawable.ic_mcp_malwarebytes
        "tldraw" in host || "tldraw" in nameKey -> Res.drawable.ic_mcp_tldraw
        "findadomain" in host || "find-a-domain" in nameKey -> Res.drawable.ic_mcp_findadomain
        "subwayinfo" in host || "subwayinfo" in nameKey -> Res.drawable.ic_mcp_subwayinfo
        "github" in host || "github" in nameKey -> Res.drawable.github_mark
        "notion" in host || "notion" in nameKey -> Res.drawable.ic_mcp_notion
        "figma" in host || "figma" in nameKey -> Res.drawable.ic_mcp_figma
        "cloudflare" in host || "cloudflare" in nameKey -> Res.drawable.ic_service_cloudflare
        "desktopcommander" in host || "desktop commander" in nameKey -> Res.drawable.ic_mcp_desktop_commander
        "supabase" in host || "supabase" in nameKey -> Res.drawable.ic_mcp_supabase
        "tavily" in host || "tavily" in nameKey -> Res.drawable.ic_mcp_tavily
        "firecrawl" in host || "firecrawl" in nameKey -> Res.drawable.ic_mcp_firecrawl
        else -> null
    }
}
