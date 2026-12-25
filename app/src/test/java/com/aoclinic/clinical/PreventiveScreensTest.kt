package com.aoclinic.clinical

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.*
import com.aoclinic.domain.workspace.PreventiveWrites
import com.aoclinic.system.*
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class PreventiveScreensTest {

    private lateinit var db: AppDatabase
    private lateinit var clinicalRepo: ClinicalRepository
    private lateinit var encounterRepo: EncounterRepository
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val accessPolicy = mockk<AccessPolicy>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val session = ClinicSession(
            uid = "doc-1",
            email = "doc@clinic.com",
            activeClinicId = "clinic-A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY,
            displayName = "Dr. Alice"
        )
        every { sessionManager.session } returns MutableStateFlow(session)
        every { accessPolicy.can(any(), any()) } returns true
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc-1", clinicId = "clinic-A"))

        val syncManager = mockk<SyncManager>(relaxed = true)
        every { syncManager.deviceId } returns "dev-1"

        encounterRepo = EncounterRepository(
            db = db,
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            accessPolicy = accessPolicy
        )

        val ledgerEngine = LedgerEngine(
            db = db,
            syncManagerLazy = dagger.Lazy { syncManager },
            authManager = authManager,
            sessionManager = sessionManager
        )

        clinicalRepo = ClinicalRepository(
            db = db,
            visitDao = db.visitDao(),
            encounterRepo = encounterRepo,
            toothDao = db.toothRecordDao(),
            mediaDao = db.mediaDao(),
            mediaManager = mockk(relaxed = true),
            syncManagerLazy = dagger.Lazy { syncManager },
            clock = mockk(relaxed = true) { every { now() } returns System.currentTimeMillis() },
            logicalClockProvider = mockk(relaxed = true),
            ledgerEngine = ledgerEngine,
            appointmentDao = db.appointmentDao(),
            sessionManager = sessionManager,
            accessPolicy = accessPolicy
        )
    }

    @After
    fun tearDown() {
        db.close()
        unmockkAll()
    }

    @Test
    fun testFluorideWorkflowAndPersistence() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_PREV", null)
        val visit = (visitRes as AppResult.Success).data

        var details = ProcedureDetails.FluorideDetails()
        details = PreventiveWrites.setAgent(details, "SDF")
        details = PreventiveWrites.setMethod(details, "BRUSH")
        details = PreventiveWrites.setIsolation(details, "COTTON_ROLLS")
        details = PreventiveWrites.toggleIndication(details, "HIGH_CARIES_RISK")
        details = PreventiveWrites.setRecallMonths(details, 3)
        details = PreventiveWrites.setNotes(details, "Initial notes")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(55, 54))

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 55,
            procedureType = ProcedureType.FLUORIDE,
            details = details,
            cost = 100.0,
            status = RecordStatus.ACTIVE,
            existingRecordId = null
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        // Edit via writers
        details = PreventiveWrites.setAgent(details, "VARNISH")
        details = PreventiveWrites.setMethod(details, "TRAY")
        details = PreventiveWrites.setIsolation(details, "RUBBER_DAM")
        details = PreventiveWrites.toggleIndication(details, "HIGH_CARIES_RISK") // toggles off
        details = PreventiveWrites.toggleIndication(details, "WHITE_SPOT")
        details = PreventiveWrites.setRecallMonths(details, 6)
        details = PreventiveWrites.setNotes(details, "Updated notes")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(55, 54, 65, 64))

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 55,
            procedureType = ProcedureType.FLUORIDE,
            details = details,
            cost = 150.0,
            status = RecordStatus.COMPLETED,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val toothEntity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(toothEntity)
        val parsed = ProcedureSerializer.parse(toothEntity!!.detailsJson, ProcedureType.FLUORIDE) as ProcedureDetails.FluorideDetails

        assertEquals("VARNISH", parsed.agent)
        assertEquals("TRAY", parsed.method)
        assertEquals("RUBBER_DAM", parsed.isolation)
        assertEquals(listOf("WHITE_SPOT"), parsed.indications)
        assertEquals(6, parsed.recallMonths)
        assertEquals("Updated notes", parsed.notes)
        assertEquals(listOf(55, 54, 65, 64), parsed.linkedTeeth)
    }

    @Test
    fun testSealantWorkflowAndPersistence() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_PREV", null)
        val visit = (visitRes as AppResult.Success).data

        var details = ProcedureDetails.SealantDetails()
        details = PreventiveWrites.setMaterial(details, "GIC")
        details = PreventiveWrites.toggleStep(details, "clean_pits")
        details = PreventiveWrites.setRetention(details, "COMPLETE")
        details = PreventiveWrites.setRecallMonths(details, 6)
        details = PreventiveWrites.setNotes(details, "Sealant notes")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(36))

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.SEALANT,
            details = details,
            cost = 80.0,
            status = RecordStatus.ACTIVE,
            existingRecordId = null
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        details = PreventiveWrites.setMaterial(details, "RESIN_LIGHT")
        details = PreventiveWrites.toggleStep(details, "clean_pits")
        details = PreventiveWrites.toggleStep(details, "etch_15s")
        details = PreventiveWrites.setRetention(details, "PARTIAL")
        details = PreventiveWrites.setRecallMonths(details, 12)
        details = PreventiveWrites.setNotes(details, "Updated sealant")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(36, 46))

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.SEALANT,
            details = details,
            cost = 120.0,
            status = RecordStatus.COMPLETED,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val toothEntity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(toothEntity)
        val parsed = ProcedureSerializer.parse(toothEntity!!.detailsJson, ProcedureType.SEALANT) as ProcedureDetails.SealantDetails

        assertEquals("RESIN_LIGHT", parsed.material)
        assertEquals(true, parsed.filled)
        assertEquals(listOf("etch_15s"), parsed.steps)
        assertEquals("PARTIAL", parsed.retention)
        assertEquals(12, parsed.recallMonths)
        assertEquals("Updated sealant", parsed.notes)
        assertEquals(listOf(36, 46), parsed.linkedTeeth)
    }

    @Test
    fun testPedoVisitWorkflowAndPersistence() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_PREV", null)
        val visit = (visitRes as AppResult.Success).data

        var details = ProcedureDetails.PedoVisitDetails()
        details = PreventiveWrites.setAge(details, 5, 6)
        details = PreventiveWrites.setCooperation(details, "ANXIOUS")
        details = PreventiveWrites.setParentInRoom(details, true)
        details = PreventiveWrites.togglePrevention(details, "cleaning_polish")
        details = PreventiveWrites.setCariesRisk(details, "MODERATE")
        details = PreventiveWrites.setRecallMonths(details, 3)
        details = PreventiveWrites.setNotes(details, "Pedo notes")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(74))

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 74,
            procedureType = ProcedureType.PEDO_GEN,
            details = details,
            cost = 90.0,
            status = RecordStatus.ACTIVE,
            existingRecordId = null
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        details = PreventiveWrites.setAge(details, 6, 4)
        details = PreventiveWrites.setCooperation(details, "COOPERATIVE")
        details = PreventiveWrites.setParentInRoom(details, false)
        details = PreventiveWrites.togglePrevention(details, "cleaning_polish")
        details = PreventiveWrites.togglePrevention(details, "fluoride_varnish")
        details = PreventiveWrites.setCariesRisk(details, "LOW")
        details = PreventiveWrites.setRecallMonths(details, 6)
        details = PreventiveWrites.setNotes(details, "Updated pedo")
        details = PreventiveWrites.setLinkedTeeth(details, listOf(74, 84))

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 74,
            procedureType = ProcedureType.PEDO_GEN,
            details = details,
            cost = 130.0,
            status = RecordStatus.COMPLETED,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val toothEntity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(toothEntity)
        val parsed = ProcedureSerializer.parse(toothEntity!!.detailsJson, ProcedureType.PEDO_GEN) as ProcedureDetails.PedoVisitDetails

        assertEquals(6, parsed.ageYears)
        assertEquals(4, parsed.ageMonths)
        assertEquals("COOPERATIVE", parsed.cooperation)
        assertEquals(false, parsed.parentInRoom)
        assertEquals(listOf("fluoride_varnish"), parsed.preventionDone)
        assertEquals("LOW", parsed.cariesRisk)
        assertEquals(6, parsed.recallMonths)
        assertEquals("Updated pedo", parsed.notes)
        assertEquals(listOf(74, 84), parsed.linkedTeeth)
    }

    @Test
    fun testArabicNotesAndProcedureNamesLocalization() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_PREV", null)
        val visit = (visitRes as AppResult.Success).data

        var details = ProcedureDetails.FluorideDetails()
        details = PreventiveWrites.setNotes(details, "ملاحظات الفلورايد بالعربي")

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 55,
            procedureType = ProcedureType.FLUORIDE,
            details = details,
            cost = 100.0,
            status = RecordStatus.ACTIVE,
            existingRecordId = null
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        details = PreventiveWrites.setAgent(details, "VARNISH")
        details = PreventiveWrites.setNotes(details, "ملاحظات معدلة بالعربي")

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_PREV",
            explicitVisitId = visit.id,
            toothNumber = 55,
            procedureType = ProcedureType.FLUORIDE,
            details = details,
            cost = 120.0,
            status = RecordStatus.COMPLETED,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val toothEntity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(toothEntity)
        val parsed = ProcedureSerializer.parse(toothEntity!!.detailsJson, ProcedureType.FLUORIDE) as ProcedureDetails.FluorideDetails
        assertEquals("ملاحظات معدلة بالعربي", parsed.notes)
        assertEquals("VARNISH", parsed.agent)

        // Verify procedureName localization
        val arNames = listOf(
            com.aoclinic.ui.theme.ArabicStrings.preventiveGroup.procedureName(ProcedureType.FLUORIDE),
            com.aoclinic.ui.theme.ArabicStrings.preventiveGroup.procedureName(ProcedureType.SEALANT),
            com.aoclinic.ui.theme.ArabicStrings.preventiveGroup.procedureName(ProcedureType.PEDO_GEN)
        )
        arNames.forEach { name ->
            assertTrue(name.isNotBlank())
        }

        val enNames = listOf(
            com.aoclinic.ui.theme.EnglishStrings.preventiveGroup.procedureName(ProcedureType.FLUORIDE),
            com.aoclinic.ui.theme.EnglishStrings.preventiveGroup.procedureName(ProcedureType.SEALANT),
            com.aoclinic.ui.theme.EnglishStrings.preventiveGroup.procedureName(ProcedureType.PEDO_GEN)
        )
        enNames.forEach { name ->
            assertTrue(name.isNotBlank())
        }
    }
}
