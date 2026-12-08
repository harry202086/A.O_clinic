package com.aoclinic.coordination

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.coordination.CoordinationResult
import com.aoclinic.data.coordination.TransactionCoordinator
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.LedgerEngine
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
class TransactionCoordinatorAuditTest {

    private lateinit var db: AppDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private lateinit var ledgerEngine: LedgerEngine
    private lateinit var coordinator: TransactionCoordinator

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { authManager.userProfile } returns mockk(relaxed = true) {
            every { value } returns UserProfile(uid = "default-doc", name = "Default Doctor", clinicId = "clinic-A")
        }
        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                displayName = "Dr Ahmed",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { syncManager.deviceId } returns "dev-1"
        coEvery { syncManager.pushLedgerEntry(any(), any()) } just Runs

        ledgerEngine = LedgerEngine(db, Lazy { syncManager }, authManager, mockk(relaxed = true))
        coordinator = TransactionCoordinator(db, authManager, sessionManager, ledgerEngine).apply {
            transactionRunner = { it() }
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testCompleteProcedureAuditActorAndClinic() = runBlocking {
        val operationId = "op-audit-1"
        val procedureId = "proc-1"
        val visitId = "visit-1"
        val patientId = "patient-1"

        db.visitDao().upsert(VisitEntity(id = visitId, clinicId = "clinic-A"))

        val result = coordinator.completeProcedure(
            operationId = operationId,
            procedureId = procedureId,
            visitId = visitId,
            patientId = patientId
        )

        assertTrue(result is CoordinationResult.Success)

        val auditLog = db.auditLogDao().getByIdOnce(operationId)
        assertNotNull(auditLog)
        assertEquals("doc-1", auditLog!!.doctorId)
        assertEquals("Dr Ahmed", auditLog.doctorName)
        assertEquals("clinic-A", auditLog.clinicId)
    }
}
