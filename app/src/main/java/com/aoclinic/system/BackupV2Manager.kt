package com.aoclinic.system

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.data.DatabaseKeyManager
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.SystemDatabase
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupV2Report(
    val fileSize: Long = 0L,
    val tableCount: Int = 0,
    val totalRowCount: Long = 0L,
    val mediaFileCount: Int = 0,
    val thumbFileCount: Int = 0,
    val mediaTotalBytes: Long = 0L,
    val durationMs: Long = 0L,
    val isVerificationSuccess: Boolean = false
)

@Serializable
data class BackupV2RestoreReport(
    val tableCount: Int = 0,
    val totalRowCount: Long = 0L,
    val mediaFileCount: Int = 0,
    val thumbFileCount: Int = 0,
    val mediaTotalBytes: Long = 0L,
    val durationMs: Long = 0L
)

@Serializable
data class BackupV2Manifest(
    val format: Int = 2,
    val schemaVersion: Int = 0,
    val appVersionName: String = "",
    val appVersionCode: Long = 0L,
    val clinicId: String = "",
    val createdAt: Long = 0L,
    val tableCounts: Map<String, Long> = emptyMap(),
    val systemTableCounts: Map<String, Long> = emptyMap(),
    val mediaFileCount: Int = 0,
    val thumbFileCount: Int = 0,
    val mediaTotalBytes: Long = 0L
)

@Singleton
class BackupV2Manager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaManager: MediaStoreManager,
    private val sessionManager: SessionManager,
    private val db: AppDatabase,
    private val systemDb: SystemDatabase,
    private val syncManager: SyncManager
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private fun openSupportDatabase(
        context: Context,
        file: File,
        passphraseBytes: ByteArray,
        schemaVersion: Int,
        readOnly: Boolean = false
    ): Pair<androidx.sqlite.db.SupportSQLiteOpenHelper, androidx.sqlite.db.SupportSQLiteDatabase> {
        val factory = net.sqlcipher.database.SupportFactory(passphraseBytes, null, false)
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(file.absolutePath)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(schemaVersion) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        val helper = factory.create(config)
        val sdb = if (readOnly) helper.readableDatabase else helper.writableDatabase
        return Pair(helper, sdb)
    }

    suspend fun export(password: CharArray, destination: Uri): AppResult<BackupV2Report> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val session = sessionManager.session.value
        val clinicId = if (session.isAuthorized && session.activeClinicId.isNotBlank()) session.activeClinicId else "DEFAULT"

        var currentStep = "Quiesce Writes"
        var tempCoreEnc: File? = null
        var tempSystemEnc: File? = null

        // 1. Quiesce writes during export
        if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
        syncManager.enterRestoreQuiescence()
        try {
            syncManager.awaitSyncQuiescence()
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 2. Perform WAL checkpoint TRUNCATE on core DB and system DB
            currentStep = "Checkpoint Core DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val liveCoreDb = db.openHelper.writableDatabase
            liveCoreDb.query("PRAGMA wal_checkpoint(TRUNCATE);").use { it.moveToFirst() }
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            currentStep = "Checkpoint System DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val liveSystemDb = systemDb.openHelper.writableDatabase
            liveSystemDb.query("PRAGMA wal_checkpoint(TRUNCATE);").use { it.moveToFirst() }
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 3. Create temp encrypted files
            currentStep = "Prepare Temp Files"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val coreEncFile = File(context.cacheDir, "db.enc").also { tempCoreEnc = it }
            if (coreEncFile.exists()) coreEncFile.delete()

            val systemEncFile = File(context.cacheDir, "system.enc").also { tempSystemEnc = it }
            if (systemEncFile.exists()) systemEncFile.delete()

            val pwdStr = String(password)
            val escapedPwd = pwdStr.replace("'", "''")
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 4. ATTACH and export core database
            currentStep = "Export Core DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val coreVersion = liveCoreDb.version
            liveCoreDb.execSQL("ATTACH DATABASE '${coreEncFile.absolutePath}' AS backup KEY '$escapedPwd';")
            liveCoreDb.query("SELECT sqlcipher_export('backup');").use { it.moveToFirst() }
            liveCoreDb.execSQL("PRAGMA backup.user_version = $coreVersion;")
            liveCoreDb.execSQL("DETACH DATABASE backup;")
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 5. ATTACH and export system database
            currentStep = "Export System DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val systemVersion = liveSystemDb.version
            liveSystemDb.execSQL("ATTACH DATABASE '${systemEncFile.absolutePath}' AS backup KEY '$escapedPwd';")
            liveSystemDb.query("SELECT sqlcipher_export('backup');").use { it.moveToFirst() }
            liveSystemDb.execSQL("PRAGMA backup.user_version = $systemVersion;")
            liveSystemDb.execSQL("DETACH DATABASE backup;")
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 6. Verification: Open exported encrypted files and check integrity and row counts
            currentStep = "Verify Core DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val coreVerifyResult = verifyExportedDb(coreEncFile, pwdStr, liveCoreDb)
            if (!coreVerifyResult.isOk) {
                val failureMsg = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${coreVerifyResult.errorMessage}" else "Core database export verification failed: ${coreVerifyResult.errorMessage}"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", failureMsg)
                return@withContext AppResult.Error(AppError.DatabaseError(failureMsg, null))
            }
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            currentStep = "Verify System DB"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val systemVerifyResult = verifyExportedDb(systemEncFile, pwdStr, liveSystemDb)
            if (!systemVerifyResult.isOk) {
                val failureMsg = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${systemVerifyResult.errorMessage}" else "System database export verification failed: ${systemVerifyResult.errorMessage}"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", failureMsg)
                return@withContext AppResult.Error(AppError.DatabaseError(failureMsg, null))
            }
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            val totalTables = coreVerifyResult.tableCount + systemVerifyResult.tableCount
            val totalRows = coreVerifyResult.totalRowCount + systemVerifyResult.totalRowCount

            // 7. Collect media files from disk tree (disk is the source of truth)
            currentStep = "Collect Media Files from Disk Tree"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            val daoMediaItems = db.mediaDao().getAllOnce(clinicId)
            val mediaRoot = mediaManager.clinicMediaRoot() // Documents/AO_Clinic_Data
            val activeClinicDir = mediaManager.clinicMediaRoot(clinicId)

            val allDiskFiles = mutableListOf<Pair<File, String>>() // Pair(File, relativePathUnderMediaRoot)

            fun scanMediaDirectory(dir: File, baseDir: File) {
                if (!dir.exists() || !dir.isDirectory) return
                dir.walkTopDown().filter { it.isFile && !it.name.contains(".tmp_") }.forEach { file ->
                    val relPath = file.relativeTo(baseDir).path.replace('\\', '/')
                    val firstSegment = relPath.split('/').firstOrNull() ?: ""
                    val isOtherClinicFolder = firstSegment.length >= 20 &&
                            firstSegment != clinicId &&
                            firstSegment != "visits" &&
                            firstSegment != "lab" &&
                            firstSegment != "profiles"

                    if (!isOtherClinicFolder) {
                        allDiskFiles.add(file to relPath)
                    }
                }
            }

            scanMediaDirectory(mediaRoot, mediaRoot)
            if (activeClinicDir.exists() && activeClinicDir != mediaRoot) {
                scanMediaDirectory(activeClinicDir, mediaRoot)
            }

            val uniqueFilesMap = allDiskFiles.associateBy { it.second } // Deduplicate by relative path

            if (BuildConfig.DEBUG) {
                Log.d("BACKUP_V2", "Media scan summary: DAO media items count = ${daoMediaItems.size}, Disk files found = ${uniqueFilesMap.size}")
                uniqueFilesMap.values.take(10).forEachIndexed { idx, (file, relPath) ->
                    Log.d("BACKUP_V2", "File #$idx: relPath='$relPath', absPath='${file.absolutePath}', exists=${file.exists()}")
                }
            }

            var mediaCount = 0
            var thumbCount = 0
            var totalMediaBytes = 0L

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 8. Build manifest
            currentStep = "Build Manifest & ZIP Archive"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")
            val packageInfo = try {
                context.packageManager.getPackageInfo(context.packageName, 0)
            } catch (e: Exception) {
                null
            }
            val appVersionName = packageInfo?.versionName ?: ""
            val appVersionCode = packageInfo?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) it.longVersionCode else it.versionCode.toLong()
            } ?: 0L

            val manifest = BackupV2Manifest(
                format = 2,
                schemaVersion = coreVersion,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                clinicId = clinicId,
                createdAt = System.currentTimeMillis(),
                tableCounts = coreVerifyResult.tableCounts,
                systemTableCounts = systemVerifyResult.tableCounts,
                mediaFileCount = 0,
                thumbFileCount = 0,
                mediaTotalBytes = 0L
            )

            // 9. Build zip archive at destination
            context.contentResolver.openOutputStream(destination)?.use { outputStream ->
                ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
                    // Write db.enc
                    if (coreEncFile.exists()) {
                        val dbEntry = ZipEntry("db.enc")
                        zipOut.putNextEntry(dbEntry)
                        coreEncFile.inputStream().use { it.copyTo(zipOut) }
                        zipOut.closeEntry()
                    }

                    // Write system.enc
                    if (systemEncFile.exists()) {
                        val sysEntry = ZipEntry("system.enc")
                        zipOut.putNextEntry(sysEntry)
                        systemEncFile.inputStream().use { it.copyTo(zipOut) }
                        zipOut.closeEntry()
                    }

                    // Write media files and thumbnails from disk tree
                    uniqueFilesMap.values.forEach { (file, relPath) ->
                        if (file.exists() && file.length() > 0L) {
                            val mediaEntry = ZipEntry("media/$relPath")
                            zipOut.putNextEntry(mediaEntry)
                            file.inputStream().use { input -> input.copyTo(zipOut) }
                            zipOut.closeEntry()

                            val fileSize = file.length()
                            if (file.name.startsWith("thumb_")) {
                                thumbCount++
                            } else {
                                mediaCount++
                                totalMediaBytes += fileSize
                            }
                        }
                    }

                    // Write manifest.json
                    val manifestWithMedia = manifest.copy(
                        mediaFileCount = mediaCount,
                        thumbFileCount = thumbCount,
                        mediaTotalBytes = totalMediaBytes
                    )
                    val manifestJson = json.encodeToString(manifestWithMedia)
                    val manifestEntry = ZipEntry("manifest.json")
                    zipOut.putNextEntry(manifestEntry)
                    zipOut.write(manifestJson.toByteArray(Charsets.UTF_8))
                    zipOut.closeEntry()
                }
            } ?: run {
                val failureMsg = if (BuildConfig.DEBUG) "[$currentStep Failed]: Cannot open destination URI for writing" else "Cannot open destination URI for writing"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", failureMsg)
                return@withContext AppResult.Error(AppError.DatabaseError(failureMsg, null))
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            val fileSize = try {
                context.contentResolver.openFileDescriptor(destination, "r")?.use { it.statSize } ?: 0L
            } catch (e: Exception) {
                0L
            }

            val durationMs = System.currentTimeMillis() - startTime

            val report = BackupV2Report(
                fileSize = fileSize,
                tableCount = totalTables,
                totalRowCount = totalRows,
                mediaFileCount = mediaCount,
                thumbFileCount = thumbCount,
                mediaTotalBytes = totalMediaBytes,
                durationMs = durationMs,
                isVerificationSuccess = true
            )

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Backup v2 export completed successfully in ${durationMs}ms! Media files: $mediaCount, thumbs: $thumbCount, bytes: $totalMediaBytes")

            AppResult.Success(report)
        } catch (e: Exception) {
            val failureMsg = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${e.message}" else (e.message ?: "Backup v2 export failed")
            if (BuildConfig.DEBUG) Log.e("BACKUP_V2", failureMsg, e) else Log.e("BackupV2Manager", "Backup v2 export failed", e)
            AppResult.Error(AppError.UnknownError(failureMsg, e))
        } finally {
            try {
                if (tempCoreEnc?.exists() == true) tempCoreEnc?.delete()
                if (tempSystemEnc?.exists() == true) tempSystemEnc?.delete()
            } catch (cleanupEx: Exception) {
                if (BuildConfig.DEBUG) Log.w("BACKUP_V2", "Failed to clean up temp files", cleanupEx)
            }
            syncManager.exitRestoreQuiescence()
        }
    }

    suspend fun restore(source: Uri, password: CharArray): AppResult<BackupV2RestoreReport> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var currentStep = "Reading Manifest"
        val session = sessionManager.session.value
        val activeClinicId = if (session.isAuthorized && session.activeClinicId.isNotBlank()) session.activeClinicId else "DEFAULT"

        val tempDir = File(context.cacheDir, "restore_temp_${UUID.randomUUID()}").apply { mkdirs() }
        val stagingMediaDir = File(context.cacheDir, "media_staging_${UUID.randomUUID()}").apply { mkdirs() }
        val mediaRoot = mediaManager.clinicMediaRoot()

        try {
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            // 1. Read manifest.json and extract files from ZIP
            var manifestJsonStr: String? = null
            var dbEncExtracted = false
            var sysEncExtracted = false
            var extractedMediaCount = 0
            var extractedThumbCount = 0
            var extractedMediaBytes = 0L

            val dbEncFile = File(tempDir, "db.enc")
            val sysEncFile = File(tempDir, "system.enc")

            context.contentResolver.openInputStream(source)?.use { inputStream ->
                ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                    var entry = zipIn.nextEntry
                    while (entry != null) {
                        when {
                            entry.name == "manifest.json" -> {
                                manifestJsonStr = zipIn.readBytes().toString(Charsets.UTF_8)
                            }
                            entry.name == "db.enc" -> {
                                dbEncFile.outputStream().use { out -> zipIn.copyTo(out) }
                                dbEncExtracted = true
                            }
                            entry.name == "system.enc" -> {
                                sysEncFile.outputStream().use { out -> zipIn.copyTo(out) }
                                sysEncExtracted = true
                            }
                            entry.name.startsWith("media/") -> {
                                val relativePath = entry.name.removePrefix("media/")
                                if (relativePath.isNotBlank() && !entry.isDirectory) {
                                    val targetFile = File(stagingMediaDir, relativePath)
                                    targetFile.parentFile?.mkdirs()
                                    targetFile.outputStream().use { out -> zipIn.copyTo(out) }
                                    val fileLen = targetFile.length()
                                    if (targetFile.name.startsWith("thumb_")) {
                                        extractedThumbCount++
                                    } else {
                                        extractedMediaCount++
                                        extractedMediaBytes += fileLen
                                    }
                                }
                            }
                        }
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                    }
                }
            } ?: run {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Cannot open source backup URI" else "Cannot open source backup URI"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (manifestJsonStr == null) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Missing manifest.json in backup file" else "RESTORE_REJECTED: Invalid backup file, missing manifest.json"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            val manifest = json.decodeFromString<BackupV2Manifest>(manifestJsonStr!!)

            if (manifest.format != 2) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Unsupported format version ${manifest.format}" else "RESTORE_REJECTED: Unsupported backup format version"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            val liveCoreVersion = db.openHelper.readableDatabase.version
            if (manifest.schemaVersion > liveCoreVersion) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Schema version ${manifest.schemaVersion} is newer than current app version $liveCoreVersion" else "RESTORE_REJECTED: Backup schema version is newer than current app version"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (manifest.clinicId.isNotBlank() && activeClinicId != "DEFAULT" && manifest.clinicId != activeClinicId) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Backup clinicId '${manifest.clinicId}' does not match active clinicId '$activeClinicId'" else "RESTORE_REJECTED: Backup belongs to a different clinic"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (!dbEncExtracted || !dbEncFile.exists()) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Missing db.enc in backup file" else "RESTORE_REJECTED: Invalid backup file, missing db.enc"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 2. Validate password and verify integrity & row counts
            currentStep = "Checking Password & Verifying Databases"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            val passwordStr = String(password)

            val coreVerifyResult = verifyExtractedDbWithPassword(dbEncFile, passwordStr, manifest.tableCounts)
            if (!coreVerifyResult.isOk) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${coreVerifyResult.errorMessage}" else (coreVerifyResult.errorMessage ?: "Verification failed")
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (sysEncExtracted && sysEncFile.exists()) {
                val expectedSysCounts = if (manifest.systemTableCounts.isNotEmpty()) manifest.systemTableCounts else emptyMap()
                val sysVerifyResult = verifyExtractedDbWithPassword(sysEncFile, passwordStr, expectedSysCounts)
                if (!sysVerifyResult.isOk) {
                    val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${sysVerifyResult.errorMessage}" else (sysVerifyResult.errorMessage ?: "Verification failed")
                    if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                    return@withContext AppResult.Error(AppError.DatabaseError(err, null))
                }
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 3. Re-key encryption from export password to device master key (ByteArray via SupportFactory)
            currentStep = "Re-keying Database Encryption"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            val masterKeyBytes = DatabaseKeyManager.getOrCreateKey(context)

            val rekeyedCoreFile = File(tempDir, "core_rekeyed.db")
            if (rekeyedCoreFile.exists()) rekeyedCoreFile.delete()

            rekeyDatabase(dbEncFile, passwordStr, rekeyedCoreFile, masterKeyBytes, manifest.schemaVersion)

            val rekeyedSysFile = File(tempDir, "system_rekeyed.db")
            if (rekeyedSysFile.exists()) rekeyedSysFile.delete()

            val systemVersion = systemDb.openHelper.readableDatabase.version
            if (sysEncExtracted && sysEncFile.exists()) {
                rekeyDatabase(sysEncFile, passwordStr, rekeyedSysFile, masterKeyBytes, systemVersion)
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 4. Verify re-keyed databases with SupportFactory master key before replacing live DBs
            currentStep = "Verifying Re-keyed Databases"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            val coreRekeyVerify = verifyRekeyedDb(rekeyedCoreFile, masterKeyBytes, manifest.schemaVersion, manifest.tableCounts)
            if (!coreRekeyVerify.isOk) {
                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${coreRekeyVerify.errorMessage}" else "RESTORE_REJECTED: Re-keyed database integrity check failed"
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                return@withContext AppResult.Error(AppError.DatabaseError(err, null))
            }

            if (sysEncExtracted && rekeyedSysFile.exists()) {
                val expectedSysCounts = if (manifest.systemTableCounts.isNotEmpty()) manifest.systemTableCounts else emptyMap()
                val sysRekeyVerify = verifyRekeyedDb(rekeyedSysFile, masterKeyBytes, systemVersion, expectedSysCounts)
                if (!sysRekeyVerify.isOk) {
                    val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${sysRekeyVerify.errorMessage}" else "RESTORE_REJECTED: Re-keyed system database integrity check failed"
                    if (BuildConfig.DEBUG) Log.e("BACKUP_V2", err)
                    return@withContext AppResult.Error(AppError.DatabaseError(err, null))
                }
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 5. Quiesce writes and prepare rollback snapshot
            currentStep = "Preparing Rollback Snapshot & Staging"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            syncManager.enterRestoreQuiescence()
            syncManager.awaitSyncQuiescence()

            val rollbackTimestamp = System.currentTimeMillis()
            val rollbackDir = File(context.filesDir, "restore_rollback_$rollbackTimestamp").apply { mkdirs() }
            val rollbackDbDir = File(rollbackDir, "databases").apply { mkdirs() }
            val rollbackMediaDir = File(rollbackDir, "media").apply { mkdirs() }

            val liveCorePath = context.getDatabasePath("ao_clinic_core.db")
            val liveSystemPath = context.getDatabasePath("ao_clinic_system.db")

            copyDbFilesToRollback(liveCorePath, rollbackDbDir)
            copyDbFilesToRollback(liveSystemPath, rollbackDbDir)

            // Backup live media files that would be overwritten
            if (stagingMediaDir.exists() && stagingMediaDir.isDirectory) {
                stagingMediaDir.walkTopDown().filter { it.isFile }.forEach { stagedFile ->
                    val relPath = stagedFile.relativeTo(stagingMediaDir).path.replace('\\', '/')
                    val liveFile = File(mediaRoot, relPath)
                    if (liveFile.exists() && liveFile.isFile) {
                        val rollbackFile = File(rollbackMediaDir, relPath)
                        rollbackFile.parentFile?.mkdirs()
                        liveFile.copyTo(rollbackFile, overwrite = true)
                    }
                }
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 6. Destructive Replacement
            currentStep = "Replacing Live Databases & Media"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            try {
                db.close()
                systemDb.close()

                File("${liveCorePath.absolutePath}-wal").delete()
                File("${liveCorePath.absolutePath}-shm").delete()
                File("${liveSystemPath.absolutePath}-wal").delete()
                File("${liveSystemPath.absolutePath}-shm").delete()

                rekeyedCoreFile.copyTo(liveCorePath, overwrite = true)
                if (rekeyedSysFile.exists()) {
                    rekeyedSysFile.copyTo(liveSystemPath, overwrite = true)
                }

                if (stagingMediaDir.exists() && stagingMediaDir.isDirectory) {
                    commitStagedMediaFiles(stagingMediaDir, mediaRoot)
                }

                if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            } catch (replaceEx: Exception) {
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", "Replacement failed, executing rollback!", replaceEx)
                restoreDbFilesFromRollback(rollbackDbDir, liveCorePath, liveSystemPath)
                
                // Rollback media files
                if (rollbackMediaDir.exists() && rollbackMediaDir.isDirectory) {
                    rollbackMediaDir.walkTopDown().filter { it.isFile }.forEach { rollbackFile ->
                        val relPath = rollbackFile.relativeTo(rollbackMediaDir).path.replace('\\', '/')
                        val destFile = File(mediaRoot, relPath)
                        destFile.parentFile?.mkdirs()
                        rollbackFile.copyTo(destFile, overwrite = true)
                    }
                }

                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Replacement failed, rolled back: ${replaceEx.message}" else "Restore failed during replacement and was rolled back."
                return@withContext AppResult.Error(AppError.DatabaseError(err, replaceEx))
            }

            // 7. Post-success cleanup: Clear pending pushes in restored database using SupportFactory
            currentStep = "Clearing Restored Outbox"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            var outboxHelper: androidx.sqlite.db.SupportSQLiteOpenHelper? = null
            try {
                val (h, restoredDb) = openSupportDatabase(context, liveCorePath, masterKeyBytes, manifest.schemaVersion, readOnly = false)
                outboxHelper = h

                restoredDb.execSQL("DELETE FROM pending_pushes;")
                try {
                    restoredDb.execSQL("DELETE FROM sync_intents_v2;")
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Table sync_intents_v2 not present: ${e.message}")
                }
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", "Failed clearing outbox in restored database, executing rollback!", e)
                restoreDbFilesFromRollback(rollbackDbDir, liveCorePath, liveSystemPath)

                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Outbox cleanup failed, rolled back: ${e.message}" else "Restore failed outbox cleanup and was rolled back."
                return@withContext AppResult.Error(AppError.DatabaseError(err, e))
            } finally {
                try { outboxHelper?.close() } catch (ex: Exception) {}
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            // 8. Final Verification Step: Open restored live database in place and verify integrity and patients row count
            currentStep = "Final Database Verification"
            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Starting step: $currentStep")

            var finalHelper: androidx.sqlite.db.SupportSQLiteOpenHelper? = null
            try {
                val (h, finalDb) = openSupportDatabase(context, liveCorePath, masterKeyBytes, manifest.schemaVersion, readOnly = true)
                finalHelper = h

                var finalIntegrityOk = false
                finalDb.query("PRAGMA integrity_check;").use { cursorIntegrity ->
                    if (cursorIntegrity.moveToFirst()) {
                        finalIntegrityOk = "ok".equals(cursorIntegrity.getString(0), ignoreCase = true)
                    }
                }

                if (!finalIntegrityOk) {
                    throw IllegalStateException("Final database integrity check failed")
                }

                if (manifest.tableCounts.containsKey("patients")) {
                    val expectedPatients = manifest.tableCounts["patients"] ?: 0L
                    var actualPatients = 0L
                    finalDb.query("SELECT COUNT(*) FROM patients;").use { cursor ->
                        if (cursor.moveToFirst()) {
                            actualPatients = cursor.getLong(0)
                        }
                    }

                    if (actualPatients != expectedPatients) {
                        throw IllegalStateException("Final patients row count mismatch: expected $expectedPatients, got $actualPatients")
                    }
                }
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e("BACKUP_V2", "Final database verification failed, executing rollback!", e)
                restoreDbFilesFromRollback(rollbackDbDir, liveCorePath, liveSystemPath)

                val err = if (BuildConfig.DEBUG) "[$currentStep Failed]: Final database verification failed: ${e.message}" else "Restore failed final verification and was rolled back."
                return@withContext AppResult.Error(AppError.DatabaseError(err, e))
            } finally {
                try { finalHelper?.close() } catch (ex: Exception) {}
            }

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Completed step: $currentStep")

            val totalTablesInBackup = manifest.tableCounts.size + manifest.systemTableCounts.size
            val totalRowsInBackup = manifest.tableCounts.values.sum() + manifest.systemTableCounts.values.sum()
            val durationMs = System.currentTimeMillis() - startTime

            val report = BackupV2RestoreReport(
                tableCount = totalTablesInBackup,
                totalRowCount = totalRowsInBackup,
                mediaFileCount = extractedMediaCount,
                thumbFileCount = extractedThumbCount,
                mediaTotalBytes = extractedMediaBytes,
                durationMs = durationMs
            )

            if (BuildConfig.DEBUG) Log.d("BACKUP_V2", "Restore completed successfully in ${durationMs}ms!")

            AppResult.Success(report)

        } catch (e: Exception) {
            val failureMsg = if (BuildConfig.DEBUG) "[$currentStep Failed]: ${e.message}" else (e.message ?: "Restore failed")
            if (BuildConfig.DEBUG) Log.e("BACKUP_V2", failureMsg, e) else Log.e("BackupV2Manager", "Restore failed", e)
            AppResult.Error(AppError.UnknownError(failureMsg, e))
        } finally {
            try {
                if (tempDir.exists()) tempDir.deleteRecursively()
                if (stagingMediaDir.exists()) stagingMediaDir.deleteRecursively()
                cleanupOldRollbacks()
            } catch (cleanupEx: Exception) {
                if (BuildConfig.DEBUG) Log.w("BACKUP_V2", "Cleanup error post-restore", cleanupEx)
            }
            syncManager.exitRestoreQuiescence()
        }
    }

    private data class VerifyResult(
        val isOk: Boolean,
        val errorMessage: String? = null,
        val tableCount: Int = 0,
        val totalRowCount: Long = 0L,
        val tableCounts: Map<String, Long> = emptyMap()
    )

    private fun verifyExportedDb(
        exportedFile: File,
        passwordStr: String,
        liveDb: androidx.sqlite.db.SupportSQLiteDatabase
    ): VerifyResult {
        if (!exportedFile.exists() || exportedFile.length() == 0L) {
            return VerifyResult(false, "Exported file does not exist or is empty: ${exportedFile.name}")
        }

        var verifyDb: net.sqlcipher.database.SQLiteDatabase? = null
        try {
            verifyDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                exportedFile.absolutePath,
                passwordStr,
                null,
                net.sqlcipher.database.SQLiteDatabase.OPEN_READONLY
            )

            val cursorIntegrity = verifyDb.rawQuery("PRAGMA integrity_check;", null)
            var integrityOk = false
            if (cursorIntegrity.moveToFirst()) {
                val resultStr = cursorIntegrity.getString(0)
                if ("ok".equals(resultStr, ignoreCase = true)) {
                    integrityOk = true
                } else {
                    cursorIntegrity.close()
                    return VerifyResult(false, "Integrity check returned '$resultStr'")
                }
            }
            cursorIntegrity.close()

            if (!integrityOk) {
                return VerifyResult(false, "Integrity check failed to return result")
            }

            val liveTablesCursor = liveDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata';")
            val tableNames = mutableListOf<String>()
            while (liveTablesCursor.moveToNext()) {
                tableNames.add(liveTablesCursor.getString(0))
            }
            liveTablesCursor.close()

            var totalRows = 0L
            val countsMap = mutableMapOf<String, Long>()

            for (tableName in tableNames) {
                val liveCountCursor = liveDb.query("SELECT COUNT(*) FROM \"$tableName\";")
                var liveCount = 0L
                if (liveCountCursor.moveToFirst()) {
                    liveCount = liveCountCursor.getLong(0)
                }
                liveCountCursor.close()

                val exportedCountCursor = verifyDb.rawQuery("SELECT COUNT(*) FROM \"$tableName\";", null)
                var exportedCount = 0L
                if (exportedCountCursor.moveToFirst()) {
                    exportedCount = exportedCountCursor.getLong(0)
                }
                exportedCountCursor.close()

                if (liveCount != exportedCount) {
                    return VerifyResult(false, "Row count mismatch for table '$tableName': live=$liveCount, exported=$exportedCount")
                }

                countsMap[tableName] = liveCount
                totalRows += liveCount
            }

            return VerifyResult(
                isOk = true,
                tableCount = tableNames.size,
                totalRowCount = totalRows,
                tableCounts = countsMap
            )
        } catch (e: Exception) {
            return VerifyResult(false, "Verification error on ${exportedFile.name}: ${e.message}")
        } finally {
            try {
                verifyDb?.close()
            } catch (e: Exception) {
                // Ignore close error
            }
        }
    }

    private fun verifyExtractedDbWithPassword(
        dbFile: File,
        passwordStr: String,
        manifestCounts: Map<String, Long>
    ): VerifyResult {
        if (!dbFile.exists() || dbFile.length() == 0L) {
            return VerifyResult(false, "Extracted database file is missing or empty")
        }

        var verifyDb: net.sqlcipher.database.SQLiteDatabase? = null
        try {
            verifyDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                passwordStr,
                null,
                net.sqlcipher.database.SQLiteDatabase.OPEN_READONLY
            )

            val cursorIntegrity = verifyDb.rawQuery("PRAGMA integrity_check;", null)
            var ok = false
            if (cursorIntegrity.moveToFirst()) {
                ok = "ok".equals(cursorIntegrity.getString(0), ignoreCase = true)
            }
            cursorIntegrity.close()

            if (!ok) {
                return VerifyResult(false, "كلمة السر غير صحيحة أو الملف تالف / Incorrect password or corrupted database")
            }

            if (manifestCounts.isNotEmpty()) {
                val cursor = verifyDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata';", null)
                val tableNames = mutableListOf<String>()
                while (cursor.moveToNext()) {
                    tableNames.add(cursor.getString(0))
                }
                cursor.close()

                for (tableName in tableNames) {
                    if (manifestCounts.containsKey(tableName)) {
                        val expectedCount = manifestCounts[tableName] ?: 0L
                        val countCursor = verifyDb.rawQuery("SELECT COUNT(*) FROM \"$tableName\";", null)
                        var actualCount = 0L
                        if (countCursor.moveToFirst()) {
                            actualCount = countCursor.getLong(0)
                        }
                        countCursor.close()

                        if (actualCount != expectedCount) {
                            return VerifyResult(false, "Row count mismatch for table '$tableName': expected=$expectedCount, actual=$actualCount")
                        }
                    }
                }
            }

            return VerifyResult(true)
        } catch (e: Exception) {
            return VerifyResult(false, "كلمة السر غير صحيحة أو تعذر فتح قاعدة البيانات / Incorrect password or unable to open database")
        } finally {
            try { verifyDb?.close() } catch (e: Exception) {}
        }
    }

    private fun rekeyDatabase(
        sourceDbFile: File,
        exportPasswordStr: String,
        targetDbFile: File,
        keyBytes: ByteArray,
        schemaVersion: Int
    ) {
        if (targetDbFile.exists()) targetDbFile.delete()

        val (helper, targetDb) = openSupportDatabase(context, targetDbFile, keyBytes, schemaVersion, readOnly = false)

        try {
            targetDb.execSQL("PRAGMA foreign_keys = OFF;")

            val escapedExportPwd = exportPasswordStr.replace("'", "''")
            targetDb.execSQL("ATTACH DATABASE '${sourceDbFile.absolutePath}' AS bk KEY '$escapedExportPwd';")

            val tables = mutableListOf<Pair<String, String>>()
            targetDb.query("SELECT type, name, sql FROM bk.sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata';").use { tableCursor ->
                while (tableCursor.moveToNext()) {
                    val name = tableCursor.getString(1)
                    val sql = tableCursor.getString(2)
                    if (!sql.isNullOrBlank()) {
                        tables.add(name to sql)
                    }
                }
            }

            for ((tableName, tableSql) in tables) {
                targetDb.execSQL(tableSql)
                targetDb.execSQL("INSERT INTO main.\"$tableName\" SELECT * FROM bk.\"$tableName\";")
            }

            var hasRoomMaster = false
            targetDb.query("SELECT sql FROM bk.sqlite_master WHERE type='table' AND name='room_master_table';").use { roomMasterCursor ->
                hasRoomMaster = roomMasterCursor.moveToFirst()
            }

            if (hasRoomMaster) {
                targetDb.execSQL("CREATE TABLE IF NOT EXISTS main.room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);")
                targetDb.execSQL("INSERT OR REPLACE INTO main.room_master_table SELECT * FROM bk.room_master_table;")
            }

            val schemaSqls = mutableListOf<String>()
            targetDb.query("SELECT type, name, sql FROM bk.sqlite_master WHERE type IN ('index', 'trigger', 'view') AND sql IS NOT NULL AND name NOT LIKE 'sqlite_%';").use { schemaObjectsCursor ->
                while (schemaObjectsCursor.moveToNext()) {
                    val sql = schemaObjectsCursor.getString(2)
                    if (!sql.isNullOrBlank()) {
                        schemaSqls.add(sql)
                    }
                }
            }

            for (sql in schemaSqls) {
                targetDb.execSQL(sql)
            }

            targetDb.execSQL("PRAGMA main.user_version = $schemaVersion;")
            targetDb.execSQL("DETACH DATABASE bk;")
        } finally {
            try {
                helper.close()
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w("BACKUP_V2", "Error closing rekey helper", e)
            }
        }
    }

    private fun verifyRekeyedDb(
        dbFile: File,
        keyBytes: ByteArray,
        schemaVersion: Int,
        expectedCounts: Map<String, Long> = emptyMap()
    ): VerifyResult {
        if (!dbFile.exists() || dbFile.length() == 0L) {
            return VerifyResult(false, "Rekeyed database file is missing or empty")
        }

        var helper: androidx.sqlite.db.SupportSQLiteOpenHelper? = null
        try {
            val (h, verifyDb) = openSupportDatabase(context, dbFile, keyBytes, schemaVersion, readOnly = true)
            helper = h

            var integrityOk = false
            verifyDb.query("PRAGMA integrity_check;").use { cursorIntegrity ->
                if (cursorIntegrity.moveToFirst()) {
                    val res = cursorIntegrity.getString(0)
                    integrityOk = "ok".equals(res, ignoreCase = true)
                }
            }

            if (!integrityOk) {
                return VerifyResult(false, "Integrity check failed on rekeyed database: ${dbFile.name}")
            }

            var actualVersion = 0
            verifyDb.query("PRAGMA user_version;").use { versionCursor ->
                if (versionCursor.moveToFirst()) {
                    actualVersion = versionCursor.getInt(0)
                }
            }

            if (actualVersion != schemaVersion) {
                return VerifyResult(false, "User version mismatch on ${dbFile.name}: expected $schemaVersion, got $actualVersion")
            }

            if (expectedCounts.isNotEmpty()) {
                val tableNames = mutableListOf<String>()
                verifyDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata';").use { cursor ->
                    while (cursor.moveToNext()) {
                        tableNames.add(cursor.getString(0))
                    }
                }

                for (tableName in tableNames) {
                    if (expectedCounts.containsKey(tableName)) {
                        val expected = expectedCounts[tableName] ?: 0L
                        var actual = 0L
                        verifyDb.query("SELECT COUNT(*) FROM \"$tableName\";").use { countCursor ->
                            if (countCursor.moveToFirst()) {
                                actual = countCursor.getLong(0)
                            }
                        }

                        if (actual != expected) {
                            return VerifyResult(false, "Row count mismatch in rekeyed database for table '$tableName': expected=$expected, actual=$actual")
                        }
                    }
                }
            }

            return VerifyResult(true)
        } catch (e: Exception) {
            return VerifyResult(false, "Failed to verify rekeyed database with device master key: ${e.message}")
        } finally {
            try { helper?.close() } catch (e: Exception) {}
        }
    }

    private fun copyDbFilesToRollback(dbFile: File, targetDir: File) {
        if (dbFile.exists()) {
            dbFile.copyTo(File(targetDir, dbFile.name), overwrite = true)
            val wal = File("${dbFile.absolutePath}-wal")
            if (wal.exists()) wal.copyTo(File(targetDir, wal.name), overwrite = true)
            val shm = File("${dbFile.absolutePath}-shm")
            if (shm.exists()) shm.copyTo(File(targetDir, shm.name), overwrite = true)
        }
    }

    private fun restoreDbFilesFromRollback(rollbackDbDir: File, liveCorePath: File, liveSystemPath: File) {
        val coreBackup = File(rollbackDbDir, liveCorePath.name)
        if (coreBackup.exists()) coreBackup.copyTo(liveCorePath, overwrite = true)

        val sysBackup = File(rollbackDbDir, liveSystemPath.name)
        if (sysBackup.exists()) sysBackup.copyTo(liveSystemPath, overwrite = true)
    }

    private fun commitStagedMediaFiles(stagingMediaDir: File, mediaRoot: File) {
        stagingMediaDir.walkTopDown().filter { it.isFile }.forEach { stagedFile ->
            val relPath = stagedFile.relativeTo(stagingMediaDir).path.replace('\\', '/')
            val destFile = File(mediaRoot, relPath)
            destFile.parentFile?.mkdirs()
            stagedFile.copyTo(destFile, overwrite = true)
        }
    }

    private fun cleanupOldRollbacks() {
        val filesDir = context.filesDir ?: return
        val sevenDaysMs = 7L * 24 * 60 * 60 * 1000
        val now = System.currentTimeMillis()
        filesDir.listFiles { f -> f.isDirectory && f.name.startsWith("restore_rollback_") }?.forEach { dir ->
            if (now - dir.lastModified() > sevenDaysMs) {
                dir.deleteRecursively()
            }
        }
    }
}
