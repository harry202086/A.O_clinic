package com.aoclinic.migration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aoclinic.data.db.AppDatabase
import org.junit.Assert.assertEquals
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
        val schemaFile = listOf(
            File("schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json"),
            File("app/schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json"),
            File("../app/schemas/com.aoclinic.data.db.AppDatabase/$currentVersion.json")
        ).find { it.exists() }

        if (schemaFile == null || !schemaFile.exists()) {
            fail("the schema and the version disagree; bump CURRENT_VERSION and add a migration. (Schema file $currentVersion.json not found)")
        }

        val jsonText = schemaFile!!.readText()
        val regex = "\"identityHash\"\\s*:\\s*\"([^\"]+)\"".toRegex()
        val match = regex.find(jsonText)
        val schemaHash = match?.groups?.get(1)?.value
        if (schemaHash.isNullOrBlank()) {
            fail("the schema and the version disagree; bump CURRENT_VERSION and add a migration. (Could not parse identityHash from $currentVersion.json)")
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

        assertEquals(
            "the schema and the version disagree; bump CURRENT_VERSION and add a migration.",
            schemaHash,
            dbHash
        )
    }
}
