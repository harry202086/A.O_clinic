package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(
    tableName = "patient_allergies",
    indices = [Index("clinicId"), Index("patientId"), Index("verificationState"), Index("lifecycleState")]
)
data class PatientAllergyEntity(
    @PrimaryKey val id: String = IdGenerator.generate("ALG_"),
    val clinicId: String = "",
    val patientId: String = "",
    val allergen: String = "",
    val allergyType: String = "UNKNOWN", // DRUG, FOOD, ENVIRONMENTAL, LATEX, OTHER, UNKNOWN
    val reactionDescription: String = "",
    val severity: String = "UNKNOWN", // MILD, MODERATE, SEVERE, UNKNOWN
    val onsetDate: Long = 0L,
    val verificationState: String = "UNVERIFIED", // UNVERIFIED, CONFIRMED, REFUTED
    val lifecycleState: String = "ACTIVE", // ACTIVE, INACTIVE, REFUTED, RESOLVED
    val provenanceSource: String = "CLINICIAN_ENTERED", // PATIENT_REPORTED, CLINICIAN_ENTERED, MIGRATED_LEGACY, EXTERNAL_REPORT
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
    tableName = "patient_allergy_history",
    indices = [Index("clinicId"), Index("patientId"), Index("allergyId")]
)
data class PatientAllergyHistoryEntity(
    @PrimaryKey val id: String = "",
    val allergyId: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val eventType: String = "", // CREATED, VERIFIED, REFUTED, DEACTIVATED, CORRECTED, REACTIVATED, CONFLICT_DETECTED, CONFLICT_RESOLVED
    val oldValue: String? = null,
    val newValue: String? = null,
    val actorId: String = "",
    val actorName: String = "",
    val timestamp: Long = 0L,
    val notes: String = ""
)

@Serializable
@Entity(
    tableName = "patient_allergy_conflicts",
    indices = [Index("clinicId"), Index("patientId"), Index("allergyId")]
)
data class PatientAllergyConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("ALG_CONF_"),
    val clinicId: String = "",
    val patientId: String = "",
    val allergyId: String = "", // Canonical allergy ID
    val localRevisionId: String = "",
    val remoteRevisionId: String = "",
    val commonAncestorRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val conflictState: String = "PENDING", // PENDING, RESOLVED
    val conflictingAllergen: String = "",
    val conflictingReaction: String = "",
    val conflictingVerificationState: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedBy: String? = null
)

@Dao
interface PatientAllergyDao {
    @Query("SELECT * FROM patient_allergies WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    fun getAllergiesForPatient(clinicId: String, patientId: String): Flow<List<PatientAllergyEntity>>

    @Query("SELECT * FROM patient_allergies WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getAllergiesForPatientOnce(clinicId: String, patientId: String): List<PatientAllergyEntity>

    @Query("SELECT * FROM patient_allergies WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientAllergyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(allergy: PatientAllergyEntity): Long

    @Query("""
        UPDATE patient_allergies 
        SET allergen = :allergen, 
            allergyType = :allergyType, 
            reactionDescription = :reactionDescription, 
            severity = :severity, 
            onsetDate = :onsetDate,
            verificationState = :verificationState, 
            lifecycleState = :lifecycleState, 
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
        allergen: String,
        allergyType: String,
        reactionDescription: String,
        severity: String,
        onsetDate: Long = 0L,
        verificationState: String,
        lifecycleState: String,
        updatedAt: Long,
        newVersion: Long,
        newRevisionId: String,
        parentRevisionId: String?,
        sourceDeviceId: String,
        catalogKey: String? = null
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun upsertHistory(history: PatientAllergyHistoryEntity): Long

    @Query("SELECT * FROM patient_allergy_history WHERE clinicId = :clinicId AND allergyId = :allergyId ORDER BY timestamp ASC")
    fun historyForergy(clinicId: String, allergyId: String): Flow<List<PatientAllergyHistoryEntity>>

    @Query("SELECT * FROM patient_allergy_history WHERE clinicId = :clinicId AND allergyId = :allergyId ORDER BY timestamp ASC")
    suspend fun historyForergyOnce(clinicId: String, allergyId: String): List<PatientAllergyHistoryEntity>

    @Query("SELECT * FROM patient_allergy_history WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getHistoryByIdOnce(clinicId: String, id: String): PatientAllergyHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: PatientAllergyConflictEntity): Long

    @Query("SELECT * FROM patient_allergy_conflicts WHERE clinicId = :clinicId AND allergyId = :allergyId AND conflictState = 'PENDING'")
    suspend fun getPendingConflictsForergyOnce(clinicId: String, allergyId: String): List<PatientAllergyConflictEntity>

    @Query("SELECT * FROM patient_allergy_conflicts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getConflictByIdOnce(clinicId: String, id: String): PatientAllergyConflictEntity?
}
