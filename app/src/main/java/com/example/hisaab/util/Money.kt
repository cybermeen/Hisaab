package com.example.hisaab.util

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** Money helpers. Amounts are whole paisa (NFR6); floating point is never used. */
object Money {
    /**
     * Whether amounts are drawn with paisa. It mirrors the "Show paisa" setting so text built outside Compose
     * (toasts, insights) follows it too. Storage is never affected.
     */
    @Volatile
    var displayPaisa: Boolean = true

    /**
     * With paisa: 125050 -> "Rs 1,250.50", 1842000 -> "Rs 18,420.00".
     * Without: whole rupees only, rounded half up, so 125050 -> "Rs 1,251" and 1842000 -> "Rs 18,420".
     */
    fun format(minor: Long, showPaisa: Boolean = displayPaisa): String {
        val absolute = Math.abs(minor)
        val text = if (showPaisa) {
            "Rs ${grouped(absolute / 100)}.${(absolute % 100).toString().padStart(2, '0')}"
        } else {
            "Rs ${grouped((absolute + 50) / 100)}"
        }
        return if (minor < 0) "-$text" else text
    }

    /** What an amount looks like in an edit box: "1250.5", "450". Always exact, whatever the display setting. */
    fun toInput(minor: Long): String {
        val paisa = minor % 100
        return if (paisa == 0L) (minor / 100).toString() else "${minor / 100}.${paisa.toString().padStart(2, '0').trimEnd('0')}"
    }

    private fun grouped(rupees: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(rupees)

    /** Turns what the user typed ("1,250.50") into paisa, or null if it is not a valid amount. */
    fun parseToMinor(input: String): Long? {
        val amount = input.replace(",", "").trim().toBigDecimalOrNull() ?: return null
        if (amount.signum() < 0 || amount.scale() > 2) return null
        return amount.multiply(BigDecimal(100)).longValueExact()
    }
}
