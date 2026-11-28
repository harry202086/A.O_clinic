package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(
    tableName = "patient_surgical_histories",
    indices = [Index("clinicId"), Index("patientId"), Index("verificationStatus")]
)
data class PatientSurgicalHistoryEntity(
    @PrimaryKey val id: String = IdGenerator.generate("SURG_HIST_"),
    val clinicId: String = "",
    val patientId: String = "",
    val procedureName: String = "",
    val normalizedName: String? = null,
    val bodySite: String? = null,
    val datePrecision: String = "UNKNOWN", // EXACT, MONTH_YEAR, YEAR_ONLY, APPROXIMATE, UNKNOWN
    val eventDate: Long? = null,
    val eventYear: Int? = null,
    val approximateDateText: String? = null,
    val ageAtEvent: Int? = null,
    val ageRangeStart: Int? = null,
    val ageRangeEnd: Int? = null,
    val facilityName: String? = null,
    val surgeonName: String? = null,
    val indication: String? = null,
    val outcome: String? = null,
    val complications: String? = null,
    val notes: String? = null,
    val verificationStatus: String = "UNVERIFIED", // UNVERIFIED, PROVISIONAL, CONFIRMED, REFUTED, ENTERED_IN_ERROR
    val provenanceSource: String = "CLINICIAN_ENTERED", // PATIENT_REPORTED, CLINICIAN_ENTERED, EXTERNAL_REPORT, MIGRATED_LEGACY
    val actorId: String = "",
    val actorName: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val version: Long = 1L,
    val revisionId: String = IdGenerator.generate("REV_"),
    val parentRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val isDeleted: Boolean = false,
    val syncStatus: String = "SYNCED"
)

@Serializable
@Entity(
    tableName = "patient_surgical_history_history",
    indices = [Index("clinicId"), Index("patientId"), Index("surgicalHistoryId")]
)
data class PatientSurgicalHistoryHistoryEntity(
    @PrimaryKey val id: String = "",
    val surgicalHistoryId: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val eventType: String = "", // CREATED, MODIFIED, VERIFIED, REFUTED, ENTERED_IN_ERROR, CORRECTED, CONFLICT_RESOLVED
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
    val sourceDeviceId: String = "",
    val ageAtEvent: Int? = null,
    val ageRangeStart: Int? = null,
    val ageRangeEnd: Int? = null
)

@Serializable
@Entity(
    tableName = "patient_surgical_history_conflicts",
    indices = [Index("clinicId"), Index("patientId"), Index("surgicalHistoryId")]
)
data class PatientSurgicalHistoryConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("SURG_CONF_"),
    val clinicId: String = "",
    val patientId: String = "",
    val surgicalHistoryId: String = "",
    val localRevisionId: String = "",
    val remoteRevisionId: String = "",
    val commonAncestorRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val conflictState: String = "PENDING", // PENDING, RESOLVED
    // Local Snapshot
    val localProcedureName: String = "",
    val localBodySite: String? = null,
    val localDatePrecision: String = "",
    val localEventDate: Long? = null,
    val localEventYear: Int? = null,
    val localApproximateDateText: String? = null,
    val localAgeAtEvent: Int? = null,
    val localAgeRangeStart: Int? = null,
    val localAgeRangeEnd: Int? = null,
    val localFacilityName: String? = null,
    val localSurgeonName: String? = null,
    val localIndication: String? = null,
    val localOutcome: String? = null,
    val localComplications: String? = null,
    val localNotes: String? = null,
    val localVerificationStatus: String = "",
    val localProvenanceSource: String = "",
    // Conflicting Snapshot
    val conflictingProcedureName: String = "",
    val conflictingBodySite: String? = null,
    val conflictingDatePrecision: String = "",
    val conflictingEventDate: Long? = null,
    val conflictingEventYear: Int? = null,
    val conflictingApproximateDateText: String? = null,
    val conflictingAgeAtEvent: Int? = null,
    val conflictingAgeRangeStart: Int? = null,
    val conflictingAgeRangeEnd: Int? = null,
    val conflictingFacilityName: String? = null,
    val conflictingSurgeonName: String? = null,
    val conflictingIndication: String? = null,
    val conflictingOutcome: String? = null,
    val conflictingComplications: String? = null,
    val conflictingNotes: String? = null,
    val conflictingVerificationStatus: String = "",
    val conflictingProvenanceSource: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedBy: String? = null
)

@Dao
interface PatientSurgicalHistoryDao {
    @Query("SELECT * FROM patient_surgical_histories WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    fun getSurgicalHistoryForPatient(clinicId: String, patientId: String): Flow<List<PatientSurgicalHistoryEntity>>

    @Query("SELECT * FROM patient_surgical_histories WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getSurgicalHistoryForPatientOnce(clinicId: String, patientId: String): List<PatientSurgicalHistoryEntity>

    @Query("SELECT * FROM patient_surgical_histories WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientSurgicalHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PatientSurgicalHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertHistory(history: PatientSurgicalHistoryHistoryEntity): Long

    @Query("SELECT * FROM patient_surgical_history_history WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getHistoryByIdOnce(clinicId: String, id: String): PatientSurgicalHistoryHistoryEntity?

    @Query("SELECT * FROM patient_surgical_history_history WHERE clinicId = :clinicId AND surgicalHistoryId = :surgicalHistoryId ORDER BY timestamp ASC")
    fun historyForSurgicalHistory(clinicId: String, surgicalHistoryId: String): Flow<List<PatientSurgicalHistoryHistoryEntity>>

    @Query("SELECT * FROM patient_surgical_history_history WHERE clinicId = :clinicId AND surgicalHistoryId = :surgicalHistoryId ORDER BY timestamp ASC")
    suspend fun historyForSurgicalHistoryOnce(clinicId: String, surgicalHistoryId: String): List<PatientSurgicalHistoryHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: PatientSurgicalHistoryConflictEntity): Long

    @Query("SELECT * FROM patient_surgical_history_conflicts WHERE clinicId = :clinicId AND surgicalHistoryId = :surgicalHistoryId AND conflictState = 'PENDING'")
    suspend fun getPendingConflictsForSurgicalHistoryOnce(clinicId: String, surgicalHistoryId: String): List<PatientSurgicalHistoryConflictEntity>

    @Query("SELECT * FROM patient_surgical_history_conflicts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getConflictByIdOnce(clinicId: String, id: String): PatientSurgicalHistoryConflictEntity?
}
