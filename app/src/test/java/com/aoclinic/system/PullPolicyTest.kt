package com.aoclinic.system

import com.aoclinic.data.db.CanonicalPlannedTreatmentEntity
import com.aoclinic.domain.PlannedTreatmentStatus
import org.junit.Assert.*
import org.junit.Test

class PullPolicyTest {

    @Test
    fun testApplyToothState() {
        assertTrue(PullPolicy.applyToothState(null, 100L))
        assertTrue(PullPolicy.applyToothState(50L, 100L))
        assertFalse(PullPolicy.applyToothState(100L, 100L))
        assertFalse(PullPolicy.applyToothState(150L, 100L))
    }

    @Test
    fun testApplyFact() {
        assertTrue(PullPolicy.applyFact(null, 2L))
        assertTrue(PullPolicy.applyFact(1L, 2L))
        assertFalse(PullPolicy.applyFact(2L, 2L))
        assertFalse(PullPolicy.applyFact(3L, 2L))
    }

    @Test
    fun testPlannedTreatmentAction() {
        val remoteExecuted = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.EXECUTED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 1L
        )
        val localExecuted = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.EXECUTED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 1L
        )
        val remotePlannedNewer = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 2L
        )
        val localVersion2 = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 2L
        )
        val remoteVersion1 = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.READY,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 1L
        )
        val localPlanned1 = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 1L
        )
        val remotePlanned2 = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 2L
        )
        val remoteExecutedInvalid = CanonicalPlannedTreatmentEntity(
            id = "t1",
            clinicId = "c1",
            patientId = "p1",
            planId = "pl1",
            plannedTreatmentType = "PROCEDURE",
            status = PlannedTreatmentStatus.EXECUTED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "doc1",
            updatedBy = "doc1",
            version = 2L
        )

        // 1. null local + EXECUTED -> APPLY
        assertEquals(PullAction.APPLY, PullPolicy.plannedTreatmentAction(null, remoteExecuted))

        // 2. local EXECUTED + remote PLANNED newer -> SKIP
        assertEquals(PullAction.SKIP, PullPolicy.plannedTreatmentAction(localExecuted, remotePlannedNewer))

        // 3. local EXECUTED + same version -> SKIP
        assertEquals(PullAction.SKIP, PullPolicy.plannedTreatmentAction(localExecuted, localExecuted))

        // 4. older remote -> SKIP
        assertEquals(PullAction.SKIP, PullPolicy.plannedTreatmentAction(localVersion2, remoteVersion1))

        // 5. same status newer -> APPLY
        assertEquals(PullAction.APPLY, PullPolicy.plannedTreatmentAction(localPlanned1, remotePlanned2))

        // 6. invalid transition -> SKIP
        assertEquals(PullAction.SKIP, PullPolicy.plannedTreatmentAction(localPlanned1, remoteExecutedInvalid))
    }
}
