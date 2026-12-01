package com.aoclinic.financial

import com.aoclinic.domain.MoneyFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class MoneyFormatTest {

    @Test
    fun testFormatPiastres() {
        assertEquals("0", MoneyFormat.format(0))
        assertEquals("0.05", MoneyFormat.format(5))
        assertEquals("0.99", MoneyFormat.format(99))
        assertEquals("1", MoneyFormat.format(100))
        assertEquals("5", MoneyFormat.format(500))
        assertEquals("12.34", MoneyFormat.format(1234))
        assertEquals("1234", MoneyFormat.format(123400))
        assertEquals("10000", MoneyFormat.format(1000000))
        assertEquals("-10", MoneyFormat.format(-1000))
        assertEquals("-10.50", MoneyFormat.format(-1050))
        assertEquals("-0.05", MoneyFormat.format(-5))
    }

    @Test
    fun testFormatPounds() {
        assertEquals("100", MoneyFormat.formatPounds(100.0))
        assertEquals("12.34", MoneyFormat.formatPounds(12.34))
        assertEquals("0.30", MoneyFormat.formatPounds(0.30000000000000004))
        assertEquals("-0.50", MoneyFormat.formatPounds(-0.5))
        assertEquals("0", MoneyFormat.formatPounds(0.0))
    }

    @Test
    fun testFormatLocaleOverload() {
        assertEquals("1,234.50", MoneyFormat.format(123450, Locale.US))
        assertEquals("1,234", MoneyFormat.format(123400, Locale.US))
        assertEquals("-10.50", MoneyFormat.format(-1050, Locale.US))
        assertEquals("1234.50", MoneyFormat.format(123450, Locale.US, grouping = false))
        assertEquals("0.05", MoneyFormat.format(5, Locale.US))
    }
}
