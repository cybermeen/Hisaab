package com.example.hisaab.data.insights

import com.example.hisaab.data.model.Categories

/** One row of a capped category list. [grouped] is true for the "Other" row when it also holds smaller categories. */
data class CappedCategory(val name: String, val amountMinor: Long, val grouped: Boolean)

/**
 * The dashboard shows at most five categories plus Other before a tap is needed (IR11, Miller 7 plus or minus 2).
 * Uncategorised spending counts as Other; categories with nothing spent (or more refunded than spent) are left out.
 */
object CategoryCap {
    const val MAX_NAMED = 5

    fun cap(totals: List<Pair<String?, Long>>, maxNamed: Int = MAX_NAMED): List<CappedCategory> {
        val byName = totals.groupBy { it.first ?: Categories.OTHER }
            .mapValues { (_, rows) -> rows.sumOf { it.second } }
            .filterValues { it > 0 }
        val named = byName.filterKeys { it != Categories.OTHER }.entries.sortedByDescending { it.value }
        val shown = named.take(maxNamed).map { CappedCategory(it.key, it.value, false) }
        val rest = named.drop(maxNamed)
        val otherAmount = (byName[Categories.OTHER] ?: 0L) + rest.sumOf { it.value }
        val other = if (otherAmount > 0) listOf(CappedCategory(Categories.OTHER, otherAmount, rest.isNotEmpty())) else emptyList()
        return shown + other
    }
}
