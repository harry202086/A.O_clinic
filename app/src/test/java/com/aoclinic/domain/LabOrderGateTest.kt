package com.aoclinic.domain

import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.domain.workspace.LabOrderGate
import org.junit.Assert.*
import org.junit.Test

class LabOrderGateTest {

    @Test
    fun testCreationEnabledAndConfirmationPendingEquivalence() {
        val bools = listOf(true, false)
        for (isLoading in bools) {
            for (pending in bools) {
                val enabled = LabOrderGate.creationEnabled(isLoading, pending)
                assertEquals(!isLoading && !pending, enabled)

                if (!enabled && !isLoading) {
                    assertTrue(pending)
                }
            }
        }
    }

    @Test
    fun testConfirmationPendingListValues() {
        assertFalse(LabOrderGate.confirmationPending(null))
        assertFalse(LabOrderGate.confirmationPending(emptyList<Any>()))

        val singleOrderList = listOf(LabOrderEntity(id = "order-1", clinicId = "clinic-A", patientId = "pat-1", workType = "CROWN"))
        assertTrue(LabOrderGate.confirmationPending(singleOrderList))
    }
}
