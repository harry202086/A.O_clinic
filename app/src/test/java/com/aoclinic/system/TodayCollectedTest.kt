package com.aoclinic.system

import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayCollectedTest {

    @Test
    fun testCollectedBetweenIgnoresWalletRefundAndDeletedAndWalletPayment() {
        val dayStart = 1000L
        val dayEnd = 2000L
        val entries = listOf(
            LedgerEntry(id = "1", clinicId = "c1", patientId = "p1", type = LedgerEntryType.PAYMENT, amount = 500.0, source = TransactionSource.CASH, date = 1500L, isDeleted = false),
            LedgerEntry(id = "2", clinicId = "c1", patientId = "p1", type = LedgerEntryType.REFUND, amount = 200.0, source = TransactionSource.WALLET, date = 1500L, isDeleted = false),
            LedgerEntry(id = "3", clinicId = "c1", patientId = "p1", type = LedgerEntryType.REFUND, amount = 100.0, source = TransactionSource.CASH, date = 1500L, isDeleted = false),
            LedgerEntry(id = "4", clinicId = "c1", patientId = "p1", type = LedgerEntryType.PAYMENT, amount = 999.0, source = TransactionSource.CASH, date = 1500L, isDeleted = true),
            LedgerEntry(id = "5", clinicId = "c1", patientId = "p1", type = LedgerEntryType.PAYMENT, amount = 300.0, source = TransactionSource.WALLET, date = 1500L, isDeleted = false)
        )

        val collected = collectedBetween(entries, dayStart, dayEnd)
        assertEquals(400L, collected)
    }
}
