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
