package com.example.hisaab

import com.example.hisaab.util.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun formatAlwaysShowsPaisaByDefault() {
        assertEquals("Rs 18,420.00", Money.format(1_842_000))
        assertEquals("Rs 1,250.50", Money.format(125_050))
        assertEquals("Rs 0.00", Money.format(0))
        assertEquals("Rs 0.05", Money.format(5))
    }

    @Test
    fun formatWithoutPaisaIsWholeRupeesOnly() {
        assertEquals("Rs 18,420", Money.format(1_842_000, showPaisa = false))
        assertEquals("Rs 1,251", Money.format(125_050, showPaisa = false))
        assertEquals("Rs 1,249", Money.format(124_949, showPaisa = false))
        assertEquals("Rs 1,250", Money.format(124_950, showPaisa = false))
        assertEquals("Rs 0", Money.format(49, showPaisa = false))
    }

    @Test
    fun formatFollowsTheDisplaySettingByDefault() {
        Money.displayPaisa = false
        try {
            assertEquals("Rs 1,251", Money.format(125_050))
        } finally {
            Money.displayPaisa = true
        }
    }

    @Test
    fun editBoxTextIsAlwaysExact() {
        assertEquals("1250.5", Money.toInput(125_050))
        assertEquals("450", Money.toInput(45_000))
        assertEquals("0.05", Money.toInput(5))
    }

    @Test
    fun formatNegative() {
        assertEquals("-Rs 450.00", Money.format(-45_000))
    }

    @Test
    fun parseHandlesCommasAndDecimals() {
        assertEquals(125_050L, Money.parseToMinor("1,250.50"))
        assertEquals(45_000L, Money.parseToMinor(" 450 "))
    }

    @Test
    fun parseRejectsInvalidInput() {
        assertNull(Money.parseToMinor(""))
        assertNull(Money.parseToMinor("abc"))
        assertNull(Money.parseToMinor("-5"))
        assertNull(Money.parseToMinor("1.234"))
    }
}
