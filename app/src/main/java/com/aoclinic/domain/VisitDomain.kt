package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
data class Visit(
    val id: String,
    val patientId: String,
    val clinicId: String,
    val objectiveId: String? = null,
    val groupId: String? = null,
    val patientName: String = "",
    val visitDate: Long,
    val complaint: String = "",
    val notes: String = "",
    val treatmentPlan: String = "",
    val prescription: String = "",
    val status: EncounterStatus = EncounterStatus.OPEN,
    val attendingProviderId: String? = null,
    val isClosed: Boolean = false,
    val sourceLegacyId: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val appointmentId: String? get() = objectiveId
}
