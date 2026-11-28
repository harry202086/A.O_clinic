package com.aoclinic.ui.screens

import android.content.Context
import com.aoclinic.system.ReportExportManager
import com.aoclinic.system.ReportExportManagerEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

fun generateDailySettlementPdf(
    context: Context,
    date: String,
    snapshot: DailySettlementSnapshot,
    reportExportManager: ReportExportManager? = null
) {
    val manager = reportExportManager ?: EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
    CoroutineScope(Dispatchers.Main).launch {
        manager.exportSettlementPdf(snapshot, date)?.let { file ->
            manager.shareFile(context, file, "application/pdf")
        }
    }
}
