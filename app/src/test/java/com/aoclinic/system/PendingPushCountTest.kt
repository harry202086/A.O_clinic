package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingPushCountTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = runBlocking {
        kotlinx.coroutines.yield()
        db.close()
    }

    @Test
    fun testPendingPushCountFlow() = runBlocking {
        val dao = db.pendingPushDao()

        val push1 = PendingPushEntity(id = "PUSH_1", collection = "patients", documentId = "P1", status = PendingPushStatus.PENDING)
        val push2 = PendingPushEntity(id = "PUSH_2", collection = "memos", documentId = "M1", status = PendingPushStatus.PENDING)
        val push3 = PendingPushEntity(id = "PUSH_3", collection = "expenses", documentId = "E1", status = PendingPushStatus.AUTHORIZATION_BLOCKED)

        dao.insert(push1)
        dao.insert(push2)
        dao.insert(push3)

        val count = dao.countPendingFlow().first()
        assertEquals(2, count)
    }

    @Test
    fun testReviewableQueries() = runBlocking {
        val dao = db.pendingPushDao()

        val push1 = PendingPushEntity(id = "P1", collection = "patients", documentId = "1", status = PendingPushStatus.PENDING, createdAt = 100L)
        val push2 = PendingPushEntity(id = "P2", collection = "patients", documentId = "2", status = PendingPushStatus.PERMANENT_FAILURE, createdAt = 200L)
        val push3 = PendingPushEntity(id = "P3", collection = "patients", documentId = "3", status = PendingPushStatus.AUTHORIZATION_BLOCKED, createdAt = 300L)

        dao.insert(push1)
        dao.insert(push2)
        dao.insert(push3)

        val count = dao.countReviewableFlow().first()
        assertEquals(2, count)

        val reviewable = dao.getReviewableFlow().first()
        assertEquals(2, reviewable.size)
        assertEquals("P3", reviewable[0].id)
        assertEquals("P2", reviewable[1].id)
    }
}
