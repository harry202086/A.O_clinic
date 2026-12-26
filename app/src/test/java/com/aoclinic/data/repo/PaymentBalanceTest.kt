package com.aoclinic.data.repo

import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.TransactionSource
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentBalanceTest {

    private val engine = LedgerEngine(
        db = mockk(relaxed = true),
        syncManagerLazy = mockk(relaxed = true),
        authManager = mockk(relaxed = true),
        sessionManager = mockk(relaxed = true)
    )

    @Test
    fun testChargeAndCashPayment() {
        val entries = listOf(
            LedgerEntry(id = "1", type = LedgerEntryType.CHARGE, amount = 900.0, amountPiastres = 90000L, source = TransactionSource.CASH),
            LedgerEntry(id = "2", type = LedgerEntryType.PAYMENT, amount = 550.0, amountPiastres = 55000L, source = TransactionSource.CASH)
        )
        val finance = engine.calculate("p1", entries)
        assertEquals(350.0, finance.debt, 0.01)
        assertEquals(550.0, finance.totalPaid, 0.01)
        assertEquals(900.0, finance.totalCharged, 0.01)
    }

    @Test
    fun testOverpaymentIsCredit() {
        val entries = listOf(
            LedgerEntry(id = "1", type = LedgerEntryType.CHARGE, amount = 900.0, amountPiastres = 90000L, source = TransactionSource.CASH),
            LedgerEntry(id = "2", type = LedgerEntryType.PAYMENT, amount = 1200.0, amountPiastres = 120000L, source = TransactionSource.CASH)
        )
        val finance = engine.calculate("p1", entries)
        assertEquals(0.0, finance.debt, 0.01)
        assertEquals(300.0, finance.walletBalance, 0.01)
        assertEquals(-300.0, finance.debt - finance.walletBalance, 0.01)
    }

    @Test
    fun testChargeNoPayment() {
        val entries = listOf(
            LedgerEntry(id = "1", type = LedgerEntryType.CHARGE, amount = 900.0, amountPiastres = 90000L, source = TransactionSource.CASH)
        )
        val finance = engine.calculate("p1", entries)
        assertEquals(900.0, finance.debt, 0.01)
    }
}
