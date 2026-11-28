package com.aoclinic.system

import android.content.Context
import android.net.Uri
import com.aoclinic.data.db.*
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log

@Serializable
data class BackupData(
    val schemaVersion: Int = 0,
    val appVersionName: String = "",
    val patients: List<PatientEntity> = emptyList(),
    val visits: List<VisitEntity> = emptyList(),
    val toothRecords: List<ToothRecordEntity> = emptyList(),
    val media: List<MediaEntity> = emptyList(),
    val appointments: List<AppointmentEntity> = emptyList(),
    val drugs: List<DrugEntity> = emptyList(),
    val labOrders: List<LabOrderEntity> = emptyList(),
    val noteTemplates: List<NoteTemplateEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val priceList: List<PriceListEntity> = emptyList(),
    val ledgerEntries: List<LedgerEntry> = emptyList()
)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaManager: MediaStoreManager,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val db: AppDatabase,
    private val systemDb: SystemDatabase,
    private val pendingPushDao: PendingPushDao,
    private val syncManager: SyncManager
) {
    private val json = Json { 
        encodeDefaults = true
        ignoreUnknownKeys = true 
        coerceInputValues = true
        isLenient = true
    }

    private fun getAuthenticatedClinicId(): String {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found for backup operation. Failing closed.")
        }
        return session.activeClinicId
    }

    private data class AppDbSnapshot(
        val p: List<PatientEntity>,
        val v: List<VisitEntity>,
        val tr: List<ToothRecordEntity>,
        val m: List<MediaEntity>,
        val appt: List<AppointmentEntity>,
        val lo: List<LabOrderEntity>,
        val exp: List<ExpenseEntity>,
        val al: List<AuditLogEntity>,
        val pr: List<PriceListEntity>,
        val le: List<LedgerEntry>
    )

    private data class SystemDbSnapshot(
        val d: List<DrugEntity>,
        val nt: List<NoteTemplateEntity>
    )

    suspend fun createTransactionalSnapshot(clinicId: String): BackupData = withContext(Dispatchers.IO) {
        val schemaVersion = db.openHelper.readableDatabase.version
        val appVersionName = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }

        val appSnapshot = db.withTransaction {
            val p = db.patientDao().getAllOnce(clinicId)
            val v = db.visitDao().getAllOnce().filter { it.clinicId == clinicId }
            val tr = db.toothRecordDao().getAllOnce().filter { it.clinicId == clinicId }
            val m = db.mediaDao().getAllOnce().filter { it.clinicId == clinicId }
            val appt = db.appointmentDao().getAllOnce(clinicId)
            val lo = db.labOrderDao().getAllOnce().filter { it.clinicId == clinicId }
            val exp = db.expenseDao().getAllOnce().filter { it.clinicId == clinicId }
            val al = db.auditLogDao().getAllOnce(clinicId)
            val pr = db.priceListDao().getPriceListOnce(clinicId)
            val le = db.ledgerDao().forClinicOnce(clinicId)
            AppDbSnapshot(p, v, tr, m, appt, lo, exp, al, pr, le)
        }

        val systemSnapshot = systemDb.withTransaction {
            val d = systemDb.drugDao().getAllOnce()
            val nt = systemDb.noteTemplateDao().getAllOnce()
            SystemDbSnapshot(d, nt)
        }

        BackupData(
            schemaVersion = schemaVersion,
            appVersionName = appVersionName,
            patients = appSnapshot.p,
            visits = appSnapshot.v,
            toothRecords = appSnapshot.tr,
            media = appSnapshot.m,
            appointments = appSnapshot.appt,
            drugs = systemSnapshot.d,
            labOrders = appSnapshot.lo,
            noteTemplates = systemSnapshot.nt,
            expenses = appSnapshot.exp,
            auditLogs = appSnapshot.al,
            priceList = appSnapshot.pr,
            ledgerEntries = appSnapshot.le
        )
    }

    suspend fun exportTo(uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        val clinicId = getAuthenticatedClinicId()
        val backupData = createTransactionalSnapshot(clinicId)

        val jsonString = json.encodeToString(backupData)
        val encryptedData = Crypto.encryptAesGcm(jsonString.toByteArray(Charsets.UTF_8), password)

        context.contentResolver.openOutputStream(uri)?.use { outputStream ->
            ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
                val jsonEntry = ZipEntry("backup_data.enc")
                zipOut.putNextEntry(jsonEntry)
                zipOut.write(encryptedData)
                zipOut.closeEntry()

                backupData.media.forEach { mediaItem ->
                    val file = mediaManager.fileForVisit(mediaItem.visitId, mediaItem.fileName)
                    if (file.exists()) {
                        val mediaEntry = ZipEntry("media/${mediaItem.visitId}/${mediaItem.fileName}")
                        zipOut.putNextEntry(mediaEntry)
                        file.inputStream().use { input ->
                            input.copyTo(zipOut)
                        }
                        zipOut.closeEntry()
                    }
                }
            }
        }
    }

    suspend fun restoreAppDatabase(backupData: BackupData, clinicId: String) {
        db.withTransaction {
            db.patientDao().deleteAllForClinic(clinicId)
            db.visitDao().deleteAllForClinic(clinicId)
            db.toothRecordDao().deleteAllForClinic(clinicId)
            db.mediaDao().deleteAllForClinic(clinicId)
            db.appointmentDao().deleteAllForClinic(clinicId)
            db.labOrderDao().deleteAllForClinic(clinicId)
            db.expenseDao().deleteAllForClinic(clinicId)
            db.auditLogDao().deleteAllForClinic(clinicId)
            db.priceListDao().deleteAllForClinic(clinicId)
            db.ledgerDao().deleteAllForClinic(clinicId)

            backupData.patients.forEach { db.patientDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.visits.forEach { db.visitDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.toothRecords.forEach { db.toothRecordDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.media.forEach { db.mediaDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.appointments.forEach { db.appointmentDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.labOrders.forEach { db.labOrderDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.expenses.forEach { db.expenseDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.auditLogs.forEach { db.auditLogDao().insert(it.copy(clinicId = clinicId)) }
            backupData.priceList.forEach { db.priceListDao().upsert(it.copy(clinicId = clinicId)) }
            backupData.ledgerEntries.forEach { db.ledgerDao().upsert(it.copy(clinicId = clinicId)) }
        }
    }

    suspend fun restoreSystemDatabase(backupData: BackupData) {
        systemDb.withTransaction {
            systemDb.drugDao().deleteAll()
            backupData.drugs.forEach { systemDb.drugDao().upsert(it) }
            systemDb.noteTemplateDao().deleteAll()
            backupData.noteTemplates.forEach { systemDb.noteTemplateDao().upsert(it) }
        }
    }

    suspend fun rollbackAppDatabase(snapshot: BackupData, clinicId: String) {
        restoreAppDatabase(snapshot, clinicId)
    }

    suspend fun rollbackSystemDatabase(snapshot: BackupData) {
        restoreSystemDatabase(snapshot)
    }

    suspend fun restoreFrom(uri: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        // Step 1 — Validate / decrypt / parse first (before any destructive mutation)
        var encryptedData: ByteArray? = null
        val restoredMedia = mutableListOf<Pair<String, ByteArray>>() // Pair(path, bytes)

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                var entry = zipIn.nextEntry
                while (entry != null) {
                    if (entry.name == "backup_data.enc") {
                        encryptedData = zipIn.readBytes()
                    } else if (entry.name.startsWith("media/")) {
                        restoredMedia.add(entry.name to zipIn.readBytes())
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }
        }

        val data = encryptedData ?: throw IllegalArgumentException("Invalid backup file: Missing backup_data.enc")
        val decryptedBytes = Crypto.decryptAesGcm(data, password)
        val jsonString = String(decryptedBytes, Charsets.UTF_8)
        val backupData = json.decodeFromString<BackupData>(jsonString)

        val currentSchemaVersion = db.openHelper.readableDatabase.version
        if (backupData.schemaVersion > 0 && backupData.schemaVersion > currentSchemaVersion) {
            throw IllegalArgumentException("RESTORE_REJECTED: Backup schema version (${backupData.schemaVersion}) is greater than current app database schema version ($currentSchemaVersion).")
        }

        val currentClinicId = getAuthenticatedClinicId()

        // Step 2 — Enter Restore Quiescence & Drain in-flight sync
        syncManager.enterRestoreQuiescence()
        try {
            syncManager.awaitSyncQuiescence()

            // Step 3 — Pre-restore Snapshots (Database + Media staging & rollback backup + PendingPush snapshot)
            val rollbackSnapshot = createTransactionalSnapshot(currentClinicId)
            val preRestorePushes = pendingPushDao.getForClinic(currentClinicId)
            val preRestorePushIds = preRestorePushes.map { it.id }.toSet()

            val stagingDir = mediaManager.createStagingDir()
            val rollbackDir = mediaManager.createRollbackDir()
            
            // Comprehensive visitIds scope: union of local physical visit dirs and backup media visit IDs
            val localVisitIds = mediaManager.getAllLocalVisitIds(currentClinicId)
            val backupVisitIds = backupData.media.map { it.visitId }.toSet()
            val visitIds = (localVisitIds + backupVisitIds).toSet()

            var dbRestored = false
            var mediaCommitted = false

            try {
                restoredMedia.forEach { (path, bytes) ->
                    mediaManager.stageMediaFile(stagingDir, path, bytes)
                }

                mediaManager.backupExistingMedia(visitIds, currentClinicId, rollbackDir)

                try {
                    // Step 5 — Database Restore
                    restoreAppDatabase(backupData, currentClinicId)
                    restoreSystemDatabase(backupData)
                    dbRestored = true

                    // Step 6 — Media Restore (Commit with stale file removal inside scope)
                    mediaManager.commitStagedMedia(stagingDir, currentClinicId, visitIds)
                    mediaCommitted = true

                    // Step 8 — PendingPush Reconciliation (Remove only obsolete pre-restore PendingPush intents)
                    val currentPushes = pendingPushDao.getForClinic(currentClinicId)
                    currentPushes.forEach { push ->
                        if (preRestorePushIds.contains(push.id)) {
                            pendingPushDao.delete(push.id)
                        }
                    }

                } catch (e: Exception) {
                    // Step 7 — Failure-Isolated Compensation (Attempt every required compensation independently)
                    val compensationExceptions = mutableListOf<Exception>()

                    if (dbRestored) {
                        try {
                            rollbackAppDatabase(rollbackSnapshot, currentClinicId)
                        } catch (ex: Exception) {
                            compensationExceptions.add(ex)
                        }
                        try {
                            rollbackSystemDatabase(rollbackSnapshot)
                        } catch (ex: Exception) {
                            compensationExceptions.add(ex)
                        }
                    }

                    if (mediaCommitted) {
                        try {
                            mediaManager.rollbackMedia(rollbackDir, currentClinicId, visitIds)
                        } catch (ex: Exception) {
                            compensationExceptions.add(ex)
                        }
                    }

                    try {
                        val activePushes = pendingPushDao.getForClinic(currentClinicId)
                        activePushes.forEach { p ->
                            if (!preRestorePushIds.contains(p.id)) {
                                pendingPushDao.delete(p.id)
                            }
                        }
                        preRestorePushes.forEach { p ->
                            pendingPushDao.insert(p)
                        }
                    } catch (ex: Exception) {
                        compensationExceptions.add(ex)
                    }

                    compensationExceptions.forEach { ex ->
                        e.addSuppressed(ex)
                    }
                    throw e
                } finally {
                    mediaManager.deleteDir(stagingDir)
                    mediaManager.deleteDir(rollbackDir)
                }
            } finally {
                // Step 9 — Quiescence Exit & Sync Restart (Sync restart failure is non-fatal for restore success)
                syncManager.exitRestoreQuiescence()
                try {
                    syncManager.startRealtimeSync()
                    SyncWorker.enqueue(context)
                } catch (syncEx: Exception) {
                    Log.e("BackupManager", "Failed to restart sync lifecycle post-restore (non-fatal for restore success)", syncEx)
                }
            }
        } catch (e: Exception) {
            if (syncManager.isQuiesced()) {
                syncManager.exitRestoreQuiescence()
            }
            throw e
        }
    }
}
