package com.aoclinic.system

import com.aoclinic.ui.theme.GlobalStrings as L

object AOValidator {

    /**
     * Validates Egyptian phone numbers.
     * Starts with 01, total 11 digits.
     */
    fun validatePhone(phone: String): ValidationResult {
        val digits = phone.filter { it.isDigit() }
        return when {
            digits.isEmpty() -> ValidationResult.Error(L.phone_required)
            digits.length != 11 || !digits.startsWith("01") -> ValidationResult.Error(L.invalid_phone_format)
            else -> ValidationResult.Success
        }
    }

    /**
     * Validates patient name (minimum 3 characters).
     */
    fun validateName(name: String): ValidationResult {
        return when {
            name.isBlank() -> ValidationResult.Error(L.name_required)
            name.trim().length < 3 -> ValidationResult.Error(L.name_too_short)
            else -> ValidationResult.Success
        }
    }

    /**
     * Validates numeric input for amounts/wallets.
     */
    fun validateAmount(amountStr: String): ValidationResult {
        val amount = amountStr.toDoubleOrNull()
        return when {
            amountStr.isBlank() -> ValidationResult.Error(L.amount_required)
            amount == null -> ValidationResult.Error(L.invalid_amount)
            amount < 0 -> ValidationResult.Error(L.amount_negative)
            else -> ValidationResult.Success
        }
    }
}

sealed class ValidationResult {
    object Success : ValidationResult()
    data class Error(val message: String) : ValidationResult()

    val isValid: Boolean get() = this is Success
    val errorMessage: String? get() = (this as? Error)?.message
}
