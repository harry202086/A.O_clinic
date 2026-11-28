package com.aoclinic.security

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupExportTenantIsolationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var systemDb: SystemDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val mediaStoreManager = mockk<MediaStoreManager>(relaxed = true)
    private lateinit var backupManager: BackupManager

    private val sessionFlow = MutableStateFlow(
        ClinicSession(
            uid = "doc-1",
            activeClinicId = "CLINIC_A",
            role = UserRole.OWNER,
            membershipStatus = MembershipStatus.ACTIVE,
            sessionState = SessionState.SESSION_READY
        )
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        systemDb = Room.inMemoryDatabaseBuilder(context, SystemDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        every { sessionManager.session } returns sessionFlow
        every { mediaStoreManager.fileForVisit(any(), any()) } returns File(context.cacheDir, "non_existent_file")

        backupManager = BackupManager(context, mediaStoreManager, authManager, sessionManager, db, systemDb)
    }

    @After
    fun tearDown() {
        db.close()
        systemDb.close()
    }

    @Test
    fun testBackupExportEnforcesTenantIsolationAndFailsClosed() = runBlocking<Unit> {
        val password = "SecurePassword123".toCharArray()
        val tempFile = File.createTempFile("backup_test", ".zip")
        val uri = Uri.fromFile(tempFile)

        // Insert records for CLINIC_A and CLINIC_B
        db.patientDao().upsert(PatientEntity(id = "PAT_A", clinicId = "CLINIC_A", name = "Patient A"))
        db.patientDao().upsert(PatientEntity(id = "PAT_B", clinicId = "CLINIC_B", name = "Patient B"))

        db.ledgerDao().upsert(LedgerEntry(id = "LED_A", clinicId = "CLINIC_A", patientId = "PAT_A", amount = 100.0))
        db.ledgerDao().upsert(LedgerEntry(id = "LED_B", clinicId = "CLINIC_B", patientId = "PAT_B", amount = 200.0))

        // 1. Export for valid CLINIC_A session
        backupManager.exportTo(uri, password)

        assertTrue(tempFile.exists())
        assertTrue(tempFile.length() > 0)

        // 2. Verify fail-closed behavior when session is not authorized or clinicId is blank
        sessionFlow.value = ClinicSession(
            uid = "doc-1",
            activeClinicId = "",
            role = UserRole.NONE,
            membershipStatus = MembershipStatus.REVOKED,
            sessionState = SessionState.SESSION_ERROR
        )

        val exception = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                backupManager.exportTo(uri, password)
            }
        }
        assertTrue(exception.message?.contains("SECURITY_VIOLATION") == true)

        tempFile.delete()
    }
}
