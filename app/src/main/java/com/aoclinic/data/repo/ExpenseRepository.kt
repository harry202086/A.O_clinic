package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.Piastres
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExpenseRepository @Inject constructor(
    private val db: AppDatabase,
    private val expenseDao: ExpenseDao,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider
) {
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    fun allExpensesFlow(): Flow<List<ExpenseEntity>> = expenseDao.allExpensesFlow()
    fun getTotalExpensesFlow(since: Long): Flow<Double> = expenseDao.getTotalExpensesFlow(since)
    suspend fun getExpenseAnyByIdOnce(clinicId: String, id: String): ExpenseEntity? = expenseDao.getAnyByIdOnce(clinicId, id)

    suspend fun upsertExpense(expense: ExpenseEntity): AppResult<Unit> = try {
        val now = clock.now()
        val sessionClinicId = (try { sessionManager.session.value } catch (_: Exception) { null } as? ClinicSession)?.activeClinicId
        val clinicId = if (!sessionClinicId.isNullOrBlank()) sessionClinicId else (expense.clinicId.ifBlank { syncManager.authManager.userProfile.value?.clinicId ?: "" })
        val updated = expense.copy(clinicId = clinicId, updatedAt = now, version = expense.version + 1, amountPiastres = Piastres.fromPounds(expense.amount))
        db.withTransaction {
            val rowId = expenseDao.upsert(updated)
            if (rowId != -1L) {
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = updated.id,
                        collection = "expenses",
                        documentId = updated.id,
                        clinicId = clinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )
            }
        }
        try {
            syncManager.pushExpense(updated)
            db.pendingPushDao().delete(updated.id)
        } catch (_: Exception) {}
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Upsert expense failed", e))
    }

    suspend fun upsertExpenseLocallyOnly(expense: ExpenseEntity): AppResult<Unit> = try {
        expenseDao.upsert(expense)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert expense failed", e))
    }

    suspend fun deleteExpense(id: String): AppResult<Unit> = try {
        val sessionClinicId = (try { sessionManager.session.value } catch (_: Exception) { null } as? ClinicSession)?.activeClinicId
        val clinicId = if (!sessionClinicId.isNullOrBlank()) sessionClinicId else (syncManager.authManager.userProfile.value?.clinicId ?: "")
        val now = clock.now()
        db.withTransaction {
            expenseDao.delete(id)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = id,
                    collection = "expenses",
                    documentId = id,
                    clinicId = clinicId,
                    dataJson = "",
                    createdAt = now,
                    isDelete = true
                )
            )
        }
        try {
            syncManager.deleteExpense(id)
            db.pendingPushDao().delete(id)
        } catch (_: Exception) {}
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Delete expense failed", e))
    }

    suspend fun deleteExpenseLocallyOnly(id: String): AppResult<Unit> = try {
        expenseDao.delete(id)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete expense failed", e))
    }
}
