package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class LedgerEntryTypeDomain {
    CHARGE,
    PAYMENT,
    DISCOUNT,
    REFUND,
    REVERSAL,
    ADJUSTMENT
}

@Serializable
data class LedgerEntryDomain(
    val entryId: String,
    val operationId: String,
    val patientId: String,
    val visitId: String? = null,
    val procedureId: String? = null,
    val amount: Double,
    val type: LedgerEntryTypeDomain,
    val timestamp: Long,
    val correlationId: String? = null,
    val note: String = "",
    val metadata: Map<String, String> = emptyMap()
)
