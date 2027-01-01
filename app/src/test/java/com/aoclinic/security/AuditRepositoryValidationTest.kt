package com.aoclinic.security

import com.aoclinic.data.db.AuditLogDao
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.repo.AuditActions
import com.aoclinic.data.repo.AuditRepositoryImpl
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import dagger.Lazy
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRepositoryValidationTest {

    private val auditLogDao = mockk<AuditLogDao>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManagerLazy = mockk<Lazy<SyncManager>>(relaxed = true)

    private val repository = AuditRepositoryImpl(
        auditLogDao,
        pendingPushDao,
        authManager,
        sessionManager,
        syncManagerLazy
    )

    @Test(expected = IllegalArgumentException::class)
    fun testLogActionThrowsOnUnknownAction() = runBlocking {
        val session = mockk<ClinicSession> {
            every { isAuthorized } returns true
            every { activeClinicId } returns "CLINIC_A"
            every { uid } returns "doc-1"
        }
        every { sessionManager.session } returns MutableStateFlow(session)
        every { authManager.userProfile } returns MutableStateFlow(null)
        repository.logAction("NOT_A_REAL_ACTION", "TYPE", "ID")
    }

    @Test
    fun testLogActionSucceedsOnPatientViewed() = runBlocking {
        val session = mockk<ClinicSession> {
            every { isAuthorized } returns true
            every { activeClinicId } returns "CLINIC_A"
            every { uid } returns "doc-1"
        }
        every { sessionManager.session } returns MutableStateFlow(session)
        every { authManager.userProfile } returns MutableStateFlow(null)

        repository.logAction(AuditActions.PATIENT_VIEWED, "TYPE", "ID")
        coVerify { auditLogDao.insert(any()) }
    }

    @Test
    fun testSuccessfulImmediatePushLeavesNoPendingPushRow() = runBlocking {
        val session = mockk<ClinicSession> {
            every { isAuthorized } returns true
            every { activeClinicId } returns "CLINIC_A"
            every { uid } returns "doc-1"
        }
        every { sessionManager.session } returns MutableStateFlow(session)
        every { authManager.userProfile } returns MutableStateFlow(null)
        val syncMgr = mockk<SyncManager>(relaxed = true)
        every { syncManagerLazy.get() } returns syncMgr
        coEvery { syncMgr.pushAuditLog(any()) } just runs

        repository.logAction(AuditActions.PATIENT_VIEWED, "TYPE", "ID")

        coVerify { pendingPushDao.updateStatus(any(), com.aoclinic.data.db.PendingPushStatus.SYNCED) }
    }

    @Test
    fun testFailedImmediatePushLeavesPendingPushRow() = runBlocking {
        val session = mockk<ClinicSession> {
            every { isAuthorized } returns true
            every { activeClinicId } returns "CLINIC_A"
            every { uid } returns "doc-1"
        }
        every { sessionManager.session } returns MutableStateFlow(session)
        every { authManager.userProfile } returns MutableStateFlow(null)
        val syncMgr = mockk<SyncManager>(relaxed = true)
        every { syncManagerLazy.get() } returns syncMgr
        coEvery { syncMgr.pushAuditLog(any()) } throws RuntimeException("Network error")

        repository.logAction(AuditActions.PATIENT_VIEWED, "TYPE", "ID")

        coVerify(exactly = 0) { pendingPushDao.delete(any()) }
        coVerify { pendingPushDao.insert(any()) }
    }
}
