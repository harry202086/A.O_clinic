package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.db.MediaEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.ClinicRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.MembershipStatus
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.ui.screens.ChartVm
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ChartVmDecouplingTest {

    private val clinicRepo = mockk<ClinicRepository>(relaxed = true)
    private val patientRepo = mockk<PatientRepository>(relaxed = true)
    private val clinicalRepo = mockk<ClinicalRepository>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val media = mockk<MediaStoreManager>(relaxed = true)
    private val upsertToothRecordUseCase = mockk<UpsertToothRecordUseCase>(relaxed = true)
    private val upsertMediaUseCase = mockk<UpsertMediaUseCase>(relaxed = true)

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
        every { clinicalRepo.allToothRecordsForPatientFlow("PAT_1") } returns flowOf(
            listOf(ToothRecordEntity(id = "REC_1", visitId = "VIS_1", clinicId = "CLINIC_A", toothNumber = 16, procedureType = ProcedureType.FILLING))
        )
        every { clinicalRepo.visitMediaFlow("VIS_1") } returns flowOf(
            listOf(MediaEntity(id = "MED_1", visitId = "VIS_1", fileName = "xray1.jpg"))
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testChartVmBindsDirectlyToCanonicalRepositoriesAndUseCases() = runBlocking {
        val vm = ChartVm(
            repo = clinicRepo,
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            authManager = authManager,
            media = media,
            upsertToothRecordUseCase = upsertToothRecordUseCase,
            upsertMediaUseCase = upsertMediaUseCase
        )

        vm.init("PAT_1", "VIS_1")

        val p = vm.patient.first { it != null }
        assertNotNull(p)
        assertEquals("PAT_1", p!!.id)

        val records = vm.allPatientRecords.first { it.isNotEmpty() }
        assertEquals(1, records.size)
        assertEquals("REC_1", records[0].id)

        val mediaList = vm.mediaForVisit.first { it.isNotEmpty() }
        assertEquals(1, mediaList.size)
        assertEquals("MED_1", mediaList[0].id)

        verify(exactly = 1) { patientRepo.patientFlow("PAT_1") }
        verify(exactly = 1) { clinicalRepo.allToothRecordsForPatientFlow("PAT_1") }
        verify(exactly = 1) { clinicalRepo.visitMediaFlow("VIS_1") }
    }

    @Test
    fun testChartVmSaveDiagnosisResolvesSyntheticVisitIdAndCallsUseCase() = runBlocking {
        coEvery { clinicalRepo.resolveOrCreateActiveVisit("PAT_1", any()) } returns AppResult.Success(
            VisitEntity(id = "VIS_RESOLVED", patientId = "PAT_1", clinicId = "CLINIC_A")
        )

        val vm = ChartVm(
            repo = clinicRepo,
            patientRepo = patientRepo,
            clinicalRepo = clinicalRepo,
            authManager = authManager,
            media = media,
            upsertToothRecordUseCase = upsertToothRecordUseCase,
            upsertMediaUseCase = upsertMediaUseCase
        )

        vm.init("PAT_1", "current")
        vm.saveDiagnosis(16, ProcedureType.FILLING)

        coVerify(atLeast = 1) {
            upsertToothRecordUseCase(match {
                it.toothNumber == 16 && it.procedureType == ProcedureType.FILLING && it.visitId == "VIS_RESOLVED" && it.clinicId == "CLINIC_A"
            })
        }
    }
}
