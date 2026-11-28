package com.aoclinic.data.db

import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.TreatmentCaseStatus
import com.aoclinic.domain.TreatmentRecommendationStatus

data class StatSummaryDto(
    val totalCharges: Double,
    val totalPayments: Double,
    val totalDiscounts: Double,
    val totalLabFees: Double,
    val totalRefunds: Double = 0.0
)



data class SourceBreakdownDto(
    val source: TransactionSource,
    val total: Double
)

data class ProcedureStatDto(
    val procedureType: ProcedureType,
    val count: Int,
    val totalRevenue: Double
)

data class IncomeEntryDto(
    val date: Long,
    val patientName: String?,
    val amount: Double,
    val type: String,
    val id: String
)

data class DiscountEntryDto(
    val date: Long,
    val patientName: String?,
    val amount: Double,
    val note: String
)

data class DebtorEntryDto(
    val patientId: String,
    val patientName: String?,
    val remainingAmount: Double,
    val firstVisit: Long
)

data class DailyTrendDto(
    val day: Int,
    val month: Int,
    val amount: Double
)

data class ExpenseCategoryStatDto(
    val category: String,
    val totalAmount: Double
)

data class WalletSummaryDto(
    val totalIn: Double?,
    val totalOut: Double?
)

data class ToothCountDto(
    val toothNumber: Int,
    val count: Int
)

data class CaseStatusCountDto(
    val status: TreatmentCaseStatus,
    val count: Int
)

data class RecStatusCountDto(
    val status: TreatmentRecommendationStatus,
    val count: Int
)

data class LabStatusCountDto(
    val status: String,
    val count: Int
)

data class PatientToothActivityDto(
    val patientId: String,
    val toothNumber: Int
)
