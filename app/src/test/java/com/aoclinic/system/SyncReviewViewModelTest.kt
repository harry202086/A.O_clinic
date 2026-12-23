package com.aoclinic.system

import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import com.aoclinic.ui.screens.SyncReviewViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncReviewViewModelTest {

    class FakePendingPushDao : PendingPushDao {
        private val items = MutableStateFlow<List<PendingPushEntity>>(emptyList())
        val updatedStatuses = mutableMapOf<String, PendingPushStatus>()
        val deletedIds = mutableSetOf<String>()

        fun setItems(list: List<PendingPushEntity>) {
            items.value = list
        }

        override fun getReviewableFlow(): Flow<List<PendingPushEntity>> = items.asStateFlow()

        override suspend fun updateStatus(id: String, status: PendingPushStatus) {
            updatedStatuses[id] = status
            items.value = items.value.map { if (it.id == id) it.copy(status = status) else it }
        }

        override suspend fun resetAttemptsAndStatus(id: String, status: PendingPushStatus) {
            updatedStatuses[id] = status
            items.value = items.value.map { if (it.id == id) it.copy(attempts = 0, status = status) else it }
        }

        override suspend fun updateAttemptsAndStatus(id: String, attempts: Int, status: PendingPushStatus) {
            updatedStatuses[id] = status
            items.value = items.value.map { if (it.id == id) it.copy(attempts = attempts, status = status) else it }
        }

        override suspend fun delete(id: String) {
            deletedIds.add(id)
            items.value = items.value.filter { it.id != id }
        }

        override suspend fun getAll(): List<PendingPushEntity> = items.value
        override suspend fun getPendingPush(collection: String, documentId: String): PendingPushEntity? = null
        override suspend fun insert(entity: PendingPushEntity) {}
        override suspend fun update(entity: PendingPushEntity) {}
        override suspend fun getProcessablePushes(): List<PendingPushEntity> = emptyList()
        override suspend fun requeueParkedExpensePushes(): Int = 0
        override fun countPendingFlow(): Flow<Int> = MutableStateFlow(0)
        override fun countReviewableFlow(): Flow<Int> = MutableStateFlow(0)
        override suspend fun getAuthorizationBlocked(): List<PendingPushEntity> = emptyList()
        override suspend fun requeue(id: String) {}
        override suspend fun requeueBlockedForSession(uid: String, clinicId: String): Int = 0
        override fun countFlow(): Flow<Int> = MutableStateFlow(0)
        override suspend fun deleteStale(maxRetries: Int) {}
        override suspend fun deleteAll() {}
        override suspend fun deleteAllForClinic(clinicId: String) {}
        override suspend fun countNonDeleteForClinic(clinicId: String): Int = 0
        override suspend fun getForClinic(clinicId: String): List<PendingPushEntity> = emptyList()
    }

    private lateinit var fakeDao: FakePendingPushDao
    private var enqueueCalled = false
    private lateinit var viewModel: SyncReviewViewModel
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePendingPushDao()
        enqueueCalled = false
        viewModel = SyncReviewViewModel(fakeDao) {
            enqueueCalled = true
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testRetrySetsPendingAndEnqueues() = runTest {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "1", status = PendingPushStatus.PERMANENT_FAILURE)
        fakeDao.setItems(listOf(push))

        viewModel.retry("p-1")
        advanceUntilIdle()

        assertEquals(PendingPushStatus.PENDING, fakeDao.updatedStatuses["p-1"])
        assertEquals(true, enqueueCalled)
    }

    @Test
    fun testDiscardDeletes() = runTest {
        val push = PendingPushEntity(id = "p-1", collection = "patients", documentId = "1", status = PendingPushStatus.PERMANENT_FAILURE)
        fakeDao.setItems(listOf(push))

        viewModel.discard("p-1")
        advanceUntilIdle()

        assertEquals(true, fakeDao.deletedIds.contains("p-1"))
        assertEquals(0, viewModel.reviewableItems.value.size)
    }
}
