package com.aoclinic.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

@RunWith(RobolectricTestRunner::class)
@Config(application = ChainCoverageTest.DummyApp::class, manifest = Config.NONE)
class ChainCoverageTest {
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

    private fun getDbPath(name: String): String {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = c.getDatabasePath(name)
        f.parentFile?.mkdirs()
        return f.absolutePath
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun chain_all_trusted_starts_reach_135() {
        val trustedStarts = listOf(100, 101, 105, 106, 107, 108, 109) + (111..125).toList() + (127..134).toList()

        val conciseTableLines = mutableListOf<String>()
        val fullReportLines = mutableListOf<String>()
        val trustedFailures = mutableListOf<String>()

        fullReportLines.add("=== CHAIN COVERAGE REPORT ===")
        fullReportLines.add("")

        for (v in trustedStarts) {
            val dbPath = getDbPath("chain_$v.db")
            try {
                helper.createDatabase(dbPath, v).close()
                val migrations = AppDatabase.ALL_MIGRATIONS.filter { it.startVersion >= v }.toTypedArray()
                helper.runMigrationsAndValidate(dbPath, 135, true, *migrations).close()
                val status = "$v: PASS"
                conciseTableLines.add(status)
                fullReportLines.add(status)
            } catch (e: Exception) {
                val msg = (e.message ?: "").take(300).replace("\n", " ")
                val status = "$v: FAIL ${e.javaClass.name}: $msg"
                conciseTableLines.add(status)
                trustedFailures.add(status)

                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                fullReportLines.add(status)
                fullReportLines.add("Full Stack Trace:")
                fullReportLines.add(sw.toString())
                fullReportLines.add("----------------------------------------")
            } finally {
                try { File(dbPath).delete() } catch (_: Exception) {}
            }
        }

        // Untrusted start 126
        val v126 = 126
        val dbPath126 = getDbPath("chain_126.db")
        val label126 = "126 (UNTRUSTED start shape, schema file provenance unsettled)"
        try {
            helper.createDatabase(dbPath126, v126).close()
            val migrations126 = AppDatabase.ALL_MIGRATIONS.filter { it.startVersion >= v126 }.toTypedArray()
            helper.runMigrationsAndValidate(dbPath126, 135, true, *migrations126).close()
            val status = "$label126: PASS"
            conciseTableLines.add(status)
            fullReportLines.add(status)
        } catch (e: Exception) {
            val msg = (e.message ?: "").take(300).replace("\n", " ")
            val status = "$label126: FAIL ${e.javaClass.name}: $msg"
            conciseTableLines.add(status)

            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            fullReportLines.add(status)
            fullReportLines.add("Full Stack Trace:")
            fullReportLines.add(sw.toString())
            fullReportLines.add("----------------------------------------")
        } finally {
            try { File(dbPath126).delete() } catch (_: Exception) {}
        }

        val reportDir = File("build/reports")
        reportDir.mkdirs()
        val reportFile = File(reportDir, "chain_report.txt")
        reportFile.writeText(fullReportLines.joinToString("\n"))

        val conciseTableText = conciseTableLines.joinToString("\n")
        println("=== CONCISE CHAIN REPORT ===")
        println(conciseTableText)

        assertTrue(
            "trusted starts failed:\n$conciseTableText",
            trustedFailures.isEmpty()
        )
    }
}
