package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class SessionAuthorityTest {

    @Test
    fun testMissingMembershipFailsClosed() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.REVOKED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testActiveOwnerMembershipSucceeds() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(session.isAuthorized)
    }

    @Test
    fun testActiveSpecialistMembershipSucceeds() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.SPECIALIST,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(session.isAuthorized)
    }

    @Test
    fun testActiveAssistantMembershipSucceeds() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.ASSISTANT,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(session.isAuthorized)
    }

    @Test
    fun testRevokedMembershipFailsClosed() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.REVOKED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testSuspendedMembershipFailsClosed() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.SUSPENDED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testInvitedMembershipFailsClosed() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.INVITED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testResolvingStateNotAuthorized() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.RESOLVING_SESSION
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testSwitchingStateNotAuthorized() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SWITCHING_CLINIC
        )
        assertFalse(session.isAuthorized)
    }

    @Test
    fun testErrorStateNotAuthorized() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_ERROR
        )
        assertFalse(session.isAuthorized)
    }
}
