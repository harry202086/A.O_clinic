package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.SessionManager
import com.aoclinic.system.ClinicSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class CanonicalTreatmentPlanGraph(
    val plan: CanonicalTreatmentPlanEntity,
    val optionGroups: List<CanonicalOptionGroupEntity>,
    val options: List<CanonicalPlanOptionEntity>,
    val phases: List<CanonicalPlanPhaseEntity>,
    val plannedTreatments: List<CanonicalPlannedTreatmentEntity>
)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class CanonicalTreatmentPlanningRepository @Inject constructor(
    private val db: AppDatabase,
    private val planningDao: CanonicalTreatmentPlanningDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val accessPolicy: AccessPolicy
) {

    private fun validateClinicAndAuth(clinicId: String, isEdit: Boolean): AppResult<ClinicSession> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        if (session.activeClinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: ClinicId mismatch between session and target entity."))
        }
        val capability = if (isEdit) Capability.TREATMENT_PLAN_EDIT else Capability.TREATMENT_PLAN_VIEW
        if (!accessPolicy.can(capability, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.${capability.name}"))
        }
        return AppResult.Success(session)
    }

    suspend fun getPlan(clinicId: String, planId: String): CanonicalTreatmentPlanEntity? {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return null
        return planningDao.getPlanByIdOnce(clinicId, planId)
    }

    suspend fun getPlansForPatient(clinicId: String, patientId: String): List<CanonicalTreatmentPlanEntity> {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return emptyList()
        if (patientId.isBlank()) return emptyList()
        return planningDao.getPlansForPatientOnce(clinicId, patientId).sortedByDescending { it.createdAt }
    }

    suspend fun getOptionsForPlan(clinicId: String, planId: String): List<CanonicalPlanOptionEntity> {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return emptyList()
        val plan = planningDao.getPlanByIdOnce(clinicId, planId) ?: return emptyList()
        return planningDao.getOptionsForPlanOnce(clinicId, plan.id).sortedBy { it.sequence }
    }

    suspend fun getOptionGroupsForPlan(clinicId: String, planId: String): List<CanonicalOptionGroupEntity> {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return emptyList()
        val plan = planningDao.getPlanByIdOnce(clinicId, planId) ?: return emptyList()
        return planningDao.getGroupsForPlanOnce(clinicId, plan.id).sortedBy { it.sequence }
    }

    suspend fun getPhasesForPlan(clinicId: String, planId: String): List<CanonicalPlanPhaseEntity> {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return emptyList()
        val plan = planningDao.getPlanByIdOnce(clinicId, planId) ?: return emptyList()
        return planningDao.getPhasesForPlanOnce(clinicId, plan.id).sortedBy { it.sequence }
    }

    suspend fun getPlannedTreatmentsForPlan(clinicId: String, planId: String): List<CanonicalPlannedTreatmentEntity> {
        val authRes = validateClinicAndAuth(clinicId, false)
        if (authRes is AppResult.Error) return emptyList()
        val plan = planningDao.getPlanByIdOnce(clinicId, planId) ?: return emptyList()
        return planningDao.getTreatmentsForPlanOnce(clinicId, plan.id).sortedBy { it.createdAt }
    }

    suspend fun getTreatmentPlanGraph(clinicId: String, planId: String): CanonicalTreatmentPlanGraph? {
        val plan = getPlan(clinicId, planId) ?: return null
        val groups = getOptionGroupsForPlan(clinicId, planId)
        val options = getOptionsForPlan(clinicId, planId)
        val phases = getPhasesForPlan(clinicId, planId)
        val treatments = getPlannedTreatmentsForPlan(clinicId, planId)
        return CanonicalTreatmentPlanGraph(
            plan = plan,
            optionGroups = groups,
            options = options,
            phases = phases,
            plannedTreatments = treatments
        )
    }

    suspend fun createPlan(
        patientId: String,
        title: String? = null,
        description: String? = null,
        treatmentCaseId: String? = null
    ): AppResult<CanonicalTreatmentPlanEntity> {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return AppResult.Error(authRes.error)

        return try {
            val now = clock.now()
            val planId = "PLAN_${now}_${java.util.UUID.randomUUID().toString().take(8)}"
            val plan = CanonicalTreatmentPlanEntity(
                id = planId,
                clinicId = clinicId,
                patientId = patientId,
                treatmentCaseId = treatmentCaseId,
                status = TreatmentPlanStatus.DRAFT,
                title = title,
                description = description,
                createdAt = now,
                updatedAt = now,
                createdBy = session.uid,
                updatedBy = session.uid,
                version = 1L
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    planningDao.upsertPlan(plan)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = plan.id,
                            collection = "canonical_treatment_plans",
                            documentId = plan.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${plan.id}",
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = patientId,
                        action = "CREATE_CANONICAL_PLAN",
                        entityType = "CanonicalTreatmentPlan",
                        entityId = plan.id,
                        newValue = plan.status.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(plan)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Create canonical plan failed", e))
        }
    }

    suspend fun updatePlanMetadata(
        clinicId: String,
        planId: String,
        title: String?,
        description: String?
    ): AppResult<Unit> {
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return authRes
        val session = (authRes as AppResult.Success).data

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val existing = planningDao.getPlanByIdOnce(clinicId, planId)
                        ?: throw IllegalStateException("Plan not found: $planId")
                    val now = clock.now()
                    val updated = existing.copy(
                        title = title ?: existing.title,
                        description = description ?: existing.description,
                        updatedAt = now,
                        version = existing.version + 1,
                        updatedBy = session.uid
                    )
                    planningDao.upsertPlan(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_treatment_plans",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${updated.id}",
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = updated.patientId,
                        action = "UPDATE_CANONICAL_PLAN_METADATA",
                        entityType = "CanonicalTreatmentPlan",
                        entityId = updated.id,
                        newValue = updated.status.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update plan metadata failed", e))
        }
    }

    suspend fun transitionPlanStatus(
        clinicId: String,
        planId: String,
        targetStatus: TreatmentPlanStatus
    ): AppResult<Unit> {
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return authRes
        val session = (authRes as AppResult.Success).data

        return try {
            val existing = planningDao.getPlanByIdOnce(clinicId, planId)
                ?: return AppResult.Error(AppError.DatabaseError("PLAN_NOT_FOUND: Plan $planId not found"))

            val validation = TreatmentPlanTransitionValidator.validate(existing.status, targetStatus)
            if (validation is TransitionValidationResult.Invalid) {
                return AppResult.Error(AppError.ValidationError("${validation.errorCode}: ${validation.reason}"))
            }

            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = existing.copy(
                        status = targetStatus,
                        updatedAt = now,
                        version = existing.version + 1,
                        updatedBy = session.uid
                    )
                    planningDao.upsertPlan(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_treatment_plans",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${updated.id}",
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = updated.patientId,
                        action = "TRANSITION_PLAN_STATUS_${targetStatus.name}",
                        entityType = "CanonicalTreatmentPlan",
                        entityId = updated.id,
                        newValue = targetStatus.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Transition plan status failed", e))
        }
    }

    suspend fun upsertPlan(plan: CanonicalTreatmentPlanEntity): AppResult<Unit> {
        val authRes = validateClinicAndAuth(plan.clinicId, true)
        if (authRes is AppResult.Error) return authRes

        val session = (authRes as AppResult.Success).data

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = plan.copy(
                        updatedAt = now,
                        version = plan.version + 1
                    )
                    planningDao.upsertPlan(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_treatment_plans",
                            documentId = updated.id,
                            clinicId = plan.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${updated.id}",
                        clinicId = plan.clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = plan.patientId,
                        action = "UPSERT_CANONICAL_PLAN",
                        entityType = "CanonicalTreatmentPlan",
                        entityId = updated.id,
                        newValue = updated.status.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = plan.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert canonical plan failed", e))
        }
    }

    suspend fun upsertOption(option: CanonicalPlanOptionEntity, planClinicId: String): AppResult<Unit> {
        val authRes = validateClinicAndAuth(option.clinicId, true)
        if (authRes is AppResult.Error) return authRes
        if (option.clinicId != planClinicId) {
            return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: Option clinicId does not match Plan clinicId"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = option.copy(updatedAt = now, version = option.version + 1)
                    planningDao.upsertOption(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_plan_options",
                            documentId = updated.id,
                            clinicId = option.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert plan option failed", e))
        }
    }

    suspend fun upsertGroup(group: CanonicalOptionGroupEntity, planClinicId: String): AppResult<Unit> {
        val authRes = validateClinicAndAuth(group.clinicId, true)
        if (authRes is AppResult.Error) return authRes
        if (group.clinicId != planClinicId) {
            return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: OptionGroup clinicId does not match Plan clinicId"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = group.copy(updatedAt = now, version = group.version + 1)
                    planningDao.upsertGroup(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_option_groups",
                            documentId = updated.id,
                            clinicId = group.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert option group failed", e))
        }
    }

    suspend fun upsertPhase(phase: CanonicalPlanPhaseEntity, planClinicId: String): AppResult<Unit> {
        val authRes = validateClinicAndAuth(phase.clinicId, true)
        if (authRes is AppResult.Error) return authRes
        if (phase.clinicId != planClinicId) {
            return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: Phase clinicId does not match Plan clinicId"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = phase.copy(updatedAt = now, version = phase.version + 1)
                    planningDao.upsertPhase(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_plan_phases",
                            documentId = updated.id,
                            clinicId = phase.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert plan phase failed", e))
        }
    }

    suspend fun createPlannedTreatment(
        planId: String,
        plannedTreatmentType: String,
        optionId: String? = null,
        phaseId: String? = null,
        optionGroupId: String? = null,
        treatmentCaseId: String? = null,
        clinicalContextJson: String = "{}",
        clinicalPayloadJson: String = "{}"
    ): AppResult<CanonicalPlannedTreatmentEntity> {
        val session = sessionManager.session.value
        val clinicId = session.activeClinicId
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return AppResult.Error(authRes.error)

        return try {
            val plan = planningDao.getPlanByIdOnce(clinicId, planId)
                ?: return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: Parent TreatmentPlan $planId not found in clinic $clinicId"))

            if (phaseId != null) {
                val phase = planningDao.getPhaseByIdOnce(clinicId, phaseId)
                if (phase == null || phase.planId != planId || phase.clinicId != clinicId) {
                    return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: Phase $phaseId does not belong to Plan $planId or Clinic $clinicId"))
                }
            }

            if (optionId != null) {
                val option = planningDao.getOptionByIdOnce(clinicId, optionId)
                if (option == null || option.planId != planId || option.clinicId != clinicId) {
                    return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: Option $optionId does not belong to Plan $planId or Clinic $clinicId"))
                }
            }

            if (optionGroupId != null) {
                val group = planningDao.getGroupByIdOnce(clinicId, optionGroupId)
                if (group == null || group.planId != planId || group.clinicId != clinicId) {
                    return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: OptionGroup $optionGroupId does not belong to Plan $planId or Clinic $clinicId"))
                }
            }

            val now = clock.now()
            val treatmentId = "TRT_${now}_${java.util.UUID.randomUUID().toString().take(8)}"
            val treatment = CanonicalPlannedTreatmentEntity(
                id = treatmentId,
                clinicId = clinicId,
                patientId = plan.patientId,
                planId = planId,
                optionId = optionId,
                phaseId = phaseId,
                optionGroupId = optionGroupId,
                treatmentCaseId = treatmentCaseId ?: plan.treatmentCaseId,
                performedProcedureId = null,
                plannedTreatmentType = plannedTreatmentType,
                clinicalContextJson = clinicalContextJson,
                clinicalPayloadJson = clinicalPayloadJson,
                status = PlannedTreatmentStatus.PLANNED,
                createdAt = now,
                updatedAt = now,
                createdBy = session.uid,
                updatedBy = session.uid,
                version = 1L
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    planningDao.upsertPlannedTreatment(treatment)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = treatment.id,
                            collection = "canonical_planned_treatments",
                            documentId = treatment.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${treatment.id}",
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = plan.patientId,
                        action = "CREATE_CANONICAL_PLANNED_TREATMENT",
                        entityType = "CanonicalPlannedTreatment",
                        entityId = treatment.id,
                        newValue = treatment.status.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(treatment)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Create planned treatment failed", e))
        }
    }

    suspend fun updatePlannedTreatmentMetadata(
        clinicId: String,
        treatmentId: String,
        plannedTreatmentType: String? = null,
        clinicalContextJson: String? = null,
        clinicalPayloadJson: String? = null
    ): AppResult<Unit> {
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return authRes
        val session = (authRes as AppResult.Success).data

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val existing = planningDao.getPlannedTreatmentByIdOnce(clinicId, treatmentId)
                        ?: throw IllegalStateException("PlannedTreatment not found: $treatmentId")

                    val now = clock.now()
                    val updated = existing.copy(
                        plannedTreatmentType = plannedTreatmentType ?: existing.plannedTreatmentType,
                        clinicalContextJson = clinicalContextJson ?: existing.clinicalContextJson,
                        clinicalPayloadJson = clinicalPayloadJson ?: existing.clinicalPayloadJson,
                        performedProcedureId = null,
                        updatedAt = now,
                        version = existing.version + 1,
                        updatedBy = session.uid
                    )
                    planningDao.upsertPlannedTreatment(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_planned_treatments",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update planned treatment metadata failed", e))
        }
    }

    suspend fun transitionPlannedTreatmentStatus(
        clinicId: String,
        treatmentId: String,
        targetStatus: PlannedTreatmentStatus
    ): AppResult<Unit> {
        val authRes = validateClinicAndAuth(clinicId, true)
        if (authRes is AppResult.Error) return authRes
        val session = (authRes as AppResult.Success).data

        return try {
            val existing = planningDao.getPlannedTreatmentByIdOnce(clinicId, treatmentId)
                ?: return AppResult.Error(AppError.DatabaseError("PLANNED_TREATMENT_NOT_FOUND: PlannedTreatment $treatmentId not found"))

            val validation = PlannedTreatmentTransitionValidator.validate(existing.status, targetStatus)
            if (validation is TransitionValidationResult.Invalid) {
                return AppResult.Error(AppError.ValidationError("${validation.errorCode}: ${validation.reason}"))
            }

            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = existing.copy(
                        status = targetStatus,
                        performedProcedureId = null,
                        updatedAt = now,
                        version = existing.version + 1,
                        updatedBy = session.uid
                    )
                    planningDao.upsertPlannedTreatment(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_planned_treatments",
                            documentId = updated.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_${updated.id}",
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.email.ifBlank { "Doctor" },
                        patientId = updated.patientId,
                        action = "TRANSITION_PLANNED_TREATMENT_STATUS_${targetStatus.name}",
                        entityType = "CanonicalPlannedTreatment",
                        entityId = updated.id,
                        newValue = targetStatus.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Transition planned treatment status failed", e))
        }
    }

    suspend fun upsertPlannedTreatment(treatment: CanonicalPlannedTreatmentEntity, planClinicId: String, planPatientId: String): AppResult<Unit> {
        val authRes = validateClinicAndAuth(treatment.clinicId, true)
        if (authRes is AppResult.Error) return authRes
        if (treatment.clinicId != planClinicId || treatment.patientId != planPatientId) {
            return AppResult.Error(AppError.DatabaseError("HIERARCHY_VIOLATION: PlannedTreatment clinicId or patientId mismatch with Plan"))
        }
        if (treatment.performedProcedureId != null) {
            return AppResult.Error(AppError.DatabaseError("LINEAGE_VIOLATION: performedProcedureId must remain null during canonical planning runtime foundation phase"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = treatment.copy(updatedAt = now, version = treatment.version + 1)
                    planningDao.upsertPlannedTreatment(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "canonical_planned_treatments",
                            documentId = updated.id,
                            clinicId = treatment.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert planned treatment failed", e))
        }
    }
}
