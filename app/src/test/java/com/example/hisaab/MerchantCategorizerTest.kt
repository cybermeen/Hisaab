package com.example.hisaab

import com.example.hisaab.data.categorize.CategorySource
import com.example.hisaab.data.categorize.RuleBasedCategorizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MerchantCategorizerTest {
    private fun categorizer(rules: Map<String, String> = emptyMap()) =
        RuleBasedCategorizer { key -> rules[key] }

    private fun category(merchant: String, rules: Map<String, String> = emptyMap()) =
        runBlocking { categorizer(rules).categorize(merchant)?.category }

    @Test
    fun knownMerchantsFromTheProjectExamples() {
        assertEquals("Transport", category("inDrive"))
        assertEquals("Food", category("Xander's"))
        assertEquals("Bills", category("K-Electric"))
        assertEquals("Shopping", category("KHAADI OUTLET"))
        assertEquals("Bills", category("Jazz"))
        assertEquals("Subscriptions", category("Netflix"))
        assertEquals("Subscriptions", category("CLAUDE.AI SUBSCRIPTION"))
        assertEquals("Entertainment", category("Cinepax"))
    }

    @Test
    fun messyBankSmsMerchantNamesStillMatch() {
        assertEquals("Transport", category("INDRIVE*RIDE 4471"))
        assertEquals("Transport", category("CAREEM*RIDE"))
        assertEquals("Food", category("IMTIAZ SUPER MARKET KHI"))
    }

    @Test
    fun genericKeywordsAreAnnouncedAsGuesses() {
        val result = runBlocking { categorizer().categorize("Clinix Pharmacy") }
        assertEquals("Healthcare", result?.category)
        assertEquals(CategorySource.KEYWORD, result?.source)
    }

    @Test
    fun userRuleBeatsTheBuiltInList() {
        val result = runBlocking { categorizer(mapOf("xanders" to "Shopping")).categorize("Xander's") }
        assertEquals("Shopping", result?.category)
        assertEquals(CategorySource.USER_RULE, result?.source)
    }

    @Test
    fun unknownMerchantIsLeftForTheUser() {
        assertNull(category("Zxq Traders"))
        assertNull(category(""))
    }

    @Test
    fun shortBrandNamesDoNotMatchInsideOtherWords() {
        assertNull(category("Suberb Traders"))
    }
}
