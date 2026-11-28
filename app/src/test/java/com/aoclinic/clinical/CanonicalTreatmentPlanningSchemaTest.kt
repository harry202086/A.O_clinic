package com.aoclinic.clinical

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class CanonicalTreatmentPlanningSchemaTest {

    @Test
    fun test1_TreatmentPlanPersistenceAndRelationships() {
        val plan = CanonicalTreatmentPlanEntity(
            id = "PLAN_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            treatmentCaseId = "CASE_1",
            status = TreatmentPlanStatus.DRAFT,
            title = "Comprehensive Rehabilitation",
            description = "Full mouth reconstruction",
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1",
            version = 1L
        )

        val group = CanonicalOptionGroupEntity(
            id = "GRP_1",
            clinicId = "CLINIC_A",
            planId = "PLAN_1",
            title = "Treatment Approach",
            selectionPolicy = SelectionPolicy.MUTUALLY_EXCLUSIVE,
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )

        val option = CanonicalPlanOptionEntity(
            id = "OPT_1",
            clinicId = "CLINIC_A",
            planId = "PLAN_1",
            optionGroupId = "GRP_1",
            title = "Implant-supported Option",
            sequence = 1,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )

        val phase = CanonicalPlanPhaseEntity(
            id = "PHS_1",
            clinicId = "CLINIC_A",
            planId = "PLAN_1",
            optionId = "OPT_1",
            title = "Phase 1 - Surgery",
            sequence = 1,
            status = TreatmentPlanStatus.DRAFT,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )

        val treatment = CanonicalPlannedTreatmentEntity(
            id = "TRT_1",
            clinicId = "CLINIC_A",
            patientId = "PAT_1",
            planId = "PLAN_1",
            optionId = "OPT_1",
            phaseId = "PHS_1",
            treatmentCaseId = "CASE_1",
            performedProcedureId = "REC_PERFORMED_1",
            plannedTreatmentType = "IMPLANT_PLACEMENT",
            status = PlannedTreatmentStatus.PLANNED,
            createdAt = 1000L,
            updatedAt = 1000L,
            createdBy = "DOC_1",
            updatedBy = "DOC_1"
        )

        assertEquals("PLAN_1", plan.id)
        assertEquals("CLINIC_A", plan.clinicId)
        assertEquals("PLAN_1", option.planId)
        assertEquals("GRP_1", option.optionGroupId)
        assertEquals("PLAN_1", group.planId)
        assertEquals(SelectionPolicy.MUTUALLY_EXCLUSIVE, group.selectionPolicy)
        assertEquals("OPT_1", phase.optionId)
        assertEquals("PHS_1", treatment.phaseId)
        assertEquals("OPT_1", treatment.optionId)
        assertEquals("REC_PERFORMED_1", treatment.performedProcedureId)
        assertEquals(PlannedTreatmentStatus.PLANNED, treatment.status)
        assertEquals(1L, plan.version)
    }
}
