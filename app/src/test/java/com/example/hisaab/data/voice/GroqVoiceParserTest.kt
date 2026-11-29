package com.example.hisaab.data.voice

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqVoiceParserTest {
    private fun reply(vararg expenses: String): String = JSONObject().put(
        "choices",
        JSONArray().put(JSONObject().put("message", JSONObject().put("content", """{"expenses":[${expenses.joinToString(",")}]}"""))),
    ).toString()

    @Test
    fun aTimeSaidWithAtIsNeverSavedAsMoney() = runBlocking {
        // The model wrongly answers 450 rupees for "lunch at 450": the amount is asked for and the time kept.
        val wrong = parser { reply(lunch) }.parse("lunch at 450")!!.single()
        assertEquals(0L, wrong.amountMinor)
        assertEquals(16 * 60 + 50, wrong.minutesOfDay)
        // The same digits as money and as a time.
        val answer = """{"amount":450,"paid_to":"","note":"Lunch","category":"Food","days_ago":0,"time":"04:50"}"""
        val both = parser { reply(answer) }.parse("450 rupees lunch at 4:50")!!.single()
        assertEquals(45_000L, both.amountMinor)
        assertEquals(16 * 60 + 50, both.minutesOfDay)
    }

    private val lunch = """{"amount":450,"paid_to":"","note":"Lunch","category":"Food","days_ago":0,"time":null}"""
    private val ride = """{"amount":200,"paid_to":"","note":"Rickshaw","category":"Transport","days_ago":1,"time":"14:05"}"""

    private fun parser(sent: MutableList<String> = mutableListOf(), names: List<String> = emptyList(), answer: (String) -> String?) =
        GroqVoiceParser("key", listOf("a", "b"), { names }) { body -> sent += body; answer(body) }

    @Test
    fun readsEachExpense() = runBlocking {
        val drafts = parser { reply(lunch, ride) }.parse("4:50 lunch 200 Rexham yesterday at 2:05 pm")!!
        assertEquals(listOf(45_000L, 20_000L), drafts.map { it.amountMinor })
        assertEquals(listOf("Lunch", "Rickshaw"), drafts.map { it.note })
        assertEquals(listOf("Food", "Transport"), drafts.map { it.category })
        assertEquals(1, drafts[1].daysAgo)
        assertEquals(14 * 60 + 5, drafts[1].minutesOfDay)
        assertTrue(drafts.all { it.categoryGuessed })
    }

    @Test
    fun anAmountThatWasNeverSaidIsAskedFor() = runBlocking {
        val drafts = parser { reply(lunch, ride) }.parse("450 lunch and a rickshaw")!!
        assertEquals(45_000L, drafts[0].amountMinor)
        assertEquals(0L, drafts[1].amountMinor)
    }

    @Test
    fun anAmountWrittenLikeAClockIsNotAlsoATime() = runBlocking {
        val answer = """{"amount":450,"paid_to":"","note":"Lunch","category":"Food","days_ago":0,"time":"04:50"}"""
        assertNull(parser { reply(answer) }.parse("at 4:50 for lunch")!!.single().minutesOfDay)
    }

    @Test
    fun aMisheardWordPutRightIsNotAlsoAShop() = runBlocking {
        val answer = """{"amount":200,"paid_to":"Rexham","note":"Rickshaw","category":"Transport","days_ago":0,"time":null}"""
        assertEquals("", parser { reply(answer) }.parse("200 Rexham")!!.single().merchant)
    }

    @Test
    fun numbersSaidAsWordsAreTrusted() = runBlocking {
        val drafts = parser { reply(lunch) }.parse("four hundred and fifty lunch")!!
        assertEquals(45_000L, drafts.single().amountMinor)
    }

    @Test
    fun theUsersNameIsHiddenBeforeSending() = runBlocking {
        val sent = mutableListOf<String>()
        parser(sent, listOf("Zainab Testname")) { reply(lunch) }.parse("450 lunch with Zainab Testname")
        assertFalse(sent.single().contains("Testname"))
    }

    @Test
    fun nothingIsSentWhenAPrivateNumberOrACodeWasSaid() = runBlocking {
        val sent = mutableListOf<String>()
        val p = parser(sent) { reply(lunch) }
        assertNull(p.parse("450 sent to 03001234567"))
        assertNull(p.parse("my pin is 4821 and 450 lunch"))
        assertTrue(sent.isEmpty())
    }

    @Test
    fun theNextModelIsTriedAndAFailureHandsBackToThePhone() = runBlocking {
        var calls = 0
        assertEquals(1, parser { if (++calls == 1) null else reply(lunch) }.parse("450 lunch")!!.size)
        assertNull(parser { null }.parse("450 lunch"))
        assertNull(parser { "not json" }.parse("450 lunch"))
        assertNull(parser { reply() }.parse("450 lunch"))
    }
}
