package com.aoclinic.system

import com.aoclinic.domain.AppError
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log

@Singleton
class GlobalErrorManager @Inject constructor() {
    private val _errors = MutableSharedFlow<AppError>(extraBufferCapacity = 10)
    val errors = _errors.asSharedFlow()

    fun reportError(error: AppError) {
        Log.e("GlobalError", "Reported: ${error.message}", error.throwable)
        _errors.tryEmit(error)
    }
}
