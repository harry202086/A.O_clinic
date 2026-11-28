package com.aoclinic.security

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.*
import com.aoclinic.system.*
import dagger.Lazy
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
class BackupRestoreTenantIsolationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var systemDb: SystemDatabase
    private val authManager = mockk<AuthManager>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val syncManager = mockk<SyncManager>(relaxed = true)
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
    fun testBackupRestoreEnforcesActiveClinicId() = runBlocking {
        val password = "SecurePassword123".toCharArray()
        val tempFile = File.createTempFile("backup_test_restore", ".zip")
        val uri = Uri.fromFile(tempFile)

        // Export for CLINIC_A
        db.patientDao().upsert(PatientEntity(id = "PAT_1", clinicId = "CLINIC_A", name = "Jane Doe"))
        backupManager.exportTo(uri, password)

        // Clear local database
        db.patientDao().deleteAllForClinic("CLINIC_A")
        assertEquals(0, db.patientDao().getAllOnce("CLINIC_A").size)

        // Restore into CLINIC_A session
        backupManager.restoreFrom(uri, password)

        val restored = db.patientDao().getAllOnce("CLINIC_A")
        assertEquals(1, restored.size)
        assertEquals("Jane Doe", restored[0].name)
        assertEquals("CLINIC_A", restored[0].clinicId)

        tempFile.delete()
    }
}
