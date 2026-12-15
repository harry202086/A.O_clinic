package com.aoclinic.domain

object ProcedureDetailsGuard {
    /**
     * Determines whether the incoming procedure details model is default (excluding sessions)
     * for its procedure type.
     */
    fun isIncomingDefault(incomingDetails: ProcedureDetails, procedureType: ProcedureType): Boolean {
        val incomingStripped = ProcedureSerializer.copyWithSessions(incomingDetails, emptyList())
        val defaultDetails = ProcedureDetails.default(procedureType)
        val defaultStripped = ProcedureSerializer.copyWithSessions(defaultDetails, emptyList())
        return ProcedureDetails.encode(incomingStripped) == ProcedureDetails.encode(defaultStripped)
    }

    /**
     * Resolves the final details JSON to persist. If storedDetailsJson contains real content
     * and incoming details are default, preserves stored content (merging updated sessions).
     */
    fun resolveFinalDetailsJson(
        storedDetailsJson: String?,
        incomingDetails: ProcedureDetails,
        existingSessions: List<TreatmentSession>,
        procedureType: ProcedureType
    ): String {
        val updatedDetails = ProcedureSerializer.copyWithSessions(incomingDetails, existingSessions)
        val incomingJson = ProcedureDetails.encode(updatedDetails)

        if (storedDetailsJson.isNullOrBlank() || storedDetailsJson == "{}") {
            return incomingJson
        }

        if (isIncomingDefault(incomingDetails, procedureType)) {
            val parsedStored = try {
                ProcedureDetails.parse(storedDetailsJson, procedureType)
            } catch (_: Exception) {
                null
            }
            return if (parsedStored != null) {
                ProcedureDetails.encode(ProcedureSerializer.copyWithSessions(parsedStored, existingSessions))
            } else {
                storedDetailsJson
            }
        }

        return incomingJson
    }
}
