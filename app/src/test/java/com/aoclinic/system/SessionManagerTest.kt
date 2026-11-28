package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class SessionManagerTest {

    @Test
    fun testSessionInvariants() {
        // 1. Unauthorized session state when not ACTIVE
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.SUSPENDED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(session.isAuthorized)

        // 2. Authorized session state when ACTIVE and SESSION_READY
        val validSession = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(validSession.isAuthorized)

        // 3. Unresolved empty clinicId fails authorization
        val emptyClinicSession = ClinicSession(
            uid = "user_1",
            activeClinicId = "",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(emptyClinicSession.isAuthorized)
    }
}
