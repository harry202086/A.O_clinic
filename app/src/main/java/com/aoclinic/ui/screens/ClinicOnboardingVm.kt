package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.repo.InvitationPreviewModel
import com.aoclinic.domain.AppResult
import com.aoclinic.system.SessionManager
import com.aoclinic.usecase.auth.AcceptInvitationUseCase
import com.aoclinic.usecase.auth.CreateClinicUseCase
import com.aoclinic.usecase.auth.PreviewInvitationUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class OnboardingStep {
    CREATE_CLINIC,
    JOIN_INPUT,
    JOIN_PREVIEW
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.CREATE_CLINIC,
    val isLoading: Boolean = false,
    val isAccepting: Boolean = false,
    val acceptError: String? = null,
    val acceptSuccess: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val clinicName: String = "",
    val credentialInput: String = "",
    val parsedClinicId: String? = null,
    val parsedInvitationId: String? = null,
    val parsedRawToken: String? = null,
    val previewData: InvitationPreviewModel? = null
)

@HiltViewModel
class ClinicOnboardingVm @Inject constructor(
    private val createClinicUseCase: CreateClinicUseCase,
    private val previewInvitationUseCase: PreviewInvitationUseCase,
    private val acceptInvitationUseCase: AcceptInvitationUseCase,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private val stableClinicId = UUID.randomUUID().toString()

    fun updateClinicName(name: String) {
        _uiState.value = _uiState.value.copy(clinicName = name, error = null)
    }

    fun updateCredentialInput(input: String) {
        _uiState.value = _uiState.value.copy(credentialInput = input, error = null)
    }

    fun setStep(step: OnboardingStep) {
        _uiState.value = _uiState.value.copy(step = step, error = null, acceptError = null)
    }

    fun createClinic() {
        val name = _uiState.value.clinicName.trim()
        if (name.isBlank() || name.length > 100) {
            _uiState.value = _uiState.value.copy(error = "اسم العيادة يجب أن يكون بين 1 و 100 حرف")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val result = createClinicUseCase(name, stableClinicId)
            when (result) {
                is AppResult.Success -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
                }
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = result.error.message)
                }
            }
        }
    }

    fun verifyCredential() {
        val input = _uiState.value.credentialInput.trim()
        val parts = input.split(":")
        if (parts.size != 2 || parts.any { it.isBlank() }) {
            _uiState.value = _uiState.value.copy(
                error = "Invalid credential format. Expected: clinicId:invitationId"
            )
            return
        }

        val clinicId = parts[0].trim()
        val invitationId = parts[1].trim()

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val result = previewInvitationUseCase(clinicId, invitationId)
            when (result) {
                is AppResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        step = OnboardingStep.JOIN_PREVIEW,
                        previewData = result.data,
                        parsedClinicId = clinicId,
                        parsedInvitationId = invitationId
                    )
                }
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.error.message
                    )
                }
            }
        }
    }

    fun acceptInvitation() {
        if (_uiState.value.isAccepting) return

        val clinicId = _uiState.value.parsedClinicId
        val invitationId = _uiState.value.parsedInvitationId

        if (clinicId.isNullOrBlank() || invitationId.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(acceptError = "Missing invitation credential details")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAccepting = true, acceptError = null)
            val result = acceptInvitationUseCase(clinicId, invitationId)
            when (result) {
                is AppResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isAccepting = false,
                        acceptSuccess = true,
                        parsedClinicId = null,
                        parsedInvitationId = null,
                        parsedRawToken = null
                    )
                    val session = sessionManager.session.value
                    if (session.uid.isNotBlank()) {
                        val currentActive = session.activeClinicId.takeIf { it.isNotBlank() }
                        sessionManager.resolveSession(session.uid, session.email, candidateClinicIdOverride = currentActive)
                    }
                }
                is AppResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isAccepting = false,
                        acceptError = result.error.message,
                        acceptSuccess = false
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null, acceptError = null)
    }
}
