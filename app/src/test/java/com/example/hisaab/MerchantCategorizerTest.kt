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
        assertEquals("Shopping", category("IMTIAZ SUPER MARKET KHI"))
    }

    @Test
    fun genericKeywordsAreAnnouncedAsGuesses() {
        val result = runBlocking { categorizer().categorize("Green Pharmacy") }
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

    @Test
    fun commonPakistaniPlacesAreKnownByDefault() {
        // Supermarkets and grocery stores are Shopping; restaurants and delivery apps are Food.
        assertEquals("Shopping", category("Imtiaz"))
        assertEquals("Shopping", category("Al-Fatah Mall Road"))
        assertEquals("Shopping", category("CARREFOUR HYPERSTAR"))
        assertEquals("Food", category("Cheezious DHA"))
        assertEquals("Food", category("KFC Gulshan"))
        assertEquals("Food", category("foodpanda"))
        assertEquals("Transport", category("PSO Fuel Station"))
        assertEquals("Transport", category("Bykea"))
        assertEquals("Bills", category("LESCO bill payment"))
        assertEquals("Bills", category("PTCL"))
        assertEquals("Healthcare", category("Chughtai Lab"))
        assertEquals("Healthcare", category("Shaukat Khanum"))
        assertEquals("Subscriptions", category("Netflix.com"))
        assertEquals("Entertainment", category("Cinepax Packages"))
        assertEquals("Shopping", category("groceries"))
        assertEquals("Food", category("lunch"))
    }

    @Test
    fun everyWayOfSayingAPlaceGivesTheSameCategory() {
        for (name in listOf("Dunkin", "Dunkin Donuts", "dunkin donuts", "DUNKIN' DONUTS")) assertEquals(name, "Food", category(name))
        for (name in listOf("Xander's", "Xanders", "xanders")) assertEquals(name, "Food", category(name))
        for (name in listOf("Imtiaz", "imtiaz supermarket", "Imtiaz Super Market")) assertEquals(name, "Shopping", category(name))
        // The longest name wins: Amazon Prime is a subscription, Amazon is shopping.
        assertEquals("Subscriptions", category("Amazon Prime"))
        assertEquals("Shopping", category("Amazon"))
    }

    @Test
    fun aRuleOnOneSpellingCoversTheOtherSpellingsOfThePlace() {
        assertEquals("Food", category("Imtiaz", mapOf("imtiaz super market" to "Food")))
    }

    @Test
    fun builtInListShowsOfficialNamesAndNothingUnderOther() {
        val list = com.example.hisaab.data.categorize.MerchantDictionary.builtIn().toMap()
        org.junit.Assert.assertTrue("Dunkin' Donuts" in list.getValue("Food"))
        org.junit.Assert.assertTrue("Xander's" in list.getValue("Food"))
        org.junit.Assert.assertTrue("Imtiaz Super Market" in list.getValue("Shopping"))
        org.junit.Assert.assertTrue("Other" !in list.keys)
    }
<<<<<<< HEAD
=======

    @Test
    fun popularKarachiPlacesAndEverydayWordsAreCategorised() {
        assertEquals("Entertainment", category("Sindbad"))
        assertEquals("Entertainment", category("SINDBAD WONDERLAND KHI"))
        assertEquals("Entertainment", category("Aladin Park"))
        assertEquals("Shopping", category("Agha's Supermarket"))
        assertEquals("Healthcare", category("Saifee Hospital"))
        assertEquals("Healthcare", category("Servaid Pharmacy"))
        assertEquals("Bills", category("Electricity Bill"))
        assertEquals("Transport", category("Petrol"))
        assertEquals("Transport", category("rickshaw"))
        assertEquals("Shopping", category("vegetables"))
        assertEquals("Food", category("shawarma"))
        assertEquals("Other", category("haircut"))
    }
>>>>>>> 7fee3ef54bee5ab47938de456fd3c8444d9b8daa
}
