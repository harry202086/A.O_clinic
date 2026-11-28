package com.aoclinic.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val secretStore = BackupSecretStore(context)
                    if (secretStore.isAutoBackupV2Enabled() && secretStore.hasPassword() && secretStore.getTreeUri() != null) {
                        BackupAutoWorker.scheduleDaily(context)
                    } else {
                        androidx.work.WorkManager.getInstance(context).cancelUniqueWork(BackupAutoWorker.WORK_NAME)
                    }
                    androidx.work.WorkManager.getInstance(context).cancelUniqueWork("auto_backup")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
