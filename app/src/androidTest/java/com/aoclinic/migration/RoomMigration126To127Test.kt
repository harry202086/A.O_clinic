package com.aoclinic.migration

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aoclinic.data.db.AppDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigration126To127Test {

    private val TEST_DB = "migration-test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate126To127() {
        helper.createDatabase(TEST_DB, 126).apply {
            execSQL("""
                INSERT INTO patients (
                    id, clinicId, name, age, phone, medicalHistory, address, assignedDoctorId,
                    isTransferred, createdAt, gender, tags, chronicMeds, surgicalHistory,
                    forbiddenDrugs, hasHeartDisease, hasAllergy, isOnBloodThinners, hasDiabetes,
                    hasHepatitis, hasPregnancy, otherChronicConditions, hasActiveCase, lastVisitDate,
                    syncStatus, lastModifiedBy, financialFingerprint, generation, updatedAt, version,
                    isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId
                ) VALUES (
                    'PAT_1', 'clinic-A', 'John Doe', 30, '555-0100', '', '', '',
                    0, 1000, 'UNKNOWN', '[]', '', '', '', 0, 0, 0, 0,
                    0, 0, '', 0, 0, 'SYNCED', 'TEST', '', 0, 1000, 1, 0, 0, 0, 0, 'TEST_DEVICE'
                )
            """)
            close()
        }

        val migratedDb = helper.runMigrationsAndValidate(TEST_DB, 127, true, AppDatabase.MIGRATION_126_127)

        val cursor = migratedDb.query("SELECT * FROM patients WHERE id = 'PAT_1'")
        assertTrue(cursor.moveToFirst())
        assertEquals("John Doe", cursor.getString(cursor.getColumnIndexOrThrow("name")))
        cursor.close()

        val tableCursor = migratedDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('patient_medications', 'patient_medication_history', 'patient_medication_conflicts')")
        var tableCount = 0
        while (tableCursor.moveToNext()) {
            tableCount++
        }
        tableCursor.close()
        assertEquals(3, tableCount)
        migratedDb.close()
    }
}
