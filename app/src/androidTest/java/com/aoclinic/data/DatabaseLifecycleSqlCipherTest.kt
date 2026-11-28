package com.aoclinic.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.sqlcipher.database.SupportFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabaseLifecycleSqlCipherTest {

    @Test
    fun supportFactoryReopenLifecycleWithoutClearingPassphrase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "sqlcipher-${UUID.randomUUID()}").apply { mkdirs() }
        val dbFile = File(tempDir, "test_core.db")
        val passphrase = ByteArray(32) { 1 }
        val factory = SupportFactory(passphrase.clone(), null, false)

        fun createHelper() = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        try {
            val helper1 = createHelper()
            helper1.writableDatabase.version = 1
            helper1.close()

            val helper2 = createHelper()
            assertEquals(1, helper2.writableDatabase.version)
            helper2.close()
        } finally {
            passphrase.fill(0)
            tempDir.deleteRecursively()
        }
    }
}
