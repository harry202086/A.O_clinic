package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.DiagnosisRepository
import com.aoclinic.domain.*
import com.aoclinic.system.SyncManager
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SixTablesOutboxAndCanalsSyncTest {

    private lateinit var db: AppDatabase
    private lateinit var diagnosisRepo: DiagnosisRepository
    private lateinit var sessionManager: com.aoclinic.system.SessionManager

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
    )

    private val TEST_DB: String by lazy {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val f = c.getDatabasePath("migration-141-142-test.db")
        f.parentFile?.mkdirs()
        f.absolutePath
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        sessionManager = mockk(relaxed = true)
        diagnosisRepo = DiagnosisRepository(
            db.clinicDiagnosisCatalogDao(),
            db.toothDiagnosisDao(),
            db.diagnosisProcedureLinkDao(),
            db.pendingPushDao(),
            db
        )
    }

    @After
    fun tearDown() {
        try {
            db.close()
            java.io.File(TEST_DB).delete()
        } catch (_: Exception) {}
    }

    @Test
    fun testDiagnosisRepositoryRealWorkflowAndDeletionTombstone() = runBlocking {
        val clinicId = "clinic_test"
        val patientId = "pat_1"

        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))

        // Call real DiagnosisRepository method
        diagnosisRepo.setDiagnoses(
            clinicId = clinicId,
            patientId = patientId,
            toothNumber = 16,
            names = listOf("Pulpitis"),
            procedure = null
        )
        diagnosisRepo.recordPickedLink(clinicId, "Pulpitis", ProcedureType.RCT)

        val pending = db.pendingPushDao().getAll()
        val collections = pending.map { it.collection }.toSet()
        assertTrue(collections.contains("tooth_diagnoses"))
        assertTrue(collections.contains("clinic_diagnosis_catalog"))
        assertTrue(collections.contains("diagnosis_procedure_links"))

        // Test deletion tombstone workflow
        diagnosisRepo.setDiagnoses(
            clinicId = clinicId,
            patientId = patientId,
            toothNumber = 16,
            names = emptyList(),
            procedure = ProcedureType.RCT
        )

        val diags = db.toothDiagnosisDao().getPatientDiagnosesOnce(clinicId, patientId)
        assertTrue(diags.isEmpty())

        val tombstonePush = db.pendingPushDao().getAll().find { it.collection == "tooth_diagnoses" }
        assertNotNull(tombstonePush)
        val tombstoneEntity = db.toothDiagnosisDao().getByIdOnce(tombstonePush!!.documentId)
        assertNotNull(tombstoneEntity)
        assertTrue(tombstoneEntity!!.isDeleted)
    }

    @Test
    fun testSyncManagerApplyRemoteCanalsLatestWins() = runBlocking {
        val clinicId = "clinic_test"
        val patientId = "pat_1"
        val visitId = "visit_1"
        val toothRecordId = "rec_1"
        val sessionId = "sess_1"

        db.patientDao().upsert(PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient"))
        db.visitDao().upsert(VisitEntity(id = visitId, patientId = patientId, clinicId = clinicId, visitDate = System.currentTimeMillis()))
        db.toothRecordDao().upsert(
            ToothRecordEntity(
                id = toothRecordId,
                clinicId = clinicId,
                visitId = visitId,
                toothNumber = 16,
                procedureType = ProcedureType.RCT,
                status = RecordStatus.ACTIVE,
                creationTimestamp = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
        db.treatmentSessionDao().upsert(
            TreatmentSessionEntity(id = sessionId, procedureId = toothRecordId, visitId = visitId, timestamp = System.currentTimeMillis(), notes = "Session")
        )

        val canalId = "cnl_remote_1"
        val oldCanal = CanalEntity(id = canalId, sessionId = sessionId, name = "MB", workingLengthMm = "20", obturated = false, timestamp = 1000L)
        db.canalDao().upsert(oldCanal)

        val realSyncManager = SyncManager(
            ApplicationProvider.getApplicationContext(),
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            mockk(relaxed = true), mockk(relaxed = true), { mockk(relaxed = true) },
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
        )

        val remoteCanal = CanalEntity(id = canalId, sessionId = sessionId, name = "MB", workingLengthMm = "22", obturated = true, timestamp = 2000L)
        val doc = mockk<DocumentSnapshot>(relaxed = true)
        every { doc.toObject(CanalEntity::class.java) } returns remoteCanal
        every { doc.id } returns canalId

        realSyncManager.applyRemoteCanals(doc, canalId, clinicId)

        val updated = db.canalDao().getByIdOnce(canalId)
        assertNotNull(updated)
        assertEquals("22", updated?.workingLengthMm)
        assertTrue(updated!!.obturated)
        assertEquals(2000L, updated.timestamp)
    }

    @Test
    fun testMigration141To142() {
        helper.createDatabase(TEST_DB, 141).close()
        helper.runMigrationsAndValidate(TEST_DB, 142, true, AppDatabase.MIGRATION_141_142).close()
    }
}
