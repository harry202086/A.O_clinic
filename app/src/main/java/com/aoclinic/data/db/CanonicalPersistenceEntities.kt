package com.aoclinic.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import com.aoclinic.domain.CanonicalProcedureType
import com.aoclinic.domain.CanonicalClinicalLifecycle
import com.aoclinic.domain.SpecialtyType
import com.aoclinic.domain.SessionPurpose
import com.aoclinic.domain.FindingType
import com.aoclinic.domain.ToothStateStatus
import com.aoclinic.domain.AdministrativeArtifactType

@Serializable
@Entity(
    tableName = "canonical_clinical_procedures",
    indices = [Index("clinicId"), Index("patientId"), Index("procedureType")]
)
data class CanonicalClinicalProcedureEntity(
    @PrimaryKey val id: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val procedureType: CanonicalProcedureType = CanonicalProcedureType.FILLING,
    val specialty: SpecialtyType = SpecialtyType.GENERAL,
    val lifecycle: CanonicalClinicalLifecycle = CanonicalClinicalLifecycle.ACTIVE,
    val sitesJson: String = "[]",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val legacyVisitId: String? = null
)

@Entity(
    tableName = "canonical_treatment_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CanonicalClinicalProcedureEntity::class,
            parentColumns = ["id"],
            childColumns = ["procedureId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("clinicId"), Index("procedureId")]
)
data class CanonicalTreatmentSessionEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val procedureId: String,
    val sequence: Int,
    val purpose: SessionPurpose,
    val timestamp: Long,
    val notes: String,
    val payloadJson: String
)

@Entity(
    tableName = "canonical_clinical_findings",
    indices = [Index("clinicId"), Index("patientId")]
)
data class CanonicalClinicalFindingEntity(
    @PrimaryKey val id: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val siteJson: String = "[]",
    val findingType: FindingType = FindingType.CARIES,
    val description: String = "",
    val timestamp: Long = 0L,
    val detailsJson: String = "{}"
)

@Entity(
    tableName = "canonical_crown_procedures",
    indices = [Index("clinicId"), Index("patientId"), Index("visitId"), Index("caseId")]
)
data class CanonicalCrownProcedureEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val patientId: String,
    val visitId: String? = null,
    val caseId: String? = null,
    val contextJson: String = "{}",
    val lifecycle: CanonicalClinicalLifecycle = CanonicalClinicalLifecycle.ACTIVE,
    val crownPayloadJson: String,
    val version: Long = 1L,
    val logicalClock: Long = 0L,
    val sourceDeviceId: String = "",
    val migrationLineageId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface CanonicalCrownProcedureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrown(entity: CanonicalCrownProcedureEntity)

    @Query("SELECT * FROM canonical_crown_procedures WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getCrownByIdOnce(clinicId: String, id: String): CanonicalCrownProcedureEntity?

    @Query("SELECT * FROM canonical_crown_procedures WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getCrownsForPatientOnce(clinicId: String, patientId: String): List<CanonicalCrownProcedureEntity>
}

@Entity(
    tableName = "canonical_tooth_states",
    indices = [Index("clinicId"), Index("patientId"), Index("toothNumber")]
)
data class CanonicalToothStateEntity(
    @PrimaryKey val id: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val toothNumber: Int = 0,
    val status: ToothStateStatus = ToothStateStatus.INTACT,
    val updatedAt: Long = 0L,
    val detailsJson: String = "{}"
)

@Entity(
    tableName = "canonical_administrative_artifacts",
    indices = [Index("clinicId"), Index("patientId")]
)
data class CanonicalAdministrativeArtifactEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val patientId: String,
    val type: AdministrativeArtifactType,
    val content: String,
    val timestamp: Long
)

@Dao
interface CanonicalClinicalProcedureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProcedure(procedure: CanonicalClinicalProcedureEntity)

    @Query("SELECT * FROM canonical_clinical_procedures WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getProceduresForPatientOnce(clinicId: String, patientId: String): List<CanonicalClinicalProcedureEntity>

    @Query("SELECT * FROM canonical_clinical_procedures WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getProcedureByIdOnce(clinicId: String, id: String): CanonicalClinicalProcedureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: CanonicalTreatmentSessionEntity)

    @Query("SELECT * FROM canonical_treatment_sessions WHERE clinicId = :clinicId AND procedureId = :procedureId")
    suspend fun getSessionsForProcedureOnce(clinicId: String, procedureId: String): List<CanonicalTreatmentSessionEntity>

    @Query("SELECT * FROM canonical_treatment_sessions WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getSessionByIdOnce(clinicId: String, id: String): CanonicalTreatmentSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinding(finding: CanonicalClinicalFindingEntity)

    @Query("SELECT * FROM canonical_clinical_findings WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getFindingsForPatientOnce(clinicId: String, patientId: String): List<CanonicalClinicalFindingEntity>

    @Query("SELECT * FROM canonical_clinical_findings WHERE clinicId = :clinicId AND patientId = :patientId")
    fun getFindingsForPatientFlow(clinicId: String, patientId: String): Flow<List<CanonicalClinicalFindingEntity>>

    @Query("SELECT * FROM canonical_clinical_findings WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getFindingByIdOnce(clinicId: String, id: String): CanonicalClinicalFindingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertToothState(state: CanonicalToothStateEntity)

    @Query("SELECT * FROM canonical_tooth_states WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getToothStatesForPatientOnce(clinicId: String, patientId: String): List<CanonicalToothStateEntity>

    @Query("SELECT * FROM canonical_tooth_states WHERE clinicId = :clinicId AND patientId = :patientId")
    fun getToothStatesForPatientFlow(clinicId: String, patientId: String): Flow<List<CanonicalToothStateEntity>>

    @Query("SELECT * FROM canonical_tooth_states WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getToothStateByIdOnce(clinicId: String, id: String): CanonicalToothStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifact(artifact: CanonicalAdministrativeArtifactEntity)

    @Query("SELECT * FROM canonical_administrative_artifacts WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getArtifactsForPatientOnce(clinicId: String, patientId: String): List<CanonicalAdministrativeArtifactEntity>

    @Query("SELECT * FROM canonical_administrative_artifacts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getArtifactByIdOnce(clinicId: String, id: String): CanonicalAdministrativeArtifactEntity?

    @Query("DELETE FROM canonical_clinical_procedures WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM canonical_clinical_procedures")
    suspend fun deleteAll()
}

@Entity(
    tableName = "clinical_facts",
    indices = [Index("clinicId"), Index("patientId"), Index("sourceRecordId"), Index("factType")]
)
data class ClinicalFactEntity(
    @PrimaryKey val id: String = "",
    val clinicId: String = "",
    val patientId: String = "",
    val factType: String = "",
    val sourceRecordId: String = "",
    val subjectJson: String = "[]",
    val payloadJson: String = "[]",
    val timestamp: Long = 0L,
    val actorId: String = "",
    val version: Long = 1L
)

@Dao
interface ClinicalFactDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFact(fact: ClinicalFactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFact(fact: ClinicalFactEntity)

    @Query("SELECT * FROM clinical_facts WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getFactsForPatientOnce(clinicId: String, patientId: String): List<ClinicalFactEntity>

    @Query("SELECT * FROM clinical_facts WHERE clinicId = :clinicId AND patientId = :patientId")
    fun getFactsForPatientFlow(clinicId: String, patientId: String): Flow<List<ClinicalFactEntity>>

    @Query("SELECT * FROM clinical_facts WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getFactByIdOnce(clinicId: String, id: String): ClinicalFactEntity?
}
