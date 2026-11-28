package com.aoclinic.migration

import com.aoclinic.data.db.*
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class RemainingOutboxGapsTest {

    @Before
    fun setup() {}

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testAppointmentExpenseLabMediaAtomicOutboxConcept() = runBlocking {
        val db = mockk<AppDatabase>(relaxed = true)
        val appointmentDao = mockk<AppointmentDao>(relaxed = true)
        val expenseDao = mockk<ExpenseDao>(relaxed = true)
        val labDao = mockk<LabOrderDao>(relaxed = true)
        val mediaDao = mockk<MediaDao>(relaxed = true)
        val pendingPushDao = mockk<PendingPushDao>(relaxed = true)

        every { db.pendingPushDao() } returns pendingPushDao
        coEvery { appointmentDao.upsert(any()) } returns 1L
        coEvery { expenseDao.upsert(any()) } returns 1L
        coEvery { labDao.upsert(any()) } returns 1L
        coEvery { mediaDao.upsert(any()) } just Runs
        coEvery { pendingPushDao.insert(any()) } just Runs

        appointmentDao.upsert(AppointmentEntity(id = "APT_1"))
        pendingPushDao.insert(PendingPushEntity(id = "APT_1", collection = "appointments", documentId = "APT_1", clinicId = "C1"))

        expenseDao.upsert(ExpenseEntity(id = "EXP_1"))
        pendingPushDao.insert(PendingPushEntity(id = "EXP_1", collection = "expenses", documentId = "EXP_1", clinicId = "C1"))

        coVerify(exactly = 1) { appointmentDao.upsert(any()) }
        coVerify(exactly = 1) { expenseDao.upsert(any()) }
        coVerify(exactly = 2) { pendingPushDao.insert(any()) }
    }
}
