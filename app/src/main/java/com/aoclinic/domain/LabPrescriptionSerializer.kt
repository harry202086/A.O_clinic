package com.aoclinic.domain

import kotlinx.serialization.json.Json

object LabPrescriptionSerializer {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(jsonStr: String?): LabPrescriptionSnapshot? {
        if (jsonStr.isNullOrBlank() || jsonStr == "{}") return null
        return try {
            json.decodeFromString<LabPrescriptionSnapshot>(jsonStr)
        } catch (_: Exception) {
            null
        }
    }

    fun encode(snapshot: LabPrescriptionSnapshot?): String? {
        if (snapshot == null) return null
        return try {
            json.encodeToString(LabPrescriptionSnapshot.serializer(), snapshot)
        } catch (_: Exception) {
            null
        }
    }

    fun fromProcedureDetails(
        procedureType: ProcedureType,
        details: ProcedureDetails?,
        fallbackWorkType: String,
        fallbackToothNumbers: String,
        fallbackUnits: Int,
        fallbackShade: String
    ): LabPrescriptionSnapshot {
        val resolvedWorkType = fallbackWorkType.ifBlank { procedureType.name }
        return when (procedureType) {
            ProcedureType.CROWN -> {
                val prosth = details as? ProcedureDetails.ProsthodonticDetails
                LabPrescriptionSnapshot.Crown(
                    workType = resolvedWorkType,
                    unitsCount = 1,
                    toothNumbers = fallbackToothNumbers,
                    shade = prosth?.shade?.ifBlank { fallbackShade } ?: fallbackShade,
                    material = prosth?.material ?: ProsthoMaterial.ZIRCONIA,
                    notes = prosth?.notes ?: ""
                )
            }
            ProcedureType.BRIDGE -> {
                val prosth = details as? ProcedureDetails.ProsthodonticDetails
                val units = prosth?.units?.map { LabPrescriptionUnit(it.toothNumber, it.role) } ?: emptyList()
                val unitsCount = units.size.coerceAtLeast(fallbackUnits)
                val teeth = if (units.isNotEmpty()) units.joinToString(",") { it.toothNumber.toString() } else fallbackToothNumbers
                LabPrescriptionSnapshot.Bridge(
                    workType = resolvedWorkType,
                    unitsCount = unitsCount,
                    toothNumbers = teeth,
                    shade = prosth?.shade?.ifBlank { fallbackShade } ?: fallbackShade,
                    material = prosth?.material ?: ProsthoMaterial.ZIRCONIA,
                    units = units,
                    ponticDesign = prosth?.ponticDesign ?: "",
                    notes = prosth?.notes ?: ""
                )
            }
            ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN -> {
                val resto = details as? ProcedureDetails.RestorativeIndirectDetails
                val fallbackProsth = details as? ProcedureDetails.ProsthodonticDetails
                val material = resto?.material ?: fallbackProsth?.material ?: ProsthoMaterial.ZIRCONIA
                val shade = resto?.shade?.ifBlank { fallbackProsth?.shade }?.ifBlank { fallbackShade } ?: fallbackShade
                val notes = resto?.notes ?: fallbackProsth?.notes ?: ""
                LabPrescriptionSnapshot.Crown(
                    workType = resolvedWorkType,
                    unitsCount = 1,
                    toothNumbers = fallbackToothNumbers,
                    shade = shade,
                    material = material,
                    notes = notes
                )
            }
            ProcedureType.VENEER -> {
                val prosth = details as? ProcedureDetails.ProsthodonticDetails
                val resto = details as? ProcedureDetails.RestorativeIndirectDetails
                val material = prosth?.material ?: resto?.material ?: ProsthoMaterial.EMAX
                val shade = prosth?.shade?.ifBlank { resto?.shade }?.ifBlank { fallbackShade } ?: fallbackShade
                val notes = prosth?.notes ?: resto?.notes ?: ""
                val unitsCount = prosth?.units?.size?.coerceAtLeast(fallbackUnits) ?: fallbackUnits
                val teeth = if (!prosth?.units.isNullOrEmpty()) prosth.units.joinToString(",") { it.toothNumber.toString() } else fallbackToothNumbers
                LabPrescriptionSnapshot.Veneer(
                    workType = resolvedWorkType,
                    unitsCount = unitsCount,
                    toothNumbers = teeth,
                    shade = shade,
                    material = material,
                    notes = notes
                )
            }
            ProcedureType.COMPLETE_DENTURE -> {
                val prosth = details as? ProcedureDetails.ProsthodonticDetails
                val arch = prosth?.arch?.ifBlank { fallbackToothNumbers } ?: fallbackToothNumbers
                LabPrescriptionSnapshot.CompleteDenture(
                    workType = resolvedWorkType,
                    unitsCount = 1,
                    toothNumbers = if (arch.isNotBlank()) arch else "UPPER",
                    shade = prosth?.shade?.ifBlank { fallbackShade } ?: fallbackShade,
                    arch = if (arch.isNotBlank()) arch else "UPPER",
                    material = prosth?.material ?: ProsthoMaterial.ACRYLIC,
                    notes = prosth?.notes ?: ""
                )
            }
            ProcedureType.RPD -> {
                val rpd = details as? ProcedureDetails.RpdDetails
                val missing = rpd?.missingTeeth ?: emptyList()
                val teeth = if (missing.isNotEmpty()) missing.joinToString(",") else fallbackToothNumbers
                val unitsCount = missing.size.coerceAtLeast(fallbackUnits)
                LabPrescriptionSnapshot.Rpd(
                    workType = resolvedWorkType,
                    unitsCount = unitsCount,
                    toothNumbers = teeth,
                    shade = rpd?.teethShade?.ifBlank { fallbackShade } ?: fallbackShade,
                    missingTeeth = missing,
                    frameworkMaterial = rpd?.frameworkMaterial?.ifBlank { "CrCo" } ?: "CrCo",
                    kennedyClass = rpd?.kennedyClass ?: rpd?.design ?: "",
                    restTeeth = rpd?.restTeeth ?: emptyList(),
                    clasps = rpd?.clasps ?: emptyList(),
                    notes = rpd?.notes ?: ""
                )
            }
            else -> {
                val prosth = details as? ProcedureDetails.ProsthodonticDetails
                LabPrescriptionSnapshot.Crown(
                    workType = resolvedWorkType,
                    unitsCount = fallbackUnits.coerceAtLeast(1),
                    toothNumbers = fallbackToothNumbers,
                    shade = prosth?.shade?.ifBlank { fallbackShade } ?: fallbackShade,
                    material = prosth?.material ?: ProsthoMaterial.ZIRCONIA,
                    notes = prosth?.notes ?: ""
                )
            }
        }
    }
}
