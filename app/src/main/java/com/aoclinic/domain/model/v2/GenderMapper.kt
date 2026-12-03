package com.aoclinic.domain.model.v2

fun genderFromStored(value: String?): PatientGender {
    if (value.isNullOrBlank()) return PatientGender.MALE
    val trimmed = value.trim()
    return when (trimmed.lowercase()) {
        "female", "أنثى", "انثى" -> PatientGender.FEMALE
        else -> PatientGender.MALE
    }
}
