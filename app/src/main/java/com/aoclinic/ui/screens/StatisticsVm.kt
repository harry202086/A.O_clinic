package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.ReportExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.util.*
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsVm @Inject constructor(
    private val db: AppDatabase,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    val reportExporter: ReportExporter
) : ViewModel() {

    private val _timeRange = MutableStateFlow(StatisticsTimeRange.MONTH)
    val timeRange: StateFlow<StatisticsTimeRange> = _timeRange.asStateFlow()

    private val _customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val startDate = _customDateRange.map { it?.first }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val endDate = _customDateRange.map { it?.second }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val userProfile = authManager.userProfile

    val stats: StateFlow<ClinicStats> = combine(
        _timeRange,
        _customDateRange,
        userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged()
    ) { range, custom, cid ->
        Triple(range, custom, cid)
    }.flatMapLatest { (range, custom, cid) ->
        if (cid.isBlank()) {
            return@flatMapLatest flowOf(ClinicStats())
        }
        val since = custom?.first ?: when(range) {
            StatisticsTimeRange.DAY -> getStartOfToday()
            StatisticsTimeRange.WEEK -> getStartOfWeek()
            StatisticsTimeRange.MONTH -> getStartOfMonth()
            StatisticsTimeRange.YEAR -> getStartOfYear()
        }
        val until = custom?.second
        
        val today = getStartOfToday()
        val yesterday = today - 86400000L

        combine(
            db.ledgerDao().getStatSummary(cid, since, until),
            db.ledgerDao().getSourceBreakdown(cid, since, until),
            db.ledgerDao().getTotalPatientDebt(cid),
            db.ledgerDao().getDetailedIncome(cid, since, until),
            db.ledgerDao().getDetailedDiscounts(cid, since, until),
            db.ledgerDao().getDebtorsList(cid),
            db.ledgerDao().getDailyProductionTrend(cid, since, until),
            db.toothRecordDao().getProcedureStats(cid, since, until),
            authManager.userProfile
                .map { it?.clinicId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { clinicId ->
                    if (clinicId.isBlank()) flowOf(0)
                    else db.patientDao().countNewPatients(clinicId, since, until)
                },
            authManager.userProfile
                .map { it?.clinicId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { clinicId ->
                    if (clinicId.isBlank()) flowOf(0)
                    else db.visitDao().countVisits(clinicId, since, until)
                },
            db.expenseDao().getTotalExpensesFlow(cid, since, until),
            flow {
                val todaySummary = db.ledgerDao().getStatSummaryOnce(cid, today, today + 86400000L)
                val yesterdaySummary = db.ledgerDao().getStatSummaryOnce(cid, yesterday, today)
                emit(todaySummary.totalCharges to yesterdaySummary.totalCharges)
            }
        ) { flows ->
            val summary = flows[0] as StatSummaryDto
            val sourceBreakdownDto = flows[1] as List<SourceBreakdownDto>
            val totalDebt = flows[2] as Double
            val incomeEntries = flows[3] as List<IncomeEntryDto>
            val discountEntries = flows[4] as List<DiscountEntryDto>
            val debtorsDto = flows[5] as List<DebtorEntryDto>
            val trendDto = flows[6] as List<DailyTrendDto>
            val procStats = flows[7] as List<ProcedureStat>
            val newPatientsCount = flows[8] as Int
            val visitsCount = flows[9] as Int
            val generalExpenses = flows[10] as? Double ?: 0.0
            val (todayProd, yesterdayProd) = flows[11] as Pair<Double, Double>

            val totalProcCount = procStats.sumOf { it.count }.coerceAtLeast(1)

            ClinicStats(
                selectedPeriodGrossIncome = summary.totalCharges,
                totalCollections = summary.totalPayments,
                selectedPeriodNetIncome = summary.totalPayments - generalExpenses,
                todayIncome = todayProd,
                yesterdayIncome = yesterdayProd,
                totalPatientDebt = totalDebt,
                totalPatients = newPatientsCount,
                totalVisits = visitsCount,
                totalLabExpenses = summary.totalLabFees,
                totalGeneralExpenses = generalExpenses,
                totalCombinedExpenses = generalExpenses,
                totalDiscounts = summary.totalDiscounts,
                discountList = discountEntries.map { DiscountEntry(it.date, it.patientName ?: "Unknown", it.amount, it.note) },
                detailedIncomeList = incomeEntries.map { IncomeEntry(it.date, it.patientName ?: "Unknown", it.amount, it.type, it.id) },
                debtorsList = debtorsDto.map { DebtorEntry(it.patientId, it.patientName ?: "Unknown", it.remainingAmount, it.firstVisit) },
                doctorShares = emptyList(),
                sourceBreakdown = sourceBreakdownDto.associate { it.source to it.total },
                monthlyTrend = trendDto.map { Triple("${it.day}/${it.month}", it.amount, 0.0) }.takeLast(7),
                topProcedures = procStats.map { stat ->
                    ProcedureStat(
                        name = stat.name.lowercase().replace("_", " ").replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.ROOT) else c.toString() },
                        count = stat.count,
                        totalRevenue = stat.totalRevenue,
                        percentage = (stat.count.toFloat() / totalProcCount)
                    )
                }.sortedByDescending { it.count }.take(5)
            )
        }
    }.flowOn(Dispatchers.Default)
     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ClinicStats(isLoading = true))

    private fun getStartOfToday() = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun getStartOfWeek() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
    }.timeInMillis

    private fun getStartOfMonth() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    private fun getStartOfYear() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    fun setRange(range: StatisticsTimeRange) {
        _timeRange.value = range
        _customDateRange.value = null
    }

    fun setRange(start: Long?, end: Long?) {
        if (start == null || end == null) {
            _customDateRange.value = null
        } else {
            _customDateRange.value = start to end
        }
    }

    fun setCustomRange(start: Long, end: Long) {
        _customDateRange.value = start to end
    }

    fun onExportReport() {
        reportExporter.exportMonthlyFinancialReport(stats.value, startDate.value, endDate.value)
    }

    fun onExportCSV() {
        reportExporter.exportFinancialDataToCSV(stats.value)
    }
}
