package com.example.hisaab.data.insights

import com.example.hisaab.data.model.Categories
import kotlin.math.abs
import kotlin.math.ceil

/** A bill expected to be paid, or income expected to arrive, worked out from the user's own history. */
data class Upcoming(
    val name: String,
    val category: String?,
    /** The likely amount: the latest one for a fixed charge, the usual one for a bill that varies. */
    val amountMinor: Long,
    val expectedAt: Long,
    val income: Boolean,
    val status: UpcomingStatus,
    /** True when past amounts varied (an electricity bill), so the amount is shown as approximate. */
    val variable: Boolean,
    /** For a fixed charge whose latest amount changed: what it used to be. */
    val previousMinor: Long? = null,
)

enum class UpcomingStatus { UPCOMING, DUE_SOON, LATE }

/** Money in, money out and what was kept, for one month. Own-account moves are left out of both sides. */
data class CashFlow(val incomeMinor: Long, val spentMinor: Long) {
    val netMinor get() = incomeMinor - spentMinor
    /** Share of income kept, or null with no income to compare with. */
    val savedPercent: Int? get() = if (incomeMinor > 0) (netMinor * 100 / incomeMinor).toInt() else null
}

/** Small bank charges in a month. */
data class Fees(val count: Int, val totalMinor: Long)

/** Cash taken out against the cash spending the user logged by hand. */
data class CashUse(val withdrawnMinor: Long, val loggedMinor: Long) {
    val unaccountedMinor get() = (withdrawnMinor - loggedMinor).coerceAtLeast(0)
}

/** A payment far above what the user usually pays there (or in that category). */
data class Unusual(val merchant: String, val amountMinor: Long, val usualMinor: Long, val byCategory: Boolean, val category: String?)

/** A category whose spending, at the current pace, passes its own budget before the month ends. */
data class CategoryBreach(val category: String, val day: Int)

/**
 * Predictions from the user's own history with plain arithmetic (medians, gaps between payments, the month's pace).
 * No model and nothing leaves the phone. Every rule stays quiet until there is enough history to back it.
 */
object Forecasts {
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** Payments this many days apart count as monthly. */
    private val MONTHLY_GAP_DAYS = 24..38
    private const val MIN_BILL_PAYMENTS = 3
    private const val MIN_INCOME_PAYMENTS = 2
    private const val DUE_SOON_DAYS = 3
    private const val LATE_AFTER_DAYS = 3
    /** A monthly item more than this late is taken to have stopped. */
    private const val GIVE_UP_DAYS = 20
    private const val LOOK_AHEAD_DAYS = 35

    private fun key(name: String) = name.lowercase().filter { it.isLetterOrDigit() }

    /** The middle value; with an even count, the average of the middle two (so two gaps of 30 and 38 days give 34). */
    private fun median(values: List<Long>): Long = values.sorted().let {
        when {
            it.isEmpty() -> 0
            it.size % 2 == 1 -> it[it.size / 2]
            else -> (it[it.size / 2 - 1] + it[it.size / 2]) / 2
        }
    }

    private fun within(values: List<Long>, centre: Long, percent: Int) = centre > 0 && values.all { abs(it - centre) * 100 <= centre * percent }

    // ---- A + B: upcoming bills, expected income, and ones that are late -------------------------------------

    /**
     * Monthly payments to (or, with [income], from) the same name, and when the next one is due. A name needs at least
     * three monthly payments (two for income) about a month apart. Fixed charges must keep a steady amount (the latest
     * may change: that is a price change); bills, which vary with use, may vary more.
     */
    fun upcoming(history: List<Payment>, asOf: Long, income: Boolean): List<Upcoming> =
        history.filter { it.at <= asOf && key(it.merchant).isNotEmpty() }
            .groupBy { key(it.merchant) }
            .mapNotNull { (_, list) -> predictNext(list.sortedBy { it.at }, asOf, income) }
            .sortedBy { it.expectedAt }

    private fun predictNext(all: List<Payment>, asOf: Long, income: Boolean): Upcoming? {
        // Two payments within a few days are one payment made in parts; keep the cycle's last one.
        val cycles = all.fold(mutableListOf<Payment>()) { acc, p ->
            if (acc.isNotEmpty() && p.at - acc.last().at < 10 * DAY_MS) acc[acc.lastIndex] = p.copy(amountMinor = acc.last().amountMinor + p.amountMinor) else acc += p
            acc
        }.takeLast(5)
        if (cycles.size < if (income) MIN_INCOME_PAYMENTS else MIN_BILL_PAYMENTS) return null
        val gaps = cycles.zipWithNext { a, b -> ((b.at - a.at) / DAY_MS).toInt() }
        if (gaps.any { it !in MONTHLY_GAP_DAYS }) return null

        val amounts = cycles.map { it.amountMinor }
        val last = cycles.last()
        val isBill = last.category == Categories.BILLS
        val prior = amounts.dropLast(1)
        val usual = median(prior)
        val (amount, variable, previous) = when {
            income -> if (within(amounts, median(amounts), 25)) Triple(median(amounts), !within(amounts, median(amounts), 5), null) else return null
            isBill && within(amounts, median(amounts), 60) -> Triple(median(amounts), !within(amounts, median(amounts), 10), null)
            within(prior, usual, 15) -> {
                val changed = abs(last.amountMinor - usual) * 100 >= usual * 5 && abs(last.amountMinor - usual) >= 20_00
                Triple(last.amountMinor, !within(prior, usual, 3), if (changed) usual else null)
            }
            else -> return null
        }

        val expectedAt = last.at + median(gaps.map { it.toLong() }) * DAY_MS
        if (asOf - expectedAt > GIVE_UP_DAYS * DAY_MS || expectedAt - asOf > LOOK_AHEAD_DAYS * DAY_MS) return null
        val status = when {
            asOf - expectedAt > LATE_AFTER_DAYS * DAY_MS -> UpcomingStatus.LATE
            expectedAt - asOf <= DUE_SOON_DAYS * DAY_MS -> UpcomingStatus.DUE_SOON
            else -> UpcomingStatus.UPCOMING
        }
        return Upcoming(last.merchant, last.category, amount, expectedAt, income, status, variable, previous)
    }

    // ---- C + D: safe to spend and when a budget will be passed ---------------------------------------------

    /**
     * What can be spent each remaining day (today included) without passing [budgetMinor], after setting aside the
     * bills still due this month. Zero when nothing is left.
     */
    fun safePerDay(budgetMinor: Long, spentMinor: Long, billsDueMinor: Long, dayOfMonth: Int, daysInMonth: Int): Long {
        val daysLeft = (daysInMonth - dayOfMonth + 1).coerceAtLeast(1)
        return ((budgetMinor - spentMinor - billsDueMinor) / daysLeft).coerceAtLeast(0)
    }

    /** The day of the month the budget is passed at the current daily pace, or null if it is not (or already was). */
    fun breachDay(spentMinor: Long, budgetMinor: Long, dayOfMonth: Int, daysInMonth: Int): Int? {
        if (dayOfMonth < 5 || spentMinor <= 0 || budgetMinor <= 0 || spentMinor >= budgetMinor) return null
        val day = ceil(budgetMinor.toDouble() * dayOfMonth / spentMinor).toInt()
        return day.takeIf { it in (dayOfMonth + 1)..daysInMonth }
    }

    /** The categories with their own budget that will be passed before the month ends, soonest first. */
    fun categoryBreaches(spentByCategory: Map<String, Long>, budgets: Map<String, Long>, dayOfMonth: Int, daysInMonth: Int): List<CategoryBreach> =
        budgets.mapNotNull { (category, budget) ->
            breachDay(spentByCategory[category] ?: 0, budget, dayOfMonth, daysInMonth)?.let { CategoryBreach(category, it) }
        }.sortedBy { it.day }

    // ---- E: cash flow, fees, cash ---------------------------------------------------------------------------

    fun cashFlow(credits: List<Payment>, debits: List<Payment>) = CashFlow(credits.sumOf { it.amountMinor }, debits.sumOf { it.amountMinor })

    private val feeWords = Regex("""\b(fee|fees|charge|charges|charged|tax|fed|excise|sms alert|annual)\b""", RegexOption.IGNORE_CASE)

    /** The fallback name capture gives a debit whose message named no one. */
    const val UNNAMED_DEBIT = "Bank debit"
    const val CASH_WITHDRAWAL = "Cash withdrawal"

    /**
     * Small debits that name no payee ("Your A/c has been debited with PKR 5"), or that are called a fee or a charge.
     * Banks send these for transfer fees, SMS alerts, excise duty and card fees.
     */
    fun fees(debits: List<Payment>): Fees {
        val list = debits.filter { it.amountMinor <= 250_00 && (it.merchant == UNNAMED_DEBIT || feeWords.containsMatchIn(it.merchant)) }
        return Fees(list.size, list.sumOf { it.amountMinor })
    }

    fun cashUse(withdrawals: List<Payment>, cashSpending: List<Payment>) = CashUse(withdrawals.sumOf { it.amountMinor }, cashSpending.sumOf { it.amountMinor })

    // ---- F: unusual payments ----------------------------------------------------------------------------------

    /**
     * This month's payments far above the usual: at least 3 times the usual amount at that merchant (and Rs 1,000
     * more), or, for a merchant seen fewer than 3 times, at least 4 times the usual payment in its category and Rs 5,000
     * or more. Biggest jump first.
     */
    fun unusual(thisMonth: List<Payment>, history: List<Payment>): List<Unusual> =
        thisMonth.mapNotNull { p ->
            val before = history.filter { it.at < p.at }
            val atMerchant = before.filter { key(it.merchant) == key(p.merchant) }.map { it.amountMinor }
            if (atMerchant.size >= 3) {
                val usual = median(atMerchant)
                if (usual > 0 && p.amountMinor >= usual * 3 && p.amountMinor - usual >= 1_000_00) Unusual(p.merchant, p.amountMinor, usual, false, p.category) else null
            } else {
                val inCategory = p.category?.let { c -> before.filter { it.category == c }.map { it.amountMinor } }.orEmpty()
                if (inCategory.size < 5) return@mapNotNull null
                val usual = median(inCategory)
                if (usual > 0 && p.amountMinor >= usual * 4 && p.amountMinor >= 5_000_00) Unusual(p.merchant, p.amountMinor, usual, true, p.category) else null
            }
        }.sortedByDescending { it.amountMinor.toDouble() / it.usualMinor }
}
