package com.example.hisaab.data.insights

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** How far back the spending chart looks. */
enum class PeriodKind(val label: String) { MONTH("Month"), HALF_YEAR("6 months"), YEAR("Year"), ALL("All"), CUSTOM("Custom") }

/** One bar of the chart: the spending from [start] up to, but not including, [end]. */
data class SpendBucket(
    val start: Long,
    val end: Long,
    /** Under the bar: "14", "Mar" or "2025". */
    val label: String,
    /** Spoken and shown when the bar is chosen: "14 Mar 2026", "March 2026" or "2025". */
    val name: String,
    val amountMinor: Long = 0,
)

/** A range of time and the bars it is split into. */
data class SpendPeriod(val title: String, val start: Long, val end: Long, val buckets: List<SpendBucket>)

/** Splits spending into days, months or years for the Insights chart. Pure, so it is tested without a phone. */
object SpendingPeriods {
    /** Beyond this many months, one bar stands for a year. */
    private const val MAX_MONTH_BARS = 24

    /**
     * [anchor] is any moment in the last month of the period (for Month, 6 months and Year; a year always runs January to
     * December). [from] is the earliest payment, used by All. [customFrom] and [customTo] are moments in the first and
     * last month of a custom range, in either order.
     */
    fun period(
        kind: PeriodKind,
        anchor: Long,
        now: Long,
        from: Long? = null,
        customFrom: Long = anchor,
        customTo: Long = anchor,
    ): SpendPeriod = when (kind) {
        PeriodKind.MONTH -> days(monthStart(anchor))
        PeriodKind.HALF_YEAR -> months(addMonths(monthStart(anchor), -5), monthStart(anchor))
        PeriodKind.YEAR -> {
            val january = Calendar.getInstance().apply { timeInMillis = monthStart(anchor); set(Calendar.MONTH, Calendar.JANUARY) }.timeInMillis
            months(january, addMonths(january, 11)).copy(title = format("yyyy", january))
        }
        PeriodKind.ALL -> {
            val first = monthStart(minOf(from ?: now, now))
            months(first, monthStart(now)).copy(title = "All time")
        }
        PeriodKind.CUSTOM -> {
            val a = monthStart(minOf(customFrom, customTo))
            val b = monthStart(maxOf(customFrom, customTo))
            if (a == b) days(a) else months(a, b)
        }
    }

    /** The anchor moved one period back (-1) or forward (+1). */
    fun step(kind: PeriodKind, anchor: Long, direction: Int): Long = addMonths(
        monthStart(anchor),
        direction * when (kind) { PeriodKind.HALF_YEAR -> 6; PeriodKind.YEAR -> 12; else -> 1 },
    )

    /** Whether there is a later period that has already begun. */
    fun canStepForward(period: SpendPeriod, now: Long) = period.end <= now

    /** Adds each payment to its bar. */
    fun fill(period: SpendPeriod, payments: List<Payment>): SpendPeriod = period.copy(
        buckets = period.buckets.map { b -> b.copy(amountMinor = payments.filter { it.at >= b.start && it.at < b.end }.sumOf { it.amountMinor }) },
    )

    private fun days(month: Long): SpendPeriod {
        val end = addMonths(month, 1)
        val buckets = ArrayList<SpendBucket>()
        var day = month
        while (day < end) {
            val next = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
            buckets += SpendBucket(day, next, format("d", day), format("d MMM yyyy", day))
            day = next
        }
        return SpendPeriod(format("MMMM yyyy", month), month, end, buckets)
    }

    private fun months(first: Long, last: Long): SpendPeriod {
        val end = addMonths(last, 1)
        val title = if (format("yyyy", first) == format("yyyy", last)) "${format("MMM", first)} to ${format("MMM yyyy", last)}"
        else "${format("MMM yyyy", first)} to ${format("MMM yyyy", last)}"
        val list = ArrayList<Long>()
        var m = first
        while (m < end) {
            list += m
            m = addMonths(m, 1)
        }
        if (list.size <= MAX_MONTH_BARS) {
            return SpendPeriod(title, first, end, list.map { SpendBucket(it, addMonths(it, 1), format("MMM", it), format("MMMM yyyy", it)) })
        }
        val years = list.groupBy { format("yyyy", it) }.map { (year, ms) -> SpendBucket(ms.first(), addMonths(ms.last(), 1), year, year) }
        return SpendPeriod(title, first, end, years)
    }

    fun monthStart(time: Long): Long = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun addMonths(time: Long, months: Int) = Calendar.getInstance().apply { timeInMillis = time; add(Calendar.MONTH, months) }.timeInMillis

    private fun format(pattern: String, time: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
}
