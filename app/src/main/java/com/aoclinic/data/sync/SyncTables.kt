package com.aoclinic.data.sync

import com.aoclinic.system.UserRole

enum class SyncPolicy {
    APPEND_ONLY,
    VERSION_WINS
}

object SyncTables {
    val COLLECTIONS: List<String> = listOf(
        "patients", "appointments", "visits",
        "tooth_records", "ledger_entries",
        "lab_orders", "expenses", "memos",
        "price_list", "medical_reports", "media",
        "treatment_cases", "treatment_recommendations",
        "lab_order_history", "lab_order_visits",
        "clinical_facts", "canonical_clinical_findings", "canonical_tooth_states",
        "canonical_clinical_procedures",
        "patient_allergies", "patient_allergy_history",
        "patient_medications", "patient_medication_history",
        "patient_conditions", "patient_condition_history",
        "patient_risks", "patient_risk_history",
        "patient_surgical_history", "patient_surgical_history_history",
        "tooth_diagnoses", "clinic_diagnosis_catalog", "diagnosis_procedure_links",
        "clinical_procedures", "treatment_sessions", "canals", "audit_logs", "labs"
    )

    val ASSISTANT_READABLE: Set<String> = setOf("patients","appointments","visits","lab_orders","media","memos","ledger_entries","labs")

    fun collectionsFor(role: UserRole): List<String> = when (role) {
        UserRole.OWNER, UserRole.SPECIALIST -> COLLECTIONS
        UserRole.ASSISTANT, UserRole.RECEPTION -> COLLECTIONS.filter { it in ASSISTANT_READABLE }
        UserRole.NONE -> emptyList()
    }

    fun isReadable(role: UserRole, collection: String): Boolean = collection in collectionsFor(role)

    fun appliesRemoval(collection: String): Boolean = collection in setOf("appointments", "expenses", "memos", "lab_orders", "price_list", "tooth_diagnoses")

    fun shouldApplyRemote(
        localVersion: Long?,
        localUpdatedAt: Long,
        remoteVersion: Long,
        remoteUpdatedAt: Long
    ): Boolean {
        if (localVersion == null) return true
        if (remoteVersion > localVersion) return true
        if (remoteVersion < localVersion) return false
        return remoteUpdatedAt >= localUpdatedAt
    }

    val POLICY: Map<String, SyncPolicy> = COLLECTIONS.associateWith { name ->
        when (name) {
            "ledger_entries",
            "audit_logs",
            "lab_order_history",
            "patient_allergy_history",
            "patient_medication_history",
            "patient_condition_history",
            "patient_risk_history",
            "patient_surgical_history_history" -> SyncPolicy.APPEND_ONLY
            else -> SyncPolicy.VERSION_WINS
        }
    } + ("audit_logs" to SyncPolicy.APPEND_ONLY)

    fun deniedMessage(denied: Set<String>): String? {
        if (denied.isEmpty()) return null
        val sorted = denied.sorted()
        return if (sorted.size <= 5) {
            "Not allowed to read: " + sorted.joinToString(", ")
        } else {
            val first5 = sorted.take(5).joinToString(", ")
            val extra = sorted.size - 5
            "Not allowed to read: $first5 +$extra more"
        }
    }

    fun friendlyName(collection: String): String = when (collection) {
        "patients" -> "Patients"
        "appointments" -> "Appointments"
        "visits" -> "Visits"
        "tooth_records" -> "Tooth Records"
        "ledger_entries" -> "Ledger Entries"
        "lab_orders" -> "Lab Orders"
        "expenses" -> "Expenses"
        "memos" -> "Memos"
        "price_list" -> "Price List"
        "medical_reports" -> "Medical Reports"
        "media" -> "Media"
        "treatment_cases" -> "Treatment Cases"
        "treatment_recommendations" -> "Treatment Recommendations"
        "lab_order_history" -> "Lab Order History"
        "lab_order_visits" -> "Lab Order Visits"
        "clinical_facts" -> "Clinical Facts"
        "canonical_clinical_findings" -> "Canonical Findings"
        "canonical_tooth_states" -> "Canonical Tooth States"
        "canonical_clinical_procedures" -> "Canonical Procedures"
        "tooth_diagnoses" -> "Tooth Diagnoses"
        "clinic_diagnosis_catalog" -> "Diagnosis Catalog"
        "diagnosis_procedure_links" -> "Diagnosis Procedure Links"
        "clinical_procedures" -> "Clinical Procedures"
        "treatment_sessions" -> "Treatment Sessions"
        "canals" -> "Canals"
        else -> collection
    }
}
