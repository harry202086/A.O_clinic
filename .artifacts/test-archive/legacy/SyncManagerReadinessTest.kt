package com.aoclinic.system

import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.repo.ClinicRepository
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncManagerReadinessTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private lateinit var syncManager: SyncManager
    private val repo = mockk<ClinicRepository>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val networkMonitor = mockk<NetworkMonitor>(relaxed = true)
    private val dbInstance = mockk<AppDatabase>(relaxed = true)
    private val firestore = mockk<FirebaseFirestore>(relaxed = true)
    private val pendingPushDao = mockk<PendingPushDao>(relaxed = true)

    private val sessionFlow = MutableStateFlow(ClinicSession(sessionState = SessionState.SIGNED_OUT))
    private val onlineFlow = MutableStateFlow(true)

    @Before
    fun setup() {
        every { sessionManager.session } returns sessionFlow
        every { networkMonitor.isOnline } returns onlineFlow
        
        syncManager = SyncManager(
            context = mockk(relaxed = true),
            repoLazy = { repo },
            authManager = authManager,
            sessionManager = sessionManager,
            networkMonitor = networkMonitor,
            dbInstance = dbInstance,
            db = firestore,
            pendingPushDao = pendingPushDao
        )
        
        // Replace applicationScope with testScope for deterministic execution
        val field = SyncManager::class.java.getDeclaredField("applicationScope")
        field.isAccessible = true
        field.set(syncManager, testScope)
    }

    @Test
    fun `test SyncManager waits for authorized session before starting`() = testScope.runTest {
        syncManager.startRealtimeSync()
        advanceUntilIdle()
        
        // Initially signed out
        coVerify(exactly = 0) { repo.forcePushAllLocalDataToFirebase(any()) }
        
        // Session becomes resolving (not yet authorized)
        sessionFlow.value = ClinicSession(sessionState = SessionState.RESOLVING_SESSION)
        advanceUntilIdle()
        coVerify(exactly = 0) { repo.forcePushAllLocalDataToFirebase(any()) }
        
        // Session becomes authorized
        sessionFlow.value = ClinicSession(
            activeClinicId = "clinic_123",
            membershipStatus = MembershipStatus.ACTIVE,
            role = UserRole.OWNER,
            sessionState = SessionState.SESSION_READY
        )
        advanceUntilIdle()
        
        coVerify(exactly = 0) { repo.forcePushAllLocalDataToFirebase(any()) }
    }

    @Test
    fun `test SyncManager stops and clears data when session becomes unauthorized`() = testScope.runTest {
        syncManager.startRealtimeSync()
        
        // Start authorized
        sessionFlow.value = ClinicSession(
            activeClinicId = "clinic_123",
            membershipStatus = MembershipStatus.ACTIVE,
            role = UserRole.OWNER,
            sessionState = SessionState.SESSION_READY
        )
        advanceUntilIdle()
        
        // Session becomes unauthorized
        sessionFlow.value = ClinicSession(sessionState = SessionState.SIGNED_OUT)
        advanceUntilIdle()
        
        // Check if currentActiveClinicId was cleared internally
        val field = SyncManager::class.java.getDeclaredField("currentActiveClinicId")
        field.isAccessible = true
        assertNull(field.get(syncManager))
    }

    @Test
    fun `test pushToCloud throws SECURITY_VIOLATION when session not ready`() = testScope.runTest {
        sessionFlow.value = ClinicSession(sessionState = SessionState.RESOLVING_SESSION)
        
        try {
            syncManager.pushToCloud("test", "id", Any())
            fail("Expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("SECURITY_VIOLATION"))
            assertTrue(e.message!!.contains("No active authorized ClinicSession found"))
        }
    }

    @Test
    fun `test pushToCloud rejects unauthorized clinicId tampering`() = testScope.runTest {
        sessionFlow.value = ClinicSession(
            activeClinicId = "clinic_A",
            membershipStatus = MembershipStatus.ACTIVE,
            role = UserRole.OWNER,
            sessionState = SessionState.SESSION_READY
        )
        
        try {
            // Attempt to push to Clinic B while authorized for Clinic A
            syncManager.pushToCloud("test", "id", Any(), targetClinicId = "clinic_B")
            fail("Expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("SECURITY_VIOLATION"))
            assertTrue(e.message!!.contains("Attempted to push data to unauthorized clinicId 'clinic_B'"))
        }
    }
}
