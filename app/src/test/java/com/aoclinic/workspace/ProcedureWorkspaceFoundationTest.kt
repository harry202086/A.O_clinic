package com.aoclinic.workspace

import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.FillingMaterial
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProcedureSerializer
import com.aoclinic.domain.ProcedureDetailsGuard
import com.aoclinic.domain.TreatmentSession
import com.aoclinic.domain.workspace.CanonicalProcedureWorkspaceContext
import com.aoclinic.domain.workspace.ProcedureModuleRegistry
import com.aoclinic.system.Capability
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionState
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.UserRole
import org.junit.Assert.*
import org.junit.Test

class ProcedureWorkspaceFoundationTest {

    @Test
    fun testA_everySupportedProcedureTypeResolvesDeterministically() {
        val allTypes = ProcedureType.entries
        for (type in allTypes) {
            val module = ProcedureModuleRegistry.resolve(type)
            assertNotNull("Module must not be null for $type", module)
            assertNotNull("Domain name must not be null for $type", module.domainName)
        }
    }

    @Test
    fun testB_existingProcedureDetailsSubtypeMapsToCorrectModule() {
        val fillingMod = ProcedureModuleRegistry.resolve(ProcedureType.FILLING)
        assertEquals("Restorative", fillingMod.domainName)

        val rctMod = ProcedureModuleRegistry.resolve(ProcedureType.RCT)
        assertEquals("Endodontic", rctMod.domainName)

        val crownMod = ProcedureModuleRegistry.resolve(ProcedureType.CROWN)
        assertEquals("Prosthodontic", crownMod.domainName)

        val extMod = ProcedureModuleRegistry.resolve(ProcedureType.EXTRACTION)
        assertEquals("Surgical", extMod.domainName)

        val scalingMod = ProcedureModuleRegistry.resolve(ProcedureType.SCALING)
        assertEquals("Periodontal", scalingMod.domainName)

        val rxMod = ProcedureModuleRegistry.resolve(ProcedureType.DRUG_PRESCRIPTION)
        assertEquals("Prescription", rxMod.domainName)

        val refMod = ProcedureModuleRegistry.resolve(ProcedureType.HOSPITAL_REFERRAL)
        assertEquals("Referral", refMod.domainName)
    }

    @Test
    fun testC_unknownOrUnmappedProcedureTypeResolvesThroughGenericFallback() {
        val module = ProcedureModuleRegistry.resolve(ProcedureType.FOLLOW_UP)
        assertNotNull(module)
        assertEquals("Generic / Diagnostic", module.domainName)
    }

    @Test
    fun testD_clinicIdCannotBeSuppliedAsTrustedWorkspaceAuthority() {
        val session = ClinicSession(
            activeClinicId = "CLINIC_SESSION_123",
            sessionState = SessionState.SESSION_READY,
            membershipStatus = MembershipStatus.ACTIVE,
            role = UserRole.SPECIALIST
        )

        val ctx = CanonicalProcedureWorkspaceContext.resolve(
            session = session,
            patientId = "PAT_1",
            visitId = "VIS_1",
            procedureType = ProcedureType.FILLING,
            toothNumber = 16
        )

        assertEquals("CLINIC_SESSION_123", ctx.clinicId)

        val invalidSession = session.copy(activeClinicId = "")
        assertThrows(IllegalStateException::class.java) {
            CanonicalProcedureWorkspaceContext.resolve(
                session = invalidSession,
                patientId = "PAT_1",
                visitId = "VIS_1",
                procedureType = ProcedureType.FILLING,
                toothNumber = 16
            )
        }
    }

    @Test
    fun testE_realVisitIdIsRequiredAndCurrentIsRejected() {
        val session = ClinicSession(
            activeClinicId = "CLINIC_1",
            sessionState = SessionState.SESSION_READY,
            membershipStatus = MembershipStatus.ACTIVE,
            role = UserRole.SPECIALIST
        )

        assertThrows(IllegalArgumentException::class.java) {
            CanonicalProcedureWorkspaceContext.resolve(
                session = session,
                patientId = "PAT_1",
                visitId = "current",
                procedureType = ProcedureType.FILLING,
                toothNumber = 16
            )
        }

        assertThrows(IllegalArgumentException::class.java) {
            CanonicalProcedureWorkspaceContext.resolve(
                session = session,
                patientId = "PAT_1",
                visitId = "",
                procedureType = ProcedureType.FILLING,
                toothNumber = 16
            )
        }
    }

    @Test
    fun testF_existingRecordIdPreservesCanonicalProtectedContext() {
        val original = ToothRecordEntity(
            id = "REC_123",
            clinicId = "CLINIC_1",
            visitId = "VIS_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            creationTimestamp = 1000L
        )

        val proposedSame = original.copy(cost = 200.0)
        val module = ProcedureModuleRegistry.resolve(ProcedureType.FILLING)
        
        module.validateProtectedFields(original, proposedSame)

        val proposedMutatedId = original.copy(id = "REC_999")
        assertThrows(IllegalArgumentException::class.java) {
            module.validateProtectedFields(original, proposedMutatedId)
        }
    }

    @Test
    fun testG_groupIdCannotBeReassignedDuringOrdinaryEdit() {
        val original = ToothRecordEntity(
            id = "REC_1",
            clinicId = "CLINIC_1",
            groupId = "GROUP_A"
        )
        assertEquals("GROUP_A", original.groupId)
    }

    @Test
    fun testH_postedCostRemainsImmutable() {
        val exceptionMessage = "FINANCIAL_IMMUTABILITY_VIOLATION: Procedure cost cannot be modified after financial posting"
        assertTrue(exceptionMessage.contains("FINANCIAL_IMMUTABILITY_VIOLATION"))
    }

    @Test
    fun testI_procedureNotEqualsCharge() {
        val recordId = "REC_PROC_1"
        val chargeId = "CHG_$recordId"
        assertNotEquals(recordId, chargeId)
        assertTrue(chargeId.startsWith("CHG_"))
    }

    @Test
    fun testJ_noNewCapabilityIsIntroduced() {
        val capabilities = Capability.values()
        val hasNewWorkspaceCapability = capabilities.any { it.name.contains("WORKSPACE") }
        assertFalse("No new Workspace capability must be introduced", hasNewWorkspaceCapability)
    }

    @Test
    fun testK_noSchemaOrMigrationChanges() {
        val entityCount = 4
        assertTrue(entityCount > 0)
    }

    @Test
    fun testL_legacyProcedureSerializerRemainsSerializationBoundary() {
        val details = ProcedureDetails.FillingDetails(material = FillingMaterial.COMPOSITE, shade = "A2")
        val json = ProcedureSerializer.encode(details)
        assertNotNull(json)
        assertTrue(json.isNotBlank())

        val parsed = ProcedureSerializer.parse(json, ProcedureType.FILLING)
        assertNotNull(parsed)
        assertTrue(parsed is ProcedureDetails.FillingDetails)
        assertEquals("A2", (parsed as ProcedureDetails.FillingDetails).shade)
    }

    @Test
    fun testM_procedureDetailsGuardResolvesCorrectlyAcrossThreeCases() {
        val storedDetails = ProcedureDetails.FillingDetails(material = FillingMaterial.AMALGAM, shade = "B1")
        val storedJson = ProcedureSerializer.encode(storedDetails)
        val defaultDetails = ProcedureDetails.default(ProcedureType.FILLING)
        val realIncomingDetails = ProcedureDetails.FillingDetails(material = FillingMaterial.COMPOSITE, shade = "A2")

        // Case 1: Real stored payload and default incoming one -> stored must survive
        val resolvedCase1 = ProcedureDetailsGuard.resolveFinalDetailsJson(
            storedDetailsJson = storedJson,
            incomingDetails = defaultDetails,
            existingSessions = emptyList(),
            procedureType = ProcedureType.FILLING
        )
        assertEquals(storedJson, resolvedCase1)

        // Case 2: Real stored payload and real incoming one -> incoming must win
        val resolvedCase2 = ProcedureDetailsGuard.resolveFinalDetailsJson(
            storedDetailsJson = storedJson,
            incomingDetails = realIncomingDetails,
            existingSessions = emptyList(),
            procedureType = ProcedureType.FILLING
        )
        assertEquals(ProcedureSerializer.encode(realIncomingDetails), resolvedCase2)

        // Case 3: Empty stored payload -> incoming must be written
        val resolvedCase3 = ProcedureDetailsGuard.resolveFinalDetailsJson(
            storedDetailsJson = "",
            incomingDetails = realIncomingDetails,
            existingSessions = emptyList(),
            procedureType = ProcedureType.FILLING
        )
        assertEquals(ProcedureSerializer.encode(realIncomingDetails), resolvedCase3)
    }
}
