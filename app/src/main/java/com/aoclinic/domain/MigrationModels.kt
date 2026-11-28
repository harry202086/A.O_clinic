package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
data class MigrationResult(
    val patientId: String,
    val success: Boolean,
    val issuesFound: List<String> = emptyList()
)

@Serializable
data class MigrationAuditReport(
    val orphanCount: Int,
    val duplicateMigrationCount: Int,
    val invalidObjectiveCount: Int = 0,
    val status: String
)
