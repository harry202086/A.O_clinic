package com.aoclinic.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.domain.workspace.ExtractionWrites
import com.aoclinic.system.*
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.*

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ExtractionWritesTest {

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
        every { sessionManager.session } returns (MutableStateFlow(session) as StateFlow<ClinicSession>)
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
    fun testExtractionWritesAndPersistence() = runBlocking {
        var details = ProcedureDetails.ExtractionDetails()

        details = ExtractionWrites.setType(details, ExtractionWrites.TYPE_SURGICAL)
        assertEquals("SURGICAL", details.extractionType)

        details = ExtractionWrites.toggleTechnique(details, "ELEVATION")
        details = ExtractionWrites.toggleTechnique(details, "FORCEPS")
        details = ExtractionWrites.toggleTechnique(details, "ELEVATION")
        assertEquals(listOf("FORCEPS"), details.technique)

        details = ExtractionWrites.toggleBleeding(details, "SUTURE")
        assertEquals(listOf("SUTURE"), details.bleedingControl)

        val instructionsToTick = ExtractionWrites.INSTRUCTION_CODES.take(5)
        instructionsToTick.forEach { code ->
            details = ExtractionWrites.toggleInstruction(details, code)
        }
        assertEquals(5, details.instructionsSent.size)

        val cal = Calendar.getInstance().apply {
            set(2025, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val reviewMillis = cal.timeInMillis
        details = ExtractionWrites.setReviewDate(details, reviewMillis)
        assertEquals(reviewMillis, details.reviewDate)

        details = ExtractionWrites.setComplication(details, "FRACTURE", "root fracture")
        assertEquals(1, details.complications.size)
        assertEquals("FRACTURE", details.complications.first().tag)
        assertEquals("root fracture", details.complications.first().detail)

        details = ExtractionWrites.setSocketState(details, "CONTROLLED")
        assertEquals("CONTROLLED", details.socketState)

        val sentMillis = 1700000000000L
        details = ExtractionWrites.markSent(details, sentMillis)
        assertEquals(sentMillis, details.instructionsSentAt)

        val template = "Hello {name},\n{instructions}"
        val message = ExtractionWrites.buildAfterCareWhatsAppMessage(
            details.instructionsSent,
            { code -> "Instruction $code" },
            "John Doe",
            template
        )
        assertTrue(message.contains("Hello John Doe"))
        val unticked = ExtractionWrites.INSTRUCTION_CODES.last()
        assertFalse(message.contains(unticked))
        assertTrue(message.contains("Instruction ${instructionsToTick[0]}"))

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_EXT", null)
        val visit = (visitRes as AppResult.Success).data

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXT",
            explicitVisitId = visit.id,
            toothNumber = 46,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 300.0
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXT",
            explicitVisitId = visit.id,
            toothNumber = 46,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 300.0,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val entity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(entity)
        val parsed = ProcedureSerializer.parse(entity!!.detailsJson, ProcedureType.EXTRACTION) as ProcedureDetails.ExtractionDetails

        assertEquals("SURGICAL", parsed.extractionType)
        assertEquals(listOf("FORCEPS"), parsed.technique)
        assertEquals(listOf("SUTURE"), parsed.bleedingControl)
        assertEquals(5, parsed.instructionsSent.size)
        assertEquals(sentMillis, parsed.instructionsSentAt)
        assertEquals(reviewMillis, parsed.reviewDate)
        assertEquals("CONTROLLED", parsed.socketState)
        assertEquals(1, parsed.complications.size)
        assertEquals("FRACTURE", parsed.complications.first().tag)
        assertEquals("root fracture", parsed.complications.first().detail)
    }
}
