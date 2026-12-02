package com.aoclinic.domain

import androidx.room.withTransaction
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.SyncConflictEntity
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.PatientRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

enum class ResolutionChoice {
    LOCAL,
    REMOTE
}

@Singleton
class ConflictResolver @Inject constructor(
    private val db: AppDatabase,
    private val appointmentRepository: AppointmentRepository,
    private val patientRepository: PatientRepository
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun unresolved(clinicId: String): Flow<List<SyncConflictEntity>> {
        return db.syncConflictDao().unresolvedFlow(clinicId).map { list ->
            list.filter { it.collection == "appointments" || it.collection == "patients" }
        }
    }

    suspend fun resolve(conflictId: String, keep: ResolutionChoice) {
        val conflict = db.syncConflictDao().getById(conflictId) ?: return
        if (conflict.resolvedAt != null) return

        val chosenJson = if (keep == ResolutionChoice.LOCAL) conflict.localJson else conflict.remoteJson
        val maxVersion = maxOf(conflict.localVersion, conflict.remoteVersion)
        val now = System.currentTimeMillis()
        val resolutionTag = if (keep == ResolutionChoice.LOCAL) "KEPT_LOCAL" else "KEPT_REMOTE"

        db.withTransaction {
            when (conflict.collection) {
                "appointments" -> {
                    val appointment = json.decodeFromString<AppointmentEntity>(chosenJson)
                    val updatedAppointment = appointment.copy(
                        clinicId = conflict.clinicId,
                        version = maxVersion,
                        updatedAt = now
                    )
                    appointmentRepository.upsertAppointment(updatedAppointment)
                }
                "patients" -> {
                    val patient = json.decodeFromString<PatientEntity>(chosenJson)
                    val updatedPatient = patient.copy(
                        clinicId = conflict.clinicId,
                        version = maxVersion,
                        updatedAt = now
                    )
                    patientRepository.upsertPatient(updatedPatient)
                }
            }
            db.syncConflictDao().markResolved(conflictId, now, resolutionTag)
        }
    }
}
