package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.system.SecurityManager
import com.aoclinic.system.AuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecurityVm @Inject constructor(
    private val securityManager: SecurityManager,
    authManager: AuthManager
) : ViewModel() {

    val userProfile = authManager.userProfile
    
    val lockEnabledFlow = securityManager.lockEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
        
    val biometricEnabledFlow = securityManager.biometricEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
        
    val passcodeFlow = securityManager.passcodeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val hasPasscodeFlow = securityManager.hasPasscodeFlow
    suspend fun verifyPasscode(input: String): Boolean = securityManager.verifyPasscode(input)

    val failedAttemptsFlow = securityManager.failedAttemptsFlow
    val lockedUntilFlow = securityManager.lockedUntilFlow

    suspend fun recordFailedPinAttempt(): Int = securityManager.recordFailedPinAttempt()
    suspend fun resetFailedPinAttempts() = securityManager.resetFailedPinAttempts()

    fun setLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setLockEnabled(enabled)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setBiometricEnabled(enabled)
        }
    }

    fun setPasscode(passcode: String) {
        viewModelScope.launch {
            securityManager.setPasscode(passcode)
        }
    }
}
