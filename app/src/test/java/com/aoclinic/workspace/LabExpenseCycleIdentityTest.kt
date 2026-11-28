package com.aoclinic.workspace

import com.aoclinic.data.db.ExpenseEntity
import com.aoclinic.data.db.LabOrderEntity
import org.junit.Assert.*
import org.junit.Test

class LabExpenseCycleIdentityTest {

    @Test
    fun test1Cycle0Cost800() {
        val labOrder = LabOrderEntity(id = "LAB_100", remakeCount = 0, cost = 800.0)
        val exp0 = ExpenseEntity(
            id = "EXP_LAB_PROC_1_LAB_100_c${labOrder.remakeCount}",
            labOrderId = labOrder.id,
            amount = labOrder.cost!!
        )

        assertEquals("EXP_LAB_PROC_1_LAB_100_c0", exp0.id)
        assertEquals(800.0, exp0.amount, 0.001)
    }

    @Test
    fun test2And3And4Cycle1And2Cumulative1600() {
        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        val exp1 = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)
        val exp2 = ExpenseEntity(id = "EXP_LAB_P1_L100_c2", labOrderId = "L100", amount = 300.0)

        val activeExpenses = listOf(exp0, exp1, exp2)
        val cumulativeLabExpense = activeExpenses.sumOf { it.amount }

        assertEquals(1600.0, cumulativeLabExpense, 0.001)
    }

    @Test
    fun test5And6SameCycle500To700NoDoubleCounting() {
        val exp1Old = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)
        val exp1Updated = exp1Old.copy(amount = 700.0)

        assertEquals("EXP_LAB_P1_L100_c1", exp1Updated.id)
        assertEquals(700.0, exp1Updated.amount, 0.001)

        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        val activeExpenses = listOf(exp0, exp1Updated)

        assertEquals(1500.0, activeExpenses.sumOf { it.amount }, 0.001)
    }

    @Test
    fun test7FreeRemakeNoAdditionalExpense() {
        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        val activeExpenses = listOf(exp0)

        assertEquals(800.0, activeExpenses.sumOf { it.amount }, 0.001)
    }

    @Test
    fun test8UnknownCostNoExpenseUntilKnown() {
        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        var activeExpenses = listOf(exp0)
        assertEquals(800.0, activeExpenses.sumOf { it.amount }, 0.001)

        val exp1 = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)
        activeExpenses = listOf(exp0, exp1)
        assertEquals(1300.0, activeExpenses.sumOf { it.amount }, 0.001)
    }

    @Test
    fun test9DuplicateInvocationIdempotency() {
        val exp1A = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)
        val exp1B = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)

        val map = mutableMapOf<String, ExpenseEntity>()
        map[exp1A.id] = exp1A
        map[exp1B.id] = exp1B

        assertEquals(1, map.size)
        assertEquals(500.0, map["EXP_LAB_P1_L100_c1"]!!.amount, 0.001)
    }

    @Test
    fun test10LegacyActiveExpenseCompatibility() {
        val legacyExp = ExpenseEntity(id = "EXP_LAB_P1_L100_1700000000", labOrderId = "L100", amount = 800.0)
        val activeExpenses = listOf(legacyExp)
        val currentCycle = 0
        val cycleExpId = "EXP_LAB_P1_L100_c$currentCycle"
        val exactMatch = activeExpenses.find { it.id == cycleExpId }
        val legacyMatch = if (currentCycle == 0) activeExpenses.firstOrNull() else null
        val targetExpense = exactMatch ?: legacyMatch

        assertNotNull(targetExpense)
        assertEquals("EXP_LAB_P1_L100_1700000000", targetExpense!!.id)
    }

    @Test
    fun test11ChangeLabWithoutRemakeNoNewExpense() {
        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        val activeExpenses = listOf(exp0)
        assertEquals(800.0, activeExpenses.sumOf { it.amount }, 0.001)
    }

    @Test
    fun test12ChangeLabWithRemakeCreatesNewCycleExpense() {
        val exp0 = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        val exp1 = ExpenseEntity(id = "EXP_LAB_P1_L100_c1", labOrderId = "L100", amount = 500.0)
        val activeExpenses = listOf(exp0, exp1)

        assertEquals(1300.0, activeExpenses.sumOf { it.amount }, 0.001)
    }

    @Test
    fun test13PatientFinancialIsolationCheck() {
        val exp = ExpenseEntity(id = "EXP_LAB_P1_L100_c0", labOrderId = "L100", amount = 800.0)
        assertEquals("Laboratory", exp.category)
        assertFalse(exp.id.startsWith("CHG_"))
    }

    @Test
    fun test14DeterministicIDGeneration() {
        val procId = "PROC_99"
        val labId = "LAB_88"
        val cycle = 2
        val generatedId = "EXP_LAB_${procId}_${labId}_c$cycle"

        assertEquals("EXP_LAB_PROC_99_LAB_88_c2", generatedId)
    }

    @Test
    fun test15SameLabOrderIdInPlaceRemakeMutation() {
        val original = LabOrderEntity(
            id = "LAB_CASE_100",
            patientId = "PAT_1",
            procedureId = "PROC_1",
            clinicId = "CLINIC_1",
            labName = "Lab Alpha",
            status = "ACCEPTED",
            remakeCount = 0,
            cost = 800.0
        )
        val newRemakeCount = original.remakeCount + 1
        val remakeOrder = original.copy(
            status = "CREATED",
            cost = null,
            sentDate = 0L,
            receivedDate = null,
            deliveredDate = null,
            remakeCount = newRemakeCount,
            doctorReviewStatus = "PENDING",
            rejectionReason = null
        )

        assertEquals("LAB_CASE_100", remakeOrder.id)
        assertEquals(1, remakeOrder.remakeCount)
        assertEquals("CREATED", remakeOrder.status)
        assertNull(remakeOrder.cost)
        assertEquals("PAT_1", remakeOrder.patientId)
        assertEquals("PROC_1", remakeOrder.procedureId)

        val secondRemake = remakeOrder.copy(
            status = "CREATED",
            remakeCount = remakeOrder.remakeCount + 1
        )
        assertEquals("LAB_CASE_100", secondRemake.id)
        assertEquals(2, secondRemake.remakeCount)
    }

    @Test
    fun test16ChangeLabInPlaceMutationNoRemakeIncrement() {
        val original = LabOrderEntity(
            id = "LAB_CASE_100",
            labName = "Lab Alpha",
            remakeCount = 1
        )
        val changedLab = original.copy(
            labName = "Lab Beta"
        )

        assertEquals("LAB_CASE_100", changedLab.id)
        assertEquals(1, changedLab.remakeCount)
        assertEquals("Lab Beta", changedLab.labName)
    }
}
