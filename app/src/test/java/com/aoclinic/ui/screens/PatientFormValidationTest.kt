package com.aoclinic.ui.screens

import org.junit.Assert.*
import org.junit.Test

class PatientFormValidationTest {

    @Test
    fun testBlankAgeRejected() {
        val result = validatePatientForm("John Doe", "", "01234567890", "123 Main St")
        assertFalse(result.isValid)
        assertNotNull(result.ageError)
    }

    @Test
    fun testBlankAddressRejected() {
        val result = validatePatientForm("John Doe", "30", "01234567890", "")
        assertFalse(result.isValid)
        assertNotNull(result.addressError)
    }
}
