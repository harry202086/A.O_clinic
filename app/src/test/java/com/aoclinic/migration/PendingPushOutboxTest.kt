package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PendingPushEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingPushOutboxTest {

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
    fun testPendingPushIsAuthoritativeOutbox() = runBlocking {
        val dao = db.pendingPushDao()
        val entity = PendingPushEntity(
            id = "PUSH_1",
            collection = "patients",
            documentId = "PAT_1",
            dataJson = "{\"id\":\"PAT_1\"}",
            clinicId = "CLINIC_1",
            createdAt = System.currentTimeMillis()
        )

        dao.insert(entity)

        val pending = dao.getAll()
        assertEquals(1, pending.size)
        assertEquals("PUSH_1", pending[0].id)
        assertEquals("patients", pending[0].collection)
        assertEquals("PAT_1", pending[0].documentId)

        dao.delete(pending[0].id)
        assertTrue(dao.getAll().isEmpty())
    }
}
