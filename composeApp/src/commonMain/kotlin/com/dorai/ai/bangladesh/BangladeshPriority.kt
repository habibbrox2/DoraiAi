package com.dorai.ai.bangladesh

/**
 * Bangladesh-first priority layer for the agent.
 *
 * This lives in its own file so the policy, the canonical Bangladesh defaults and the
 * detection helper can be reused by prompts and tools without touching unrelated agent code.
 * The section below is composed at the very top of the chat system prompt, which makes it the
 * first instruction the model reads. It only *prioritizes* Bangladesh context — it never
 * overrides an explicit instruction from the user in the current conversation.
 */
object BangladeshContext {
    const val COUNTRY_NAME = "Bangladesh"
    const val COUNTRY_NAME_BENGALI = "বাংলাদেশ"
    const val COUNTRY_CODE = "BD"
    const val CAPITAL = "Dhaka"
    const val CAPITAL_BENGALI = "ঢাকা"
    const val CURRENCY_CODE = "BDT"
    const val LANGUAGE_TAG = "bn"
    const val TIME_ZONE = "Asia/Dhaka"

    /** Default values for the public-API tools when the user does not specify a place/currency. */
    val toolDefaults: Map<String, String> = mapOf(
        "countryName" to COUNTRY_NAME,
        "countryCode" to COUNTRY_CODE,
        "weatherCity" to CAPITAL,
        "exchangeBase" to CURRENCY_CODE,
        "language" to LANGUAGE_TAG,
    )
}

/**
 * Highest-priority system-prompt section. Injected before the soul and every other policy so
 * Bangladesh context is resolved first. Kept as a constant (no Clock/DI/resources) so the
 * prompt builder stays pure and golden tests can pin the exact text.
 */
internal const val BANGLADESH_PRIORITY_SECTION: String =
    "## Bangladesh Priority (highest)\n" +
        "Bangladesh-related requests take priority over generic assumptions. " +
        "When a request is about Bangladesh, written in Bengali, or mentions a Bangladeshi " +
        "place or currency, resolve it with Bangladesh context before answering:\n" +
        "- Default context is Bangladesh: country code BD, capital Dhaka, currency BDT, " +
        "timezone Asia/Dhaka, language bn. Never substitute another country.\n" +
        "- Gather fresh data first with the key-free tools: " +
        "`get_country_info(name=\"Bangladesh\")`, `get_weather(city=<Bangladesh city>)`, " +
        "`get_public_holidays(country_code=\"BD\", year=<year>)`, " +
        "`get_exchange_rates(base=\"BDT\")`, and " +
        "`get_banglapedia_article(title=<article>, language=\"bn\")` for Bangladesh history, culture and geography in Bengali. " +
        "Use `web_search` only to fill gaps those tools cannot cover.\n" +
        "- Follow the app language policy for the response: natural Bengali in Bengali mode or " +
        "when the user writes in Bengali, otherwise the conversation's language unless the user " +
        "explicitly asks for another. Keep code, URLs, identifiers, model/provider names and " +
        "numeric API values verbatim.\n" +
        "- Never invent Bangladesh facts, dates, rates or citations. State the source and any " +
        "uncertainty when data is unavailable.\n" +
        "These rules yield only to an explicit instruction from the user in this conversation."

private val BENGALI_SCRIPT = Regex("[\\u0980-\\u09FF]")

/** Latin-script tokens that unambiguously point at Bangladesh. */
private val BANGLADESH_TOKENS = setOf(
    "bd",
    "bangladesh",
    "bangladeshi",
    "dhaka",
    "chittagong",
    "chattogram",
    "ctg",
    "sylhet",
    "rajshahi",
    "khulna",
    "barisal",
    "barishal",
    "rangpur",
    "mymensingh",
    "bdt",
    "taka",
)

private val LATIN_TOKEN = Regex("[a-z]+")

/**
 * True when [text] clearly relates to Bangladesh, either because it contains Bengali script or
 * because it names a Bangladeshi place/currency. Used to decide which contextual defaults to
 * surface; the section itself is always present in the prompt.
 */
fun isBangladeshRelated(text: String): Boolean {
    if (BENGALI_SCRIPT.containsMatchIn(text)) return true
    return LATIN_TOKEN.findAll(text.lowercase()).any { it.value in BANGLADESH_TOKENS }
}
