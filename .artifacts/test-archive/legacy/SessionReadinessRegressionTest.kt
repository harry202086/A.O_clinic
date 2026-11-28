package com.aoclinic.system

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.PatientRepository
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionReadinessRegressionTest {

    @Test
    fun testPatientFlowEmitsEmptyWhenNotAuthorizedAndSwitchesToClinicWhenReady() = runTest {
        val sessionManager = mockk<SessionManager>(relaxed = true)
        val sessionFlow = MutableStateFlow(ClinicSession(sessionState = SessionState.RESOLVING_SESSION))
        every { sessionManager.session } returns sessionFlow

        val patientDao = mockk<PatientDao>(relaxed = true)
        every { patientDao.get("clinic_A", "pat_1") } returns MutableStateFlow(PatientEntity(id = "pat_1", clinicId = "clinic_A", name = "John Doe"))

        val repo = PatientRepository(
            db = mockk(relaxed = true),
            patientDao = patientDao,
            medicalReportDao = mockk(relaxed = true),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = mockk(relaxed = true),
            visitDao = mockk(relaxed = true),
            appointmentDao = mockk(relaxed = true),
            labDao = mockk(relaxed = true),
            syncManagerLazy = mockk(relaxed = true),
            sessionManager = sessionManager,
            clock = mockk(relaxed = true),
            clinicalRepoLazy = mockk(relaxed = true)
        )

        val flow = repo.patientFlow("pat_1")
        
        // 1. Session not ready / unauthorized -> emits null without throwing
        val firstEmission = flow.first()
        assertNull(firstEmission)

        // 2. Session becomes READY
        sessionFlow.value = ClinicSession(
            uid = "user_1",
            activeClinicId = "clinic_A",
            role = UserRole.SPECIALIST,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )

        // 3. Flow automatically switches to authorized clinic context and emits data
        val secondEmission = flow.first { it != null }
        assertNotNull(secondEmission)
        assertEquals("John Doe", secondEmission?.name)
    }
}
