package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.aoclinic.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppDatabaseMigrationTest {

    private val TEST_DB = "migration-149-150-test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
    )

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath(TEST_DB).delete()
    }

    @Test
    fun testMigration149To150DropsSyncIntentsV2AndKeepsData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Create database at version 149 using exported schema 149.json
        val db149 = helper.createDatabase(TEST_DB, 149)

        // 2. Create sync_intents_v2 table (which existed in 149 before removal) and insert test data
        db149.execSQL("CREATE TABLE IF NOT EXISTS sync_intents_v2 (id TEXT PRIMARY KEY NOT NULL);")
        db149.execSQL("INSERT INTO sync_intents_v2 (id) VALUES ('intent_1');")

        // Insert a test row into 'patients' table to verify existing data is preserved
        db149.execSQL("INSERT INTO patients (id, clinicId, name, updatedAt) VALUES ('pat_1', 'clinic_1', 'John Doe', 1000L);")
        db149.close()

        // 3. Run migration from 149 to 150
        val db150 = helper.runMigrationsAndValidate(TEST_DB, 150, true, AppDatabase.MIGRATION_149_150)

        // 4. Assert sync_intents_v2 table is gone
        var tableCount = 0
        db150.query("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='sync_intents_v2';").use { cursor ->
            if (cursor.moveToFirst()) {
                tableCount = cursor.getInt(0)
            }
        }
        assertEquals("sync_intents_v2 table must be dropped", 0, tableCount)

        // 5. Assert patients table still exists with its row intact
        var patientName = ""
        db150.query("SELECT name FROM patients WHERE id='pat_1';").use { cursor ->
            if (cursor.moveToFirst()) {
                patientName = cursor.getString(0)
            }
        }
        assertEquals("John Doe", patientName)

        db150.close()

        // 6. Assert database opens at 150 successfully via Room
        val openedDb = Room.databaseBuilder(context, AppDatabase::class.java, TEST_DB)
            .addMigrations(AppDatabase.MIGRATION_149_150)
            .allowMainThreadQueries()
            .build()

        val count = openedDb.patientDao().getAllOnce("clinic_1").size
        assertTrue("Database opens at 150 and reads data successfully", count > 0)
        openedDb.close()
    }
}
