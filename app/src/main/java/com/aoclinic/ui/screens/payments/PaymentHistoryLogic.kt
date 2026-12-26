package com.aoclinic.ui.screens.payments

import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.repo.AuditActions

data class PaymentRow(
    val id: String,
    val amount: Double,
    val date: Long,
    val note: String,
    val takenBy: String?
)

data class PaymentSummary(
    val count: Int,
    val total: Double,
    val largest: Double
)

fun mapPaymentRows(entries: List<LedgerEntry>, audit: List<AuditLogEntity>): List<PaymentRow> {
    val auditMap = audit
        .filter { it.action == AuditActions.RECORD_PAYMENT }
        .associateBy { it.entityId }

    return entries
        .filter { it.type == LedgerEntryType.PAYMENT && !it.isDeleted }
        .sortedByDescending { it.date }
        .map { entry ->
            val key = "PAY_${entry.id}"
            val log = auditMap[key] ?: auditMap[entry.id]
            val name = log?.doctorName?.takeIf { it.isNotBlank() }
            PaymentRow(
                id = entry.id,
                amount = entry.amount,
                date = entry.date,
                note = entry.note,
                takenBy = name
            )
        }
}

fun summarizePayments(rows: List<PaymentRow>): PaymentSummary {
    if (rows.isEmpty()) {
        return PaymentSummary(count = 0, total = 0.0, largest = 0.0)
    }
    return PaymentSummary(
        count = rows.size,
        total = rows.sumOf { it.amount },
        largest = rows.maxOf { it.amount }
    )
}
