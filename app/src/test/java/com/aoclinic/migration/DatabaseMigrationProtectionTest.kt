package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DatabaseMigrationProtectionTest {

    @Test
    fun testFailingMigrationDoesNotDestroyDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_failure.db"
        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        // Create initial DB and force version to 1
        val initialDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val writableDb = initialDb.openHelper.writableDatabase
        writableDb.execSQL("PRAGMA user_version = 1;")
        writableDb.close()
        initialDb.close()
        assertTrue(dbFile.exists())

        // Now try to open with throwing migration
        val throwingMigration = object : Migration(1, 141) {
            override fun migrate(db: SupportSQLiteDatabase) {
                throw RuntimeException("Intentional migration failure")
            }
        }

        var exceptionThrown = false
        try {
            val failingDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .addMigrations(throwingMigration)
                .build()
            failingDb.openHelper.writableDatabase.close()
            failingDb.close()
        } catch (e: Exception) {
            exceptionThrown = true
        }

        assertTrue("Exception must be thrown by failing migration", exceptionThrown)
        assertTrue("Database file must still exist and not be wiped", dbFile.exists())
    }
}
