package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(
    tableName = "patient_medications",
    indices = [Index("clinicId"), Index("patientId"), Index("status"), Index("verificationState")]
)
data class PatientMedicationEntity(
    @PrimaryKey val id: String = IdGenerator.generate("MED_"),
    val clinicId: String = "",
    val patientId: String = "",
    val medicationName: String = "",
    val dose: String = "",
    val unit: String = "",
    val route: String = "",
    val frequency: String = "",
    val indication: String = "",
    val startDate: Long = 0L,
    val stopDate: Long? = null,
    val status: String = "ACTIVE", // ACTIVE, ON_HOLD, STOPPED, COMPLETED
    val verificationState: String = "UNVERIFIED", // UNVERIFIED, VERIFIED, REFUTED
    val notes: String = "",
    val provenanceSource: String = "CLINICIAN_ENTERED", // PATIENT_REPORTED, CLINICIAN_ENTERED, ASSISTANT_ENTERED, MIGRATED_LEGACY, EXTERNAL_REPORT
    val actorId: String = "",
    val actorName: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val version: Long = 1L,
    val revisionId: String = IdGenerator.generate("REV_"),
    val parentRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val isDeleted: Boolean = false,
    val syncStatus: String = "SYNCED",
    val catalogKey: String? = null
)

@Serializable
@Entity(
    tableName = "patient_medication_history",
    indices = [Index("clinicId"), Index("patientId"), Index("medicationId")]
)
data class PatientMedicationHistoryEntity(
    @PrimaryKey val id: String = "",
    val medicationId: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val eventType: String = "", // CREATED, UPDATED, STOPPED, RESUMED, ON_HOLD, COMPLETED, VERIFIED, REFUTED, CONFLICT_DETECTED, CONFLICT_RESOLVED
    val oldStatus: String? = null,
    val newStatus: String? = null,
    val oldVerificationState: String? = null,
    val newVerificationState: String? = null,
    val provenanceSource: String = "CLINICIAN_ENTERED",
    val oldValue: String? = null,
    val newValue: String? = null,
    val actorId: String = "",
    val actorName: String = "",
    val timestamp: Long = 0L,
    val notes: String = "",
    val revisionId: String = "",
    val parentRevisionId: String? = null,
    val sourceDeviceId: String = ""
)

@Serializable
@Entity(
    tableName = "patient_medication_conflicts",
    indices = [Index("clinicId"), Index("patientId"), Index("medicationId")]
)
data class PatientMedicationConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("MED_CONF_"),
    val clinicId: String = "",
    val patientId: String = "",
    val medicationId: String = "", // Canonical medication ID
    val localRevisionId: String = "",
    val remoteRevisionId: String = "",
    val commonAncestorRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val conflictState: String = "PENDING", // PENDING, RESOLVED
    // Local Snapshot
    val localMedicationName: String = "",
    val localDose: String = "",
    val localUnit: String = "",
    val localRoute: String = "",
    val localFrequency: String = "",
    val localIndication: String = "",
    val localStartDate: Long = 0L,
    val localStopDate: Long? = null,
    val localStatus: String = "",
    val localNotes: String = "",
    val localVerificationState: String = "",
    val localProvenanceSource: String = "",
    // Remote Snapshot
    val conflictingMedicationName: String = "",
    val conflictingDose: String = "",
    val conflictingUnit: String = "",
    val conflictingRoute: String = "",
    val conflictingFrequency: String = "",
    val conflictingIndication: String = "",
    val conflictingStartDate: Long = 0L,
    val conflictingStopDate: Long? = null,
    val conflictingStatus: String = "",
    val conflictingNotes: String = "",
    val conflictingVerificationState: String = "",
    val conflictingProvenanceSource: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedBy: String? = null
)

@Dao
interface PatientMedicationDao {
    @Query("SELECT * FROM patient_medications WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    fun getMedicationsForPatient(clinicId: String, patientId: String): Flow<List<PatientMedicationEntity>>

    @Query("SELECT * FROM patient_medications WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getMedicationsForPatientOnce(clinicId: String, patientId: String): List<PatientMedicationEntity>

    @Query("SELECT * FROM patient_medications WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientMedicationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(medication: PatientMedicationEntity): Long

    @Query("""
        UPDATE patient_medications 
        SET medicationName = :medicationName, 
            dose = :dose, 
            unit = :unit, 
            route = :route, 
            frequency = :frequency, 
            indication = :indication, 
            startDate = :startDate, 
            stopDate = :stopDate, 
            status = :status, 
            verificationState = :verificationState, 
            notes = :notes, 
            provenanceSource = :provenanceSource, 
            updatedAt = :updatedAt, 
            version = :newVersion, 
            revisionId = :newRevisionId, 
            parentRevisionId = :parentRevisionId, 
            sourceDeviceId = :sourceDeviceId,
            catalogKey = COALESCE(:catalogKey, catalogKey)
        WHERE id = :id AND clinicId = :clinicId AND version = :expectedVersion
    """)
    suspend fun updateConditional(
        id: String,
        clinicId: String,
        expectedVersion: Long,
        medicationName: String,
        dose: String,
        unit: String,
        route: String,
        frequency: String,
        indication: String,
        startDate: Long,
        stopDate: Long?,
        status: String,
        verificationState: String,
        notes: String,
        provenanceSource: String,
        updatedAt: Long,
        newVersion: Long,
        newRevisionId: String,
        parentRevisionId: String?,
        sourceDeviceId: String,
        catalogKey: String? = null
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertHistory(history: PatientMedicationHistoryEntity): Long

    @Query("SELECT * FROM patient_medication_history WHERE clinicId = :clinicId AND medicationId = :medicationId ORDER BY timestamp ASC")
    fun historyForMedication(clinicId: String, medicationId: String): Flow<List<PatientMedicationHistoryEntity>>

    @Query("SELECT * FROM patient_medication_history WHERE clinicId = :clinicId AND medicationId = :medicationId ORDER BY timestamp ASC")
    suspend fun historyForMedicationOnce(clinicId: String, medicationId: String): List<PatientMedicationHistoryEntity>

    @Query("SELECT * FROM patient_medication_history WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getHistoryByIdOnce(clinicId: String, id: String): PatientMedicationHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: PatientMedicationConflictEntity): Long

    @Query("SELECT * FROM patient_medication_conflicts WHERE clinicId = :clinicId AND medicationId = :medicationId AND conflictState = 'PENDING'")
    suspend fun getPendingConflictsForMedicationOnce(clinicId: String, medicationId: String): List<PatientMedicationConflictEntity>

    @Query("SELECT * FROM patient_medication_conflicts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getConflictByIdOnce(clinicId: String, id: String): PatientMedicationConflictEntity?
}
