package com.aoclinic.system

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.SystemRepository
import com.aoclinic.domain.FinancialAnalyticsSnapshot
import com.aoclinic.domain.amountP
import com.aoclinic.ui.screens.DailySettlementSnapshot
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReportExportManagerEntryPoint {
    fun reportExportManager(): ReportExportManager
}

enum class ReportPeriod {
    ALL_TIME, LAST_30_DAYS, LAST_6_MONTHS, LAST_YEAR, CUSTOM
}

data class ReportConfig(
    val period: ReportPeriod = ReportPeriod.ALL_TIME,
    val customStart: Long? = null,
    val customEnd: Long? = null
)

@Singleton
class ReportExportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val systemRepository: SystemRepository,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy,
    private val ledgerEngine: LedgerEngine
) {

    private fun checkAccess(capability: Capability): Boolean {
        val session = sessionManager.session.value
        return accessPolicy.can(capability, session)
    }

    private fun getReportsDir(): File {
        return File(context.cacheDir, "reports").apply { mkdirs() }
    }

    private fun calculatePeriodBounds(config: ReportConfig): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        return when (config.period) {
            ReportPeriod.ALL_TIME -> Pair(0L, now)
            ReportPeriod.LAST_30_DAYS -> {
                cal.timeInMillis = now
                cal.add(Calendar.DAY_OF_YEAR, -30)
                Pair(cal.timeInMillis, now)
            }
            ReportPeriod.LAST_6_MONTHS -> {
                cal.timeInMillis = now
                cal.add(Calendar.MONTH, -6)
                Pair(cal.timeInMillis, now)
            }
            ReportPeriod.LAST_YEAR -> {
                cal.timeInMillis = now
                cal.add(Calendar.YEAR, -1)
                Pair(cal.timeInMillis, now)
            }
            ReportPeriod.CUSTOM -> Pair(config.customStart ?: 0L, config.customEnd ?: now)
        }
    }

    suspend fun exportPatientReportPdf(patientId: String, config: ReportConfig = ReportConfig()): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.CLINICAL_ANALYTICS_VIEW)) return@withContext null
        val cid = sessionManager.session.value.activeClinicId
        val settings = systemRepository.getSettingsOnce(cid)
        val patient = db.patientDao().getByIdOnce(cid, patientId) ?: return@withContext null
        val (start, end) = calculatePeriodBounds(config)

        val visits = db.visitDao().visits(patientId).first()
            .filter { it.visitDate in start..end }
            .sortedBy { it.visitDate }
        val procedures = db.toothRecordDao().allRecordsForPatient(patientId).first()
        val treatmentCases = db.treatmentCaseDao().casesForPatientFlow(cid, patientId).first()
        val session = sessionManager.session.value
        val canSeeCost = session.role == com.aoclinic.system.UserRole.OWNER || session.role == com.aoclinic.system.UserRole.SPECIALIST
        val rawLabOrders = db.labOrderDao().allFlowForClinic(cid).first().filter { it.patientId == patientId && it.sentDate in start..end }
        val labOrders = if (canSeeCost) rawLabOrders else rawLabOrders.map { it.copy(cost = null, costPiastres = null, paidAt = null) }
        val ledgerEntries = db.ledgerDao().forPatientOnce(cid, patientId).filter { it.date in start..end && !it.isDeleted }
        val allLedgerForDebt = db.ledgerDao().forPatientOnce(cid, patientId).filter { !it.isDeleted }
        val periodFinance = ledgerEngine.calculate(patientId, ledgerEntries)
        val cumulativeFinance = ledgerEngine.calculate(patientId, allLedgerForDebt)

        val renderer = PdfCanvasRenderer()
        val df = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
        val sections = mutableListOf<PdfCanvasRenderer.DocumentSection>()

        sections.add(PdfCanvasRenderer.DocumentSection("Patient Identity & Metadata", listOf(
            "Name: ${patient.name}",
            "Patient ID: ${patient.id}",
            "Phone: ${patient.phone}",
            "Age / Gender: ${patient.age} / ${patient.gender}",
            "Medical History: ${patient.medicalHistory.ifBlank { "None recorded" }}"
        )))

        sections.add(PdfCanvasRenderer.DocumentSection("Executive Summary (${config.period.name})", listOf(
            "Total Period Billed: ${periodFinance.totalCharged.toInt()} EGP",
            "Total Period Paid: ${periodFinance.totalPaid.toInt()} EGP",
            "Cumulative Current Debt Balance: ${cumulativeFinance.debt.toInt()} EGP"
        )))

        treatmentCases.forEach { tCase ->
            val caseProcs = procedures.filter { it.caseId == tCase.id || it.procedureType == tCase.procedureType }
            val caseVisits = visits.filter { v -> caseProcs.any { it.visitId == v.id } }
            val caseLines = mutableListOf<String>()
            caseLines.add("Case: ${tCase.procedureType.name} (Tooth #${tCase.toothNumber ?: "General"}) [Status: ${tCase.status}]")

            if (caseVisits.isEmpty()) {
                caseLines.add("  - No sessions recorded for this case.")
            } else {
                caseVisits.forEachIndexed { idx, visit ->
                    val visitProcs = procedures.filter { it.visitId == visit.id }
                    val docName = displayDoctor(visitProcs.firstNotNullOfOrNull { it.doctorName.takeIf { d -> d.isNotBlank() } }, sessionManager.session.value)
                    caseLines.add("  Session ${idx + 1} — ${df.format(Date(visit.visitDate))}")
                    caseLines.add("    Chief Complaint: ${visit.complaint.ifBlank { "None" }}")
                    caseLines.add("    What was done: ${visitProcs.joinToString(", ") { "${it.procedureType.name} (Tooth #${it.toothNumber})" }.ifBlank { "Clinical encounter" }}")
                    caseLines.add("    Notes: ${visit.notes.ifBlank { "None" }}")
                    caseLines.add("    Treating Doctor: $docName")
                }
            }
            sections.add(PdfCanvasRenderer.DocumentSection("Treatment Story / Case", caseLines))
        }

        val linkedVisitIds = treatmentCases.flatMap { tCase -> procedures.filter { it.caseId == tCase.id || it.procedureType == tCase.procedureType }.map { it.visitId } }.toSet()
        val unlinkedVisits = visits.filter { !linkedVisitIds.contains(it.id) }
        if (unlinkedVisits.isNotEmpty()) {
            sections.add(PdfCanvasRenderer.DocumentSection("Independent Clinical Encounters", unlinkedVisits.mapIndexed { idx, visit ->
                val visitProcs = procedures.filter { it.visitId == visit.id }
                val docName = displayDoctor(visitProcs.firstNotNullOfOrNull { it.doctorName.takeIf { d -> d.isNotBlank() } }, sessionManager.session.value)
                val procSummary = visitProcs.joinToString(", ") { "${it.procedureType.name} (Tooth #${it.toothNumber})" }.ifBlank { "None" }
                "Encounter ${idx + 1} — ${df.format(Date(visit.visitDate))}\n  Chief Complaint: ${visit.complaint.ifBlank { "None" }}\n  Procedures: $procSummary\n  Notes: ${visit.notes.ifBlank { "None" }}\n  Treating Doctor: $docName"
            }))
        }

        sections.add(PdfCanvasRenderer.DocumentSection("Laboratory History (${labOrders.size})", labOrders.map {
            "Sent: ${if (it.sentDate <= 0L) "Not sent yet" else df.format(Date(it.sentDate))} | Work: ${it.workType} | Lab: ${it.labName} | Status: ${it.status}"
        }))

        val mediaList = db.mediaDao().getByPatientIdOnce(cid, patientId).filter { it.createdAt in start..end && !it.isDeleted }
        if (mediaList.isNotEmpty()) {
            sections.add(PdfCanvasRenderer.DocumentSection("Clinical Media References (${mediaList.size})", mediaList.map { m ->
                val typeStr = if (m.isXRay) "X-Ray" else "Clinical Photo"
                val toothStr = m.toothNumber?.let { " | Tooth #$it" } ?: ""
                "Date: ${df.format(Date(m.createdAt))} | Type: $typeStr | File: ${m.fileName}$toothStr"
            }))
        }

        sections.add(PdfCanvasRenderer.DocumentSection("Financial Transactions", ledgerEntries.map {
            "${df.format(Date(it.date))} - ${it.type.name}: ${it.amount.toInt()} EGP (${it.note.ifBlank { "No note" }})"
        }))

        sections.add(PdfCanvasRenderer.DocumentSection("Authentication & Sign-Off", listOf(
            "Exported By: ${sessionManager.session.value.actorName}",
            "Timestamp: ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH).format(Date())}",
            "Treating Doctor / Specialist Signature: ___________________________"
        )))

        val doc = renderer.renderComplexReport(
            title = "Complete Patient Report: ${patient.name}",
            subtitle = "Period: ${config.period.name}",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            sections = sections,
            headers = emptyList(),
            rows = emptyList()
        )

        val file = File(getReportsDir(), "Patient_Report_${patient.name.replace(" ", "_")}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    suspend fun exportSettlementPdf(snapshot: DailySettlementSnapshot, dateStr: String): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.REVENUE_VIEW) && !checkAccess(Capability.LEDGER_VIEW)) return@withContext null
        val cid = sessionManager.session.value.activeClinicId
        val settings = systemRepository.getSettingsOnce(cid)

        val renderer = PdfCanvasRenderer()
        val sections = mutableListOf(
            PdfCanvasRenderer.DocumentSection("Settlement Summary", listOf(
                "Production: ${snapshot.totalProduction.toInt()} EGP",
                "Collections: ${snapshot.totalCollections.toInt()} EGP",
                "Expenses: ${snapshot.totalExpenses.toInt()} EGP",
                "Net Income: ${snapshot.netIncome.toInt()} EGP",
                "Period Outstanding: ${snapshot.periodOutstanding.toInt()} EGP",
                "Lab Expenses: ${snapshot.laboratoryExpenses.toInt()} EGP",
                "Other Expenses: ${snapshot.otherExpenses.toInt()} EGP",
                "Total Discounts: ${snapshot.totalDiscounts.toInt()} EGP"
            ))
        )

        if (snapshot.adjustmentItems.isNotEmpty()) {
            val adjLines = snapshot.adjustmentItems.map { adj ->
                val (label, amtStr) = when (adj.type) {
                    "REFUND" -> "Cash refund" to "-${adj.amount.toInt()} EGP"
                    "REVERSAL" -> "Cancelled charge (no cash)" to "${adj.amount.toInt()} EGP"
                    else -> adj.type to "${adj.amount.toInt()} EGP"
                }
                "$label: ${adj.patientName} - $amtStr${if (adj.note.isNotBlank()) " (${adj.note})" else ""}"
            }
            sections.add(PdfCanvasRenderer.DocumentSection("Adjustments & Reconciliation", adjLines))
        }

        val headers = listOf(
            PdfCanvasRenderer.TableColumn("Patient", 150f),
            PdfCanvasRenderer.TableColumn("Procedure / Source", 250f),
            PdfCanvasRenderer.TableColumn("Amount", 100f)
        )
        val rows = snapshot.collectionItems.map { item ->
            listOf(item.patientName, "${item.procedureName} (${item.source.name})", "${item.amount.toInt()} EGP")
        }

        val doc = renderer.renderComplexReport(
            title = "Daily Financial Settlement & Reconciliation Report",
            subtitle = "Date: $dateStr",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            sections = sections,
            headers = headers,
            rows = rows
        )

        val file = File(getReportsDir(), "Settlement_${dateStr.replace(" ", "_")}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    suspend fun exportFinancialPdf(snapshot: FinancialAnalyticsSnapshot): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.REVENUE_VIEW)) return@withContext null
        val cid = sessionManager.session.value.activeClinicId
        val settings = systemRepository.getSettingsOnce(cid)
        val entries = db.ledgerDao().forClinicOnce(cid).filter { !it.isDeleted }
        val expenses = db.expenseDao().getAllOnce(cid).filter { !it.isDeleted }
        val debtors = db.ledgerDao().getDebtorsList(cid).first()

        val grossProduction = entries.filter { it.type == LedgerEntryType.CHARGE }.sumOf { it.amountP() } / 100.0
        val discounts = entries.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { it.amountP() } / 100.0
        val netProduction = grossProduction - discounts
        val collectionsRaw = entries.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amountP() } / 100.0
        val refunds = entries.filter { it.type == LedgerEntryType.REFUND }.sumOf { it.amountP() } / 100.0
        val collections = (collectionsRaw - refunds).coerceAtLeast(0.0)
        val reversals = entries.filter { it.type.name.contains("REV", true) || it.note.startsWith("REV_", true) }.sumOf { it.amountP() } / 100.0
        val labExpenses = expenses.filter { it.category.equals("Lab", true) || it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val generalExpenses = expenses.filter { !it.category.equals("Lab", true) && !it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val totalExpenses = labExpenses + generalExpenses
        val netIncome = collections - totalExpenses
        val periodOutstanding = maxOf(0.0, netProduction - collections)
        val currentPatientDebt = debtors.sumOf { it.remainingAmount }

        val walletIn = entries.filter { it.source == TransactionSource.WALLET || it.type == LedgerEntryType.WALLET_IN }.sumOf { it.amountP() } / 100.0
        val walletOut = entries.filter { it.type == LedgerEntryType.REFUND || it.type == LedgerEntryType.WALLET_OUT }.sumOf { it.amountP() } / 100.0
        val netWallet = walletIn - walletOut

        val renderer = PdfCanvasRenderer()
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH)
        val sections = mutableListOf<PdfCanvasRenderer.DocumentSection>()

        sections.add(PdfCanvasRenderer.DocumentSection("Section A — Monthly Financial Summary", listOf(
            "Gross Production: ${grossProduction.toInt()} EGP",
            "Total Discounts: ${discounts.toInt()} EGP",
            "Net Production: ${netProduction.toInt()} EGP",
            "Collections (Excl. Wallet): ${collections.toInt()} EGP",
            "Refunds: ${refunds.toInt()} EGP",
            "Reversals: ${reversals.toInt()} EGP",
            "Total Expenses: ${totalExpenses.toInt()} EGP",
            "  - Laboratory Expenses: ${labExpenses.toInt()} EGP",
            "  - General / Other Expenses: ${generalExpenses.toInt()} EGP",
            "Net Income (Collections - Expenses): ${netIncome.toInt()} EGP",
            "Period Outstanding: ${periodOutstanding.toInt()} EGP",
            "Current Patient Debt (Cumulative): ${currentPatientDebt.toInt()} EGP"
        )))

        val prodEntries = entries.filter { it.type == LedgerEntryType.CHARGE }.take(50)
        sections.add(PdfCanvasRenderer.DocumentSection("Section B — Production Details (${prodEntries.size} shown)", prodEntries.map {
            val pat = run { val p = db.patientDao().getByIdOnce(cid, it.patientId); p?.name ?: "Unknown" }
            "${df.format(Date(it.date))} | Patient: $pat | Amount: ${it.amount.toInt()} EGP | Note: ${it.note.ifBlank { "Charge" }}"
        }))

        val collEntries = entries.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.take(50)
        sections.add(PdfCanvasRenderer.DocumentSection("Section C — Collection Details (${collEntries.size} shown)", collEntries.map {
            val pat = run { val p = db.patientDao().getByIdOnce(cid, it.patientId); p?.name ?: "Unknown" }
            "${df.format(Date(it.date))} | Patient: $pat | Source: ${it.source.name} | Amount: ${it.amount.toInt()} EGP"
        }))

        val discEntries = entries.filter { it.type == LedgerEntryType.DISCOUNT }.take(50)
        sections.add(PdfCanvasRenderer.DocumentSection("Section D — Discounts History (${discEntries.size} shown)", discEntries.map {
            val pat = run { val p = db.patientDao().getByIdOnce(cid, it.patientId); p?.name ?: "Unknown" }
            "${df.format(Date(it.date))} | Patient: $pat | Amount: ${it.amount.toInt()} EGP | Desc: ${it.note.ifBlank { "Discount" }}"
        }))

        val refRevEntries = entries.filter { it.type == LedgerEntryType.REFUND || it.note.startsWith("REV_", true) }.take(30)
        sections.add(PdfCanvasRenderer.DocumentSection("Section E — Refunds & Reversals", refRevEntries.map {
            "${df.format(Date(it.date))} | Type: ${it.type.name} | Amount: ${it.amount.toInt()} EGP | Note: ${it.note}"
        }))

        sections.add(PdfCanvasRenderer.DocumentSection("Section F — Expenses Breakdown (${expenses.size})", expenses.map {
            "${df.format(Date(it.date))} | Category: ${it.category} | Amount: ${it.amount.toInt()} EGP | Desc: ${it.description.ifBlank { "Expense" }}"
        }))

        sections.add(PdfCanvasRenderer.DocumentSection("Section G — Patient Outstanding Debtors (${debtors.size})", debtors.take(30).map {
            "Patient: ${it.patientName ?: "Unknown"} | Remaining Debt: ${it.remainingAmount.toInt()} EGP"
        }))

        sections.add(PdfCanvasRenderer.DocumentSection("Section H — Financial Reconciliation", listOf(
            "Gross Production (${grossProduction.toInt()}) minus Discounts (${discounts.toInt()}) = Net Production (${netProduction.toInt()})",
            "Collections (${collections.toInt()}) minus Total Expenses (${totalExpenses.toInt()}) = Net Income (${netIncome.toInt()})",
            "Net Production (${netProduction.toInt()}) minus Collections (${collections.toInt()}) = Period Outstanding (${periodOutstanding.toInt()})"
        )))

        sections.add(PdfCanvasRenderer.DocumentSection("Section I — Wallet Activity (Independent)", listOf(
            "Wallet Deposits (In): ${walletIn.toInt()} EGP",
            "Wallet Usage (Out): ${walletOut.toInt()} EGP",
            "Net Wallet Movement: ${netWallet.toInt()} EGP"
        )))

        sections.add(PdfCanvasRenderer.DocumentSection("Authentication & Sign-Off", listOf(
            "Exported By: ${sessionManager.session.value.actorName}",
            "Timestamp: ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ENGLISH).format(Date())}",
            "Chief Accountant / Management Signature: ___________________________"
        )))

        val doc = renderer.renderComplexReport(
            title = "Accountant Detailed Monthly Financial Report",
            subtitle = "Comprehensive Financial Ledger & Reconciliation",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            sections = sections,
            headers = emptyList(),
            rows = emptyList()
        )

        val file = File(getReportsDir(), "Monthly_Financial_Report_${System.currentTimeMillis()}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    suspend fun exportFinancialCSV(snapshot: FinancialAnalyticsSnapshot): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.REVENUE_VIEW)) return@withContext null
        val cid = sessionManager.session.value.activeClinicId
        val entries = db.ledgerDao().forClinicOnce(cid).filter { !it.isDeleted && it.source != TransactionSource.WALLET }
        val expenses = db.expenseDao().getAllOnce(cid).filter { !it.isDeleted }

        val grossIncome = entries.filter { it.type == LedgerEntryType.CHARGE }.sumOf { it.amountP() } / 100.0
        val totalDiscounts = entries.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { it.amountP() } / 100.0
        val labExpenses = expenses.filter { it.category.equals("Lab", true) || it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val generalExpenses = expenses.filter { !it.category.equals("Lab", true) && !it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val collections = entries.filter { it.type == LedgerEntryType.PAYMENT }.sumOf { it.amountP() } / 100.0
        val netIncome = collections - (labExpenses + generalExpenses)

        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH)
        val sb = StringBuilder()

        sb.append("Financial Summary\n")
        sb.append("Gross Income,${grossIncome}\n")
        sb.append("Total Discounts,${totalDiscounts}\n")
        sb.append("Lab Expenses,${labExpenses}\n")
        sb.append("General Expenses,${generalExpenses}\n")
        sb.append("Net Income,${netIncome}\n\n")

        sb.append("Income Logs\n")
        sb.append("Date,Patient Name,Amount,Type\n")
        val incomeLogs = entries.filter { 
            it.type == LedgerEntryType.PAYMENT || 
            it.type == LedgerEntryType.REFUND || 
            it.type.name.contains("REV", true) || it.note.startsWith("REV_", true) 
        }.sortedBy { it.date }

        for (log in incomeLogs) {
            val patient = db.patientDao().getByIdOnce(cid, log.patientId)
            val pName = patient?.name ?: "Unknown"
            val typeStr = when {
                log.note.startsWith("REV_", true) -> "REVERSAL"
                else -> log.type.name
            }
            sb.append("${df.format(Date(log.date))},\"${pName}\",${log.amount},${typeStr}\n")
        }
        sb.append("\n")

        sb.append("Discounts History\n")
        sb.append("Date,Patient Name,Amount,Description\n")
        val discountLogs = entries.filter { it.type == LedgerEntryType.DISCOUNT }.sortedBy { it.date }
        for (disc in discountLogs) {
            val patient = db.patientDao().getByIdOnce(cid, disc.patientId)
            val pName = patient?.name ?: "Unknown"
            sb.append("${df.format(Date(disc.date))},\"${pName}\",${disc.amount},\"${disc.note.ifBlank { "Discount" }}\"\n")
        }

        val file = File(getReportsDir(), "Financial_Data_${System.currentTimeMillis()}.csv")
        try {
            file.writeText(sb.toString(), Charsets.UTF_8)
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        }
    }

    suspend fun exportExpensePdf(clinicId: String, start: Long, end: Long): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.EXPENSE_VIEW)) return@withContext null
        val settings = systemRepository.getSettingsOnce(clinicId)
        val expenses = db.expenseDao().getAllOnce(clinicId).filter { !it.isDeleted && it.date in start..end }.sortedByDescending { it.date }

        val labExpenses = expenses.filter { it.category.equals("Lab", true) || it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val otherExpenses = expenses.filter { !it.category.equals("Lab", true) && !it.category.equals("Laboratory", true) }.sumOf { it.amount }
        val totalExpenses = labExpenses + otherExpenses

        val renderer = PdfCanvasRenderer()
        val sections = listOf(
            PdfCanvasRenderer.DocumentSection("Expense Summary", listOf(
                "Total Expenses: ${totalExpenses.toInt()} EGP",
                "Laboratory Expenses: ${labExpenses.toInt()} EGP",
                "Other Expenses: ${otherExpenses.toInt()} EGP"
            ))
        )

        val headers = listOf(
            PdfCanvasRenderer.TableColumn("Date", 100f),
            PdfCanvasRenderer.TableColumn("Category", 120f),
            PdfCanvasRenderer.TableColumn("Description", 180f),
            PdfCanvasRenderer.TableColumn("Amount", 100f)
        )
        val df = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
        val rows = expenses.map { e ->
            listOf(df.format(Date(e.date)), e.category, e.description.ifBlank { "Expense" }, "${e.amount.toInt()} EGP")
        }

        val doc = renderer.renderComplexReport(
            title = "Expense Breakdown Report",
            subtitle = "Period Itemized Expenses",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            sections = sections,
            headers = headers,
            rows = rows
        )

        val file = File(getReportsDir(), "Expense_Report_${System.currentTimeMillis()}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    suspend fun exportDebtorsPdf(clinicId: String): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.REVENUE_VIEW)) return@withContext null
        val settings = systemRepository.getSettingsOnce(clinicId)
        val debtors = db.ledgerDao().getDebtorsList(clinicId).first().sortedByDescending { it.remainingAmount }
        val totalOutstanding = debtors.sumOf { it.remainingAmount }

        val renderer = PdfCanvasRenderer()
        val sections = listOf(
            PdfCanvasRenderer.DocumentSection("Debtors Summary", listOf(
                "Total Outstanding Debt: ${totalOutstanding.toInt()} EGP",
                "Total Debtor Patients: ${debtors.size}"
            ))
        )

        val headers = listOf(
            PdfCanvasRenderer.TableColumn("Patient Name", 250f),
            PdfCanvasRenderer.TableColumn("Remaining Balance", 250f)
        )
        val rows = debtors.map { d ->
            listOf(d.patientName ?: "Unknown", "${d.remainingAmount.toInt()} EGP")
        }

        val doc = renderer.renderComplexReport(
            title = "Patient Debtors Statement Report",
            subtitle = "Cumulative Current Debt Status",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            sections = sections,
            headers = headers,
            rows = rows
        )

        val file = File(getReportsDir(), "Patient_Debtors_${System.currentTimeMillis()}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    suspend fun exportLabPdf(clinicId: String, start: Long, end: Long): File? = withContext(Dispatchers.IO) {
        if (!checkAccess(Capability.LAB_ORDER_VIEW)) return@withContext null
        val settings = systemRepository.getSettingsOnce(clinicId)
        val labs = db.labOrderDao().allFlowForClinic(clinicId).first().filter { !it.isDeleted && it.sentDate in start..end }

        val renderer = PdfCanvasRenderer()
        val headers = listOf(
            PdfCanvasRenderer.TableColumn("Patient", 130f),
            PdfCanvasRenderer.TableColumn("Work Type", 140f),
            PdfCanvasRenderer.TableColumn("Lab", 110f),
            PdfCanvasRenderer.TableColumn("Shade / Teeth", 120f),
            PdfCanvasRenderer.TableColumn("Status", 100f)
        )
        val rows = labs.map { l ->
            listOf(l.patientName, l.workType, l.labName, "${l.shade} (${l.toothNumbers})", l.status)
        }

        val doc = renderer.renderSimpleReport(
            title = "Lab Orders Status Report",
            subtitle = "Period Orders: ${labs.size}",
            settings = settings,
            userName = sessionManager.session.value.actorName,
            headers = headers,
            rows = rows
        )

        val file = File(getReportsDir(), "Lab_Orders_${System.currentTimeMillis()}.pdf")
        try {
            doc.writeTo(FileOutputStream(file))
            doc.close()
            return@withContext file
        } catch (e: Exception) {
            e.printStackTrace()
            doc.close()
            return@withContext null
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            }
            context.startActivity(Intent.createChooser(intent, "Open Document").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Failed to open document", Toast.LENGTH_SHORT).show()
        }
    }
}
