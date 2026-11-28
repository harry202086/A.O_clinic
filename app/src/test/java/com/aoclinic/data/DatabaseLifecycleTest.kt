package com.aoclinic.data

import android.content.Context
import android.content.SharedPreferences
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import io.mockk.*
import net.sqlcipher.database.SupportFactory
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.Ignore
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseLifecycleTest {

    private val context = mockk<Context>(relaxed = true)
    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)

    @Before
    fun setup() {
        every { context.getSharedPreferences(any(), any()) } returns prefs
        every { prefs.edit() } returns editor
        every { editor.putBoolean(any(), any()) } returns editor
        every { editor.apply() } just Runs
        every { prefs.getBoolean(any(), any()) } returns true
        every { context.filesDir } returns Files.createTempDirectory("files").toFile()
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    @Ignore("SQLCipher native libraries are only available in Android instrumentation runtime")
    fun testSupportFactoryReopenLifecycleWithoutClearingPassphrase() {
        val tempDir = Files.createTempDirectory("db_test").toFile()
        val dbFile = File(tempDir, "test_core.db")
        every { context.getDatabasePath("ao_clinic_core.db") } returns dbFile

        val rawKey = ByteArray(32) { 1 }
        val passphrase = rawKey.clone()

        // Using clearPassphrase = false
        val factory = SupportFactory(passphrase, null, false)

        // Verify opening and closing multiple times doesn't throw passphrase cleared exception
        val helper1 = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val sqliteDb1 = helper1.writableDatabase
        sqliteDb1.version = 1
        sqliteDb1.close()

        val helper2 = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val sqliteDb2 = helper2.writableDatabase
        assertEquals(1, sqliteDb2.version)
        sqliteDb2.close()

        tempDir.deleteRecursively()
    }

    @Test
    fun testFailedMigrationDoesNotMarkMigrationDone() {
        val tempDir = Files.createTempDirectory("db_test").toFile()
        val coreDb = File(tempDir, "ao_clinic_core.db")
        coreDb.writeText("invalid plaintext content")

        every { context.getDatabasePath("ao_clinic_core.db") } returns coreDb
        every { context.getDatabasePath("ao_clinic_core_migrating.db") } returns File(tempDir, "migrating.db")
        every { prefs.getBoolean("db_migration_done_v3", false) } returns false

        DatabaseKeyManager.migrateToEncryptedDatabase(context)

        verify(exactly = 0) { editor.putBoolean("db_migration_done_v3", true) }
        tempDir.deleteRecursively()
    }
}
