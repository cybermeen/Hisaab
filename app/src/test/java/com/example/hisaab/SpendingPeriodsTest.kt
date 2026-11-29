package com.example.hisaab

import com.example.hisaab.data.insights.Payment
import com.example.hisaab.data.insights.PeriodKind
import com.example.hisaab.data.insights.SpendingPeriods
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class SpendingPeriodsTest {
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12) = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, hour, 0)
    }.timeInMillis

    private fun spent(rupees: Long, time: Long) = Payment("Shop", "Food", rupees * 100, time)

    private val now = at(2026, 11, 15)

    @Test
    fun aMonthHasOneBarForEachDay() {
        val p = SpendingPeriods.period(PeriodKind.MONTH, now, now)
        assertEquals(30, p.buckets.size)
        assertEquals("November 2026", p.title)
        val filled = SpendingPeriods.fill(p, listOf(spent(100, at(2026, 11, 1, 0)), spent(50, at(2026, 11, 1, 23)), spent(7, at(2026, 10, 31, 23))))
        assertEquals(15_000L, filled.buckets[0].amountMinor)
        assertEquals(15_000L, filled.buckets.sumOf { it.amountMinor })
    }

    @Test
    fun sixMonthsEndWithTheChosenMonth() {
        val p = SpendingPeriods.period(PeriodKind.HALF_YEAR, now, now)
        assertEquals(listOf("Jun", "Jul", "Aug", "Sep", "Oct", "Nov"), p.buckets.map { it.label })
        assertEquals("Jun to Nov 2026", p.title)
        val earlier = SpendingPeriods.period(PeriodKind.HALF_YEAR, SpendingPeriods.step(PeriodKind.HALF_YEAR, now, -1), now)
        assertEquals("Dec 2025 to May 2026", earlier.title)
    }

    @Test
    fun aYearRunsJanuaryToDecember() {
        val p = SpendingPeriods.period(PeriodKind.YEAR, now, now)
        assertEquals(12, p.buckets.size)
        assertEquals("2026", p.title)
        assertEquals(at(2026, 1, 1, 0), p.start)
        assertEquals(at(2027, 1, 1, 0), p.end)
    }

    @Test
    fun allTimeStartsAtTheFirstPaymentAndTurnsIntoYearsWhenLong() {
        val short = SpendingPeriods.period(PeriodKind.ALL, now, now, from = at(2026, 9, 20))
        assertEquals(3, short.buckets.size)
        val long = SpendingPeriods.period(PeriodKind.ALL, now, now, from = at(2024, 3, 5))
        assertEquals(listOf("2024", "2025", "2026"), long.buckets.map { it.label })
        val filled = SpendingPeriods.fill(long, listOf(spent(10, at(2024, 3, 5)), spent(20, at(2025, 12, 31)), spent(30, now)))
        assertEquals(listOf(1_000L, 2_000L, 3_000L), filled.buckets.map { it.amountMinor })
        // With nothing recorded yet it is just this month.
        assertEquals(1, SpendingPeriods.period(PeriodKind.ALL, now, now).buckets.size)
    }

    @Test
    fun aCustomRangeWorksInEitherOrder() {
        val a = SpendingPeriods.period(PeriodKind.CUSTOM, now, now, customFrom = at(2026, 3, 9), customTo = at(2026, 5, 2))
        val b = SpendingPeriods.period(PeriodKind.CUSTOM, now, now, customFrom = at(2026, 5, 2), customTo = at(2026, 3, 9))
        assertEquals(a, b)
        assertEquals(listOf("Mar", "Apr", "May"), a.buckets.map { it.label })
        assertEquals(31, SpendingPeriods.period(PeriodKind.CUSTOM, now, now, customFrom = at(2026, 3, 9), customTo = at(2026, 3, 20)).buckets.size)
    }

    @Test
    fun thereIsNoStepIntoTheFuture() {
        assertFalse(SpendingPeriods.canStepForward(SpendingPeriods.period(PeriodKind.MONTH, now, now), now))
        val last = SpendingPeriods.step(PeriodKind.MONTH, now, -1)
        assertTrue(SpendingPeriods.canStepForward(SpendingPeriods.period(PeriodKind.MONTH, last, now), now))
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun english() = Locale.setDefault(Locale.US)
    }
}
