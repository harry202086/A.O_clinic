package com.aoclinic.system

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.aoclinic.domain.ClinicStats
import com.aoclinic.domain.FinancialAnalyticsSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReportExporter(
    private val context: Context,
    private val reportExportManager: ReportExportManager? = null
) {

    fun exportMonthlyFinancialReport(stats: ClinicStats, startDate: Long?, endDate: Long?) {
        CoroutineScope(Dispatchers.Main).launch {
            val snapshot = FinancialAnalyticsSnapshot(
                production = stats.selectedPeriodGrossIncome,
                collections = stats.selectedPeriodGrossIncome - stats.totalDiscounts,
                expenses = stats.totalGeneralExpenses + stats.totalLabExpenses,
                netIncome = stats.selectedPeriodNetIncome,
                discounts = stats.totalDiscounts
            )
            reportExportManager?.exportFinancialPdf(snapshot)?.let { file ->
                reportExportManager.shareFile(context, file, "application/pdf")
            } ?: Toast.makeText(context, "Failed to export PDF", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportFinancialDataToCSV(stats: ClinicStats) {
        CoroutineScope(Dispatchers.Main).launch {
            val snapshot = FinancialAnalyticsSnapshot()
            reportExportManager?.exportFinancialCSV(snapshot)?.let { file ->
                try {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share CSV").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(context, "Failed to share CSV", Toast.LENGTH_LONG).show()
                }
            } ?: Toast.makeText(context, "Failed to export CSV", Toast.LENGTH_SHORT).show()
        }
    }
}
