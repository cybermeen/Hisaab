package com.example.hisaab

import com.example.hisaab.data.insights.CashFlow
import com.example.hisaab.data.insights.ForecastFigures
import com.example.hisaab.data.insights.Forecasts
import com.example.hisaab.data.insights.InsightsEngine
import com.example.hisaab.data.insights.MonthFigures
import com.example.hisaab.data.insights.Payment
import com.example.hisaab.data.insights.UpcomingStatus
import com.example.hisaab.data.model.Categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ForecastsTest {
    private fun at(month: Int, day: Int, year: Int = 2026): Long =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, 12, 0) }.timeInMillis

    private fun dayOf(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_MONTH)
    private fun pay(name: String, rupees: Long, t: Long, cat: String? = null) = Payment(name, cat, rupees * 100, t)

    // ---- upcoming bills and income --------------------------------------------------------------------------

    @Test fun aMonthlySubscriptionIsExpectedAgain() {
        val history = listOf(pay("NETFLIX", 1100, at(8, 3)), pay("NETFLIX", 1100, at(9, 3)), pay("NETFLIX", 1100, at(10, 3)))
        val next = Forecasts.upcoming(history, at(10, 25), income = false).single()
        assertEquals("NETFLIX", next.name)
        assertEquals(110_000L, next.amountMinor)
        val expected = Calendar.getInstance().apply { timeInMillis = next.expectedAt }
        assertEquals(Calendar.NOVEMBER, expected.get(Calendar.MONTH))
        assertTrue(dayOf(next.expectedAt) in 1..4)
        assertFalse(next.variable)
        assertNull(next.previousMinor)
    }

    @Test fun twoPaymentsAreNotYetAPattern() {
        val history = listOf(pay("NETFLIX", 1100, at(9, 3)), pay("NETFLIX", 1100, at(10, 3)))
        assertTrue(Forecasts.upcoming(history, at(10, 25), income = false).isEmpty())
    }

    @Test fun weeklyPaymentsAreNotMonthlyBills() {
        val history = (0..5).map { pay("CAREEM", 400, at(10, 1 + it * 7)) }
        assertTrue(Forecasts.upcoming(history, at(11, 5), income = false).isEmpty())
    }

    @Test fun aPriceRiseIsSpotted() {
        val history = listOf(pay("SPOTIFY", 899, at(7, 2)), pay("SPOTIFY", 899, at(8, 2)), pay("SPOTIFY", 899, at(9, 2)), pay("SPOTIFY", 1099, at(10, 2)))
        val next = Forecasts.upcoming(history, at(10, 20), income = false).single()
        assertEquals(109_900L, next.amountMinor)
        assertEquals(89_900L, next.previousMinor)
    }

    @Test fun anElectricityBillThatVariesIsShownAsApproximate() {
        val history = listOf(pay("K-ELECTRIC", 7000, at(8, 10), Categories.BILLS), pay("K-ELECTRIC", 9200, at(9, 9), Categories.BILLS), pay("K-ELECTRIC", 6400, at(10, 11), Categories.BILLS))
        val next = Forecasts.upcoming(history, at(10, 30), income = false).single()
        assertTrue(next.variable)
        assertEquals(700_000L, next.amountMinor)
    }

    @Test fun aShopWithChangingAmountsIsNotABill() {
        val history = listOf(pay("IMTIAZ", 3000, at(8, 5)), pay("IMTIAZ", 9000, at(9, 5)), pay("IMTIAZ", 1500, at(10, 5)))
        assertTrue(Forecasts.upcoming(history, at(10, 20), income = false).isEmpty())
    }

    @Test fun salaryIsExpectedAndFlaggedWhenLate() {
        val history = listOf(pay("THE CITY SCHOOL", 100000, at(9, 30)), pay("THE CITY SCHOOL", 100000, at(10, 29)))
        val early = Forecasts.upcoming(history, at(11, 20), income = true).single()
        assertEquals(UpcomingStatus.UPCOMING, early.status)
        val soon = Forecasts.upcoming(history, at(11, 27), income = true).single()
        assertEquals(UpcomingStatus.DUE_SOON, soon.status)
        val late = Forecasts.upcoming(history, at(12, 4), income = true).single()
        assertEquals(UpcomingStatus.LATE, late.status)
        // Long overdue: taken to have stopped.
        assertTrue(Forecasts.upcoming(history, at(12, 25), income = true).isEmpty())
    }

    @Test fun aPaymentSplitInTwoCountsOnce() {
        val history = listOf(pay("RENT", 30000, at(8, 1)), pay("RENT", 30000, at(9, 1)), pay("RENT", 20000, at(10, 1)), pay("RENT", 10000, at(10, 3)))
        val next = Forecasts.upcoming(history, at(10, 20), income = false).single()
        assertEquals(3_000_000L, next.amountMinor)
    }

    // ---- safe to spend and breach dates ---------------------------------------------------------------------

    @Test fun safeToSpendSetsBillsAside() {
        // Rs 30,000 budget, Rs 12,000 spent, Rs 3,000 of bills due, 10 days left (day 21 of 30).
        assertEquals(1_500_00L, Forecasts.safePerDay(30_000_00, 12_000_00, 3_000_00, 21, 30))
        assertEquals(0L, Forecasts.safePerDay(10_000_00, 12_000_00, 0, 21, 30))
    }

    @Test fun breachDayFollowsThePace() {
        // Rs 1,000 a day against Rs 25,000: passed on the 25th.
        assertEquals(25, Forecasts.breachDay(10_000_00, 25_000_00, 10, 30))
        assertNull(Forecasts.breachDay(5_000_00, 25_000_00, 10, 30))   // on pace for 15,000
        assertNull(Forecasts.breachDay(30_000_00, 25_000_00, 10, 30))  // already over
        assertNull(Forecasts.breachDay(10_000_00, 25_000_00, 3, 30))   // too early to tell
        val breaches = Forecasts.categoryBreaches(mapOf("Food" to 9_000_00, "Bills" to 1_000_00), mapOf("Food" to 15_000_00, "Bills" to 8_000_00), 12, 30)
        assertEquals("Food", breaches.single().category)
        assertEquals(20, breaches.single().day)
    }

    // ---- cash flow, fees, cash ------------------------------------------------------------------------------

    @Test fun feesAreSmallUnnamedDebitsOrCalledFees() {
        val fees = Forecasts.fees(listOf(
            pay(Forecasts.UNNAMED_DEBIT, 5, at(9, 26)), pay(Forecasts.UNNAMED_DEBIT, 56, at(9, 18)),
            pay("SMS alert fee", 450, at(9, 30)), pay(Forecasts.UNNAMED_DEBIT, 18000, at(9, 6)), pay("FOODPANDA", 50, at(9, 2)),
        ))
        assertEquals(2, fees.count)
        assertEquals(61_00L, fees.totalMinor)
    }

    @Test fun cashNotLoggedIsUnaccounted() {
        val use = Forecasts.cashUse(listOf(pay(Forecasts.CASH_WITHDRAWAL, 10000, at(9, 1)), pay(Forecasts.CASH_WITHDRAWAL, 2000, at(9, 17))), listOf(pay("Chai", 300, at(9, 2)), pay("Rickshaw", 700, at(9, 3))))
        assertEquals(11_000_00L, use.unaccountedMinor)
    }

    @Test fun cashFlowKeptShare() {
        val f = CashFlow(100_000_00, 64_000_00)
        assertEquals(36_000_00L, f.netMinor)
        assertEquals(36, f.savedPercent)
        assertNull(CashFlow(0, 5_000_00).savedPercent)
    }

    // ---- unusual payments ---------------------------------------------------------------------------------

    @Test fun aPaymentFarAboveTheUsualIsFlagged() {
        val history = listOf(pay("DARAZ.PK", 2000, at(8, 1)), pay("DARAZ.PK", 3500, at(8, 20)), pay("DARAZ.PK", 2500, at(9, 9)))
        val big = pay("DARAZ.PK", 18000, at(10, 2))
        val found = Forecasts.unusual(listOf(big), history + big).single()
        assertEquals(250_000L, found.usualMinor)
        assertFalse(found.byCategory)
        assertTrue(Forecasts.unusual(listOf(pay("DARAZ.PK", 4000, at(10, 3))), history).isEmpty())
    }

    @Test fun aNewShopIsJudgedAgainstItsCategory() {
        val food = (1..6).map { pay("CAFE $it", 800, at(9, it), Categories.FOOD) }
        val feast = pay("NEW PLACE", 9000, at(10, 1), Categories.FOOD)
        val found = Forecasts.unusual(listOf(feast), food).single()
        assertTrue(found.byCategory)
    }

    // ---- what the Insights screen says -------------------------------------------------------------------------

    @Test fun forecastsBecomeInsights() {
        val late = Forecasts.upcoming(listOf(pay("K-ELECTRIC", 7000, at(8, 10), Categories.BILLS), pay("K-ELECTRIC", 7100, at(9, 10), Categories.BILLS), pay("K-ELECTRIC", 6900, at(10, 10), Categories.BILLS)), at(11, 16), income = false)
        assertEquals(UpcomingStatus.LATE, late.single().status)
        val insights = InsightsEngine.build(
            MonthFigures(20_000_00, mapOf("Food" to 12_000_00)), null, 40_000_00, 15, 30,
            forecast = ForecastFigures(
                safePerDayMinor = 1_000_00, billsDueMinor = 4_000_00, late = late,
                cashFlow = CashFlow(100_000_00, 20_000_00), fees = Forecasts.fees(listOf(pay(Forecasts.UNNAMED_DEBIT, 5, at(11, 1)), pay(Forecasts.UNNAMED_DEBIT, 5, at(11, 2)))),
            ),
        )
        val ids = insights.map { it.id }
        assertTrue(ids.toString(), "late_K-ELECTRIC" in ids && "cash_flow" in ids && "fees" in ids)
        assertTrue(insights.first { it.id == "pace" }.detail.contains("Safe to spend: Rs 1,000"))
        assertNotNull(insights.first { it.id == "cash_flow" }.compare)
        assertEquals("You kept 80% of what came in", insights.first { it.id == "cash_flow" }.headline)
    }

    @Test fun ordinals() {
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "21st", "22nd", "30th"), listOf(1, 2, 3, 4, 11, 12, 21, 22, 30).map(InsightsEngine::ordinal))
    }
}
