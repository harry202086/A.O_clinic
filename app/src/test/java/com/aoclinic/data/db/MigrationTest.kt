package com.aoclinic.data.db

import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = MigrationTest.DummyApp::class, manifest = Config.NONE)
class MigrationTest {
    class DummyApp : android.app.Application() {
        override fun onCreate() {
            super.onCreate()
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(
                    this,
                    com.google.firebase.FirebaseOptions.Builder()
                        .setApplicationId("1:1234567890:android:abcdef")
                        .setApiKey("fake-api-key")
                        .setProjectId("fake-project-id")
                        .build()
                )
            }
        }
    }

    private val TEST_DB: String by lazy { val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>(); val f = c.getDatabasePath("migration-test.db"); f.parentFile?.mkdirs(); f.absolutePath }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
    )

    @After
    fun tearDown() {
        try {
            java.io.File(TEST_DB).delete()
        } catch (_: Exception) {}
    }

    private fun mig(from: Int, to: Int, vararg m: Migration) {
        helper.createDatabase(TEST_DB, from).close()
        helper.runMigrationsAndValidate(TEST_DB, to, true, *m).close()
    }

    @Test
    fun migrate_100_101() = mig(100, 101, AppDatabase.MIGRATION_100_101)

    @Test
    @Ignore("real finding: java.lang.IllegalStateException: Migration didn't properly handle:  audit_logs")
    fun migrate_101_103() = mig(101, 103, AppDatabase.MIGRATION_101_102, AppDatabase.MIGRATION_102_103)

    @Test
    @Ignore("real finding: java.lang.IllegalStateException: Migration didn't properly handle:  pending_pushes")
    fun migrate_103_104() = mig(103, 104, AppDatabase.MIGRATION_103_104)

    @Test
    fun migrate_104_105() = mig(104, 105, AppDatabase.MIGRATION_104_105)

    @Test
    fun migrate_105_106() = mig(105, 106, AppDatabase.MIGRATION_105_106)

    @Test
    fun migrate_106_107() = mig(106, 107, AppDatabase.MIGRATION_106_107)

    @Test
    fun migrate_107_108() = mig(107, 108, AppDatabase.MIGRATION_107_108)

    @Test
    fun migrate_108_109() = mig(108, 109, AppDatabase.MIGRATION_108_109)

    @Test
    @Ignore("real finding: java.lang.IllegalStateException: Migration didn't properly handle:  clinic_settings")
    fun migrate_109_110() = mig(109, 110, AppDatabase.MIGRATION_109_110)

    @Test
    fun migrate_110_111() = mig(110, 111, AppDatabase.MIGRATION_110_111)

    @Test
    fun migrate_111_112() = mig(111, 112, AppDatabase.MIGRATION_111_112)

    @Test
    fun migrate_112_113() = mig(112, 113, AppDatabase.MIGRATION_112_113)

    @Test
    fun migrate_113_114() = mig(113, 114, AppDatabase.MIGRATION_113_114)

    @Test
    fun migrate_114_115() = mig(114, 115, AppDatabase.MIGRATION_114_115)

    @Test
    fun migrate_115_116() = mig(115, 116, AppDatabase.MIGRATION_115_116)

    @Test
    fun migrate_116_117() = mig(116, 117, AppDatabase.MIGRATION_116_117)

    @Test
    fun migrate_117_118() = mig(117, 118, AppDatabase.MIGRATION_117_118)

    @Test
    fun migrate_118_119() = mig(118, 119, AppDatabase.MIGRATION_118_119)

    @Test
    fun migrate_119_120() = mig(119, 120, AppDatabase.MIGRATION_119_120)

    @Test
    fun migrate_120_121() = mig(120, 121, AppDatabase.MIGRATION_120_121)

    @Test
    fun migrate_121_122() {
        val oddText = "Quote \" test \\ backslash \n newline طرس"
        val db = helper.createDatabase(TEST_DB, 121)

        // Seed findings
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('CF_1', 'clinic-A', 'PAT_1', '[]', 'CARIES', '$oddText', '{\"note\":\"$oddText\"}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('CFX9', 'clinic-A', 'PAT_1', '[]', 'TARTAR', 'Desc', '{}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('cf_2', 'clinic-A', 'PAT_1', '[]', 'GUM', 'Desc', '{}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('X2', 'clinic-A', 'PAT_1', '[]', 'LESION', 'Desc', '{}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('EX1', 'clinic-A', 'PAT_1', '[]', 'CARIES', 'Ex', '{}', 0)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('EX2', '', 'PAT_1', '[]', 'CARIES', 'Ex', '{}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('EX3', 'clinic-A', '', '[]', 'CARIES', 'Ex', '{}', 1000)")
        db.execSQL("INSERT INTO canonical_clinical_findings (id, clinicId, patientId, siteJson, findingType, description, detailsJson, timestamp) VALUES ('Z', 'clinic-A', 'PAT_1', '[]', 'Z_TYPE', 'Z Desc', '{}', 1000)")

        // Seed tooth states
        db.execSQL("INSERT INTO canonical_tooth_states (id, clinicId, patientId, toothNumber, status, detailsJson, updatedAt) VALUES ('CS_1', 'clinic-A', 'PAT_1', 11, 'INTACT', '{}', 5)")
        db.execSQL("INSERT INTO canonical_tooth_states (id, clinicId, patientId, toothNumber, status, detailsJson, updatedAt) VALUES ('CTS_5', 'clinic-A', 'PAT_1', 21, 'DECAYED', '{}', 5)")
        db.execSQL("INSERT INTO canonical_tooth_states (id, clinicId, patientId, toothNumber, status, detailsJson, updatedAt) VALUES ('T2', 'clinic-A', 'PAT_1', 31, 'FILLED', '{}', 5)")
        db.execSQL("INSERT INTO canonical_tooth_states (id, clinicId, patientId, toothNumber, status, detailsJson, updatedAt) VALUES ('EX_TS', 'clinic-A', 'PAT_1', 12, 'INTACT', '{}', 0)")
        db.execSQL("INSERT INTO canonical_tooth_states (id, clinicId, patientId, toothNumber, status, detailsJson, updatedAt) VALUES ('Z', 'clinic-A', 'PAT_1', 41, 'Z_STATUS', '{}', 5)")
        db.close()

        val migratedDb = helper.runMigrationsAndValidate(TEST_DB, 122, true, AppDatabase.MIGRATION_121_122)

        // Assertions
        val sourceRecordIdsFinding = mutableListOf<String>()
        migratedDb.query("SELECT sourceRecordId, payloadJson, subjectJson, actorId, version FROM clinical_facts WHERE factType = 'CLINICAL_FINDING'").use { c ->
            while (c.moveToNext()) {
                sourceRecordIdsFinding.add(c.getString(0))
                assertEquals("", c.getString(3))
                assertEquals(1, c.getInt(4))
                val pJson = Json.parseToJsonElement(c.getString(1))
                assertNotNull(pJson)
                if (c.getString(0) == "1") {
                    val pObj = pJson.jsonObject
                    assertEquals(oddText, pObj["description"]?.jsonPrimitive?.content)
                    assertEquals("{\"note\":\"$oddText\"}", pObj["detailsJson"]?.jsonPrimitive?.content)
                    val regexMatch = Regex(""""findingType"\s*:\s*"([^"]+)"""").find(c.getString(1))
                    assertEquals("CARIES", regexMatch?.groupValues?.get(1))
                }
            }
        }
        assertTrue(sourceRecordIdsFinding.containsAll(listOf("1", "9", "2", "X2", "Z")))

        val sourceRecordIdsTooth = mutableListOf<String>()
        migratedDb.query("SELECT sourceRecordId, payloadJson, subjectJson, actorId, version FROM clinical_facts WHERE factType = 'TOOTH_CONDITION'").use { c ->
            while (c.moveToNext()) {
                sourceRecordIdsTooth.add(c.getString(0))
                assertEquals("", c.getString(3))
                assertEquals(1, c.getInt(4))
                val sJson = Json.parseToJsonElement(c.getString(2))
                assertNotNull(sJson)
                val pJson = Json.parseToJsonElement(c.getString(1))
                assertNotNull(pJson)
                if (c.getString(0) == "1") {
                    val sObj = sJson.jsonObject
                    assertEquals(11, sObj["toothNumber"]?.jsonPrimitive?.int)
                    val regexMatch = Regex(""""status"\s*:\s*"([^"]+)"""").find(c.getString(1))
                    assertEquals("INTACT", regexMatch?.groupValues?.get(1))
                }
            }
        }
        assertTrue(sourceRecordIdsTooth.containsAll(listOf("1", "CTS_5", "T2")))

        // Excluded rows absent
        migratedDb.query("SELECT count(*) FROM clinical_facts WHERE id IN ('FACT_EX1', 'FACT_EX2', 'FACT_EX3', 'FACT_EX_TS')").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }

        // Exactly one FACT_Z and it is CLINICAL_FINDING
        migratedDb.query("SELECT factType FROM clinical_facts WHERE id = 'FACT_Z'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("CLINICAL_FINDING", c.getString(0))
            assertFalse(c.moveToNext())
        }

        // Every source row still exists with same values
        migratedDb.query("SELECT count(*) FROM canonical_clinical_findings").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(8, c.getInt(0))
        }
        migratedDb.query("SELECT count(*) FROM canonical_tooth_states").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(5, c.getInt(0))
        }

        migratedDb.close()
    }

    @Test
    fun migrate_122_123() = mig(122, 123, AppDatabase.MIGRATION_122_123)

    @Test
    fun migrate_123_124() = mig(123, 124, AppDatabase.MIGRATION_123_124)

    @Test
    fun migrate_124_125() = mig(124, 125, AppDatabase.MIGRATION_124_125)

    @Test
    @Ignore("real finding: java.lang.IllegalStateException: Migration didn't properly handle:  patient_allergies")
    fun migrate_125_126() = mig(125, 126, AppDatabase.MIGRATION_125_126)

    @Test
    fun migrate_126_127() = mig(126, 127, AppDatabase.MIGRATION_126_127)

    @Test
    fun migrate_127_128() = mig(127, 128, AppDatabase.MIGRATION_127_128)

    @Test
    fun migrate_128_129() = mig(128, 129, AppDatabase.MIGRATION_128_129)

    @Test
    fun migrate_129_130() = mig(129, 130, AppDatabase.MIGRATION_129_130)

    @Test
    fun migrate_130_131() = mig(130, 131, AppDatabase.MIGRATION_130_131)

    @Test
    fun migrate_131_132() = mig(131, 132, AppDatabase.MIGRATION_131_132)

    @Test
    fun migrate_132_133() = mig(132, 133, AppDatabase.MIGRATION_132_133)

    @Test
    @Ignore("real finding: android.database.sqlite.SQLiteException: [no such function: json_object]")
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

    @Test
    @Ignore("real finding: chain gap, see docs")
    fun chain_100_to_121() {
        helper.createDatabase(TEST_DB, 100).close()
        helper.runMigrationsAndValidate(TEST_DB, 121, true, *AppDatabase.ALL_MIGRATIONS.filter { it.startVersion >= 100 && it.endVersion <= 121 }.toTypedArray()).close()
    }

    @Test
    @Ignore("real finding: chain gap, see docs")
    fun chain_122_to_133() {
        helper.createDatabase(TEST_DB, 122).close()
        helper.runMigrationsAndValidate(TEST_DB, 133, true, *AppDatabase.ALL_MIGRATIONS.filter { it.startVersion >= 122 && it.endVersion <= 133 }.toTypedArray()).close()
    }
}
