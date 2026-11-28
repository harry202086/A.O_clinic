package com.aoclinic.data.repo

import com.aoclinic.data.db.*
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
class TreatmentPlanRepository @Inject constructor(
    private val db: AppDatabase,
    private val recommendationDao: TreatmentRecommendationDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider
) {
    fun recommendationsForPatientFlow(patientId: String): Flow<List<TreatmentRecommendationEntity>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized && session.activeClinicId.isNotBlank()) {
                recommendationDao.recommendationsForPatientFlow(session.activeClinicId, patientId)
            } else {
                flowOf(emptyList())
            }
        }

    fun allRecommendationsFlow(clinicId: String): Flow<List<TreatmentRecommendationEntity>> =
        recommendationDao.allRecommendationsFlow(clinicId)

    suspend fun getByIdOnce(clinicId: String, id: String): TreatmentRecommendationEntity? =
        recommendationDao.getByIdOnce(clinicId, id)

    suspend fun upsertRecommendation(recommendation: TreatmentRecommendationEntity): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        val clinicId = session.activeClinicId
        if (recommendation.clinicId != clinicId) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: TreatmentRecommendation clinicId mismatch."))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val updated = recommendation.copy(
                        updatedAt = now,
                        version = recommendation.version + 1
                    )
                    recommendationDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "treatment_recommendations",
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
            AppResult.Error(AppError.DatabaseError("Upsert treatment recommendation failed", e))
        }
    }

    suspend fun upsertRecommendationLocallyOnly(recommendation: TreatmentRecommendationEntity): AppResult<Unit> = try {
        recommendationDao.upsert(recommendation)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert treatment recommendation failed", e))
    }

    suspend fun deleteRecommendationLocallyOnly(clinicId: String, id: String): AppResult<Unit> = try {
        getByIdOnce(clinicId, id)?.let { rec ->
            val now = clock.now()
            val updated = rec.copy(
                isDeleted = true,
                deletedAt = now,
                updatedAt = now,
                version = rec.version + 1
            )
            recommendationDao.upsert(updated)
        }
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete treatment recommendation failed", e))
    }
}
