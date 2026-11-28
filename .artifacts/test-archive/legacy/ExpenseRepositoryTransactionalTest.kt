package com.aoclinic.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.SystemClockProvider
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserRole
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExpenseRepositoryTransactionalTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var sessionManager: SessionManager
    private val clock: ClockProvider = SystemClockProvider()

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        
        val syncManager = mockk<SyncManager>(relaxed = true)
        sessionManager = mockk<SessionManager>()
        val sessionFlow = MutableStateFlow(
            ClinicSession(
                uid = "doc-1",
                activeClinicId = "clinic_A",
                role = UserRole.OWNER,
                membershipStatus = MembershipStatus.ACTIVE,
                sessionState = SessionState.SESSION_READY
            )
        )
        every { sessionManager.session } returns sessionFlow
        
        repository = ExpenseRepository(
            db,
            db.expenseDao(),
            Lazy { syncManager },
            sessionManager,
            clock
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testUpsertExpenseAtomicity() = runBlocking {
        val expense = ExpenseEntity(id = "EXP_1", clinicId = "clinic_A", amount = 100.0)
        val result = repository.upsertExpense(expense)
        assertTrue(result is AppResult.Success)
        val allSaved = db.expenseDao().getAllOnce("clinic_A")
        assertFalse(allSaved.isEmpty())
        assertEquals("EXP_1", allSaved[0].id)
        val pending = db.pendingPushDao().getAll()
        assertEquals(1, pending.size)
        assertEquals("EXP_1", pending[0].documentId)
    }

    @Test
    fun testUpsertExpenseFailureRollback() = runBlocking {
        val expense = ExpenseEntity(id = "EXP_FAIL_1", clinicId = "clinic_A", amount = 100.0)
        val failingDao = object : ExpenseDao {
            override fun allExpensesFlow(clinicId: String) = flowOf<List<ExpenseEntity>>(emptyList())
            override fun allExpensesFlow() = flowOf<List<ExpenseEntity>>(emptyList())
            override fun allSince(clinicId: String, since: Long) = flowOf<List<ExpenseEntity>>(emptyList())
            override suspend fun getByIdOnce(clinicId: String, id: String): ExpenseEntity? = null
            override suspend fun getByIdOnce(id: String): ExpenseEntity? = null
            override suspend fun getAllOnce(clinicId: String) = emptyList<ExpenseEntity>()
            override suspend fun getAllOnce() = emptyList<ExpenseEntity>()
            override suspend fun getAllUpdatedSince(clinicId: String, since: Long) = emptyList<ExpenseEntity>()
            override suspend fun upsert(expense: ExpenseEntity): Long {
                throw RuntimeException("DB Error")
            }
            override fun getTotalExpensesFlow(clinicId: String, since: Long) = flowOf<Double>(0.0)
            override fun getTotalExpensesFlow(since: Long) = flowOf<Double>(0.0)
            override fun getTotalExpensesFlow(clinicId: String, since: Long, until: Long?) = flowOf<Double>(0.0)
            override suspend fun getTotalExpensesOnce(clinicId: String, start: Long, end: Long) = 0.0
            override suspend fun delete(clinicId: String, id: String) {}
            override suspend fun delete(id: String) {}
            override suspend fun deleteAllForClinic(clinicId: String) {}
            override suspend fun deleteAll() {}
        }
        val badRepo = ExpenseRepository(
            db,
            failingDao,
            Lazy { mockk<SyncManager>(relaxed = true) },
            sessionManager,
            clock
        )
        val result = badRepo.upsertExpense(expense)
        assertTrue(result is AppResult.Error)
        val pending = db.pendingPushDao().getAll()
        assertEquals(0, pending.size)
    }
}
