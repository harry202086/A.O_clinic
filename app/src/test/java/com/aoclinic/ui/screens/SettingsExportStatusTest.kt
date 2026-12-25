package com.aoclinic.ui.screens

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.DatabaseVaultResolver
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.system.*
import io.mockk.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class SettingsExportStatusTest {

    private val maintenanceRepo = mockk<com.aoclinic.data.repo.MaintenanceRepository>(relaxed = true)
    private val backupV2Manager = mockk<BackupV2Manager>(relaxed = true)
    private val backupSecretStore = mockk<BackupSecretStore>(relaxed = true)
    private val legacyMediaMigrator = mockk<LegacyMediaMigrator>(relaxed = true)
    private val security = mockk<SecurityManager>(relaxed = true)
    private val mediaManager = mockk<MediaStoreManager>(relaxed = true)
    private val vaultResolver = mockk<DatabaseVaultResolver>(relaxed = true)
    private val db = mockk<AppDatabase>(relaxed = true)
    private val authManager = mockk<AuthManager>(relaxed = true)

    private lateinit var vm: SettingsVm
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        vm = SettingsVm(
            maintenanceRepo = maintenanceRepo,
            backupV2Manager = backupV2Manager,
            backupSecretStore = backupSecretStore,
            legacyMediaMigrator = legacyMediaMigrator,
            security = security,
            mediaManager = mediaManager,
            vaultResolver = vaultResolver,
            db = db,
            context = context,
            authManager = authManager
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testExportV2ErrorLeavesNonNullStatus() = runBlocking {
        coEvery { backupV2Manager.export(any(), any()) } returns AppResult.Error(AppError.UnknownError("Export failed test"))

        vm.exportV2Data(context, Uri.parse("content://test/backup"), "password".toCharArray())

        for (i in 0 until 50) {
            if (vm.status.value != null) break
            kotlinx.coroutines.delay(20)
        }

        val status = vm.status.value
        assertNotNull(status)
        assertEquals(true, status!!.contains("Export v2 Failed"))
    }
}
