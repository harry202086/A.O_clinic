package com.aoclinic.financial

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class LedgerDiscountRoleTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", name = "Doctor", clinicId = "clinic-A"))
        every { authManager.currentUid } returns "doc-1"
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testReceptionRecordPaymentWithDiscountThrowsAndWritesNoRow() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "rec-1",
                activeClinicId = "clinic-A",
                role = UserRole.RECEPTION,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val pat = "PAT_R1"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))

        var exceptionThrown = false
        try {
            ledgerEngine.recordPayment(
                paymentId = "PAY_D1",
                patientId = pat,
                visitId = "VIS_1",
                amount = 100.0,
                discount = 50.0
            )
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("DISCOUNT_NOT_ALLOWED") == true)
            exceptionThrown = true
        }
        assertTrue(exceptionThrown)

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun testReceptionRecordPaymentWithZeroDiscountWorks() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "rec-1",
                activeClinicId = "clinic-A",
                role = UserRole.RECEPTION,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val pat = "PAT_R2"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))

        ledgerEngine.recordPayment(
            paymentId = "PAY_D2",
            patientId = pat,
            visitId = "VIS_1",
            amount = 100.0,
            discount = 0.0
        )

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(1, entries.size)
    }

    @Test
    fun testOwnerRecordPaymentWithDiscountWorks() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "owner-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val pat = "PAT_R3"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))

        ledgerEngine.recordPayment(
            paymentId = "PAY_D3",
            patientId = pat,
            visitId = "VIS_1",
            amount = 100.0,
            discount = 50.0
        )

        val entries = db.ledgerDao().forPatientOnce("clinic-A", pat)
        assertEquals(2, entries.size) // PAYMENT + DISCOUNT
    }

    @Test
    fun testReceptionChargeForProcedureWithDiscountThrows() = runBlocking {
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "rec-1",
                activeClinicId = "clinic-A",
                role = UserRole.RECEPTION,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        val pat = "PAT_R4"
        db.visitDao().upsert(VisitEntity(id = "VIS_1", clinicId = "clinic-A", patientId = pat))

        var exceptionThrown = false
        try {
            ledgerEngine.chargeForProcedure(
                recordId = "PROC_1",
                patientId = pat,
                visitId = "VIS_1",
                cost = 200.0,
                discount = 10.0,
                doctorId = "doc-1",
                labFee = 0.0,
                date = System.currentTimeMillis()
            )
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("DISCOUNT_NOT_ALLOWED") == true)
            exceptionThrown = true
        }
        assertTrue(exceptionThrown)
    }
}
