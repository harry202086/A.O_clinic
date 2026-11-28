package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.domain.*

@Entity(
    tableName = "canonical_treatment_plans",
    indices = [Index("clinicId"), Index("patientId"), Index("treatmentCaseId")]
)
data class CanonicalTreatmentPlanEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val patientId: String,
    val treatmentCaseId: String? = null,
    val status: TreatmentPlanStatus,
    val title: String? = null,
    val description: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String,
    val updatedBy: String,
    val version: Long = 1L,
    val migrationLineageJson: String = "{}"
)

@Entity(
    tableName = "canonical_plan_options",
    indices = [Index("clinicId"), Index("planId"), Index("optionGroupId")]
)
data class CanonicalPlanOptionEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val planId: String,
    val optionGroupId: String? = null,
    val title: String,
    val description: String? = null,
    val sequence: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String,
    val updatedBy: String,
    val version: Long = 1L,
    val migrationLineageJson: String = "{}"
)

@Entity(
    tableName = "canonical_option_groups",
    indices = [Index("clinicId"), Index("planId")]
)
data class CanonicalOptionGroupEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val planId: String,
    val title: String,
    val description: String? = null,
    val selectionPolicy: SelectionPolicy,
    val sequence: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String,
    val updatedBy: String,
    val version: Long = 1L,
    val migrationLineageJson: String = "{}"
)

@Entity(
    tableName = "canonical_plan_phases",
    indices = [Index("clinicId"), Index("planId"), Index("optionId")]
)
data class CanonicalPlanPhaseEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val planId: String,
    val optionId: String? = null,
    val title: String,
    val description: String? = null,
    val sequence: Int,
    val status: TreatmentPlanStatus = TreatmentPlanStatus.DRAFT,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String,
    val updatedBy: String,
    val version: Long = 1L,
    val migrationLineageJson: String = "{}"
)

@Entity(
    tableName = "canonical_planned_treatments",
    indices = [Index("clinicId"), Index("patientId"), Index("planId"), Index("optionId"), Index("phaseId"), Index("treatmentCaseId"), Index("performedProcedureId")]
)
data class CanonicalPlannedTreatmentEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val patientId: String,
    val planId: String,
    val optionId: String? = null,
    val phaseId: String? = null,
    val optionGroupId: String? = null,
    val treatmentCaseId: String? = null,
    val performedProcedureId: String? = null,
    val plannedTreatmentType: String,
    val clinicalContextJson: String = "{}",
    val clinicalPayloadJson: String = "{}",
    val status: PlannedTreatmentStatus,
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String,
    val updatedBy: String,
    val version: Long = 1L,
    val migrationLineageJson: String = "{}"
)

@Dao
interface CanonicalTreatmentPlanningDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: CanonicalTreatmentPlanEntity)

    @Query("SELECT * FROM canonical_treatment_plans WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getPlanByIdOnce(clinicId: String, id: String): CanonicalTreatmentPlanEntity?

    @Query("SELECT * FROM canonical_treatment_plans WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getPlansForPatientOnce(clinicId: String, patientId: String): List<CanonicalTreatmentPlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOption(option: CanonicalPlanOptionEntity)

    @Query("SELECT * FROM canonical_plan_options WHERE clinicId = :clinicId AND planId = :planId")
    suspend fun getOptionsForPlanOnce(clinicId: String, planId: String): List<CanonicalPlanOptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: CanonicalOptionGroupEntity)

    @Query("SELECT * FROM canonical_option_groups WHERE clinicId = :clinicId AND planId = :planId")
    suspend fun getGroupsForPlanOnce(clinicId: String, planId: String): List<CanonicalOptionGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhase(phase: CanonicalPlanPhaseEntity)

    @Query("SELECT * FROM canonical_plan_phases WHERE clinicId = :clinicId AND planId = :planId")
    suspend fun getPhasesForPlanOnce(clinicId: String, planId: String): List<CanonicalPlanPhaseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlannedTreatment(treatment: CanonicalPlannedTreatmentEntity)

    @Query("SELECT * FROM canonical_planned_treatments WHERE clinicId = :clinicId AND planId = :planId")
    suspend fun getTreatmentsForPlanOnce(clinicId: String, planId: String): List<CanonicalPlannedTreatmentEntity>

    @Query("SELECT * FROM canonical_plan_options WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getOptionByIdOnce(clinicId: String, id: String): CanonicalPlanOptionEntity?

    @Query("SELECT * FROM canonical_option_groups WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getGroupByIdOnce(clinicId: String, id: String): CanonicalOptionGroupEntity?

    @Query("SELECT * FROM canonical_plan_phases WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getPhaseByIdOnce(clinicId: String, id: String): CanonicalPlanPhaseEntity?

    @Query("SELECT * FROM canonical_planned_treatments WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getPlannedTreatmentByIdOnce(clinicId: String, id: String): CanonicalPlannedTreatmentEntity?
}
