package com.aoclinic.domain.workspace

import com.aoclinic.domain.PrescriptionVersion
import com.aoclinic.domain.ProcedureDetails

object PrescriptionVersions {
    fun contentChanged(stored: ProcedureDetails.PrescriptionDetails, incoming: ProcedureDetails.PrescriptionDetails): Boolean {
        return stored.drugs != incoming.drugs || stored.notes != incoming.notes || stored.linkedProcedureId != incoming.linkedProcedureId
    }

    fun nextNumber(stored: ProcedureDetails.PrescriptionDetails): Int {
        val maxVer = stored.versions.maxOfOrNull { it.versionNumber } ?: 0
        return maxVer + 1
    }

    fun versionOf(stored: ProcedureDetails.PrescriptionDetails): PrescriptionVersion {
        return PrescriptionVersion(
            versionNumber = nextNumber(stored),
            sentAt = stored.sentAt.ifBlank { stored.sentAtEver },
            sentText = stored.sentText,
            drugs = stored.drugs,
            linkedProcedureId = stored.linkedProcedureId,
            notes = stored.notes
        )
    }

    fun withVersionIfNeeded(stored: ProcedureDetails.PrescriptionDetails?, incoming: ProcedureDetails.PrescriptionDetails): ProcedureDetails.PrescriptionDetails {
        if (stored == null) return incoming
        val shouldWrite = stored.sentAt.isNotBlank() || stored.sentAtEver.isNotBlank() || stored.versions.isNotEmpty()
        if (!shouldWrite) return incoming
        if (!contentChanged(stored, incoming)) return incoming
        val newVersion = versionOf(stored)
        return incoming.copy(versions = stored.versions + newVersion, sentAtEver = stored.sentAtEver.ifBlank { stored.sentAt })
    }
}
