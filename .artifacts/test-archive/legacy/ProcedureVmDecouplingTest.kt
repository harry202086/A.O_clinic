package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.ClinicRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.ui.screens.ProcedureVm
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ProcedureVmDecouplingTest {

    private val clinicRepo = mockk<ClinicRepository>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<ClinicalRepository>(relaxed = true)
    private val priceRepo = mockk<PriceListRepository>(relaxed = true)
    private val ledgerEngine = mockk<LedgerEngine>(relaxed = true)
    private val saveProcedureUseCase = mockk<SaveProcedureUseCase>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val media = mockk<MediaStoreManager>(relaxed = true)
    private val deleteToothRecordUseCase = mockk<DeleteToothRecordUseCase>(relaxed = true)

    private val activeSession = ClinicSession(
        uid = "doc1",
        activeClinicId = "CLINIC_A",
        role = UserRole.OWNER,
        membershipStatus = MembershipStatus.ACTIVE,
        sessionState = SessionState.SESSION_READY
    )

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0

        val sessionManager = mockk<SessionManager>(relaxed = true)
        every { sessionManager.session } returns MutableStateFlow(activeSession)
        every { authManager.sessionManager } returns sessionManager
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "doc1", clinicId = "CLINIC_A", role = UserRole.OWNER))
        every { authManager.hasAccess(any()) } returns true

        every { patientRepo.patientFlow("PAT_1") } returns flowOf(
            PatientEntity(id = "PAT_1", clinicId = "CLINIC_A", name = "Test Patient")
        )
        every { clinicalRepo.allToothRecordsForPatientFlow("PAT_1") } returns flowOf(emptyList())
        coEvery { priceRepo.getPricesForProcedure("CLINIC_A", ProcedureType.FILLING) } returns listOf(
            PriceListEntity(id = "P1", clinicId = "CLINIC_A", procedureType = ProcedureType.FILLING, variant = "COMPOSITE", price = 150.0)
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testProcedureVmSaveRoutesThroughSaveProcedureUseCase() = runBlocking {
        val toothRecord = ToothRecordEntity(
            id = "REC_1", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 16, procedureType = ProcedureType.FILLING
        )
        val visit = VisitEntity(id = "VIS_1", patientId = "PAT_1", clinicId = "CLINIC_A")

        coEvery { saveProcedureUseCase(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns AppResult.Success(
            Pair(visit, toothRecord)
        )

        val vm = ProcedureVm(
            repo = clinicRepo,
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            authManager = authManager,
            media = media,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true)
        )

        vm.initContext("PAT_1", "VIS_1", null)
        vm.requestSave(
            status = RecordStatus.COMPLETED,
            procedureType = ProcedureType.FILLING,
            cost = 150.0,
            toothNumber = 16
        )

        coVerify(atLeast = 1) {
            saveProcedureUseCase(
                patientId = "PAT_1",
                explicitVisitId = "VIS_1",
                toothNumber = 16,
                procedureType = ProcedureType.FILLING,
                status = RecordStatus.COMPLETED,
                cost = 150.0,
                details = any(),
                discount = 0.0,
                snapshotVariant = "DEFAULT",
                groupId = null,
                existingRecordId = null,
                doctorId = "doc1"
            )
        }
    }

    @Test
    fun testProcedureVmDeleteProcedureRoutesThroughDeleteToothRecordUseCase() = runBlocking {
        val toothRecord = ToothRecordEntity(
            id = "REC_DEL_1", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 16, procedureType = ProcedureType.FILLING
        )
        coEvery { clinicalRepo.getToothRecordByVisitToothAndType("VIS_1", 16, ProcedureType.FILLING) } returns toothRecord

        val vm = ProcedureVm(
            repo = clinicRepo,
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            priceRepo = priceRepo,
            ledgerEngine = ledgerEngine,
            saveProcedureUseCase = saveProcedureUseCase,
            authManager = authManager,
            media = media,
            deleteToothRecordUseCase = deleteToothRecordUseCase,
            upsertLabOrderUseCase = mockk(relaxed = true),
            upsertMediaUseCase = mockk(relaxed = true),
            deleteMediaUseCase = mockk(relaxed = true)
        )

        vm.deleteProcedure("VIS_1", 16, ProcedureType.FILLING, emptyList())

        coVerify(exactly = 1) { deleteToothRecordUseCase("REC_DEL_1") }
    }
}
