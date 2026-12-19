package com.dorai.ai.bangladesh

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BangladeshPriorityTest {

    @Test
    fun `canonical Bangladesh defaults stay stable`() {
        assertEquals("Bangladesh", BangladeshContext.COUNTRY_NAME)
        assertEquals("বাংলাদেশ", BangladeshContext.COUNTRY_NAME_BENGALI)
        assertEquals("BD", BangladeshContext.COUNTRY_CODE)
        assertEquals("Dhaka", BangladeshContext.CAPITAL)
        assertEquals("BDT", BangladeshContext.CURRENCY_CODE)
        assertEquals("bn", BangladeshContext.LANGUAGE_TAG)
        assertEquals("Asia/Dhaka", BangladeshContext.TIME_ZONE)
        assertEquals("Dhaka", BangladeshContext.toolDefaults["weatherCity"])
        assertEquals("BDT", BangladeshContext.toolDefaults["exchangeBase"])
    }

    @Test
    fun `Bengali script and Bangladeshi tokens are detected`() {
        val positive = listOf(
            "বাংলাদেশ সম্পর্কে বলো",
            "কী, নীড়, শ্রেণি, প্রয়োজনীয়",
            "What is the capital of Bangladesh?",
            "dhaka weather today",
            "BDT to USD rate",
            "news from Chattogram",
            "next public holiday in BD",
        )
        positive.forEach { assertTrue(isBangladeshRelated(it), "Expected Bangladesh context for: $it") }
    }

    @Test
    fun `unrelated text does not claim Bangladesh context`() {
        val negative = listOf(
            "How do I reverse a list in Kotlin?",
            "What is the capital of India?",
            "EUR to USD exchange rate",
            "ok",
        )
        negative.forEach { assertFalse(isBangladeshRelated(it), "Unexpected Bangladesh context for: $it") }
    }

    @Test
    fun `priority section carries the required data first and Bengali response rule`() {
        assertTrue(BANGLADESH_PRIORITY_SECTION.startsWith("## Bangladesh Priority (highest)"))
        assertTrue("country code BD" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("Asia/Dhaka" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("get_country_info(name=\"Bangladesh\")" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("get_public_holidays(country_code=\"BD\"" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("get_weather(city=<Bangladesh city>)" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("get_banglapedia_article(title=<article>, language=\"bn\")" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("natural Bengali in Bengali mode" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("Follow the app language policy" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("Never invent Bangladesh facts" in BANGLADESH_PRIORITY_SECTION)
        assertTrue("yield only to an explicit instruction" in BANGLADESH_PRIORITY_SECTION)
    }
}
