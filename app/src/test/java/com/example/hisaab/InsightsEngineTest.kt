package com.example.hisaab

import com.example.hisaab.data.insights.InsightsEngine
import com.example.hisaab.data.insights.MonthFigures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsEngineTest {
    private fun ids(current: MonthFigures, previous: MonthFigures? = null, budget: Long? = null, day: Int = 15, days: Int = 30) =
        InsightsEngine.build(current, previous, budget, day, days).map { it.id }

    @Test fun budgetPaceWarnsWhenProjectionPassesBudget() {
        // Rs 18,420 in 15 days of 30 projects to Rs 36,840 against Rs 25,000.
        val result = InsightsEngine.build(MonthFigures(1_842_000, emptyMap()), null, 2_500_000, 15, 30)
        assertEquals("pace", result.single().id)
        assertTrue(result.single().headline.contains("may be exceeded"))
        assertTrue(result.single().warning)
    }

    @Test fun budgetInsightSaysSoWhenAlreadyOverOrClose() {
        val over = InsightsEngine.build(MonthFigures(2_600_000, emptyMap()), null, 2_500_000, 20, 30).single()
        assertTrue(over.headline.contains("exceeded"))
        assertTrue(over.warning)
        val close = InsightsEngine.build(MonthFigures(2_100_000, emptyMap()), null, 2_500_000, 30, 30).single()
        assertTrue(close.headline.contains("Close to budget"))
        assertTrue(close.warning)
        assertTrue(!InsightsEngine.build(MonthFigures(500_000, emptyMap()), null, 2_500_000, 15, 30).single().warning)
    }

    @Test fun aPaymentStandsOutAtFifteenPercentAndTheTextSaysSo() {
        val just = InsightsEngine.build(MonthFigures(1_000_000, emptyMap(), largestMinor = 150_000, largestMerchant = "Khaadi"), null, null, 15, 30)
        assertEquals("largest", just.single().id)
        assertTrue(just.single().headline.contains("15%"))
        assertTrue(just.single().detail.contains("largest single payment"))
        assertTrue(InsightsEngine.build(MonthFigures(1_000_000, emptyMap(), largestMinor = 149_000), null, null, 15, 30).isEmpty())
    }

    @Test fun budgetPaceReassuresWhenWithinBudget() {
        val result = InsightsEngine.build(MonthFigures(500_000, emptyMap()), null, 2_500_000, 15, 30)
        assertTrue(result.single().headline.contains("Within budget"))
    }

    @Test fun noPaceInsightInTheFirstDaysOrWithoutBudget() {
        assertTrue(ids(MonthFigures(500_000, emptyMap()), budget = 2_500_000, day = 3).isEmpty())
        assertTrue(ids(MonthFigures(500_000, emptyMap())).isEmpty())
    }

    @Test fun topCategoryNeedsAThirdOfSpending() {
        assertEquals(listOf("top_category"), ids(MonthFigures(1_000_000, mapOf("Food" to 400_000, "Bills" to 300_000, "Other" to 300_000))))
        assertTrue(ids(MonthFigures(1_000_000, mapOf("Food" to 250_000, "Bills" to 250_000, "Other" to 250_000, "Healthcare" to 250_000))).isEmpty())
    }

    @Test fun riseIsReportedOnlyAboveTwentyPercent() {
        val last = MonthFigures(1_000_000, mapOf("Transport" to 100_000, "Food" to 100_000))
        val now = MonthFigures(1_000_000, mapOf("Transport" to 150_000, "Food" to 105_000))
        val result = InsightsEngine.build(now, last, null, 15, 30).filter { it.id == "rise" }
        assertEquals(1, result.size)
        assertTrue(result.single().headline.startsWith("Transport"))
    }

    @Test fun largestPaymentOnlyWhenItDominates() {
        assertEquals(listOf("largest"), ids(MonthFigures(1_000_000, emptyMap(), largestMinor = 300_000, largestMerchant = "Daraz")))
        assertTrue(ids(MonthFigures(1_000_000, emptyMap(), largestMinor = 50_000)).isEmpty())
    }

    @Test fun everyInsightExplainsWhy() {
        val all = InsightsEngine.build(
            MonthFigures(1_842_000, mapOf("Food" to 900_000), largestMinor = 500_000, largestMerchant = "Daraz"),
            MonthFigures(1_000_000, mapOf("Food" to 300_000)), 2_500_000, 15, 30,
        )
        assertEquals(4, all.size)
    }

    @Test fun neverMoreThanSixInsights() {
        // FR15: four to six insights. Every rule fires here, which would otherwise give eight cards.
        val current = MonthFigures(3_000_000, mapOf("Food" to 1_500_000L, "Bills" to 900_000L), 900_000, "K-Electric")
        val previous = MonthFigures(1_000_000, mapOf("Food" to 500_000L, "Bills" to 500_000L))
        val recurring = listOf(
            com.example.hisaab.data.insights.Recurring("Netflix", 120_000, 3),
            com.example.hisaab.data.insights.Recurring("Jazz", 90_000, 4),
        )
        val spikes = listOf(
            com.example.hisaab.data.insights.Spike("Food", 600_000, 200_000),
            com.example.hisaab.data.insights.Spike("Bills", 500_000, 100_000),
        )
        val result = InsightsEngine.build(current, previous, 2_500_000, 15, 30, recurring, spikes)
        assertEquals(InsightsEngine.MAX_INSIGHTS, result.size)
    }
}
