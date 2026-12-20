package com.aoclinic.data.coordination

import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import io.mockk.*
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.flow.MutableStateFlow

class AuditActorTest {

    @Test
    fun testBlankSessionUidYieldsCurrentUidOrEmptyNeverPassedDoctorId() {
        val sessionManager = mockk<SessionManager>()
        val authManager = mockk<AuthManager>()

        val sessionState = MutableStateFlow<ClinicSession>(ClinicSession(uid = ""))
        every { sessionManager.session } returns sessionState

        every { authManager.currentUid } returns "current_user_123"
        every { authManager.userProfile } returns MutableStateFlow(null)

        val (uid1, _) = AuditActor.resolve(sessionManager, authManager, passedId = "procedure_doc_999", passedName = "Other Doc")
        assertEquals("current_user_123", uid1)
        assertNotEquals("procedure_doc_999", uid1)

        every { authManager.currentUid } returns ""
        val (uid2, _) = AuditActor.resolve(sessionManager, authManager, passedId = "procedure_doc_999", passedName = "Other Doc")
        assertEquals("", uid2)
        assertNotEquals("procedure_doc_999", uid2)
    }
}
