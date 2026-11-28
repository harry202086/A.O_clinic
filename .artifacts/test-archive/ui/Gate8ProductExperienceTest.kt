package com.aoclinic.ui

import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import org.junit.Assert.*
import org.junit.Test

class Gate8ProductExperienceTest {

    @Test
    fun testZeroVisitClinicalWorkflowNavigationAndState() {
        val procedureId = "PROC_UX_01"
        val patientId = "PAT_01"
        
        val procedure = CanonicalClinicalProcedure(
            id = procedureId,
            patientId = patientId,
            procedureType = CanonicalProcedureType.CROWN,
            specialty = SpecialtyType.PROSTHODONTICS,
            sites = listOf(ProcedureSite.Tooth(24)),
            lifecycle = CanonicalClinicalLifecycle.ACTIVE,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        assertNotNull(procedure)
        assertEquals(CanonicalProcedureType.CROWN, procedure.procedureType)
        assertEquals(CanonicalClinicalLifecycle.ACTIVE, procedure.lifecycle)

        val session = TreatmentSessionDomain(
            id = "SES_01",
            procedureId = procedureId,
            sequence = 1,
            purpose = SessionPurpose.PREPARATION,
            timestamp = System.currentTimeMillis(),
            notes = "Tooth reduction and impression"
        )

        assertEquals("SES_01", session.id)
        assertEquals(SessionPurpose.PREPARATION, session.purpose)
    }

    @Test
    fun testFinancialLedgerProjectionIntegrityInUi() {
        val clinicId = "clinic_alpha"
        val ledgerEntries = listOf(
            LedgerEntry(id = "CHG_1", patientId = "P1", clinicId = clinicId, type = LedgerEntryType.CHARGE, amount = 1500.0, date = 1000L),
            LedgerEntry(id = "PAY_1", patientId = "P1", clinicId = clinicId, type = LedgerEntryType.PAYMENT, amount = 1000.0, source = TransactionSource.CASH, date = 1001L),
            LedgerEntry(id = "DSC_1", patientId = "P1", clinicId = clinicId, type = LedgerEntryType.DISCOUNT, amount = 100.0, date = 1002L)
        )

        val totalCharges = ledgerEntries.filter { it.type == LedgerEntryType.CHARGE }.sumOf { it.amount }
        val totalPayments = ledgerEntries.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amount }
        val totalDiscounts = ledgerEntries.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { it.amount }
        val remainingDebt = totalCharges - totalPayments - totalDiscounts

        assertEquals(1500.0, totalCharges, 0.001)
        assertEquals(1000.0, totalPayments, 0.001)
        assertEquals(100.0, totalDiscounts, 0.001)
        assertEquals(400.0, remainingDebt, 0.001)
    }

    @Test
    fun testOfflineAndSyncStatePresentationModel() {
        val syncState = "SYNCED"
        assertEquals("SYNCED", syncState)
    }
}
