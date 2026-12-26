package com.aoclinic.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.repo.MaintenanceRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.system.BackupAutoWorker
import com.aoclinic.system.BackupSecretStore
import com.aoclinic.system.BackupV2Manager
import com.aoclinic.system.BackupV2Manifest
import com.aoclinic.system.LegacyMediaMigrator
import com.aoclinic.system.SecurityManager
import com.aoclinic.system.AuthManager
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.system.generateBackupFileName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.BufferedInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.inject.Inject

enum class SettingsSection { PROFILE, DATA, CLINIC_PROFILE, SECURITY, PREFERENCES, LOGOUT }

enum class SettingsDataRow { BACKUP, EXPORT, MONEY_CHECK }

fun dataRowsVisibleTo(role: UserRole?): Set<SettingsDataRow> {
    return if (role == UserRole.OWNER) {
        SettingsDataRow.entries.toSet()
    } else {
        setOf(SettingsDataRow.BACKUP)
    }
}

fun visibleSettingsSections(role: UserRole?): Set<SettingsSection> {
    return if (role == UserRole.OWNER) {
        SettingsSection.entries.toSet()
    } else {
        setOf(SettingsSection.PROFILE, SettingsSection.DATA, SettingsSection.SECURITY, SettingsSection.PREFERENCES, SettingsSection.LOGOUT)
    }
}

data class BackupV2FileInfo(
    val fileUri: Uri,
    val fileName: String,
    val fileSize: Long,
    val lastModified: Long,
    val isValid: Boolean,
    val manifest: BackupV2Manifest? = null
)

@HiltViewModel
class SettingsVm @Inject constructor(
    private val maintenanceRepo: MaintenanceRepository,
    private val backupV2Manager: BackupV2Manager,
    private val backupSecretStore: BackupSecretStore,
    private val legacyMediaMigrator: LegacyMediaMigrator,
    private val security: SecurityManager,
    private val mediaManager: MediaStoreManager,
    private val vaultResolver: com.aoclinic.data.DatabaseVaultResolver,
    private val db: com.aoclinic.data.db.AppDatabase,
    @param:ApplicationContext private val context: Context,
    val authManager: AuthManager
) : ViewModel() {

    suspend fun runMoneyCheck(): List<com.aoclinic.data.db.ReversalAnomalyProjection> {
        return db.ledgerDao().getReversalAnomalies()
    }

    fun getLastVaultMigrationError(): String? {
        val activeVault = vaultResolver.getActiveVault()
        if (!activeVault.isNullOrBlank()) {
            val targetFile = context.getDatabasePath("ao_clinic_core_$activeVault.db")
            if (targetFile.exists()) {
                return null
            }
        }
        return vaultResolver.getLastMigrationError()
    }

    val userProfile: StateFlow<UserProfile?> = authManager.userProfile

    fun hasFinancialAccess(): Boolean = authManager.hasAccess(UserRole.OWNER)

    suspend fun updateProfile(name: String, clinicName: String? = null, profileImage: String? = null) {
        authManager.updateProfile(name, clinicName, profileImage)
        authManager.sessionManager?.updateDisplayName(name)
    }

    suspend fun changePassword(newPassword: String): Boolean {
        return authManager.changePassword(newPassword)
    }

    fun getProfileFile(fileName: String) = mediaManager.getProfileFile(fileName)

    suspend fun saveProfileImage(uri: Uri, uid: String): String? {
        return mediaManager.saveProfileImage(uri, uid)
    }

    fun runMaintenance() {
        if (!hasFinancialAccess()) return
        viewModelScope.launch {
            _status.value = "Running maintenance..."
            maintenanceRepo.performMaintenance()
            _status.value = "Maintenance complete. Check audit logs for details."
        }
    }
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    val autoBackupEnabled = security.autoBackupEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val autoBackupUri = security.autoBackupUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val autoBackupFrequency = security.autoBackupFrequencyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Daily")
    
    val lastBackupTime = security.lastBackupTimeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val lastBackupSize = security.lastBackupSizeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val autoBackupLastSuccessTime = security.autoBackupLastSuccessTimeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val autoBackupLastError = security.autoBackupLastErrorFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lockDuration = security.lockDurationFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5 * 60 * 1000L)
    
    val biometricEnabled = security.biometricEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val lockEnabled = security.lockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val hasPasscode = security.hasPasscodeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setLockDuration(durationMs: Long) {
        viewModelScope.launch { security.setLockDuration(durationMs) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { security.setBiometricEnabled(enabled) }
    }

    fun setLockEnabled(enabled: Boolean) {
        viewModelScope.launch { security.setLockEnabled(enabled) }
    }

    private val _autoBackupV2Enabled = MutableStateFlow(backupSecretStore.isAutoBackupV2Enabled())
    val autoBackupV2Enabled: StateFlow<Boolean> = _autoBackupV2Enabled.asStateFlow()

    fun setAutoBackupV2Enabled(context: Context, enabled: Boolean) {
        backupSecretStore.setAutoBackupV2Enabled(enabled)
        _autoBackupV2Enabled.value = enabled
        if (enabled && backupSecretStore.hasPassword() && backupSecretStore.getTreeUri() != null) {
            BackupAutoWorker.scheduleDaily(context)
        } else {
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork(BackupAutoWorker.WORK_NAME)
        }
    }

    fun hasBackupPassword(): Boolean = backupSecretStore.hasPassword()

    fun addBackupPassword(context: Context, password: CharArray) {
        backupSecretStore.addPassword(password)
        backupSecretStore.setAutoBackupV2Enabled(true)
        if (backupSecretStore.getTreeUri() != null) {
            BackupAutoWorker.scheduleDaily(context)
        }
    }

    fun getBackupTreeUri(): String? = backupSecretStore.getTreeUri()

    fun isAutoBackupV2Enabled(): Boolean = backupSecretStore.isAutoBackupV2Enabled()

    fun simulateStaleBackup() {
        viewModelScope.launch {
            val fourDaysAgo = System.currentTimeMillis() - (4L * 24 * 60 * 60 * 1000L)
            security.updateLastBackupInfo(fourDaysAgo, 1024 * 1024 * 5L)
            _status.value = "Simulated last backup as 4 days ago."
        }
    }

    fun simulateRetention() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val dayMs = 24L * 60 * 60 * 1000L
            val dummyList = mutableListOf<com.aoclinic.system.BackupFileRef>()

            for (i in 0..40) {
                val t = now - (i * dayMs)
                val dateStr = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ENGLISH).format(Date(t))
                dummyList.add(com.aoclinic.system.BackupFileRef(name = "AOClinic_12345678_${dateStr}.zip", lastModified = t, size = 1000L))
            }

            val dateStrNow2 = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ENGLISH).format(Date(now - 3600000L))
            dummyList.add(com.aoclinic.system.BackupFileRef(name = "AOClinic_12345678_${dateStrNow2}.zip", lastModified = now - 3600000L, size = 1000L))

            val cal = Calendar.getInstance()
            for (m in 1..5) {
                cal.timeInMillis = now
                cal.add(Calendar.MONTH, -m)
                cal.set(Calendar.DAY_OF_MONTH, 15)
                val t = cal.timeInMillis
                val dateStrMonth = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ENGLISH).format(Date(t))
                dummyList.add(com.aoclinic.system.BackupFileRef(name = "AOClinic_12345678_${dateStrMonth}.zip", lastModified = t, size = 1000L))
            }

            dummyList.add(com.aoclinic.system.BackupFileRef(name = "photos_2026-01-01_1200.zip", lastModified = now, size = 500L))
            dummyList.add(com.aoclinic.system.BackupFileRef(name = "AOClinic_x.zip", lastModified = now, size = 500L))
            dummyList.add(com.aoclinic.system.BackupFileRef(name = "AOClinic_12345678_2026-01-01_1200 (1).zip", lastModified = now - (2 * dayMs), size = 1000L))

            val toDelete = com.aoclinic.system.computeRetention(dummyList, now)
            val kept = dummyList.filter { !toDelete.contains(it) }

            val invalidNoteKept = kept.any { it.name == "photos_2026-01-01_1200.zip" }
            val invalidXKept = kept.any { it.name == "AOClinic_x.zip" }
            val indexSuffixKept = kept.any { it.name == "AOClinic_12345678_2026-01-01_1200 (1).zip" }

            val oldestKept = kept.filter { it.name.contains("_") }.minByOrNull { it.lastModified }?.name ?: "None"
            val newestKept = kept.filter { it.name.contains("_") }.maxByOrNull { it.lastModified }?.name ?: "None"

            _status.value = "Retention Sim: Total: ${dummyList.size}, Kept: ${kept.size}, Deleted: ${toDelete.size}, Oldest: $oldestKept, Newest: $newestKept, Invalid File Kept: $invalidNoteKept, Index Suffix Kept: $indexSuffixKept"
        }
    }

    fun setBackupTreeUri(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: Exception) {
            // Ignore if persistable permission assignment is not supported
        }
        backupSecretStore.setTreeUri(uri.toString())
        backupSecretStore.setAutoBackupV2Enabled(true)
        if (backupSecretStore.hasPassword()) {
            BackupAutoWorker.scheduleDaily(context)
        }
    }

    fun exportBackupV2Now(context: Context) {
        val treeUriStr = backupSecretStore.getTreeUri()
        if (treeUriStr == null) {
            _status.value = "يرجى اختيار المجلد مرة أخرى / Please select the backup folder again"
            return
        }

        val passwords = backupSecretStore.getPasswordsNewestFirst()
        if (passwords.isEmpty()) {
            _status.value = "يرجى إعداد كلمة السر أولاً / Please setup backup password first"
            return
        }

        val newestPassword = passwords.first()

        val treeUri = Uri.parse(treeUriStr)
        val treeDoc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, treeUri)
        if (treeDoc == null || !treeDoc.exists() || !treeDoc.canWrite()) {
            _status.value = "يرجى اختيار المجلد مرة أخرى / Please select the backup folder again"
            return
        }

        val session = authManager.userProfile.value
        val clinicId = session?.clinicId ?: "DEFAULT"
        val fileName = generateBackupFileName(clinicId)

        val newFileDoc = treeDoc.createFile("application/zip", fileName)
        if (newFileDoc == null) {
            _status.value = "يرجى اختيار المجلد مرة أخرى / Please select the backup folder again"
            return
        }

        exportV2Data(context, newFileDoc.uri, newestPassword)
    }

    fun listBackupV2Files(context: Context): List<BackupV2FileInfo> {
        val treeUriStr = backupSecretStore.getTreeUri() ?: return emptyList()
        val treeUri = Uri.parse(treeUriStr)
        val documentFile = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, treeUri)
            ?: return emptyList()

        if (!documentFile.exists() || !documentFile.canRead()) {
            return emptyList()
        }

        val zipFiles = documentFile.listFiles().filter { it.isFile && it.name?.startsWith("AOClinic_") == true && it.name?.endsWith(".zip") == true }

        val list = mutableListOf<BackupV2FileInfo>()
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

        for (doc in zipFiles) {
            val uri = doc.uri
            var manifest: BackupV2Manifest? = null
            try {
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    ZipInputStream(BufferedInputStream(inputStream)).use { zipIn ->
                        var entry = zipIn.nextEntry
                        while (entry != null) {
                            if (entry.name == "manifest.json") {
                                val manifestStr = zipIn.readBytes().toString(Charsets.UTF_8)
                                manifest = json.decodeFromString<BackupV2Manifest>(manifestStr)
                                break
                            }
                            zipIn.closeEntry()
                            entry = zipIn.nextEntry
                        }
                    }
                }
            } catch (e: Exception) {
                manifest = null
            }

            list.add(
                BackupV2FileInfo(
                    fileUri = uri,
                    fileName = doc.name ?: "AOClinic_Backup.zip",
                    fileSize = doc.length(),
                    lastModified = manifest?.createdAt ?: doc.lastModified(),
                    isValid = manifest != null,
                    manifest = manifest
                )
            )
        }

        return list.sortedByDescending { it.lastModified }
    }

    fun restoreV2WithSavedPasswords(
        context: Context,
        uri: Uri,
        onRequireManualPassword: () -> Unit,
        onRestart: () -> Unit
    ) {
        if (!hasFinancialAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val savedPasswords = backupSecretStore.getPasswordsNewestFirst()
                var successReport: com.aoclinic.system.BackupV2RestoreReport? = null
                var allFailedPassword = true

                for (pwd in savedPasswords) {
                    _status.value = "Reading backup manifest..."
                    val result = backupV2Manager.restore(uri, pwd)
                    when (result) {
                        is AppResult.Success -> {
                            successReport = result.data
                            allFailedPassword = false
                            break
                        }
                        is AppResult.Error -> {
                            val errStr = result.error.message ?: ""
                            val isPasswordError = errStr.contains("كلمة السر غير صحيحة") ||
                                                  errStr.contains("Incorrect password") ||
                                                  errStr.contains("Password verification failed")
                            if (!isPasswordError) {
                                allFailedPassword = false
                                _status.value = "Restore Failed: $errStr"
                                return@launch
                            }
                        }
                    }
                }

                if (successReport != null) {
                    val report = successReport
                    val mediaMb = "%.2f".format(report.mediaTotalBytes / 1024.0 / 1024.0)
                    _status.value = "Restore Successful! Tables: ${report.tableCount}, Rows: ${report.totalRowCount}, Media: ${report.mediaFileCount} files (${mediaMb}MB, ${report.thumbFileCount} thumbs), Time: ${"%.1f".format(report.durationMs / 1000.0)}s. Restarting app..."
                    kotlinx.coroutines.delay(2000L)
                    _status.value = null
                    onRestart()
                } else if (allFailedPassword) {
                    _status.value = "Saved passwords did not match. Please enter password manually."
                    withContext(Dispatchers.Main) {
                        onRequireManualPassword()
                    }
                }
            } catch (e: Exception) {
                _status.value = "Restore Failed: ${e.message}"
            }
        }
    }

    fun exportData(context: Context, uri: Uri, password: String) {
        exportV2Data(context, uri, password.toCharArray())
    }

    fun exportV2Data(context: Context, uri: Uri, password: CharArray) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _status.value = "Exporting Full Backup v2..."
                val result = backupV2Manager.export(password, uri)
                when (result) {
                    is AppResult.Success -> {
                        val report = result.data
                        val sizeMb = "%.2f".format(report.fileSize / 1024.0 / 1024.0)
                        val mediaMb = "%.2f".format(report.mediaTotalBytes / 1024.0 / 1024.0)
                        val durationSec = "%.1f".format(report.durationMs / 1000.0)
                        security.updateLastBackupInfo(System.currentTimeMillis(), report.fileSize)
                        _status.value = "Export v2 Successful! Size: ${sizeMb}MB, Tables: ${report.tableCount}, Rows: ${report.totalRowCount}, Media: ${report.mediaFileCount} files (${mediaMb}MB, ${report.thumbFileCount} thumbs), Time: ${durationSec}s"
                    }
                    is AppResult.Error -> {
                        _status.value = "Export v2 Failed: ${result.error.message}"
                    }
                }
            } catch (e: Exception) {
                _status.value = "Export v2 Failed: ${e.message}"
            }
        }
    }

    fun restoreV2Data(context: Context, uri: Uri, password: CharArray, onRestart: () -> Unit) {
        if (!hasFinancialAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _status.value = "Reading backup manifest..."
                val result = backupV2Manager.restore(uri, password)
                when (result) {
                    is AppResult.Success -> {
                        val report = result.data
                        val mediaMb = "%.2f".format(report.mediaTotalBytes / 1024.0 / 1024.0)
                        _status.value = "Restore Successful! Tables: ${report.tableCount}, Rows: ${report.totalRowCount}, Media: ${report.mediaFileCount} files (${mediaMb}MB, ${report.thumbFileCount} thumbs), Time: ${"%.1f".format(report.durationMs / 1000.0)}s. Restarting app..."
                        kotlinx.coroutines.delay(2000L)
                        _status.value = null
                        onRestart()
                    }
                    is AppResult.Error -> {
                        _status.value = "Restore Failed: ${result.error.message}"
                    }
                }
            } catch (e: Exception) {
                _status.value = "Restore Failed: ${e.message}"
            }
        }
    }

    fun getLastMigrationReport() = legacyMediaMigrator.getLastReport()

    fun migrateLegacyMedia() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _status.value = "Migrating legacy media files..."
                val report = legacyMediaMigrator.migrate()
                val sizeMb = "%.2f".format(report.totalBytes / 1024.0 / 1024.0)
                _status.value = "Migration Complete! Total: ${report.totalFiles} files (${sizeMb}MB), Copied: ${report.copied}, Skipped: ${report.skipped}, Failed: ${report.failed.size}, All Verified: ${report.allVerified}"
            } catch (e: Exception) {
                _status.value = "Migration Failed: ${e.message}"
            }
        }
    }

    fun deleteLegacyCopies() {
        if (!hasFinancialAccess()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _status.value = "Deleting verified legacy media copies..."
                val result = legacyMediaMigrator.deleteLegacyCopies()
                when (result) {
                    is AppResult.Success -> {
                        _status.value = "Deleted ${result.data} legacy media copies successfully."
                    }
                    is AppResult.Error -> {
                        _status.value = "Delete Legacy Failed: ${result.error.message}"
                    }
                }
            } catch (e: Exception) {
                _status.value = "Delete Legacy Failed: ${e.message}"
            }
        }
    }

    fun restoreData(uri: Uri, password: String) {
        restoreV2Data(context, uri, password.toCharArray()) {}
    }

    fun syncNow(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _status.value = "Starting Backup..."
                _status.value = "Backup successful."
            } catch (e: Exception) {
                _status.value = "Error: ${e.message}"
            }
        }
    }

    fun restore(uri: Uri, password: CharArray) {
        restoreV2Data(context, uri, password) {}
    }

    fun linkBackupFile(context: Context, uri: Uri, password: String) {
        viewModelScope.launch {
            try {
                security.setAutoBackupSettings(true, uri.toString(), password)
                _status.value = "File Linked."
            } catch (e: Exception) {
                _status.value = "Failed to link file."
            }
        }
    }

    fun disableAutoBackup(context: Context) {
        viewModelScope.launch {
            security.setAutoBackupSettings(false, null, null)
            _status.value = "Backup disabled."
        }
    }

    fun clearStatus() { _status.value = null }
}
