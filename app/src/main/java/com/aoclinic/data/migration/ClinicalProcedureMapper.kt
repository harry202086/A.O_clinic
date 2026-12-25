package com.aoclinic.data.migration

import com.aoclinic.data.db.*
import com.aoclinic.domain.*

class ClinicalProcedureMapper {

    fun mapToDomain(
        record: ToothRecordEntity,
        visit: VisitEntity? = null
    ): Pair<ClinicalProcedure, List<MigrationAnomalyLog>> {
        val anomalies = mutableListOf<MigrationAnomalyLog>()

        // 1. Specialty Resolver
        val specialty = resolveSpecialty(record.procedureType)

        // 2. Lifecycle Mapping
        val lifecycle = mapRecordStatus(record.status, record.id, anomalies)

        // 3. Typed Procedure Details
        val details = ProcedureSerializer.parse(record.detailsJson, record.procedureType)

        // 4. Extract sessions & canals if present
        val sessions = extractSessions(details)
        val canals = extractCanals(details, sessions)

        val procedure = ClinicalProcedure(
            id = record.id,
            visitId = record.visitId.ifBlank { visit?.id ?: "" },
            patientId = visit?.patientId ?: "",
            toothNumber = record.toothNumber,
            procedureType = record.procedureType,
            specialty = specialty,
            lifecycle = lifecycle,
            status = record.status,
            details = details,
            sessions = sessions,
            canals = canals,
            cost = record.cost,
            discount = record.discount,
            refund = record.refund,
            totalCost = record.totalCost,
            amountPaid = record.amountPaid,
            doctorId = record.doctorId,
            doctorName = record.doctorName,
            doctorShareAmount = record.doctorShareAmount,
            symptomsJson = record.symptomsJson,
            snapshotPrice = record.snapshotPrice,
            snapshotVariant = record.snapshotVariant,
            isClosed = record.isClosed,
            createdAt = record.creationTimestamp,
            updatedAt = record.updatedAt,
            sourceLegacyId = record.sourceLegacyId ?: record.id,
            metadata = mapOf("detailsJson" to record.detailsJson)
        )

        return Pair(procedure, anomalies)
    }

    fun mapToRoomEntities(procedure: ClinicalProcedure): Triple<ClinicalProcedureEntity, List<TreatmentSessionEntity>, List<CanalEntity>> {
        val procedureEntity = ClinicalProcedureEntity(
            id = procedure.id,
            visitId = procedure.visitId,
            toothNumber = procedure.toothNumber,
            procedureType = procedure.procedureType,
            lifecycle = procedure.lifecycle,
            createdAt = procedure.createdAt,
            updatedAt = procedure.updatedAt
        )

        val sessionEntities = procedure.sessions.map { session ->
            TreatmentSessionEntity(
                id = session.id.ifBlank { com.aoclinic.system.IdGenerator.transaction() },
                procedureId = procedure.id,
                visitId = session.visitId.ifBlank { procedure.visitId },
                timestamp = session.date,
                notes = session.notes.ifBlank { session.workDone }
            )
        }

        val canalEntities = procedure.canals.map { canal ->
            CanalEntity(
                id = canal.id.ifBlank { com.aoclinic.system.IdGenerator.generate("CNL_") },
                sessionId = canal.sessionId,
                name = canal.name,
                workingLengthMm = canal.workingLengthMm,
                obturated = canal.obturated
            )
        }

        return Triple(procedureEntity, sessionEntities, canalEntities)
    }

    private fun resolveSpecialty(type: ProcedureType): SpecialtyType {
        return when (type) {
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION,
            ProcedureType.REVASCULARIZATION, ProcedureType.PULPOTOMY, ProcedureType.PULPECTOMY,
            ProcedureType.VITAL_PULP_THERAPY -> SpecialtyType.ENDODONTICS

            ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY,
            ProcedureType.OVERLAY, ProcedureType.ENDOCROWN, ProcedureType.CARIES,
            ProcedureType.EXISTING_RESTO -> SpecialtyType.RESTORATIVE

            ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.COMPLETE_DENTURE,
            ProcedureType.VENEER, ProcedureType.RPD, ProcedureType.EXISTING_PROSTHO,
            ProcedureType.BITE_RAISING, ProcedureType.RECEMENTATION, ProcedureType.SPLINTING,
            ProcedureType.NIGHT_GUARD -> SpecialtyType.PROSTHODONTICS

            ProcedureType.SCALING, ProcedureType.DEEP_SCALING, ProcedureType.PERIODONTAL_CHART,
            ProcedureType.GUM_GRAFT, ProcedureType.GINGIVECTOMY -> SpecialtyType.PERIODONTICS

            ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE,
            ProcedureType.JAW_FRACTURE_FIX, ProcedureType.BONE_GRAFT, ProcedureType.IMPLANT_PLACEMENT,
            ProcedureType.IMPLANT_RESTORATION, ProcedureType.SINUS_LIFT -> SpecialtyType.ORAL_SURGERY

            ProcedureType.FLUORIDE, ProcedureType.SEALANT, ProcedureType.SPACE_MAINTAINER,
            ProcedureType.PEDO_GEN -> SpecialtyType.PEDIATRIC

            ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX, ProcedureType.TMJ_THERAPY,
            ProcedureType.OCCLUSAL_SPLINT, ProcedureType.DRUG_PRESCRIPTION,
            ProcedureType.HOSPITAL_REFERRAL, ProcedureType.BLEACHING,
            ProcedureType.FOLLOW_UP -> SpecialtyType.REFERRAL

            else -> SpecialtyType.GENERAL
        }
    }

    private fun mapRecordStatus(
        status: RecordStatus,
        recordId: String,
        anomalies: MutableList<MigrationAnomalyLog>
    ): ProcedureLifecycle {
        return when (status) {
            RecordStatus.PROPOSED -> ProcedureLifecycle.PROPOSED
            RecordStatus.ACTIVE, RecordStatus.EXISTING -> ProcedureLifecycle.ACTIVE
            RecordStatus.COMPLETED -> ProcedureLifecycle.COMPLETED
            else -> {
                anomalies.add(
                    MigrationAnomalyLog(
                        legacyRecordId = recordId,
                        sourceField = "status",
                        sourceValue = status.name,
                        anomalyType = "UNKNOWN_STATUS",
                        message = "Unknown legacy record status: $status, defaulting to ACTIVE."
                    )
                )
                ProcedureLifecycle.ACTIVE
            }
        }
    }

    private fun extractSessions(details: ProcedureDetails): List<TreatmentSession> {
        return when (details) {
            is ProcedureDetails.FillingDetails -> details.sessions
            is ProcedureDetails.RctDetails -> details.sessions
            is ProcedureDetails.ExtractionDetails -> details.sessions
            is ProcedureDetails.ImpactedSurgeryDetails -> details.sessions
            is ProcedureDetails.AbscessDrainageDetails -> details.sessions
            is ProcedureDetails.BoneGraftDetails -> details.sessions
            is ProcedureDetails.SinusLiftDetails -> details.sessions
            is ProcedureDetails.ImplantPlacementDetails -> details.sessions
            is ProcedureDetails.ImplantRestorationDetails -> details.sessions
            is ProcedureDetails.JawFractureFixDetails -> details.sessions
            is ProcedureDetails.ProsthodonticDetails -> details.sessions
            is ProcedureDetails.RestorativeIndirectDetails -> details.sessions
            is ProcedureDetails.RpdDetails -> details.sessions
            is ProcedureDetails.ScalingDetails -> details.sessions
            is ProcedureDetails.DeepScalingDetails -> details.sessions
            is ProcedureDetails.PeriodontalDetails -> details.sessions
            is ProcedureDetails.GingivectomyDetails -> details.sessions
            is ProcedureDetails.GumGraftDetails -> details.sessions
            is ProcedureDetails.GeneralProcedureDetails -> details.sessions
            is ProcedureDetails.PulpotomyDetails -> details.sessions
            is ProcedureDetails.PulpectomyDetails -> details.sessions
            is ProcedureDetails.VitalPulpDetails -> details.sessions
            is ProcedureDetails.PedoDetails -> details.sessions
            is ProcedureDetails.BiopsyDetails -> details.sessions
            is ProcedureDetails.PrescriptionDetails -> details.sessions
            is ProcedureDetails.ReferralDetails -> details.sessions
            is ProcedureDetails.TmdDetails -> details.sessions
            is ProcedureDetails.ApplianceDetails -> details.sessions
            is ProcedureDetails.FluorideDetails -> details.sessions
            is ProcedureDetails.SealantDetails -> details.sessions
            is ProcedureDetails.PedoVisitDetails -> details.sessions
        }
    }

    private fun extractCanals(details: ProcedureDetails, sessions: List<TreatmentSession>): List<Canal> {
        if (details !is ProcedureDetails.RctDetails) return emptyList()
        val canals = mutableListOf<Canal>()
        val defaultSessionId = sessions.firstOrNull()?.id ?: com.aoclinic.system.IdGenerator.transaction()
        details.canals.forEach { rctCanal ->
            canals.add(
                Canal(
                    id = com.aoclinic.system.IdGenerator.generate("CNL_"),
                    sessionId = defaultSessionId,
                    name = rctCanal.name,
                    workingLengthMm = rctCanal.workingLengthMm,
                    obturated = rctCanal.obturated
                )
            )
        }
        return canals
    }
}
