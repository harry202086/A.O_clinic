package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppDatabaseSchemaHashGuardTest {

    @Test
    fun testSchemaHashMatchesVersion() {
        val currentVersion = AppDatabase.CURRENT_VERSION
        val failureMessage = "the schema and the version disagree; bump CURRENT_VERSION and add a migration."

        val registryFile = listOf(
            File("schemas/schema-hashes.json"),
            File("app/schemas/schema-hashes.json"),
            File("../app/schemas/schema-hashes.json")
        ).find { it.exists() }

        if (registryFile == null || !registryFile.exists()) {
            fail("$failureMessage (Registry file schema-hashes.json not found)")
        }

        val registryText = registryFile!!.readText()
        val entryRegex = "\"(\\d+)\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        val registryEntries = entryRegex.findAll(registryText).associate {
            it.groupValues[1].toInt() to it.groupValues[2]
        }

        if (registryEntries.isEmpty()) {
            fail("$failureMessage (Registry file schema-hashes.json is empty or unparseable)")
        }

        // 1. Registry entry for CURRENT_VERSION equals identityHash of freshly built database
        val registeredHash = registryEntries[currentVersion]
        if (registeredHash.isNullOrBlank()) {
            fail("$failureMessage (No registry entry in schema-hashes.json for CURRENT_VERSION $currentVersion)")
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        var dbHash = ""
        db.openHelper.writableDatabase.query("SELECT identity_hash FROM room_master_table LIMIT 1;").use { cursor ->
            if (cursor.moveToFirst()) {
                dbHash = cursor.getString(0)
            }
        }
        db.close()

        assertEquals(failureMessage, registeredHash, dbHash)

        // 2. Registry entry equals identityHash inside <CURRENT_VERSION>.json
        val schemaFile = listOf(
            File("schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json"),
            File("app/schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json"),
            File("../app/schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json")
        ).find { it.exists() }

        if (schemaFile == null || !schemaFile.exists()) {
            fail("$failureMessage (Schema file $currentVersion.json not found)")
        }

        val jsonText = schemaFile!!.readText()
        val schemaRegex = "\"identityHash\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        val match = schemaRegex.find(jsonText)
        val jsonHash = match?.groups?.get(1)?.value
        if (jsonHash.isNullOrBlank()) {
            fail("$failureMessage (Could not parse identityHash from $currentVersion.json)")
        }

        assertEquals(failureMessage, registeredHash, jsonHash)

        // 3. No registry entry names a version above CURRENT_VERSION
        val highestVersionInRegistry = registryEntries.keys.maxOrNull() ?: 0
        assertTrue(
            "$failureMessage (Registry contains version $highestVersionInRegistry above CURRENT_VERSION $currentVersion)",
            highestVersionInRegistry <= currentVersion
        )
    }
}
