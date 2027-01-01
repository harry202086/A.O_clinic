package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentDao
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import com.aoclinic.domain.AppointmentSchedule
import com.aoclinic.domain.withEffectiveDuration
import com.aoclinic.domain.withMinuteAlignedDate
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppointmentRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val appointmentDao: AppointmentDao,
    private val sessionManager: SessionManager,
    private val syncManagerLazy: Lazy<SyncManager>
) : AppointmentRepository {

    private val syncManager: SyncManager get() = syncManagerLazy.get()

    private fun resolveActiveClinicId(): String {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            throw IllegalStateException("SECURITY_VIOLATION: No authorized active clinic session for appointment operation")
        }
        return session.activeClinicId
    }

    override fun allAppointmentsFlow(): Flow<List<AppointmentEntity>> {
        val clinicId = resolveActiveClinicId()
        return appointmentDao.all(clinicId)
    }

    override fun waitingRoomQueueFlow(): Flow<List<AppointmentEntity>> {
        val clinicId = resolveActiveClinicId()
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = start + 86400000L
        return appointmentDao.waitingRoomQueue(clinicId, start, end)
    }

    override fun upcomingAppointmentsFlow(): Flow<List<AppointmentEntity>> {
        val clinicId = resolveActiveClinicId()
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return appointmentDao.allUpcoming(clinicId, todayStart)
    }

    override fun patientAppointmentsFlow(patientId: String): Flow<List<AppointmentEntity>> {
        val clinicId = resolveActiveClinicId()
        return appointmentDao.forPatientFlow(clinicId, patientId)
    }

    override suspend fun getAllAppointmentsOnce(): List<AppointmentEntity> {
        val clinicId = resolveActiveClinicId()
        return appointmentDao.getAllOnce(clinicId)
    }

    override suspend fun getAppointmentByIdOnce(id: String): AppointmentEntity? {
        val clinicId = resolveActiveClinicId()
        return appointmentDao.getByIdOnce(clinicId, id)
    }

    override suspend fun conflictingAppointments(startAt: Long, endAt: Long, excludeId: String): List<AppointmentEntity> {
        val clinicId = resolveActiveClinicId()
        return appointmentDao.overlapping(
            clinicId,
            AppointmentSchedule.floorToMinute(startAt),
            AppointmentSchedule.floorToMinute(endAt),
            excludeId,
            AppointmentSchedule.DEFAULT_DURATION_MINUTES
        )
    }

    override suspend fun checkAppointmentOverlap(
        clinicId: String,
        startAt: Long,
        durationMinutes: Int,
        excludeId: String
    ): List<AppointmentEntity> {
        val cid = clinicId.ifBlank { resolveActiveClinicId() }
        val duration = if (durationMinutes > 0) durationMinutes else AppointmentSchedule.DEFAULT_DURATION_MINUTES
        val endAt = startAt + duration * 60_000L
        return db.withTransaction {
            val overlaps = appointmentDao.overlapping(
                cid,
                AppointmentSchedule.floorToMinute(startAt),
                AppointmentSchedule.floorToMinute(endAt),
                excludeId,
                duration
            )
            overlaps.filter {
                it.id != excludeId &&
                !it.isDeleted &&
                it.contactStatus != "CANCELLED" &&
                it.contactStatus != "NO_SHOW" &&
                it.contactStatus != "COMPLETED"
            }
        }
    }

    override suspend fun upsertAppointment(a: AppointmentEntity, allowOverlap: Boolean) {
        val clinicId = resolveActiveClinicId()
        val existing = appointmentDao.getByIdOnce(clinicId, a.id)

        if (a.contactStatus == "COMPLETED") {
            val openVisit = db.visitDao().getOpenVisitForAppointmentOnce(clinicId, a.id)
            if (openVisit != null) {
                throw IllegalStateException("CANONICAL_GUARD_VIOLATION: Cannot operationally complete appointment '${a.id}' while linked visit/encounter '${openVisit.id}' is still open.")
            }
        }

        val resolvedArrivedAt = when {
            a.contactStatus == "ARRIVED" || a.contactStatus == "SEATED" -> existing?.arrivedAt ?: a.arrivedAt ?: System.currentTimeMillis()
            else -> a.arrivedAt
        }

        val newVersion = maxOf(existing?.version ?: 0L, a.version) + 1L
        val now = System.currentTimeMillis()

        val entityToSave = if (a.clinicId.isBlank() || a.clinicId == "DEFAULT_CLINIC") {
            a.copy(clinicId = clinicId, arrivedAt = resolvedArrivedAt, version = newVersion, updatedAt = now)
        } else {
            if (a.clinicId != clinicId) {
                throw IllegalStateException("SECURITY_VIOLATION: Appointment clinicId (${a.clinicId}) does not match active session clinicId ($clinicId)")
            }
            a.copy(arrivedAt = resolvedArrivedAt, version = newVersion, updatedAt = now)
        }

        val normalized = entityToSave.withEffectiveDuration().withMinuteAlignedDate()

        db.withTransaction {
            val isExempt = allowOverlap ||
                           normalized.contactStatus == "ARRIVED" ||
                           normalized.contactStatus == "SEATED" ||
                           normalized.nextStep == "Walk-in" ||
                           normalized.notes.contains("Walk-in")

            if (!isExempt && !normalized.isDeleted && normalized.contactStatus != "CANCELLED" && normalized.contactStatus != "NO_SHOW") {
                val duration = if (normalized.durationMinutes > 0) normalized.durationMinutes else AppointmentSchedule.DEFAULT_DURATION_MINUTES
                val endAt = normalized.date + duration * 60_000L
                val overlaps = appointmentDao.overlapping(
                    clinicId,
                    AppointmentSchedule.floorToMinute(normalized.date),
                    AppointmentSchedule.floorToMinute(endAt),
                    normalized.id,
                    duration
                )
                val conflicting = overlaps.filter {
                    it.id != normalized.id &&
                    !it.isDeleted &&
                    it.contactStatus != "CANCELLED" &&
                    it.contactStatus != "NO_SHOW" &&
                    it.contactStatus != "COMPLETED"
                }
                if (conflicting.isNotEmpty()) {
                    throw IllegalStateException("APPOINTMENT_CONFLICT")
                }
            }

            val rowId = appointmentDao.upsert(normalized)
            if (existing != null) {
                val oldDay = AppointmentsBoardLogic.dayStartOf(existing.date)
                val newDay = AppointmentsBoardLogic.dayStartOf(normalized.date)
                if (oldDay != newDay) {
                    val openVisit = db.visitDao().getOpenVisitForAppointmentOnce(clinicId, normalized.id)
                    if (openVisit != null && !openVisit.isClosed) {
                        db.visitDao().upsert(openVisit.copy(visitDate = normalized.date, updatedAt = now))
                    }
                }
            }
            if (rowId != -1L) {
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = normalized.id,
                        collection = "appointments",
                        documentId = normalized.id,
                        clinicId = clinicId,
                        dataJson = "",
                        createdAt = if (normalized.date > 0) normalized.date else System.currentTimeMillis(),
                        isDelete = false
                    )
                )
            }
        }
        try {
            syncManager.pushAppointment(normalized)
            db.pendingPushDao().updateStatus(normalized.id, PendingPushStatus.SYNCED)
        } catch (_: Exception) {}
    }

    override suspend fun upsertAppointmentLocallyOnly(a: AppointmentEntity, allowOverlap: Boolean) {
        val clinicId = resolveActiveClinicId()
        val existing = appointmentDao.getByIdOnce(clinicId, a.id)
        val resolvedArrivedAt = when {
            a.contactStatus == "ARRIVED" || a.contactStatus == "SEATED" -> existing?.arrivedAt ?: a.arrivedAt ?: System.currentTimeMillis()
            else -> a.arrivedAt
        }
        val entityToSave = if (a.clinicId.isBlank() || a.clinicId == "DEFAULT_CLINIC") {
            a.copy(clinicId = clinicId, arrivedAt = resolvedArrivedAt)
        } else {
            a.copy(arrivedAt = resolvedArrivedAt)
        }
        val normalized = entityToSave.withEffectiveDuration().withMinuteAlignedDate()
        db.withTransaction {
            val isExempt = allowOverlap ||
                           normalized.contactStatus == "ARRIVED" ||
                           normalized.contactStatus == "SEATED" ||
                           normalized.nextStep == "Walk-in" ||
                           normalized.notes.contains("Walk-in")

            if (!isExempt && !normalized.isDeleted && normalized.contactStatus != "CANCELLED" && normalized.contactStatus != "NO_SHOW") {
                val duration = if (normalized.durationMinutes > 0) normalized.durationMinutes else AppointmentSchedule.DEFAULT_DURATION_MINUTES
                val endAt = normalized.date + duration * 60_000L
                val overlaps = appointmentDao.overlapping(
                    clinicId,
                    AppointmentSchedule.floorToMinute(normalized.date),
                    AppointmentSchedule.floorToMinute(endAt),
                    normalized.id,
                    duration
                )
                val conflicting = overlaps.filter {
                    it.id != normalized.id &&
                    !it.isDeleted &&
                    it.contactStatus != "CANCELLED" &&
                    it.contactStatus != "NO_SHOW" &&
                    it.contactStatus != "COMPLETED"
                }
                if (conflicting.isNotEmpty()) {
                    throw IllegalStateException("APPOINTMENT_CONFLICT")
                }
            }
            appointmentDao.upsert(normalized)
        }
    }

    override suspend fun deleteAppointment(id: String) {
        val clinicId = resolveActiveClinicId()
        val existing = appointmentDao.getAnyByIdOnce(clinicId, id) ?: return
        val now = System.currentTimeMillis()
        val userId = sessionManager.session.value.uid
        val updated = existing.copy(
            isDeleted = true,
            deletedAt = now,
            deletedBy = userId,
            updatedAt = now,
            version = existing.version + 1
        )
        db.withTransaction {
            appointmentDao.upsert(updated)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = id,
                    collection = "appointments",
                    documentId = id,
                    clinicId = clinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = false
                )
            )
        }
        try {
            syncManager.pushAppointment(updated)
            db.pendingPushDao().updateStatus(id, PendingPushStatus.SYNCED)
        } catch (_: Exception) {}
    }

    override suspend fun deleteAppointmentLocallyOnly(id: String) {
        val clinicId = resolveActiveClinicId()
        appointmentDao.delete(clinicId, id)
    }
}
