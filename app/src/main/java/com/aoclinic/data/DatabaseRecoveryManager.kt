package com.aoclinic.data

import android.content.Context
import android.util.Log
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.repo.AuditActions
import net.sqlcipher.database.SQLiteDatabase
import java.io.File

data class RecoveryTableResult(
    val tableName: String,
    val restoredCount: Int,
    val skippedCount: Int,
    val errorType: String? = null
)

data class RecoverySummary(
    val corruptedFileName: String,
    val results: List<RecoveryTableResult>
)

object DatabaseRecoveryManager {

    private const val PREFS_NAME = "ao_clinic_secure_meta"

    fun findCorruptedDatabase(context: Context): File? {
        val dbFile = context.getDatabasePath("ao_clinic_core.db")
        val parent = dbFile.parentFile ?: return null
        if (!parent.exists()) return null

        val files = parent.listFiles { _, name -> name.contains(".corrupted_") } ?: return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        return files.firstOrNull { file ->
            val imported = prefs.getBoolean("db_recovered_imported_${file.name}", false)
            !imported
        }
    }

    fun isImported(context: Context, fileName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("db_recovered_imported_$fileName", false)
    }

    fun markImported(context: Context, fileName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("db_recovered_imported_$fileName", true).apply()
    }

    suspend fun recoverData(context: Context, corruptedFile: File, liveDb: AppDatabase): RecoverySummary {
        val passphrase = DatabaseKeyManager.getOrCreateKey(context)
        val passphraseHex = "x'" + passphrase.joinToString("") { "%02x".format(it) } + "'"

        val restoredResults = mutableMapOf<String, Triple<Int, Int, String?>>()
        val tables = listOf(
            "tooth_diagnoses",
            "treatment_sessions",
            "canals",
            "clinical_procedures",
            "clinic_diagnosis_catalog",
            "diagnosis_procedure_links",
            "note_templates",
            "audit_logs"
        )

        try {
            val srcDb = SQLiteDatabase.openDatabase(
                corruptedFile.absolutePath,
                passphraseHex,
                null,
                SQLiteDatabase.OPEN_READONLY
            )

            val liveSupportDb = liveDb.openHelper.writableDatabase

            for (table in tables) {
                var restored = 0
                var skipped = 0
                var tableError: String? = null
                try {
                    val cursor = srcDb.rawQuery("SELECT * FROM $table", null)
                    val columnNames = cursor.columnNames
                    val pkIndex = columnNames.indexOf("id").takeIf { it >= 0 } ?: 0

                    while (cursor.moveToNext()) {
                        val idVal = cursor.getString(pkIndex)
                        var parentValid = true
                        if (table == "tooth_diagnoses") {
                            val patientIdIdx = columnNames.indexOf("patientId")
                            if (patientIdIdx >= 0) {
                                val pid = cursor.getString(patientIdIdx)
                                val pCursor = liveSupportDb.query("SELECT 1 FROM patients WHERE id = ?", arrayOf(pid))
                                parentValid = pCursor.moveToFirst()
                                pCursor.close()
                            }
                        } else if (table == "clinical_procedures") {
                            val visitIdIdx = columnNames.indexOf("visitId")
                            if (visitIdIdx >= 0) {
                                val vid = cursor.getString(visitIdIdx)
                                val vCursor = liveSupportDb.query("SELECT 1 FROM visits WHERE id = ?", arrayOf(vid))
                                parentValid = vCursor.moveToFirst()
                                vCursor.close()
                            }
                        } else if (table == "treatment_sessions") {
                            val procIdIdx = columnNames.indexOf("procedureId")
                            if (procIdIdx >= 0) {
                                val procId = cursor.getString(procIdIdx)
                                val prCursor = liveSupportDb.query("SELECT 1 FROM tooth_records WHERE id = ? UNION SELECT 1 FROM clinical_procedures WHERE id = ?", arrayOf(procId, procId))
                                parentValid = prCursor.moveToFirst()
                                prCursor.close()
                            }
                        } else if (table == "canals") {
                            val sessIdIdx = columnNames.indexOf("sessionId")
                            if (sessIdIdx >= 0) {
                                val sessId = cursor.getString(sessIdIdx)
                                val sCursor = liveSupportDb.query("SELECT 1 FROM treatment_sessions WHERE id = ?", arrayOf(sessId))
                                parentValid = sCursor.moveToFirst()
                                sCursor.close()
                            }
                        }

                        if (!parentValid) {
                            skipped++
                            continue
                        }

                        val placeholders = columnNames.joinToString(",") { "?" }
                        val sql = "INSERT OR IGNORE INTO $table (${columnNames.joinToString(",")}) VALUES ($placeholders)"

                        val bindArgs = arrayOfNulls<Any>(columnNames.size)
                        for (i in columnNames.indices) {
                            bindArgs[i] = when (cursor.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                android.database.Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                                android.database.Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                                android.database.Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i)
                                else -> null
                            }
                        }

                        try {
                            liveSupportDb.execSQL(sql, bindArgs)
                            restored++
                        } catch (e: Exception) {
                            skipped++
                        }
                    }
                    cursor.close()
                } catch (e: Exception) {
                    tableError = "${e.javaClass.simpleName}: ${e.message}"
                    Log.w("DatabaseRecoveryManager", "Could not recover table $table from corrupted db", e)
                }
                restoredResults[table] = Triple(restored, skipped, tableError)
            }
            srcDb.close()

            val totalRestored = restoredResults.values.sumOf { it.first }
            val totalSkipped = restoredResults.values.sumOf { it.second }
            try {
                val auditEntity = AuditLogEntity(
                    id = com.aoclinic.system.IdGenerator.audit(),
                    clinicId = "system",
                    action = AuditActions.RECOVER_DATABASE,
                    entityType = "DATABASE",
                    entityId = corruptedFile.name,
                    oldValue = "Restored: $totalRestored rows, Skipped: $totalSkipped rows.",
                    timestamp = System.currentTimeMillis()
                )
                liveDb.auditLogDao().insert(auditEntity)
            } catch (e: Exception) {
                Log.e("DatabaseRecoveryManager", "Failed to record recovery audit log", e)
            }

            markImported(context, corruptedFile.name)

            val summaryList = restoredResults.map { (tbl, data) ->
                RecoveryTableResult(tbl, data.first, data.second, data.third)
            }
            return RecoverySummary(corruptedFile.name, summaryList)

        } catch (e: Exception) {
            Log.e("DatabaseRecoveryManager", "Failed to open or recover corrupted database", e)
            throw e
        }
    }
}
