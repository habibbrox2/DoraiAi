package com.dorai.ai.tools.publicapi

import com.dorai.ai.httpClient
import com.dorai.ai.network.tools.ParameterSchema
import com.dorai.ai.network.tools.Tool
import com.dorai.ai.network.tools.ToolInfo
import com.dorai.ai.network.tools.ToolSchema
import com.dorai.ai.tools.isBlockedFetchHost
import com.dorai.ai.tools.resolveRedirect
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.tool_define_word_description
import dorai.composeapp.generated.resources.tool_define_word_name
import dorai.composeapp.generated.resources.tool_get_banglapedia_article_description
import dorai.composeapp.generated.resources.tool_get_banglapedia_article_name
import dorai.composeapp.generated.resources.tool_get_billionaire_rankings_description
import dorai.composeapp.generated.resources.tool_get_billionaire_rankings_name
import dorai.composeapp.generated.resources.tool_get_cat_fact_description
import dorai.composeapp.generated.resources.tool_get_cat_fact_name
import dorai.composeapp.generated.resources.tool_get_coin_price_description
import dorai.composeapp.generated.resources.tool_get_coin_price_name
import dorai.composeapp.generated.resources.tool_get_country_info_description
import dorai.composeapp.generated.resources.tool_get_country_info_name
import dorai.composeapp.generated.resources.tool_get_exchange_rates_description
import dorai.composeapp.generated.resources.tool_get_exchange_rates_name
import dorai.composeapp.generated.resources.tool_get_fbi_wanted_description
import dorai.composeapp.generated.resources.tool_get_fbi_wanted_name
import dorai.composeapp.generated.resources.tool_get_india_mutual_fund_description
import dorai.composeapp.generated.resources.tool_get_india_mutual_fund_name
import dorai.composeapp.generated.resources.tool_get_metal_price_description
import dorai.composeapp.generated.resources.tool_get_metal_price_name
import dorai.composeapp.generated.resources.tool_get_openfda_drug_label_description
import dorai.composeapp.generated.resources.tool_get_openfda_drug_label_name
import dorai.composeapp.generated.resources.tool_get_public_holidays_description
import dorai.composeapp.generated.resources.tool_get_public_holidays_name
import dorai.composeapp.generated.resources.tool_get_random_joke_description
import dorai.composeapp.generated.resources.tool_get_random_joke_name
import dorai.composeapp.generated.resources.tool_get_test_post_description
import dorai.composeapp.generated.resources.tool_get_test_post_name
import dorai.composeapp.generated.resources.tool_get_us_agency_spending_description
import dorai.composeapp.generated.resources.tool_get_us_agency_spending_name
import dorai.composeapp.generated.resources.tool_get_us_labor_stats_description
import dorai.composeapp.generated.resources.tool_get_us_labor_stats_name
import dorai.composeapp.generated.resources.tool_get_us_treasury_debt_description
import dorai.composeapp.generated.resources.tool_get_us_treasury_debt_name
import dorai.composeapp.generated.resources.tool_get_weather_description
import dorai.composeapp.generated.resources.tool_get_weather_name
import dorai.composeapp.generated.resources.tool_lookup_brazil_postal_code_description
import dorai.composeapp.generated.resources.tool_lookup_brazil_postal_code_name
import dorai.composeapp.generated.resources.tool_lookup_card_bin_description
import dorai.composeapp.generated.resources.tool_lookup_card_bin_name
import dorai.composeapp.generated.resources.tool_predict_age_description
import dorai.composeapp.generated.resources.tool_predict_age_name
import dorai.composeapp.generated.resources.tool_public_api_tools_description
import dorai.composeapp.generated.resources.tool_public_api_tools_name
import dorai.composeapp.generated.resources.tool_search_archive_items_description
import dorai.composeapp.generated.resources.tool_search_archive_items_name
import dorai.composeapp.generated.resources.tool_search_books_description
import dorai.composeapp.generated.resources.tool_search_books_name
import dorai.composeapp.generated.resources.tool_search_crossref_works_description
import dorai.composeapp.generated.resources.tool_search_crossref_works_name
import dorai.composeapp.generated.resources.tool_search_federal_register_description
import dorai.composeapp.generated.resources.tool_search_federal_register_name
import dorai.composeapp.generated.resources.tool_search_js_libraries_description
import dorai.composeapp.generated.resources.tool_search_js_libraries_name
import dorai.composeapp.generated.resources.tool_search_openalex_works_description
import dorai.composeapp.generated.resources.tool_search_openalex_works_name
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Clock

/**
 * A curated starter pack of genuinely free public REST APIs, exposed as agent tools.
 *
 * Only endpoints that need no API key and are reachable over HTTPS are included. The API list
 * is a fixed allowlist of hosts in this file — the model never supplies a URL or a host, only
 * typed values which are percent-encoded before they reach a query/path. That keeps these tools
 * out of SSRF territory by construction; [fetchJson] still re-checks the scheme and host.
 *
 * This is intentionally a small, high-signal set. `fetch_url` remains available for arbitrary
 * URLs, and MCP servers remain the extension point for APIs that need auth or extra methods.
 */
object PublicApiTools {

    val groupInfo = ToolInfo(
        id = "public_api_tools",
        name = "Public API Tools",
        description = "Master switch for curated key-free public APIs (weather, countries, exchange rates, holidays, dictionary, books, facts, jokes, coin prices, age prediction, Banglapedia, finance data, government data, scholarly search, archives)",
        nameRes = Res.string.tool_public_api_tools_name,
        descriptionRes = Res.string.tool_public_api_tools_description,
    )

    val all: List<Tool> = listOf(
        weatherTool,
        countryInfoTool,
        exchangeRatesTool,
        publicHolidaysTool,
        dictionaryTool,
        bookSearchTool,
        catFactTool,
        randomJokeTool,
        coinPriceTool,
        agePredictionTool,
        banglapediaTool,
        usTreasuryDebtTool,
        indiaMutualFundTool,
        cardBinTool,
        metalPriceTool,
        billionaireRankingsTool,
        federalRegisterTool,
        usAgencySpendingTool,
        brazilPostalCodeTool,
        usLaborStatsTool,
        fbiWantedTool,
        jsLibraryTool,
        testPostTool,
        openAlexWorksTool,
        crossrefWorksTool,
        archiveItemsTool,
        openFdaDrugLabelTool,
    )

    val toolInfos: List<ToolInfo> = listOf(
        info("get_weather", "Weather", "Current weather and a 3-day forecast from Open-Meteo", Res.string.tool_get_weather_name, Res.string.tool_get_weather_description),
        info("get_country_info", "Country Info", "Country facts from REST Countries", Res.string.tool_get_country_info_name, Res.string.tool_get_country_info_description),
        info("get_exchange_rates", "Exchange Rates", "Currency exchange rates from Frankfurter/ECB", Res.string.tool_get_exchange_rates_name, Res.string.tool_get_exchange_rates_description),
        info("get_public_holidays", "Public Holidays", "Public holidays for a country and year from Nager.Date", Res.string.tool_get_public_holidays_name, Res.string.tool_get_public_holidays_description),
        info("define_word", "Dictionary", "English word definitions from the Free Dictionary API", Res.string.tool_define_word_name, Res.string.tool_define_word_description),
        info("search_books", "Book Search", "Book search from Open Library", Res.string.tool_search_books_name, Res.string.tool_search_books_description),
        info("get_cat_fact", "Cat Fact", "A random cat fact from Cat Fact Ninja", Res.string.tool_get_cat_fact_name, Res.string.tool_get_cat_fact_description),
        info("get_random_joke", "Random Joke", "A random joke from the Chuck Norris API", Res.string.tool_get_random_joke_name, Res.string.tool_get_random_joke_description),
        info("get_coin_price", "Coin Price", "Cryptocurrency prices from CoinGecko", Res.string.tool_get_coin_price_name, Res.string.tool_get_coin_price_description),
        info("predict_age", "Age Prediction", "Estimated age for a first name from Agify", Res.string.tool_predict_age_name, Res.string.tool_predict_age_description),
        info("get_banglapedia_article", "Banglapedia Article", "Bangladesh encyclopedia articles from Banglapedia", Res.string.tool_get_banglapedia_article_name, Res.string.tool_get_banglapedia_article_description),
        info("get_us_treasury_debt", "US Treasury Debt", "US public debt outstanding from FiscalData (Treasury)", Res.string.tool_get_us_treasury_debt_name, Res.string.tool_get_us_treasury_debt_description),
        info("get_india_mutual_fund", "India Mutual Funds", "Search Indian mutual fund schemes and latest NAV from MFAPI", Res.string.tool_get_india_mutual_fund_name, Res.string.tool_get_india_mutual_fund_description),
        info("lookup_card_bin", "Card BIN Lookup", "Card issuer, network and country from Binlist by first 6-8 digits", Res.string.tool_lookup_card_bin_name, Res.string.tool_lookup_card_bin_description),
        info("get_metal_price", "Metal Price", "Delayed spot gold/silver metal prices from goldprice.dev", Res.string.tool_get_metal_price_name, Res.string.tool_get_metal_price_description),
        info("get_billionaire_rankings", "Billionaire Rankings", "Top billionaires live net worth from Billionaire Tracker (free top 25)", Res.string.tool_get_billionaire_rankings_name, Res.string.tool_get_billionaire_rankings_description),
        info("search_federal_register", "Federal Register Search", "Search US Federal Register documents from federalregister.gov", Res.string.tool_search_federal_register_name, Res.string.tool_search_federal_register_description),
        info("get_us_agency_spending", "US Agency Spending", "US federal agency overview and spending totals from USAspending.gov", Res.string.tool_get_us_agency_spending_name, Res.string.tool_get_us_agency_spending_description),
        info("lookup_brazil_postal_code", "Brazil Postal Code", "Look up a Brazilian CEP postal code address from BrasilAPI", Res.string.tool_lookup_brazil_postal_code_name, Res.string.tool_lookup_brazil_postal_code_description),
        info("get_us_labor_stats", "US Labor Statistics", "US labor series (unemployment, inflation) from Bureau of Labor Statistics", Res.string.tool_get_us_labor_stats_name, Res.string.tool_get_us_labor_stats_description),
        info("get_fbi_wanted", "FBI Wanted", "FBI wanted persons list from api.fbi.gov", Res.string.tool_get_fbi_wanted_name, Res.string.tool_get_fbi_wanted_description),
        info("search_js_libraries", "JS Library Search", "Latest version and CDN links for JS libraries from CDNJS", Res.string.tool_search_js_libraries_name, Res.string.tool_search_js_libraries_description),
        info("get_test_post", "Test Post (Fake Data)", "Fake placeholder post from JSONPlaceholder for testing", Res.string.tool_get_test_post_name, Res.string.tool_get_test_post_description),
        info("search_openalex_works", "OpenAlex Works", "Search scholarly works from OpenAlex", Res.string.tool_search_openalex_works_name, Res.string.tool_search_openalex_works_description),
        info("search_crossref_works", "Crossref Works", "Search scholarly works and DOIs from Crossref", Res.string.tool_search_crossref_works_name, Res.string.tool_search_crossref_works_description),
        info("search_archive_items", "Internet Archive Search", "Search Internet Archive items by keyword", Res.string.tool_search_archive_items_name, Res.string.tool_search_archive_items_description),
        info("get_openfda_drug_label", "FDA Drug Labels", "Search US FDA drug label data from openFDA", Res.string.tool_get_openfda_drug_label_name, Res.string.tool_get_openfda_drug_label_description),
    )

    private fun info(
        id: String,
        name: String,
        description: String,
        nameRes: StringResource,
        descriptionRes: StringResource,
    ) = ToolInfo(
        id = id,
        name = name,
        description = description,
        nameRes = nameRes,
        descriptionRes = descriptionRes,
        // The group switch in Settings -> Tools is the only control for this pack.
        userToggleable = false,
    )
}

// ---------------------------------------------------------------------------
// Shared HTTP + JSON plumbing
// ---------------------------------------------------------------------------

internal const val MAX_RESPONSE_BYTES = 128L * 1024

// openFDA drug label payloads routinely exceed the shared 128 KB cap (a single
// aspirin label was measured at ~132 KB), which truncated the JSON mid-document
// and made the tool fail. The downstream 20K tool-result truncation still bounds
// what reaches the model, so only this tool gets the larger read cap.
internal const val OPENFDA_MAX_RESPONSE_BYTES = 512L * 1024

/** Manual redirect hops allowed per call; every hop re-runs [validatePublicApiUrl]. */
internal const val MAX_REDIRECTS = 3

/** Cap on any model-supplied argument value, in characters (before percent-encoding). */
internal const val MAX_QUERY_CHARS = 1_000

internal const val FAKE_DATA_NOTICE =
    "FAKE placeholder data from JSONPlaceholder, for API testing only — never present it as real-world facts or news."

internal const val OPENFDA_DISCLAIMER =
    "openFDA disclaimer: do not rely on openFDA to make decisions regarding medical care; results are unvalidated."

private const val USER_AGENT = "Mozilla/5.0 (compatible; DORAI-AI/1.0)"

private val json = Json { ignoreUnknownKeys = true }

private val client = httpClient {
    // Redirects are followed by hand in fetchJson so every hop re-runs the host
    // validation — automatic following let an allowlisted host bounce the request
    // to an arbitrary host/scheme (same pattern as FetchUrlTool).
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = 12_000
        connectTimeoutMillis = 8_000
    }
}

private class PublicApiTool(
    override val schema: ToolSchema,
    private val run: suspend (Map<String, Any>) -> Any,
) : Tool {
    override suspend fun execute(args: Map<String, Any>): Any = try {
        run(args)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        mapOf("success" to false, "error" to "${schema.name} failed: ${e.message}")
    }
}

/**
 * Re-check scheme, exact host, absence of URL credentials, default port and the shared SSRF
 * host guard. Runs on the initial URL and again on every redirect hop — [expectedHost] is
 * always the original allowlisted host, so redirects are same-host-only by construction.
 */
internal fun validatePublicApiUrl(url: Url, expectedHost: String) {
    require(url.protocol.name.equals("https", ignoreCase = true)) { "only https is allowed" }
    require(url.host.equals(expectedHost, ignoreCase = true)) { "unexpected host: ${url.host}" }
    require(url.port == 443) { "unexpected port: ${url.port}" }
    require(url.encodedUser.isNullOrEmpty() && url.encodedPassword.isNullOrEmpty()) { "credentials in the URL are not allowed" }
    require(!isBlockedFetchHost(url.host)) { "blocked host: ${url.host}" }
}

private suspend fun sendPublicApiRequest(httpClient: HttpClient, url: Url): HttpResponse = httpClient.get(url) {
    header("User-Agent", USER_AGENT)
    header("Accept", "application/json")
}

/**
 * Fetch a JSON document from a fixed host. The host is an exact-match allowlist entry owned by
 * this file; [url] is built from constants plus encoded user values, never from raw model input.
 * Automatic redirects are disabled on the client; 3xx responses are followed manually (at most
 * [MAX_REDIRECTS] hops) only when the Location target passes [validatePublicApiUrl] against the
 * same original host. [httpClient] is injectable for MockEngine redirect tests.
 */
internal suspend fun fetchJson(
    host: String,
    url: String,
    maxBytes: Long = MAX_RESPONSE_BYTES,
    httpClient: HttpClient = client,
): Map<String, Any?> {
    var current = runCatching { Url(url) }.getOrNull()
        ?: error("invalid public API URL")
    validatePublicApiUrl(current, host)
    // The manual hop loop below is only sound when the client does not auto-follow
    // redirects behind it; the production client sets followRedirects=false.

    var response = sendPublicApiRequest(httpClient, current)
    var hops = 0
    while (response.status.value in 300..399) {
        val location = response.headers[HttpHeaders.Location] ?: break
        if (++hops > MAX_REDIRECTS) {
            return mapOf(
                "success" to false,
                "status" to response.status.value,
                "error" to "too many redirects",
            )
        }
        current = runCatching { resolveRedirect(current, location) }.getOrNull()
            ?: error("invalid redirect")
        validatePublicApiUrl(current, host)
        response = sendPublicApiRequest(httpClient, current)
    }
    val raw = response.bodyAsChannel()
        .readRemaining(maxBytes)
        .readByteArray()
        .decodeToString()

    if (!response.status.isSuccess()) {
        return mapOf(
            "success" to false,
            "status" to response.status.value,
            "error" to raw.take(2_000),
        )
    }

    return mapOf(
        "success" to true,
        "source" to host,
        "data" to json.parseToJsonElement(raw).toPlain(),
    )
}

/** Convert kotlinx.serialization's tree into types [ToolExecutor] already knows how to encode. */
internal fun JsonElement.toPlain(): Any? = when (this) {
    JsonNull -> null

    is JsonObject -> entries.associate { (key, value) -> key to value.toPlain() }

    is JsonArray -> map { it.toPlain() }

    is JsonPrimitive -> when {
        isString -> content
        booleanOrNull != null -> boolean
        intOrNull != null -> int
        longOrNull != null -> long
        doubleOrNull != null -> double
        else -> content
    }
}

/** Build a query string. Values must already be encoded by [encodeQueryValue]. */
internal fun buildQuery(vararg pairs: Pair<String, String?>): String = buildString {
    var first = true
    for ((key, value) in pairs) {
        if (value.isNullOrBlank()) continue
        if (!first) append('&')
        first = false
        append(key).append('=').append(value)
    }
}

/** RFC 3986 form-style encoding: unreserved bytes stay, space becomes '+', everything else is escaped. */
internal fun encodeQueryValue(value: String): String = encode(value, spaceAsPlus = true)

internal fun encodePathValue(value: String): String = encode(value, spaceAsPlus = false)

private fun encode(value: String, spaceAsPlus: Boolean): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = byte.toInt() and 0xFF
        when {
            c in ('A'.code..'Z'.code) || c in ('a'.code..'z'.code) || c in ('0'.code..'9'.code) ||
                c in listOf('-'.code, '.'.code, '_'.code, '~'.code) -> append(c.toChar())

            c == ' '.code && spaceAsPlus -> append('+')

            else -> {
                append('%')
                append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}

private fun checkedLength(name: String, value: String): String {
    require(value.length <= MAX_QUERY_CHARS) { "$name is too long (max $MAX_QUERY_CHARS characters)" }
    return value
}

private fun Map<String, Any>.required(name: String): String = checkedLength(
    name,
    this[name]?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: error("$name is required"),
)

private fun Map<String, Any>.optional(name: String, default: String = ""): String = this[name]?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { checkedLength(name, it) } ?: default

private fun numberArg(args: Map<String, Any>, name: String): String? = args[name]?.toString()?.trim()?.takeIf { it.length <= MAX_QUERY_CHARS && it.toDoubleOrNull() != null }

/**
 * Prepend disclosure [markers] to a successful [fetchJson] result. Markers come first so they
 * survive the downstream 20K tool-result truncation; failed results pass through unchanged.
 */
internal fun withDataMarkers(result: Map<String, Any?>, markers: Map<String, Any>): Map<String, Any?> = if (result["success"] != true) result else markers + result

/** Accept both JSON `2026` and `2026.0` from models that emit every number as a double. */
private fun fourDigitYearArg(args: Map<String, Any>): String? = args["year"]?.toString()?.trim()
    ?.removeSuffix(".0")
    ?.takeIf { it.length == 4 && it.toIntOrNull() != null }

/**
 * Offline coordinates for common Bangladeshi cities. These are used before geocoding so a BD city
 * resolves deterministically (and without an extra network hop) for `get_weather`.
 */
internal val BD_CITY_PRESETS: Map<String, Pair<String, String>> = mapOf(
    "dhaka" to ("23.8103" to "90.4125"),
    "chattogram" to ("22.3569" to "91.7832"),
    "chittagong" to ("22.3569" to "91.7832"),
    "ctg" to ("22.3569" to "91.7832"),
    "sylhet" to ("24.8949" to "91.8687"),
    "rajshahi" to ("24.3636" to "88.6241"),
    "khulna" to ("22.8456" to "89.5403"),
    "barisal" to ("22.7010" to "90.3535"),
    "barishal" to ("22.7010" to "90.3535"),
    "rangpur" to ("25.7439" to "89.2752"),
    "mymensingh" to ("24.7471" to "90.4203"),
    "narayanganj" to ("23.6238" to "90.4990"),
    "gazipur" to ("23.9999" to "90.4203"),
)

/** Resolve a Bangladeshi city name to preset coordinates, or null when it is not a preset. */
internal fun bdCityPreset(city: String): Pair<String, String>? {
    val key = city.trim().lowercase().removeSuffix(" city").trim()
    return BD_CITY_PRESETS[key]
}

// ---------------------------------------------------------------------------
// URL builders (kept internal so tests can pin them without network access)
// ---------------------------------------------------------------------------

internal fun geocodeUrl(city: String): String = "https://geocoding-api.open-meteo.com/v1/search?" + buildQuery(
    "name" to encodeQueryValue(city),
    "count" to "1",
    "language" to "en",
    "format" to "json",
)

internal fun forecastUrl(latitude: String, longitude: String, temperatureUnit: String): String = "https://api.open-meteo.com/v1/forecast?" + buildQuery(
    "latitude" to encodeQueryValue(latitude),
    "longitude" to encodeQueryValue(longitude),
    "current" to "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m",
    "daily" to "weather_code,temperature_2m_max,temperature_2m_min",
    "timezone" to "auto",
    "temperature_unit" to temperatureUnit,
    "forecast_days" to "3",
)

internal fun countryUrl(name: String): String = "https://restcountries.com/v3.1/name/${encodePathValue(name)}?" + buildQuery(
    "fields" to "name,capital,region,subregion,population,area,flag,cca2,cca3,currencies,languages,timezones,latlng",
)

internal fun exchangeUrl(base: String, symbols: String): String = "https://api.frankfurter.app/latest?" + buildQuery(
    "from" to encodeQueryValue(base),
    "to" to symbols.takeIf { it.isNotBlank() }?.let(::encodeQueryValue),
)

internal fun holidaysUrl(countryCode: String, year: String): String = "https://date.nager.at/api/v3/PublicHolidays/${encodePathValue(year)}/${encodePathValue(countryCode)}"

internal fun dictionaryUrl(word: String): String = "https://api.dictionaryapi.dev/api/v2/entries/en/${encodePathValue(word)}"

internal fun booksUrl(query: String, limit: Int): String = "https://openlibrary.org/search.json?" + buildQuery(
    "q" to encodeQueryValue(query),
    "limit" to limit.toString(),
    "fields" to "key,title,author_name,first_publish_year,subject",
)

internal fun coinPriceUrl(ids: String, currencies: String): String = "https://api.coingecko.com/api/v3/simple/price?" + buildQuery(
    "ids" to encodeQueryValue(ids),
    "vs_currencies" to encodeQueryValue(currencies),
)

internal fun ageUrl(name: String): String = "https://api.agify.io/?" + buildQuery("name" to encodeQueryValue(name))

internal fun banglapediaUrl(title: String, chars: Int, bengali: Boolean = false): String {
    val host = if (bengali) "bn.banglapedia.org" else "en.banglapedia.org"
    return "https://$host/api.php?" + buildQuery(
        "action" to "query",
        "format" to "json",
        "redirects" to "1",
        "prop" to "extracts",
        "exintro" to "1",
        "explaintext" to "1",
        "exchars" to chars.toString(),
        "titles" to encodeQueryValue(title),
    )
}

internal fun usTreasuryDebtUrl(pageSize: Int): String = "https://api.fiscaldata.treasury.gov/services/api/fiscal_service/v2/accounting/od/debt_to_penny?" + buildQuery(
    "sort" to encodeQueryValue("-record_date"),
    "page%5Bsize%5D" to pageSize.toString(),
)

internal fun indiaMutualFundSearchUrl(query: String): String = "https://api.mfapi.in/mf/search?" + buildQuery("q" to encodeQueryValue(query))

internal fun indiaMutualFundLatestUrl(schemeCode: String): String = "https://api.mfapi.in/mf/${encodePathValue(schemeCode)}/latest"

internal fun binLookupUrl(bin: String): String = "https://lookup.binlist.net/${encodePathValue(bin)}"

internal fun metalPriceUrl(symbol: String): String = "https://api.goldprice.dev/v1/prices?" + buildQuery(
    "symbol" to encodeQueryValue(symbol),
)

internal fun billionaireRankingsUrl(limit: Int): String = "https://billionairetracker.us/api/v1/rankings?" + buildQuery("limit" to limit.toString())

internal fun federalRegisterUrl(term: String, perPage: Int): String = "https://www.federalregister.gov/api/v1/documents.json?" + buildQuery(
    "conditions%5Bterm%5D" to encodeQueryValue(term),
    "per_page" to perPage.toString(),
)

internal fun usaSpendingAgencyUrl(code: String): String = "https://api.usaspending.gov/api/v2/agency/${encodePathValue(code)}/"

internal fun brazilCepUrl(cep: String): String = "https://brasilapi.com.br/api/cep/v1/${encodePathValue(cep)}"

internal fun blsSeriesUrl(seriesId: String): String = "https://api.bls.gov/publicAPI/v1/timeseries/data/${encodePathValue(seriesId)}"

internal fun fbiWantedUrl(pageSize: Int): String = "https://api.fbi.gov/wanted/v1/list?" + buildQuery(
    "format" to "json",
    "pageSize" to pageSize.toString(),
    "page" to "1",
)

internal fun cdnjsLibraryUrl(name: String): String = "https://api.cdnjs.com/libraries/${encodePathValue(name)}?" + buildQuery(
    "fields" to "name,version,latest,description,homepage,license",
)

internal fun testPostUrl(id: Int): String = "https://jsonplaceholder.typicode.com/posts/${encodePathValue(id.toString())}"

internal fun openAlexWorksUrl(query: String, limit: Int): String = "https://api.openalex.org/works?" + buildQuery(
    "search" to encodeQueryValue(query),
    "per-page" to limit.toString(),
    "select" to "id,title,doi,publication_year,cited_by_count,type",
)

internal fun crossrefWorksUrl(query: String, limit: Int): String = "https://api.crossref.org/works?" + buildQuery(
    "query" to encodeQueryValue(query),
    "rows" to limit.toString(),
    "select" to "DOI,title,author,published,type",
)

internal fun archiveItemsUrl(query: String, limit: Int): String = "https://archive.org/advancedsearch.php?" + buildQuery(
    "q" to encodeQueryValue(query),
    "fl%5B%5D" to "identifier",
    "fl%5B%5D" to "title",
    "output" to "json",
    "rows" to limit.toString(),
)

internal fun openFdaDrugLabelUrl(search: String): String = "https://api.fda.gov/drug/label.json?" + buildQuery(
    "search" to encodeQueryValue(search),
    "limit" to "1",
)

// ---------------------------------------------------------------------------
// Tools
// ---------------------------------------------------------------------------

private val weatherTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_weather",
        description = "Get current weather and a 3-day forecast for a city, or for explicit latitude/longitude. Uses Open-Meteo and needs no API key. Bangladeshi cities have offline coordinate presets (Dhaka, Chattogram, Sylhet, Rajshahi, Khulna, Barisal, Rangpur, Mymensingh, Narayanganj, Gazipur), so they resolve without geocoding. Use this for any weather question.",
        parameters = mapOf(
            "city" to ParameterSchema("string", "City name, e.g. 'Dhaka' or 'London'. Bangladeshi cities use built-in coordinate presets. Optional if latitude and longitude are given.", false),
            "latitude" to ParameterSchema("number", "Latitude. Optional when city is given.", false),
            "longitude" to ParameterSchema("number", "Longitude. Optional when city is given.", false),
            "unit" to ParameterSchema("string", "Temperature unit: celsius (default) or fahrenheit.", false),
        ),
    ),
    run = { args ->
        val unit = if (args.optional("unit").equals("fahrenheit", ignoreCase = true)) "fahrenheit" else "celsius"
        val (latitude, longitude, place) = resolveCoordinates(args)
        val result = fetchJson("api.open-meteo.com", forecastUrl(latitude, longitude, unit)).toMutableMap()
        if (place.isNotBlank()) result["place"] = place
        result
    },
)

private suspend fun resolveCoordinates(args: Map<String, Any>): Triple<String, String, String> {
    numberArg(args, "latitude")?.let { lat ->
        numberArg(args, "longitude")?.let { lon -> return Triple(lat, lon, "") }
    }
    val city = args.optional("city")
    require(city.isNotEmpty()) { "city or latitude+longitude is required" }

    bdCityPreset(city)?.let { (lat, lon) ->
        return Triple(lat, lon, city)
    }

    val geo = fetchJson("geocoding-api.open-meteo.com", geocodeUrl(city))
    if (geo["success"] != true) return Triple("", "", city)
    @Suppress("UNCHECKED_CAST")
    val results = (geo["data"] as? Map<String, Any?>)?.get("results") as? List<Map<String, Any?>>
    val first = results?.firstOrNull() ?: error("location not found: $city")
    val latitude = first["latitude"]?.toString() ?: error("location has no latitude")
    val longitude = first["longitude"]?.toString() ?: error("location has no longitude")
    val label = listOfNotNull(first["name"]?.toString(), first["country"]?.toString()).joinToString(", ")
    return Triple(latitude, longitude, label)
}

private val countryInfoTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_country_info",
        description = "Get facts about a country — capital, region, population, area, flag, currencies, languages, timezones and coordinates. Uses REST Countries; no API key needed.",
        parameters = mapOf(
            "name" to ParameterSchema("string", "Country name or ISO code, e.g. 'Bangladesh' or 'BD'.", true),
        ),
    ),
    run = { args -> fetchJson("restcountries.com", countryUrl(args.required("name"))) },
)

private val exchangeRatesTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_exchange_rates",
        description = "Get currency exchange rates from the European Central Bank via Frankfurter. No API key needed. Use for conversion and rate questions.",
        parameters = mapOf(
            "base" to ParameterSchema("string", "Base currency code, e.g. USD (default).", false),
            "symbols" to ParameterSchema("string", "Optional comma-separated target codes, e.g. 'EUR,GBP,BDT'. All supported currencies when omitted.", false),
        ),
    ),
    run = { args ->
        fetchJson(
            "api.frankfurter.app",
            exchangeUrl(args.optional("base", "USD").uppercase(), args.optional("symbols").uppercase()),
        )
    },
)

private val publicHolidaysTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_public_holidays",
        description = "List public holidays for a country and year. Uses Nager.Date; no API key needed.",
        parameters = mapOf(
            "country_code" to ParameterSchema("string", "ISO 3166-1 alpha-2 country code, e.g. BD, US, GB.", true),
            "year" to ParameterSchema("number", "Four-digit year. Defaults to the current year.", false),
        ),
    ),
    run = { args ->
        val year = fourDigitYearArg(args)
            ?: Clock.System.now().toLocalDateTime(TimeZone.UTC).year.toString()
        fetchJson("date.nager.at", holidaysUrl(args.required("country_code").uppercase(), year))
    },
)

private val dictionaryTool = PublicApiTool(
    schema = ToolSchema(
        name = "define_word",
        description = "Look up English word definitions, phonetics, meanings, synonyms and examples. Uses the Free Dictionary API; no API key needed.",
        parameters = mapOf(
            "word" to ParameterSchema("string", "The English word to define.", true),
        ),
    ),
    run = { args -> fetchJson("api.dictionaryapi.dev", dictionaryUrl(args.required("word"))) },
)

private val bookSearchTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_books",
        description = "Search for books by title or author. Returns titles, authors, first publication year and subjects. Uses Open Library; no API key needed.",
        parameters = mapOf(
            "query" to ParameterSchema("string", "Title, author, or subject to search for.", true),
            "limit" to ParameterSchema("number", "Maximum number of results, 1-10 (default 5).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 10) ?: 5
        fetchJson("openlibrary.org", booksUrl(args.required("query"), limit))
    },
)

private val catFactTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_cat_fact",
        description = "Get a random cat fact. Uses Cat Fact Ninja; no API key needed.",
        parameters = emptyMap(),
    ),
    run = { fetchJson("catfact.ninja", "https://catfact.ninja/fact") },
)

private val randomJokeTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_random_joke",
        description = "Get a random joke. Uses the public Chuck Norris API; no API key needed.",
        parameters = emptyMap(),
    ),
    run = { fetchJson("api.chucknorris.io", "https://api.chucknorris.io/jokes/random") },
)

private val coinPriceTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_coin_price",
        description = "Get current cryptocurrency prices. Uses CoinGecko's public demo endpoint; no API key needed (rate limited).",
        parameters = mapOf(
            "ids" to ParameterSchema("string", "Comma-separated CoinGecko ids, e.g. 'bitcoin,ethereum'.", true),
            "currencies" to ParameterSchema("string", "Comma-separated currency codes, e.g. 'usd,eur' (default usd).", false),
        ),
    ),
    run = { args ->
        fetchJson(
            "api.coingecko.com",
            coinPriceUrl(args.required("ids").lowercase(), args.optional("currencies", "usd").lowercase()),
        )
    },
)

private val agePredictionTool = PublicApiTool(
    schema = ToolSchema(
        name = "predict_age",
        description = "Estimate the age of someone from a first name. Uses Agify; no API key needed. This is a statistical estimate, not a fact about a person.",
        parameters = mapOf(
            "name" to ParameterSchema("string", "A first name, e.g. 'Rahim'.", true),
        ),
    ),
    run = { args -> fetchJson("api.agify.io", ageUrl(args.required("name"))) },
)

private val banglapediaTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_banglapedia_article",
        description = "Look up an encyclopedia article about Bangladesh from Banglapedia, the National Encyclopedia of Bangladesh. Returns a bounded plain-text extract via its public MediaWiki API; no API key needed. Use for history, culture, geography, people and places of Bangladesh. Set language to bn for the Bengali edition (bn.banglapedia.org) when the user asks in Bengali.",
        parameters = mapOf(
            "title" to ParameterSchema("string", "Banglapedia article title, e.g. 'Dhaka', 'Bengal', 'Language Movement' (en) or a Bengali title (bn).", true),
            "language" to ParameterSchema("string", "'en' (default, English edition en.banglapedia.org) or 'bn' (Bengali edition bn.banglapedia.org).", false),
            "chars" to ParameterSchema("number", "Maximum extract characters, 300-2000 (default 1200).", false),
        ),
    ),
    run = { args ->
        val chars = args.optional("chars").toIntOrNull()?.coerceIn(300, 2_000) ?: 1_200
        val bengali = args.optional("language").lowercase() in setOf("bn", "bengali", "bangla")
        val host = if (bengali) "bn.banglapedia.org" else "en.banglapedia.org"
        fetchJson(host, banglapediaUrl(args.required("title"), chars, bengali))
    },
)

private val usTreasuryDebtTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_us_treasury_debt",
        description = "Get the latest U.S. Treasury public debt outstanding, debt held by the public and intragovernmental holdings. Uses FiscalData (US Treasury); no API key needed.",
        parameters = mapOf(
            "days" to ParameterSchema("number", "How many recent days to return, 1-20 (default 5).", false),
        ),
    ),
    run = { args ->
        val days = args.optional("days").toIntOrNull()?.coerceIn(1, 20) ?: 5
        fetchJson("api.fiscaldata.treasury.gov", usTreasuryDebtUrl(days))
    },
)

private val indiaMutualFundTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_india_mutual_fund",
        description = "Search Indian mutual fund schemes by name, or get the latest NAV for one scheme code. Uses MFAPI; no API key needed.",
        parameters = mapOf(
            "query" to ParameterSchema("string", "Scheme name search text, e.g. 'HDFC Liquid'. Use when no scheme_code is given.", false),
            "scheme_code" to ParameterSchema("number", "Numeric MFAPI scheme code (from a search result) for the latest NAV.", false),
        ),
    ),
    run = { args ->
        val code = args.optional("scheme_code").filter { it.isDigit() }
        if (code.isNotEmpty()) {
            fetchJson("api.mfapi.in", indiaMutualFundLatestUrl(code))
        } else {
            fetchJson("api.mfapi.in", indiaMutualFundSearchUrl(args.required("query")))
        }
    },
)

private val cardBinTool = PublicApiTool(
    schema = ToolSchema(
        name = "lookup_card_bin",
        description = "Look up a payment card BIN/IIN (first 6-8 digits): scheme, type, brand, issuing bank and country. Uses Binlist; no API key needed. Never ask for or send a full card number.",
        parameters = mapOf(
            "bin" to ParameterSchema("string", "First 6-8 digits of the card only, e.g. '457173'.", true),
        ),
    ),
    run = { args ->
        val bin = args.required("bin").filter { it.isDigit() }
        require(bin.length in 6..8) { "bin must be 6-8 digits" }
        fetchJson("lookup.binlist.net", binLookupUrl(bin))
    },
)

private val metalPriceTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_metal_price",
        description = "Get delayed spot prices for gold, silver and other metals. Uses goldprice.dev keyless tier (15-minute delayed, rate-limited); no API key needed.",
        parameters = mapOf(
            "symbol" to ParameterSchema("string", "Metal-quote symbol, e.g. 'XAU-USD-SPOT' (gold USD), 'XAG-USD-SPOT' (silver USD), 'XAU-EUR-SPOT'. Default XAU-USD-SPOT.", false),
        ),
    ),
    run = { args ->
        val symbol = args.optional("symbol", "XAU-USD-SPOT").uppercase()
        require(symbol.matches(Regex("^[A-Z0-9-]{3,24}$"))) { "invalid metal symbol: $symbol" }
        fetchJson("api.goldprice.dev", metalPriceUrl(symbol))
    },
)

private val billionaireRankingsTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_billionaire_rankings",
        description = "Get live net-worth rankings of the richest people (free tier: top 25, Forbes real-time figures). Uses Billionaire Tracker; no API key needed. Attribution: Billionaire figures: Forbes Real-Time Billionaires, compiled by Billionaire Tracker.",
        parameters = mapOf(
            "limit" to ParameterSchema("number", "How many people to return, 1-10 (default 5).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 10) ?: 5
        fetchJson("billionairetracker.us", billionaireRankingsUrl(limit))
    },
)

private val federalRegisterTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_federal_register",
        description = "Search the U.S. Federal Register (rules, notices, proposed rules, presidential documents). Uses federalregister.gov; no API key needed.",
        parameters = mapOf(
            "term" to ParameterSchema("string", "Search term, e.g. 'climate', 'minimum wage'.", true),
            "limit" to ParameterSchema("number", "Number of documents, 1-5 (default 3).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 5) ?: 3
        fetchJson("www.federalregister.gov", federalRegisterUrl(args.required("term"), limit))
    },
)

private val usAgencySpendingTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_us_agency_spending",
        description = "Get a U.S. federal agency overview (mission, website, budget authority context) from USAspending.gov. Uses the by-code agency endpoint; no API key needed.",
        parameters = mapOf(
            "code" to ParameterSchema("string", "Three-digit toptier agency code, e.g. '020' (Treasury), '012' (Agriculture), '097' (Defense). Default 020.", false),
        ),
    ),
    run = { args ->
        val raw = args.optional("code", "020").filter { it.isDigit() }
        require(raw.length in 1..3) { "agency code must be 1-3 digits" }
        fetchJson("api.usaspending.gov", usaSpendingAgencyUrl(raw.padStart(3, '0')))
    },
)

private val brazilPostalCodeTool = PublicApiTool(
    schema = ToolSchema(
        name = "lookup_brazil_postal_code",
        description = "Look up a Brazilian CEP postal code: street, neighbourhood, city and state. Uses BrasilAPI; no API key needed.",
        parameters = mapOf(
            "cep" to ParameterSchema("string", "Brazilian CEP, 8 digits, e.g. '01001000' or '01001-000'.", true),
        ),
    ),
    run = { args ->
        val cep = args.required("cep").filter { it.isDigit() }
        require(cep.length == 8) { "cep must be 8 digits" }
        fetchJson("brasilapi.com.br", brazilCepUrl(cep))
    },
)

private val usLaborStatsTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_us_labor_stats",
        description = "Get a U.S. Bureau of Labor Statistics time series (e.g. unemployment rate, CPI). Uses the public v1 API; no key needed for occasional single-series lookups.",
        parameters = mapOf(
            "series_id" to ParameterSchema("string", "BLS series id, e.g. 'LNS14000000' (unemployment rate) or 'CPIAUCNS' (CPI). Default LNS14000000.", false),
        ),
    ),
    run = { args ->
        val seriesId = args.optional("series_id", "LNS14000000").uppercase()
        require(seriesId.matches(Regex("^[A-Z0-9]{3,20}$"))) { "invalid BLS series id: $seriesId" }
        fetchJson("api.bls.gov", blsSeriesUrl(seriesId))
    },
)

private val fbiWantedTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_fbi_wanted",
        description = "List FBI wanted persons (title, subjects, reward and warning text). Uses api.fbi.gov; no API key needed. Treat warning text as informational only.",
        parameters = mapOf(
            "limit" to ParameterSchema("number", "How many persons to return, 1-5 (default 2).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 5) ?: 2
        fetchJson("api.fbi.gov", fbiWantedUrl(limit))
    },
)

private val jsLibraryTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_js_libraries",
        description = "Look up a JavaScript library on CDNJS: latest version, CDN file URL, description and license. No API key needed. Use for library version/CDN questions.",
        parameters = mapOf(
            "name" to ParameterSchema("string", "CDNJS library slug, e.g. 'jquery', 'react', 'lodash'.", true),
        ),
    ),
    run = { args ->
        val name = args.required("name").lowercase()
        require(name.matches(Regex("^[a-z0-9][a-z0-9._-]{0,60}$"))) { "invalid library name: $name" }
        fetchJson("api.cdnjs.com", cdnjsLibraryUrl(name))
    },
)

private val testPostTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_test_post",
        description = "Fetch a FAKE placeholder post from JSONPlaceholder (posts 1-100). This is sample test data for API testing only — never present it as real-world facts or news.",
        parameters = mapOf(
            "id" to ParameterSchema("number", "Post id, 1-100.", true),
        ),
    ),
    run = { args ->
        val id = args.optional("id").removeSuffix(".0").toIntOrNull()
        require(id != null && id in 1..100) { "id must be an integer in 1..100" }
        withDataMarkers(
            fetchJson("jsonplaceholder.typicode.com", testPostUrl(id)),
            mapOf("fake_data" to true, "data_notice" to FAKE_DATA_NOTICE),
        )
    },
)

private val openAlexWorksTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_openalex_works",
        description = "Search scholarly works (title, DOI, year, citation count) in OpenAlex. No API key needed, but keyless requests share a small daily budget per IP, so keep queries purposeful. Results are field-limited to stay compact.",
        parameters = mapOf(
            "query" to ParameterSchema("string", "Title/abstract search text, e.g. 'artificial intelligence'.", true),
            "limit" to ParameterSchema("number", "Number of works, 1-5 (default 3).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 5) ?: 3
        fetchJson("api.openalex.org", openAlexWorksUrl(args.required("query"), limit))
    },
)

private val crossrefWorksTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_crossref_works",
        description = "Search scholarly works and DOIs in Crossref. No API key needed.",
        parameters = mapOf(
            "query" to ParameterSchema("string", "Title/author search text, e.g. 'artificial intelligence'.", true),
            "limit" to ParameterSchema("number", "Number of works, 1-5 (default 3).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 5) ?: 3
        fetchJson("api.crossref.org", crossrefWorksUrl(args.required("query"), limit))
    },
)

private val archiveItemsTool = PublicApiTool(
    schema = ToolSchema(
        name = "search_archive_items",
        description = "Search Internet Archive items (identifier and title) by keyword. No API key needed.",
        parameters = mapOf(
            "query" to ParameterSchema("string", "Search text, e.g. 'mediation' or 'dhaka'.", true),
            "limit" to ParameterSchema("number", "Number of items, 1-10 (default 5).", false),
        ),
    ),
    run = { args ->
        val limit = args.optional("limit").toIntOrNull()?.coerceIn(1, 10) ?: 5
        fetchJson("archive.org", archiveItemsUrl(args.required("query"), limit))
    },
)

private val openFdaDrugLabelTool = PublicApiTool(
    schema = ToolSchema(
        name = "get_openfda_drug_label",
        description = "Search US FDA drug label data (indications, dosage, warnings) in openFDA. No API key needed, one label per call because payloads are large. Disclaimer from openFDA: do not rely on openFDA to make decisions regarding medical care; results are unvalidated.",
        parameters = mapOf(
            "search" to ParameterSchema("string", "Drug or condition search text, e.g. 'aspirin'. Matches label fields including brand and generic names.", true),
        ),
    ),
    run = { args ->
        withDataMarkers(
            fetchJson("api.fda.gov", openFdaDrugLabelUrl(args.required("search")), OPENFDA_MAX_RESPONSE_BYTES),
            mapOf("medical_disclaimer" to OPENFDA_DISCLAIMER, "unvalidated" to true),
        )
    },
)
