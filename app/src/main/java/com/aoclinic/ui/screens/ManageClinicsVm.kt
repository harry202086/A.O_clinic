package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ManageClinicsVm @Inject constructor(private val authManager: AuthManager) : ViewModel() {
    val userProfile = authManager.userProfile

    fun addClinic(name: String) {
        viewModelScope.launch {
            authManager.createNewClinic(authManager.currentUid ?: "", name)
        }
    }

    fun joinClinic(code: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val success = authManager.joinClinicViaCode(authManager.currentUid ?: "", code)
            if (success) onSuccess() else onError("Invalid Code or Network Error")
        }
    }

    fun selectClinic(clinic: ClinicInfo) {
        viewModelScope.launch {
            authManager.switchClinic(authManager.currentUid ?: "", clinic.id, clinic.name, clinic.inviteCode)
        }
    }
}
