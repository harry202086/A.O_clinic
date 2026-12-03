package com.aoclinic.ui

import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.formatCount
import com.aoclinic.ui.theme.v2.formatMoney
import com.aoclinic.ui.theme.v2.parseWholeAmount
import com.aoclinic.ui.theme.v2.resolveIsArabic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberFmtAndPrefsTest {

    @Test
    fun testFormatMoneyArabic() {
        assertEquals("٢٬٤٠٠", formatMoney(2400L, true))
    }

    @Test
    fun testFormatMoneyEnglish() {
        assertEquals("2,400", formatMoney(2400L, false))
    }

    @Test
    fun testFormatCountArabic() {
        assertEquals("٦", formatCount(6, true))
    }

    @Test
    fun testParseWholeAmountArabicDigits() {
        assertEquals(500L, parseWholeAmount("٥٠٠"))
    }

    @Test
    fun testParseWholeAmountArabicDigitsWithSeparator() {
        assertEquals(1200L, parseWholeAmount("١٬٢٠٠"))
    }

    @Test
    fun testParseWholeAmountMixedDigits() {
        assertEquals(120L, parseWholeAmount("١2٠"))
    }

    @Test
    fun testParseWholeAmountInvalidInputs() {
        assertNull(parseWholeAmount("12.5"))
        assertNull(parseWholeAmount("abc"))
        assertNull(parseWholeAmount(""))
    }

    @Test
    fun testResolveIsArabicSystem() {
        assertTrue(resolveIsArabic(AppLanguage.SYSTEM, "ar"))
        assertFalse(resolveIsArabic(AppLanguage.SYSTEM, "en"))
    }

    @Test
    fun testResolveIsArabicExplicit() {
        assertFalse(resolveIsArabic(AppLanguage.EN, "ar"))
        assertTrue(resolveIsArabic(AppLanguage.AR, "en"))
    }
}
