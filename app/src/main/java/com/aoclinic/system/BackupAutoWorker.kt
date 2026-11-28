package com.aoclinic.system

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.aoclinic.domain.AppResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class BackupFileRef(
    val uri: Uri? = null,
    val name: String = "",
    val lastModified: Long = 0L,
    val size: Long = 0L
)

fun generateBackupFileName(clinicId: String): String {
    val clinicPrefix = if (clinicId.length >= 8) clinicId.take(8) else clinicId
    val timestampStr = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ENGLISH).format(Date())
    return "AOClinic_${clinicPrefix}_$timestampStr.zip"
}

fun computeRetention(files: List<BackupFileRef>, now: Long): List<BackupFileRef> {
    // Exact match anchored regex supporting HHmm (4 digits) or HHmmss (6 digits) and optional (1) index suffix
    val dateRegex = Regex("""^AOClinic_[A-Za-z0-9]{1,8}_(\d{4}-\d{2}-\d{2})_(\d{4}|\d{6})(?: \(\d+\))?\.zip$""")
    val dateFormatHm = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.ENGLISH)
    val dateFormatHms = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ENGLISH)

    val validFilesWithDate = mutableListOf<Pair<BackupFileRef, Long>>()
    val invalidFiles = mutableListOf<BackupFileRef>()

    for (f in files) {
        // Must start with "AOClinic_" and end with ".zip"
        if (!f.name.startsWith("AOClinic_") || !f.name.endsWith(".zip")) {
            invalidFiles.add(f)
            continue
        }

        val match = dateRegex.matchEntire(f.name)
        if (match != null) {
            val datePart = match.groupValues[1]
            val timePart = match.groupValues[2]
            val dateStr = "${datePart}_$timePart"

            val timestamp = try {
                if (timePart.length == 6) {
                    dateFormatHms.parse(dateStr)?.time
                } else {
                    dateFormatHm.parse(dateStr)?.time
                }
            } catch (e: Exception) {
                null
            }

            if (timestamp != null) {
                validFilesWithDate.add(f to timestamp)
            } else {
                invalidFiles.add(f)
            }
        } else {
            invalidFiles.add(f)
        }
    }

    if (validFilesWithDate.size <= 3) {
        return emptyList()
    }

    val sortedValid = validFilesWithDate.sortedByDescending { it.second }

    val newest3 = sortedValid.take(3).map { it.first }.toSet()

    val fourteenDaysMs = 14L * 24 * 60 * 60 * 1000L
    val fourteenDaysAgo = now - fourteenDaysMs

    val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
    val monthFormat = SimpleDateFormat("yyyy-MM", Locale.ENGLISH)

    val kept = newest3.toMutableSet()
    val toDelete = mutableListOf<BackupFileRef>()

    val within14Days = sortedValid.filter { it.second >= fourteenDaysAgo }
    val daysGrouped = within14Days.groupBy { dayFormat.format(Date(it.second)) }

    for ((_, dayFiles) in daysGrouped) {
        val newestInDay = dayFiles.maxByOrNull { it.second }!!.first
        kept.add(newestInDay)
        dayFiles.forEach { (f, _) ->
            if (f != newestInDay && !newest3.contains(f)) {
                toDelete.add(f)
            }
        }
    }

    val olderThan14Days = sortedValid.filter { it.second < fourteenDaysAgo }
    val monthsGrouped = olderThan14Days.groupBy { monthFormat.format(Date(it.second)) }

    val recentMonths = monthsGrouped.keys.sortedDescending().take(3).toSet()

    for ((monthStr, monthFiles) in monthsGrouped) {
        if (recentMonths.contains(monthStr)) {
            val newestInMonth = monthFiles.maxByOrNull { it.second }!!.first
            kept.add(newestInMonth)
            monthFiles.forEach { (f, _) ->
                if (f != newestInMonth && !newest3.contains(f)) {
                    toDelete.add(f)
                }
            }
        } else {
            monthFiles.forEach { (f, _) ->
                if (!newest3.contains(f)) {
                    toDelete.add(f)
                }
            }
        }
    }

    return toDelete.filter { !invalidFiles.contains(it) && !newest3.contains(it) }.distinct()
}

@HiltWorker
class BackupAutoWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val backupSecretStore: BackupSecretStore,
    private val backupV2Manager: BackupV2Manager,
    private val sessionManager: SessionManager,
    private val syncManager: SyncManager,
    private val security: SecurityManager,
    private val authManager: AuthManager
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val now = System.currentTimeMillis()

        if (!backupSecretStore.isAutoBackupV2Enabled()) {
            return Result.success()
        }

        val treeUriStr = backupSecretStore.getTreeUri()
        val passwords = backupSecretStore.getPasswordsNewestFirst()

        if (treeUriStr.isNullOrBlank() || passwords.isEmpty()) {
            val err = "Auto-backup skipped: missing password or backup folder"
            security.updateAutoBackupFailure(now, err)
            Log.w("BackupAutoWorker", err)
            return Result.success()
        }

        val treeUri = Uri.parse(treeUriStr)
        val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
        if (treeDoc == null || !treeDoc.exists() || !treeDoc.canWrite()) {
            val err = "Auto-backup failed: backup folder unreadable or unwritable"
            security.updateAutoBackupFailure(now, err)
            Log.w("BackupAutoWorker", err)
            return Result.success()
        }

        var sessionReady = false
        var waitCount = 0
        while (waitCount < 60) {
            val session = sessionManager.session.value
            if (session.sessionState == SessionState.SESSION_READY) {
                sessionReady = true
                break
            }
            delay(1000L)
            waitCount++
        }

        if (!sessionReady) {
            if (runAttemptCount >= 3) {
                val err = "Session not ready after 60s timeout"
                security.updateAutoBackupFailure(now, err)
                return Result.failure()
            }
            return Result.retry()
        }

        if (syncManager.isQuiesced()) {
            if (runAttemptCount >= 3) {
                val err = "Sync quiesced (restore in progress)"
                security.updateAutoBackupFailure(now, err)
                return Result.failure()
            }
            return Result.retry()
        }

        val clinicId = sessionManager.session.value.activeClinicId.ifBlank {
            authManager.userProfile.value?.clinicId ?: "DEFAULT"
        }
        val fileName = generateBackupFileName(clinicId)

        val newFileDoc = treeDoc.createFile("application/zip", fileName)
        if (newFileDoc == null) {
            val err = "Could not create backup file in folder"
            security.updateAutoBackupFailure(now, err)
            return Result.success()
        }

        val password = passwords.first()

        val exportResult = backupV2Manager.export(password, newFileDoc.uri)
        return when (exportResult) {
            is AppResult.Success -> {
                val report = exportResult.data
                security.updateLastBackupInfo(now, report.fileSize)
                security.updateAutoBackupSuccess(now)

                try {
                    runRetentionPolicy(context, treeDoc, now)
                } catch (e: Exception) {
                    Log.w("BackupAutoWorker", "Non-fatal error running retention policy", e)
                }

                Result.success()
            }
            is AppResult.Error -> {
                try {
                    newFileDoc.delete()
                } catch (e: Exception) {
                    // ignore
                }

                val err = exportResult.error.message ?: "Backup export failed"
                security.updateAutoBackupFailure(now, err)

                if (runAttemptCount >= 3) {
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }
    }

    private fun runRetentionPolicy(context: Context, treeDoc: DocumentFile, now: Long) {
        val zipFiles = treeDoc.listFiles().filter { it.isFile && it.name?.startsWith("AOClinic_") == true && it.name?.endsWith(".zip") == true }
        val refs = zipFiles.map { doc ->
            BackupFileRef(
                uri = doc.uri,
                name = doc.name ?: "",
                lastModified = doc.lastModified(),
                size = doc.length()
            )
        }

        val toDelete = computeRetention(refs, now)

        toDelete.forEach { ref ->
            ref.uri?.let { uri ->
                try {
                    DocumentFile.fromSingleUri(context, uri)?.delete()
                } catch (e: Exception) {
                    Log.w("BackupAutoWorker", "Failed to delete retention file ${ref.name}", e)
                }
            }
        }
    }

    companion object {
        const val WORK_NAME = "ao_backup_daily"

        fun scheduleDaily(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val calendar = Calendar.getInstance()
            val nowMs = calendar.timeInMillis
            calendar.set(Calendar.HOUR_OF_DAY, 2)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)

            if (calendar.timeInMillis <= nowMs) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            val initialDelayMs = calendar.timeInMillis - nowMs

            val request = PeriodicWorkRequestBuilder<BackupAutoWorker>(
                24, TimeUnit.HOURS,
                6, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<BackupAutoWorker>()
                .build()

            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
