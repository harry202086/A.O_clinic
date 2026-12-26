package com.aoclinic.ui.screens.payments

import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.repo.AuditActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentHistoryLogicTest {

    @Test
    fun testMapPaymentRowsFiltersAndSorts() {
        val p1 = LedgerEntry(id = "1", type = LedgerEntryType.PAYMENT, amount = 100.0, date = 1000L, note = "First")
        val p2 = LedgerEntry(id = "2", type = LedgerEntryType.PAYMENT, amount = 250.0, date = 3000L, note = "Second")
        val charge = LedgerEntry(id = "3", type = LedgerEntryType.CHARGE, amount = 500.0, date = 2000L)
        val deleted = LedgerEntry(id = "4", type = LedgerEntryType.PAYMENT, amount = 50.0, date = 4000L, isDeleted = true)

        val auditLog = AuditLogEntity(
            id = "a1",
            action = AuditActions.RECORD_PAYMENT,
            entityId = "PAY_2",
            doctorName = "Dr. Sara"
        )

        val rows = mapPaymentRows(listOf(p1, p2, charge, deleted), listOf(auditLog))

        assertEquals(2, rows.size)
        // Newest first -> p2 (date 3000L) then p1 (date 1000L)
        assertEquals("2", rows[0].id)
        assertEquals(250.0, rows[0].amount, 0.01)
        assertEquals("Dr. Sara", rows[0].takenBy)

        assertEquals("1", rows[1].id)
        assertEquals(100.0, rows[1].amount, 0.01)
        assertNull(rows[1].takenBy)
    }

    @Test
    fun testSummarizePayments() {
        val rows = listOf(
            PaymentRow(id = "1", amount = 100.0, date = 1000L, note = "", takenBy = null),
            PaymentRow(id = "2", amount = 500.0, date = 2000L, note = "", takenBy = "Dr. Ali"),
            PaymentRow(id = "3", amount = 250.0, date = 3000L, note = "", takenBy = null),
            PaymentRow(id = "4", amount = 150.0, date = 4000L, note = "", takenBy = "Assistant")
        )

        val summary = summarizePayments(rows)
        assertEquals(4, summary.count)
        assertEquals(1000.0, summary.total, 0.01)
        assertEquals(500.0, summary.largest, 0.01)
    }

    @Test
    fun testSummarizeEmptyPayments() {
        val summary = summarizePayments(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.total, 0.01)
        assertEquals(0.0, summary.largest, 0.01)
    }
}
