package com.aoclinic.data.repo

import com.aoclinic.data.db.AppointmentEntity
import kotlinx.coroutines.flow.Flow

interface AppointmentRepository {
    fun allAppointmentsFlow(): Flow<List<AppointmentEntity>>
    fun upcomingAppointmentsFlow(): Flow<List<AppointmentEntity>>
    fun patientAppointmentsFlow(patientId: String): Flow<List<AppointmentEntity>>
    fun waitingRoomQueueFlow(): Flow<List<AppointmentEntity>>
    suspend fun getAllAppointmentsOnce(): List<AppointmentEntity>
    suspend fun getAppointmentByIdOnce(id: String): AppointmentEntity?
    suspend fun upsertAppointment(a: AppointmentEntity, allowOverlap: Boolean = false)
    suspend fun upsertAppointmentLocallyOnly(a: AppointmentEntity, allowOverlap: Boolean = false)
    suspend fun deleteAppointment(id: String)
    suspend fun deleteAppointmentLocallyOnly(id: String)
    suspend fun conflictingAppointments(startAt: Long, endAt: Long, excludeId: String = ""): List<AppointmentEntity>
    suspend fun checkAppointmentOverlap(clinicId: String, startAt: Long, durationMinutes: Int, excludeId: String = ""): List<AppointmentEntity>
}
