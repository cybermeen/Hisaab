package com.example.hisaab.util

import java.util.Calendar

/** A calendar month as a half-open time range: [start, end). */
data class MonthRange(val key: String, val start: Long, val end: Long)

object Months {
    /** [month] is 0-based, like [Calendar.MONTH]. [key] looks like "2026-10". */
    fun range(year: Int, month: Int): MonthRange {
        val start = Calendar.getInstance().apply {
            clear()
            set(year, month, 1)
        }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return MonthRange("%04d-%02d".format(year, month + 1), start.timeInMillis, end.timeInMillis)
    }

    fun containing(timeMillis: Long): MonthRange {
        val c = Calendar.getInstance().apply { timeInMillis = timeMillis }
        return range(c.get(Calendar.YEAR), c.get(Calendar.MONTH))
    }
}
