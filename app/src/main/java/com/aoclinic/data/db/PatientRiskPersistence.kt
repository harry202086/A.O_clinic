package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow

@Serializable
@Entity(
    tableName = "patient_risks",
    indices = [Index("clinicId"), Index("patientId"), Index("clinicalStatus"), Index("verificationStatus")]
)
data class PatientRiskEntity(
    @PrimaryKey val id: String = IdGenerator.generate("RISK_"),
    val clinicId: String = "",
    val patientId: String = "",
    val riskName: String = "",
    val normalizedName: String = "",
    val riskCategory: String = "GENERAL", // GENERAL, CARDIAC, BLEEDING, INFECTION, RENAL, HEPATIC, ALLERGIC, OTHER
    val clinicalStatus: String = "ACTIVE", // ACTIVE, MITIGATED, CLEARED
    val verificationStatus: String = "UNVERIFIED", // UNVERIFIED, PROVISIONAL, CONFIRMED, REFUTED, ENTERED_IN_ERROR
    val severity: String = "MODERATE", // MILD, MODERATE, SEVERE, UNKNOWN
    val onsetDate: Long = 0L,
    val clearanceDate: Long? = null,
    val notes: String = "",
    val provenanceSource: String = "CLINICIAN_ENTERED", // PATIENT_REPORTED, CLINICIAN_ENTERED, ASSISTANT_ENTERED, MIGRATED_LEGACY, EXTERNAL_REPORT, SYSTEM_DERIVED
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
    // Automation-First Metadata
    val basisFactReferencesJson: String? = null,
    val ruleId: String? = null,
    val ruleVersion: String? = null,
    val evaluatedAt: Long? = null,
    val reviewedByActorId: String? = null,
    val reviewedByActorName: String? = null,
    val reviewedAt: Long? = null,
    val isSuppressed: Boolean = false,
    val suppressionReason: String? = null
)

@Serializable
@Entity(
    tableName = "patient_risk_history",
    indices = [Index("clinicId"), Index("patientId"), Index("riskId")]
)
data class PatientRiskHistoryEntity(
    @PrimaryKey val id: String = "",
    val riskId: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val eventType: String = "", // CREATED, MODIFIED, VERIFIED, REFUTED, MITIGATED, CLEARED, REACTIVATED, CORRECTED, ENTERED_IN_ERROR, CONFLICT_RESOLVED, SYSTEM_DERIVED_CREATED, SYSTEM_DERIVED_UPDATED, SYSTEM_DERIVED_CLEARED, CLINICIAN_SUPPRESSED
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
    // Automation-First Metadata
    val basisFactReferencesJson: String? = null,
    val ruleId: String? = null,
    val ruleVersion: String? = null
)

@Serializable
@Entity(
    tableName = "patient_risk_conflicts",
    indices = [Index("clinicId"), Index("patientId"), Index("riskId")]
)
data class PatientRiskConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("RISK_CONF_"),
    val clinicId: String = "",
    val patientId: String = "",
    val riskId: String = "",
    val localRevisionId: String = "",
    val remoteRevisionId: String = "",
    val commonAncestorRevisionId: String? = null,
    val sourceDeviceId: String = "",
    val conflictState: String = "PENDING", // PENDING, RESOLVED
    // Local Snapshot
    val localRiskName: String = "",
    val localClinicalStatus: String = "",
    val localVerificationStatus: String = "",
    val localSeverity: String = "",
    val localRiskCategory: String = "",
    val localOnsetDate: Long = 0L,
    val localClearanceDate: Long? = null,
    val localNotes: String = "",
    val localProvenanceSource: String = "",
    // Conflicting Snapshot
    val conflictingRiskName: String = "",
    val conflictingClinicalStatus: String = "",
    val conflictingVerificationStatus: String = "",
    val conflictingSeverity: String = "",
    val conflictingRiskCategory: String = "",
    val conflictingOnsetDate: Long = 0L,
    val conflictingClearanceDate: Long? = null,
    val conflictingNotes: String = "",
    val conflictingProvenanceSource: String = "",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
    val resolvedBy: String? = null
)

@Dao
interface PatientRiskDao {
    @Query("SELECT * FROM patient_risks WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    fun getRisksForPatient(clinicId: String, patientId: String): Flow<List<PatientRiskEntity>>

    @Query("SELECT * FROM patient_risks WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getRisksForPatientOnce(clinicId: String, patientId: String): List<PatientRiskEntity>

    @Query("SELECT * FROM patient_risks WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientRiskEntity?

    @Query("SELECT * FROM patient_risks WHERE clinicId = :clinicId AND patientId = :patientId AND ruleId = :ruleId AND isDeleted = 0 LIMIT 1")
    suspend fun getDerivedRiskByRuleIdOnce(clinicId: String, patientId: String, ruleId: String): PatientRiskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(risk: PatientRiskEntity): Long

    @Query("""
        UPDATE patient_risks 
        SET riskName = :riskName, 
            normalizedName = :normalizedName, 
            riskCategory = :riskCategory, 
            clinicalStatus = :clinicalStatus, 
            verificationStatus = :verificationStatus, 
            severity = :severity, 
            onsetDate = :onsetDate, 
            clearanceDate = :clearanceDate, 
            notes = :notes, 
            provenanceSource = :provenanceSource, 
            updatedAt = :updatedAt, 
            version = :newVersion, 
            revisionId = :newRevisionId, 
            parentRevisionId = :parentRevisionId, 
            sourceDeviceId = :sourceDeviceId, 
            basisFactReferencesJson = :basisFactReferencesJson, 
            ruleId = :ruleId, 
            ruleVersion = :ruleVersion, 
            evaluatedAt = :evaluatedAt, 
            reviewedByActorId = :reviewedByActorId, 
            reviewedByActorName = :reviewedByActorName, 
            reviewedAt = :reviewedAt, 
            isSuppressed = :isSuppressed, 
            suppressionReason = :suppressionReason 
        WHERE id = :id AND clinicId = :clinicId AND version = :expectedVersion
    """)
    suspend fun updateConditional(
        id: String,
        clinicId: String,
        expectedVersion: Long,
        riskName: String,
        normalizedName: String,
        riskCategory: String,
        clinicalStatus: String,
        verificationStatus: String,
        severity: String,
        onsetDate: Long,
        clearanceDate: Long?,
        notes: String,
        provenanceSource: String,
        updatedAt: Long,
        newVersion: Long,
        newRevisionId: String,
        parentRevisionId: String?,
        sourceDeviceId: String,
        basisFactReferencesJson: String?,
        ruleId: String?,
        ruleVersion: String?,
        evaluatedAt: Long?,
        reviewedByActorId: String?,
        reviewedByActorName: String?,
        reviewedAt: Long?,
        isSuppressed: Boolean,
        suppressionReason: String?
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(history: PatientRiskHistoryEntity): Long

    @Query("SELECT * FROM patient_risk_history WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getHistoryByIdOnce(clinicId: String, id: String): PatientRiskHistoryEntity?

    @Query("SELECT * FROM patient_risk_history WHERE clinicId = :clinicId AND riskId = :riskId ORDER BY timestamp ASC")
    fun historyForRisk(clinicId: String, riskId: String): Flow<List<PatientRiskHistoryEntity>>

    @Query("SELECT * FROM patient_risk_history WHERE clinicId = :clinicId AND riskId = :riskId ORDER BY timestamp ASC")
    suspend fun historyForRiskOnce(clinicId: String, riskId: String): List<PatientRiskHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: PatientRiskConflictEntity): Long

    @Query("SELECT * FROM patient_risk_conflicts WHERE clinicId = :clinicId AND riskId = :riskId AND conflictState = 'PENDING'")
    suspend fun getPendingConflictsForRiskOnce(clinicId: String, riskId: String): List<PatientRiskConflictEntity>

    @Query("SELECT * FROM patient_risk_conflicts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getConflictByIdOnce(clinicId: String, id: String): PatientRiskConflictEntity?
}
