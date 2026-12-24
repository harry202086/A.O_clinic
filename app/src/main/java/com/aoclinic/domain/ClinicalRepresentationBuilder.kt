package com.aoclinic.domain

import com.aoclinic.data.db.CanonicalClinicalFindingEntity
import com.aoclinic.data.db.CanonicalToothStateEntity
import com.aoclinic.data.db.ToothRecordEntity
import kotlinx.serialization.json.Json

object ClinicalRepresentationBuilder {

    fun build(records: List<ToothRecordEntity>): List<ClinicalProcedureRepresentation> {
        return records
            .filter { !it.isDeleted && it.status != RecordStatus.CANCELLED }
            .map { buildSingle(it) }
    }

    fun buildFromCanonicalFinding(finding: CanonicalClinicalFindingEntity): ClinicalProcedureRepresentation {
        val procType = when (finding.findingType) {
            FindingType.CARIES -> ProcedureType.CARIES
            FindingType.ORAL_LESION -> ProcedureType.ORAL_LESION_DX
            FindingType.PERIODONTAL_POCKET -> ProcedureType.PERIODONTAL_POCKET
            FindingType.PERIAPICAL_LESION -> ProcedureType.PERIAPICAL_LESION
            FindingType.TOOTH_WEAR -> ProcedureType.TOOTH_WEAR
            FindingType.OTHER -> ProcedureType.OTHER
        }

        val details = try {
            ProcedureSerializer.parse(finding.detailsJson, procType)
        } catch (_: Exception) {
            ProcedureSerializer.default(procType)
        }

        val sites: List<ProcedureSite> = try {
            Json.decodeFromString(finding.siteJson)
        } catch (_: Exception) {
            emptyList()
        }

        val anchorTooth = sites.filterIsInstance<ProcedureSite.Tooth>().firstOrNull()?.toothNumber ?: 0
        val siteDesc = sites.filterIsInstance<ProcedureSite.Localized>().firstOrNull()?.description
            ?: sites.filterIsInstance<ProcedureSite.Arch>().firstOrNull()?.let { if (it.isMaxillary) "Upper Arch" else "Lower Arch" }
            ?: finding.description

        val surfaces = details.surfaces.ifEmpty { (details as? ProcedureDetails.FillingDetails)?.surfaces ?: emptyList() }
        val contextType = if (surfaces.isNotEmpty()) SemanticContextType.SURFACE else if (anchorTooth > 0) SemanticContextType.TOOTH else SemanticContextType.SITE_REGION

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = if (anchorTooth > 0) anchorTooth else null,
            targetTeeth = if (anchorTooth > 0) listOf(anchorTooth) else emptyList(),
            surfaces = surfaces,
            regionDescription = siteDesc
        )

        return ClinicalProcedureRepresentation(
            recordId = finding.id,
            visitId = "",
            patientId = finding.patientId,
            clinicId = finding.clinicId,
            procedureType = procType,
            status = RecordStatus.EXISTING,
            creationTimestamp = finding.timestamp,
            updatedAt = finding.timestamp,
            anchorTooth = anchorTooth,
            context = context,
            surfaces = surfaces,
            siteDescription = finding.description.ifBlank { siteDesc },
            isFallbackRepresentation = false
        )
    }

    fun buildFromCanonicalToothState(state: CanonicalToothStateEntity): ClinicalProcedureRepresentation {
        val procType = when (state.status) {
            ToothStateStatus.MISSING -> ProcedureType.MISSING
            ToothStateStatus.EXISTING_RESTO -> ProcedureType.EXISTING_RESTO
            ToothStateStatus.EXISTING_PROSTHO -> ProcedureType.EXISTING_PROSTHO
            ToothStateStatus.INTACT -> ProcedureType.INTACT
            ToothStateStatus.FRACTURED -> ProcedureType.FRACTURED
        }

        val details = try {
            ProcedureSerializer.parse(state.detailsJson, procType)
        } catch (_: Exception) {
            ProcedureSerializer.default(procType)
        }

        val surfaces = (details as? ProcedureDetails.FillingDetails)?.surfaces ?: emptyList()
        val material = (details as? ProcedureDetails.FillingDetails)?.material?.materialLabel

        val context = ClinicalSemanticContext(
            type = if (surfaces.isNotEmpty()) SemanticContextType.SURFACE else SemanticContextType.TOOTH,
            anchorTooth = state.toothNumber,
            targetTeeth = listOf(state.toothNumber),
            surfaces = surfaces
        )

        return ClinicalProcedureRepresentation(
            recordId = state.id,
            visitId = "",
            patientId = state.patientId,
            clinicId = state.clinicId,
            procedureType = procType,
            status = RecordStatus.EXISTING,
            creationTimestamp = state.updatedAt,
            updatedAt = state.updatedAt,
            anchorTooth = state.toothNumber,
            context = context,
            surfaces = surfaces,
            material = material,
            isFallbackRepresentation = false
        )
    }

    fun buildFromCanonical(
        findings: List<CanonicalClinicalFindingEntity>,
        toothStates: List<CanonicalToothStateEntity>,
        procedureRecords: List<ToothRecordEntity>
    ): List<ClinicalProcedureRepresentation> {
        val findingReps = findings.map { buildFromCanonicalFinding(it) }
        val stateReps = toothStates.map { buildFromCanonicalToothState(it) }
        val procReps = procedureRecords
            .filter { !it.isDeleted && it.status != RecordStatus.CANCELLED &&
                      it.procedureType != ProcedureType.CARIES &&
                      it.procedureType != ProcedureType.MISSING &&
                      it.procedureType != ProcedureType.EXISTING_RESTO &&
                      it.procedureType != ProcedureType.EXISTING_PROSTHO }
            .map { buildSingle(it) }

        return (findingReps + stateReps + procReps).sortedBy { it.creationTimestamp }
    }

    fun buildSingle(record: ToothRecordEntity): ClinicalProcedureRepresentation {
        val details = try {
            ProcedureSerializer.parse(record.detailsJson, record.procedureType)
        } catch (_: Exception) {
            ProcedureSerializer.default(record.procedureType)
        }

        return when (details) {
            is ProcedureDetails.ProsthodonticDetails -> buildProsthodontic(record, details)
            is ProcedureDetails.RpdDetails -> buildRpd(record, details)
            is ProcedureDetails.FillingDetails -> buildFilling(record, details)
            is ProcedureDetails.RctDetails -> buildEndodontic(record, details)
            is ProcedureDetails.PeriodontalDetails -> buildPeriodontal(record, details)
            is ProcedureDetails.ScalingDetails -> buildScaling(record, details)
            is ProcedureDetails.DeepScalingDetails -> buildDeepScaling(record, details)
            is ProcedureDetails.ExtractionDetails -> buildExtraction(record, details)
            is ProcedureDetails.ImpactedSurgeryDetails -> buildImpactedSurgery(record, details)
            is ProcedureDetails.AbscessDrainageDetails -> buildAbscessDrainage(record, details)
            is ProcedureDetails.BoneGraftDetails -> buildBoneGraft(record, details)
            is ProcedureDetails.SinusLiftDetails -> buildSinusLift(record, details)
            is ProcedureDetails.ImplantPlacementDetails -> buildImplantPlacement(record, details)
            is ProcedureDetails.ImplantRestorationDetails -> buildImplantRestoration(record, details)
            is ProcedureDetails.JawFractureFixDetails -> buildJawFractureFix(record, details)
            is ProcedureDetails.GingivectomyDetails -> buildGingivectomy(record, details)
            is ProcedureDetails.GumGraftDetails -> buildGumGraft(record, details)
            is ProcedureDetails.RestorativeIndirectDetails -> buildRestorativeIndirect(record, details)
            else -> buildFallback(record, details)
        }
    }

    private fun buildProsthodontic(
        record: ToothRecordEntity,
        details: ProcedureDetails.ProsthodonticDetails
    ): ClinicalProcedureRepresentation {
        if (record.procedureType == ProcedureType.COMPLETE_DENTURE) {
            if (details.arch.isNotBlank()) {
                val context = ClinicalSemanticContext(
                    type = SemanticContextType.ARCH,
                    anchorTooth = record.toothNumber,
                    arch = details.arch.uppercase()
                )
                return createRepresentation(record, context, details).copy(
                    arch = details.arch.uppercase(),
                    material = details.material.label,
                    shade = details.shade,
                    labOrderId = details.labOrderId.ifBlank { null }
                )
            } else {
                return buildFallback(record, details)
            }
        }

        if (details.units.isNotEmpty()) {
            val targetTeeth = details.units.map { it.toothNumber }.distinct().sorted()
            val spanUnits = details.units.map { unit ->
                UnitRepresentation(
                    toothNumber = unit.toothNumber,
                    role = unit.role,
                    isPrepared = unit.isPrepared,
                    impressionTaken = unit.impressionTaken
                )
            }

            val contextType = when {
                record.procedureType == ProcedureType.BRIDGE || targetTeeth.size > 1 -> SemanticContextType.TOOTH_SPAN
                record.procedureType == ProcedureType.VENEER -> SemanticContextType.SELECTED_TEETH
                else -> SemanticContextType.TOOTH
            }

            val context = ClinicalSemanticContext(
                type = contextType,
                anchorTooth = record.toothNumber,
                targetTeeth = targetTeeth
            )

            return createRepresentation(record, context, details).copy(
                spanUnits = spanUnits,
                material = details.material.label,
                shade = details.shade,
                ponticDesign = details.ponticDesign.ifBlank { null },
                labOrderId = details.labOrderId.ifBlank { null },
                linkedTeeth = details.linkedTeeth
            )
        }

        return buildFallback(record, details)
    }

    private fun buildRpd(
        record: ToothRecordEntity,
        details: ProcedureDetails.RpdDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = (details.missingTeeth + details.teethPresent).distinct().sorted()
        val hasScopeData = targetTeeth.isNotEmpty() || details.restTeeth.isNotEmpty() || details.clasps.isNotEmpty()

        if (!hasScopeData) {
            return buildFallback(record, details)
        }

        val context = ClinicalSemanticContext(
            type = SemanticContextType.ARCH,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            missingTeeth = details.missingTeeth,
            teethPresent = details.teethPresent,
            restTeeth = details.restTeeth,
            clasps = details.clasps,
            frameworkMaterial = details.frameworkMaterial.ifBlank { null },
            kennedyClass = details.kennedyClass.ifBlank { null },
            shade = details.teethShade.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildFilling(
        record: ToothRecordEntity,
        details: ProcedureDetails.FillingDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val contextType = if (details.surfaces.isNotEmpty()) SemanticContextType.SURFACE else SemanticContextType.TOOTH

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            surfaces = details.surfaces
        )

        return createRepresentation(record, context, details).copy(
            surfaces = details.surfaces,
            material = details.material.materialLabel,
            shade = details.shade.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildEndodontic(
        record: ToothRecordEntity,
        details: ProcedureDetails.RctDetails
    ): ClinicalProcedureRepresentation {
        val rootCanalConfigs = details.effectiveRootCanals
        val rootRepresentations = rootCanalConfigs.map { root ->
            EndodonticRootRepresentation(
                rootName = root.rootName,
                canals = root.canals.map { canal ->
                    EndodonticCanalRepresentation(
                        name = canal.name,
                        workingLengthMm = canal.workingLengthMm,
                        refPoint = canal.refPoint,
                        maf = canal.maf,
                        masterCone = canal.masterCone,
                        coneSize = canal.coneSize,
                        obturated = canal.obturated
                    )
                }
            )
        }

        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = listOf(record.toothNumber)
        )

        return createRepresentation(record, context, details).copy(
            rootCanals = rootRepresentations,
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildPeriodontal(
        record: ToothRecordEntity,
        details: ProcedureDetails.PeriodontalDetails
    ): ClinicalProcedureRepresentation {
        val scopeStr = details.examScope.ifBlank { "FULL_MOUTH" }
        val contextType = if (scopeStr == "FULL_MOUTH") SemanticContextType.FULL_MOUTH else SemanticContextType.AREA

        val targetTeeth = when {
            details.linkedTeeth.isNotEmpty() -> details.linkedTeeth
            details.teethData.isNotEmpty() -> details.teethData.keys.mapNotNull { it.toIntOrNull() }
            else -> listOf(record.toothNumber)
        }

        val perioMap = details.teethData.mapValues { (toothStr, toothData) ->
            val tNum = toothData.toothNumber.takeIf { it > 0 } ?: toothStr.toIntOrNull() ?: 0
            PerioToothDataRepresentation(
                toothNumber = tNum,
                mobility = toothData.mobility,
                furcation = toothData.furcation,
                siteDepths = toothData.sites.mapValues { it.value.probingDepth },
                bleedingSites = toothData.sites.mapValues { it.value.bleedingOnProbing }
            )
        }

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            examScope = scopeStr,
            perioTeethData = perioMap,
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildScaling(
        record: ToothRecordEntity,
        details: ProcedureDetails.ScalingDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val contextType = if (details.linkedTeeth.size > 1) SemanticContextType.AREA else SemanticContextType.TOOTH

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildDeepScaling(
        record: ToothRecordEntity,
        details: ProcedureDetails.DeepScalingDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val contextType = if (details.linkedTeeth.size > 1) SemanticContextType.AREA else SemanticContextType.TOOTH

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildExtraction(
        record: ToothRecordEntity,
        details: ProcedureDetails.ExtractionDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val contextType = if (details.linkedTeeth.size > 1) SemanticContextType.SELECTED_TEETH else SemanticContextType.TOOTH

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildImpactedSurgery(
        record: ToothRecordEntity,
        details: ProcedureDetails.ImpactedSurgeryDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )
        return createRepresentation(record, context, details).copy(linkedTeeth = details.linkedTeeth)
    }

    private fun buildAbscessDrainage(
        record: ToothRecordEntity,
        details: ProcedureDetails.AbscessDrainageDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.SITE_REGION,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            regionDescription = details.drainageSite.ifBlank { null }
        )
        return createRepresentation(record, context, details).copy(
            siteDescription = details.drainageSite.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildBoneGraft(
        record: ToothRecordEntity,
        details: ProcedureDetails.BoneGraftDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.SITE_REGION,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            regionDescription = details.graftSite.ifBlank { null }
        )
        return createRepresentation(record, context, details).copy(
            siteDescription = details.graftSite.ifBlank { null },
            material = details.graftMaterial.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildSinusLift(
        record: ToothRecordEntity,
        details: ProcedureDetails.SinusLiftDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.SITE_REGION,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            regionDescription = details.approach.ifBlank { null }
        )
        return createRepresentation(record, context, details).copy(
            siteDescription = details.approach.ifBlank { null },
            material = details.graftMaterial.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildImplantPlacement(
        record: ToothRecordEntity,
        details: ProcedureDetails.ImplantPlacementDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )
        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildImplantRestoration(
        record: ToothRecordEntity,
        details: ProcedureDetails.ImplantRestorationDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )
        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildJawFractureFix(
        record: ToothRecordEntity,
        details: ProcedureDetails.JawFractureFixDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.SITE_REGION,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            regionDescription = details.fractureSite.ifBlank { null }
        )
        return createRepresentation(record, context, details).copy(
            siteDescription = details.fractureSite.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildGingivectomy(
        record: ToothRecordEntity,
        details: ProcedureDetails.GingivectomyDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val contextType = if (details.linkedTeeth.size > 1) SemanticContextType.AREA else SemanticContextType.TOOTH

        val context = ClinicalSemanticContext(
            type = contextType,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildGumGraft(
        record: ToothRecordEntity,
        details: ProcedureDetails.GumGraftDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)
        val context = ClinicalSemanticContext(
            type = SemanticContextType.AREA,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth,
            regionDescription = details.recipientSite.ifBlank { null }
        )

        return createRepresentation(record, context, details).copy(
            siteDescription = details.recipientSite.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildRestorativeIndirect(
        record: ToothRecordEntity,
        details: ProcedureDetails.RestorativeIndirectDetails
    ): ClinicalProcedureRepresentation {
        val targetTeeth = if (details.linkedTeeth.isNotEmpty()) details.linkedTeeth else listOf(record.toothNumber)

        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = targetTeeth
        )

        return createRepresentation(record, context, details).copy(
            material = details.material.label,
            shade = details.shade.ifBlank { null },
            labOrderId = details.labOrderId.ifBlank { null },
            linkedTeeth = details.linkedTeeth
        )
    }

    private fun buildFallback(
        record: ToothRecordEntity,
        details: ProcedureDetails
    ): ClinicalProcedureRepresentation {
        val context = ClinicalSemanticContext(
            type = SemanticContextType.TOOTH,
            anchorTooth = record.toothNumber,
            targetTeeth = listOf(record.toothNumber)
        )

        return createRepresentation(record, context, details).copy(
            isFallbackRepresentation = true
        )
    }

    private fun createRepresentation(
        record: ToothRecordEntity,
        context: ClinicalSemanticContext,
        details: ProcedureDetails
    ): ClinicalProcedureRepresentation {
        return ClinicalProcedureRepresentation(
            recordId = record.id,
            visitId = record.visitId,
            patientId = "",
            clinicId = record.clinicId,
            procedureType = record.procedureType,
            status = record.status,
            creationTimestamp = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt,
            updatedAt = record.updatedAt,
            anchorTooth = record.toothNumber,
            context = context,
            isFallbackRepresentation = false
        )
    }
}
