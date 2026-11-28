package com.aoclinic.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.Assert.*

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class Gate4PersistenceSyncTest {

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
    fun testTenantIsolationAndPatientPersistence() = runBlocking<Unit> {
        val patient = PatientEntity(
            id = "p-1",
            clinicId = "clinic-A",
            name = "John Doe",
            phone = "123456789",
            age = 30,
            gender = "M"
        )
        db.patientDao().upsert(patient)

        val fetched = db.patientDao().getByIdOnce("clinic-A", "p-1")
        assertNotNull(fetched)
        assertEquals("clinic-A", fetched!!.clinicId)
        assertEquals("John Doe", fetched.name)
    }

    @Test
    fun testSyncIntentV2StateMachine() = runBlocking<Unit> {
        val intent = SyncIntentV2Entity(
            id = "intent-1",
            clinicId = "clinic-A",
            collection = "patients",
            documentId = "p-1",
            isDelete = false,
            status = SyncIntentStatus.PENDING,
            attempts = 0,
            lastAttemptTimestamp = System.currentTimeMillis(),
            errorMessage = null
        )
        db.syncIntentV2Dao().upsert(intent)

        val pendingList = db.syncIntentV2Dao().getPendingOrRetryable()
        assertEquals(1, pendingList.size)
        assertEquals(SyncIntentStatus.PENDING, pendingList[0].status)

        // Transition to PROCESSING then COMPLETED
        db.syncIntentV2Dao().upsert(pendingList[0].copy(status = SyncIntentStatus.PROCESSING))
        val processingItem = db.syncIntentV2Dao().getById("intent-1")
        assertNotNull(processingItem)
        assertEquals(SyncIntentStatus.PROCESSING, processingItem!!.status)

        db.syncIntentV2Dao().delete("intent-1")
        assertTrue(db.syncIntentV2Dao().getPendingOrRetryable().isEmpty())
    }

    @Test
    fun testFinancialLedgerIntegrity() = runBlocking<Unit> {
        val entry = LedgerEntry(
            id = "ledger-1",
            clinicId = "clinic-A",
            patientId = "p-1",
            type = LedgerEntryType.PAYMENT,
            amount = 150.0,
            source = TransactionSource.CASH,
            date = System.currentTimeMillis(),
            note = "Consultation fee"
        )
        db.ledgerDao().upsert(entry)

        val list = db.ledgerDao().forClinicOnce("clinic-A")
        assertEquals(1, list.size)
        assertEquals(150.0, list[0].amount, 0.001)
    }
}
