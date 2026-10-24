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
    fun formatCanHideZeroPaisaButNeverRealPaisa() {
        assertEquals("Rs 18,420", Money.format(1_842_000, showPaisa = false))
        assertEquals("Rs 1,250.50", Money.format(125_050, showPaisa = false))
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
