package com.aoclinic.data.db

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = SchemaGapAuditTest.DummyApp::class, manifest = Config.NONE)
class SchemaGapAuditTest {
    class DummyApp : android.app.Application() {
        override fun onCreate() {
            super.onCreate()
            if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(
                    this,
                    com.google.firebase.FirebaseOptions.Builder()
                        .setApplicationId("1:1234567890:android:abcdef")
                        .setApiKey("fake-api-key")
                        .setProjectId("fake-project-id")
                        .build()
                )
            }
        }
    }

    private val TEST_DB: String by lazy {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val f = c.getDatabasePath("schema-audit.db")
        f.parentFile?.mkdirs()
        f.absolutePath
    }

    @Test
    fun runAudit() {
        val auditLines = mutableListOf<String>()
        try {
            // Run A: start 100, migrations 100..121, target 121
            auditLines.addAll(runAuditRun("AUDIT_A", 100, 121, 121))
        } catch (e: Exception) {
            auditLines.add("AUDIT_A ERROR: ${e.message}")
        }

        try {
            // Run B: start 122, migrations 122..133, target 133
            auditLines.addAll(runAuditRun("AUDIT_B", 122, 133, 133))
        } catch (e: Exception) {
            auditLines.add("AUDIT_B ERROR: ${e.message}")
        }

        // Write to app/build/schema-gap-audit.txt
        try {
            val outFile = File("app/build/schema-gap-audit.txt")
            outFile.parentFile?.mkdirs()
            outFile.writeText(auditLines.joinToString("\n"))
        } catch (_: Exception) {}

        for (line in auditLines) {
            println(line)
        }
    }

    private fun runAuditRun(prefix: String, start: Int, end: Int, targetVersion: Int): List<String> {
        val lines = mutableListOf<String>()
        val helper = MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase::class.java
        )

        try {
            // 1) create database at start version
            File(TEST_DB).delete()
            helper.createDatabase(TEST_DB, start).close()

            // 2) Reopen DB with callback
            val config = SupportSQLiteOpenHelper.Configuration.builder(ApplicationProvider.getApplicationContext())
                .name(TEST_DB)
                .callback(object : SupportSQLiteOpenHelper.Callback(start) {
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
            val db = FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase

            // 3) Apply each selected migration in ascending startVersion
            val selectedMigrations = AppDatabase.ALL_MIGRATIONS
                .filter { it.startVersion >= start && it.endVersion <= end }
                .sortedBy { it.startVersion }

            for (m in selectedMigrations) {
                db.beginTransaction()
                try {
                    m.migrate(db)
                    db.setTransactionSuccessful()
                } catch (e: Exception) {
                    lines.add("$prefix migration ${m.startVersion}->${m.endVersion} threw: ${e.message}")
                } finally {
                    try {
                        db.endTransaction()
                    } catch (_: Exception) {}
                }
            }

            // 4) Read JSON file for targetVersion
            val jsonFile = listOf(
                File("schemas/com.aoclinic.data.db.AppDatabase/$targetVersion.json"),
                File("app/schemas/com.aoclinic.data.db.AppDatabase/$targetVersion.json")
            ).firstOrNull { it.exists() }

            if (jsonFile == null || !jsonFile.exists()) {
                lines.add("$prefix ERROR: Schema json file for version $targetVersion not found")
                db.close()
                return lines
            }

            val jsonStr = jsonFile.readText()
            val root = JSONObject(jsonStr)
            val databaseObj = root.getJSONObject("database")
            val entitiesArray = databaseObj.getJSONArray("entities")

            val expectedTables = mutableSetOf<String>()

            for (i in 0 until entitiesArray.length()) {
                val entity = entitiesArray.getJSONObject(i)
                val tableName = entity.getString("tableName")
                if (tableName.startsWith("room_")) continue
                expectedTables.add(tableName)

                // Check if table exists in DB
                val tableExists = queryCheck(db, "SELECT count(*) FROM sqlite_master WHERE type='table' and name='$tableName'") > 0
                if (!tableExists) {
                    lines.add("$prefix MISSING TABLE $tableName")
                    continue
                }

                // Check columns via PRAGMA table_info
                val dbColumns = mutableMapOf<String, Int>() // columnName -> notnull (1 or 0)
                db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    val notnullIdx = cursor.getColumnIndex("notnull")
                    while (cursor.moveToNext()) {
                        val colName = cursor.getString(nameIdx)
                        val notnullVal = cursor.getInt(notnullIdx)
                        dbColumns[colName] = notnullVal
                    }
                }

                val fieldsArray = entity.getJSONArray("fields")
                for (j in 0 until fieldsArray.length()) {
                    val field = fieldsArray.getJSONObject(j)
                    val colName = field.getString("columnName")
                    val expectedNotNull = field.optBoolean("notNull", false)

                    if (!dbColumns.containsKey(colName)) {
                        lines.add("$prefix MISSING COLUMN $tableName.$colName")
                    } else {
                        val foundNotNullInt = dbColumns[colName]!!
                        val foundNotNull = foundNotNullInt == 1
                        if (expectedNotNull != foundNotNull) {
                            lines.add("$prefix NOTNULL MISMATCH $tableName.$colName expected=$expectedNotNull found=$foundNotNull")
                        }
                    }
                }

                // Check indices via PRAGMA index_list
                val dbIndices = mutableSetOf<String>()
                db.query("PRAGMA index_list(`$tableName`)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        val idxName = cursor.getString(nameIdx)
                        dbIndices.add(idxName)
                    }
                }

                if (entity.has("indices")) {
                    val indicesArray = entity.getJSONArray("indices")
                    for (k in 0 until indicesArray.length()) {
                        val indexObj = indicesArray.getJSONObject(k)
                        val idxName = indexObj.getString("name")
                        if (!dbIndices.contains(idxName)) {
                            lines.add("$prefix MISSING INDEX $tableName.$idxName")
                        }
                    }
                }
            }

            // Check extra tables in DB
            val realTables = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    realTables.add(cursor.getString(nameIdx))
                }
            }

            for (t in realTables) {
                if (t.startsWith("sqlite_") || t == "android_metadata" || t == "room_master_table" || t.startsWith("room_")) continue
                if (!expectedTables.contains(t)) {
                    lines.add("$prefix EXTRA TABLE $t")
                }
            }

            db.close()
        } catch (e: Exception) {
            lines.add("$prefix EXCEPTION: ${e.message}")
        }
        return lines
    }

    private fun queryCheck(db: SupportSQLiteDatabase, sql: String): Int {
        db.query(sql).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getInt(0)
            }
        }
        return 0
    }
}
