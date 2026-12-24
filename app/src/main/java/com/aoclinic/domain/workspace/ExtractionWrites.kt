package com.aoclinic.domain.workspace

import com.aoclinic.domain.ProcedureDetails

object ExtractionWrites {
    const val TYPE_SIMPLE = "SIMPLE"
    const val TYPE_SURGICAL = "SURGICAL"

    val INSTRUCTION_CODES = listOf(
        "NO_RINSING_24H",
        "SOFT_DIET",
        "COLD_COMPRESS",
        "PAIN_RELIEF",
        "NO_SMOKING",
        "CALL_IF_BLEEDING"
    )

    val COMPLICATION_CODES = listOf(
        "DRY_SOCKET",
        "BLEEDING",
        "SWELLING",
        "TRISMUS",
        "FRACTURE"
    )

    fun setType(details: ProcedureDetails.ExtractionDetails, type: String): ProcedureDetails.ExtractionDetails {
        return details.copy(extractionType = type)
    }

    fun toggleTechnique(details: ProcedureDetails.ExtractionDetails, code: String): ProcedureDetails.ExtractionDetails {
        val current = details.technique
        val updated = if (current.any { it.equals(code, true) }) {
            current.filter { !it.equals(code, true) }
        } else {
            current + code
        }
        return details.copy(technique = updated)
    }

    fun toggleBleeding(details: ProcedureDetails.ExtractionDetails, code: String): ProcedureDetails.ExtractionDetails {
        val current = details.bleedingControl
        val updated = if (current.any { it.equals(code, true) }) {
            current.filter { !it.equals(code, true) }
        } else {
            current + code
        }
        return details.copy(bleedingControl = updated)
    }

    fun toggleInstruction(details: ProcedureDetails.ExtractionDetails, code: String): ProcedureDetails.ExtractionDetails {
        val current = details.instructionsSent
        val updated = if (current.any { it.equals(code, true) }) {
            current.filter { !it.equals(code, true) }
        } else {
            current + code
        }
        return details.copy(instructionsSent = updated)
    }

    fun setReviewDate(details: ProcedureDetails.ExtractionDetails, dateMillis: Long): ProcedureDetails.ExtractionDetails {
        return details.copy(reviewDate = dateMillis)
    }

    fun clearReviewDate(details: ProcedureDetails.ExtractionDetails): ProcedureDetails.ExtractionDetails {
        return details.copy(reviewDate = null)
    }

    fun setComplication(details: ProcedureDetails.ExtractionDetails, code: String, detail: String): ProcedureDetails.ExtractionDetails {
        if (code.isBlank() || code.equals("NONE", true)) {
            return details.copy(complications = emptyList())
        }
        val comp = ProcedureDetails.FillingDetails.ComplicationTag(tag = code, detail = detail)
        return details.copy(complications = listOf(comp))
    }

    fun setSocketState(details: ProcedureDetails.ExtractionDetails, state: String): ProcedureDetails.ExtractionDetails {
        return details.copy(socketState = state)
    }

    fun markSent(details: ProcedureDetails.ExtractionDetails, millis: Long): ProcedureDetails.ExtractionDetails {
        return details.copy(instructionsSentAt = millis)
    }

    fun setNotes(details: ProcedureDetails.ExtractionDetails, notes: String): ProcedureDetails.ExtractionDetails = details.copy(notes = notes)

    fun setFractureNote(details: ProcedureDetails.ExtractionDetails, note: String): ProcedureDetails.ExtractionDetails = details.copy(fracturedRootNote = note)

    fun setCartridges(details: ProcedureDetails.ExtractionDetails, cartridges: String): ProcedureDetails.ExtractionDetails = details.copy(anesthesiaCartridges = cartridges)

    fun setAgent(details: ProcedureDetails.ExtractionDetails, agent: String): ProcedureDetails.ExtractionDetails = details.copy(anesthesiaAgent = agent)

    fun setPackingMaterial(details: ProcedureDetails.ExtractionDetails, material: String): ProcedureDetails.ExtractionDetails = details.copy(socketPackingMaterial = material)

    fun setMedicalAlertsChecked(details: ProcedureDetails.ExtractionDetails, checked: Boolean): ProcedureDetails.ExtractionDetails = details.copy(medicalAlertsChecked = checked)

    fun setFracturedRoot(details: ProcedureDetails.ExtractionDetails, fractured: Boolean): ProcedureDetails.ExtractionDetails = details.copy(fracturedRoot = fractured)

    fun setSocketPacked(details: ProcedureDetails.ExtractionDetails, packed: Boolean): ProcedureDetails.ExtractionDetails = details.copy(socketPacked = packed)

    fun setSutureRemovalRequired(details: ProcedureDetails.ExtractionDetails, required: Boolean): ProcedureDetails.ExtractionDetails = details.copy(sutureRemovalRequired = required)

    fun resolvePickerSelection(input: String, options: List<Pair<String, String>>, rejectedWords: List<String>): String? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        if (rejectedWords.any { it.equals(trimmed, true) }) return null
        options.find { it.first.equals(trimmed, true) }?.let { return it.first }
        options.find { it.second.equals(trimmed, true) }?.let { return it.first }
        return trimmed
    }

    fun buildAfterCareWhatsAppMessage(
        instructions: List<String>,
        labelFor: (String) -> String,
        patientName: String,
        template: String
    ): String {
        val tickedCodes = INSTRUCTION_CODES.filter { code -> instructions.any { it.equals(code, true) } }
        val instructionsText = tickedCodes.map { "• ${labelFor(it)}" }.joinToString("\n")
        return template.replace("{name}", patientName).replace("{instructions}", instructionsText)
    }
}
