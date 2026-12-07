package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ReportExporter
import com.aoclinic.system.isCashRefund
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class FinancialAnalyticsVm @Inject constructor(
    private val db: AppDatabase,
    private val authManager: AuthManager,
    val reportExporter: ReportExporter
) : ViewModel() {

    private val _timeRange = MutableStateFlow(StatisticsTimeRange.MONTH)
    val timeRange: StateFlow<StatisticsTimeRange> = _timeRange.asStateFlow()

    private val _customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val startDate = _customDateRange.map { it?.first }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val endDate = _customDateRange.map { it?.second }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _trendMetric = MutableStateFlow(AnalyticsTrendMetric.PRODUCTION)
    val trendMetric: StateFlow<AnalyticsTrendMetric> = _trendMetric.asStateFlow()

    val userProfile = authManager.userProfile

    val snapshot: StateFlow<FinancialAnalyticsSnapshot> = combine(
        _timeRange,
        _customDateRange,
        _trendMetric,
        userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged()
    ) { range, custom, metric, cid ->
        Triple(Pair(range, custom), metric, cid)
    }.flatMapLatest { (rangeAndCustom, metric, cid) ->
        val rangeVal = rangeAndCustom.first
        val customVal = rangeAndCustom.second
        if (cid.isBlank()) {
            return@flatMapLatest flowOf(FinancialAnalyticsSnapshot())
        }
        val (since, until) = computePeriodRange(rangeVal, customVal)
        val delta = until - since
        val prevSince = since - delta
        val prevUntil = since

        // Fully reactive combination of targeted Room DAO flows using typed data classes
        db.ledgerDao().getEntriesForPeriod(cid, since, until)
            .combine(db.expenseDao().getExpensesForPeriod(cid, since, until)) { entries, expenses -> Pair(entries, expenses) }
            .combine(db.toothRecordDao().getProcedureStats(cid, since, until)) { pair, procStats -> Triple(pair.first, pair.second, procStats) }
            .combine(db.ledgerDao().getTotalPatientDebt(cid)) { triple, totalDebt -> Quad(triple.first, triple.second, triple.third, totalDebt) }
            .combine(db.ledgerDao().getDebtorsList(cid)) { quad, debtorsList -> Quint(quad.first, quad.second, quad.third, quad.fourth, debtorsList) }
            .combine(db.ledgerDao().getStatSummary(cid, prevSince, prevUntil)) { quint, prevSummary -> Hex(quint.first, quint.second, quint.third, quint.fourth, quint.fifth, prevSummary) }
            .combine(db.expenseDao().getTotalExpensesFlow(cid, prevSince, prevUntil)) { hex, prevExpenses ->
                AnalyticsRawData(
                    entries = hex.first,
                    expenses = hex.second,
                    procStats = hex.third,
                    totalDebt = hex.fourth,
                    debtorsList = hex.fifth,
                    prevSummary = hex.sixth,
                    prevExpenses = prevExpenses ?: 0.0
                )
            }
            .map { raw ->
                val entries = raw.entries
                val expenses = raw.expenses
                val procStats = raw.procStats
                val totalDebt = raw.totalDebt
                val debtorsList = raw.debtorsList
                val prevSummary = raw.prevSummary
                val prevExpenses = raw.prevExpenses

                // 1. Production (CHARGE)
                val charges = entries.filter { it.type == LedgerEntryType.CHARGE && !it.isDeleted }
                val production = charges.sumOf { it.amountP() } / 100.0

                // 2. Collections (PAYMENT excluding WALLET minus REFUND)
                val payments = entries.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET && !it.isDeleted }
                val rawCollections = payments.sumOf { it.amountP() } / 100.0
                val refunds = entries.filter { it.isCashRefund() && !it.isDeleted }.sumOf { it.amountP() } / 100.0
                val collections = (rawCollections - refunds).coerceAtLeast(0.0)

                // 3. Discounts
                val discounts = entries.filter { it.type == LedgerEntryType.DISCOUNT && !it.isDeleted }.sumOf { it.amountP() } / 100.0

                // 4. Expenses
                val activeExpenses = expenses.filter { !it.isDeleted }
                val totalExpenses = activeExpenses.sumOf { it.amount }

                // 5. Net Income & Period Outstanding
                val netIncome = collections - totalExpenses
                val periodOutstanding = maxOf(0.0, production - discounts - collections)

                // Previous Period
                val prevProduction = prevSummary.totalCharges
                val prevCollections = prevSummary.totalPayments
                val prevDiscounts = prevSummary.totalDiscounts
                val prevNetIncome = prevCollections - prevExpenses

                // Source Breakdown
                val sourceBreakdownMap = payments.groupBy { it.source }
                    .mapValues { (_, list) -> list.sumOf { it.amountP() } / 100.0 }

                // Expense Categories
                val expenseCategoriesMap = activeExpenses.groupBy { it.category }
                    .mapValues { (_, list) -> list.sumOf { it.amount } }

                // Top Procedures with Average Charge
                val totalProcCount = procStats.sumOf { it.count }.coerceAtLeast(1)
                val topProcs = procStats.map { stat ->
                    ProcedureStat(
                        name = stat.name.lowercase().replace("_", " ").replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.ROOT) else c.toString() },
                        count = stat.count,
                        totalRevenue = stat.totalRevenue,
                        percentage = (stat.count.toFloat() / totalProcCount)
                    )
                }.sortedByDescending { it.count }.take(5)

                // Wallet Activity from entries
                val walletEntries = entries.filter { it.source == TransactionSource.WALLET || it.type == LedgerEntryType.WALLET_IN || it.type == LedgerEntryType.WALLET_OUT }
                val walletIn = walletEntries.filter { it.type == LedgerEntryType.PAYMENT || it.type == LedgerEntryType.WALLET_IN }.sumOf { it.amountP() } / 100.0
                val walletOut = walletEntries.filter { it.type == LedgerEntryType.REFUND || it.type == LedgerEntryType.WALLET_OUT }.sumOf { it.amountP() } / 100.0
                val netWalletMovement = walletIn - walletOut

                // Trend Buckets Generation
                val dfBucket = when(rangeVal) {
                    StatisticsTimeRange.DAY, StatisticsTimeRange.WEEK -> SimpleDateFormat("dd/MM", Locale.ENGLISH)
                    StatisticsTimeRange.MONTH -> SimpleDateFormat("dd/MM", Locale.ENGLISH)
                    StatisticsTimeRange.YEAR -> SimpleDateFormat("MMM", Locale.ENGLISH)
                }

                fun bucketEntries(m: AnalyticsTrendMetric): List<Pair<String, Double>> {
                    val calendar = Calendar.getInstance()
                    return when(m) {
                        AnalyticsTrendMetric.PRODUCTION -> {
                            charges.groupBy { 
                                calendar.timeInMillis = it.date
                                dfBucket.format(calendar.time)
                            }.map { (bucket, list) -> bucket to list.sumOf { it.amountP() } / 100.0 }
                        }
                        AnalyticsTrendMetric.COLLECTIONS -> {
                            payments.groupBy { 
                                calendar.timeInMillis = it.date
                                dfBucket.format(calendar.time)
                            }.map { (bucket, list) -> bucket to list.sumOf { it.amountP() } / 100.0 }
                        }
                        AnalyticsTrendMetric.EXPENSES -> {
                            activeExpenses.groupBy { 
                                calendar.timeInMillis = it.date
                                dfBucket.format(calendar.time)
                            }.map { (bucket, list) -> bucket to list.sumOf { it.amount } }
                        }
                        AnalyticsTrendMetric.NET_INCOME -> {
                            val pMap = payments.groupBy { calendar.timeInMillis = it.date; dfBucket.format(calendar.time) }
                            val eMap = activeExpenses.groupBy { calendar.timeInMillis = it.date; dfBucket.format(calendar.time) }
                            val allKeys = (pMap.keys + eMap.keys).distinct()
                            allKeys.map { key ->
                                val coll = pMap[key]?.sumOf { it.amountP() }?.div(100.0) ?: 0.0
                                val exp = eMap[key]?.sumOf { it.amount } ?: 0.0
                                key to (coll - exp)
                            }
                        }
                    }.sortedBy { it.first }
                }

                val trendBuckets = bucketEntries(metric)

                val discountEntries = entries.filter { it.type == LedgerEntryType.DISCOUNT && !it.isDeleted }
                val discountTrendBuckets = discountEntries.groupBy { 
                    val cal = Calendar.getInstance().apply { timeInMillis = it.date }
                    dfBucket.format(cal.time)
                }.map { (bucket, list) -> bucket to list.sumOf { it.amountP() } / 100.0 }.sortedBy { it.first }

                // 7 Fact-Based Financial Signals
                val signals = mutableListOf<String>()
                if (production > prevProduction) signals.add("Production increased compared with the previous equivalent period.")
                else if (production < prevProduction) signals.add("Production decreased compared with the previous equivalent period.")
                else signals.add("Production remained stable compared with the previous equivalent period.")

                if (collections > prevCollections) signals.add("Collections increased compared with the previous equivalent period.")
                else if (collections < prevCollections) signals.add("Collections decreased compared with the previous equivalent period.")
                else signals.add("Collections remained stable compared with the previous equivalent period.")

                if (totalExpenses > prevExpenses) signals.add("Expenses increased compared with the previous equivalent period.")
                else if (totalExpenses < prevExpenses) signals.add("Expenses decreased compared with the previous equivalent period.")

                if (netIncome >= 0) signals.add("Net Income is positive for this period.")
                else signals.add("Net Income is negative for this period.")

                val prevOutstanding = maxOf(0.0, prevProduction - prevDiscounts - prevCollections)
                if (periodOutstanding > prevOutstanding) signals.add("Period Outstanding increased compared with the previous period.")
                else if (periodOutstanding < prevOutstanding) signals.add("Period Outstanding decreased compared with the previous period.")

                val largestExpense = expenseCategoriesMap.maxByOrNull { it.value }
                if (largestExpense != null) {
                    signals.add("Largest Expense Category: ${largestExpense.key} (${largestExpense.value.toInt()} EGP).")
                }

                val largestProc = topProcs.maxByOrNull { it.totalRevenue }
                if (largestProc != null) {
                    signals.add("Largest Production Category: ${largestProc.name} (${largestProc.totalRevenue.toInt()} EGP).")
                }

                FinancialAnalyticsSnapshot(
                    isLoading = false,
                    timeRange = rangeVal,
                    production = production,
                    collections = collections,
                    expenses = totalExpenses,
                    netIncome = netIncome,
                    discounts = discounts,
                    periodOutstanding = periodOutstanding,
                    currentPatientDebt = totalDebt,
                    activeDebtorsCount = debtorsList.size,
                    averagePatientDebt = if (debtorsList.isNotEmpty()) totalDebt / debtorsList.size else 0.0,
                    prevProduction = prevProduction,
                    prevCollections = prevCollections,
                    prevExpenses = prevExpenses,
                    prevNetIncome = prevNetIncome,
                    prevDiscounts = prevDiscounts,
                    sourceBreakdown = sourceBreakdownMap,
                    expenseCategories = expenseCategoriesMap,
                    topProcedures = topProcs,
                    walletIn = walletIn,
                    walletOut = walletOut,
                    netWalletMovement = netWalletMovement,
                    currentWalletBalance = netWalletMovement,
                    financialTrendBuckets = trendBuckets,
                    discountTrendBuckets = discountTrendBuckets,
                    trendMetric = metric,
                    signals = signals
                )
            }
    }.flowOn(Dispatchers.Default)
     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialAnalyticsSnapshot(isLoading = true))

    private fun computePeriodRange(range: StatisticsTimeRange, custom: Pair<Long, Long>?): Pair<Long, Long> {
        if (custom != null) return custom
        val since = when(range) {
            StatisticsTimeRange.DAY -> getStartOfToday()
            StatisticsTimeRange.WEEK -> getStartOfWeek()
            StatisticsTimeRange.MONTH -> getStartOfMonth()
            StatisticsTimeRange.YEAR -> getStartOfYear()
        }
        val until = System.currentTimeMillis()
        return since to until
    }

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

    fun setCustomRange(start: Long, end: Long) {
        _customDateRange.value = start to end
    }

    fun setTrendMetric(metric: AnalyticsTrendMetric) {
        _trendMetric.value = metric
    }

    fun moveToPreviousPeriod() {
        val (since, until) = computePeriodRange(_timeRange.value, _customDateRange.value)
        val delta = until - since
        _customDateRange.value = (since - delta) to since
    }

    fun moveToNextPeriod() {
        val (since, until) = computePeriodRange(_timeRange.value, _customDateRange.value)
        val delta = until - since
        _customDateRange.value = until to (until + delta)
    }

    fun onExportReport() {
        reportExporter.exportMonthlyFinancialReport(
            ClinicStats(
                selectedPeriodGrossIncome = snapshot.value.production,
                totalCollections = snapshot.value.collections,
                selectedPeriodNetIncome = snapshot.value.netIncome,
                totalPatientDebt = snapshot.value.currentPatientDebt,
                totalLabExpenses = snapshot.value.expenseCategories["Laboratory"] ?: 0.0,
                totalGeneralExpenses = snapshot.value.expenses - (snapshot.value.expenseCategories["Laboratory"] ?: 0.0),
                totalCombinedExpenses = snapshot.value.expenses,
                totalDiscounts = snapshot.value.discounts,
                topProcedures = snapshot.value.topProcedures
            ),
            startDate.value,
            endDate.value
        )
    }

    fun onExportCSV() {
        reportExporter.exportFinancialDataToCSV(
            ClinicStats(
                selectedPeriodGrossIncome = snapshot.value.production,
                totalCollections = snapshot.value.collections,
                selectedPeriodNetIncome = snapshot.value.netIncome,
                totalPatientDebt = snapshot.value.currentPatientDebt,
                totalLabExpenses = snapshot.value.expenseCategories["Laboratory"] ?: 0.0,
                totalGeneralExpenses = snapshot.value.expenses - (snapshot.value.expenseCategories["Laboratory"] ?: 0.0),
                totalCombinedExpenses = snapshot.value.expenses,
                totalDiscounts = snapshot.value.discounts,
                topProcedures = snapshot.value.topProcedures
            )
        )
    }
}

data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
data class Hex<A, B, C, D, E, F>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E, val sixth: F)

data class AnalyticsRawData(
    val entries: List<LedgerEntry>,
    val expenses: List<ExpenseEntity>,
    val procStats: List<ProcedureStat>,
    val totalDebt: Double,
    val debtorsList: List<DebtorEntryDto>,
    val prevSummary: StatSummaryDto,
    val prevExpenses: Double
)
