package com.aoclinic.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.mockk.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class DatabaseKeyManagerEncryptionTest {

    private val context = mockk<Context>(relaxed = true)
    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val dbFile = mockk<File>(relaxed = true)

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0

        every { context.getSharedPreferences(any(), any()) } returns prefs
        every { prefs.edit() } returns editor
        every { editor.putBoolean(any(), any()) } returns editor
        every { editor.apply() } just Runs
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testMigrationFailureDoesNotSetMigrationDonePref() {
        // When migration encounters an exception (e.g. invalid database / not a database),
        // MIGRATION_DONE_PREF must NEVER be set to true.
        every { prefs.getBoolean("db_migration_done_v3", false) } returns false
        
        // Mock getDatabasePath returning a non-existent or corrupted file to trigger exception or path check
        val tempDir = createTempDir()
        val coreDb = File(tempDir, "ao_clinic_core.db")
        coreDb.writeText("invalid plaintext content that is not a sqlite db")
        
        every { context.getDatabasePath("ao_clinic_core.db") } returns coreDb
        every { context.getDatabasePath("ao_clinic_core_migrating.db") } returns File(tempDir, "ao_clinic_core_migrating.db")

        DatabaseKeyManager.migrateToEncryptedDatabase(context)

        // Verify MIGRATION_DONE_PREF was never set to true
        verify(exactly = 0) { editor.putBoolean("db_migration_done_v3", true) }
        
        tempDir.deleteRecursively()
    }
}
