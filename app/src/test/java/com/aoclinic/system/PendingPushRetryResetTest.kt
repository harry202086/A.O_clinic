package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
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
class PendingPushRetryResetTest {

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
    fun testResetAttemptsAndStatusResetsAttemptsToZeroAndStatusToPending() = runBlocking {
        val push = PendingPushEntity(
            id = "PUSH_1",
            uid = "doc-1",
            clinicId = "clinic-A",
            collection = "patients",
            documentId = "PAT_1",
            attempts = 8,
            status = PendingPushStatus.AUTHORIZATION_BLOCKED
        )
        db.pendingPushDao().insert(push)

        db.pendingPushDao().resetAttemptsAndStatus("PUSH_1", PendingPushStatus.PENDING)

        val updated = db.pendingPushDao().getPendingPush("patients", "PAT_1")
        assertNotNull(updated)
        assertEquals(0, updated!!.attempts)
        assertEquals(PendingPushStatus.PENDING, updated.status)
    }

    @Test
    fun testRequeueBlockedForSessionResetsTargetClinicAndLeavesOtherClinicUntouched() = runBlocking {
        val pushA = PendingPushEntity(
            id = "PUSH_A",
            uid = "doc-1",
            clinicId = "clinic-A",
            collection = "patients",
            documentId = "PAT_A",
            attempts = 8,
            status = PendingPushStatus.AUTHORIZATION_BLOCKED
        )
        val pushB = PendingPushEntity(
            id = "PUSH_B",
            uid = "doc-1",
            clinicId = "clinic-B",
            collection = "patients",
            documentId = "PAT_B",
            attempts = 8,
            status = PendingPushStatus.AUTHORIZATION_BLOCKED
        )
        db.pendingPushDao().insert(pushA)
        db.pendingPushDao().insert(pushB)

        val count = db.pendingPushDao().requeueBlockedForSession("doc-1", "clinic-A")
        assertEquals(1, count)

        val reloadedA = db.pendingPushDao().getPendingPush("patients", "PAT_A")
        assertNotNull(reloadedA)
        assertEquals(0, reloadedA!!.attempts)
        assertEquals(PendingPushStatus.PENDING, reloadedA.status)

        val reloadedB = db.pendingPushDao().getPendingPush("patients", "PAT_B")
        assertNotNull(reloadedB)
        assertEquals(8, reloadedB!!.attempts)
        assertEquals(PendingPushStatus.AUTHORIZATION_BLOCKED, reloadedB.status)
    }
}
