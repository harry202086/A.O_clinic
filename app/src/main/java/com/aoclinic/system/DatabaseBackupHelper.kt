package com.aoclinic.system

import android.content.Context
import android.util.Log
import com.aoclinic.data.db.AppDatabase
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DatabaseBackupHelper @Inject constructor(
    private val context: Context,
    private val db: AppDatabase
) {
    private val TAG = "DatabaseBackup"

    /**
     * Exports the current SQLite database to the app's external files directory.
     * This creates a safe rollback point during the HARD FREEZE phase.
     */
    fun exportDatabase(): String? {
        return try {
            db.close() // Ensure all journals are checkpointed
            
            val dbFile = context.getDatabasePath("ao_clinic_db")
            if (!dbFile.exists()) return null

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupDir = context.getExternalFilesDir("backups")
            if (backupDir?.exists() == false) backupDir.mkdirs()

            val backupFile = File(backupDir, "ao_clinic_backup_$timeStamp.db")
            
            dbFile.inputStream().use { input ->
                FileOutputStream(backupFile).use { output ->
                    input.copyTo(output)
                }
            }

            Log.i(TAG, "HARD_FREEZE: Database backed up to: ${backupFile.absolutePath}")
            backupFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "HARD_FREEZE: Backup failed", e)
            null
        }
    }

    fun getLatestBackupInfo(): String {
        val backupDir = context.getExternalFilesDir("backups")
        val files = backupDir?.listFiles()?.sortedByDescending { it.lastModified() }
        return if (files.isNullOrEmpty()) "No backups found" 
               else "Latest: ${files[0].name} (${files[0].length() / 1024} KB)"
    }
}
