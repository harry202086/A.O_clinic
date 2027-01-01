package com.aoclinic.usecase.appointment

import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.SessionManager
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CreateWalkinAppointmentUseCase @Inject constructor(
    private val appointmentRepo: AppointmentRepository,
    private val sessionManager: SessionManager
) {
    suspend operator fun invoke(patientId: String, patientName: String): AppResult<AppointmentEntity> {
        val clinicId = sessionManager.session.value.activeClinicId
        val allAppts = appointmentRepo.getAllAppointmentsOnce()
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = start + 86400000L

        val candidates = allAppts.filter {
            it.patientId == patientId &&
            it.date in start until end &&
            !it.isDeleted &&
            !it.isCompleted &&
            (it.contactStatus == "PENDING" || it.contactStatus == "BOOKED" || it.contactStatus == "ARRIVED")
        }
        val existing = candidates.minByOrNull { Math.abs(it.date - System.currentTimeMillis()) }
        if (existing != null) {
            if (existing.contactStatus == "SEATED") {
                return AppResult.Success(existing)
            }
            val updated = existing.copy(
                contactStatus = "ARRIVED",
                arrivedAt = existing.arrivedAt ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            appointmentRepo.upsertAppointment(updated, allowOverlap = true)
            return AppResult.Success(updated)
        }

        val now = System.currentTimeMillis()
        val walkin = AppointmentEntity(
            id = IdGenerator.appointment(),
            clinicId = clinicId,
            patientId = patientId,
            patientName = patientName,
            date = AppointmentSchedule.floorToMinute(now),
            arrivedAt = now,
            contactStatus = "ARRIVED",
            nextStep = "Walk-in"
        )
        appointmentRepo.upsertAppointment(walkin, allowOverlap = true)
        return AppResult.Success(walkin)
    }
}
