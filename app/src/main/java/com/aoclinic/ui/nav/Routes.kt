package com.aoclinic.ui.nav

import com.aoclinic.domain.ProcedureType

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard" 
    const val ASSISTANT_DASHBOARD = "assistant_dashboard"
    const val ASSISTANT_APPOINTMENTS = "assistant_appointments"
    const val ALL_APPOINTMENTS = "all_appointments"
    const val TODAY_SCHEDULE = "today_schedule"
    const val DAILY_SETTLEMENT = "daily_settlement" 
    const val PATIENTS = "patients"
    const val ADD_PATIENT = "add_patient"
    const val EDIT_PATIENT = "edit_patient"
    const val PATIENT_PROFILE = "patient_profile"
    const val NEW_VISIT = "new_visit"
    const val CHART = "chart"
    const val PROCEDURE = "procedure"
    const val PROCEDURE_WORKSPACE = "procedure_workspace"
    const val SETTINGS = "settings"
    const val SETTINGS_SECURITY = "settings_security"
    const val SETTINGS_BACKUP = "settings_backup"
    const val CALENDAR = "calendar"
    const val APPOINTMENT_HUB = "appointment_hub"
    const val STATISTICS = "statistics"
    const val FINANCIAL_CENTER = "financial_center"
    const val CLINICAL_ANALYTICS = "clinical_analytics"
    const val GALLERY = "gallery" 
    const val LAB_ORDERS = "lab_orders"
    const val PATHOLOGY_TRACKER = "pathology_tracker"
    const val ADD_ASSISTANT = "add_assistant"
    const val MANAGE_DOCTORS = "manage_doctors"
    const val MANAGE_CLINICS = "manage_clinics" 
    const val EDIT_PROFILE = "edit_profile"
    const val DOCTOR_REVENUE_DETAILS = "doctor_revenue_details"
    const val EXPENSES = "expenses"
    const val WALLET_STATEMENT = "wallet_statement"
    const val PATIENT_FINANCE_FULL = "patient_finance_full"
    const val PATIENT_GALLERY_FULL = "patient_gallery_full"
    const val PATIENT_HISTORY = "patient_history"
    const val AUDIT_LOGS = "audit_logs"
    const val PRICE_LIST = "price_list"
    const val DEBT_DETAILS = "debt_details"

    fun procedure(visitId: String, tooth: Int, type: String, units: String = "none", patientId: String? = null, appointmentId: String? = null): String {
        var path = "$PROCEDURE/$visitId/$tooth/$type?units=$units"
        if (!patientId.isNullOrBlank()) path += "&patientId=$patientId"
        if (!appointmentId.isNullOrBlank()) path += "&appointmentId=$appointmentId"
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
        val type = try { ProcedureType.valueOf(typeStr) } catch (_: Exception) { null }
        val isSupportedDomain = type != null && type in setOf(
            ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN, ProcedureType.CARIES, ProcedureType.EXISTING_RESTO,
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION, ProcedureType.PULPOTOMY, ProcedureType.PULPECTOMY, ProcedureType.VITAL_PULP_THERAPY, ProcedureType.REVASCULARIZATION,
            ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.RPD, ProcedureType.COMPLETE_DENTURE, ProcedureType.VENEER, ProcedureType.BITE_RAISING, ProcedureType.RECEMENTATION, ProcedureType.SPLINTING, ProcedureType.NIGHT_GUARD,
            ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE, ProcedureType.JAW_FRACTURE_FIX, ProcedureType.BONE_GRAFT, ProcedureType.IMPLANT_PLACEMENT, ProcedureType.IMPLANT_RESTORATION, ProcedureType.SINUS_LIFT,
            ProcedureType.SCALING, ProcedureType.DEEP_SCALING, ProcedureType.PERIODONTAL_CHART, ProcedureType.GUM_GRAFT, ProcedureType.GINGIVECTOMY,
            ProcedureType.FLUORIDE, ProcedureType.SEALANT, ProcedureType.SPACE_MAINTAINER, ProcedureType.PEDO_GEN,
            ProcedureType.TMJ_THERAPY, ProcedureType.OCCLUSAL_SPLINT,
            ProcedureType.FOLLOW_UP, ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX, ProcedureType.BLEACHING
        )
        return if (isSupportedDomain) {
            procedureWorkspace(visitId, tooth, typeStr, units, patientId, appointmentId, recordId, contextId)
        } else {
            procedure(visitId, tooth, typeStr, units, patientId, appointmentId)
        }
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
