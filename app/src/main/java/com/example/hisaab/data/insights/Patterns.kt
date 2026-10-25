package com.example.hisaab.data.insights

import java.util.Calendar

/** One counted payment, as far as the pattern rules care. */
data class Payment(val merchant: String, val category: String?, val amountMinor: Long, val at: Long)

/** The same merchant charging about the same amount in [months] consecutive months, the latest in the month being viewed. */
data class Recurring(val merchant: String, val amountMinor: Long, val months: Int)

/** A category whose last seven days ran well above its usual week. */
data class Spike(val category: String, val lastWeekMinor: Long, val usualWeekMinor: Long)

/** Looks for repeating and sudden patterns in the user's own history; pure rules, no model, nothing leaves the phone. */
object PatternDetector {
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val MIN_RECURRING_MONTHS = 3
    private const val AMOUNT_TOLERANCE_PERCENT = 10
    private const val SPIKE_FACTOR_PERCENT = 150
    private const val SPIKE_MIN_EXTRA_MINOR = 500_00L

    private fun monthIndex(at: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
    }

    private fun key(merchant: String) = merchant.lowercase().filter { it.isLetter() }

    /** [viewedMonthStart] picks the month being looked at; only runs that reach that month count. */
    fun recurring(history: List<Payment>, viewedMonthStart: Long): List<Recurring> {
        val viewed = monthIndex(viewedMonthStart)
        return history.filter { key(it.merchant).isNotEmpty() }
            .groupBy { key(it.merchant) }
            .mapNotNull { (_, payments) ->
                val byMonth = payments.groupBy { monthIndex(it.at) }.mapValues { (_, p) -> p.maxBy { it.at } }
                if (viewed !in byMonth) return@mapNotNull null
                var run = 0
                while (byMonth.containsKey(viewed - run)) run++
                if (run < MIN_RECURRING_MONTHS) return@mapNotNull null
                val amounts = (0 until run).map { byMonth.getValue(viewed - it).amountMinor }
                val middle = amounts.sorted()[amounts.size / 2]
                val steady = amounts.all { kotlin.math.abs(it - middle) * 100 <= middle * AMOUNT_TOLERANCE_PERCENT }
                if (!steady) return@mapNotNull null
                Recurring(byMonth.getValue(viewed).merchant, middle, run)
            }
            .sortedByDescending { it.amountMinor }
    }

    /** Compares each category's last seven days up to [asOf] with the average of the four weeks before. */
    fun weeklySpikes(history: List<Payment>, asOf: Long): List<Spike> {
        val weekStart = asOf - 7 * DAY_MS
        val priorStart = asOf - 35 * DAY_MS
        return history.filter { it.category != null && it.at <= asOf && it.at > priorStart }
            .groupBy { it.category!! }
            .mapNotNull { (category, payments) ->
                val last = payments.filter { it.at > weekStart }.sumOf { it.amountMinor }
                val usual = payments.filter { it.at <= weekStart }.sumOf { it.amountMinor } / 4
                if (usual > 0 && last * 100 >= usual * SPIKE_FACTOR_PERCENT && last - usual >= SPIKE_MIN_EXTRA_MINOR) Spike(category, last, usual) else null
            }
            .sortedByDescending { it.lastWeekMinor - it.usualWeekMinor }
    }
}
