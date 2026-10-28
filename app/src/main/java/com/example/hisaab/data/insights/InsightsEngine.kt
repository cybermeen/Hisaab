package com.example.hisaab.data.insights

import com.example.hisaab.util.Money

/** What the engine needs to know about a month. Amounts are paisa, credits already deducted. */
data class MonthFigures(
    val spentMinor: Long,
    val byCategory: Map<String, Long>,
    val largestMinor: Long = 0,
    val largestMerchant: String? = null,
)

/** Two amounts drawn as one overlapping bar: the first is the current figure, the second what it is compared with. */
data class InsightCompare(val firstLabel: String, val firstMinor: Long, val secondLabel: String, val secondMinor: Long)

data class Insight(
    val id: String,
    val headline: String,
    val detail: String,
    /** True for something to act on (over or close to budget, a spike); shown with a yellow warning icon instead of the blue info icon. */
    val warning: Boolean = false,
    val compare: InsightCompare? = null,
    /** For a recurring payment: how many months in a row it has been seen. */
    val monthsSeen: Int? = null,
)

/**
 * Plain rules over the user's own numbers; nothing leaves the phone and nothing is guessed by a model.
 * Each rule only speaks when it has enough data, so a new user sees few or no insights rather than weak ones.
 * Every insight says in its own words why it appears, so none needs a separate explanation.
 */
object InsightsEngine {
    /** A single payment is pointed out when it is at least this share of the month's spending. */
    const val STANDOUT_PERCENT = 15

    fun build(
        current: MonthFigures,
        previous: MonthFigures?,
        budgetMinor: Long?,
        dayOfMonth: Int,
        daysInMonth: Int,
        recurring: List<Recurring> = emptyList(),
        spikes: List<Spike> = emptyList(),
    ): List<Insight> {
        val out = mutableListOf<Insight>()

        // 1. Where spending stands against the budget.
        if (budgetMinor != null && budgetMinor > 0 && current.spentMinor > 0) {
            val spent = current.spentMinor
            val projected = if (dayOfMonth >= 5) spent * daysInMonth / dayOfMonth else spent
            val percent = (projected * 100 / budgetMinor).toInt()
            if (spent == budgetMinor) {
                out += Insight(
                    "pace",
                    "Budget limit reached",
                    "${Money.format(spent)} spent, the full ${Money.format(budgetMinor)} budget.",
                    warning = true,
                )
            } else if (spent > budgetMinor) {
                out += Insight(
                    "pace",
                    "Budget exceeded",
                    "${Money.format(spent)} spent against a ${Money.format(budgetMinor)} budget, ${Money.format(spent - budgetMinor)} over.",
                    warning = true,
                )
            } else if (dayOfMonth >= 5 && projected > budgetMinor) {
                out += Insight(
                    "pace",
                    "Budget may be exceeded",
                    "On pace for ${Money.format(projected)} this month, $percent% of the ${Money.format(budgetMinor)} budget.",
                    warning = true,
                )
            } else if (spent * 100 >= budgetMinor * 80) {
                out += Insight(
                    "pace",
                    "Close to budget limit",
                    "${Money.format(spent)} of ${Money.format(budgetMinor)} spent, ${Money.format(budgetMinor - spent)} left.",
                    warning = true,
                )
            } else if (dayOfMonth >= 5) {
                out += Insight(
                    "pace",
                    "Within budget",
                    "On pace for ${Money.format(projected)} this month, $percent% of the ${Money.format(budgetMinor)} budget.",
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
                    "${Money.format(top.value)}, $share% of this month's spending.",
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
                    compare = InsightCompare("This month", now, "Last month", before),
                )
            }
        }

        // 3b. A category that ran well above its usual week (bills included).
        spikes.take(2).forEach { spike ->
            out += Insight(
                "spike_${spike.category}",
                "${spike.category} spiked last week",
                "${Money.format(spike.lastWeekMinor)} in the last 7 days. A usual week is ${Money.format(spike.usualWeekMinor)}.",
                warning = true,
                compare = InsightCompare("Last 7 days", spike.lastWeekMinor, "Usual week", spike.usualWeekMinor),
            )
        }

        // 3c. A payment that has started repeating every month.
        recurring.take(2).forEach { r ->
            out += Insight(
                "recurring_${r.merchant}",
                "New recurring payment detected",
                "${Money.format(r.amountMinor)} to ${r.merchant}, ${r.months} months in a row.",
                monthsSeen = r.months,
            )
        }

        // 4. The single biggest expense.
        if (current.largestMinor > 0 && current.spentMinor > 0 && current.largestMinor * 100 / current.spentMinor >= STANDOUT_PERCENT) {
            val share = current.largestMinor * 100 / current.spentMinor
            out += Insight(
                "largest",
                "Biggest payment: $share% of this month",
                "${Money.format(current.largestMinor)}${current.largestMerchant?.let { " at $it" } ?: ""} is the largest single payment this month.",
            )
        }
        return out
    }
}
