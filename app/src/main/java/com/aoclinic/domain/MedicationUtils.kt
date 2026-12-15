package com.aoclinic.domain

import com.aoclinic.data.db.PatientMedicationEntity

/**
 * Clinical display considers ACTIVE or ON_HOLD as current across screens and cards,
 * whereas risk evaluation rules filter strictly to ACTIVE status.
 */
fun isMedicationCurrent(med: PatientMedicationEntity): Boolean {
    return med.status == "ACTIVE" || med.status == "ON_HOLD"
}
