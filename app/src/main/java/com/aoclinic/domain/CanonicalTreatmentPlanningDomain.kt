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

@Serializable
enum class MigrationMappingStatus {
    MAPPED, AMBIGUOUS, UNMAPPED
}

@Serializable
data class MigrationLineage(
    val sourceEntityType: String? = null,
    val sourceEntityId: String? = null,
    val sourceVersion: Long? = null,
    val migrationRunId: String? = null,
    val mappingStatus: MigrationMappingStatus = MigrationMappingStatus.UNMAPPED
)


