package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.domain.AppError
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.EncounterStatus
import com.aoclinic.domain.scheduledEnd
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloseVisitUseCase @Inject constructor(
    private val clinicalRepo: ClinicalRepository,
    private val appointmentRepo: AppointmentRepository
) {
    suspend operator fun invoke(visitId: String, expectedPatientId: String? = null): AppResult<Unit> {
        val visit = clinicalRepo.getVisitById(visitId) ?: return AppResult.Error(AppError.DatabaseError("VISIT_NOT_FOUND"))
        if (!expectedPatientId.isNullOrBlank() && visit.patientId != expectedPatientId) {
            return AppResult.Error(AppError.DatabaseError("PATIENT_MISMATCH"))
        }
        val now = System.currentTimeMillis()

        var apptToComplete: AppointmentEntity? = null
        var finalObjectiveId: String? = visit.objectiveId

        fun isSameDay(d1: Long, d2: Long): Boolean {
            val t1 = if (d1 > 0L) d1 else now
            val t2 = if (d2 > 0L) d2 else now
            return AppointmentsBoardLogic.dayStartOf(t1) == AppointmentsBoardLogic.dayStartOf(t2)
        }

        val objId = visit.objectiveId
        if (!objId.isNullOrBlank()) {
            try {
                val appt = appointmentRepo.getAppointmentByIdOnce(objId)
                if (appt != null &&
                    appt.patientId == visit.patientId &&
                    appt.clinicId == visit.clinicId &&
                    !appt.isDeleted &&
                    !appt.isCompleted &&
                    isSameDay(appt.date, visit.visitDate) &&
                    (appt.contactStatus == "ARRIVED" || appt.contactStatus == "SEATED")
                ) {
                    apptToComplete = appt
                } else {
                    finalObjectiveId = null
                }
            } catch (e: Exception) {
                Log.e("CloseVisitUseCase", "Failed to lookup appointment for visit ${visit.id}: ${e.message}", e)
                finalObjectiveId = null
            }
        }

        if (apptToComplete == null) {
            try {
                val candidate = appointmentRepo.getAllAppointmentsOnce().firstOrNull { appt ->
                    appt.clinicId == visit.clinicId &&
                    appt.patientId == visit.patientId &&
                    !appt.isDeleted &&
                    !appt.isCompleted &&
                    isSameDay(appt.date, visit.visitDate) &&
                    (appt.contactStatus == "ARRIVED" || appt.contactStatus == "SEATED")
                }
                if (candidate != null) {
                    apptToComplete = candidate
                    finalObjectiveId = candidate.id
                }
            } catch (e: Exception) {
                Log.e("CloseVisitUseCase", "Failed to search candidate appointment for visit ${visit.id}: ${e.message}", e)
            }
        }

        val result = clinicalRepo.upsertVisit(
            visit.copy(
                status = EncounterStatus.COMPLETED,
                isClosed = true,
                objectiveId = finalObjectiveId,
                updatedAt = now
            )
        )
        if (result is AppResult.Error) {
            return result
        }

        if (apptToComplete != null) {
            try {
                val scheduledEnd = apptToComplete.scheduledEnd()
                val newDuration = if (scheduledEnd > now) {
                    ((now - apptToComplete.date) / 60_000L).toInt().coerceAtLeast(15)
                } else {
                    apptToComplete.durationMinutes
                }
                appointmentRepo.upsertAppointment(
                    apptToComplete.copy(
                        durationMinutes = newDuration,
                        contactStatus = "COMPLETED",
                        isCompleted = true,
                        updatedAt = now
                    )
                )
            } catch (e: Exception) {
                Log.e("CloseVisitUseCase", "Failed to complete appointment for visit ${visit.id}: ${e.message}", e)
            }
        }

        return AppResult.Success(Unit)
    }
}
