package com.example.hisaab

import com.example.hisaab.data.insights.BudgetStatus
import com.example.hisaab.data.insights.BudgetStatus.isNearLimit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetStatusTest {
    @Test fun categoryBudgetWinsWhenSet() {
        assertTrue(isNearLimit(categoryMinor = 80_000, categoryBudgetMinor = 100_000, totalMinor = 10_000, totalBudgetMinor = 1_000_000))
        assertFalse(isNearLimit(categoryMinor = 79_999, categoryBudgetMinor = 100_000, totalMinor = 900_000, totalBudgetMinor = 1_000_000))
    }

    @Test fun overallBudgetIsUsedWhenTheCategoryHasNone() {
        assertTrue(isNearLimit(10_000, null, totalMinor = 850_000, totalBudgetMinor = 1_000_000))
        assertFalse(isNearLimit(10_000, null, totalMinor = 500_000, totalBudgetMinor = 1_000_000))
    }

    @Test fun noBudgetMeansNothingIsClose() {
        assertFalse(isNearLimit(999_999, null, 999_999, null))
        assertFalse(isNearLimit(999_999, 0, 999_999, 0))
    }

    @Test fun overTheLimitCounts() {
        assertTrue(isNearLimit(150_000, 100_000, 0, null))
    }

    @Test fun overByIsZeroAtTheLimitAndOnlyReportedFromThere() {
        org.junit.Assert.assertEquals(0L, BudgetStatus.overBy(100_000, 100_000, 0, null))
        org.junit.Assert.assertNull(BudgetStatus.overBy(90_000, 100_000, 0, null))
        org.junit.Assert.assertEquals(50_000L, BudgetStatus.overBy(150_000, 100_000, 0, null))
        org.junit.Assert.assertEquals(20_000L, BudgetStatus.overBy(1, null, 1_020_000, 1_000_000))
        org.junit.Assert.assertNull(BudgetStatus.overBy(999_999, null, 999_999, null))
    }
}
