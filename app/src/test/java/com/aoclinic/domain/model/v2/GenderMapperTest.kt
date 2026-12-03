package com.aoclinic.domain.model.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class GenderMapperTest {

    @Test
    fun testArabicFemale() {
        assertEquals(PatientGender.FEMALE, genderFromStored("أنثى"))
    }

    @Test
    fun testTitleCaseFemale() {
        assertEquals(PatientGender.FEMALE, genderFromStored("Female"))
    }

    @Test
    fun testUppercaseFemale() {
        assertEquals(PatientGender.FEMALE, genderFromStored("FEMALE"))
    }

    @Test
    fun testArabicMale() {
        assertEquals(PatientGender.MALE, genderFromStored("ذكر"))
    }
}
