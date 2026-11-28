package com.aoclinic.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import net.sqlcipher.database.SupportFactory
import java.io.File

object SupportDbOpener {
    fun openSupportDatabase(
        context: Context,
        file: File,
        passphraseBytes: ByteArray,
        schemaVersion: Int,
        readOnly: Boolean = false
    ): Pair<SupportSQLiteOpenHelper, SupportSQLiteDatabase> {
        val factory = SupportFactory(passphraseBytes, null, false)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(file.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(schemaVersion) {
                override fun onCreate(db: SupportSQLiteDatabase) {}
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        val helper = factory.create(config)
        val sdb = if (readOnly) helper.readableDatabase else helper.writableDatabase
        return Pair(helper, sdb)
    }
}
