package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.ui.theme.AppointmentStrings
import com.aoclinic.usecase.appointment.CreateWalkinAppointmentUseCase
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SeatFailureReason {
    object SeatFailed : SeatFailureReason
    object MultipleOpenVisits : SeatFailureReason
    object AmbiguousArrivedAppointments : SeatFailureReason
    object PermissionDenied : SeatFailureReason
    data class StaleOpenVisit(val dateMillis: Long = 0L) : SeatFailureReason
    object Other : SeatFailureReason
}

fun resolveSeatErrorMessage(reason: SeatFailureReason, strings: AppointmentStrings): String {
    return when (reason) {
        is SeatFailureReason.SeatFailed -> strings.error_seat_failed
        is SeatFailureReason.MultipleOpenVisits -> strings.error_multiple_open_visits
        is SeatFailureReason.AmbiguousArrivedAppointments -> strings.error_ambiguous_arrived
        is SeatFailureReason.PermissionDenied -> strings.error_permission_denied_visit
        is SeatFailureReason.StaleOpenVisit -> {
            if (reason.dateMillis > 0L) {
                val formatted = com.aoclinic.system.AOFormatter.formatDate(reason.dateMillis)
                String.format(strings.error_stale_open_visit, formatted)
            } else {
                strings.error_visit_not_opened
            }
        }
        is SeatFailureReason.Other -> strings.error_seat_failed
    }
}

private fun mapErrorToReason(msg: String?): SeatFailureReason {
    val m = msg.orEmpty()
    return when {
        m.contains("MULTIPLE_OPEN_VISITS") -> SeatFailureReason.MultipleOpenVisits
        m.contains("AMBIGUOUS_ARRIVED_APPOINTMENTS") -> SeatFailureReason.AmbiguousArrivedAppointments
        m.startsWith("STALE_OPEN_VISIT|") -> {
            val parts = m.split("|")
            val dateMillis = parts.getOrNull(2)?.toLongOrNull() ?: 0L
            SeatFailureReason.StaleOpenVisit(dateMillis)
        }
        m.contains("PERMISSION_DENIED") -> SeatFailureReason.PermissionDenied
        else -> SeatFailureReason.SeatFailed
    }
}

sealed interface SeatResult {
    object Success : SeatResult
    data class PromptClosePrevious(
        val openVisit: VisitEntity,
        val olderPatientName: String,
        val appointmentId: String,
        val isOlderDay: Boolean = false,
        val visitDateStr: String? = null
    ) : SeatResult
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
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error(SeatFailureReason.SeatFailed)

            val allVisits = encounterRepo.getAllVisitsOnce()
            val openVisits = AppointmentsBoardLogic.openVisits(allVisits)
                .filter { it.patientId != appt.patientId }

            if (openVisits.isNotEmpty()) {
                val allApps = appointmentRepo.getAllAppointmentsOnce()
                val dayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
                val dayEnd = dayStart + 86_400_000L
                val seatedPatientIds = allApps.filter { it.date >= dayStart && it.date < dayEnd && it.contactStatus == "SEATED" }
                    .map { it.patientId }
                    .toSet()

                val seatedOpenVisit = openVisits.find { it.patientId in seatedPatientIds }
                val sameDayOpenVisit = openVisits.filter {
                    AppointmentsBoardLogic.dayStartOf(it.visitDate) == dayStart
                }.maxByOrNull { it.visitDate }

                val targetVisit = seatedOpenVisit ?: sameDayOpenVisit ?: openVisits.maxByOrNull { it.visitDate }

                if (targetVisit != null) {
                    val patientEntity = patientRepo.getPatientByIdOnce(targetVisit.patientId)
                    val olderName = patientEntity?.name?.takeIf { it.isNotBlank() } ?: "unknown_patient"
                    val isOlderDay = AppointmentsBoardLogic.dayStartOf(targetVisit.visitDate) != dayStart
                    val visitDateStr = if (isOlderDay) {
                        AppointmentsBoardLogic.visitOpenedLabel(targetVisit.visitDate, dayStart, java.util.Locale.getDefault())
                    } else null

                    SeatResult.PromptClosePrevious(
                        openVisit = targetVisit,
                        olderPatientName = olderName,
                        appointmentId = appointmentId,
                        isOlderDay = isOlderDay,
                        visitDateStr = visitDateStr
                    )
                } else {
                    seatInternal(appointmentId)
                }
            } else {
                seatInternal(appointmentId)
            }
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to mark seated check: ${e.message}", e)
            SeatResult.Error(mapErrorToReason(e.message))
        }
    }

    suspend fun seatInternal(appointmentId: String): SeatResult {
        return try {
            val now = System.currentTimeMillis()
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error(SeatFailureReason.SeatFailed)
            val todayStart = AppointmentsBoardLogic.dayStartOf(now)
            val apptDayStart = AppointmentsBoardLogic.dayStartOf(appt.date)
            if (appt.isDeleted || appt.contactStatus == "CANCELLED" || appt.contactStatus == "NO_SHOW" || apptDayStart != todayStart) {
                return SeatResult.Error(SeatFailureReason.SeatFailed)
            }
            val newDate = if (appt.nextStep == "Walk-in" && appt.contactStatus == "ARRIVED") {
                AppointmentSchedule.floorToMinute(now)
            } else {
                appt.date
            }
            appointmentRepo.upsertAppointment(
                appt.copy(
                    contactStatus = "SEATED",
                    arrivedAt = appt.arrivedAt ?: now,
                    seatedAt = now,
                    date = newDate,
                    updatedAt = now
                )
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
            it.contactStatus != "CANCELLED" &&
            it.contactStatus != "NO_SHOW" &&
            AppointmentsBoardLogic.dayStartOf(it.date) == todayStart
        }
        val alreadySeatedOrCompleted = todayAppts.any {
            it.contactStatus == "SEATED" || it.contactStatus == "COMPLETED" || it.isCompleted
        }
        if (alreadySeatedOrCompleted) {
            return SeatResult.Success
        }

        val explicitAppt = if (!explicitAppointmentId.isNullOrBlank()) {
            allAppts.find {
                it.id == explicitAppointmentId &&
                it.patientId == patientId &&
                !it.isDeleted &&
                it.contactStatus != "CANCELLED" &&
                it.contactStatus != "NO_SHOW" &&
                AppointmentsBoardLogic.dayStartOf(it.date) == todayStart
            }
        } else null

        val targetAppt = explicitAppt ?: todayAppts.minByOrNull { Math.abs(it.date - now) }

        val allVisits = encounterRepo.getAllVisitsOnce()
        val openVisits = AppointmentsBoardLogic.openVisits(allVisits)
            .filter { it.patientId != patientId }

        if (openVisits.isNotEmpty()) {
            val seatedPatientIds = allAppts.filter { it.date >= todayStart && it.date < todayStart + 86_400_000L && it.contactStatus == "SEATED" }
                .map { it.patientId }
                .toSet()

            val seatedOpenVisit = openVisits.find { it.patientId in seatedPatientIds }
            val sameDayOpenVisit = openVisits.filter {
                AppointmentsBoardLogic.dayStartOf(it.visitDate) == todayStart
            }.maxByOrNull { it.visitDate }

            val targetVisit = seatedOpenVisit ?: sameDayOpenVisit ?: openVisits.maxByOrNull { it.visitDate }

            if (targetVisit != null) {
                val patientEntity = patientRepo.getPatientByIdOnce(targetVisit.patientId)
                val olderName = patientEntity?.name?.takeIf { it.isNotBlank() } ?: "unknown_patient"
                val isOlderDay = AppointmentsBoardLogic.dayStartOf(targetVisit.visitDate) != todayStart
                val visitDateStr = if (isOlderDay) {
                    AppointmentsBoardLogic.visitOpenedLabel(targetVisit.visitDate, todayStart, java.util.Locale.getDefault())
                } else null

                return SeatResult.PromptClosePrevious(
                    openVisit = targetVisit,
                    olderPatientName = olderName,
                    appointmentId = targetAppt?.id.orEmpty(),
                    isOlderDay = isOlderDay,
                    visitDateStr = visitDateStr
                )
            }
        }

        return completeSeatingAfterPrompt(
            promptAppointmentId = targetAppt?.id.orEmpty(),
            patientId = patientId,
            visitId = visitId
        )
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
                is AppResult.Success -> {
                    val todayStart = AppointmentsBoardLogic.dayStartOf(System.currentTimeMillis())
                    val todayEnd = todayStart + 86_400_000L
                    val allAppts = appointmentRepo.getAllAppointmentsOnce()
                    val validAppt = allAppts.filter {
                        it.patientId == patientId &&
                        !it.isDeleted &&
                        it.contactStatus != "CANCELLED" &&
                        it.contactStatus != "NO_SHOW" &&
                        it.date >= todayStart && it.date < todayEnd
                    }.minByOrNull { Math.abs(it.date - System.currentTimeMillis()) }

                    validAppt?.id ?: return SeatResult.Error(SeatFailureReason.SeatFailed)
                }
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
            val newDate = if (appt.nextStep == "Walk-in" && appt.contactStatus == "ARRIVED") {
                AppointmentSchedule.floorToMinute(now)
            } else {
                appt.date
            }
            appointmentRepo.upsertAppointment(
                appt.copy(
                    contactStatus = "SEATED",
                    arrivedAt = appt.arrivedAt ?: now,
                    seatedAt = now,
                    date = newDate,
                    updatedAt = now
                )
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
