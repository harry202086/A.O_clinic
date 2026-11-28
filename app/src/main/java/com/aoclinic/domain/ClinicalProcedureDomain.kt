package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
data class ClinicalProcedure(
    val id: String,
    val visitId: String,
    val patientId: String = "",
    val toothNumber: Int,
    val procedureType: ProcedureType,
    val specialty: SpecialtyType,
    val lifecycle: ProcedureLifecycle,
    val status: RecordStatus,
    val details: ProcedureDetails,
    val sessions: List<TreatmentSession> = emptyList(),
    val canals: List<Canal> = emptyList(),
    val cost: Double = 0.0,
    val discount: Double = 0.0,
    val refund: Double = 0.0,
    val totalCost: Double = 0.0,
    val amountPaid: Double = 0.0,
    val doctorId: String = "",
    val doctorName: String = "",
    val doctorShareAmount: Double = 0.0,
    val symptomsJson: String = "{}",
    val snapshotPrice: Double = 0.0,
    val snapshotVariant: String = "DEFAULT",
    val isClosed: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val sourceLegacyId: String? = null,
    val metadata: Map<String, String> = emptyMap()
)

@Serializable
data class Canal(
    val id: String,
    val sessionId: String,
    val name: String,
    val workingLengthMm: String?,
    val obturated: Boolean
)

@Serializable
data class MigrationAnomalyLog(
    val id: String = com.aoclinic.system.IdGenerator.generate("ANOM_"),
    val legacyRecordId: String,
    val sourceField: String,
    val sourceValue: String,
    val anomalyType: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)
