package com.dorai.ai.data

import com.dorai.ai.tools.NetworkAddressGuard
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.ic_service_1minai
import dorai.composeapp.generated.resources.ic_service_aihorde
import dorai.composeapp.generated.resources.ic_service_aihubmix
import dorai.composeapp.generated.resources.ic_service_anthropic
import dorai.composeapp.generated.resources.ic_service_atlascloud
import dorai.composeapp.generated.resources.ic_service_cerebras
import dorai.composeapp.generated.resources.ic_service_cloudflare
import dorai.composeapp.generated.resources.ic_service_deepinfra
import dorai.composeapp.generated.resources.ic_service_deepseek
import dorai.composeapp.generated.resources.ic_service_fireworksai
import dorai.composeapp.generated.resources.ic_service_free_expert
import dorai.composeapp.generated.resources.ic_service_free_fast
import dorai.composeapp.generated.resources.ic_service_gemini
import dorai.composeapp.generated.resources.ic_service_groqcloud
import dorai.composeapp.generated.resources.ic_service_huggingface
import dorai.composeapp.generated.resources.ic_service_kilo
import dorai.composeapp.generated.resources.ic_service_litert
import dorai.composeapp.generated.resources.ic_service_longcat
import dorai.composeapp.generated.resources.ic_service_minimax
import dorai.composeapp.generated.resources.ic_service_mistral
import dorai.composeapp.generated.resources.ic_service_moonshot
import dorai.composeapp.generated.resources.ic_service_nvidia
import dorai.composeapp.generated.resources.ic_service_ollamacloud
import dorai.composeapp.generated.resources.ic_service_openai
import dorai.composeapp.generated.resources.ic_service_openai_compatible
import dorai.composeapp.generated.resources.ic_service_opencode
import dorai.composeapp.generated.resources.ic_service_openrouter
import dorai.composeapp.generated.resources.ic_service_perplexity
import dorai.composeapp.generated.resources.ic_service_publicai
import dorai.composeapp.generated.resources.ic_service_requesty
import dorai.composeapp.generated.resources.ic_service_together
import dorai.composeapp.generated.resources.ic_service_venice
import dorai.composeapp.generated.resources.ic_service_xai
import dorai.composeapp.generated.resources.ic_service_zai
import dorai.composeapp.generated.resources.service_free_expert
import dorai.composeapp.generated.resources.service_free_fast
import io.ktor.http.Url
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

enum class FreeMode(val modelId: String, val nameRes: StringResource, val icon: DrawableResource) {
    FAST("fast", Res.string.service_free_fast, Res.drawable.ic_service_free_fast),
    EXPERT("expert", Res.string.service_free_expert, Res.drawable.ic_service_free_expert),
    ;

    val instanceId: String get() = "free-$modelId"
}

data class ModelDefinition(
    val id: String,
    val subtitle: String,
    val descriptionRes: StringResource? = null,
)

/**
 * Where a service's inference actually runs. Used for the Local/Cloud badge and the
 * home-screen privacy copy — must reflect reality, not the provider's brand.
 *
 * - [LOCAL]: inference never leaves the device (LiteRT).
 * - [CLOUD]: inference always runs on a remote endpoint (every hosted provider,
 *   including Ollama's *cloud* offering and the keyless free fallback, which targets
 *   cloud-hosted Kilo/OpenCode models).
 * - [USER_CONFIGURED]: the user decides by the endpoint they enter
 *   (OpenAI-Compatible API — `localhost:11434` is local, a public URL is cloud).
 */
enum class ExecutionLocation {
    LOCAL,
    CLOUD,
    USER_CONFIGURED,
}

/**
 * How a service handles a `reasoning_content` field on outgoing assistant messages.
 *
 * Default is [NONE] so any new provider is safe by default — Groq and Cerebras
 * return HTTP 400 when they see this field, so opt-in is the correct posture.
 * See `docs/features/reasoning.md` for the authoritative per-provider matrix.
 */
enum class ReasoningRequestMode {
    /** Strip the field before sending. Safe default. */
    NONE,

    /**
     * Echo `reasoning_content` back on assistant turns that previously produced
     * `tool_calls`. Truly required by Z.AI Coding Plan, OpenCode Zen (DeepSeek
     * route), and Moonshot kimi-k2.6 with `thinking.keep="all"`. Accepted as a
     * documented field by Fireworks, Z.AI standard, and OpenRouter (as an alias
     * for `reasoning`). Tolerated as an unknown field by LongCat, Venice, MiniMax.
     *
     * See `docs/features/reasoning.md` for the authoritative per-provider matrix
     * and known fidelity gaps (`reasoning_details`, `<think>`-in-content, paired
     * flags like `clear_thinking` and `reasoning_history`).
     */
    REASONING_CONTENT,
}

sealed class Service(
    val id: String,
    val displayName: String,
    val icon: DrawableResource,
    val requiresApiKey: Boolean,
    val supportsOptionalApiKey: Boolean = false,
    val defaultModel: String?,
    val settingsKeyPrefix: String,
    val defaultModels: List<ModelDefinition> = emptyList(),
    val chatUrl: String = "",
    /**
     * OpenAI Responses API endpoint (`/v1/responses`), for the services that expose one. Only
     * reached for models that [requiresResponsesApi] selects; every other model stays on
     * [chatUrl].
     */
    val responsesUrl: String? = null,
    val modelsUrl: String? = null,
    val apiKeyUrl: String? = null,
    val apiKeyUrlDisplay: String? = null,
    val isOnDevice: Boolean = false,
    val supportsPdf: Boolean = false,
    val supportsImages: Boolean = true,
    val reasoningRequestMode: ReasoningRequestMode = ReasoningRequestMode.NONE,
    val executionLocation: ExecutionLocation = ExecutionLocation.CLOUD,
) {
    data object Free : Service(
        id = "free",
        displayName = "Free",
        icon = Res.drawable.ic_service_free_fast,
        requiresApiKey = false,
        defaultModel = null,
        settingsKeyPrefix = "",
        // Legacy endpoint retained until a DORAI-owned gateway is provisioned and verified.
        chatUrl = "https://api.kai9000.com/chat/completions",
        modelsUrl = null,
        // The legacy hosted proxy fans out to a Mistral → Groq → OpenRouter chain. The Groq
        // fallback uses text-only models (gpt-oss-20b/120b) that reject content-parts
        // payloads, so images can't be promised reliably on this path.
        supportsImages = false,
    )

    data object AtlasCloud : Service(
        id = "atlascloud",
        displayName = "Atlas Cloud",
        icon = Res.drawable.ic_service_atlascloud,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "atlascloud",
        chatUrl = "https://api.atlascloud.ai/v1/chat/completions",
        modelsUrl = "https://api.atlascloud.ai/v1/models",
        apiKeyUrl = "https://www.atlascloud.ai/console/api-keys?utm_source=github&utm_medium=link&utm_campaign=DORAI",
        apiKeyUrlDisplay = "atlascloud.ai/console/api-keys",
    )

    data object DoraiCloudAuto : Service(
        id = "dorai_cloud_auto",
        displayName = "DORAI Cloud Auto",
        icon = Res.drawable.ic_service_atlascloud,
        requiresApiKey = false,
        // "Auto" is a picker mode, not a model id. Cloud routing still falls back between
        // the concrete models below when Auto is selected in the picker.
        defaultModel = "nvidia/nemotron-3.5-lightning-30b-a3b",
        defaultModels = listOf(
            ModelDefinition(id = "nvidia/nemotron-3.5-lightning-30b-a3b", subtitle = "NVIDIA Nemotron 3.5 Lightning (free)"),
            ModelDefinition(id = "gemini-3.5-flash-lite", subtitle = "Google Gemini 3.5 Flash Lite"),
        ),
        settingsKeyPrefix = "dorai_cloud_auto",
        chatUrl = "https://dorai-cloud-api.hrhabib.workers.dev/v1/ai/chat/completions",
        modelsUrl = "",
        apiKeyUrl = "https://dorai-cloud-api.hrhabib.workers.dev/v1/health",
        apiKeyUrlDisplay = "dorai-cloud-api.hrhabib.workers.dev",
        executionLocation = ExecutionLocation.CLOUD,
    )

    data object Groq : Service(
        id = "groqcloud",
        displayName = "GroqCloud",
        icon = Res.drawable.ic_service_groqcloud,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "groq",
        defaultModels = emptyList(),
        chatUrl = "https://api.groq.com/openai/v1/chat/completions",
        modelsUrl = "https://api.groq.com/openai/v1/models",
        apiKeyUrl = "https://console.groq.com/keys",
        apiKeyUrlDisplay = "console.groq.com/keys",
    )

    data object XAI : Service(
        id = "xai",
        displayName = "xAI",
        icon = Res.drawable.ic_service_xai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "xai",
        defaultModels = emptyList(),
        chatUrl = "https://api.x.ai/v1/chat/completions",
        modelsUrl = "https://api.x.ai/v1/models",
        apiKeyUrl = "https://console.x.ai",
        apiKeyUrlDisplay = "console.x.ai",
    )

    data object OpenRouter : Service(
        id = "openrouter",
        displayName = "OpenRouter",
        icon = Res.drawable.ic_service_openrouter,
        requiresApiKey = false,
        supportsOptionalApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "openrouter",
        defaultModels = emptyList(),
        chatUrl = "https://openrouter.ai/api/v1/chat/completions",
        modelsUrl = "https://openrouter.ai/api/v1/models",
        apiKeyUrl = "https://openrouter.ai/settings/keys",
        apiKeyUrlDisplay = "openrouter.ai/settings/keys",
        supportsPdf = true,
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    // OpenAI-compatible gateway; model ids are `vendor/model`. `/models` answers a bad key with
    // 403, which the shared OpenAI-compatible error mapping reports as content moderation —
    // the discovery adapter maps it to invalid-key via its `forbiddenMeansInvalidKey` flag.
    data object Requesty : Service(
        id = "requesty",
        displayName = "Requesty",
        icon = Res.drawable.ic_service_requesty,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "requesty",
        defaultModels = emptyList(),
        chatUrl = "https://router.requesty.ai/v1/chat/completions",
        modelsUrl = "https://router.requesty.ai/v1/models",
        apiKeyUrl = "https://app.requesty.ai/api-keys",
        apiKeyUrlDisplay = "app.requesty.ai/api-keys",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Cloudflare : Service(
        id = "cloudflare",
        displayName = "Cloudflare Workers AI",
        icon = Res.drawable.ic_service_cloudflare,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "cloudflare",
        defaultModels = emptyList(),
        // Workers AI exposes an OpenAI-compatible chat endpoint, but model discovery uses
        // Cloudflare's account-scoped AI Models Search API (handled separately in Requests).
        chatUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1/chat/completions",
        modelsUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/models/search",
        apiKeyUrl = "https://dash.cloudflare.com/profile/api-tokens",
        apiKeyUrlDisplay = "dash.cloudflare.com/profile/api-tokens",
    )

    data object CloudflareAIGateway : Service(
        id = "cloudflare-ai-gateway",
        displayName = "Cloudflare AI Gateway",
        icon = Res.drawable.ic_service_cloudflare,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "cloudflare_ai_gateway",
        defaultModels = emptyList(),
        // AI Gateway routes Workers AI models through the gateway for unified logging,
        // caching, rate limiting and analytics. Uses the Cloudflare v4 chat endpoint with
        // the `cf-aig-gateway-id` header (default gateway) so requests are attributed to
        // the gateway instead of going direct to Workers AI.
        chatUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1/chat/completions",
        modelsUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/models/search",
        apiKeyUrl = "https://dash.cloudflare.com/profile/api-tokens",
        apiKeyUrlDisplay = "dash.cloudflare.com/profile/api-tokens",
    )

    data object Nvidia : Service(
        id = "nvidia",
        displayName = "NVIDIA",
        icon = Res.drawable.ic_service_nvidia,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "nvidia",
        defaultModels = listOf(
            ModelDefinition(id = "nvidia/nemotron-3.5-lightning-30b-a3b", subtitle = "Nemotron 3.5 Lightning (free endpoint)"),
            ModelDefinition(id = "nvidia/nemotron-3.5-super-vl-120b-a12b", subtitle = "Nemotron 3.5 Super VL (vision/OCR)"),
            ModelDefinition(id = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning", subtitle = "Nemotron 3 Nano Omni (multimodal reasoning)"),
            ModelDefinition(id = "thinkingmachines/inkling-2-small", subtitle = "Inkling 2 Small (Thinking Machines)"),
            ModelDefinition(id = "google/gemma-3-4b-it", subtitle = "Gemma 3 4B IT"),
        ),
        chatUrl = "https://integrate.api.nvidia.com/v1/chat/completions",
        modelsUrl = "https://integrate.api.nvidia.com/v1/models",
        apiKeyUrl = "https://build.nvidia.com/settings/api-keys",
        apiKeyUrlDisplay = "build.nvidia.com/settings/api-keys",
    )

    data object Gemini : Service(
        id = "gemini",
        displayName = "Gemini",
        icon = Res.drawable.ic_service_gemini,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "gemini",
        chatUrl = "https://generativelanguage.googleapis.com/v1beta/models/",
        modelsUrl = null,
        defaultModels = emptyList(),
        apiKeyUrl = "https://aistudio.google.com/apikey",
        apiKeyUrlDisplay = "aistudio.google.com/apikey",
        supportsPdf = true,
    )

    data object Anthropic : Service(
        id = "anthropic",
        displayName = "Anthropic",
        icon = Res.drawable.ic_service_anthropic,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "anthropic",
        chatUrl = "https://api.anthropic.com/v1/messages",
        modelsUrl = "https://api.anthropic.com/v1/models",
        apiKeyUrl = "https://console.anthropic.com/settings/keys",
        apiKeyUrlDisplay = "console.anthropic.com/settings/keys",
        supportsPdf = true,
    )

    data object OpenAI : Service(
        id = "openai",
        displayName = "OpenAI",
        icon = Res.drawable.ic_service_openai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "openai",
        chatUrl = "https://api.openai.com/v1/chat/completions",
        responsesUrl = "https://api.openai.com/v1/responses",
        modelsUrl = "https://api.openai.com/v1/models",
        apiKeyUrl = "https://platform.openai.com/api-keys",
        apiKeyUrlDisplay = "platform.openai.com/api-keys",
        supportsPdf = true,
    )

    data object DeepSeek : Service(
        id = "deepseek",
        displayName = "DeepSeek",
        icon = Res.drawable.ic_service_deepseek,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "deepseek",
        chatUrl = "https://api.deepseek.com/chat/completions",
        modelsUrl = "https://api.deepseek.com/models",
        apiKeyUrl = "https://platform.deepseek.com/api_keys",
        apiKeyUrlDisplay = "platform.deepseek.com/api_keys",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Mistral : Service(
        id = "mistral",
        displayName = "Mistral",
        icon = Res.drawable.ic_service_mistral,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "mistral",
        chatUrl = "https://api.mistral.ai/v1/chat/completions",
        modelsUrl = "https://api.mistral.ai/v1/models",
        apiKeyUrl = "https://console.mistral.ai/api-keys",
        apiKeyUrlDisplay = "console.mistral.ai/api-keys",
    )

    data object Cerebras : Service(
        id = "cerebras",
        displayName = "Cerebras",
        icon = Res.drawable.ic_service_cerebras,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "cerebras",
        chatUrl = "https://api.cerebras.ai/v1/chat/completions",
        modelsUrl = "https://api.cerebras.ai/v1/models",
        apiKeyUrl = "https://cloud.cerebras.ai/",
        apiKeyUrlDisplay = "cloud.cerebras.ai",
    )

    data object OllamaCloud : Service(
        id = "ollamacloud",
        displayName = "Ollama Cloud",
        icon = Res.drawable.ic_service_ollamacloud,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "ollamacloud",
        chatUrl = "https://ollama.com/v1/chat/completions",
        modelsUrl = "https://ollama.com/v1/models",
        apiKeyUrl = "https://ollama.com/settings/keys",
        apiKeyUrlDisplay = "ollama.com/settings/keys",
    )

    data object LongCat : Service(
        id = "longcat",
        displayName = "LongCat",
        icon = Res.drawable.ic_service_longcat,
        requiresApiKey = true,
        defaultModel = "LongCat-Flash-Lite",
        settingsKeyPrefix = "longcat",
        chatUrl = "https://api.longcat.chat/openai/v1/chat/completions",
        modelsUrl = "https://api.longcat.chat/openai/v1/models",
        defaultModels = listOf(
            ModelDefinition(id = "LongCat-Flash-Chat", subtitle = "LongCat"),
            ModelDefinition(id = "LongCat-Flash-Thinking", subtitle = "LongCat"),
            ModelDefinition(id = "LongCat-Flash-Thinking-2601", subtitle = "LongCat"),
            ModelDefinition(id = "LongCat-Flash-Lite", subtitle = "LongCat"),
            ModelDefinition(id = "LongCat-Flash-Omni-2603", subtitle = "LongCat"),
        ),
        apiKeyUrl = "https://longcat.chat/platform",
        apiKeyUrlDisplay = "longcat.chat/platform",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Together : Service(
        id = "together",
        displayName = "Together AI",
        icon = Res.drawable.ic_service_together,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "together",
        chatUrl = "https://api.together.xyz/v1/chat/completions",
        modelsUrl = "https://api.together.xyz/v1/models",
        apiKeyUrl = "https://api.together.ai/settings/api-keys",
        apiKeyUrlDisplay = "api.together.ai/settings/api-keys",
    )

    data object HuggingFace : Service(
        id = "huggingface",
        displayName = "Hugging Face",
        icon = Res.drawable.ic_service_huggingface,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "huggingface",
        chatUrl = "https://router.huggingface.co/v1/chat/completions",
        modelsUrl = "https://router.huggingface.co/v1/models",
        apiKeyUrl = "https://huggingface.co/settings/tokens",
        apiKeyUrlDisplay = "huggingface.co/settings/tokens",
    )

    data object Venice : Service(
        id = "venice",
        displayName = "Venice AI",
        icon = Res.drawable.ic_service_venice,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "venice",
        chatUrl = "https://api.venice.ai/api/v1/chat/completions",
        modelsUrl = "https://api.venice.ai/api/v1/models",
        apiKeyUrl = "https://venice.ai/settings/api?ref=DsZFKZ",
        apiKeyUrlDisplay = "venice.ai/settings/api",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Moonshot : Service(
        id = "moonshot",
        displayName = "Moonshot AI",
        icon = Res.drawable.ic_service_moonshot,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "moonshot",
        chatUrl = "https://api.moonshot.cn/v1/chat/completions",
        modelsUrl = "https://api.moonshot.cn/v1/models",
        apiKeyUrl = "https://platform.moonshot.cn/console/api-keys",
        apiKeyUrlDisplay = "platform.moonshot.cn/console/api-keys",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Zai : Service(
        id = "zai",
        displayName = "Z.AI",
        icon = Res.drawable.ic_service_zai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "zai",
        chatUrl = "https://api.z.ai/api/paas/v4/chat/completions",
        modelsUrl = "https://api.z.ai/api/paas/v4/models",
        apiKeyUrl = "https://z.ai/manage-apikey/apikey-list",
        apiKeyUrlDisplay = "z.ai/manage-apikey/apikey-list",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object ZaiCodingPlan : Service(
        id = "zai-coding-plan",
        displayName = "Z.AI Coding Plan",
        icon = Res.drawable.ic_service_zai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "zai-coding-plan",
        chatUrl = "https://api.z.ai/api/coding/paas/v4/chat/completions",
        modelsUrl = "https://api.z.ai/api/coding/paas/v4/models",
        apiKeyUrl = "https://z.ai/manage-apikey/apikey-list",
        apiKeyUrlDisplay = "z.ai/manage-apikey/apikey-list",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object Minimax : Service(
        id = "minimax",
        displayName = "MiniMax",
        icon = Res.drawable.ic_service_minimax,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "minimax",
        chatUrl = "https://api.minimax.io/v1/chat/completions",
        modelsUrl = "https://api.minimax.io/v1/models",
        apiKeyUrl = "https://platform.minimax.io",
        apiKeyUrlDisplay = "platform.minimax.io",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object AiHubMix : Service(
        id = "aihubmix",
        displayName = "AIHubMix",
        icon = Res.drawable.ic_service_aihubmix,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "aihubmix",
        chatUrl = "https://aihubmix.com/v1/chat/completions",
        modelsUrl = "https://aihubmix.com/v1/models",
        apiKeyUrl = "https://aihubmix.com/token",
        apiKeyUrlDisplay = "aihubmix.com/token",
    )

    data object DeepInfra : Service(
        id = "deepinfra",
        displayName = "Deep Infra",
        icon = Res.drawable.ic_service_deepinfra,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "deepinfra",
        chatUrl = "https://api.deepinfra.com/v1/openai/chat/completions",
        modelsUrl = "https://api.deepinfra.com/v1/openai/models",
        apiKeyUrl = "https://deepinfra.com/dash/api_keys",
        apiKeyUrlDisplay = "deepinfra.com/dash/api_keys",
    )

    data object FireworksAI : Service(
        id = "fireworksai",
        displayName = "Fireworks AI",
        icon = Res.drawable.ic_service_fireworksai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "fireworksai",
        chatUrl = "https://api.fireworks.ai/inference/v1/chat/completions",
        modelsUrl = "https://api.fireworks.ai/inference/v1/models",
        apiKeyUrl = "https://app.fireworks.ai/settings/users/api-keys",
        apiKeyUrlDisplay = "app.fireworks.ai/settings/users/api-keys",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
    )

    data object OpenCode : Service(
        id = "opencode",
        displayName = "OpenCode",
        icon = Res.drawable.ic_service_opencode,
        requiresApiKey = false,
        supportsOptionalApiKey = true,
        defaultModel = "big-pickle",
        settingsKeyPrefix = "opencode",
        chatUrl = "https://opencode.ai/zen/v1/chat/completions",
        modelsUrl = "https://opencode.ai/zen/v1/models",
        apiKeyUrl = "https://opencode.ai/console",
        apiKeyUrlDisplay = "opencode.ai/console",
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
        defaultModels = listOf(
            // Free models (limited-time offers)
            ModelDefinition(id = "big-pickle", subtitle = "Free stealth model"),
            ModelDefinition(id = "glm-5.3-flash-free", subtitle = "Free · GLM 5.3 Flash"),
            ModelDefinition(id = "deepseek-v4.1-flash-free", subtitle = "Free · DeepSeek V4.1"),
            ModelDefinition(id = "minimax-m3.1-flash-free", subtitle = "Free · MiniMax M3.1"),
            ModelDefinition(id = "beam-free", subtitle = "Free · Beam"),
            ModelDefinition(id = "ll-alpha-free", subtitle = "Free stealth model"),
            ModelDefinition(id = "exo-free", subtitle = "Free · Exo"),
            ModelDefinition(id = "mimo-v2.6-flash-free", subtitle = "Free · MiMo V2.6"),
            ModelDefinition(id = "nemotron-3-ultra-free", subtitle = "Free · Nemotron 3 Ultra"),
            ModelDefinition(id = "nemotron-3.5-lightning-free", subtitle = "Free · Nemotron 3.5 Lightning"),
            // Paid coding models
            ModelDefinition(id = "claude-sonnet-5-5", subtitle = "Claude Sonnet 5.5"),
            ModelDefinition(id = "claude-opus-5-5", subtitle = "Claude Opus 5.5"),
            ModelDefinition(id = "gpt-6.1-sol", subtitle = "GPT 6.1 Sol"),
            ModelDefinition(id = "gpt-5.5", subtitle = "GPT 5.5"),
            ModelDefinition(id = "gpt-5.3-codex", subtitle = "GPT 5.3 Codex"),
            ModelDefinition(id = "grok-4.7", subtitle = "Grok 4.7"),
            ModelDefinition(id = "glm-5.3", subtitle = "GLM 5.3"),
            ModelDefinition(id = "kimi-k2.7-code", subtitle = "Kimi K2.7 Code"),
            ModelDefinition(id = "deepseek-v4-pro", subtitle = "DeepSeek V4 Pro"),
            ModelDefinition(id = "qwen3.8-max", subtitle = "Qwen3.8 Max"),
        ),
    )

    data object Kilo : Service(
        id = "kilo",
        displayName = "Kilo Gateway",
        icon = Res.drawable.ic_service_kilo,
        // The gateway serves its free models without a key; a key only unlocks the paid ones.
        requiresApiKey = false,
        supportsOptionalApiKey = true,
        defaultModel = "kilo-auto/free",
        settingsKeyPrefix = "kilo",
        chatUrl = "https://api.kilo.ai/api/gateway/chat/completions",
        modelsUrl = "https://api.kilo.ai/api/gateway/models",
        apiKeyUrl = "https://app.kilo.ai",
        apiKeyUrlDisplay = "app.kilo.ai",
        // Kilo routes to many providers and speaks the OpenRouter dialect, so the reasoning
        // text is echoed back the same way OpenRouter expects it.
        reasoningRequestMode = ReasoningRequestMode.REASONING_CONTENT,
        defaultModels = listOf(
            // Free models (no key needed)
            ModelDefinition(id = "kilo-auto/free", subtitle = "Auto Free · rotates free models"),
            ModelDefinition(id = "kilo-auto/efficient", subtitle = "Auto Efficient · cheapest that works"),
            ModelDefinition(id = "minimax/minimax-m3.1-flash:free", subtitle = "MiniMax M3.1 Flash (free)"),
            ModelDefinition(id = "nvidia/nemotron-3.5-lightning:free", subtitle = "Nemotron 3.5 Lightning (free)"),
            ModelDefinition(id = "reflection/beam-free", subtitle = "Beam 1.0 (free)"),
            ModelDefinition(id = "poolside/laguna-s-2.1:free", subtitle = "Laguna S 2.1 (free)"),
            ModelDefinition(id = "cohere/north-mini-code:free", subtitle = "North Mini Code (free)"),
            // Paid models
            ModelDefinition(id = "anthropic/claude-sonnet-5-5", subtitle = "Claude Sonnet 5.5"),
            ModelDefinition(id = "openai/gpt-6.1-sol", subtitle = "GPT 6.1 Sol"),
            ModelDefinition(id = "deepseek/deepseek-v4-pro", subtitle = "DeepSeek V4 Pro"),
            ModelDefinition(id = "qwen/qwen3.8-max", subtitle = "Qwen3.8 Max"),
        ),
    )

    data object PublicAI : Service(
        id = "publicai",
        displayName = "Public AI",
        icon = Res.drawable.ic_service_publicai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "publicai",
        chatUrl = "https://api.publicai.co/v1/chat/completions",
        modelsUrl = "https://api.publicai.co/v1/models",
        apiKeyUrl = "https://platform.publicai.co",
        apiKeyUrlDisplay = "platform.publicai.co",
    )

    /**
     * Crowdsourced LLM compute via the [AI Horde OpenAI proxy](https://oai.aihorde.net/).
     * Model availability depends on online volunteer workers. Anonymous key `0000000000`
     * works at lowest priority; register for a personal key at [aihorde.net/register](https://aihorde.net/register).
     */
    data object AIHorde : Service(
        id = "aihorde",
        displayName = "AI Horde",
        icon = Res.drawable.ic_service_aihorde,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "aihorde",
        chatUrl = "https://oai.aihorde.net/v1/chat/completions",
        modelsUrl = "https://oai.aihorde.net/v1/models",
        apiKeyUrl = "https://aihorde.net/register",
        apiKeyUrlDisplay = "aihorde.net/register",
    )

    // 1min.AI's OpenAI-compatible adapter (not the native /api/* endpoints). It accepts text
    // content only and returns 400 for any unknown request field, so images stay off and
    // reasoning_content is stripped.
    data object OneMinAI : Service(
        id = "1minai",
        displayName = "1min.AI",
        icon = Res.drawable.ic_service_1minai,
        requiresApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "1minai",
        chatUrl = "https://api.1min.ai/openai/v1/chat/completions",
        modelsUrl = "https://api.1min.ai/openai/v1/models",
        apiKeyUrl = "https://app.1min.ai",
        apiKeyUrlDisplay = "app.1min.ai",
        supportsImages = false,
    )

    // Sonar chat-completions path. No authenticated /models list for Sonar (public /v1/models
    // is Agent API only), so the picker uses defaultModels; key validation is special-cased.
    data object Perplexity : Service(
        id = "perplexity",
        displayName = "Perplexity",
        icon = Res.drawable.ic_service_perplexity,
        requiresApiKey = true,
        defaultModel = "sonar-pro",
        settingsKeyPrefix = "perplexity",
        chatUrl = "https://api.perplexity.ai/chat/completions",
        modelsUrl = null,
        defaultModels = listOf(
            ModelDefinition(id = "sonar", subtitle = "Perplexity"),
            ModelDefinition(id = "sonar-pro", subtitle = "Perplexity"),
            ModelDefinition(id = "sonar-reasoning-pro", subtitle = "Perplexity"),
            ModelDefinition(id = "sonar-deep-research", subtitle = "Perplexity"),
        ),
        apiKeyUrl = "https://console.perplexity.ai",
        apiKeyUrlDisplay = "console.perplexity.ai",
    )

    data object OpenAICompatible : Service(
        id = "openai-compatible",
        displayName = "OpenAI-Compatible API",
        icon = Res.drawable.ic_service_openai_compatible,
        requiresApiKey = false,
        supportsOptionalApiKey = true,
        defaultModel = null,
        settingsKeyPrefix = "openai-compatible",
        chatUrl = "/chat/completions",
        responsesUrl = "/responses",
        modelsUrl = "/models",
        executionLocation = ExecutionLocation.USER_CONFIGURED,
    )

    data object LiteRT : Service(
        id = "litert",
        displayName = "Local Model",
        icon = Res.drawable.ic_service_litert,
        requiresApiKey = false,
        defaultModel = null,
        settingsKeyPrefix = "litert",
        isOnDevice = true,
        executionLocation = ExecutionLocation.LOCAL,
    )

    companion object {
        val all: List<Service> get() = listOf(Free, AtlasCloud, DoraiCloudAuto, Gemini, Anthropic, OpenAI, DeepSeek, Mistral, XAI, OpenRouter, Requesty, Cloudflare, CloudflareAIGateway, Groq, Nvidia, Cerebras, OllamaCloud, LongCat, Together, HuggingFace, Venice, Moonshot, Zai, ZaiCodingPlan, Minimax, AiHubMix, DeepInfra, FireworksAI, OpenCode, Kilo, PublicAI, AIHorde, OneMinAI, Perplexity, OpenAICompatible, LiteRT)

        const val DEFAULT_OPENAI_COMPATIBLE_BASE_URL = "http://localhost:11434/v1"

        /**
         * Whether [service] honors a user-supplied custom base URL / account id.
         *
         * Only the OpenAI-Compatible gateway re-points its endpoints to a user URL, and
         * Cloudflare's "base URL" field actually stores the account id used to fill the
         * `{account_id}` template. Every hosted provider owns a canonical endpoint; a
         * custom base URL entered for one of them must never be spliced into its URLs
         * (it would produce malformed requests). Callers that build request URLs and
         * the settings UI both gate on this.
         */
        fun acceptsCustomBaseUrl(service: Service): Boolean = service is Service.OpenAICompatible || service is Service.Cloudflare || service is Service.CloudflareAIGateway

        /**
         * Base URL for an OpenAI-Compatible instance, ready for an endpoint path to be appended.
         * Users often paste the full chat endpoint (`…/v1/chat/completions`); that suffix is dropped
         * so it isn't doubled, and so the models and responses paths resolve against the real base.
         */
        fun normalizeOpenAICompatibleBaseUrl(baseUrl: String): String = baseUrl.ifBlank { DEFAULT_OPENAI_COMPATIBLE_BASE_URL }
            .trim()
            .trimEnd('/')
            .let { url -> if (url.endsWith(OpenAICompatible.chatUrl, ignoreCase = true)) url.dropLast(OpenAICompatible.chatUrl.length) else url }
            .trimEnd('/')

        fun fromId(id: String): Service = fromIdOrNull(id) ?: Free

        /** Null for unknown/corrupt ids instead of silently substituting [Free]. */
        fun fromIdOrNull(id: String): Service? = all.find { it.id == id }

        /**
         * Where this service's inference actually runs. For [OpenAICompatible] the
         * endpoint decides: loopback/private/link-local hosts are on-device LAN
         * (local Ollama, LM Studio, llama.cpp), everything else is a remote cloud.
         *
         * @param baseUrl the instance's configured base URL; falls back to the
         *   built-in default (`http://localhost:11434/v1`) when unset.
         */
        fun resolveExecutionLocation(service: Service, baseUrl: String? = null): ExecutionLocation = when (service.executionLocation) {
            ExecutionLocation.LOCAL, ExecutionLocation.CLOUD -> service.executionLocation
            ExecutionLocation.USER_CONFIGURED -> if (isOpenAiCompatibleLocalEndpoint(baseUrl)) ExecutionLocation.LOCAL else ExecutionLocation.CLOUD
        }

        /**
         * True when [baseUrl] points at a loopback or private-network endpoint. Blank
         * input falls back to the default localhost Ollama URL, mirroring
         * [normalizeOpenAICompatibleBaseUrl]. Malformed input (no scheme, unparseable)
         * is classified CLOUD — Ktor's lenient parser silently substitutes
         * `localhost` for unparseable strings, which would otherwise grant the
         * Local privacy badge to an endpoint we could not verify.
         */
        internal fun isOpenAiCompatibleLocalEndpoint(baseUrl: String?): Boolean {
            val raw = baseUrl?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_OPENAI_COMPATIBLE_BASE_URL
            if (!raw.contains("://")) return false
            val url = runCatching { Url(raw) }.getOrNull() ?: return false
            val host = url.host.lowercase().trim('[', ']').trimEnd('.')
            if (host.isEmpty()) return false
            if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return true
            if (host.contains(":") || host.split(".").size == 4) {
                // Non-public addresses are exactly what the SSRF guard blocks as fetch
                // destinations — reuse it so "local" and "unfetchable" stay consistent.
                return NetworkAddressGuard.isBlockedIp(host)
            }
            return false
        }
    }

    val apiKeyKey: String get() = "service_${settingsKeyPrefix}_api_key"
    val modelIdKey: String get() = "service_${settingsKeyPrefix}_model_id"
    val baseUrlKey: String get() = "service_${settingsKeyPrefix}_base_url"
}
