package com.aoclinic.data.sync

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
        "canonical_treatment_plans", "canonical_plan_options", "canonical_option_groups",
        "canonical_plan_phases", "canonical_planned_treatments",
        "patient_allergies", "patient_allergy_history",
        "patient_medications", "patient_medication_history",
        "patient_conditions", "patient_condition_history",
        "patient_risks", "patient_risk_history",
        "patient_surgical_history", "patient_surgical_history_history"
    )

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
}
