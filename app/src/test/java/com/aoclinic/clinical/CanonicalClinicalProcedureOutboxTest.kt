package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.system.*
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
class CanonicalClinicalProcedureOutboxTest {

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val session = ClinicSession(
            uid = "doc-1",
            email = "doc@clinic.com",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY,
            displayName = "Dr. Alice"
        )
        every { sessionManager.session } returns MutableStateFlow(session)
        every { accessPolicy.can(any(), any()) } returns true
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))

        val syncManager = mockk<SyncManager>(relaxed = true)
        every { syncManager.deviceId } returns "dev-1"

        val encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        val ledgerEngine = LedgerEngine(
            db = db,
            syncManagerLazy = dagger.Lazy { syncManager },
            authManager = authManager,
            sessionManager = sessionManager
        )

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    @Test
    fun testCanonicalClinicalProcedureOutbox() = runBlocking {
        val result = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_1",
            toothNumber = 16,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = ProcedureDetails.FillingDetails(),
            cost = 100.0
        )

        assertTrue(result is AppResult.Success)

        // Query real pending_push table
        val pendingPushes = db.pendingPushDao().getAll()
        val procedurePush = pendingPushes.find { it.collection == "canonical_clinical_procedures" }

        assertNotNull(procedurePush)
        assertEquals("canonical_clinical_procedures", procedurePush!!.collection)
        assertNotNull(procedurePush.documentId)
        assertEquals("clinic-A", procedurePush.clinicId)
        assertFalse(procedurePush.isDelete)
    }
}
