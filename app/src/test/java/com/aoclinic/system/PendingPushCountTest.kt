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
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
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
}
