package com.example.hisaab.data.insights

/** Decides when a category's spending bar should warn that the budget is close. */
object BudgetStatus {
    /** A bar warns from 80% of the limit onwards. */
    private const val NEAR_PERCENT = 80

    /**
     * Uses the category's own budget when one is set, otherwise the overall budget measured against the
     * whole month's spending. With no budget at all nothing is "close", so the bar stays calm.
     */
    fun isNearLimit(categoryMinor: Long, categoryBudgetMinor: Long?, totalMinor: Long, totalBudgetMinor: Long?): Boolean {
        val (used, limit) = when {
            categoryBudgetMinor != null && categoryBudgetMinor > 0 -> categoryMinor to categoryBudgetMinor
            totalBudgetMinor != null && totalBudgetMinor > 0 -> totalMinor to totalBudgetMinor
            else -> return false
        }
        return used * 100 >= limit * NEAR_PERCENT
    }

    /** How much spending is past the limit (same limit choice as [isNearLimit]): 0 when it is exactly at the limit, null while it is under it. */
    fun overBy(categoryMinor: Long, categoryBudgetMinor: Long?, totalMinor: Long, totalBudgetMinor: Long?): Long? {
        val (used, limit) = when {
            categoryBudgetMinor != null && categoryBudgetMinor > 0 -> categoryMinor to categoryBudgetMinor
            totalBudgetMinor != null && totalBudgetMinor > 0 -> totalMinor to totalBudgetMinor
            else -> return null
        }
        return (used - limit).takeIf { it >= 0 }
    }
}
