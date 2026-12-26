package com.aoclinic.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PriceListRepositoryImpl
import com.aoclinic.domain.pricing.MissingPricePrompt
import com.aoclinic.domain.workspace.ExtractionWrites
import com.aoclinic.domain.workspace.OptionPickerSelection
import com.aoclinic.domain.workspace.RestorativeWrites
import com.aoclinic.system.*
import com.aoclinic.ui.screens.workspace.restorative.materialLabelFor
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.EnglishStrings
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.util.Locale
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class RestorativeWritesTest {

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
    fun testRestorativeWritesAndPersistenceEdit() = runBlocking {
        var details = ProcedureDetails.FillingDetails(surfaces = listOf("O"))

        details = RestorativeWrites.setShade(details, "A1")
        details = RestorativeWrites.setBase(details, "RMGI")
        details = RestorativeWrites.setMatrix(details, "SECTIONAL")
        details = RestorativeWrites.setMaterial(details, "COMPOSITE")
        details = RestorativeWrites.setNotes(details, "Initial notes")

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_REST", null)
        val visit = (visitRes as AppResult.Success).data

        val save1 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_REST",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 200.0,
            snapshotVariant = details.material
        )
        assertTrue(save1 is AppResult.Success)
        val (_, record1) = (save1 as AppResult.Success).data

        // Edit through helpers
        details = RestorativeWrites.setShade(details, "A2")
        details = RestorativeWrites.setBase(details, "GI")
        details = RestorativeWrites.setMatrix(details, "TOFFLEMIRE")
        details = RestorativeWrites.setMaterial(details, "AMALGAM")
        details = RestorativeWrites.setNotes(details, "Edited notes")

        val save2 = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_REST",
            explicitVisitId = visit.id,
            toothNumber = 36,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.ACTIVE,
            details = details,
            cost = 220.0,
            snapshotVariant = details.material,
            existingRecordId = record1.id
        )
        assertTrue(save2 is AppResult.Success)
        val (_, record2) = (save2 as AppResult.Success).data

        val entity = db.toothRecordDao().getByIdOnce(record2.id)
        assertNotNull(entity)
        val parsed = ProcedureSerializer.parse(entity!!.detailsJson, ProcedureType.FILLING) as ProcedureDetails.FillingDetails

        assertEquals("A2", parsed.shade)
        assertEquals("GI", parsed.baseUsed)
        assertEquals("TOFFLEMIRE", parsed.matrix)
        assertEquals("AMALGAM", parsed.material)
        assertEquals("Edited notes", parsed.notes)
        assertEquals("AMALGAM", entity.snapshotVariant)
    }

    @Test
    fun testMaterialLabelForMappingAndOverrides() {
        val codes = listOf("COMPOSITE", "AMALGAM", "GIC", "RESIN_CEMENT", "IRM")
        for (code in codes) {
            val arLabel = materialLabelFor(code, null, ArabicStrings.restorative)
            val enLabel = materialLabelFor(code, null, EnglishStrings.restorative)
            assertFalse(arLabel.isBlank())
            assertFalse(enLabel.isBlank())
            assertNotEquals(code, arLabel)
            assertNotEquals(code, enLabel)
        }

        val customVariantLabel = "Custom Premium Composite"
        val resolved = materialLabelFor("MY_CUSTOM", customVariantLabel, ArabicStrings.restorative)
        assertEquals(customVariantLabel, resolved)
    }

    @Test
    fun testOptionPickerSelectionAndDelegation() {
        val options = listOf("COMPOSITE" to "Composite", "AMALGAM" to "Amalgam")
        val rejected = listOf("Not set", "غير محدد")

        assertNull(OptionPickerSelection.resolve("", options, rejected))
        assertNull(OptionPickerSelection.resolve("   ", options, rejected))
        assertNull(OptionPickerSelection.resolve("Not set", options, rejected))
        assertNull(OptionPickerSelection.resolve("غير محدد", options, rejected))

        assertEquals("COMPOSITE", OptionPickerSelection.resolve("COMPOSITE", options, rejected))
        assertEquals("COMPOSITE", OptionPickerSelection.resolve("composite", options, rejected))
        assertEquals("COMPOSITE", OptionPickerSelection.resolve("Composite", options, rejected))

        assertEquals("Custom Value", OptionPickerSelection.resolve("Custom Value", options, rejected))

        // Test delegation from ExtractionWrites
        assertNull(ExtractionWrites.resolvePickerSelection("Not set", options, rejected))
        assertEquals("COMPOSITE", ExtractionWrites.resolvePickerSelection("Composite", options, rejected))
    }

    @Test
    fun testOtherLabelResolvesToNull() {
        val options = listOf("SECTIONAL" to "Sectional metal", "OTHER" to "Other")
        val rejected = listOf("Not set")

        assertNull(OptionPickerSelection.resolve("Other", options, rejected))
        assertNull(OptionPickerSelection.resolve("OTHER", options, rejected))
        assertEquals("SECTIONAL", OptionPickerSelection.resolve("Sectional metal", options, rejected))
    }

    @Test
    fun testFillingPriceRowDoesNotPolluteExtractionPrices() = runBlocking {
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
        val details = ProcedureDetails.FillingDetails(material = "COMPOSITE")
        val pType = MissingPricePrompt.procedureTypeFor(null, details)
        assertEquals(ProcedureType.FILLING, pType)

        val row = MissingPricePrompt.priceListRow(clinicId, pType!!, "COMPOSITE", "Composite", 250.0, null)
        priceRepo.upsertPrice(row)

        val fillingPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.FILLING)
        val extractionPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.EXTRACTION)

        assertNotNull(fillingPrices.find { it.variant.equals("COMPOSITE", true) })
        assertNull(extractionPrices.find { it.variant.equals("COMPOSITE", true) })
    }

    @Test
    fun testRestorativeMissingPricePersistenceAndRepoWrite() = runBlocking {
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
        val initialPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.FILLING)
        assertNull(initialPrices.find { it.variant.equals("COMPOSITE", true) })

        val typedPrice = 250.0
        val priceLabel = "Composite"

        val existingRow = initialPrices.find { it.variant.equals("COMPOSITE", true) }
        val row = MissingPricePrompt.priceListRow(clinicId, ProcedureType.FILLING, "COMPOSITE", priceLabel, typedPrice, existingRow)
        val written = MissingPricePrompt.writeDefaultPrice { priceRepo.upsertPrice(row) }
        assertTrue(written)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_FILL_PRICE", null)
        val visit = (visitRes as AppResult.Success).data
        val details = RestorativeWrites.setMaterial(ProcedureDetails.FillingDetails(surfaces = listOf("MO")), "COMPOSITE")

        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_FILL_PRICE",
            explicitVisitId = visit.id,
            toothNumber = 14,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            details = details,
            cost = typedPrice,
            snapshotVariant = details.material
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, record) = (saveRes as AppResult.Success).data

        val savedEntity = db.toothRecordDao().getByIdOnce(record.id)
        assertNotNull(savedEntity)
        assertEquals(250.0, savedEntity!!.cost, 0.001)
        assertEquals("COMPOSITE", savedEntity.snapshotVariant)

        val updatedPrices = priceRepo.getPricesForProcedure(clinicId, ProcedureType.FILLING)
        val compRow = updatedPrices.find { it.variant.equals("COMPOSITE", true) }
        assertNotNull(compRow)
        assertEquals(250.0, compRow!!.price, 0.001)
        assertEquals("Composite", compRow.label)
    }

    @Test
    fun testRestorativeMissingPriceFailedWriteDoesNotBlockProcedureSave() = runBlocking {
        val typedPrice = 250.0
        val reportWriteSuccess = MissingPricePrompt.writeDefaultPrice {
            throw RuntimeException("Database error during price-list write")
        }
        assertFalse(reportWriteSuccess)

        val visitRes = encounterRepo.resolveOrCreateActiveVisit("PAT_FAIL_FILL_SAVE", null)
        val visit = (visitRes as AppResult.Success).data
        val details = RestorativeWrites.setMaterial(ProcedureDetails.FillingDetails(surfaces = listOf("O")), "COMPOSITE")

        val saveRes = clinicalRepo.saveProcedureWithFinancialConsequence(
            patientId = "PAT_FAIL_FILL_SAVE",
            explicitVisitId = visit.id,
            toothNumber = 15,
            procedureType = ProcedureType.FILLING,
            status = RecordStatus.COMPLETED,
            details = details,
            cost = typedPrice,
            snapshotVariant = details.material
        )
        assertTrue(saveRes is AppResult.Success)
        val (_, record) = (saveRes as AppResult.Success).data

        val savedEntity = db.toothRecordDao().getByIdOnce(record.id)
        assertNotNull(savedEntity)
        assertEquals(250.0, savedEntity!!.cost, 0.001)
        assertEquals("COMPOSITE", savedEntity.snapshotVariant)
    }

    @Test
    fun testMaterialLabelForCompositeWithSeededEnglishLabelReturnsArabic() {
        val label = materialLabelFor("COMPOSITE", "Composite", ArabicStrings.restorative)
        assertEquals(ArabicStrings.restorative.mat_composite, label)
    }

    @Test
    fun testMaterialLabelForCustomMaterialReturnsCustomLabel() {
        val label = materialLabelFor("MY_CUSTOM", "My Custom", ArabicStrings.restorative)
        assertEquals("My Custom", label)
    }

    @Test
    fun testMaterialLabelForExtendedResolution() {
        val compositeVariants = listOf("COMPOSITE", "Composite", "composite")
        for (v in compositeVariants) {
            val ar = materialLabelFor(v, null, ArabicStrings.restorative)
            val en = materialLabelFor(v, null, EnglishStrings.restorative)
            assertEquals(ArabicStrings.restorative.mat_composite, ar)
            assertEquals(EnglishStrings.restorative.mat_composite, en)
        }

        val customLabel = "Custom Variant Name"
        assertEquals(customLabel, materialLabelFor("MY_CUSTOM", customLabel, ArabicStrings.restorative))
        assertEquals("UnknownStoredValue", materialLabelFor("UnknownStoredValue", null, ArabicStrings.restorative))
    }

    @Test
    fun testShadeValueFormat() {
        val arShade = String.format(Locale.getDefault(), ArabicStrings.restorative.shade_value_format, "A2")
        val enShade = String.format(Locale.getDefault(), EnglishStrings.restorative.shade_value_format, "A2")
        assertEquals("الدرجة A2", arShade)
        assertEquals("Shade A2", enShade)
    }
}
