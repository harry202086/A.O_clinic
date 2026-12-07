package com.aoclinic.data.sync

import com.aoclinic.system.UserRole

enum class WriteOperation {
    CREATE, UPDATE, DELETE
}

object WriteRules {
    // Comment: mirror of live rules
    fun canWrite(role: UserRole, collection: String, op: WriteOperation): Boolean {
        if (role == UserRole.NONE) return false
        val isOwner = role == UserRole.OWNER
        val isSpecialistOrOwner = isOwner || role == UserRole.SPECIALIST
        val isMember = role != UserRole.NONE

        // Delete = owner only everywhere
        if (op == WriteOperation.DELETE) {
            return isOwner
        }

        return when (collection) {
            "patients", "appointments", "ledger_entries", "media", "memos" -> isMember
            "visits" -> when (op) {
                WriteOperation.CREATE -> isMember
                WriteOperation.UPDATE -> isSpecialistOrOwner
                WriteOperation.DELETE -> isOwner
            }
            "lab_orders", "tooth_records", "treatment_cases", "treatment_recommendations", "medical_reports" -> isSpecialistOrOwner
            "expenses", "price_list" -> isOwner
            "audit_logs" -> op == WriteOperation.CREATE
            else -> isOwner
        }
    }

    fun canWrite(role: UserRole, collection: String, op: String): Boolean {
        val operation = when (op.uppercase()) {
            "CREATE", "INSERT" -> WriteOperation.CREATE
            "UPDATE", "EDIT" -> WriteOperation.UPDATE
            "DELETE", "ARCHIVE", "REMOVE" -> WriteOperation.DELETE
            else -> return false
        }
        return canWrite(role, collection, operation)
    }
}
