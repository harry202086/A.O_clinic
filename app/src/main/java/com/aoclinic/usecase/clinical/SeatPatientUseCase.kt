package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SeatFailureReason {
    object SeatFailed : SeatFailureReason
    object MultipleOpenVisits : SeatFailureReason
    object AmbiguousArrivedAppointments : SeatFailureReason
    object PermissionDenied : SeatFailureReason
    data class StaleOpenVisit(val visitId: String = "", val dateMillis: Long = 0L) : SeatFailureReason
    object Other : SeatFailureReason
}

private fun mapErrorToReason(msg: String?): SeatFailureReason {
    val m = msg.orEmpty()
    return when {
        m.contains("MULTIPLE_OPEN_VISITS") -> SeatFailureReason.MultipleOpenVisits
        m.contains("AMBIGUOUS_ARRIVED_APPOINTMENTS") -> SeatFailureReason.AmbiguousArrivedAppointments
        m.startsWith("STALE_OPEN_VISIT|") -> {
            val parts = m.split("|")
            val visitId = parts.getOrNull(1).orEmpty()
            val dateMillis = parts.getOrNull(2)?.toLongOrNull() ?: 0L
            SeatFailureReason.StaleOpenVisit(visitId, dateMillis)
        }
        m.contains("PERMISSION_DENIED") -> SeatFailureReason.PermissionDenied
        else -> SeatFailureReason.SeatFailed
    }
}

sealed interface SeatResult {
    object Success : SeatResult
    data class Error(val reason: SeatFailureReason) : SeatResult
}

@Singleton
class SeatPatientUseCase @Inject constructor(
    private val appointmentRepo: AppointmentRepository,
    private val encounterRepo: EncounterRepository,
    private val patientRepo: PatientRepository,
    private val createWalkinAppointmentUseCase: CreateWalkinAppointmentUseCase
) {
    suspend fun checkAndSeat(appointmentId: String): SeatResult {
        return try {
            if (appointmentId.isBlank()) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            seatInternal(appointmentId)
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to mark seated check: ${e.message}", e)
            SeatResult.Error(mapErrorToReason(e.message))
        }
    }

    suspend fun seatInternal(appointmentId: String, bypassStaleCheck: Boolean = false): SeatResult {
        return try {
            if (appointmentId.isBlank()) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            val now = System.currentTimeMillis()
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error(SeatFailureReason.SeatFailed)
            val todayStart = AppointmentsBoardLogic.dayStartOf(now)
            val apptDayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
            if (appt.isDeleted || appt.contactStatus == "CANCELLED" || appt.contactStatus == "NO_SHOW" || apptDayStart != todayStart) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            if (!bypassStaleCheck) {
                val staleRes = encounterRepo.checkNoStaleOpenVisit(appt.patientId)
                if (staleRes is AppResult.Error) {
                    return SeatResult.Error(mapErrorToReason(staleRes.error.message))
                }
            }
            appointmentRepo.upsertAppointment(
                appt.copy(
                    contactStatus = "SEATED",
                    arrivedAt = appt.arrivedAt ?: now,
                    seatedAt = now,
                    updatedAt = now
                ),
                allowOverlap = true
            )
            val res = encounterRepo.resolveOrCreateActiveVisit(appt.patientId, appointmentId)
            if (res is AppResult.Error) {
                return SeatResult.Error(mapErrorToReason(res.error.message))
            }
            SeatResult.Success
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to mark seated: ${e.message}", e)
            SeatResult.Error(mapErrorToReason(e.message))
        }
    }

    suspend fun seatForProcedureSave(
        patientId: String,
        savedStatus: RecordStatus,
        visitId: String,
        explicitAppointmentId: String? = null
    ): SeatResult {
        return try {
            if (patientId.isBlank() || visitId.isBlank()) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            if (savedStatus == RecordStatus.PROPOSED) {
                return SeatResult.Success
            }
            val visit = encounterRepo.getVisitById(visitId) ?: return SeatResult.Success
            if (visit.isClosed || visit.status == EncounterStatus.COMPLETED) {
                return SeatResult.Success
            }
            val now = System.currentTimeMillis()
            val todayStart = AppointmentsBoardLogic.dayStartOf(now)
            val visitDayStart = AppointmentsBoardLogic.dayStartOf(visit.visitDate)
            if (visitDayStart != todayStart) {
                return SeatResult.Success
            }

            val allAppts = appointmentRepo.getAllAppointmentsOnce()
            val todayAppts = allAppts.filter {
                it.clinicId == visit.clinicId &&
                it.patientId == patientId &&
                !it.isDeleted &&
                !it.isCompleted &&
                it.contactStatus != "COMPLETED" &&
                it.contactStatus != "CANCELLED" &&
                it.contactStatus != "NO_SHOW" &&
                AppointmentsBoardLogic.dayStartOf(it.date) == todayStart
            }

            val explicitAppt = if (!explicitAppointmentId.isNullOrBlank()) {
                allAppts.find {
                    it.id == explicitAppointmentId &&
                    it.patientId == patientId &&
                    !it.isDeleted &&
                    !it.isCompleted &&
                    it.contactStatus != "COMPLETED" &&
                    it.contactStatus != "CANCELLED" &&
                    it.contactStatus != "NO_SHOW" &&
                    AppointmentsBoardLogic.dayStartOf(it.date) == todayStart
                }
            } else null

            val targetAppt = if (explicitAppt != null) {
                explicitAppt
            } else if (todayAppts.size == 1) {
                todayAppts.first()
            } else if (todayAppts.size > 1) {
                return SeatResult.Error(SeatFailureReason.AmbiguousArrivedAppointments)
            } else {
                null
            }

            completeSeatingAfterPrompt(
                promptAppointmentId = targetAppt?.id.orEmpty(),
                patientId = patientId,
                visitId = visitId
            )
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to seat for procedure save: ${e.message}", e)
            SeatResult.Error(mapErrorToReason(e.message))
        }
    }

    suspend fun completeSeatingAfterPrompt(
        promptAppointmentId: String,
        patientId: String,
        visitId: String
    ): SeatResult {
        val finalApptId = if (promptAppointmentId.isNotBlank()) {
            promptAppointmentId
        } else {
            val patient = patientRepo.getPatientByIdOnce(patientId)
            val patientName = patient?.name.orEmpty()
            when (val walkinRes = createWalkinAppointmentUseCase(patientId, patientName)) {
                is AppResult.Success -> walkinRes.data.id
                is AppResult.Error -> return SeatResult.Error(mapErrorToReason(walkinRes.error.message))
            }
        }

        val appt = appointmentRepo.getAppointmentByIdOnce(finalApptId)
            ?: return SeatResult.Error(SeatFailureReason.SeatFailed)
        val todayStart = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis())
        val apptDayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
        if (appt.isDeleted || appt.contactStatus == "CANCELLED" || appt.contactStatus == "NO_SHOW" || apptDayStart != todayStart) {
            return SeatResult.Error(SeatFailureReason.SeatFailed)
        }

        return executeSeatingAndLinkVisit(finalApptId, visitId)
    }

    suspend fun executeSeatingAndLinkVisit(appointmentId: String, visitId: String): SeatResult {
        return try {
            val now = System.currentTimeMillis()
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error(SeatFailureReason.SeatFailed)
            val todayStart = AppointmentsBoardLogic.dayStartOf(now)
            val apptDayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
            if (appt.isDeleted || appt.contactStatus == "CANCELLED" || appt.contactStatus == "NO_SHOW" || apptDayStart != todayStart) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            val staleRes = encounterRepo.checkNoStaleOpenVisit(appt.patientId)
            if (staleRes is AppResult.Error) {
                return SeatResult.Error(mapErrorToReason(staleRes.error.message))
            }
            appointmentRepo.upsertAppointment(
                appt.copy(
                    contactStatus = "SEATED",
                    arrivedAt = appt.arrivedAt ?: now,
                    seatedAt = now,
                    updatedAt = now
                ),
                allowOverlap = true
            )
            val visit = encounterRepo.getVisitById(visitId)
            if (visit != null) {
                encounterRepo.upsertVisit(visit.copy(objectiveId = appointmentId, updatedAt = now))
            } else {
                encounterRepo.resolveOrCreateActiveVisit(appt.patientId, appointmentId)
            }
            SeatResult.Success
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to execute seating and link visit: ${e.message}", e)
            SeatResult.Error(mapErrorToReason(e.message))
        }
    }
}
