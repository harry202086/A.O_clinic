package com.aoclinic.ui.screens

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.repo.BackendAuthorityRepository
import com.aoclinic.data.repo.InvitationModel
import com.aoclinic.data.repo.InvitationsUiState
import com.aoclinic.domain.AppResult
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.Capability
import com.aoclinic.system.DefaultAccessPolicy
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.usecase.auth.CreateInvitationUseCase
import com.aoclinic.usecase.auth.RevokeInvitationUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StaffUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val createdCredentialPayload: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ManageDoctorsVm @Inject constructor(
    val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val backendAuthorityRepository: BackendAuthorityRepository,
    private val createInvitationUseCase: CreateInvitationUseCase,
    private val revokeInvitationUseCase: RevokeInvitationUseCase,
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy()
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(StaffUiState())
    val uiState = _uiState.asStateFlow()

    // Canonical authorization evaluation for STAFF_MANAGE
    val canManageStaff: StateFlow<Boolean> = sessionManager.session
        .map { session -> accessPolicy.can(Capability.STAFF_MANAGE, session) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Combined staff list from AuthManager
    val staff: StateFlow<List<UserProfile>> = authManager.clinicStaff
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val doctors: StateFlow<List<UserProfile>> = staff
        .map { s -> s.filter { it.role == UserRole.SPECIALIST } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val assistants: StateFlow<List<UserProfile>> = staff
        .map { s -> s.filter { it.role == UserRole.ASSISTANT } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingInvitationsState: StateFlow<InvitationsUiState> = sessionManager.session
        .map { it.activeClinicId }
        .distinctUntilChanged()
        .flatMapLatest { cid ->
            if (cid.isBlank()) flowOf(InvitationsUiState.Success(emptyList()))
            else backendAuthorityRepository.observePendingInvitations(cid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InvitationsUiState.Loading)

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                if (session.activeClinicId.isNotBlank()) {
                    authManager.startStaffSync(session.activeClinicId)
                }
            }
        }
    }

    fun inviteStaff(email: String, role: UserRole) {
        val currentSession = sessionManager.session.value
        Log.d("AO_INVITE_TRACE", "ManageDoctorsVm.inviteStaff entry: email=$email, role=${role.name}, sessionState=${currentSession.sessionState}, isAuthorized=${currentSession.isAuthorized}, activeClinicId='${currentSession.activeClinicId}'")

        if (!accessPolicy.can(Capability.STAFF_MANAGE, currentSession)) {
            Log.w("AO_INVITE_TRACE", "ManageDoctorsVm REJECTED: STAFF_MANAGE capability check failed")
            _uiState.value = StaffUiState(statusMessage = "Permission denied: Cannot manage staff", isError = true)
            return
        }

        if (role == UserRole.OWNER) {
            Log.w("AO_INVITE_TRACE", "ManageDoctorsVm REJECTED: OWNER role forbidden")
            _uiState.value = StaffUiState(statusMessage = "Cannot invite OWNER role via staff invitation", isError = true)
            return
        }

        val clinicId = currentSession.activeClinicId.takeIf { it.isNotBlank() } ?: run {
            Log.e("AO_INVITE_TRACE", "ManageDoctorsVm REJECTED: activeClinicId is blank")
            _uiState.value = StaffUiState(statusMessage = "Error: No active clinic context", isError = true)
            return
        }

        if (email.isBlank()) {
            android.util.Log.w("AO_INVITE_TRACE", "ManageDoctorsVm REJECTED: email is blank")
            _uiState.value = StaffUiState(statusMessage = "Email cannot be blank", isError = true)
            return
        }

        viewModelScope.launch {
            _uiState.value = StaffUiState(isLoading = true)
            android.util.Log.d("AO_INVITE_TRACE", "ManageDoctorsVm launching CreateInvitationUseCase: clinicId='$clinicId', role='${role.name}', email='${email.trim().lowercase()}'")
            val result = createInvitationUseCase(clinicId, role.name, email.trim().lowercase())
            when (result) {
                is AppResult.Success -> {
                    Log.d("AO_INVITE_TRACE", "ManageDoctorsVm RESULT SUCCESS")
                    val invId = result.data["invitationId"] as? String
                    if (!invId.isNullOrBlank()) {
                        val credential = "$clinicId:$invId"
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            statusMessage = "Invitation created successfully for ${email.trim()}!",
                            isError = false,
                            createdCredentialPayload = credential
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            statusMessage = "Invitation created, but credential payload was malformed",
                            isError = true
                        )
                    }
                }
                is AppResult.Error -> {
                    Log.e("AO_INVITE_TRACE", "ManageDoctorsVm RESULT ERROR: ${result.error.message}", result.error.throwable)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        statusMessage = result.error.message,
                        isError = true
                    )
                }
            }
        }
    }

    fun clearCreatedCredential() {
        _uiState.value = _uiState.value.copy(createdCredentialPayload = null)
    }

    fun revokeInvitation(invitationId: String) {
        val currentSession = sessionManager.session.value
        if (!accessPolicy.can(Capability.STAFF_MANAGE, currentSession)) {
            _uiState.value = _uiState.value.copy(statusMessage = "Permission denied: Cannot revoke invitation", isError = true)
            return
        }

        val clinicId = currentSession.activeClinicId.takeIf { it.isNotBlank() } ?: run {
            _uiState.value = StaffUiState(statusMessage = "Error: No active clinic context", isError = true)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val result = revokeInvitationUseCase(clinicId, invitationId)
            when (result) {
                is AppResult.Success -> {
                    _uiState.value = StaffUiState(isLoading = false, statusMessage = "Invitation revoked successfully", isError = false)
                }
                is AppResult.Error -> {
                    _uiState.value = StaffUiState(isLoading = false, statusMessage = result.error.message, isError = true)
                }
            }
        }
    }

    fun linkStaff(email: String, role: UserRole) {
        inviteStaff(email, role)
    }

    fun unlinkStaff(uid: String) {
        val currentSession = sessionManager.session.value
        if (!accessPolicy.can(Capability.STAFF_MANAGE, currentSession)) {
            _uiState.value = _uiState.value.copy(statusMessage = "Permission denied: Cannot remove staff", isError = true)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                when (val result = authManager.unlinkStaff(uid)) {
                    is AppResult.Success -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, statusMessage = "Staff member removed", isError = false)
                    }
                    is AppResult.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, statusMessage = result.error.message, isError = true)
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, statusMessage = e.localizedMessage ?: "Failed to remove staff member", isError = true)
            }
        }
    }

    fun clearStatus() {
        _uiState.value = _uiState.value.copy(statusMessage = null, isError = false)
    }
}
