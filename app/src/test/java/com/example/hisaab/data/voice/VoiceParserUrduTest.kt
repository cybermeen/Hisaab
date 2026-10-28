package com.example.hisaab.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** NFR7: mixed Urdu-English speech, as the phone's speech service writes it in Roman script. */
class VoiceParserUrduTest {
    private fun one(text: String) = VoiceParser.parse(text, todayDayOfWeek = 5).single()

    @Test
    fun romanUrduNumbersAreUnderstood() {
        assertEquals(250_000L, one("do hazar paanch sau Imtiaz").amountMinor)
        assertEquals(50_000L, one("paanch sau chai").amountMinor)
        assertEquals(5_000L, one("pachas rupay chai").amountMinor)
        assertEquals(150_000L, one("ek hazar paanch sau Careem").amountMinor)
        assertEquals(20_000L, one("do sau Bykea").amountMinor)
    }

    @Test
    fun urduWordsThatAreAlsoEnglishOnlyCountBeforeSauOrHazar() {
        // "do" alone is the English verb, so the amount is the 300 that follows.
        val d = one("do 300 Careem")
        assertEquals(30_000L, d.amountMinor)
    }

    @Test
    fun kalAndParsonDateTheExpense() {
        assertEquals(1, one("500 chai kal").daysAgo)
        assertEquals(2, one("500 chai parson").daysAgo)
        assertEquals(0, one("500 chai aaj").daysAgo)
    }

    @Test
    fun urduJoiningWordsAreNotPartOfThePlace() {
        val d = one("Imtiaz pe 500 kharch kiye")
        assertEquals(50_000L, d.amountMinor)
        assertEquals("Imtiaz Super Market", d.merchant)
        assertNull(d.category)
    }

    @Test
    fun phirStartsTheNextExpense() {
        assertEquals(listOf(50_000L, 30_000L), VoiceParser.parse("500 Imtiaz phir 300 Careem").map { it.amountMinor })
    }
}
