package com.aoclinic.security

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.system.*
import com.aoclinic.data.repo.LedgerEngine
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.*

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class LedgerPatientTenantIsolationTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine

    private var activeClinicId = "CLINIC_A"

    private val sessionFlow = MutableStateFlow(
        ClinicSession(
            uid = "doc-1",
            activeClinicId = activeClinicId,
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
    )
    private val sessionManager = mockk<SessionManager>(relaxed = true) {
        every { session } returns sessionFlow
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "doc-1", name = "Doctor", clinicId = activeClinicId)
        }
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, sessionManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testTenantIsolationForPatientLedgerEntries() = runBlocking<Unit> {
        val patientId = "PATIENT_1"

        val entryA = LedgerEntry(
            id = "LEDGER_A",
            clinicId = "CLINIC_A",
            patientId = patientId,
            type = LedgerEntryType.CHARGE,
            amount = 100.0
        )
        val entryB = LedgerEntry(
            id = "LEDGER_B",
            clinicId = "CLINIC_B",
            patientId = patientId,
            type = LedgerEntryType.CHARGE,
            amount = 200.0
        )

        db.ledgerDao().upsert(entryA)
        db.ledgerDao().upsert(entryB)

        // 1. Assert CLINIC_A sees only its entries for patientId
        activeClinicId = "CLINIC_A"
        sessionFlow.value = ClinicSession(uid = "doc-1", activeClinicId = "CLINIC_A", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        val entriesA = ledgerEngine.patientEntriesFlow(patientId).first()
        assertEquals(1, entriesA.size)
        assertEquals("LEDGER_A", entriesA[0].id)
        assertEquals("CLINIC_A", entriesA[0].clinicId)

        // 2. Assert CLINIC_B cannot see CLINIC_A entries for patientId
        activeClinicId = "CLINIC_B"
        sessionFlow.value = ClinicSession(uid = "doc-1", activeClinicId = "CLINIC_B", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        val entriesB = ledgerEngine.patientEntriesFlow(patientId).first()
        assertEquals(1, entriesB.size)
        assertEquals("LEDGER_B", entriesB[0].id)
        assertEquals("CLINIC_B", entriesB[0].clinicId)

        // 3. Assert reverseAllForPatient under CLINIC_B cannot affect CLINIC_A entries
        activeClinicId = "CLINIC_B"
        sessionFlow.value = ClinicSession(uid = "doc-1", activeClinicId = "CLINIC_B", role = UserRole.OWNER, membershipStatus = MembershipStatus.ACTIVE, sessionState = SessionState.SESSION_READY)
        ledgerEngine.reverseAllForPatient(patientId)
        
        // Check CLINIC_A entry is still not deleted
        val checkA = db.ledgerDao().forPatientOnce("CLINIC_A", patientId)
        assertEquals(1, checkA.size)
        assertFalse(checkA[0].isDeleted)

        // 4. Assert missing/blank/DEFAULT_CLINIC authentication fails closed
        sessionFlow.value = ClinicSession()
        val entriesInvalid = ledgerEngine.patientEntriesFlow(patientId).first()
        assertTrue(entriesInvalid.isEmpty())
    }
}