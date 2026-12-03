package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class PhoneValidationTest {

    @Test
    fun testInvalidPhoneFormats() {
        // Reject 10 digits
        assertFalse(AOValidator.validatePhone("012345678").isValid)
        // Reject leading 02
        assertFalse(AOValidator.validatePhone("02123456789").isValid)
    }
}
