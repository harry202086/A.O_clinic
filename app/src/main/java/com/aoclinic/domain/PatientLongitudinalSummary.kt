package com.aoclinic.domain

import com.aoclinic.data.db.*

data class PatientLongitudinalSummary(
    val allergies: List<PatientAllergyEntity> = emptyList(),
    val medications: List<PatientMedicationEntity> = emptyList(),
    val conditions: List<PatientConditionEntity> = emptyList(),
    val risks: List<PatientRiskEntity> = emptyList(),
    val surgicalHistories: List<PatientSurgicalHistoryEntity> = emptyList()
)
