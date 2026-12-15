package com.aoclinic.usecase.patient

import android.util.Log
import com.aoclinic.data.repo.PatientRiskRepository
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReevaluatePatientRisksUseCase @Inject constructor(
    private val riskRepoLazy: Lazy<PatientRiskRepository>
) {
    private val riskRepo: PatientRiskRepository get() = riskRepoLazy.get()

    suspend operator fun invoke(patientId: String) {
        try {
            if (patientId.isNotBlank()) {
                riskRepo.reevaluateRisksForPatient(patientId)
            }
        } catch (e: Exception) {
            Log.e("ReevaluatePatientRisks", "Failed to reevaluate risks: ${e.message}", e)
        }
    }
}
