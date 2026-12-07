package com.aoclinic.system

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DisplayDoctorAndActorNameTest {

    @Test
    fun testDisplayDoctorMapping() {
        val session = ClinicSession(email = "doctor@clinic.com", displayName = "Dr. Smith")

        assertEquals("N/A", displayDoctor(null, session))
        assertEquals("N/A", displayDoctor("", session))
        assertEquals("N/A", displayDoctor("   ", session))
        assertEquals("Dr. Smith", displayDoctor("DOCTOR@CLINIC.COM", session))
        assertEquals("other@clinic.com", displayDoctor("other@clinic.com", session))
        assertEquals("Dr. House", displayDoctor("Dr. House", session))

        val sessionNoName = ClinicSession(email = "doctor@clinic.com", displayName = "")
        assertEquals("doctor@clinic.com", displayDoctor("doctor@clinic.com", sessionNoName))
    }
}
