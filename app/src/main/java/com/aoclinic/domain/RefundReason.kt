package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class RefundReason {
    TREATMENT_CANCELLED,
    OTHER_REASON
}
