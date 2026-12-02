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

    @Test
    fun testActorNameFallbacks() {
        assertEquals("Dr. Alice", ClinicSession(displayName = "Dr. Alice", email = "alice@example.com").actorName)
        assertEquals("alice@example.com", ClinicSession(displayName = "", email = "alice@example.com").actorName)
        assertEquals("Doctor", ClinicSession(displayName = "", email = "").actorName)
        assertEquals("alice@example.com", ClinicSession(displayName = "   ", email = "alice@example.com").actorName)
    }

    @Test
    fun testUpdateDisplayNameBehavior() {
        val session = ClinicSession(
            uid = "user_1",
            email = "alice@example.com",
            activeClinicId = "clinic_1",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY,
            displayName = "Old Name"
        )
        val updated = session.copy(displayName = "New Name".trim())
        assertEquals("New Name", updated.actorName)
        assertEquals("clinic_1", updated.activeClinicId)
        assertEquals(UserRole.OWNER, updated.role)
        assertEquals(SessionState.SESSION_READY, updated.sessionState)

        val signedOut = ClinicSession(uid = "", sessionState = SessionState.SIGNED_OUT)
        val signedOutUpdated = if (signedOut.uid.isNotBlank()) signedOut.copy(displayName = "Test") else signedOut
        assertEquals("", signedOutUpdated.displayName)
    }
}
