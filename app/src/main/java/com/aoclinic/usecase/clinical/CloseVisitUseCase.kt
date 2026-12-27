package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.scheduledEnd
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
                    val scheduledEnd = appt.scheduledEnd()
                    val newDuration = if (scheduledEnd > now) {
                        val elapsed = ((now - appt.date) / 60_000L).toInt().coerceAtLeast(15)
                        elapsed
                    } else {
                        appt.durationMinutes
                    }
                    appointmentRepo.upsertAppointment(
                        appt.copy(
                            durationMinutes = newDuration,
                            contactStatus = "COMPLETED",
                            isCompleted = true,
                            updatedAt = now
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
