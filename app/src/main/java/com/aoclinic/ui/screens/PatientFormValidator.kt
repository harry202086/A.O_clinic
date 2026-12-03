package com.aoclinic.ui.screens

import com.aoclinic.system.AOValidator

data class PatientFormValidationResult(
    val isValid: Boolean,
    val nameError: String? = null,
    val ageError: String? = null,
    val phoneError: String? = null,
    val addressError: String? = null
)

fun validatePatientForm(
    name: String,
    age: String,
    phone: String,
    address: String
): PatientFormValidationResult {
    val nameErr = if (name.isBlank()) "Name is required" else null
    val ageErr = if (age.isBlank()) "Age is required" else null
    val phoneRes = AOValidator.validatePhone(phone)
    val phoneErr = if (phone.isBlank() || !phoneRes.isValid) phoneRes.errorMessage ?: "Invalid phone" else null
    val addressErr = if (address.isBlank()) "Address is required" else null

    val isValid = nameErr == null && ageErr == null && phoneErr == null && addressErr == null
    return PatientFormValidationResult(
        isValid = isValid,
        nameError = nameErr,
        ageError = ageErr,
        phoneError = phoneErr,
        addressError = addressErr
    )
}
