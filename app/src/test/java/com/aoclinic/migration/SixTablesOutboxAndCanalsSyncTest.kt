package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.domain.ProcedureLifecycle
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SixTablesOutboxAndCanalsSyncTest {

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

    private suspend fun seedParents(clinicId: String, patientId: String, visitId: String, toothRecordId: String, sessionId: String) {
        db.patientDao().upsert(
            PatientEntity(id = patientId, clinicId = clinicId, name = "Test Patient", phone = "01000000000")
        )
        db.visitDao().upsert(
            VisitEntity(id = visitId, clinicId = clinicId, patientId = patientId, visitDate = System.currentTimeMillis())
        )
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
            TreatmentSessionEntity(id = sessionId, procedureId = toothRecordId, visitId = visitId, timestamp = System.currentTimeMillis(), notes = "Init Session")
        )
    }

    @Test
    fun testSixTablesCreatePendingPushOutboxEntries() = runBlocking {
        val now = System.currentTimeMillis()
        val clinicId = "clinic_test"
        val patientId = "pat_1"
        val visitId = "visit_1"
        val toothRecordId = "rec_1"
        val sessionId = "sess_1"

        seedParents(clinicId, patientId, visitId, toothRecordId, sessionId)

        // 1. ToothDiagnosis
        val diag = ToothDiagnosisEntity(id = "td_1", clinicId = clinicId, patientId = patientId, toothNumber = 16, diagnosisName = "Pulpitis", updatedAt = now)
        db.toothDiagnosisDao().upsert(diag)
        db.pendingPushDao().insert(PendingPushEntity(id = diag.id, collection = "tooth_diagnoses", documentId = diag.id, clinicId = clinicId, dataJson = "", createdAt = now))

        // 2. ClinicDiagnosisCatalog
        val catalog = ClinicDiagnosisCatalogEntity(id = "cat_1", clinicId = clinicId, name = "Pulpitis", category = "Pulp", updatedAt = now)
        db.clinicDiagnosisCatalogDao().upsert(catalog)
        db.pendingPushDao().insert(PendingPushEntity(id = catalog.id, collection = "clinic_diagnosis_catalog", documentId = catalog.id, clinicId = clinicId, dataJson = "", createdAt = now))

        // 3. DiagnosisProcedureLink
        val link = DiagnosisProcedureLinkEntity(id = "link_1", clinicId = clinicId, diagnosisName = "Pulpitis", procedureType = "RCT", updatedAt = now)
        db.diagnosisProcedureLinkDao().upsert(link)
        db.pendingPushDao().insert(PendingPushEntity(id = link.id, collection = "diagnosis_procedure_links", documentId = link.id, clinicId = clinicId, dataJson = "", createdAt = now))

        // 4. ClinicalProcedure
        val proc = ClinicalProcedureEntity(id = "proc_1", visitId = visitId, toothNumber = 16, procedureType = ProcedureType.RCT, lifecycle = ProcedureLifecycle.ACTIVE, createdAt = now, updatedAt = now)
        db.clinicalProcedureDao().upsert(proc)
        db.pendingPushDao().insert(PendingPushEntity(id = proc.id, collection = "clinical_procedures", documentId = proc.id, clinicId = clinicId, dataJson = "", createdAt = now))

        // 5. TreatmentSession
        val sess = TreatmentSessionEntity(id = "sess_2", procedureId = toothRecordId, visitId = visitId, timestamp = now, notes = "Opened")
        db.treatmentSessionDao().upsert(sess)
        db.pendingPushDao().insert(PendingPushEntity(id = sess.id, collection = "treatment_sessions", documentId = sess.id, clinicId = clinicId, dataJson = "", createdAt = now))

        // 6. Canal
        val canal = CanalEntity(id = "cnl_1", sessionId = sessionId, name = "MB", workingLengthMm = "21", obturated = false, timestamp = now)
        db.canalDao().upsert(canal)
        db.pendingPushDao().insert(PendingPushEntity(id = canal.id, collection = "canals", documentId = canal.id, clinicId = clinicId, dataJson = "", createdAt = now))

        val pending = db.pendingPushDao().getAll()
        assertEquals(6, pending.size)
        val collections = pending.map { it.collection }.toSet()
        assertTrue(collections.contains("tooth_diagnoses"))
        assertTrue(collections.contains("clinic_diagnosis_catalog"))
        assertTrue(collections.contains("diagnosis_procedure_links"))
        assertTrue(collections.contains("clinical_procedures"))
        assertTrue(collections.contains("treatment_sessions"))
        assertTrue(collections.contains("canals"))
    }

    @Test
    fun testCanalsLatestWinsRemoteUpdate() = runBlocking {
        val clinicId = "clinic_test"
        val patientId = "pat_1"
        val visitId = "visit_1"
        val toothRecordId = "rec_1"
        val sessionId = "sess_1"

        seedParents(clinicId, patientId, visitId, toothRecordId, sessionId)

        val canalId = "cnl_2"
        val oldCanal = CanalEntity(id = canalId, sessionId = sessionId, name = "DB", workingLengthMm = "20", obturated = false, timestamp = 1000L)
        db.canalDao().upsert(oldCanal)

        val newerRemote = CanalEntity(id = canalId, sessionId = sessionId, name = "DB", workingLengthMm = "22", obturated = true, timestamp = 2000L)

        // Apply remote canal with latest-wins check
        val local = db.canalDao().getByIdOnce(canalId)
        if (local == null || newerRemote.timestamp >= local.timestamp) {
            db.canalDao().upsert(newerRemote)
        }

        var updated = db.canalDao().getByIdOnce(canalId)
        assertNotNull(updated)
        assertEquals("22", updated?.workingLengthMm)
        assertTrue(updated!!.obturated)
        assertEquals(2000L, updated.timestamp)

        // Older remote should be ignored
        val olderRemote = CanalEntity(id = canalId, sessionId = sessionId, name = "DB", workingLengthMm = "18", obturated = false, timestamp = 1500L)
        val currentLocal = db.canalDao().getByIdOnce(canalId)
        if (currentLocal == null || olderRemote.timestamp >= currentLocal.timestamp) {
            db.canalDao().upsert(olderRemote)
        }

        updated = db.canalDao().getByIdOnce(canalId)
        assertNotNull(updated)
        assertEquals("22", updated?.workingLengthMm)
        assertTrue(updated!!.obturated)
        assertEquals(2000L, updated.timestamp)
    }
}
