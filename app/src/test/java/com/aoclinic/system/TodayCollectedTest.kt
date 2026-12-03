package com.aoclinic.system

import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.TransactionSource
import org.junit.Assert.*
import org.junit.Test

class TodayCollectedTest {

    @Test
    fun testCollectedBetweenFilteringAndSignRules() {
        val startMs = 1000L
        val endMs = 2000L

        val entries = listOf(
            // Payment in range (included: 100)
            LedgerEntry(id = "1", type = LedgerEntryType.PAYMENT, amount = 100.0, amountPiastres = 10000L, source = TransactionSource.CASH, date = 1500L),
            // Refund in range (subtracted: -30)
            LedgerEntry(id = "2", type = LedgerEntryType.REFUND, amount = 30.0, amountPiastres = 3000L, date = 1600L),
            // Payment just before startMs (excluded)
            LedgerEntry(id = "3", type = LedgerEntryType.PAYMENT, amount = 50.0, date = startMs - 1),
            // Payment exactly at endMs (excluded)
            LedgerEntry(id = "4", type = LedgerEntryType.PAYMENT, amount = 50.0, date = endMs),
            // Deleted payment in range (excluded)
            LedgerEntry(id = "5", type = LedgerEntryType.PAYMENT, amount = 80.0, isDeleted = true, date = 1700L),
            // Wallet payment in range (excluded)
            LedgerEntry(id = "6", type = LedgerEntryType.PAYMENT, amount = 40.0, source = TransactionSource.WALLET, date = 1800L),
            // Mixed piastre and pound payment (amount = 50.0)
            LedgerEntry(id = "7", type = LedgerEntryType.PAYMENT, amount = 50.0, amountPiastres = 5000L, source = TransactionSource.CASH, date = 1900L)
        )

        // Total expected: 100 (item 1) - 30 (item 2) + 50 (item 7) = 120
        val total = collectedBetween(entries, startMs, endMs)
        assertEquals(120L, total)
    }

    @Test
    fun testDashboardVmOwnerRuleMatchesCollectedBetween() {
        val dayStart = 1000L
        val dayEnd = 2000L
        val entries = listOf(
            LedgerEntry(id = "p1", type = LedgerEntryType.PAYMENT, amount = 200.0, source = TransactionSource.CASH, date = 1200L),
            LedgerEntry(id = "r1", type = LedgerEntryType.REFUND, amount = 50.0, date = 1300L),
            LedgerEntry(id = "w1", type = LedgerEntryType.PAYMENT, amount = 90.0, source = TransactionSource.WALLET, date = 1400L),
            LedgerEntry(id = "d1", type = LedgerEntryType.PAYMENT, amount = 70.0, isDeleted = true, date = 1500L)
        )

        val dayPayments = entries.filter { !it.isDeleted && it.date in dayStart until dayEnd && it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amount }
        val dayRefunds = entries.filter { !it.isDeleted && it.date in dayStart until dayEnd && it.type == LedgerEntryType.REFUND }.sumOf { it.amount }
        val ownerCalculation = (dayPayments - dayRefunds).coerceAtLeast(0.0)

        val helperCalculation = collectedBetween(entries, dayStart, dayEnd).toDouble()

        assertEquals(ownerCalculation, helperCalculation, 0.001)
        assertEquals(150.0, helperCalculation, 0.001)
    }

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
