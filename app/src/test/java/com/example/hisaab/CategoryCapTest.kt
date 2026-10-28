package com.example.hisaab

import com.example.hisaab.data.insights.CategoryCap
import com.example.hisaab.data.insights.CappedCategory
import org.junit.Assert.assertEquals
import org.junit.Test

/** IR11: at most five categories plus Other on the dashboard. */
class CategoryCapTest {
    @Test
    fun moreThanFiveCategoriesAreFoldedIntoOther() {
        val totals = listOf<Pair<String?, Long>>(
            "Food" to 900L, "Transport" to 800L, "Bills" to 700L, "Shopping" to 600L, "Healthcare" to 500L,
            "Subscriptions" to 400L, "Entertainment" to 300L, "Other" to 100L, null to 50L,
        )
        val capped = CategoryCap.cap(totals)
        assertEquals(6, capped.size)
        assertEquals(listOf("Food", "Transport", "Bills", "Shopping", "Healthcare", "Other"), capped.map { it.name })
        // Other = real Other 100 + uncategorised 50 + Subscriptions 400 + Entertainment 300.
        assertEquals(CappedCategory("Other", 850, true), capped.last())
    }

    @Test
    fun fiveOrFewerAreShownAsTheyAre() {
        val capped = CategoryCap.cap(listOf("Food" to 900L, "Other" to 100L, "Bills" to 0L))
        assertEquals(listOf(CappedCategory("Food", 900, false), CappedCategory("Other", 100, false)), capped)
    }

    @Test
    fun refundsLargerThanSpendingAreLeftOut() {
        assertEquals(emptyList<CappedCategory>(), CategoryCap.cap(listOf("Food" to -300L)))
    }
}
