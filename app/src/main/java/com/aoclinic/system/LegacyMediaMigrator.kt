package com.aoclinic.system

import android.content.Context
import android.os.Environment
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class MigrationFailure(
    val path: String,
    val reason: String
)

@Serializable
data class LegacyMigrationReport(
    val totalFiles: Int = 0,
    val totalBytes: Long = 0L,
    val copied: Int = 0,
    val skipped: Int = 0,
    val failed: List<MigrationFailure> = emptyList(),
    val durationMs: Long = 0L,
    val lastRunAt: Long = 0L,
    val allVerified: Boolean = false,
    val sourceReadable: Boolean = true
)

@Singleton
class LegacyMediaMigrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaManager: MediaStoreManager
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val prefs by lazy {
        context.getSharedPreferences("ao_clinic_legacy_migration_prefs", Context.MODE_PRIVATE)
    }

    private val PREF_KEY_REPORT = "last_migration_report"
    private val PREF_KEY_MIGRATED = "migrated_legacy_media"

    fun isMigrated(): Boolean {
        return prefs.getBoolean(PREF_KEY_MIGRATED, false)
    }

    fun getLastReport(): LegacyMigrationReport? {
        val jsonStr = prefs.getString(PREF_KEY_REPORT, null) ?: return null
        return try {
            json.decodeFromString<LegacyMigrationReport>(jsonStr)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun migrate(): LegacyMigrationReport = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val sourceRoot = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), BuildConfig.LEGACY_MEDIA_DIR)
        val targetRoot = mediaManager.clinicMediaRoot()

        // Guard 1: Source directory does not exist at all -> totalFiles=0, allVerified=true, sourceReadable=true, set migrated=true
        if (!sourceRoot.exists()) {
            val report = LegacyMigrationReport(
                totalFiles = 0,
                totalBytes = 0L,
                copied = 0,
                skipped = 0,
                failed = emptyList(),
                durationMs = System.currentTimeMillis() - startTime,
                lastRunAt = System.currentTimeMillis(),
                allVerified = true,
                sourceReadable = true
            )
            val reportJson = json.encodeToString(report)
            prefs.edit()
                .putString(PREF_KEY_REPORT, reportJson)
                .putBoolean(PREF_KEY_MIGRATED, true)
                .apply()
            return@withContext report
        }

        // Guard 2: Source exists but !canRead() or listFiles() == null -> unreadable
        val sourceFilesList = sourceRoot.listFiles()
        if (!sourceRoot.canRead() || sourceFilesList == null) {
            val failure = MigrationFailure(sourceRoot.absolutePath, "SOURCE_UNREADABLE (storage permission?)")
            val report = LegacyMigrationReport(
                totalFiles = 0,
                totalBytes = 0L,
                copied = 0,
                skipped = 0,
                failed = listOf(failure),
                durationMs = System.currentTimeMillis() - startTime,
                lastRunAt = System.currentTimeMillis(),
                allVerified = false,
                sourceReadable = false
            )
            val reportJson = json.encodeToString(report)
            prefs.edit()
                .putString(PREF_KEY_REPORT, reportJson)
                .putBoolean(PREF_KEY_MIGRATED, false)
                .apply()
            return@withContext report
        }

        var totalFiles = 0
        var totalBytes = 0L
        var copied = 0
        var skipped = 0
        val failed = mutableListOf<MigrationFailure>()

        val sourceFiles = sourceRoot.walkTopDown().filter { it.isFile && !it.name.contains(".tmp_") }.toList()

        for (sourceFile in sourceFiles) {
            totalFiles++
            totalBytes += sourceFile.length()

            val relPath = sourceFile.relativeTo(sourceRoot).path.replace('\\', '/')
            val targetFile = File(targetRoot, relPath)

            try {
                if (targetFile.exists() && targetFile.length() == sourceFile.length()) {
                    skipped++
                } else {
                    targetFile.parentFile?.mkdirs()
                    val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp_${UUID.randomUUID()}")
                    try {
                        sourceFile.copyTo(tempFile, overwrite = true)
                        if (tempFile.exists() && tempFile.length() == sourceFile.length()) {
                            if (targetFile.exists()) targetFile.delete()
                            if (tempFile.renameTo(targetFile)) {
                                copied++
                            } else {
                                tempFile.copyTo(targetFile, overwrite = true)
                                tempFile.delete()
                                copied++
                            }
                        } else {
                            tempFile.delete()
                            failed.add(MigrationFailure(relPath, "Size mismatch after copy"))
                        }
                    } catch (e: Exception) {
                        tempFile.delete()
                        failed.add(MigrationFailure(relPath, e.message ?: "Unknown copy error"))
                    }
                }
            } catch (e: Exception) {
                failed.add(MigrationFailure(relPath, e.message ?: "Unknown error"))
            }
        }

        // Second verification pass: Every file in source must exist in target with matching size
        for (sourceFile in sourceFiles) {
            val relPath = sourceFile.relativeTo(sourceRoot).path.replace('\\', '/')
            val targetFile = File(targetRoot, relPath)
            if (!targetFile.exists() || targetFile.length() != sourceFile.length()) {
                if (failed.none { it.path == relPath }) {
                    failed.add(MigrationFailure(relPath, "Verification pass failed: file missing or size mismatch"))
                }
            }
        }

        val duration = System.currentTimeMillis() - startTime
        val allVerified = failed.isEmpty()

        val report = LegacyMigrationReport(
            totalFiles = totalFiles,
            totalBytes = totalBytes,
            copied = copied,
            skipped = skipped,
            failed = failed.take(10),
            durationMs = duration,
            lastRunAt = System.currentTimeMillis(),
            allVerified = allVerified,
            sourceReadable = true
        )

        val reportJson = json.encodeToString(report)
        prefs.edit()
            .putString(PREF_KEY_REPORT, reportJson)
            .putBoolean(PREF_KEY_MIGRATED, allVerified)
            .apply()

        report
    }

    suspend fun deleteLegacyCopies(): AppResult<Int> = withContext(Dispatchers.IO) {
        try {
            val report = getLastReport() ?: return@withContext AppResult.Error(AppError.ValidationError("No prior migration report found"))
            if (!report.allVerified) {
                return@withContext AppResult.Error(AppError.ValidationError("Migration not fully verified (allVerified is false)"))
            }

            val sourceRoot = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), BuildConfig.LEGACY_MEDIA_DIR)
            val targetRoot = mediaManager.clinicMediaRoot()

            if (!sourceRoot.exists() || !sourceRoot.isDirectory) {
                return@withContext AppResult.Success(0)
            }

            var deletedCount = 0

            sourceRoot.walkTopDown().filter { it.isFile && !it.name.contains(".tmp_") }.forEach { sourceFile ->
                val relPath = sourceFile.relativeTo(sourceRoot).path.replace('\\', '/')
                val targetFile = File(targetRoot, relPath)

                if (targetFile.exists() && targetFile.length() == sourceFile.length()) {
                    if (sourceFile.delete()) {
                        deletedCount++
                    }
                }
            }

            sourceRoot.walkBottomUp().filter { it.isDirectory && it != sourceRoot }.forEach { dir ->
                if (dir.listFiles().isNullOrEmpty()) {
                    dir.delete()
                }
            }

            AppResult.Success(deletedCount)
        } catch (e: Exception) {
            Log.e("LegacyMediaMigrator", "Failed to delete legacy copies", e)
            AppResult.Error(AppError.UnknownError(e.message ?: "Failed to delete legacy copies", e))
        }
    }
}
