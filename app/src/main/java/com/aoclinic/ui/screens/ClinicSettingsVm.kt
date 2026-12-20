package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.ClinicSettingsEntity
import com.aoclinic.data.repo.SystemRepository
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ClinicSettingsUiState(
    val clinicName: String = "",
    val doctorName: String = "",
    val specialtyTitle: String = "",
    val phone: String = "",
    val address: String = "",
    val email: String = "",
    val initialClinicName: String = "",
    val initialDoctorName: String = "",
    val initialSpecialtyTitle: String = "",
    val initialPhone: String = "",
    val initialAddress: String = "",
    val initialEmail: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val showSuccessSnackbar: Boolean = false
) {
    val isChanged: Boolean
        get() = clinicName != initialClinicName ||
                doctorName != initialDoctorName ||
                specialtyTitle != initialSpecialtyTitle ||
                phone != initialPhone ||
                address != initialAddress ||
                email != initialEmail
}

@HiltViewModel
class ClinicSettingsVm @Inject constructor(
    private val systemRepository: SystemRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ClinicSettingsUiState())
    val uiState: StateFlow<ClinicSettingsUiState> = _uiState.asStateFlow()

    private var activeClinicId: String = ""

    init {
        loadSettings()
    }

    fun loadSettings() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val cid = sessionManager.session.value.activeClinicId
            activeClinicId = cid
            try {
                val settings = systemRepository.getSettingsOnce(cid)
                if (settings != null) {
                    _uiState.update {
                        it.copy(
                            clinicName = settings.clinicName,
                            doctorName = settings.doctorName,
                            specialtyTitle = settings.specialtyTitle,
                            phone = settings.phone,
                            address = settings.address,
                            email = settings.email,
                            initialClinicName = settings.clinicName,
                            initialDoctorName = settings.doctorName,
                            initialSpecialtyTitle = settings.specialtyTitle,
                            initialPhone = settings.phone,
                            initialAddress = settings.address,
                            initialEmail = settings.email,
                            isLoading = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to load settings") }
            }
        }
    }

    fun updateClinicName(value: String) { _uiState.update { it.copy(clinicName = value) } }
    fun updateDoctorName(value: String) { _uiState.update { it.copy(doctorName = value) } }
    fun updateSpecialtyTitle(value: String) { _uiState.update { it.copy(specialtyTitle = value) } }
    fun updatePhone(value: String) { _uiState.update { it.copy(phone = value) } }
    fun updateAddress(value: String) { _uiState.update { it.copy(address = value) } }
    fun updateEmail(value: String) { _uiState.update { it.copy(email = value) } }

    fun dismissSnackbar() { _uiState.update { it.copy(showSuccessSnackbar = false) } }

    fun saveSettings() {
        val state = _uiState.value
        if (!state.isChanged || state.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val cid = activeClinicId.ifBlank { sessionManager.session.value.activeClinicId }
                val existing = systemRepository.getSettingsOnce(cid)

                val trimmedClinicName = state.clinicName.trim()
                val trimmedDoctorName = state.doctorName.trim()
                val trimmedSpecialtyTitle = state.specialtyTitle.trim()
                val trimmedPhone = state.phone.trim()
                val trimmedAddress = state.address.trim()
                val trimmedEmail = state.email.trim()

                val newSettings = (existing ?: ClinicSettingsEntity(clinicId = cid)).copy(
                    clinicId = cid,
                    clinicName = trimmedClinicName,
                    doctorName = trimmedDoctorName,
                    specialtyTitle = trimmedSpecialtyTitle,
                    phone = trimmedPhone,
                    address = trimmedAddress,
                    email = trimmedEmail,
                    updatedAt = System.currentTimeMillis()
                )

                systemRepository.upsertSettings(newSettings)

                _uiState.update {
                    it.copy(
                        clinicName = trimmedClinicName,
                        doctorName = trimmedDoctorName,
                        specialtyTitle = trimmedSpecialtyTitle,
                        phone = trimmedPhone,
                        address = trimmedAddress,
                        email = trimmedEmail,
                        initialClinicName = trimmedClinicName,
                        initialDoctorName = trimmedDoctorName,
                        initialSpecialtyTitle = trimmedSpecialtyTitle,
                        initialPhone = trimmedPhone,
                        initialAddress = trimmedAddress,
                        initialEmail = trimmedEmail,
                        isSaving = false,
                        showSuccessSnackbar = true,
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = e.message ?: "Failed to save settings") }
            }
        }
    }
}
