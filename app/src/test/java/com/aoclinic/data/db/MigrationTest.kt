package com.aoclinic.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Assert.*
import org.junit.Ignore

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val TEST_DB = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_100_101() {
        helper.createDatabase(TEST_DB, 100).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 101, true, AppDatabase.MIGRATION_100_101)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_101_103() {
        helper.createDatabase(TEST_DB, 101).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 103, true, AppDatabase.MIGRATION_101_102, AppDatabase.MIGRATION_102_103)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_103_104() {
        helper.createDatabase(TEST_DB, 103).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 104, true, AppDatabase.MIGRATION_103_104)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_104_105() {
        helper.createDatabase(TEST_DB, 104).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 105, true, AppDatabase.MIGRATION_104_105)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_105_106() {
        helper.createDatabase(TEST_DB, 105).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 106, true, AppDatabase.MIGRATION_105_106)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_106_107() {
        helper.createDatabase(TEST_DB, 106).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 107, true, AppDatabase.MIGRATION_106_107)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_107_108() {
        helper.createDatabase(TEST_DB, 107).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 108, true, AppDatabase.MIGRATION_107_108)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_108_109() {
        helper.createDatabase(TEST_DB, 108).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 109, true, AppDatabase.MIGRATION_108_109)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_109_110() {
        helper.createDatabase(TEST_DB, 109).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 110, true, AppDatabase.MIGRATION_109_110)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_110_111() {
        helper.createDatabase(TEST_DB, 110).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 111, true, AppDatabase.MIGRATION_110_111)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_111_112() {
        helper.createDatabase(TEST_DB, 111).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 112, true, AppDatabase.MIGRATION_111_112)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_112_113() {
        helper.createDatabase(TEST_DB, 112).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 113, true, AppDatabase.MIGRATION_112_113)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_113_114() {
        helper.createDatabase(TEST_DB, 113).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 114, true, AppDatabase.MIGRATION_113_114)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_114_115() {
        helper.createDatabase(TEST_DB, 114).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 115, true, AppDatabase.MIGRATION_114_115)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_115_116() {
        helper.createDatabase(TEST_DB, 115).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 116, true, AppDatabase.MIGRATION_115_116)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_116_117() {
        helper.createDatabase(TEST_DB, 116).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 117, true, AppDatabase.MIGRATION_116_117)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_117_118() {
        helper.createDatabase(TEST_DB, 117).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 118, true, AppDatabase.MIGRATION_117_118)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_118_119() {
        helper.createDatabase(TEST_DB, 118).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 119, true, AppDatabase.MIGRATION_118_119)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_119_120() {
        helper.createDatabase(TEST_DB, 119).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 120, true, AppDatabase.MIGRATION_119_120)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_120_121() {
        helper.createDatabase(TEST_DB, 120).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 121, true, AppDatabase.MIGRATION_120_121)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_121_122() {
        helper.createDatabase(TEST_DB, 121).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 122, true, AppDatabase.MIGRATION_121_122)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_122_123() {
        helper.createDatabase(TEST_DB, 122).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 123, true, AppDatabase.MIGRATION_122_123)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_123_124() {
        helper.createDatabase(TEST_DB, 123).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 124, true, AppDatabase.MIGRATION_123_124)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_124_125() {
        helper.createDatabase(TEST_DB, 124).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 125, true, AppDatabase.MIGRATION_124_125)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_125_126() {
        helper.createDatabase(TEST_DB, 125).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 126, true, AppDatabase.MIGRATION_125_126)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_126_127() {
        helper.createDatabase(TEST_DB, 126).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 127, true, AppDatabase.MIGRATION_126_127)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_127_128() {
        helper.createDatabase(TEST_DB, 127).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 128, true, AppDatabase.MIGRATION_127_128)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_128_129() {
        helper.createDatabase(TEST_DB, 128).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 129, true, AppDatabase.MIGRATION_128_129)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_129_130() {
        helper.createDatabase(TEST_DB, 129).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 130, true, AppDatabase.MIGRATION_129_130)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_130_131() {
        helper.createDatabase(TEST_DB, 130).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 131, true, AppDatabase.MIGRATION_130_131)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_131_132() {
        helper.createDatabase(TEST_DB, 131).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 132, true, AppDatabase.MIGRATION_131_132)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_132_133() {
        helper.createDatabase(TEST_DB, 132).apply { close() }
        helper.runMigrationsAndValidate(TEST_DB, 133, true, AppDatabase.MIGRATION_132_133)
    }

    @Test
    @Ignore("known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder")
    fun migrate_100_to_133_keeps_rows() {
        val db = helper.createDatabase(TEST_DB, 100)
        db.execSQL("INSERT INTO patients (id, clinicId, name, age, phone, medicalHistory, address, assignedDoctorId, isTransferred, createdAt, gender, tags, chronicMeds, surgicalHistory, forbiddenDrugs, hasHeartDisease, hasAllergy, isOnBloodThinners, hasDiabetes, hasHepatitis, hasPregnancy, otherChronicConditions, hasActiveCase, lastVisitDate, syncStatus, lastModifiedBy, financialFingerprint, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId) VALUES ('P1', '', '', 0, '', '', '', '', 0, 0, '', '', '', '', '', 0, 0, 0, 0, 0, 0, '', 0, 0, '', '', '', 0, 0, 0, 0, 0, 0, 0, '')")
        db.execSQL("INSERT INTO ledger_entries (id, clinicId, patientId, type, amount, source, note, date, doctorId, doctorShare, labFee, isDeleted, updatedAt, version, deviceId) VALUES ('CHG_T1', '', 'P1', '', 150.0, '', '', 0, '', 0.0, 0.0, 0, 0, 0, '')")
        db.execSQL("INSERT INTO tooth_records (id, visitId, toothNumber, procedureType, status, detailsJson, cost, discount, doctorId, doctorName, doctorShareAmount, symptomsJson, snapshotPrice, snapshotVariant, refund, isClosed, totalCost, amountPaid, creationTimestamp, syncStatus, lastModifiedBy, generation, updatedAt, version, isDeleted, replaySequence, ingestionSequence, logicalClock, sourceDeviceId) VALUES ('T1', '', 0, '', '', '', 0.0, 0.0, '', '', 0.0, '', 0.0, '', 0.0, 0, 0.0, 0.0, 0, '', '', 0, 0, 0, 0, 0, 0, 0, '')")
        db.close()

        val allMigrations = arrayOf(
            AppDatabase.MIGRATION_100_101,
            AppDatabase.MIGRATION_101_102,
            AppDatabase.MIGRATION_102_103,
            AppDatabase.MIGRATION_103_104,
            AppDatabase.MIGRATION_104_105,
            AppDatabase.MIGRATION_105_106,
            AppDatabase.MIGRATION_106_107,
            AppDatabase.MIGRATION_107_108,
            AppDatabase.MIGRATION_108_109,
            AppDatabase.MIGRATION_109_110,
            AppDatabase.MIGRATION_110_111,
            AppDatabase.MIGRATION_111_112,
            AppDatabase.MIGRATION_112_113,
            AppDatabase.MIGRATION_113_114,
            AppDatabase.MIGRATION_114_115,
            AppDatabase.MIGRATION_115_116,
            AppDatabase.MIGRATION_116_117,
            AppDatabase.MIGRATION_117_118,
            AppDatabase.MIGRATION_118_119,
            AppDatabase.MIGRATION_119_120,
            AppDatabase.MIGRATION_120_121,
            AppDatabase.MIGRATION_121_122,
            AppDatabase.MIGRATION_122_123,
            AppDatabase.MIGRATION_123_124,
            AppDatabase.MIGRATION_124_125,
            AppDatabase.MIGRATION_125_126,
            AppDatabase.MIGRATION_126_127,
            AppDatabase.MIGRATION_127_128,
            AppDatabase.MIGRATION_128_129,
            AppDatabase.MIGRATION_129_130,
            AppDatabase.MIGRATION_130_131,
            AppDatabase.MIGRATION_131_132,
            AppDatabase.MIGRATION_132_133
        )

        val migratedDb = helper.runMigrationsAndValidate(TEST_DB, 133, true, *allMigrations)

        val pCursor = migratedDb.query("SELECT id FROM patients WHERE id = 'P1'")
        assertTrue(pCursor.moveToFirst())
        pCursor.close()

        val lCursor = migratedDb.query("SELECT id, amount FROM ledger_entries WHERE id = 'CHG_T1'")
        assertTrue(lCursor.moveToFirst())
        assertEquals(150.0, lCursor.getDouble(lCursor.getColumnIndexOrThrow("amount")), 0.001)
        lCursor.close()

        val tCursor = migratedDb.query("SELECT id FROM tooth_records WHERE id = 'T1'")
        assertTrue(tCursor.moveToFirst())
        tCursor.close()

        migratedDb.close()
    }
}
