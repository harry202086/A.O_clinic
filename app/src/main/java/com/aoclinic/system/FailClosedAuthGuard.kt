package com.aoclinic.system

object FailClosedAuthGuard {
    fun requireValidClinicId(clinicId: String?): String {
        if (clinicId.isNullOrBlank() || clinicId == "DEFAULT_CLINIC") {
            throw IllegalStateException("FAIL-CLOSED CLINIC IDENTITY ERROR: Invalid or default clinicId '$clinicId' is strictly prohibited in production and financial/clinical engines.")
        }
        return clinicId
    }
}
