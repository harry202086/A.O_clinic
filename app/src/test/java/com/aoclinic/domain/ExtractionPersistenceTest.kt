package com.aoclinic.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.SyncManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ExtractionPersistenceTest {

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
        every { sessionManager.session } returns MutableStateFlow<ClinicSession>(session)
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
    fun testSurgicalExtractionPersistenceOnSecondSave() = runBlocking {
        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_EXTRACT", null)
        val visit = (visitRes as AppResult.Success).data

        val fixedInstructionsSentAt = 1700000000000L
        val fixedReviewDate = 1700500000000L

        val initialSession = TreatmentSession(
            id = "sess-1",
            visitId = visit.id,
            date = System.currentTimeMillis(),
            notes = "Surgical extraction notes"
        )

        val extractionDetails = ProcedureDetails.ExtractionDetails(
            notes = "Surgical extraction notes",
            linkedTeeth = listOf(36),
            xRayImages = listOf("xray_1.jpg"),
            sessions = listOf(initialSession),
            extractionType = "SURGICAL",
            anesthesiaAgent = "Lidocaine 2%",
            anesthesiaCartridges = "1.5",
            medicalAlertsChecked = true,
            technique = listOf("ELEVATION", "FORCEPS"),
            fracturedRoot = true,
            fracturedRootNote = "Root tip retrieved",
            bleedingControl = listOf("SUTURE"),
            socketPacked = true,
            socketPackingMaterial = "Collagen plug",
            socketState = "CONTROLLED",
            instructionsSent = listOf("NO_SMOKING", "SOFT_DIET"),
            instructionsSentAt = fixedInstructionsSentAt,
            reviewDate = fixedReviewDate,
            sutureRemovalRequired = true,
            complications = listOf(ProcedureDetails.FillingDetails.ComplicationTag(tag = "FRACTURE", detail = "buccal plate"))
        )

        // First save
        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXTRACT",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = extractionDetails,
            cost = 250.0
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        // Second save using existingRecordId
        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXTRACT",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = extractionDetails,
            cost = 250.0,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        // Read directly from DB and parse
        val savedEntity = db.toothRecordDao().getByIdOnce(record2.id)
        assertTrue(savedEntity != null)
        val parsedDetails = ProcedureSerializer.parse(savedEntity!!.detailsJson, ProcedureType.EXTRACTION) as ProcedureDetails.ExtractionDetails

        assertEquals("Surgical extraction notes", parsedDetails.notes)
        assertEquals(listOf(36), parsedDetails.linkedTeeth)
        assertEquals(listOf("xray_1.jpg"), parsedDetails.xRayImages)
        assertTrue(parsedDetails.sessions.isNotEmpty())
        assertEquals("Surgical extraction notes", parsedDetails.sessions.first().notes)

        assertEquals("SURGICAL", parsedDetails.extractionType)
        assertEquals("Lidocaine 2%", parsedDetails.anesthesiaAgent)
        assertEquals("1.5", parsedDetails.anesthesiaCartridges)
        assertTrue(parsedDetails.medicalAlertsChecked)
        assertEquals(listOf("ELEVATION", "FORCEPS"), parsedDetails.technique)
        assertTrue(parsedDetails.fracturedRoot)
        assertEquals("Root tip retrieved", parsedDetails.fracturedRootNote)
        assertEquals(listOf("SUTURE"), parsedDetails.bleedingControl)
        assertTrue(parsedDetails.socketPacked)
        assertEquals("Collagen plug", parsedDetails.socketPackingMaterial)
        assertEquals("CONTROLLED", parsedDetails.socketState)
        assertEquals(listOf("NO_SMOKING", "SOFT_DIET"), parsedDetails.instructionsSent)
        assertEquals(fixedInstructionsSentAt, parsedDetails.instructionsSentAt)
        assertEquals(fixedReviewDate, parsedDetails.reviewDate)
        assertTrue(parsedDetails.sutureRemovalRequired)
        assertEquals(1, parsedDetails.complications.size)
        assertEquals("FRACTURE", parsedDetails.complications.first().tag)
        assertEquals("buccal plate", parsedDetails.complications.first().detail)
    }
}
