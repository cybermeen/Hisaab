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

/** Predictions and money-flow figures for the month on screen (see [Forecasts]); null when looking at a past month. */
data class ForecastFigures(
    /** Spendable per remaining day within the overall budget, after bills still due; null with no budget. */
    val safePerDayMinor: Long? = null,
    /** Day of the month the overall budget is passed at the current pace. */
    val breachDay: Int? = null,
    val categoryBreaches: List<CategoryBreach> = emptyList(),
    val billsDueMinor: Long = 0,
    val late: List<Upcoming> = emptyList(),
    val priceChanges: List<Upcoming> = emptyList(),
    val unusual: List<Unusual> = emptyList(),
    val cashFlow: CashFlow? = null,
    val fees: Fees? = null,
    val cash: CashUse? = null,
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
        forecast: ForecastFigures? = null,
    ): List<Insight> {
        val out = mutableListOf<Insight>()
        val safe = forecast?.safePerDayMinor?.let { " Safe to spend: ${Money.format(it)} a day for the rest of the month" +
            (if (forecast.billsDueMinor > 0) ", after ${Money.format(forecast.billsDueMinor)} of bills still due." else ".") }.orEmpty()
        val breach = forecast?.breachDay?.let { " At this pace you pass it around the ${ordinal(it)}." }.orEmpty()

        // 1. Where spending stands against the budget.
        if (budgetMinor != null && budgetMinor > 0 && current.spentMinor > 0) {
            val spent = current.spentMinor
            val projected = if (dayOfMonth >= 5) spent * daysInMonth / dayOfMonth else spent
            val percent = (projected * 100 / budgetMinor).toInt()
            if (spent > budgetMinor) {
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
                    "On pace for ${Money.format(projected)} this month, $percent% of the ${Money.format(budgetMinor)} budget.$breach$safe",
                    warning = true,
                )
            } else if (spent * 100 >= budgetMinor * 80) {
                out += Insight(
                    "pace",
                    "Close to budget limit",
                    "${Money.format(spent)} of ${Money.format(budgetMinor)} spent, ${Money.format(budgetMinor - spent)} left.$safe",
                    warning = true,
                )
            } else if (dayOfMonth >= 5) {
                out += Insight(
                    "pace",
                    "Within budget",
                    "On pace for ${Money.format(projected)} this month, $percent% of the ${Money.format(budgetMinor)} budget.$safe",
                )
            }
        }

        // 1b. A category budget that the current pace will pass.
        forecast?.categoryBreaches?.firstOrNull()?.let { b ->
            out += Insight(
                "breach_${b.category}",
                "${b.category} will pass its budget",
                "At this pace ${b.category} spending passes its budget around the ${ordinal(b.day)}.",
                warning = true,
            )
        }

        // 1c. A bill or salary that usually arrives by now and has not.
        forecast?.late?.take(2)?.forEach { u ->
            out += Insight(
                "late_${u.name}",
                if (u.income) "${u.name} hasn't arrived yet" else "${u.name} not paid yet",
                if (u.income) "Usually ${if (u.variable) "about " else ""}${Money.format(u.amountMinor)} around the ${ordinal(dayOf(u.expectedAt))}. Nothing from them yet this month."
                else "Usually ${if (u.variable) "about " else ""}${Money.format(u.amountMinor)} around the ${ordinal(dayOf(u.expectedAt))}. No payment seen yet; check it isn't missed.",
                warning = true,
            )
        }

        // 1d. A payment far above the usual.
        forecast?.unusual?.firstOrNull()?.let { u ->
            val times = u.amountMinor / u.usualMinor.coerceAtLeast(1)
            out += Insight(
                "unusual_${u.merchant}",
                "Unusually large payment",
                if (u.byCategory) "${Money.format(u.amountMinor)} at ${u.merchant}, about ${times}x a usual ${u.category} payment (${Money.format(u.usualMinor)})."
                else "${Money.format(u.amountMinor)} at ${u.merchant}, about ${times}x what you usually pay there (${Money.format(u.usualMinor)}).",
                warning = true,
                compare = InsightCompare("This payment", u.amountMinor, "Usual", u.usualMinor),
            )
        }

        // 1e. Money in against money out.
        forecast?.cashFlow?.takeIf { it.incomeMinor > 0 }?.let { f ->
            val kept = f.savedPercent ?: 0
            out += Insight(
                "cash_flow",
                if (f.netMinor >= 0) "You kept $kept% of what came in" else "You spent more than came in",
                if (f.netMinor >= 0) "${Money.format(f.incomeMinor)} in, ${Money.format(f.spentMinor)} out: ${Money.format(f.netMinor)} kept this month."
                else "${Money.format(f.incomeMinor)} in, ${Money.format(f.spentMinor)} out: ${Money.format(-f.netMinor)} more out than in.",
                warning = f.netMinor < 0,
                compare = InsightCompare("Money in", f.incomeMinor, "Money out", f.spentMinor),
            )
        }

        // 1f. A fixed monthly charge whose price changed.
        forecast?.priceChanges?.firstOrNull()?.let { u ->
            val before = u.previousMinor ?: return@let
            val up = u.amountMinor > before
            out += Insight(
                "price_${u.name}",
                "${u.name} ${if (up) "went up" else "went down"}",
                "Now ${Money.format(u.amountMinor)} a month, was ${Money.format(before)}.",
                warning = up,
                compare = InsightCompare("Now", u.amountMinor, "Before", before),
            )
        }

        // 1g. Cash taken out that no cash entry explains.
        forecast?.cash?.takeIf { it.withdrawnMinor > 0 && it.unaccountedMinor >= 1_000_00 }?.let { c ->
            out += Insight(
                "cash",
                "${Money.format(c.unaccountedMinor)} of cash not tracked",
                "${Money.format(c.withdrawnMinor)} withdrawn this month, ${Money.format(c.loggedMinor)} of cash spending added. Add cash spending to see where it went.",
            )
        }

        // 1h. Small bank charges add up.
        forecast?.fees?.takeIf { it.count >= 2 }?.let { f ->
            out += Insight(
                "fees",
                "${Money.format(f.totalMinor)} in bank charges",
                "${f.count} small charges this month (transfer fees, SMS alerts, taxes).",
            )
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
        // The most important rules come first; keep the list short enough to read.
        return out.take(MAX_INSIGHTS)
    }

    const val MAX_INSIGHTS = 8

    private fun dayOf(at: Long) = java.util.Calendar.getInstance().apply { timeInMillis = at }.get(java.util.Calendar.DAY_OF_MONTH)

    /** 1 -> "1st", 22 -> "22nd". */
    fun ordinal(day: Int): String = "$day" + when {
        day % 100 in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
}
