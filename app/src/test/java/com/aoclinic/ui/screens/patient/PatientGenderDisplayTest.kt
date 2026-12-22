package com.aoclinic.ui.screens.patient

import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import org.junit.Assert.*
import org.junit.Test

class PatientGenderDisplayTest {

    @Test
    fun testGenderDisplayLabelLocalizationAndFallback() {
        assertEquals("Male", genderDisplayLabel("ذكر", EnglishStrings))
        assertEquals("ذكر", genderDisplayLabel("MALE", ArabicStrings))
        assertEquals("Female", genderDisplayLabel("أنثى", EnglishStrings))
        assertEquals("Female", genderDisplayLabel("انثي", EnglishStrings))
        assertEquals("أنثى", genderDisplayLabel("Female", ArabicStrings))
        assertNull(genderDisplayLabel("", EnglishStrings))
        assertNull(genderDisplayLabel("غير محدد", EnglishStrings))
    }
}
