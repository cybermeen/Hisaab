package com.example.hisaab.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The sentences the speech service actually produced while people tried to say "450 for lunch and 200 for a rickshaw". */
class SpokenMistakesTest {
    private fun read(text: String) = VoiceParser.parse(text, todayDayOfWeek = 5)
    private fun amounts(text: String) = read(text).map { it.amountMinor / 100 }

    @Test
    fun anAmountWrittenAsATimeIsMoney() {
        val drafts = read("at 4:50 for lunch and 24 rickshaw payment")
        assertEquals(listOf(450L, 24L), drafts.map { it.amountMinor / 100 })
        assertEquals(listOf("Lunch", "Rickshaw"), drafts.map { it.note })
        assertEquals(listOf<Int?>(null, null), drafts.map { it.minutesOfDay })
        assertEquals(listOf(450L, 200L), amounts("4:50 for lunch 200 for a bike a rickshaw"))
    }

    @Test
    fun aCorrectionKeepsOnlyTheSecondNumber() {
        val drafts = read("A 450 lunch at 2:50 sorry 200 Rexham cash")
        assertEquals(listOf(450L, 200L), drafts.map { it.amountMinor / 100 })
        assertEquals(listOf("Lunch", "Rickshaw"), drafts.map { it.note })
        assertEquals(listOf(200L), amounts("250 sorry 200 petrol"))
    }

    @Test
    fun misheardRickshawsArePutRight() {
        assertEquals(listOf("Lunch", "Rickshaw"), read("450 cash lunch 200 cash Diksha").map { it.note })
        assertEquals(listOf("Lunch", "Rickshaw"), read("450 lunch 200 Rickshire").map { it.note })
        assertEquals("Rickshaw", read("200 rikshaw").single().note)
        assertEquals("Lunch", read("450 launch").single().note)
    }

    @Test
    fun realTimesAreStillTimes() {
        assertEquals(20 * 60 + 30, read("300 dinner at 8:30 pm").single().minutesOfDay)
        assertEquals(20 * 60 + 30, read("300 dinner at 8:30 p.m.").single().minutesOfDay)
        assertEquals(20 * 60 + 15, read("300 dinner 20:15").single().minutesOfDay)
        val d = read("dinner at 8:30 for 500").single()
        assertEquals(50_000L, d.amountMinor)
        assertEquals(20 * 60 + 30, d.minutesOfDay)
        assertNull(read("450 lunch").single().minutesOfDay)
    }

    @Test
    fun shortSpokenHundreds() {
        assertEquals(listOf(450L), amounts("four fifty lunch"))
        assertEquals(listOf(455L), amounts("four fifty five lunch"))
        assertEquals(listOf(45L), amounts("forty five chai"))
    }
}
