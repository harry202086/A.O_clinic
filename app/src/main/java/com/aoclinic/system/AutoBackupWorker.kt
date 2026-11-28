package com.aoclinic.system

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.system.BackupV2Manager
import com.aoclinic.system.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val appointmentRepository: AppointmentRepository,
    private val backupV2Manager: BackupV2Manager,
    private val security: SecurityManager
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // 1. إجراء النسخ الاحتياطي التلقائي (إذا كان مفعلاً)
        val autoBackupUri = inputData.getString("backup_uri")
        val password = security.getDecryptedAutoBackupPassword()?.toCharArray()

        val now = System.currentTimeMillis()
        security.updateAutoBackupAttempt(now)

        if (autoBackupUri != null && password != null) {
            try {
                val result = backupV2Manager.export(password, Uri.parse(autoBackupUri))
                when (result) {
                    is AppResult.Success -> {
                        security.updateAutoBackupSuccess(System.currentTimeMillis())
                    }
                    is AppResult.Error -> {
                        throw RuntimeException(result.error.message ?: "Export v2 failed")
                    }
                }
            } catch (e: Exception) {
                Log.e("AutoBackupWorker", "Auto backup export failed: ${e.message}", e)
                security.updateAutoBackupFailure(System.currentTimeMillis(), e.javaClass.simpleName)
                return Result.retry()
            }
        }

        // 2. إرسال إشعارات ذكية بمواعيد اليوم
        try {
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val todayEnd = todayStart + TimeUnit.DAYS.toMillis(1)

            val appointments = appointmentRepository.allAppointmentsFlow().first().filter { 
                it.date in todayStart until todayEnd 
            }

            if (appointments.isNotEmpty()) {
                val message = "You have ${appointments.size} appointments today. Tap to check your schedule!"
                NotificationHelper.showNotification(
                    applicationContext,
                    "AO Clinic Schedule",
                    message
                )
            }
        } catch (e: Exception) {
            // فشل في جلب المواعيد
        }

        return Result.success()
    }

    companion object {
        fun schedule(context: Context, uri: Uri?) {
            val data = workDataOf(
                "backup_uri" to uri?.toString()
            )

            // ضبط الوقت المستهدف ليكون الساعة 9 صباحاً بدلاً من 12 ليلاً
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 9) // الساعة 9 صباحاً
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
            }
            val delay = target.timeInMillis - now.timeInMillis

            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "auto_backup",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
