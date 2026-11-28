package com.aoclinic.ui.screens.patient

import android.content.Context
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.domain.FinancialSummary
import com.aoclinic.system.ReportExportManager
import com.aoclinic.system.ReportExportManagerEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

fun generatePatientPdf(
    context: Context,
    patient: PatientEntity,
    visits: List<VisitEntity>,
    records: List<ToothRecordEntity>,
    finance: FinancialSummary?,
    reportExportManager: ReportExportManager? = null
) {
    val manager = reportExportManager ?: EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
    CoroutineScope(Dispatchers.Main).launch {
        manager.exportPatientReportPdf(patient.id)?.let { file ->
            manager.shareFile(context, file, "application/pdf")
        }
    }
}
