package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.aoclinic.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppDatabaseMigrationTest {

    private val TEST_DB = "migration-149-150-test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
    )

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath(TEST_DB).delete()
    }

    @Test
    fun testMigration149To150DropsSyncIntentsV2AndKeepsData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbPath = context.getDatabasePath(TEST_DB).absolutePath

        // 1. Create database at version 149 using recovered 149.json schema (which includes sync_intents_v2)
        val db149 = helper.createDatabase(dbPath, 149)

        // 2. Insert test data into sync_intents_v2 (real 9-column schema) and patients tables with valid SQL literals
        db149.execSQL("INSERT INTO sync_intents_v2 (id, clinicId, collection, documentId, isDelete, status, attempts, lastAttemptTimestamp, errorMessage) VALUES ('intent_1', 'clinic_1', 'patients', 'pat_1', 0, 'PENDING', 0, 1000, '');")
        db149.execSQL("INSERT INTO patients (id, clinicId, name, age, phone, phoneOwner, medicalHistory, address, assignedDoctorId, isTransferred, createdAt, gender, tags, chronicMeds, surgicalHistory, forbiddenDrugs, hasHeartDisease, hasAllergy, isOnBloodThinners, hasDiabetes, hasHepatitis, hasPregnancy, otherChronicConditions, hasActiveCase, lastVisitDate, syncStatus, lastModifiedBy, financialFingerprint, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId) VALUES ('pat_1', 'clinic_1', 'John Doe', 30, '123456', 'Self', '', '', '', 0, 1000, 'M', '', '', '', '', 0, 0, 0, 0, 0, 0, '', 0, 1000, 'SYNCED', 'device_1', '', 1, 1000, 1, 0, 0, 0, 0, 'device_1');")
        db149.close()

        // 3. Run migration from 149 to 150
        val db150 = helper.runMigrationsAndValidate(dbPath, 150, true, AppDatabase.MIGRATION_149_150)

        // 4. Assert sync_intents_v2 table is gone
        var tableCount = 0
        db150.query("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='sync_intents_v2';").use { cursor ->
            if (cursor.moveToFirst()) {
                tableCount = cursor.getInt(0)
            }
        }
        assertEquals("sync_intents_v2 table must be dropped", 0, tableCount)

        // 5. Assert patients table still exists with its row intact
        var patientName = ""
        db150.query("SELECT name FROM patients WHERE id='pat_1';").use { cursor ->
            if (cursor.moveToFirst()) {
                patientName = cursor.getString(0)
            }
        }
        assertEquals("John Doe", patientName)

        db150.close()

        // 6. Assert database opens at 150 successfully via Room
        val openedDb = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_149_150)
            .allowMainThreadQueries()
            .build()
        
        val count = openedDb.patientDao().getAllOnce("clinic_1").size
        assertTrue("Database opens at 150 and reads data successfully", count > 0)
        openedDb.close()
    }
}
