package com.aoclinic.usecase.clinical

import android.util.Log
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.EncounterRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.*
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.SessionManager
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SeatResult {
    object Success : SeatResult
    data class PromptClosePrevious(
        val openVisit: VisitEntity,
        val olderPatientName: String,
        val appointmentId: String,
        val isOlderDay: Boolean = false,
        val visitDateStr: String? = null
    ) : SeatResult
    data class Error(val message: String) : SeatResult
}

@Singleton
class SeatPatientUseCase @Inject constructor(
    private val appointmentRepo: AppointmentRepository,
    private val encounterRepo: EncounterRepository,
    private val patientRepo: PatientRepository,
    private val sessionManager: SessionManager,
    private val closeVisitUseCase: CloseVisitUseCase
) {
    suspend operator fun invoke(appointmentId: String): SeatResult {
        return checkAndSeat(appointmentId)
    }

    suspend fun checkAndSeat(appointmentId: String): SeatResult {
        return try {
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error("Error: Appointment not found")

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
                    val olderName = patientEntity?.name ?: "Unknown Patient"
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
            SeatResult.Error(e.message ?: "Error: Failed to mark seated")
        }
    }

    suspend fun seatInternal(appointmentId: String, explicitVisitId: String? = null): SeatResult {
        return try {
            val now = System.currentTimeMillis()
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error("Appointment not found")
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
            val res = encounterRepo.resolveOrCreateActiveVisit(appt.patientId, explicitVisitId ?: appointmentId)
            if (res is AppResult.Error) {
                return SeatResult.Error(res.error.message)
            }
            SeatResult.Success
        } catch (e: Exception) {
            Log.e("SeatPatientUseCase", "Failed to mark seated: ${e.message}", e)
            SeatResult.Error(e.message ?: "Failed to mark seated")
        }
    }

    suspend fun seatForProcedureSave(
        patientId: String,
        savedStatus: RecordStatus,
        visitId: String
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
            AppointmentsBoardLogic.dayStartOf(it.date) == todayStart
        }
        val alreadySeatedOrCompleted = todayAppts.any {
            it.contactStatus == "SEATED" || it.contactStatus == "COMPLETED" || it.isCompleted
        }
        if (alreadySeatedOrCompleted) {
            return SeatResult.Success
        }

        val targetAppt = todayAppts.minByOrNull { Math.abs(it.date - now) }
        val appointmentId = if (targetAppt != null) {
            targetAppt.id
        } else {
            val patient = patientRepo.getPatientByIdOnce(patientId)
            val patientName = patient?.name ?: "Unknown Patient"
            val newApptId = IdGenerator.appointment()
            val walkin = AppointmentEntity(
                id = newApptId,
                clinicId = visit.clinicId,
                patientId = patientId,
                patientName = patientName,
                date = AppointmentSchedule.floorToMinute(now),
                arrivedAt = now,
                contactStatus = "ARRIVED",
                nextStep = "Walk-in"
            )
            appointmentRepo.upsertAppointment(walkin)
            newApptId
        }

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
                val olderName = patientEntity?.name ?: "Unknown Patient"
                val isOlderDay = AppointmentsBoardLogic.dayStartOf(targetVisit.visitDate) != todayStart
                val visitDateStr = if (isOlderDay) {
                    AppointmentsBoardLogic.visitOpenedLabel(targetVisit.visitDate, todayStart, java.util.Locale.getDefault())
                } else null

                return SeatResult.PromptClosePrevious(
                    openVisit = targetVisit,
                    olderPatientName = olderName,
                    appointmentId = appointmentId,
                    isOlderDay = isOlderDay,
                    visitDateStr = visitDateStr
                )
            }
        }

        return executeSeatingAndLinkVisit(appointmentId, visitId)
    }

    suspend fun executeSeatingAndLinkVisit(appointmentId: String, visitId: String): SeatResult {
        return try {
            val now = System.currentTimeMillis()
            val appt = appointmentRepo.getAppointmentByIdOnce(appointmentId)
                ?: return SeatResult.Error("Appointment not found")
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
            SeatResult.Error(e.message ?: "Failed to seat patient")
        }
    }
}
