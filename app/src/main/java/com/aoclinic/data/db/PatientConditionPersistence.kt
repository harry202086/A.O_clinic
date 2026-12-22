package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(
    tableName = "patient_conditions",
    indices = [Index("clinicId"), Index("patientId"), Index("clinicalStatus"), Index("verificationStatus")]
)
data class PatientConditionEntity(
    @PrimaryKey val id: String = IdGenerator.generate("COND_"),
    val clinicId: String = "",
    val patientId: String = "",
    val conditionName: String = "",
    val normalizedName: String = "",
    val clinicalStatus: String = "ACTIVE", // ACTIVE, INACTIVE, RESOLVED
    val verificationStatus: String = "UNVERIFIED", // UNVERIFIED, PROVISIONAL, CONFIRMED, REFUTED, ENTERED_IN_ERROR
    val severity: String = "MODERATE", // MILD, MODERATE, SEVERE, UNKNOWN
    val onsetDate: Long = 0L,
    val dateSource: String? = null,
    val abatementDate: Long? = null,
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
    tableName = "patient_condition_history",
    indices = [Index("clinicId"), Index("patientId"), Index("conditionId")]
)
data class PatientConditionHistoryEntity(
    @PrimaryKey val id: String = "",
    val conditionId: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val eventType: String = "", // CREATED, MODIFIED, VERIFIED, REFUTED, INACTIVATED, RESOLVED, REACTIVATED, CORRECTED, ENTERED_IN_ERROR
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
    tableName = "patient_condition_conflicts",
    indices = [Index("clinicId"), Index("patientId"), Index("conditionId")]
)
data class PatientConditionConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("COND_CONF_"),
    val clinicId: String = "",
    val patientId: String = "",
    val conditionId: String = "",
    val localRevisionId: String = "",
    val remoteRevisionId: String = "",
    val commonAncestorRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val conflictState: String = "PENDING", // PENDING, RESOLVED
    // Local Snapshot
    val localConditionName: String = "",
    val localClinicalStatus: String = "",
    val localVerificationStatus: String = "",
    val localSeverity: String = "",
    val localOnsetDate: Long = 0L,
    val localAbatementDate: Long? = null,
    val localNotes: String = "",
    val localProvenanceSource: String = "",
    // Conflicting Snapshot
    val conflictingConditionName: String = "",
    val conflictingClinicalStatus: String = "",
    val conflictingVerificationStatus: String = "",
    val conflictingSeverity: String = "",
    val conflictingOnsetDate: Long = 0L,
    val conflictingAbatementDate: Long? = null,
    val conflictingNotes: String = "",
    val conflictingProvenanceSource: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedBy: String? = null
)

@Dao
interface PatientConditionDao {
    @Query("SELECT * FROM patient_conditions WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    fun getConditionsForPatient(clinicId: String, patientId: String): Flow<List<PatientConditionEntity>>

    @Query("SELECT * FROM patient_conditions WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getConditionsForPatientOnce(clinicId: String, patientId: String): List<PatientConditionEntity>

    @Query("SELECT * FROM patient_conditions WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientConditionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(condition: PatientConditionEntity): Long

    @Query("""
        UPDATE patient_conditions 
        SET conditionName = :conditionName, 
            normalizedName = :normalizedName, 
            clinicalStatus = :clinicalStatus, 
            verificationStatus = :verificationStatus, 
            severity = :severity, 
            onsetDate = :onsetDate, 
            dateSource = :dateSource,
            abatementDate = :abatementDate, 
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
        conditionName: String,
        normalizedName: String,
        clinicalStatus: String,
        verificationStatus: String,
        severity: String,
        onsetDate: Long,
        dateSource: String?,
        abatementDate: Long?,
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
    suspend fun upsertHistory(history: PatientConditionHistoryEntity): Long

    @Query("SELECT * FROM patient_condition_history WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getHistoryByIdOnce(clinicId: String, id: String): PatientConditionHistoryEntity?

    @Query("SELECT * FROM patient_condition_history WHERE clinicId = :clinicId AND conditionId = :conditionId ORDER BY timestamp ASC")
    fun historyForCondition(clinicId: String, conditionId: String): Flow<List<PatientConditionHistoryEntity>>

    @Query("SELECT * FROM patient_condition_history WHERE clinicId = :clinicId AND conditionId = :conditionId ORDER BY timestamp ASC")
    suspend fun historyForConditionOnce(clinicId: String, conditionId: String): List<PatientConditionHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: PatientConditionConflictEntity): Long

    @Query("SELECT * FROM patient_condition_conflicts WHERE clinicId = :clinicId AND conditionId = :conditionId AND conflictState = 'PENDING'")
    suspend fun getPendingConflictsForConditionOnce(clinicId: String, conditionId: String): List<PatientConditionConflictEntity>

    @Query("SELECT * FROM patient_condition_conflicts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getConflictByIdOnce(clinicId: String, id: String): PatientConditionConflictEntity?
}
