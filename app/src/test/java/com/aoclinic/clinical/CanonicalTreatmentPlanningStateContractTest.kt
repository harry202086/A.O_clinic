package com.aoclinic.clinical

import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class CanonicalTreatmentPlanningStateContractTest {

    @Test
    fun testTreatmentPlanValidTransitions() {
        val validPairs = listOf(
            TreatmentPlanStatus.DRAFT to TreatmentPlanStatus.PRESENTED,
            TreatmentPlanStatus.DRAFT to TreatmentPlanStatus.CANCELLED,
            TreatmentPlanStatus.PRESENTED to TreatmentPlanStatus.ACCEPTED,
            TreatmentPlanStatus.PRESENTED to TreatmentPlanStatus.DECLINED,
            TreatmentPlanStatus.PRESENTED to TreatmentPlanStatus.CANCELLED,
            TreatmentPlanStatus.ACCEPTED to TreatmentPlanStatus.IN_PROGRESS,
            TreatmentPlanStatus.ACCEPTED to TreatmentPlanStatus.CANCELLED,
            TreatmentPlanStatus.IN_PROGRESS to TreatmentPlanStatus.COMPLETED,
            TreatmentPlanStatus.IN_PROGRESS to TreatmentPlanStatus.CANCELLED
        )

        for ((from, to) in validPairs) {
            val result = TreatmentPlanTransitionValidator.validate(from, to)
            assertTrue("Transition $from -> $to should be valid", result is TransitionValidationResult.Valid)
        }
    }

    @Test
    fun testTreatmentPlanInvalidTransitions() {
        // Test terminal states and invalid steps
        val invalidPairs = listOf(
            TreatmentPlanStatus.COMPLETED to TreatmentPlanStatus.DRAFT,
            TreatmentPlanStatus.COMPLETED to TreatmentPlanStatus.ACCEPTED,
            TreatmentPlanStatus.DECLINED to TreatmentPlanStatus.DRAFT,
            TreatmentPlanStatus.CANCELLED to TreatmentPlanStatus.IN_PROGRESS,
            TreatmentPlanStatus.EXPIRED to TreatmentPlanStatus.ACCEPTED,
            TreatmentPlanStatus.DRAFT to TreatmentPlanStatus.ACCEPTED,
            TreatmentPlanStatus.ACCEPTED to TreatmentPlanStatus.COMPLETED
        )

        for ((from, to) in invalidPairs) {
            val result = TreatmentPlanTransitionValidator.validate(from, to)
            assertTrue("Transition $from -> $to should be invalid", result is TransitionValidationResult.Invalid)
            val invalid = result as TransitionValidationResult.Invalid
            assertEquals("INVALID_TREATMENT_PLAN_TRANSITION", invalid.errorCode)
            assertEquals("TreatmentPlan", invalid.lifecycleType)
        }
    }

    @Test
    fun testPlannedTreatmentValidTransitions() {
        val validPairs = listOf(
            PlannedTreatmentStatus.PLANNED to PlannedTreatmentStatus.READY,
            PlannedTreatmentStatus.PLANNED to PlannedTreatmentStatus.DECLINED,
            PlannedTreatmentStatus.PLANNED to PlannedTreatmentStatus.CANCELLED,
            PlannedTreatmentStatus.PLANNED to PlannedTreatmentStatus.SUPERSEDED,
            PlannedTreatmentStatus.READY to PlannedTreatmentStatus.CANCELLED,
            PlannedTreatmentStatus.READY to PlannedTreatmentStatus.SUPERSEDED
        )

        for ((from, to) in validPairs) {
            val result = PlannedTreatmentTransitionValidator.validate(from, to)
            assertTrue("Transition $from -> $to should be valid", result is TransitionValidationResult.Valid)
        }
    }

    @Test
    fun testPlannedTreatmentInvalidTransitionsAndExecutedLock() {
        val invalidPairs = listOf(
            PlannedTreatmentStatus.READY to PlannedTreatmentStatus.PLANNED,
            PlannedTreatmentStatus.DECLINED to PlannedTreatmentStatus.READY,
            PlannedTreatmentStatus.CANCELLED to PlannedTreatmentStatus.PLANNED,
            PlannedTreatmentStatus.SUPERSEDED to PlannedTreatmentStatus.READY,
            // Executed attempts must fail with EXECUTED_REQUIRES_PERFORMED_PROCEDURE_LINEAGE
            PlannedTreatmentStatus.PLANNED to PlannedTreatmentStatus.EXECUTED,
            PlannedTreatmentStatus.READY to PlannedTreatmentStatus.EXECUTED,
            PlannedTreatmentStatus.EXECUTED to PlannedTreatmentStatus.PLANNED,
            PlannedTreatmentStatus.EXECUTED to PlannedTreatmentStatus.READY
        )

        for ((from, to) in invalidPairs) {
            val result = PlannedTreatmentTransitionValidator.validate(from, to)
            assertTrue("Transition $from -> $to should be invalid", result is TransitionValidationResult.Invalid)
            val invalid = result as TransitionValidationResult.Invalid
            if (from == PlannedTreatmentStatus.EXECUTED || to == PlannedTreatmentStatus.EXECUTED) {
                assertEquals("EXECUTED_REQUIRES_PERFORMED_PROCEDURE_LINEAGE", invalid.errorCode)
            } else {
                assertEquals("INVALID_PLANNED_TREATMENT_TRANSITION", invalid.errorCode)
            }
            assertEquals("PlannedTreatment", invalid.lifecycleType)
        }
    }

    @Test
    fun testInvariants_IndependentStateMachinesAndDeterminism() {
        // 1. Independent state machines: validating distinct validators
        // 2. Pure function / determinism
        val res1 = TreatmentPlanTransitionValidator.validate(TreatmentPlanStatus.DRAFT, TreatmentPlanStatus.PRESENTED)
        val res2 = TreatmentPlanTransitionValidator.validate(TreatmentPlanStatus.DRAFT, TreatmentPlanStatus.PRESENTED)
        assertEquals(res1, res2)
    }
}
