package com.example.hisaab.util

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Money helpers. Amounts are whole paisa (NFR6); floating point is never used. */
object Money {
    /**
     * 125050 -> "Rs 1,250.50"; 1842000 -> "Rs 18,420.00".
     *
     * Paisa are always shown so every amount in the app looks the same. With [showPaisa] off, whole-rupee
     * amounts drop the ".00" ("Rs 18,420"), but an amount that has paisa never hides them.
     */
    fun format(minor: Long, showPaisa: Boolean = true): String {
        val absolute = Math.abs(minor)
        val rupees = NumberFormat.getIntegerInstance(Locale.US).format(absolute / 100)
        val paisa = absolute % 100
        val text = if (showPaisa || paisa != 0L) "Rs $rupees.${paisa.toString().padStart(2, '0')}" else "Rs $rupees"
        return if (minor < 0) "-$text" else text
    }

    /** Turns what the user typed ("1,250.50") into paisa, or null if it is not a valid amount. */
    fun parseToMinor(input: String): Long? {
        val amount = input.replace(",", "").trim().toBigDecimalOrNull() ?: return null
        if (amount.signum() < 0 || amount.scale() > 2) return null
        return amount.multiply(BigDecimal(100)).longValueExact()
    }
}
