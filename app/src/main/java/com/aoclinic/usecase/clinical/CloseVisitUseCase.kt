package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.EncounterStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloseVisitUseCase @Inject constructor(
    private val clinicalRepo: ClinicalRepository,
    private val appointmentRepo: AppointmentRepository
) {
    suspend operator fun invoke(visitId: String): AppResult<Unit> {
        val visit = clinicalRepo.getVisitById(visitId) ?: return AppResult.Error(AppError.DatabaseError("VISIT_NOT_FOUND"))
        val now = System.currentTimeMillis()
        val result = clinicalRepo.upsertVisit(visit.copy(status = EncounterStatus.COMPLETED, isClosed = true, updatedAt = now))
        if (result is AppResult.Error) {
            return result
        }
        val objId = visit.objectiveId
        if (!objId.isNullOrBlank()) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(objId)
                if (appt != null && appt.patientId == visit.patientId) {
                    appointmentRepo.upsertAppointment(
                        appt.copy(
                            contactStatus = "COMPLETED",
                            isCompleted = true,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            } catch (e: Exception) {
                Log.e("CloseVisitUseCase", "Failed to complete appointment for visit ${visit.id}: ${e.message}", e)
            }
        }
        return AppResult.Success(Unit)
    }
}
