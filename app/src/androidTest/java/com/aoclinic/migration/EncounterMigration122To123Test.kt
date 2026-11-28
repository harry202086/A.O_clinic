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
class EncounterMigration122To123Test {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun testMigration122To123DeterministicHistoricalClassification() {
        val dbName = "test-migration-122-123.db"
        val now = System.currentTimeMillis()
        val oldTimestamp = 1_000_000_000_000L // Historical date

        // 1. Create database at version 122 with pre-migration visits
        helper.createDatabase(dbName, 122).apply {
            execSQL("""
                INSERT INTO visits (id, patientId, clinicId, patientName, visitDate, complaint, notes, treatmentPlan, prescription, isClosed, syncStatus, lastModifiedBy, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId)
                VALUES ('VIS_A', 'PAT_1', 'CLINIC_A', 'Patient A', $now, '', '', '', '', 1, 'SYNCED', 'dev-1', 0, $now, 1, 0, 0, 0, 0, 'dev-1')
            """)
            execSQL("""
                INSERT INTO visits (id, patientId, clinicId, patientName, visitDate, complaint, notes, treatmentPlan, prescription, isClosed, syncStatus, lastModifiedBy, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId)
                VALUES ('VIS_B', 'PAT_1', 'CLINIC_A', 'Patient B', $oldTimestamp, '', '', '', '', 1, 'SYNCED', 'dev-1', 0, $oldTimestamp, 1, 0, 0, 0, 0, 'dev-1')
            """)
            execSQL("""
                INSERT INTO visits (id, patientId, clinicId, patientName, visitDate, complaint, notes, treatmentPlan, prescription, isClosed, syncStatus, lastModifiedBy, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId)
                VALUES ('VIS_C', 'PAT_1', 'CLINIC_A', 'Patient C', $now, '', '', '', '', 0, 'SYNCED', 'dev-1', 0, $now, 1, 0, 0, 0, 0, 'dev-1')
            """)
            execSQL("""
                INSERT INTO visits (id, patientId, clinicId, patientName, visitDate, complaint, notes, treatmentPlan, prescription, isClosed, syncStatus, lastModifiedBy, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId)
                VALUES ('VIS_D', 'PAT_1', 'CLINIC_A', 'Patient D', $oldTimestamp, '', '', '', '', 0, 'SYNCED', 'dev-1', 0, $oldTimestamp, 1, 0, 0, 0, 0, 'dev-1')
            """)
            close()
        }

        // 2. Run MIGRATION_122_123
        val db = helper.runMigrationsAndValidate(dbName, 123, true, AppDatabase.MIGRATION_122_123)

        // 3. Verify deterministic post-migration statuses
        val cursorA = db.query("SELECT status, isClosed FROM visits WHERE id = 'VIS_A'")
        assertTrue(cursorA.moveToFirst())
        assertEquals("COMPLETED", cursorA.getString(0))
        assertEquals(1, cursorA.getInt(1))
        cursorA.close()

        val cursorB = db.query("SELECT status, isClosed FROM visits WHERE id = 'VIS_B'")
        assertTrue(cursorB.moveToFirst())
        assertEquals("COMPLETED", cursorB.getString(0))
        assertEquals(1, cursorB.getInt(1))
        cursorB.close()

        val cursorC = db.query("SELECT status, isClosed FROM visits WHERE id = 'VIS_C'")
        assertTrue(cursorC.moveToFirst())
        assertEquals("UNKNOWN", cursorC.getString(0))
        assertEquals(0, cursorC.getInt(1))
        cursorC.close()

        val cursorD = db.query("SELECT status, isClosed FROM visits WHERE id = 'VIS_D'")
        assertTrue(cursorD.moveToFirst())
        assertEquals("UNKNOWN", cursorD.getString(0))
        assertEquals(0, cursorD.getInt(1))
        cursorD.close()

        db.close()
    }
}
