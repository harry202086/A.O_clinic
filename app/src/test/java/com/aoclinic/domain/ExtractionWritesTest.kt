package com.aoclinic.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PriceListRepositoryImpl
import com.aoclinic.domain.pricing.ExtractionPricing
import com.aoclinic.domain.pricing.MissingPricePrompt
import com.aoclinic.domain.workspace.ExtractionWrites
import com.aoclinic.system.*
import com.aoclinic.ui.theme.EnglishStrings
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
    fun testWhatsAppMessageBuilderOrderAndFormatting() {
        val shuffledCodes = listOf("PAIN_RELIEF", "NO_RINSING_24H", "CALL_IF_BLEEDING", "COLD_COMPRESS", "SOFT_DIET")
        var details = ProcedureDetails.ExtractionDetails()
        shuffledCodes.forEach { code ->
            details = ExtractionWrites.toggleInstruction(details, code)
        }

        val template = EnglishStrings.whatsapp_post_op
        val message = ExtractionWrites.buildAfterCareWhatsAppMessage(
            details.instructionsSent,
            { code -> "Label $code" },
            "Jane Doe",
            template
        )

        assertTrue(message.contains("Jane Doe"))
        assertFalse(message.contains("{name}"))
        assertFalse(message.contains("{instructions}"))

        val expectedCodesInOrder = ExtractionWrites.INSTRUCTION_CODES.filter { it != "NO_SMOKING" }
        val lines = message.lines().filter { it.startsWith("• ") }
        assertEquals(5, lines.size)
        expectedCodesInOrder.forEachIndexed { index, code ->
            assertEquals("• Label $code", lines[index])
        }
        assertFalse(message.contains("NO_SMOKING"))
    }

    @Test
    fun testResolvePickerSelectionGuard() {
        val options = listOf("ARTICAINE_100" to "Articaine 1:100k", "LIDO_80" to "Lidocaine 1:80k")
        val rejected = listOf("Not set", "غير محدد")

        assertNull(ExtractionWrites.resolvePickerSelection("", options, rejected))
        assertNull(ExtractionWrites.resolvePickerSelection("   ", options, rejected))
        assertNull(ExtractionWrites.resolvePickerSelection("Not set", options, rejected))
        assertNull(ExtractionWrites.resolvePickerSelection("غير محدد", options, rejected))

        assertEquals("ARTICAINE_100", ExtractionWrites.resolvePickerSelection("ARTICAINE_100", options, rejected))
        assertEquals("ARTICAINE_100", ExtractionWrites.resolvePickerSelection("articaine_100", options, rejected))
        assertEquals("ARTICAINE_100", ExtractionWrites.resolvePickerSelection("Articaine 1:100k", options, rejected))

        assertEquals("Custom Other Agent", ExtractionWrites.resolvePickerSelection("Custom Other Agent", options, rejected))
    }

    @Test
    fun testSnapshotVariantFor() {
        assertEquals("SURGICAL", ExtractionPricing.snapshotVariantFor("SURGICAL", null))
        assertEquals("SURGICAL", ExtractionPricing.snapshotVariantFor("surgical", "DEFAULT"))
        assertEquals("DEFAULT", ExtractionPricing.snapshotVariantFor("SIMPLE", "SURGICAL"))
        assertEquals("COMPOSITE", ExtractionPricing.snapshotVariantFor("", "COMPOSITE"))
        assertEquals("DEFAULT", ExtractionPricing.snapshotVariantFor("", null))
    }

    @Test
    fun testExtractionWritesAndPersistenceEdit() = runBlocking {
        var details = ProcedureDetails.ExtractionDetails()

        details = ExtractionWrites.setType(details, ExtractionWrites.TYPE_SURGICAL)
        details = ExtractionWrites.toggleTechnique(details, "FORCEPS")
        details = ExtractionWrites.toggleBleeding(details, "SUTURE")
        val instructionsToTick = ExtractionWrites.INSTRUCTION_CODES.take(5)
        instructionsToTick.forEach { code ->
            details = ExtractionWrites.toggleInstruction(details, code)
        }
        val cal1 = Calendar.getInstance().apply { set(2025, Calendar.JANUARY, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
        val reviewMillis1 = cal1.timeInMillis
        details = ExtractionWrites.setReviewDate(details, reviewMillis1)
        details = ExtractionWrites.setComplication(details, "FRACTURE", "root fracture")
        details = ExtractionWrites.setSocketState(details, "CONTROLLED")
        val sentMillis1 = 1700000000000L
        details = ExtractionWrites.markSent(details, sentMillis1)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_EXT", null)
        val visit = (visitRes as AppResult.Success).data

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXT",
            explicitVisitId = visit.id,
            toothNumber = 46,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 300.0,
            snapshotVariant = ExtractionPricing.snapshotVariantFor(details.extractionType, null)
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        details = ExtractionWrites.toggleTechnique(details, "FORCEPS")
        details = ExtractionWrites.toggleTechnique(details, "ELEVATION")
        details = ExtractionWrites.toggleInstruction(details, ExtractionWrites.INSTRUCTION_CODES.last())
        val cal2 = Calendar.getInstance().apply { set(2025, Calendar.FEBRUARY, 15, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
        val reviewMillis2 = cal2.timeInMillis
        details = ExtractionWrites.setReviewDate(details, reviewMillis2)
        val sentMillis2 = 1800000000000L
        details = ExtractionWrites.markSent(details, sentMillis2)

        details = ExtractionWrites.setNotes(details, "Edited notes")
        details = ExtractionWrites.setFractureNote(details, "Edited fracture note")
        details = ExtractionWrites.setCartridges(details, "2.5")
        details = ExtractionWrites.setAgent(details, "ARTICAINE_100")
        details = ExtractionWrites.setPackingMaterial(details, "GELATIN")
        details = ExtractionWrites.setMedicalAlertsChecked(details, true)
        details = ExtractionWrites.setFracturedRoot(details, true)
        details = ExtractionWrites.setSocketPacked(details, true)
        details = ExtractionWrites.setSutureRemovalRequired(details, true)

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_EXT",
            explicitVisitId = visit.id,
            toothNumber = 46,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 350.0,
            snapshotVariant = ExtractionPricing.snapshotVariantFor(details.extractionType, null),
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val entity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(entity)
        val parsed = ProcedureSerializer.parse(entity!!.detailsJson, ProcedureType.EXTRACTION) as ProcedureDetails.ExtractionDetails

        assertEquals("SURGICAL", parsed.extractionType)
        assertEquals("SURGICAL", entity.snapshotVariant)
        assertEquals(listOf("ELEVATION"), parsed.technique)
        assertEquals(listOf("SUTURE"), parsed.bleedingControl)
        assertEquals(6, parsed.instructionsSent.size)
        assertEquals(sentMillis2, parsed.instructionsSentAt)
        assertNotEquals(sentMillis1, parsed.instructionsSentAt)
        assertEquals(reviewMillis2, parsed.reviewDate)
        assertNotEquals(reviewMillis1, parsed.reviewDate)
        assertEquals("CONTROLLED", parsed.socketState)
        assertEquals("Edited notes", parsed.notes)
        assertEquals("Edited fracture note", parsed.fracturedRootNote)
        assertEquals("2.5", parsed.anesthesiaCartridges)
        assertEquals("ARTICAINE_100", parsed.anesthesiaAgent)
        assertEquals("GELATIN", parsed.socketPackingMaterial)
        assertTrue(parsed.medicalAlertsChecked)
        assertTrue(parsed.fracturedRoot)
        assertTrue(parsed.socketPacked)
        assertTrue(parsed.sutureRemovalRequired)
        assertEquals(1, parsed.complications.size)
        assertEquals("FRACTURE", parsed.complications.first().tag)
        assertEquals("root fracture", parsed.complications.first().detail)
    }

    @Test
    fun testMissingPricePersistenceAndRepoWrite() = runBlocking {
        val syncManager = mockk<SyncManager>(relaxed = true)
        val lazySyncManager = object : dagger.Lazy<SyncManager> {
            override fun get(): SyncManager = syncManager
        }
        val priceRepo = PriceListRepositoryImpl(
            db.priceListDao(),
            db.clinicDiagnosisCatalogDao(),
            db.pendingPushDao(),
            lazySyncManager
        )

        val clinicId = "clinic-A"
        val initialPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.EXTRACTION)
        assertNull(initialPrices.find { it.variant.equals("SURGICAL", true) })

        val typedPrice = 375.0
        val priceLabel = "Surgical"

        val existingRow = initialPrices.find { it.variant.equals("SURGICAL", true) }
        val row = MissingPricePrompt.priceListRow(clinicId, ProcedureType.EXTRACTION, "SURGICAL", priceLabel, typedPrice, existingRow)
        val written = MissingPricePrompt.writeDefaultPrice { priceRepo.upsertPrice(row) }
        assertTrue(written)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_MISSING_PRICE_1", null)
        val visit = (visitRes as AppResult.Success).data
        val details = ExtractionWrites.setType(ProcedureDetails.ExtractionDetails(), ExtractionWrites.TYPE_SURGICAL)

        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_MISSING_PRICE_1",
            explicitVisitId = visit.id,
            toothNumber = 16,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.COMPLETED,
            details = details,
            cost = typedPrice,
            snapshotVariant = ExtractionPricing.snapshotVariantFor(details.extractionType, null)
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, record) = (saveRes as AppResult.Success).data

        val savedEntity = db.toothRecordDao().getByIdOnce(record.id)
        assertNotNull(savedEntity)
        assertEquals(375.0, savedEntity!!.cost, 0.001)
        assertEquals("SURGICAL", savedEntity.snapshotVariant)

        val updatedPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.EXTRACTION)
        val surgicalRow = updatedPrices.find { it.variant.equals("SURGICAL", true) }
        assertNotNull(surgicalRow)
        assertEquals(375.0, surgicalRow!!.price, 0.001)
        assertEquals("Surgical", surgicalRow.label)
    }

    @Test
    fun testMissingPriceFailedWriteDoesNotBlockProcedureSave() = runBlocking {
        val typedPrice = 375.0
        val reportWriteSuccess = MissingPricePrompt.writeDefaultPrice {
            throw RuntimeException("Database error during price-list write")
        }
        assertFalse(reportWriteSuccess)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_FAIL_SAVE", null)
        val visit = (visitRes as AppResult.Success).data
        val details = ExtractionWrites.setType(ProcedureDetails.ExtractionDetails(), ExtractionWrites.TYPE_SURGICAL)

        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_FAIL_SAVE",
            explicitVisitId = visit.id,
            toothNumber = 18,
            procedureType = ProcedureType.EXTRACTION,
            status = RecordStatus.COMPLETED,
            details = details,
            cost = typedPrice,
            snapshotVariant = ExtractionPricing.snapshotVariantFor(details.extractionType, null)
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, record) = (saveRes as AppResult.Success).data

        val savedEntity = db.toothRecordDao().getByIdOnce(record.id)
        assertNotNull(savedEntity)
        assertEquals(375.0, savedEntity!!.cost, 0.001)
        assertEquals("SURGICAL", savedEntity.snapshotVariant)
    }
}
