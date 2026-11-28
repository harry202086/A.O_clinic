package com.aoclinic.domain

import com.aoclinic.data.db.TreatmentCaseEntity

sealed class AppResult<out T> {
    data class Success<out T>(val data: T) : AppResult<T>()
    data class Error(val error: AppError) : AppResult<Nothing>()

    fun getOrNull(): T? = (this as? Success)?.data
    fun exceptionOrNull(): Throwable? = (this as? Error)?.error?.throwable
}

sealed class AppError(val message: String, val throwable: Throwable? = null) {
    class DatabaseError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
    class NetworkError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
    class AuthError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
    class SyncError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
    class FinanceError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
    class ValidationError(msg: String) : AppError(msg)
    class ConflictError(msg: String, val candidates: List<TreatmentCaseEntity> = emptyList()) : AppError(msg)
    class UnknownError(msg: String, cause: Throwable? = null) : AppError(msg, cause)
}

inline fun <T> wrapResult(block: () -> T): AppResult<T> {
    return try {
        AppResult.Success(block())
    } catch (e: Exception) {
        AppResult.Error(AppError.UnknownError(e.message ?: "Unknown error", e))
    }
}
