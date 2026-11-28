package com.aoclinic.domain

import com.aoclinic.data.db.TransactionSource

data class FinancialAnalyticsSnapshot(
    val isLoading: Boolean = false,
    val error: String? = null,
    val timeRange: StatisticsTimeRange = StatisticsTimeRange.MONTH,
    // Current period metrics
    val production: Double = 0.0,
    val collections: Double = 0.0,
    val expenses: Double = 0.0,
    val netIncome: Double = 0.0,
    val discounts: Double = 0.0,
    val periodOutstanding: Double = 0.0,
    val currentPatientDebt: Double = 0.0,
    val activeDebtorsCount: Int = 0,
    val averagePatientDebt: Double = 0.0,
    // Previous period metrics for comparison
    val prevProduction: Double = 0.0,
    val prevCollections: Double = 0.0,
    val prevExpenses: Double = 0.0,
    val prevNetIncome: Double = 0.0,
    val prevDiscounts: Double = 0.0,
    // Breakdowns
    val sourceBreakdown: Map<TransactionSource, Double> = emptyMap(),
    val expenseCategories: Map<String, Double> = emptyMap(),
    val topProcedures: List<ProcedureStat> = emptyList(),
    val walletIn: Double = 0.0,
    val walletOut: Double = 0.0,
    val netWalletMovement: Double = 0.0,
    val currentWalletBalance: Double = 0.0,
    val financialTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val discountTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val trendMetric: AnalyticsTrendMetric = AnalyticsTrendMetric.PRODUCTION,
    val signals: List<String> = emptyList()
)

enum class StatisticsTimeRange { DAY, WEEK, MONTH, YEAR }
enum class AnalyticsTrendMetric { PRODUCTION, COLLECTIONS, EXPENSES, NET_INCOME }
