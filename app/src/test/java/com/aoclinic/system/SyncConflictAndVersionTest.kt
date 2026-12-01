package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.LedgerEngine
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
class SyncConflictAndVersionTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val patientRepo = mockk<com.aoclinic.data.repo.PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<com.aoclinic.data.repo.ClinicalRepository>(relaxed = true)
    private val toothRecordRepo = mockk<com.aoclinic.data.repo.ToothRecordRepository>(relaxed = true)
    private val treatmentCaseRepo = mockk<com.aoclinic.data.repo.TreatmentCaseRepository>(relaxed = true)
    private val treatmentPlanRepo = mockk<com.aoclinic.data.repo.TreatmentPlanRepository>(relaxed = true)
    private val mediaRepo = mockk<com.aoclinic.data.repo.ClinicalMediaRepository>(relaxed = true)
    private val appointmentRepo = mockk<com.aoclinic.data.repo.AppointmentRepository>(relaxed = true)
    private val expenseRepo = mockk<com.aoclinic.data.repo.ExpenseRepository>(relaxed = true)
    private val memoRepo = mockk<com.aoclinic.data.repo.MemoRepository>(relaxed = true)
    private val priceListRepo = mockk<com.aoclinic.data.repo.PriceListRepository>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)

    private lateinit var labOrderRepo: LabOrderRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        labOrderRepo = LabOrderRepository(
            db = db,
            labDao = db.labOrderDao(),
            sessionManager = sessionManager,
            clock = SystemClockProvider(),
            syncManagerLazy = { syncManager },
            accessPolicy = accessPolicy,
            ledgerEngine = ledgerEngine
        )
    }

    @After
    fun tearDown() = runBlocking {
        kotlinx.coroutines.yield()
        db.close()
        unmockkAll()
    }

    @Test
    fun testLabOrderSavedTwiceHasVersionPlusTwo() = runBlocking {
        val order = LabOrderEntity(id = "LAB_1", clinicId = "clinic-A", patientId = "PAT_1", labName = "Dental Lab", version = 0L)

        labOrderRepo.upsertLabOrder(order)
        val saved1 = db.labOrderDao().getByIdOnce("LAB_1")
        assertNotNull(saved1)
        assertEquals(1L, saved1!!.version)

        labOrderRepo.upsertLabOrder(saved1)
        val saved2 = db.labOrderDao().getByIdOnce("LAB_1")
        assertNotNull(saved2)
        assertEquals(2L, saved2!!.version)
    }

    @Test
    fun testPushAttemptsReaches8MovesToBlockedState() = runBlocking {
        val push = PendingPushEntity(
            id = "p-fail-1",
            uid = "doc-1",
            collection = "patients",
            documentId = "doc-1",
            clinicId = "clinic-A",
            attempts = 7,
            status = PendingPushStatus.PENDING
        )
        db.pendingPushDao().insert(push)

        val syncWorker = SyncWorker(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true),
            patientRepo, clinicalRepo, toothRecordRepo,
            treatmentCaseRepo, treatmentPlanRepo, mediaRepo, labOrderRepo,
            appointmentRepo, expenseRepo, memoRepo, priceListRepo,
            db.pendingPushDao(), syncManager, sessionManager, db
        )

        coEvery { patientRepo.getPatientByIdOnce(any()) } returns PatientEntity(id = "doc-1", clinicId = "clinic-A")
        coEvery { syncManager.pushPatient(any(), any()) } throws RuntimeException("Network Error")

        syncWorker.doWork()

        val updatedPush = db.pendingPushDao().getPendingPush("patients", "doc-1")
        assertNotNull(updatedPush)
        assertEquals(8, updatedPush!!.attempts)
        assertEquals(PendingPushStatus.AUTHORIZATION_BLOCKED, updatedPush.status)
    }

    @Test
    fun testConflictCaptureForEqualVersionDifferentContentAppointment() = runBlocking {
        val localAppt = AppointmentEntity(
            id = "APT_CONF_1",
            clinicId = "clinic-A",
            patientId = "PAT_1",
            date = 1000L,
            notes = "local note",
            version = 2L,
            updatedAt = 1000L
        )
        db.appointmentDao().upsert(localAppt)

        val remoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        val remoteAppt = localAppt.copy(notes = "remote note", version = 2L, updatedAt = 1100L)
        every { remoteDoc.toObject(AppointmentEntity::class.java) } returns remoteAppt
        every { remoteDoc.id } returns "APT_CONF_1"

        val manager = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            patientRepo, clinicalRepo, { mediaRepo },
            labOrderRepo, appointmentRepo, expenseRepo, memoRepo,
            priceListRepo, mockk(relaxed = true), mockk(relaxed = true)
        )

        // 1st call: equal version, different content -> creates exactly 1 conflict row
        manager.applyRemoteAppointments(remoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts1 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts1.size)
        val c1 = conflicts1[0]
        assertTrue(c1.localJson.contains("local note"))
        assertTrue(c1.remoteJson.contains("remote note"))

        // 2nd call: identical call -> creates no duplicate conflict row
        manager.applyRemoteAppointments(remoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts2 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts2.size)

        // 3rd call: identical content -> creates no new conflict
        val identicalRemoteDoc = mockk<DocumentSnapshot>(relaxed = true)
        every { identicalRemoteDoc.toObject(AppointmentEntity::class.java) } returns localAppt.copy(version = 3L)
        every { identicalRemoteDoc.id } returns "APT_CONF_1"
        manager.applyRemoteAppointments(identicalRemoteDoc, "APT_CONF_1", "clinic-A")
        val conflicts3 = db.syncConflictDao().unresolvedFlow("clinic-A").first()
        assertEquals(1, conflicts3.size)
    }
}
