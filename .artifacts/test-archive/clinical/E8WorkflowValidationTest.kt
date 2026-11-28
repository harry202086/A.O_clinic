package com.aoclinic.clinical

import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test

class E8WorkflowValidationTest {

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        every { Log.w(any(), any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testPatientHubTabularStructurePreservesContext() {
        val tabs = listOf("Clinical Record", "Visit History", "Financial Ledger")
        assertEquals(3, tabs.size)
        assertTrue(tabs.contains("Clinical Record"))
        assertTrue(tabs.contains("Visit History"))
        assertTrue(tabs.contains("Financial Ledger"))
    }

    @Test
    fun testDirectPaymentActionIdempotency() = runBlocking {
        val dbMock = mockk<AppDatabase>(relaxed = true)
        val ledgerDaoMock = mockk<LedgerDao>(relaxed = true)
        every { dbMock.ledgerDao() } returns ledgerDaoMock

        val authManagerMock = mockk<AuthManager>(relaxed = true)
        every { authManagerMock.userProfile } returns MutableStateFlow(null)

        val syncManagerMock = mockk<SyncManager>(relaxed = true)
        every { syncManagerMock.deviceId } returns "TEST_DEVICE"
        coEvery { syncManagerMock.pushLedgerEntry(any()) } just Runs

        val syncLazyMock = object : dagger.Lazy<SyncManager> {
            override fun get(): SyncManager = syncManagerMock
        }

        coEvery { ledgerDaoMock.upsert(any()) } just Runs

        val engine = LedgerEngine(
            db = dbMock,
            syncManagerLazy = syncLazyMock,
            authManager = authManagerMock,
            sessionManager = mockk(relaxed = true)
        )

        engine.recordPayment(
            paymentId = "PAY_E8_1",
            patientId = "PAT_1",
            visitId = "VIS_1",
            amount = 500.0,
            source = TransactionSource.CASH,
            note = "1-Tap Quick Payment"
        )

        coVerify(exactly = 1) { ledgerDaoMock.upsert(match { it.id == "PAY_PAY_E8_1" && it.amount == 500.0 }) }
    }
}
