package com.aoclinic.usecase.patient

import com.aoclinic.data.repo.*
import com.aoclinic.domain.PatientLongitudinalSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GetPatientLongitudinalProfileUseCase @Inject constructor(
    private val allergyRepo: PatientAllergyRepository,
    private val medicationRepo: PatientMedicationRepository,
    private val conditionRepo: PatientConditionRepository,
    private val riskRepo: PatientRiskRepository,
    private val surgicalHistoryRepo: PatientSurgicalHistoryRepository,
) {
    operator fun invoke(clinicId: String, patientId: String): Flow<PatientLongitudinalSummary> {
        val f1 = allergyRepo.getAllergiesForPatient(clinicId, patientId)
        val f2 = medicationRepo.getMedicationsForPatient(clinicId, patientId)
        val f3 = conditionRepo.getConditionsForPatient(clinicId, patientId)
        val f4 = riskRepo.getRisksForPatient(clinicId, patientId)
        val f5 = surgicalHistoryRepo.getSurgicalHistoryForPatient(clinicId, patientId)

        return combine(f1, f2, f3, f4, f5) { a, m, c, r, s ->
            PatientLongitudinalSummary(
                allergies = a,
                medications = m,
                conditions = c,
                risks = r,
                surgicalHistories = s,
            )
        }
    }
}
