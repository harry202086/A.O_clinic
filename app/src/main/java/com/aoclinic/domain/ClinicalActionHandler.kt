package com.aoclinic.domain

import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.DiagnosisRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.domain.pricing.PriceVariantResolver
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClinicalActionHandler @Inject constructor(
    private val priceRepo: PriceListRepository,
    private val diagnosisRepo: DiagnosisRepository,
    private val clinicalRepo: ClinicalRepository
) {
    suspend fun getDefaultPrice(clinicId: String, type: ProcedureType, variant: String = PriceVariantResolver.DEFAULT): Double {
        return priceRepo.getDefaultPrice(clinicId, type, variant)
    }

    suspend fun setToothDiagnoses(clinicId: String, patientId: String, toothNumber: Int, names: List<String>) {
        diagnosisRepo.setDiagnoses(clinicId, patientId, toothNumber, names)
    }

    suspend fun addDiagnosisToCatalog(clinicId: String, name: String) {
        diagnosisRepo.addToCatalog(clinicId, name)
    }

    suspend fun seedDiagnoses(clinicId: String) {
        priceRepo.seedDiagnoses(clinicId)
    }

    suspend fun getBestSuggestedProcedure(clinicId: String, diagnosisNames: Set<String>): ProcedureType? {
        if (clinicId.isBlank() || diagnosisNames.isEmpty()) return null
        return diagnosisRepo.getBestSuggestedProcedure(clinicId, diagnosisNames)
    }

    suspend fun recordPickedLink(clinicId: String, diagnosisName: String, procedureType: ProcedureType) {
        if (clinicId.isBlank() || diagnosisName.isBlank()) return
        diagnosisRepo.recordPickedLink(clinicId, diagnosisName, procedureType)
    }

    suspend fun chartCariesFinding(patientId: String, toothNumber: Int, surfaces: List<String>, notes: String, existingId: String? = null) {
        val details = ProcedureDetails.FillingDetails(
            surfaces = surfaces,
            notes = notes
        )
        clinicalRepo.saveClinicalFinding(
            patientId = patientId,
            toothNumber = toothNumber,
            findingType = FindingType.CARIES,
            description = notes.ifBlank { "Caries finding for tooth #$toothNumber" },
            details = details,
            existingRecordId = existingId
        )
    }

    suspend fun chartMissingCondition(patientId: String, toothNumber: Int, existingId: String? = null) {
        val details = ProcedureDetails.GeneralProcedureDetails(notes = "Marked as Missing")
        clinicalRepo.saveClinicalCondition(
            patientId = patientId,
            toothNumber = toothNumber,
            procedureType = ProcedureType.MISSING,
            toothStateStatus = ToothStateStatus.MISSING,
            details = details,
            existingRecordId = existingId
        )
    }

    suspend fun chartExistingRestorationCondition(patientId: String, toothNumber: Int, material: String, surfaces: List<String>, notes: String, existingId: String? = null) {
        val details = ProcedureDetails.FillingDetails(
            material = material,
            surfaces = surfaces,
            notes = notes
        )
        clinicalRepo.saveClinicalCondition(
            patientId = patientId,
            toothNumber = toothNumber,
            procedureType = ProcedureType.EXISTING_RESTO,
            toothStateStatus = ToothStateStatus.EXISTING_RESTO,
            details = details,
            existingRecordId = existingId
        )
    }

    suspend fun chartExistingRestorationCondition(patientId: String, toothNumber: Int, material: FillingMaterial, surfaces: List<String>, notes: String, existingId: String? = null) {
        chartExistingRestorationCondition(patientId, toothNumber, material.name, surfaces, notes, existingId)
    }
}
