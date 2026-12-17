package com.aoclinic.ui.theme

import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LocalizationAndProcedureStringsTest {

    @Test
    fun testArabicMultiUnitFormatStringFormatting() {
        val formatGroup = ArabicStrings.chartGroup.multi_unit_format
        val resultGroup = String.format(Locale.forLanguageTag("ar"), formatGroup, 3, "Bridge", "12, 13, 14")
        assertNotNull(resultGroup)
        assertFalse("Arabic chartGroup.multi_unit_format should not be blank", resultGroup.isBlank())
        assertTrue("Arabic format result should contain teeth numbers", resultGroup.contains("12, 13, 14"))

        val formatTopLevel = ArabicStrings.multi_unit_format
        val resultTopLevel = String.format(Locale.forLanguageTag("ar"), formatTopLevel, 3, "Bridge", "12, 13, 14")
        assertNotNull(resultTopLevel)
        assertFalse("Arabic multi_unit_format top-level getter should not be blank", resultTopLevel.isBlank())
    }

    @Test
    fun testEnglishMultiUnitFormatStringFormatting() {
        val format = EnglishStrings.chartGroup.multi_unit_format
        val result = String.format(Locale.US, format, 3, "Bridge", "12, 13, 14")
        assertNotNull(result)
        assertFalse("English multi_unit_format should not be blank", result.isBlank())
        assertTrue("English format result should contain teeth numbers", result.contains("12, 13, 14"))
    }

    @Test
    fun testAllProcedureTypesHaveNonBlankLocalizedStrings() {
        ProcedureType.entries.forEach { type ->
            val enName = getLocalizedProcedureName(type, EnglishStrings.chartGroup)
            val arName = getLocalizedProcedureName(type, ArabicStrings.chartGroup)
            assertNotNull("English name for $type should not be null", enName)
            assertFalse("English name for $type should not be blank", enName.isBlank())
            assertNotNull("Arabic name for $type should not be null", arName)
            assertFalse("Arabic name for $type should not be blank", arName.isBlank())
        }
    }
}
