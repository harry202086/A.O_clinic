package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails

object PreventiveWrites {
    // Fluoride
    fun setAgent(details: ProcedureDetails.FluorideDetails, agent: String): ProcedureDetails.FluorideDetails {
        return details.copy(agent = agent)
    }

    fun setMethod(details: ProcedureDetails.FluorideDetails, method: String): ProcedureDetails.FluorideDetails {
        return details.copy(method = method)
    }

    fun setIsolation(details: ProcedureDetails.FluorideDetails, isolation: String): ProcedureDetails.FluorideDetails {
        return details.copy(isolation = isolation)
    }

    fun toggleIndication(details: ProcedureDetails.FluorideDetails, indication: String): ProcedureDetails.FluorideDetails {
        val updated = if (details.indications.contains(indication)) {
            details.indications - indication
        } else {
            details.indications + indication
        }
        return details.copy(indications = updated)
    }

    fun setRecallMonths(details: ProcedureDetails.FluorideDetails, months: Int): ProcedureDetails.FluorideDetails {
        return details.copy(recallMonths = months)
    }

    fun setNotes(details: ProcedureDetails.FluorideDetails, notes: String): ProcedureDetails.FluorideDetails {
        return details.copy(notes = notes)
    }

    fun setLinkedTeeth(details: ProcedureDetails.FluorideDetails, teeth: List<Int>): ProcedureDetails.FluorideDetails {
        return details.copy(linkedTeeth = teeth)
    }

    // Sealant
    fun setMaterial(details: ProcedureDetails.SealantDetails, material: String): ProcedureDetails.SealantDetails {
        val filled = when (material) {
            "FLOWABLE" -> false
            else -> true
        }
        return details.copy(material = material, filled = filled)
    }

    fun toggleStep(details: ProcedureDetails.SealantDetails, step: String): ProcedureDetails.SealantDetails {
        val updated = if (details.steps.contains(step)) {
            details.steps - step
        } else {
            details.steps + step
        }
        return details.copy(steps = updated)
    }

    fun setRetention(details: ProcedureDetails.SealantDetails, retention: String): ProcedureDetails.SealantDetails {
        return details.copy(retention = retention)
    }

    fun setRecallMonths(details: ProcedureDetails.SealantDetails, months: Int): ProcedureDetails.SealantDetails {
        return details.copy(recallMonths = months)
    }

    fun setNotes(details: ProcedureDetails.SealantDetails, notes: String): ProcedureDetails.SealantDetails {
        return details.copy(notes = notes)
    }

    fun setLinkedTeeth(details: ProcedureDetails.SealantDetails, teeth: List<Int>): ProcedureDetails.SealantDetails {
        return details.copy(linkedTeeth = teeth)
    }

    // Pedo
    fun setAge(details: ProcedureDetails.PedoVisitDetails, years: Int, months: Int): ProcedureDetails.PedoVisitDetails {
        return details.copy(ageYears = years, ageMonths = months)
    }

    fun setCooperation(details: ProcedureDetails.PedoVisitDetails, cooperation: String): ProcedureDetails.PedoVisitDetails {
        return details.copy(cooperation = cooperation)
    }

    fun setParentInRoom(details: ProcedureDetails.PedoVisitDetails, parentInRoom: Boolean): ProcedureDetails.PedoVisitDetails {
        return details.copy(parentInRoom = parentInRoom)
    }

    fun togglePrevention(details: ProcedureDetails.PedoVisitDetails, item: String): ProcedureDetails.PedoVisitDetails {
        val updated = if (details.preventionDone.contains(item)) {
            details.preventionDone - item
        } else {
            details.preventionDone + item
        }
        return details.copy(preventionDone = updated)
    }

    fun setCariesRisk(details: ProcedureDetails.PedoVisitDetails, risk: String): ProcedureDetails.PedoVisitDetails {
        return details.copy(cariesRisk = risk)
    }

    fun setRecallMonths(details: ProcedureDetails.PedoVisitDetails, months: Int): ProcedureDetails.PedoVisitDetails {
        return details.copy(recallMonths = months)
    }

    fun setNotes(details: ProcedureDetails.PedoVisitDetails, notes: String): ProcedureDetails.PedoVisitDetails {
        return details.copy(notes = notes)
    }

    fun setLinkedTeeth(details: ProcedureDetails.PedoVisitDetails, teeth: List<Int>): ProcedureDetails.PedoVisitDetails {
        return details.copy(linkedTeeth = teeth)
    }
}
