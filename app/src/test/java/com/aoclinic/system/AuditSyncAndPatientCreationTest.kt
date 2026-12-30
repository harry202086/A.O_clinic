package com.aoclinic.system

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import com.aoclinic.domain.AppResult
import com.google.firebase.firestore.DocumentSnapshot
import io.mockk.*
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

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AuditSyncAndPatientCreationTest {

    private lateinit var db: AppDatabase
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
    private val clock = mockk<ClockProvider>(relaxed = true)
    private val accessPolicy = DefaultAccessPolicy()

    private val sessionState: StateFlow<ClinicSession> = MutableStateFlow(
        ClinicSession(
            uid = "DOC_AUDIT_1",
            activeClinicId = "clinic-AUDIT",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
    )

    private lateinit var auditRepo: AuditRepositoryImpl
    private lateinit var patientRepo: PatientRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns sessionState
        every { authManager.userProfile } returns MutableStateFlow(UserProfile(uid = "DOC_AUDIT_1", name = "Dr. Audit"))
        every { authManager.currentUid } returns "DOC_AUDIT_1"
        every { clock.now() } returns 1_000_000L

        auditRepo = AuditRepositoryImpl(
            auditLogDao = db.auditLogDao(),
            pendingPushDao = db.pendingPushDao(),
            authManager = authManager,
            sessionManager = sessionManager,
            syncManagerLazy = dagger.Lazy { syncManager }
        )

        patientRepo = PatientRepository(
            db = db,
            patientDao = db.patientDao(),
            medicalReportDao = db.medicalReportDao(),
            medicalHistoryDao = mockk(relaxed = true),
            mediaDao = db.mediaDao(),
            visitDao = db.visitDao(),
            appointmentDao = db.appointmentDao(),
            labDao = db.labOrderDao(),
            syncManagerLazy = dagger.Lazy { syncManager },
            sessionManager = sessionManager,
            clock = clock,
            mediaRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            clinicalRepoLazy = dagger.Lazy { mockk(relaxed = true) },
            accessPolicy = accessPolicy,
            auditRepo = auditRepo
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testApplyRemoteAuditLogInsertsIfNotPresentAndNoDuplicateOnReapply() = runBlocking {
        val docId = "AUDIT_REMOTE_1"
        val clinicId = "clinic-AUDIT"
        val remoteLog = AuditLogEntity(
            id = docId,
            clinicId = clinicId,
            doctorId = "DOC_REMOTE",
            doctorName = "Dr. Remote",
            patientId = "PAT_1",
            action = AuditActions.PATIENT_CREATED,
            entityType = "PATIENT",
            entityId = "PAT_1",
            timestamp = 1000L
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val realSyncManager = SyncManager(
            context,
            mockk(relaxed = true), sessionManager, mockk(relaxed = true),
            db, mockk(relaxed = true), db.pendingPushDao(),
            mockk(relaxed = true), mockk(relaxed = true), { mockk(relaxed = true) },
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)
        )

        val docSnapshot = mockk<DocumentSnapshot>(relaxed = true)
        every { docSnapshot.toObject(AuditLogEntity::class.java) } returns remoteLog

        val field = SyncManager::class.java.getDeclaredField("syncHandlers")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val handlers = field.get(realSyncManager) as Map<String, suspend (DocumentSnapshot, String, String) -> Unit>
        val handler = handlers["audit_logs"]
        assertNotNull("audit_logs handler must be registered in SyncManager.syncHandlers", handler)

        // Apply remote audit log first time
        handler!!.invoke(docSnapshot, docId, clinicId)

        val savedLogs = db.auditLogDao().getAllOnce(clinicId)
        assertEquals(1, savedLogs.size)
        assertEquals(docId, savedLogs[0].id)
        assertEquals("Dr. Remote", savedLogs[0].doctorName)

        // Apply same remote audit log second time
        handler.invoke(docSnapshot, docId, clinicId)

        val savedLogsAfterReapply = db.auditLogDao().getAllOnce(clinicId)
        assertEquals(1, savedLogsAfterReapply.size) // Not duplicated
        assertEquals(docId, savedLogsAfterReapply[0].id)
    }

    @Test
    fun testAddPatientWritesOnePatientCreatedAuditRowAndEditWritesNone() = runBlocking {
        val newPatient = PatientEntity(
            id = "PAT_NEW_1",
            clinicId = "clinic-AUDIT",
            name = "New Patient"
        )

        // 1. Add new patient
        val result = patientRepo.upsertPatient(newPatient)
        assertTrue(result is AppResult.Success)

        val auditLogs = db.auditLogDao().getAllOnce("clinic-AUDIT")
        assertEquals(1, auditLogs.size)
        assertEquals(AuditActions.PATIENT_CREATED, auditLogs[0].action)
        assertEquals("PAT_NEW_1", auditLogs[0].patientId)
        assertEquals("DOC_AUDIT_1", auditLogs[0].doctorId)

        // Verify successful immediate push leaves the pending push row with status SYNCED
        val pendingPushes = db.pendingPushDao().getForClinic("clinic-AUDIT")
        val auditPush = pendingPushes.find { it.collection == "audit_logs" && it.documentId == auditLogs[0].id }
        assertNotNull(auditPush)
        assertEquals(PendingPushStatus.SYNCED, auditPush!!.status)

        // 2. Edit existing patient
        val editedPatient = newPatient.copy(name = "Edited Patient Name")
        val editResult = patientRepo.upsertPatient(editedPatient)
        assertTrue(editResult is AppResult.Success)

        // Verify no new audit row was written on edit
        val auditLogsAfterEdit = db.auditLogDao().getAllOnce("clinic-AUDIT")
        assertEquals(1, auditLogsAfterEdit.size) // Still 1
    }
}
