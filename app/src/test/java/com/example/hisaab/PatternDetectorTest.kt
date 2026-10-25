package com.example.hisaab

import com.example.hisaab.data.insights.PatternDetector
import com.example.hisaab.data.insights.Payment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternDetectorTest {
    private val day = 24 * 60 * 60 * 1000L
    private fun at(year: Int, month: Int, d: Int) = java.util.Calendar.getInstance().apply { clear(); set(year, month, d, 12, 0) }.timeInMillis

    @Test fun threeMonthsOfTheSamePaymentIsRecurring() {
        val history = listOf(
            Payment("Netflix", "Subscriptions", 120_000, at(2026, 7, 5)),
            Payment("NETFLIX", "Subscriptions", 120_000, at(2026, 8, 5)),
            Payment("Netflix", "Subscriptions", 119_000, at(2026, 9, 6)),
        )
        val found = PatternDetector.recurring(history, at(2026, 9, 1))
        assertEquals(1, found.size)
        assertEquals(3, found.single().months)
    }

    @Test fun skippedMonthOrChangingAmountIsNotRecurring() {
        val skipped = listOf(Payment("Gym", null, 50_000, at(2026, 7, 5)), Payment("Gym", null, 50_000, at(2026, 9, 5)))
        assertTrue(PatternDetector.recurring(skipped, at(2026, 9, 1)).isEmpty())
        val changing = listOf(
            Payment("Store", null, 50_000, at(2026, 7, 5)),
            Payment("Store", null, 90_000, at(2026, 8, 5)),
            Payment("Store", null, 20_000, at(2026, 9, 5)),
        )
        assertTrue(PatternDetector.recurring(changing, at(2026, 9, 1)).isEmpty())
    }

    @Test fun lastWeekWellAboveUsualIsASpike() {
        val now = at(2026, 9, 20)
        val history = listOf(
            Payment("Careem", "Transport", 80_000, now - 10 * day),
            Payment("Careem", "Transport", 80_000, now - 17 * day),
            Payment("Careem", "Transport", 80_000, now - 24 * day),
            Payment("Careem", "Transport", 80_000, now - 31 * day),
            Payment("Careem", "Transport", 190_000, now - 2 * day),
        )
        val spike = PatternDetector.weeklySpikes(history, now).single()
        assertEquals("Transport", spike.category)
        assertEquals(190_000L, spike.lastWeekMinor)
        assertEquals(80_000L, spike.usualWeekMinor)
    }

    @Test fun smallOrNoHistoryIsNotASpike() {
        val now = at(2026, 9, 20)
        assertTrue(PatternDetector.weeklySpikes(listOf(Payment("A", "Food", 90_000, now - day)), now).isEmpty())
    }
}
