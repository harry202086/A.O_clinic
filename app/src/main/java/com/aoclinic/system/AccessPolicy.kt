package com.aoclinic.system

import javax.inject.Inject

interface AccessPolicy {
    fun can(capability: Capability, session: ClinicSession): Boolean
}

class DefaultAccessPolicy @Inject constructor() : AccessPolicy {
    override fun can(capability: Capability, session: ClinicSession): Boolean {
        // Fail closed if session is not fully authorized
        if (!session.isAuthorized) {
            return false
        }

        // Canonical Capability-Based Access Control (CBAC) Matrix for A.O Clinic 2.0
        return when (session.role) {
            UserRole.OWNER -> {
                // Owners have unrestricted access to all capabilities within their active clinic vault
                true
            }
            UserRole.SPECIALIST -> {
                when (capability) {
                    // Identity & Session
                    Capability.SESSION_VIEW,
                    Capability.CLINIC_SWITCH,
                    // Patient Clinical
                    Capability.PATIENT_VIEW,
                    Capability.PATIENT_CREATE,
                    Capability.PATIENT_EDIT,
                    Capability.PATIENT_LONGITUDINAL_CLINICAL_EDIT,
                    Capability.PATIENT_SEARCH,
                    // Scheduling
                    Capability.APPOINTMENT_VIEW,
                    Capability.APPOINTMENT_CREATE,
                    Capability.APPOINTMENT_EDIT,
                    Capability.APPOINTMENT_CANCEL,
                    Capability.ATTENDANCE_VIEW,
                    Capability.ATTENDANCE_MANAGE,
                    // Clinical Visits & Charts
                    Capability.VISIT_VIEW,
                    Capability.VISIT_CREATE,
                    Capability.VISIT_EDIT,
                    Capability.CLINICAL_NOTE_VIEW,
                    Capability.CLINICAL_NOTE_EDIT,
                    Capability.DENTAL_CHART_VIEW,
                    Capability.DENTAL_CHART_EDIT,
                    Capability.PROCEDURE_VIEW,
                    Capability.PROCEDURE_CREATE,
                    Capability.PROCEDURE_EDIT,
                    Capability.TREATMENT_PLAN_VIEW,
                    Capability.TREATMENT_PLAN_EDIT,
                    Capability.TREATMENT_CASE_VIEW,
                    Capability.TREATMENT_CASE_EDIT,
                    Capability.MEDICAL_REPORT_VIEW,
                    Capability.MEDICAL_REPORT_CREATE,
                    // Operations & Lab
                    Capability.LAB_ORDER_VIEW,
                    Capability.LAB_ORDER_CREATE,
                    Capability.LAB_ORDER_EDIT,
                    Capability.MEDIA_VIEW,
                    Capability.MEDIA_MANAGE,
                    Capability.TASK_VIEW,
                    Capability.TASK_MANAGE,
                    Capability.MEMO_VIEW,
                    Capability.MEMO_MANAGE,
                    // Financial (Specialists can view/create charges and payments, but not general ledger adjustments or expenses)
                    Capability.CHARGE_VIEW,
                    Capability.CHARGE_CREATE,
                    Capability.PAYMENT_VIEW,
                    Capability.PAYMENT_RECORD,
                    Capability.REVENUE_VIEW,
                    Capability.CLINICAL_ANALYTICS_VIEW -> true

                    // Restricted for Specialists
                    Capability.AUDIT_VIEW,
                    Capability.PATIENT_ARCHIVE,
                    Capability.CHARGE_ADJUST,
                    Capability.LEDGER_VIEW,
                    Capability.EXPENSE_VIEW,
                    Capability.EXPENSE_MANAGE,
                    Capability.PRICE_LIST_VIEW,
                    Capability.PRICE_LIST_MANAGE,
                    Capability.STAFF_VIEW,
                    Capability.STAFF_INVITE,
                    Capability.STAFF_MANAGE,
                    Capability.STAFF_SUSPEND,
                    Capability.STAFF_REVOKE,
                    Capability.CLINIC_SETTINGS_VIEW,
                    Capability.CLINIC_SETTINGS_MANAGE -> false
                }
            }
            UserRole.ASSISTANT, UserRole.RECEPTION -> {
                when (capability) {
                    Capability.SESSION_VIEW,
                    Capability.CLINIC_SWITCH,
                    Capability.PATIENT_VIEW,
                    Capability.PATIENT_CREATE,
                    Capability.PATIENT_EDIT,
                    Capability.PATIENT_SEARCH,
                    Capability.APPOINTMENT_VIEW,
                    Capability.APPOINTMENT_CREATE,
                    Capability.APPOINTMENT_EDIT,
                    Capability.APPOINTMENT_CANCEL,
                    Capability.ATTENDANCE_VIEW,
                    Capability.ATTENDANCE_MANAGE,
                    Capability.VISIT_VIEW,
                    Capability.VISIT_CREATE,
                    Capability.LAB_ORDER_VIEW,
                    Capability.MEDIA_VIEW,
                    Capability.MEDIA_MANAGE,
                    Capability.TASK_VIEW,
                    Capability.TASK_MANAGE,
                    Capability.MEMO_VIEW,
                    Capability.MEMO_MANAGE,
                    Capability.PAYMENT_VIEW,
                    Capability.PAYMENT_RECORD -> true

                    else -> false
                }
            }
            UserRole.NONE -> false
        }
    }
}
