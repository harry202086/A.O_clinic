package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class TreatmentPlanStatus {
    DRAFT, PRESENTED, ACCEPTED, IN_PROGRESS, COMPLETED, DECLINED, CANCELLED, EXPIRED
}

@Serializable
enum class SelectionPolicy {
    MUTUALLY_EXCLUSIVE
}

@Serializable
enum class PlannedTreatmentStatus {
    PLANNED, READY, EXECUTED, DECLINED, CANCELLED, SUPERSEDED
}




