package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.AppointmentRepositoryImpl
import com.aoclinic.data.repo.MemoRepositoryImpl
import com.aoclinic.data.sync.WriteOperation
import com.aoclinic.data.sync.WriteRules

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
class SoftDeleteAndWriteRulesTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)

    private lateinit var appointmentRepo: AppointmentRepositoryImpl
    private lateinit var memoRepo: MemoRepositoryImpl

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

        appointmentRepo = AppointmentRepositoryImpl(
            db = db,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        memoRepo = MemoRepositoryImpl(
            memoDao = db.memoDao(),
            pendingPushDao = db.pendingPushDao(),
            syncManagerLazy = dagger.Lazy { syncManager },
            sessionManager = sessionManager,
            clock = SystemClockProvider()
        )
    }

    @After
    fun tearDown() = runBlocking {
        db.close()
        unmockkAll()
    }

    @Test
    fun testAppointmentDeleteSoftAndWorkerLoader() = runBlocking {
        val appt = AppointmentEntity(id = "APT_1", clinicId = "clinic-A", patientId = "P_1", version = 1L, isDeleted = false)
        appointmentRepo.upsertAppointment(appt)

        appointmentRepo.deleteAppointment("APT_1")

        val softDeleted = db.appointmentDao().getAnyByIdOnce("clinic-A", "APT_1")
        assertNotNull(softDeleted)
        assertTrue(softDeleted!!.isDeleted)
        assertEquals(3L, softDeleted.version) // upsert (version 2) + delete (version 3)

        val hiddenFromList = db.appointmentDao().getAllOnce("clinic-A")
        assertTrue(hiddenFromList.isEmpty())

        val outbox = db.pendingPushDao().getAll()
        assertEquals(1, outbox.size)
        assertFalse(outbox[0].isDelete)

        // Worker loader test
        val workerLoaded = db.appointmentDao().getAnyByIdOnce("clinic-A", "APT_1")
        assertNotNull(workerLoaded)
        assertTrue(workerLoaded!!.isDeleted)
    }

    @Test
    fun testMemoDeleteSoftAndWorkerLoader() = runBlocking {
        val memo = MemoEntity(id = "MEMO_1", content = "Test memo", version = 1L, isDeleted = false)
        memoRepo.upsertMemo(memo)

        memoRepo.deleteMemo("MEMO_1")

        val softDeleted = db.memoDao().getAnyByIdOnce("MEMO_1")
        assertNotNull(softDeleted)
        assertTrue(softDeleted!!.isDeleted)
        assertEquals(3L, softDeleted.version) // upsert (version 2) + delete (version 3)

        val hiddenFromList = db.memoDao().getAllOnce()
        assertTrue(hiddenFromList.isEmpty())

        val outbox = db.pendingPushDao().getAll()
        assertEquals(1, outbox.size)
        assertFalse(outbox[0].isDelete)

        // Worker loader test
        val workerLoaded = db.memoDao().getAnyByIdOnce("MEMO_1")
        assertNotNull(workerLoaded)
        assertTrue(workerLoaded!!.isDeleted)
    }

    @Test
    fun testLabOrderWorkerLoaderDeleted() = runBlocking {
        val labOrder = LabOrderEntity(id = "LAB_1", clinicId = "clinic-A", patientId = "P_1", isDeleted = true, version = 2L)
        db.labOrderDao().upsert(labOrder)

        val workerLoaded = db.labOrderDao().getAnyByIdOnce("clinic-A", "LAB_1")
        assertNotNull(workerLoaded)
        assertTrue(workerLoaded!!.isDeleted)
    }

    @Test
    fun testWriteRulesMatrix() {
        // Assistant cannot update visits or lab_orders and cannot delete, can create ledger_entries
        assertFalse(WriteRules.canWrite(UserRole.ASSISTANT, "visits", WriteOperation.UPDATE))
        assertFalse(WriteRules.canWrite(UserRole.ASSISTANT, "lab_orders", WriteOperation.UPDATE))
        assertFalse(WriteRules.canWrite(UserRole.ASSISTANT, "patients", WriteOperation.DELETE))
        assertTrue(WriteRules.canWrite(UserRole.ASSISTANT, "ledger_entries", WriteOperation.CREATE))

        // Owner can delete all
        assertTrue(WriteRules.canWrite(UserRole.OWNER, "patients", WriteOperation.DELETE))
        assertTrue(WriteRules.canWrite(UserRole.OWNER, "appointments", WriteOperation.DELETE))
        assertTrue(WriteRules.canWrite(UserRole.OWNER, "visits", WriteOperation.DELETE))
        assertTrue(WriteRules.canWrite(UserRole.OWNER, "lab_orders", WriteOperation.DELETE))
    }
}
