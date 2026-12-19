package com.dorai.ai.tools.publicapi

import com.dorai.ai.data.AppSettings
import com.dorai.ai.tools.CommonTools
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PublicApiToolsTest {

    @Test
    fun `query builder skips blank values and preserves order`() {
        assertEquals(
            "a=1&b=2",
            buildQuery("a" to "1", "skip" to "", "b" to "2", "alsoSkip" to null),
        )
    }

    @Test
    fun `encoding is RFC 3986 safe for query and path values`() {
        assertEquals("Dhaka+city", encodeQueryValue("Dhaka city"))
        assertEquals("a%2Cb", encodeQueryValue("a,b"))
        assertEquals("+%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE", encodeQueryValue(" বাংলা"))
        assertEquals("St.%20John%27s", encodePathValue("St. John's"))
    }

    @Test
    fun `encoding escapes separators and controls so values cannot inject parameters`() {
        assertEquals("%26%3D%23%0D%0A%25%2F%3F", encodeQueryValue("&=#\r\n%/?"))
        assertEquals("%26%3D%23%0D%0A", encodePathValue("&=#\r\n"))

        val injected = openAlexWorksUrl("x&per-page=99\r\n&select=id", 3)
        assertFalse("per-page=99" in injected)
        assertFalse("\r" in injected || "\n" in injected)
        assertTrue("per-page=3" in injected)
        assertTrue("select=id" in injected)
    }

    @Test
    fun `public API URL validation rejects downgrade credentials and non-default ports`() {
        validatePublicApiUrl(Url("https://api.cdnjs.com/libraries/jquery"), "api.cdnjs.com")
        assertFailsWith<IllegalArgumentException> {
            validatePublicApiUrl(Url("http://api.cdnjs.com/libraries/jquery"), "api.cdnjs.com")
        }
        assertFailsWith<IllegalArgumentException> {
            validatePublicApiUrl(Url("https://user:pass@api.cdnjs.com/libraries/jquery"), "api.cdnjs.com")
        }
        assertFailsWith<IllegalArgumentException> {
            validatePublicApiUrl(Url("https://api.cdnjs.com:8443/libraries/jquery"), "api.cdnjs.com")
        }
        assertFailsWith<IllegalArgumentException> {
            validatePublicApiUrl(Url("https://127.0.0.1/libraries/jquery"), "api.cdnjs.com")
        }
    }

    @Test
    fun `fetchJson follows a same-host redirect and returns the final payload`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            if (calls == 1) {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/libraries/jquery?fields=name"))
            } else {
                respond("""{"name":"jquery","version":"4.1.0"}""", HttpStatusCode.OK)
            }
        }

        val result = fetchJson(
            "api.cdnjs.com",
            "https://api.cdnjs.com/libraries/jquery",
            httpClient = mockClient(engine),
        )

        assertEquals(2, calls)
        assertEquals(true, result["success"])
        assertEquals("api.cdnjs.com", result["source"])
        assertEquals(mapOf("name" to "jquery", "version" to "4.1.0"), result["data"])
    }

    @Test
    fun `fetchJson rejects cross-host and downgrade redirects`() = runTest {
        val crossHost = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example.com/steal"))
        }
        assertFailsWith<IllegalArgumentException> {
            fetchJson("api.cdnjs.com", "https://api.cdnjs.com/libraries/jquery", httpClient = mockClient(crossHost))
        }

        val downgrade = MockEngine {
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://api.cdnjs.com/libraries/jquery"))
        }
        assertFailsWith<IllegalArgumentException> {
            fetchJson("api.cdnjs.com", "https://api.cdnjs.com/libraries/jquery", httpClient = mockClient(downgrade))
        }
    }

    @Test
    fun `fetchJson stops after the redirect hop budget`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/loop"))
        }

        val result = fetchJson(
            "api.cdnjs.com",
            "https://api.cdnjs.com/libraries/jquery",
            httpClient = mockClient(engine),
        )

        assertEquals(1 + MAX_REDIRECTS, calls)
        assertEquals(false, result["success"])
        assertEquals("too many redirects", result["error"])
    }

    private fun toolNamed(name: String) = PublicApiTools.all.first { it.schema.name == name }

    // Mirrors the production client's config: fetchJson follows redirects manually.
    private fun mockClient(engine: MockEngine): HttpClient = HttpClient(engine) { followRedirects = false }

    @Test
    fun `js library tool rejects traversal and separator slugs before any network call`() = runTest {
        for (bad in listOf("../etc/passwd", "a/b", "a b", "-jquery", "jquery&x=1", "jquer\r\nx", "jquery#x")) {
            val result = toolNamed("search_js_libraries").execute(mapOf("name" to bad)) as Map<*, *>
            assertEquals(false, result["success"], "slug should be rejected: $bad")
            assertTrue(result["error"].toString().contains("invalid library name"))
        }
    }

    @Test
    fun `test post tool rejects out-of-range ids before any network call`() = runTest {
        for (bad in listOf<Any>(0, 101, -1, "abc", "1.5")) {
            val result = toolNamed("get_test_post").execute(mapOf("id" to bad)) as Map<*, *>
            assertEquals(false, result["success"], "id should be rejected: $bad")
            assertTrue(result["error"].toString().contains("id must be an integer in 1..100"))
        }
    }

    @Test
    fun `overlong query arguments are rejected before any network call`() = runTest {
        val result = toolNamed("search_openalex_works")
            .execute(mapOf("query" to "a".repeat(MAX_QUERY_CHARS + 1))) as Map<*, *>
        assertEquals(false, result["success"])
        assertTrue(result["error"].toString().contains("too long"))
    }

    @Test
    fun `data markers precede successful payloads and skip failures`() {
        val ok = withDataMarkers(
            mapOf("success" to true, "source" to "api.fda.gov", "data" to mapOf("x" to 1)),
            mapOf("medical_disclaimer" to OPENFDA_DISCLAIMER, "unvalidated" to true),
        )
        assertEquals(listOf("medical_disclaimer", "unvalidated", "success", "source", "data"), ok.keys.toList())

        val failed = withDataMarkers(
            mapOf("success" to false, "error" to "boom"),
            mapOf("fake_data" to true),
        )
        assertFalse("fake_data" in failed)
    }

    @Test
    fun `URL builders keep fixed hosts and encode user input`() {
        val geo = geocodeUrl("Dhaka city")
        assertTrue(geo.startsWith("https://geocoding-api.open-meteo.com/v1/search?"))
        assertTrue("name=Dhaka+city" in geo)

        val forecast = forecastUrl("23.8", "90.4", "celsius")
        assertTrue(forecast.startsWith("https://api.open-meteo.com/v1/forecast?"))
        assertTrue("latitude=23.8" in forecast)
        assertTrue("temperature_unit=celsius" in forecast)

        val country = countryUrl("Sri Lanka")
        assertTrue(country.startsWith("https://restcountries.com/v3.1/name/Sri%20Lanka?"))

        val rates = exchangeUrl("usd", "")
        assertEquals("https://api.frankfurter.app/latest?from=usd", rates)

        val holidays = holidaysUrl("bd", "2026")
        assertEquals("https://date.nager.at/api/v3/PublicHolidays/2026/bd", holidays)

        val dictionary = dictionaryUrl("hello world")
        assertEquals("https://api.dictionaryapi.dev/api/v2/entries/en/hello%20world", dictionary)

        val books = booksUrl("android", 5)
        assertTrue(books.startsWith("https://openlibrary.org/search.json?q=android&limit=5&"))

        val coins = coinPriceUrl("bitcoin,ethereum", "usd,eur")
        assertEquals(
            "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin%2Cethereum&vs_currencies=usd%2Ceur",
            coins,
        )

        assertTrue(ageUrl("Rahim").startsWith("https://api.agify.io/?name=Rahim"))

        val encyclopedia = banglapediaUrl("Language Movement", 900)
        assertTrue(encyclopedia.startsWith("https://en.banglapedia.org/api.php?"))
        assertTrue("action=query" in encyclopedia)
        assertTrue("exchars=900" in encyclopedia)
        assertTrue("titles=Language+Movement" in encyclopedia)

        val banglaEdition = banglapediaUrl("test", 900, bengali = true)
        assertTrue(banglaEdition.startsWith("https://bn.banglapedia.org/api.php?"))

        assertTrue(usTreasuryDebtUrl(5).startsWith("https://api.fiscaldata.treasury.gov/services/api/fiscal_service/v2/accounting/od/debt_to_penny?"))
        assertTrue("sort=-record_date" in usTreasuryDebtUrl(5))
        assertTrue("page%5Bsize%5D=5" in usTreasuryDebtUrl(5))

        assertEquals("https://api.mfapi.in/mf/search?q=HDFC+Liquid", indiaMutualFundSearchUrl("HDFC Liquid"))
        assertEquals("https://api.mfapi.in/mf/100871/latest", indiaMutualFundLatestUrl("100871"))
        assertEquals("https://lookup.binlist.net/457173", binLookupUrl("457173"))
        assertEquals("https://api.goldprice.dev/v1/prices?symbol=XAU-USD-SPOT", metalPriceUrl("XAU-USD-SPOT"))
        assertEquals("https://billionairetracker.us/api/v1/rankings?limit=5", billionaireRankingsUrl(5))

        val register = federalRegisterUrl("climate change", 3)
        assertTrue(register.startsWith("https://www.federalregister.gov/api/v1/documents.json?"))
        assertTrue("conditions%5Bterm%5D=climate+change" in register)

        assertEquals("https://api.usaspending.gov/api/v2/agency/020/", usaSpendingAgencyUrl("020"))
        assertEquals("https://brasilapi.com.br/api/cep/v1/01001000", brazilCepUrl("01001000"))
        assertEquals("https://api.bls.gov/publicAPI/v1/timeseries/data/LNS14000000", blsSeriesUrl("LNS14000000"))
        assertTrue(fbiWantedUrl(2).startsWith("https://api.fbi.gov/wanted/v1/list?"))
        assertTrue("pageSize=2" in fbiWantedUrl(2))

        assertEquals(
            "https://api.cdnjs.com/libraries/jquery?fields=name,version,latest,description,homepage,license",
            cdnjsLibraryUrl("jquery"),
        )
        assertEquals("https://jsonplaceholder.typicode.com/posts/42", testPostUrl(42))

        val openAlex = openAlexWorksUrl("artificial intelligence", 3)
        assertTrue(openAlex.startsWith("https://api.openalex.org/works?"))
        assertTrue("search=artificial+intelligence" in openAlex)
        assertTrue("select=id,title,doi,publication_year,cited_by_count,type" in openAlex)

        val crossref = crossrefWorksUrl("deep learning", 5)
        assertTrue(crossref.startsWith("https://api.crossref.org/works?"))
        assertTrue("rows=5" in crossref)

        val archive = archiveItemsUrl("dhaka", 5)
        assertTrue(archive.startsWith("https://archive.org/advancedsearch.php?"))
        assertTrue("fl%5B%5D=identifier&fl%5B%5D=title" in archive)

        assertEquals("https://api.fda.gov/drug/label.json?search=aspirin&limit=1", openFdaDrugLabelUrl("aspirin"))

        // openFDA label payloads exceed the shared 128 KB cap; the tool uses its own larger cap.
        assertEquals(512L * 1024, OPENFDA_MAX_RESPONSE_BYTES)
        assertTrue(OPENFDA_MAX_RESPONSE_BYTES > MAX_RESPONSE_BYTES)
    }

    @Test
    fun `Bangladesh city presets resolve offline with aliases`() {
        assertEquals(Pair("23.8103", "90.4125"), bdCityPreset("Dhaka"))
        assertEquals(Pair("22.3569", "91.7832"), bdCityPreset("Chittagong"))
        assertEquals(Pair("22.3569", "91.7832"), bdCityPreset("ctg"))
        assertEquals(Pair("22.7010", "90.3535"), bdCityPreset("Barishal city"))
        assertEquals(null, bdCityPreset("London"))
        assertTrue(BD_CITY_PRESETS.size >= 10)
    }

    @Test
    fun `JSON tree is flattened into plain tool-result types`() {
        val element = Json.parseToJsonElement(
            """{"count":2,"ok":true,"name":"Dhaka","items":[1,"two",null],"nested":{"x":1.5}}""",
        )
        val plain = element.toPlain() as Map<String, Any?>

        assertEquals(2, plain["count"])
        assertEquals(true, plain["ok"])
        assertEquals("Dhaka", plain["name"])
        assertEquals(listOf(1, "two", null), plain["items"])
        assertEquals(mapOf("x" to 1.5), plain["nested"])
    }

    @Test
    fun `tool pack has twenty seven uniquely named low risk tools behind one switch`() {
        val names = PublicApiTools.all.map { it.schema.name }
        assertEquals(27, names.size)
        assertEquals(names.toSet().size, names.size)
        assertTrue(names.all { it.isNotBlank() })

        assertFalse(PublicApiTools.groupInfo.isHighRisk)
        assertTrue(PublicApiTools.groupInfo.userToggleable)
        assertTrue(PublicApiTools.toolInfos.all { !it.userToggleable && !it.isHighRisk })
        assertEquals(names.toSet(), PublicApiTools.toolInfos.map { it.id }.toSet())
    }

    @Test
    fun `group switch controls registration of the whole pack`() {
        val settings = AppSettings(MapSettings())
        val enabled = CommonTools.getCommonTools(settings).map { it.schema.name }
        assertTrue(PublicApiTools.all.all { it.schema.name in enabled })

        settings.setToolEnabled(PublicApiTools.groupInfo.id, false)
        val disabled = CommonTools.getCommonTools(settings).map { it.schema.name }
        assertTrue(PublicApiTools.all.none { it.schema.name in disabled })
        assertNotNull(enabled.find { it == "web_search" })
    }
}
