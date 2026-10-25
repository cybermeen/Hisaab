package com.example.hisaab.data.insights

import com.example.hisaab.util.Money

/** What the engine needs to know about a month. Amounts are paisa, credits already deducted. */
data class MonthFigures(
    val spentMinor: Long,
    val byCategory: Map<String, Long>,
    val largestMinor: Long = 0,
    val largestMerchant: String? = null,
)

data class Insight(
    val id: String,
    val headline: String,
    val detail: String,
    /** Answers "Why am I seeing this?" in plain words (explainability). */
    val why: String,
)

/**
 * Plain rules over the user's own numbers; nothing leaves the phone and nothing is guessed by a model.
 * Each rule only speaks when it has enough data, so a new user sees few or no insights rather than weak ones.
 */
object InsightsEngine {
    fun build(
        current: MonthFigures,
        previous: MonthFigures?,
        budgetMinor: Long?,
        dayOfMonth: Int,
        daysInMonth: Int,
    ): List<Insight> {
        val out = mutableListOf<Insight>()

        // 1. Pace against the budget.
        if (budgetMinor != null && budgetMinor > 0 && dayOfMonth >= 5 && current.spentMinor > 0) {
            val projected = current.spentMinor * daysInMonth / dayOfMonth
            val percent = (projected * 100 / budgetMinor).toInt()
            out += if (projected > budgetMinor) {
                Insight(
                    "pace",
                    "You are on track to pass your budget",
                    "At this pace you would spend about ${Money.format(projected)} by month end, $percent% of ${Money.format(budgetMinor)}.",
                    "We divided what you have spent so far by the days passed, then multiplied by the days in the month, and compared it with your budget.",
                )
            } else {
                Insight(
                    "pace",
                    "You are within your budget",
                    "At this pace you would spend about ${Money.format(projected)} by month end, $percent% of ${Money.format(budgetMinor)}.",
                    "We divided what you have spent so far by the days passed, then multiplied by the days in the month, and compared it with your budget.",
                )
            }
        }

        // 2. The category taking the biggest share.
        val top = current.byCategory.filterValues { it > 0 }.maxByOrNull { it.value }
        if (top != null && current.spentMinor > 0) {
            val share = (top.value * 100 / current.spentMinor).toInt()
            if (share >= 30) {
                out += Insight(
                    "top_category",
                    "${top.key} is your biggest category",
                    "$share% of this month's spending, ${Money.format(top.value)}.",
                    "This is the category with the highest total among counted transactions this month, shown when it is at least 30% of the total.",
                )
            }
        }

        // 3. The biggest rise since last month.
        if (previous != null) {
            val rise = current.byCategory
                .mapNotNull { (name, now) ->
                    val before = previous.byCategory[name] ?: 0
                    if (before >= 100_00 && now > before * 12 / 10) Triple(name, now, before) else null
                }
                .maxByOrNull { (_, now, before) -> now - before }
            if (rise != null) {
                val (name, now, before) = rise
                val percent = ((now - before) * 100 / before).toInt()
                out += Insight(
                    "rise",
                    "$name is up $percent% on last month",
                    "${Money.format(now)} this month, ${Money.format(before)} last month.",
                    "We compared each category with the same category last month and show the largest increase of 20% or more (last month at least Rs 100).",
                )
            }
        }

        // 4. The single biggest expense.
        if (current.largestMinor > 0 && current.spentMinor > 0 && current.largestMinor * 100 / current.spentMinor >= 15) {
            out += Insight(
                "largest",
                "One payment stands out",
                "${Money.format(current.largestMinor)}${current.largestMerchant?.let { " at $it" } ?: ""} is ${current.largestMinor * 100 / current.spentMinor}% of this month.",
                "This is the largest single counted payment this month, shown when it is at least 15% of the total.",
            )
        }
        return out
    }
}
