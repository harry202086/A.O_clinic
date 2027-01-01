package com.aoclinic.system

import java.util.UUID

/**
 * Centralized service for generating standardized, non-deterministic, immutable IDs.
 */
object IdGenerator {

    const val PREFIX_PATIENT = "PAT_"
    const val PREFIX_OBJECTIVE = "OBJ_"
    const val PREFIX_EVENT = "EVT_"
    const val PREFIX_VISIT = "VIS_"
    const val PREFIX_TRANSACTION = "TRX_"
    const val PREFIX_AUDIT = "AUD_"
    const val PREFIX_RECORD = "REC_"
    const val PREFIX_APPOINTMENT = "APT_"
    const val PREFIX_LAB = "LAB_"
    const val PREFIX_EXPENSE = "EXP_"
    const val PREFIX_MEMO = "MEM_"
    const val PREFIX_PRICE = "PRC_"
    const val PREFIX_MEDIA = "MED_"
    const val PREFIX_REPORT = "RPT_"
    const val PREFIX_CASE = "CAS_"
    const val PREFIX_RECOMMENDATION = "RCM_"

    /**
     * Generates a new unique ID with the given prefix.
     * Uses random UUID to ensure non-determinism and collision safety.
     */
    fun generate(prefix: String): String {
        return prefix + UUID.randomUUID().toString().replace("-", "").uppercase()
    }

    // Convenience methods
    fun patient() = generate(PREFIX_PATIENT)
    fun visit() = generate(PREFIX_VISIT)
    fun transaction() = generate(PREFIX_TRANSACTION)
    fun audit() = generate(PREFIX_AUDIT)
    fun record() = generate(PREFIX_RECORD)

    fun lab() = generate(PREFIX_LAB)
    fun expense() = generate(PREFIX_EXPENSE)
    fun memo() = generate(PREFIX_MEMO)
    fun price() = generate(PREFIX_PRICE)
    fun media() = generate(PREFIX_MEDIA)
    fun report() = generate(PREFIX_REPORT)
    fun appointment() = generate(PREFIX_APPOINTMENT)
    fun case() = generate(PREFIX_CASE)
    fun recommendation() = generate(PREFIX_RECOMMENDATION)
    fun session(procedureId: String, visitId: String): String = "SESS_${procedureId}_${visitId}"

}
