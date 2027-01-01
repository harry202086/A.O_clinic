package com.aoclinic.data.repo

import android.util.Log
import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardLogic
import dagger.Lazy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EncounterRepository @Inject constructor(
    private val db: AppDatabase,
    private val visitDao: VisitDao,
    private val appointmentDao: AppointmentDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val logicalClockProvider: LogicalClockProvider,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val accessPolicy: AccessPolicy
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    fun visitsFlow(patientId: String): Flow<List<VisitEntity>> = sessionManager.session.flatMapLatest { session ->
        val clinicId = session.activeClinicId
        if (session.isAuthorized && clinicId.isNotBlank() && accessPolicy.can(Capability.VISIT_VIEW, session)) {
            visitDao.visitsForPatientInClinic(clinicId, patientId)
        }
        else flowOf(emptyList())
    }

    fun allVisitsFlow(clinicId: String): Flow<List<VisitEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId && accessPolicy.can(Capability.VISIT_VIEW, session)) visitDao.allVisitsFlow(clinicId)
        else flowOf(emptyList())
    }

    fun allVisitsFlow(): Flow<List<VisitEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && accessPolicy.can(Capability.VISIT_VIEW, session)) visitDao.allVisitsFlow(session.activeClinicId)
        else flowOf(emptyList())
    }

    fun getPatientLastVisits(clinicId: String) = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId && accessPolicy.can(Capability.VISIT_VIEW, session)) visitDao.getPatientLastVisits(clinicId)
        else flowOf(emptyList())
    }

    fun visitsForDateFlow(startOfDay: Long, endOfDay: Long): Flow<List<VisitEntity>> = sessionManager.session.flatMapLatest { session ->
        val clinicId = session.activeClinicId
        if (session.isAuthorized && clinicId.isNotBlank() && accessPolicy.can(Capability.VISIT_VIEW, session)) {
            visitDao.visitsForDate(clinicId, startOfDay, endOfDay)
        }
        else flowOf(emptyList())
    }

    suspend fun getAllVisitsOnce(): List<VisitEntity> {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        if (!session.isAuthorized || clinicId.isBlank() || !accessPolicy.can(Capability.VISIT_VIEW, session)) return emptyList()
        return visitDao.getAllOnce(clinicId)
    }

    suspend fun getVisitsByPatientOnce(patientId: String): List<VisitEntity> {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        if (!session.isAuthorized || clinicId.isBlank() || !accessPolicy.can(Capability.VISIT_VIEW, session)) return emptyList()
        return visitDao.getByPatientIdOnce(clinicId, patientId)
    }

    suspend fun getVisitsSinceOnce(since: Long): List<VisitEntity> {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        if (!session.isAuthorized || clinicId.isBlank() || !accessPolicy.can(Capability.VISIT_VIEW, session)) return emptyList()
        return visitDao.getVisitsSince(clinicId, since)
    }

    suspend fun getVisitById(id: String): VisitEntity? {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        if (!session.isAuthorized || clinicId.isBlank() || !accessPolicy.can(Capability.VISIT_VIEW, session)) return null
        return visitDao.getById(clinicId, id)
    }

    fun visitFlow(id: String): Flow<VisitEntity?> = sessionManager.session.flatMapLatest { session ->
        val clinicId = session.activeClinicId
        if (session.isAuthorized && clinicId.isNotBlank() && accessPolicy.can(Capability.VISIT_VIEW, session)) {
            visitDao.observeById(clinicId, id)
        }
        else flowOf(null)
    }

    suspend fun checkNoStaleOpenVisit(patientId: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isNullOrBlank()) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: No active authorized ClinicSession found."))
        }
        val clinicId = session.activeClinicId

        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis

        val activeVisits = visitDao.getByPatientIdOnce(patientId).filter {
            it.clinicId == clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted
        }

        val staleVisit = activeVisits.find { it.visitDate < startOfToday }
        if (staleVisit != null) {
            return AppResult.Error(AppError.ConflictError("STALE_OPEN_VISIT|${staleVisit.id}|${staleVisit.visitDate}"))
        }

        return AppResult.Success(Unit)
    }

    suspend fun resolveOrCreateActiveVisit(patientId: String, explicitAppointmentId: String? = null): AppResult<VisitEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isNullOrBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        if (!accessPolicy.can(Capability.VISIT_CREATE, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.VISIT_CREATE"))
        }
        val clinicId = session.activeClinicId

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val activeVisits = visitDao.getByPatientIdOnce(patientId).filter { 
                        it.clinicId == clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted 
                    }

                    val targetAppointmentId = if (explicitAppointmentId != null) {
                        val appointment = appointmentDao.getByIdOnce(explicitAppointmentId)
                        if (appointment == null || appointment.patientId != patientId || appointment.clinicId != clinicId) {
                            throw IllegalStateException("SECURITY_VIOLATION: Invalid or unauthorized appointment ID: $explicitAppointmentId")
                        }
                        val referenceDate = activeVisits.firstOrNull { it.objectiveId == explicitAppointmentId }?.visitDate
                            ?: activeVisits.firstOrNull()?.visitDate
                            ?: now
                        val sameDay = appointment.date <= 0L || referenceDate <= 0L ||
                                AppointmentsBoardLogic.dayStartOf(appointment.date) == AppointmentsBoardLogic.dayStartOf(referenceDate)
                        val validStatus = (appointment.contactStatus == "ARRIVED" || appointment.contactStatus == "SEATED") &&
                                !appointment.isDeleted && !appointment.isCompleted
                        if (sameDay && validStatus) {
                            explicitAppointmentId
                        } else {
                            null
                        }
                    } else if (activeVisits.size > 1) {
                        null
                    } else {
                        val referenceDate = activeVisits.firstOrNull()?.visitDate ?: now
                        val arrivedAppts = appointmentDao.forPatientOnce(clinicId, patientId).filter {
                            (it.contactStatus == "ARRIVED" || it.contactStatus == "SEATED") &&
                                    !it.isDeleted && !it.isCompleted &&
                                    (it.date <= 0L || referenceDate <= 0L ||
                                     AppointmentsBoardLogic.dayStartOf(it.date) == AppointmentsBoardLogic.dayStartOf(referenceDate) ||
                                     (it.arrivedAt != null && AppointmentsBoardLogic.dayStartOf(it.arrivedAt!!) == AppointmentsBoardLogic.dayStartOf(referenceDate)))
                        }
                        when {
                            arrivedAppts.size == 1 -> arrivedAppts.first().id
                            arrivedAppts.size > 1 -> {
                                val ids = arrivedAppts.map { it.id }
                                throw IllegalStateException("AMBIGUOUS_ARRIVED_APPOINTMENTS: Patient $patientId has multiple ARRIVED appointments: $ids. Explicit appointment selection is required.")
                            }
                            else -> null
                        }
                    }

                    val visit = when {
                        activeVisits.size == 1 -> {
                            val open = activeVisits.first()
                            if (open.objectiveId == null && targetAppointmentId != null) {
                                open.copy(objectiveId = targetAppointmentId)
                            } else {
                                open
                            }
                        }
                        activeVisits.size > 1 -> {
                            activeVisits.find { it.objectiveId == targetAppointmentId }
                                ?: throw IllegalStateException(
                                    "MULTIPLE_OPEN_VISITS: Patient $patientId already has " +
                                        activeVisits.size + " open visits: " + activeVisits.map { it.id } +
                                        ". Close one before starting another."
                                )
                        }
                        else -> VisitEntity(
                            patientId = patientId,
                            clinicId = clinicId,
                            objectiveId = targetAppointmentId,
                            visitDate = now,
                            status = EncounterStatus.OPEN,
                            attendingProviderId = null
                        )
                    }
                    
                    if (!visit.isClosed && visit.status != EncounterStatus.COMPLETED) {
                        val existingInDb = visitDao.getByIdOnce(visit.clinicId, visit.id)
                        if (existingInDb == null) {
                            val existingOpen = visitDao.getByPatientIdOnce(visit.patientId).find {
                                it.clinicId == visit.clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted && it.id != visit.id
                            }
                            if (existingOpen != null) {
                                throw IllegalStateException("MULTIPLE_OPEN_VISITS: Patient ${visit.patientId} already has open visit ${existingOpen.id}")
                            }
                        }
                    }
                    visitDao.upsert(visit)
                    AppResult.Success(visit)
                }
            }
        } catch (e: Exception) {
            val msg = e.message ?: ""
            if (msg.startsWith("PERMISSION_DENIED")) {
                AppResult.Error(AppError.AuthError(msg))
            } else if (msg.startsWith("MULTIPLE_OPEN_VISITS") || msg.startsWith("AMBIGUOUS_ARRIVED_APPOINTMENTS")) {
                AppResult.Error(AppError.ConflictError(msg))
            } else {
                AppResult.Error(AppError.DatabaseError("Failed to resolve active visit: $msg", e))
            }
        }
    }

    suspend fun upsertVisit(visit: VisitEntity) {
        if (!visit.isClosed && visit.status != EncounterStatus.COMPLETED) {
            val existingInDb = visitDao.getByIdOnce(visit.clinicId, visit.id)
            if (existingInDb == null) {
                val existingOpen = visitDao.getByPatientIdOnce(visit.patientId).find {
                    it.clinicId == visit.clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted && it.id != visit.id
                }
                if (existingOpen != null) {
                    throw IllegalStateException("MULTIPLE_OPEN_VISITS: Patient ${visit.patientId} already has open visit ${existingOpen.id}")
                }
            }
        }
        visitDao.upsert(visit)
    }
}
