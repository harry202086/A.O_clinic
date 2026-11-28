package com.aoclinic.system

import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicRepository
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SyncWorkerTest {

    private val context = mockk<Context>(relaxed = true)
    private val params = mockk<WorkerParameters>(relaxed = true)
    private val repo = mockk<ClinicRepository>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val dbInstance = mockk<AppDatabase>(relaxed = true)
    private val ledgerDao = mockk<LedgerDao>(relaxed = true)

    private lateinit var syncWorker: SyncWorker

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0

        every { sessionManager.session } returns MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic-A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )

        every { dbInstance.ledgerDao() } returns ledgerDao
        syncWorker = SyncWorker(context, params, repo, pendingPushDao, syncManager, sessionManager, dbInstance)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testMissingLocalEntityRetainsPendingPush() = runBlocking {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "doc-1", clinicId = "clinic-A", isDelete = false)
        coEvery { pendingPushDao.getAll() } returns listOf(push)
        coEvery { repo.getPatientByIdOnce("doc-1") } returns null

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        coVerify(exactly = 0) { pendingPushDao.delete(any()) }
    }

    @Test
    fun testRemoteFailureRetainsPendingPush() = runBlocking {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "doc-1", clinicId = "clinic-A", isDelete = false)
        val patient = PatientEntity(id = "doc-1", clinicId = "clinic-A")
        coEvery { pendingPushDao.getAll() } returns listOf(push)
        coEvery { repo.getPatientByIdOnce("doc-1") } returns patient
        coEvery { syncManager.pushPatient(any(), any()) } throws RuntimeException("Network error")

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        coVerify(exactly = 0) { pendingPushDao.delete(any()) }
    }

    @Test
    fun testSuccessfulPushDeletesPendingPush() = runBlocking {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "doc-1", clinicId = "clinic-A", isDelete = false)
        val patient = PatientEntity(id = "doc-1", clinicId = "clinic-A")
        coEvery { pendingPushDao.getAll() } returns listOf(push)
        coEvery { repo.getPatientByIdOnce("doc-1") } returns patient
        coEvery { syncManager.pushPatient(any(), any()) } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { pendingPushDao.delete("p-1") }
    }

    @Test
    fun testSuccessfulLegitimateDeleteRemovesPendingPush() = runBlocking {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "doc-1", clinicId = "clinic-A", isDelete = true)
        coEvery { pendingPushDao.getAll() } returns listOf(push)
        coEvery { syncManager.pushToCloud(any(), any(), any(), any(), true) } just Runs

        val result = syncWorker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { pendingPushDao.delete("p-1") }
    }
}
