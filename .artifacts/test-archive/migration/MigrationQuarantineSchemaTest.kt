package com.aoclinic.migration

import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aoclinic.data.db.AppDatabase
import io.mockk.*
import org.junit.After
import org.junit.Before
import org.junit.Test

class MigrationQuarantineSchemaTest {

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any()) } returns 0
        every { Log.i(any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testMigration96To97QuarantineTableReconstruction() {
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)

        AppDatabase.MIGRATION_96_97.migrate(db)

        verify { db.execSQL(match { it.contains("ALTER TABLE `migration_quarantine_entities` RENAME TO `migration_quarantine_entities_broken`") }) }
        verify { db.execSQL(match { it.contains("CREATE TABLE `migration_quarantine_entities`") && it.contains("id") && it.contains("entityType") && it.contains("recordJson") && it.contains("reason") && it.contains("timestamp") }) }
        verify { db.execSQL(match { it.contains("INSERT OR IGNORE INTO `migration_quarantine_entities`") }) }
        verify { db.execSQL(match { it.contains("DROP TABLE IF EXISTS `migration_quarantine_entities_broken`") }) }
    }
}
