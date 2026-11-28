package com.aoclinic.system

import android.content.Context
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.data.DatabaseKeyManager
import com.aoclinic.data.DatabaseVaultResolver
import com.aoclinic.data.SupportDbOpener
import com.aoclinic.data.db.AppDatabase
import androidx.room.Database
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

sealed class VaultMigrationResult {
    object AlreadyDone : VaultMigrationResult()
    data class Migrated(val vaultName: String) : VaultMigrationResult()
    object RecoveredOrphanVault : VaultMigrationResult()
    data class Skipped(val reason: String) : VaultMigrationResult()
    data class Failed(val reason: String, val messageAr: String, val messageEn: String) : VaultMigrationResult()
}

@Singleton
class VaultMigrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vaultResolver: DatabaseVaultResolver,
    private val db: AppDatabase,
    private val syncManagerProvider: Provider<SyncManager>
) {
    private val syncManager get() = syncManagerProvider.get()

    suspend fun migrateIfNeeded(clinicId: String): VaultMigrationResult = withContext(Dispatchers.IO) {
        val currentVault = vaultResolver.getActiveVault()
        val targetDbName = "ao_clinic_core_$clinicId.db"
        val targetFile = context.getDatabasePath(targetDbName)

        if (BuildConfig.DEBUG) {
            Log.d("VAULT", "migrateIfNeeded start: session clinicId='$clinicId', currentActiveVault='$currentVault', currentDbName='${vaultResolver.getDatabaseName()}'")
        }

        if (clinicId.isBlank()) {
            return@withContext VaultMigrationResult.Skipped("clinicId is blank")
        }

        // If target vault DB already active and file exists, migration is complete
        if (currentVault == clinicId && targetFile.exists()) {
            if (BuildConfig.DEBUG) Log.d("VAULT", "Vault migration already complete for clinicId='$clinicId'")
            vaultResolver.setLastMigrationError(null)
            return@withContext VaultMigrationResult.AlreadyDone
        }

        val legacyFile = context.getDatabasePath("ao_clinic_core.db")

        // Check for orphan vault recovery if currentVault == null and targetFile exists
        if (currentVault == null && targetFile.exists()) {
            val parentDir = legacyFile.parentFile
            val hasMigratedBackup = parentDir?.listFiles()?.any { it.name.startsWith("ao_clinic_core.db.migrated_") } == true
            if (hasMigratedBackup && legacyFile.exists()) {
                val keyBytes = DatabaseKeyManager.getOrCreateKey(context)
                var orphanHelper: androidx.sqlite.db.SupportSQLiteOpenHelper? = null
                var orphanValid = false
                try {
                    val (h, orphanDb) = SupportDbOpener.openSupportDatabase(
                        context,
                        targetFile,
                        keyBytes,
                        (AppDatabase::class.java.getAnnotation(Database::class.java)?.version ?: 133),
                        readOnly = true
                    )
                    orphanHelper = h
                    orphanDb.query("PRAGMA integrity_check;").use { cursor ->
                        if (cursor.moveToFirst()) {
                            orphanValid = "ok".equals(cursor.getString(0), ignoreCase = true)
                        }
                    }
                } catch (e: Exception) {
                    orphanValid = false
                } finally {
                    try { orphanHelper?.close() } catch (e: Exception) {}
                }

                if (orphanValid) {
                    syncManager.enterRestoreQuiescence()
                    try {
                        syncManager.awaitSyncQuiescence()
                        val commitActive = vaultResolver.setActiveVault(clinicId)
                        if (!commitActive) {
                            Log.e("VAULT", "Failed to commit setActiveVault for orphan recovery")
                        }
                        val timestamp = System.currentTimeMillis()
                        val staleBackup = File(legacyFile.parentFile, "ao_clinic_core.db.stale_$timestamp")
                        legacyFile.renameTo(staleBackup)
                        val legacyWal = File("${legacyFile.absolutePath}-wal")
                        if (legacyWal.exists()) {
                            legacyWal.renameTo(File(legacyFile.parentFile, "ao_clinic_core.db-wal.stale_$timestamp"))
                        }
                        val legacyShm = File("${legacyFile.absolutePath}-shm")
                        if (legacyShm.exists()) {
                            legacyShm.renameTo(File(legacyFile.parentFile, "ao_clinic_core.db-shm.stale_$timestamp"))
                        }
                        val commitError = vaultResolver.setLastMigrationError(null)
                        if (!commitError) {
                            Log.e("VAULT", "Failed to commit clearing lastMigrationError for orphan recovery")
                        }
                        if (BuildConfig.DEBUG) Log.d("VAULT", "Successfully recovered orphan vault for clinicId='$clinicId'")
                        return@withContext VaultMigrationResult.RecoveredOrphanVault
                    } finally {
                        syncManager.exitRestoreQuiescence()
                    }
                }
            }
        }

        if (!legacyFile.exists()) {
            val commitActive = vaultResolver.setActiveVault(clinicId)
            if (!commitActive) {
                Log.e("VAULT", "Failed to commit setActiveVault when no legacy DB")
            }
            vaultResolver.setLastMigrationError(null)
            if (BuildConfig.DEBUG) Log.d("VAULT", "No legacy DB found, activated vault '$clinicId'")
            return@withContext VaultMigrationResult.Migrated(targetDbName)
        }

        if (currentVault == null && !targetFile.exists()) {
            syncManager.enterRestoreQuiescence()
            try {
                syncManager.awaitSyncQuiescence()

                val liveDb = db.openHelper.readableDatabase
                val liveVersion = liveDb.version

                // Check tenant integrity across tables on live DB
                val distinctClinics = mutableSetOf<String>()
                val checkTables = listOf("patients", "visits", "ledger_entries", "appointments")

                for (tableName in checkTables) {
                    try {
                        liveDb.query("SELECT DISTINCT clinicId FROM \"$tableName\";").use { cursor ->
                            while (cursor.moveToNext()) {
                                val cid = cursor.getString(0)
                                if (!cid.isNullOrBlank()) {
                                    distinctClinics.add(cid)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // Table might not exist or lacks clinicId column on very old schema, ignore
                    }
                }

                val foreignClinics = distinctClinics.filter { it != clinicId }
                if (foreignClinics.isNotEmpty()) {
                    val errAr = "فشل الترحيل: تبيّن أن قاعدة البيانات القديمة تحتوي على بيانات عيادات متعددة مختلطة (${distinctClinics.joinToString()}). تم إيقاف الترحيل لحماية البيانات."
                    val errEn = "Migration failed: Legacy database contains mixed data from multiple clinics (${distinctClinics.joinToString()}). Migration aborted for data safety."
                    
                    Log.e("VAULT", "MIXED_CLINICS_IN_LEGACY_DB: Found clinics $distinctClinics in legacy db when migrating for $clinicId")
                    vaultResolver.setLastMigrationError("$errAr\n$errEn")
                    return@withContext VaultMigrationResult.Failed("MIXED_CLINICS", errAr, errEn)
                }

                // Count live patients for verification
                var livePatientsCount = 0L
                try {
                    liveDb.query("SELECT COUNT(*) FROM patients;").use { cursor ->
                        if (cursor.moveToFirst()) livePatientsCount = cursor.getLong(0)
                    }
                } catch (e: Exception) {
                    // Ignore if patients table missing
                }

                // Execute WAL checkpoint TRUNCATE on live DB
                liveDb.query("PRAGMA wal_checkpoint(TRUNCATE);").use { it.moveToFirst() }

                // Copy legacy database files to target
                legacyFile.copyTo(targetFile, overwrite = true)

                val legacyWal = File("${legacyFile.absolutePath}-wal")
                if (legacyWal.exists()) {
                    legacyWal.copyTo(File("${targetFile.absolutePath}-wal"), overwrite = true)
                }

                val legacyShm = File("${legacyFile.absolutePath}-shm")
                if (legacyShm.exists()) {
                    legacyShm.copyTo(File("${targetFile.absolutePath}-shm"), overwrite = true)
                }

                // Verify target database using SupportDbOpener
                val keyBytes = DatabaseKeyManager.getOrCreateKey(context)
                var targetHelper: androidx.sqlite.db.SupportSQLiteOpenHelper? = null
                var verifyOk = false

                try {
                    val (h, targetVerifyDb) = SupportDbOpener.openSupportDatabase(
                        context,
                        targetFile,
                        keyBytes,
                        liveVersion,
                        readOnly = true
                    )
                    targetHelper = h

                    var integrityOk = false
                    targetVerifyDb.query("PRAGMA integrity_check;").use { cursorIntegrity ->
                        if (cursorIntegrity.moveToFirst()) {
                            verifyOk = "ok".equals(cursorIntegrity.getString(0), ignoreCase = true)
                            integrityOk = verifyOk
                        }
                    }

                    var targetPatientsCount = 0L
                    try {
                        targetVerifyDb.query("SELECT COUNT(*) FROM patients;").use { cursor ->
                            if (cursor.moveToFirst()) targetPatientsCount = cursor.getLong(0)
                        }
                    } catch (e: Exception) {
                        // Ignore
                    }

                    verifyOk = integrityOk && (targetPatientsCount == livePatientsCount)
                } catch (e: Exception) {
                    verifyOk = false
                } finally {
                    try { targetHelper?.close() } catch (e: Exception) {}
                }

                if (verifyOk) {
                    val commitActive = vaultResolver.setActiveVault(clinicId)
                    if (!commitActive) {
                        Log.e("VAULT", "Failed to commit setActiveVault for migrated vault")
                    }
                    val commitError = vaultResolver.setLastMigrationError(null)
                    if (!commitError) {
                        Log.e("VAULT", "Failed to commit clearing lastMigrationError for migrated vault")
                    }

                    // Rename legacy file as safety backup (no deletion of legacy/wal/shm)
                    val timestamp = System.currentTimeMillis()
                    val safetyBackup = File(legacyFile.parentFile, "ao_clinic_core.db.migrated_$timestamp")
                    legacyFile.renameTo(safetyBackup)
                    if (legacyWal.exists()) {
                        legacyWal.renameTo(File(legacyFile.parentFile, "ao_clinic_core.db-wal.migrated_$timestamp"))
                    }
                    if (legacyShm.exists()) {
                        legacyShm.renameTo(File(legacyFile.parentFile, "ao_clinic_core.db-shm.migrated_$timestamp"))
                    }

                    if (BuildConfig.DEBUG) Log.d("VAULT", "Successfully migrated legacy DB to $targetDbName")
                    return@withContext VaultMigrationResult.Migrated(targetDbName)
                } else {
                    val errAr = "فشل الترحيل: تعذر التحقق من صحة قاعدة البيانات الجديدة بعد النسخ."
                    val errEn = "Migration failed: Target database verification failed after copying."
                    Log.e("VAULT", "Target database verification failed after copy. Aborting migration.")
                    vaultResolver.setLastMigrationError("$errAr\n$errEn")
                    if (targetFile.exists()) targetFile.delete()
                    return@withContext VaultMigrationResult.Failed("VERIFICATION_FAILED", errAr, errEn)
                }

            } catch (e: Exception) {
                val errAr = "فشل الترحيل بسبب خطأ غير متوقع: ${e.message}"
                val errEn = "Migration failed due to an unexpected error: ${e.message}"
                Log.e("VAULT", "Migration failed due to exception", e)
                vaultResolver.setLastMigrationError("$errAr\n$errEn")
                if (targetFile.exists()) targetFile.delete()
                return@withContext VaultMigrationResult.Failed("EXCEPTION", errAr, errEn)
            } finally {
                syncManager.exitRestoreQuiescence()
            }
        }

        vaultResolver.setLastMigrationError(null)
        return@withContext VaultMigrationResult.AlreadyDone
    }
}
