package com.aoclinic.ui.nav

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val CREATE_PIN = "create_pin"
    const val DASHBOARD = "dashboard" 
    const val ASSISTANT_DASHBOARD = "assistant_dashboard"
    const val APPOINTMENT_HUB = "appointment_hub"
    const val ASSISTANT_APPOINTMENTS = APPOINTMENT_HUB
    const val ALL_APPOINTMENTS = APPOINTMENT_HUB
    const val TODAY_SCHEDULE = APPOINTMENT_HUB
    const val CALENDAR = APPOINTMENT_HUB
    const val DAILY_SETTLEMENT = "daily_settlement" 
    const val PATIENTS = "patients"
    const val ADD_PATIENT = "add_patient"
    fun addPatient(phone: String = "", address: String = ""): String {
        return "add_patient?phone=$phone&address=$address"
    }
    const val EDIT_PATIENT = "edit_patient"
    const val PATIENT_PROFILE = "patient_profile"
    const val MEDICAL_HISTORY = "medical_history"
    fun medicalHistory(patientId: String): String = "$MEDICAL_HISTORY/$patientId"
    const val CHART = "chart"
    const val PROCEDURE_WORKSPACE = "procedure_workspace"
    const val SETTINGS = "settings"
    const val CHANGE_PIN = "change_pin"
    const val SETTINGS_CLINIC = "settings_clinic"
    const val SETTINGS_BACKUP = "settings_backup"
    const val FINANCIAL_CENTER = "financial_center"
    const val STATISTICS = FINANCIAL_CENTER
    const val CLINICAL_ANALYTICS = "clinical_analytics"
    const val GALLERY = "gallery"
    const val PATIENT_GALLERY_FULL = GALLERY
    const val LAB_ORDERS = "lab_orders"
    const val ADD_ASSISTANT = "add_assistant"
    const val MANAGE_DOCTORS = "manage_doctors"
    const val MANAGE_CLINICS = "manage_clinics"
    const val EDIT_PROFILE = "edit_profile"
    const val DOCTOR_REVENUE_DETAILS = "doctor_revenue_details"
    const val EXPENSES = "expenses"
    const val PATIENT_PAYMENTS = "patient_payments"
    fun patientPayments(patientId: String): String = "$PATIENT_PAYMENTS/$patientId"
    const val PATIENT_FINANCE_FULL = "patient_finance_full"
    const val AUDIT_LOGS = "audit_logs"
    const val PRICE_LIST = "price_list"
    const val DEBT_DETAILS = "debt_details"
    const val SYNC_REVIEW = "sync_review"
    const val SYNC_HEALTH = "sync_health"
    const val ARCHIVED_PATIENTS = "archived_patients"
    const val MORE = "more"
    const val PRESCRIPTION = "prescription"

    val NO_VISIT_SENTINELS = setOf("", "none", "current")

    fun isSyntheticVisitId(visitId: String?): Boolean {
        return visitId.isNullOrBlank() || visitId.trim().lowercase() in NO_VISIT_SENTINELS
    }

    fun prescription(patientId: String, visitId: String = "current", recordId: String? = null): String {
        var path = "$PRESCRIPTION/$patientId?visitId=$visitId"
        if (!recordId.isNullOrBlank()) path += "&recordId=$recordId"
        return path
    }

    fun procedureWorkspace(visitId: String, tooth: Int, type: String, units: String = "none", patientId: String? = null, appointmentId: String? = null, recordId: String? = null, contextId: String? = null): String {
        var path = "$PROCEDURE_WORKSPACE/$visitId/$tooth/$type?units=$units"
        if (!patientId.isNullOrBlank()) path += "&patientId=$patientId"
        if (!appointmentId.isNullOrBlank()) path += "&appointmentId=$appointmentId"
        if (!recordId.isNullOrBlank()) path += "&recordId=$recordId"
        if (!contextId.isNullOrBlank()) path += "&contextId=$contextId"
        return path
    }

    fun resolveProcedureNavigation(visitId: String, tooth: Int, typeStr: String, units: String = "none", patientId: String? = null, appointmentId: String? = null, recordId: String? = null, contextId: String? = null): String {
        val normalizedVisitId = if (isSyntheticVisitId(visitId)) "current" else visitId
        if (typeStr == "MISSING" || typeStr == "EXISTING_PROSTHO") {
            return "procedure_view_only"
        }
        if (typeStr == "DRUG_PRESCRIPTION") {
            return prescription(patientId ?: "", normalizedVisitId, recordId)
        }
        return procedureWorkspace(normalizedVisitId, tooth, typeStr, units, patientId, appointmentId, recordId, contextId)
    }

    fun chart(patientId: String, visitId: String = "none", appointmentId: String? = null): String {
        return if (appointmentId.isNullOrBlank()) {
            "$CHART/$patientId/$visitId"
        } else {
            "$CHART/$patientId/$visitId?appointmentId=$appointmentId"
        }
    }

    fun patientProfile(patientId: String, appointmentId: String? = null): String {
        return if (appointmentId.isNullOrBlank()) {
            "$PATIENT_PROFILE/$patientId"
        } else {
            "$PATIENT_PROFILE/$patientId?appointmentId=$appointmentId"
        }
    }
}
