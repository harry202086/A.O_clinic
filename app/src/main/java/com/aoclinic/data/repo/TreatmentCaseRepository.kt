package com.aoclinic.data.repo

import com.aoclinic.data.db.*
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.SessionManager
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class TreatmentCaseRepository @Inject constructor(
    private val db: AppDatabase,
    private val caseDao: TreatmentCaseDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val accessPolicy: AccessPolicy
) {
    fun casesForPatientFlow(patientId: String): Flow<List<TreatmentCaseEntity>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized && session.activeClinicId.isNotBlank() && accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session)) {
                caseDao.casesForPatientFlow(session.activeClinicId, patientId)
            } else {
                flowOf(emptyList())
            }
        }

    fun allCasesFlow(clinicId: String): Flow<List<TreatmentCaseEntity>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized && session.activeClinicId == clinicId && accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session)) {
                caseDao.allCasesFlow(clinicId)
            } else {
                flowOf(emptyList())
            }
        }

    suspend fun getActiveCasesForPatientOnce(clinicId: String, patientId: String): List<TreatmentCaseEntity> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId || !accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session)) {
            return emptyList()
        }
        return caseDao.getActiveCasesForPatientOnce(clinicId, patientId)
    }

    suspend fun getByIdOnce(clinicId: String, id: String): TreatmentCaseEntity? {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId || !accessPolicy.can(Capability.TREATMENT_CASE_VIEW, session)) {
            return null
        }
        return caseDao.getByIdOnce(clinicId, id)
    }

    suspend fun upsertCase(case: TreatmentCaseEntity): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        if (!accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.TREATMENT_CASE_EDIT"))
        }
        val clinicId = session.activeClinicId
        if (case.clinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: TreatmentCase clinicId mismatch."))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = case.copy(
                        updatedAt = now,
                        version = case.version + 1
                    )
                    caseDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "treatment_cases",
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
            AppResult.Error(AppError.DatabaseError("Upsert treatment case failed", e))
        }
    }

    suspend fun upsertCaseLocallyOnly(case: TreatmentCaseEntity): AppResult<Unit> = try {
        caseDao.upsert(case)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert treatment case failed", e))
    }

    suspend fun deleteCaseLocallyOnly(clinicId: String, id: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId != clinicId || !accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.TREATMENT_CASE_EDIT"))
        }
        return try {
            getByIdOnce(clinicId, id)?.let { case ->
                val now = clock.now()
                val updated = case.copy(
                    isDeleted = true,
                    deletedAt = now,
                    updatedAt = now,
                    version = case.version + 1
                )
                caseDao.upsert(updated)
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Local delete treatment case failed", e))
        }
    }
}
