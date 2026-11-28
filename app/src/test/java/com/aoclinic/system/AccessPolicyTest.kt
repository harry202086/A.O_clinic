package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class AccessPolicyTest {

    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()

    @Test
    fun testUninitializedOrResolvingSessionDeniesAll() {
        val session = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.RESOLVING_SESSION
        )
        assertFalse(accessPolicy.can(Capability.PATIENT_VIEW, session))
        assertFalse(accessPolicy.can(Capability.STAFF_MANAGE, session))
    }

    @Test
    fun testOwnerCanAccessEverything() {
        val session = ClinicSession(
            uid = "owner_uid",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(accessPolicy.can(Capability.PATIENT_VIEW, session))
        assertTrue(accessPolicy.can(Capability.PATIENT_ARCHIVE, session))
        assertTrue(accessPolicy.can(Capability.LEDGER_VIEW, session))
        assertTrue(accessPolicy.can(Capability.EXPENSE_MANAGE, session))
        assertTrue(accessPolicy.can(Capability.STAFF_MANAGE, session))
        assertTrue(accessPolicy.can(Capability.AUDIT_VIEW, session))
        assertTrue(accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session))
        assertTrue(accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session))
    }

    @Test
    fun testSpecialistCapabilities() {
        val session = ClinicSession(
            uid = "spec_uid",
            activeClinicId = "clinic_A",
            role = UserRole.SPECIALIST,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(accessPolicy.can(Capability.PATIENT_VIEW, session))
        assertTrue(accessPolicy.can(Capability.DENTAL_CHART_EDIT, session))
        assertTrue(accessPolicy.can(Capability.VISIT_CREATE, session))
        assertTrue(accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session))
        assertTrue(accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session))
        
        // Restricted for specialists
        assertFalse(accessPolicy.can(Capability.PATIENT_ARCHIVE, session))
        assertFalse(accessPolicy.can(Capability.LEDGER_VIEW, session))
        assertFalse(accessPolicy.can(Capability.EXPENSE_MANAGE, session))
        assertFalse(accessPolicy.can(Capability.STAFF_MANAGE, session))
        assertFalse(accessPolicy.can(Capability.AUDIT_VIEW, session))
    }

    @Test
    fun testAssistantCapabilities() {
        val session = ClinicSession(
            uid = "assist_uid",
            activeClinicId = "clinic_A",
            role = UserRole.ASSISTANT,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertTrue(accessPolicy.can(Capability.PATIENT_VIEW, session))
        assertTrue(accessPolicy.can(Capability.APPOINTMENT_CREATE, session))
        assertTrue(accessPolicy.can(Capability.PAYMENT_RECORD, session))
        
        // Restricted for assistants
        assertFalse(accessPolicy.can(Capability.DENTAL_CHART_EDIT, session))
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session))
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session))
        assertFalse(accessPolicy.can(Capability.LEDGER_VIEW, session))
        assertFalse(accessPolicy.can(Capability.STAFF_MANAGE, session))
    }

    @Test
    fun testReceptionAndNoneRolesDeniedTreatmentCaseCapabilities() {
        val receptionSession = ClinicSession(
            uid = "recep_uid",
            activeClinicId = "clinic_A",
            role = UserRole.RECEPTION,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_VIEW, receptionSession))
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_EDIT, receptionSession))

        val noneSession = ClinicSession(
            uid = "none_uid",
            activeClinicId = "clinic_A",
            role = UserRole.NONE,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_VIEW, noneSession))
        assertFalse(accessPolicy.can(Capability.TREATMENT_CASE_EDIT, noneSession))
    }

    @Test
    fun testSuspendedOrRevokedMembershipDeniesAll() {
        val suspendedSession = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.SUSPENDED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(accessPolicy.can(Capability.PATIENT_VIEW, suspendedSession))

        val revokedSession = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.REVOKED,
            sessionState = SessionState.SESSION_READY
        )
        assertFalse(accessPolicy.can(Capability.PATIENT_VIEW, revokedSession))
    }
}
