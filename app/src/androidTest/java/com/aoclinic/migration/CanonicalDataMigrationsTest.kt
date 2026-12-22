package com.aoclinic.migration

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aoclinic.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CanonicalDataMigrationsTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    private fun insertLegacyPatient(
        db: androidx.sqlite.db.SupportSQLiteDatabase,
        id: String,
        name: String,
        medicalHistory: String = "",
        hasHeartDisease: Int = 0
    ) {
        db.execSQL(
            """
            INSERT INTO patients (
                id, clinicId, name, age, phone, medicalHistory, address, assignedDoctorId,
                isTransferred, createdAt, gender, tags, chronicMeds, surgicalHistory,
                forbiddenDrugs, hasHeartDisease, hasAllergy, isOnBloodThinners, hasDiabetes,
                hasHepatitis, hasPregnancy, otherChronicConditions, hasActiveCase, lastVisitDate,
                syncStatus, lastModifiedBy, financialFingerprint, generation, updatedAt, version,
                isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId
            ) VALUES (
                '$id', 'clinic-A', '$name', 30, '555-0100', '$medicalHistory', '', '',
                0, 1000, 'UNKNOWN', '[]', '', '', '', $hasHeartDisease, 0, 0, 0,
                0, 0, '', 0, 0, 'SYNCED', 'TEST', '', 0, 1000, 1, 0, 0, 0, 0, 'TEST_DEVICE'
            )
            """.trimIndent()
        )
    }

    @Test
    fun migration128To129PreservesLegacyPatientHistory() {
        val name = "migration-test-cond-128-129.db"
        helper.createDatabase(name, 128).apply {
            insertLegacyPatient(this, "PAT_MIG", "Migrated Patient", "Keep history")
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 129, true, AppDatabase.MIGRATION_128_129)
        db.query("SELECT * FROM patient_conditions").use { assertTrue(it.columnCount > 0) }
        db.query("SELECT medicalHistory FROM patients WHERE id = 'PAT_MIG'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Keep history", it.getString(0))
        }
        db.close()
    }

    @Test
    fun migration130To131PreservesLegacyPatientHistory() {
        val name = "migration-test-risk-130-131.db"
        helper.createDatabase(name, 130).apply {
            insertLegacyPatient(this, "PAT_MIG_131", "Migrated Patient 131", "Keep history", hasHeartDisease = 1)
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 131, true, AppDatabase.MIGRATION_130_131)
        db.query("SELECT basisFactReferencesJson, ruleId, isSuppressed FROM patient_risks").use {
            assertTrue(it.columnCount > 0)
        }
        db.query("SELECT medicalHistory, hasHeartDisease FROM patients WHERE id = 'PAT_MIG_131'").use {
            assertTrue(it.moveToFirst())
            assertEquals("Keep history", it.getString(0))
            assertEquals(1, it.getInt(1))
        }
        db.close()
    }

    @Test
    fun migration132To133AddsNullableEventAgeWithoutChangingHistory() {
        val name = "migration-test-surg-132-133.db"
        helper.createDatabase(name, 132).apply {
            insertLegacyPatient(this, "PAT_MIG_133", "Patient 133")
            execSQL("INSERT INTO patient_surgical_histories (id, clinicId, patientId, procedureName, datePrecision, verificationStatus, provenanceSource, actorId, actorName, createdAt, updatedAt, version, revisionId, sourceDeviceId, isDeleted, syncStatus) VALUES ('SURG_MIG', 'clinic-A', 'PAT_MIG_133', 'Appendectomy', 'UNKNOWN', 'UNVERIFIED', 'CLINICIAN_ENTERED', 'DOC_1', 'Doc', 1000, 1000, 1, 'REV_1', 'DEV_1', 0, 'SYNCED')")
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 133, true, AppDatabase.MIGRATION_132_133)
        db.query("SELECT ageAtEvent, ageRangeStart, ageRangeEnd FROM patient_surgical_histories WHERE id = 'SURG_MIG'").use {
            assertTrue(it.moveToFirst())
            assertTrue(it.isNull(0))
            assertTrue(it.isNull(1))
            assertTrue(it.isNull(2))
        }
        db.close()
    }

    @Test
    fun migration144To145AddsNullableDateSourceWithoutChangingHistory() {
        val name = "migration-test-cond-144-145.db"
        helper.createDatabase(name, 144).apply {
            insertLegacyPatient(this, "PAT_MIG_145", "Migrated Patient 145")
            execSQL("INSERT INTO patient_conditions (id, clinicId, patientId, conditionName, normalizedName, clinicalStatus, verificationStatus, severity, onsetDate, notes, provenanceSource, actorId, actorName, createdAt, updatedAt, version, revisionId, sourceDeviceId, isDeleted, syncStatus) VALUES ('COND_MIG', 'clinic-A', 'PAT_MIG_145', 'Diabetes', 'diabetes', 'ACTIVE', 'UNVERIFIED', 'MODERATE', 1000, '', 'CLINICIAN_ENTERED', 'DOC_1', 'Doc', 1000, 1000, 1, 'REV_1', 'DEV_1', 0, 'SYNCED')")
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 145, true, AppDatabase.MIGRATION_144_145)
        db.query("SELECT dateSource FROM patient_conditions WHERE id = 'COND_MIG'").use {
            assertTrue(it.moveToFirst())
            assertTrue(it.isNull(0))
        }
        db.close()
    }
}
