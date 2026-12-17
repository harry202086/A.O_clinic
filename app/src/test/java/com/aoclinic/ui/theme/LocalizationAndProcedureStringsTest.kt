package com.aoclinic.ui.theme

import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.getLocalizedProcedureName
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Locale

class LocalizationAndProcedureStringsTest {

    @Test
    fun testArabicMultiUnitFormatStringFormatting() {
        val format = ArabicStrings.chartGroup.multi_unit_format
        val result = String.format(Locale.getDefault(), format, 3, "Bridge", "12, 13, 14")
        assertNotNull(result)
        assertFalse(result.isBlank())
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
