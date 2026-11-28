package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.BuildConfig
import com.aoclinic.system.AuthManager
import com.aoclinic.system.UserRole
import com.aoclinic.system.ClinicInfo
import com.aoclinic.domain.AuthMode
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class AuthUiState(
    val authMode: AuthMode = AuthMode.LOGIN,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val isProfileIncomplete: Boolean = false,
    val email: String = "",
    val displayName: String = ""
)

@HiltViewModel
class AuthVm @Inject constructor(
    private val authManager: AuthManager,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setAuthMode(mode: AuthMode) {
        _uiState.value = _uiState.value.copy(authMode = mode, error = null)
    }

    fun login(emailOrPhone: String, pass: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val finalEmail = if (!emailOrPhone.contains("@")) "$emailOrPhone@aoclinic.com" else emailOrPhone.trim()
                auth.signInWithEmailAndPassword(finalEmail, pass).await()
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = mapAuthException(e))
            }
        }
    }

    fun processGoogleIdToken(idToken: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val success = authManager.googleLogin(idToken)
                if (success) {
                    val user = auth.currentUser
                    val uid = user?.uid ?: ""
                    val userEmail = user?.email ?: ""

                    val existingUid = authManager.checkUserByEmail(userEmail)
                    if (existingUid != null && existingUid != uid) {
                        authManager.migrateProfile(existingUid, uid)
                    }

                    if (authManager.isProfileComplete(uid)) {
                        authManager.fetchOrCreateUserProfile()
                        _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            isProfileIncomplete = true,
                            email = userEmail,
                            displayName = user?.displayName ?: ""
                        )
                    }
                } else {
                    _uiState.value = _uiState.value.copy(isLoading = false, error = "فشلت المصادقة عبر جوجل / Google authentication failed")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = mapAuthException(e))
            }
        }
    }

    fun register(
        fullName: String,
        email: String,
        pass: String,
        role: UserRole,
        clinicName: String,
        inviteCode: String
    ) {
        if (pass.length < 8) {
            _uiState.value = _uiState.value.copy(
                error = "كلمة المرور يجب ألا تقل عن 8 حروف / Password must be at least 8 characters"
            )
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                if (role == UserRole.SPECIALIST || role == UserRole.ASSISTANT) {
                    validateInviteCode(inviteCode)
                }

                val authResult = auth.createUserWithEmailAndPassword(email.trim(), pass).await()
                authResult.user?.sendEmailVerification()?.await()

                val uid = authResult.user!!.uid

                when (role) {
                    UserRole.OWNER -> authManager.createOwnerProfile(uid, email, fullName, clinicName)
                    UserRole.SPECIALIST -> {
                        val clinic = getClinicByInviteCode(inviteCode)
                        authManager.createSpecialistProfile(uid, email, fullName, clinic.id, clinic.name, inviteCode)
                    }
                    UserRole.ASSISTANT -> {
                        val clinic = getClinicByInviteCode(inviteCode)
                        authManager.createAssistantProfile(uid, email, fullName, clinic.id, clinic.name, inviteCode)
                    }
                    else -> {}
                }
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = mapAuthException(e))
            }
        }
    }

    fun sendPasswordResetEmail(email: String, onResult: (String) -> Unit) {
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            onResult("يرجى إدخال البريد الإلكتروني أولاً / Please enter your email address")
            return
        }
        viewModelScope.launch {
            try {
                auth.sendPasswordResetEmail(trimmed).await()
            } catch (e: Exception) {
                // Ignore error to avoid revealing if email exists
            }
            onResult("لو البريد الإلكتروني مسجّل، ستصلك رسالة لإعادة تعيين كلمة المرور / If registered, you will receive a password reset link")
        }
    }

    fun completeProfile(
        fullName: String,
        role: UserRole,
        clinicName: String,
        inviteCode: String
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val user = auth.currentUser ?: throw Exception("No user logged in")
                val uid = user.uid
                val userEmail = user.email ?: ""

                when (role) {
                    UserRole.OWNER -> authManager.createOwnerProfile(uid, userEmail, fullName, clinicName)
                    UserRole.SPECIALIST -> {
                        val clinic = getClinicByInviteCode(inviteCode)
                        authManager.createSpecialistProfile(uid, userEmail, fullName, clinic.id, clinic.name, inviteCode)
                    }
                    UserRole.ASSISTANT -> {
                        val clinic = getClinicByInviteCode(inviteCode)
                        authManager.createAssistantProfile(uid, userEmail, fullName, clinic.id, clinic.name, inviteCode)
                    }
                    else -> {}
                }
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = mapAuthException(e))
            }
        }
    }

    private suspend fun validateInviteCode(code: String) {
        val query = db.collection("users")
            .whereEqualTo("inviteCode", code)
            .get().await()
        if (query.isEmpty) throw Exception("Invalid Invite Code")
    }

    private suspend fun getClinicByInviteCode(code: String): ClinicInfo {
        val query = db.collection("users")
            .whereEqualTo("inviteCode", code)
            .get().await()
        if (query.isEmpty) throw Exception("Invalid Invite Code")
        val doc = query.documents[0]
        return ClinicInfo(
            id = doc.getString("clinicId") ?: doc.id,
            name = doc.getString("clinicName") ?: "Clinic",
            inviteCode = code
        )
    }

    private fun mapAuthException(e: Exception): String {
        val errorCode = (e as? FirebaseAuthException)?.errorCode ?: ""
        val debugInfo = if (BuildConfig.DEBUG) " [Code: $errorCode, Msg: ${e.message}]" else ""
        val userMsg = when {
            e.message?.contains("8") == true || errorCode == "ERROR_WEAK_PASSWORD" -> 
                "كلمة المرور ضعيفة جداً (يجب ألا تقل عن 8 حروف) / Password is too weak (minimum 8 characters)"
            errorCode == "ERROR_EMAIL_ALREADY_IN_USE" -> 
                "البريد الإلكتروني مستخدم بالفعل / Email already in use"
            errorCode == "ERROR_INVALID_EMAIL" -> 
                "صيغة البريد الإلكتروني غير صحيحة / Invalid email format"
            errorCode == "ERROR_INVALID_CREDENTIAL" || errorCode == "ERROR_WRONG_PASSWORD" || errorCode == "ERROR_USER_NOT_FOUND" -> 
                "البريد الإلكتروني أو كلمة المرور غير صحيحة / Invalid email or password"
            errorCode == "ERROR_NETWORK_REQUEST_FAILED" -> 
                "لا يوجد اتصال بالإنترنت / No internet connection"
            errorCode == "ERROR_TOO_MANY_REQUESTS" -> 
                "محاولات كثيرة خاطئة، يرجى المحاولة لاحقاً / Too many requests, please try again later"
            else -> e.localizedMessage ?: "حدث خطأ في المصادقة / Authentication error"
        }
        return userMsg + debugInfo
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun setError(message: String) {
        _uiState.value = _uiState.value.copy(error = message)
    }
}
