package com.aoclinic.system

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class UserRole { OWNER, SPECIALIST, ASSISTANT, RECEPTION, NONE }

data class ClinicInfo(
    val id: String = "",
    val name: String = "",
    val inviteCode: String = ""
)

data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val name: String = "",
    val clinicName: String = "",
    val role: UserRole = UserRole.NONE,
    val clinicId: String = "",
    val inviteCode: String = "",
    val standardShare: Double = 40.0,
    val specialShare: Double = 50.0,
    val profileImage: String? = null,
    val availableClinics: List<ClinicInfo> = emptyList(),
    val status: String = "ACTIVE"
)

fun resolveCurrentName(profileName: String?, authDisplayName: String?): String {
    val pName = profileName?.trim() ?: ""
    if (pName.isNotBlank()) return pName
    val dName = authDisplayName?.trim() ?: ""
    if (dName.isNotBlank()) return dName
    return ""
}

fun buildMemberProfileUpdatePayload(
    currentName: String,
    currentEmail: String,
    docName: String?,
    docEmail: String?
): Map<String, Any>? {
    val trimmedName = currentName.trim()
    val lowerEmail = currentEmail.trim().lowercase()
    val normalizedDocName = docName?.trim() ?: ""
    val normalizedDocEmail = docEmail?.trim()?.lowercase() ?: ""

    val nameChanged = trimmedName.isNotBlank() && trimmedName != normalizedDocName
    val emailChanged = lowerEmail.isNotBlank() && lowerEmail != normalizedDocEmail

    if (!nameChanged && !emailChanged) {
        return null
    }

    val map = mutableMapOf<String, Any>("updatedAt" to System.currentTimeMillis())
    if (nameChanged) {
        map["name"] = trimmedName
    }
    if (emailChanged) {
        map["email"] = lowerEmail
    }
    return map
}

class AuthManager(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    val sessionManager: SessionManager? = null,
    private val accessPolicy: AccessPolicy = DefaultAccessPolicy(),
    private val priceListRepository: com.aoclinic.data.repo.PriceListRepository? = null
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var profileListener: ListenerRegistration? = null
    private var staffListener: ListenerRegistration? = null
    private var lastReadyClinicId: String? = null

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile

    private val _isLoggedIn = MutableStateFlow(auth.currentUser != null)
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedIn

    val isLoggedIn: Boolean get() = auth.currentUser != null
    val currentUid: String? get() = auth.currentUser?.uid

    private val _clinicStaff = MutableStateFlow<List<UserProfile>>(emptyList())
    val clinicStaff: StateFlow<List<UserProfile>> = _clinicStaff

    fun startStaffSync(clinicId: String) {
        staffListener?.remove()
        staffListener = db.collection("clinics").document(clinicId).collection("members")
            .addSnapshotListener { snapshot, e ->
                if (e != null) return@addSnapshotListener
                val staff = snapshot?.documents?.mapNotNull { doc ->
                    val status = doc.getString("status") ?: "ACTIVE"
                    if (status != "ACTIVE") return@mapNotNull null

                    val uid = doc.id
                    val email = doc.getString("email") ?: ""
                    val rawName = doc.getString("name") ?: ""
                    val name = rawName.ifBlank { email }
                    val roleStr = doc.getString("role") ?: "NONE"
                    val role = when(roleStr) {
                        "OWNER" -> UserRole.OWNER
                        "SPECIALIST" -> UserRole.SPECIALIST
                        "ASSISTANT" -> UserRole.ASSISTANT
                        "RECEPTION" -> UserRole.RECEPTION
                        else -> UserRole.NONE
                    }
                    val profileImage = doc.getString("profileImage")
                    UserProfile(
                        uid = uid,
                        email = email,
                        name = name,
                        role = role,
                        clinicId = clinicId,
                        profileImage = profileImage,
                        status = status
                    )
                } ?: emptyList()
                _clinicStaff.value = staff
            }
    }

    init {
        auth.addAuthStateListener {
            _isLoggedIn.value = it.currentUser != null
            if (it.currentUser == null) {
                profileListener?.remove()
                profileListener = null
                _userProfile.value = null
            } else {
                startProfileSync()
            }
        }

        scope.launch {
            sessionManager?.session?.collect { session ->
                if (session.sessionState == SessionState.SESSION_READY && session.activeClinicId.isNotBlank()) {
                    if (lastReadyClinicId != session.activeClinicId) {
                        val cId = session.activeClinicId
                        lastReadyClinicId = cId
                        ensureMemberProfile()
                        scope.launch {
                            try {
                                priceListRepository?.seedDiagnoses(cId)
                            } catch (e: Exception) {
                                Log.e("AuthManager", "Failed to seed diagnoses for clinic $cId: ${e.message}", e)
                            }
                        }
                    }
                } else if (session.sessionState != SessionState.SESSION_READY) {
                    lastReadyClinicId = null
                }

                val currentProfile = _userProfile.value
                if (currentProfile != null && session.activeClinicId.isNotBlank()) {
                    val updatedClinicId = if (session.activeClinicId.isNotBlank()) session.activeClinicId else currentProfile.clinicId
                    val updatedRole = if (session.role != UserRole.NONE) session.role else currentProfile.role
                    if (updatedClinicId != currentProfile.clinicId || updatedRole != currentProfile.role) {
                        _userProfile.value = currentProfile.copy(
                            clinicId = updatedClinicId,
                            role = updatedRole
                        )
                    }
                }
            }
        }
    }

    fun ensureMemberProfile(nameOverride: String? = null) {
        val session = sessionManager?.session?.value ?: return
        if (session.sessionState != SessionState.SESSION_READY || session.activeClinicId.isBlank() || session.uid.isBlank()) {
            return
        }
        val currentUser = auth.currentUser
        val profileName = _userProfile.value?.name
        val authDisplayName = currentUser?.displayName
        val currentName = nameOverride?.trim().takeIf { !it.isNullOrBlank() }
            ?: resolveCurrentName(profileName, authDisplayName)
        val currentEmail = (currentUser?.email ?: "").lowercase()

        scope.launch(Dispatchers.IO) {
            try {
                val context = com.google.firebase.FirebaseApp.getInstance().applicationContext
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val isOnline = cm?.activeNetwork != null
                if (!isOnline) return@launch

                val memberRef = db.collection("clinics").document(session.activeClinicId).collection("members").document(session.uid)
                val doc = memberRef.get().await()
                if (!doc.exists()) return@launch

                val docName = doc.getString("name")
                val docEmail = doc.getString("email")

                val payload = buildMemberProfileUpdatePayload(currentName, currentEmail, docName, docEmail)
                if (payload != null && payload.isNotEmpty()) {
                    memberRef.set(payload, SetOptions.merge()).await()
                }
            } catch (e: Exception) {
                if (e is com.google.firebase.firestore.FirebaseFirestoreException && e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    return@launch
                }
                val msg = e.message ?: ""
                if (msg.contains("PERMISSION_DENIED", ignoreCase = true)) {
                    return@launch
                }
                Log.w("AuthManager", "ensureMemberProfile failed: ${e.javaClass.simpleName}")
            }
        }
    }

    fun startProfileSync(mediaManager: MediaStoreManager? = null) {
        val uid = auth.currentUser?.uid ?: return
        
        profileListener?.remove()
        
        profileListener = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e("AuthManager", "Profile sync failed: ${e.message}", e)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    Log.w("AuthManager", "Profile document does not exist for uid: $uid")
                    return@addSnapshotListener
                }

                val currentSession = sessionManager?.session?.value

                val roleStr = snapshot.getString("role") ?: "NONE"
                val roleFromDb = when(roleStr) {
                    "OWNER" -> UserRole.OWNER
                    "SPECIALIST" -> UserRole.SPECIALIST
                    "ASSISTANT" -> UserRole.ASSISTANT
                    "RECEPTION" -> UserRole.RECEPTION
                    else -> UserRole.NONE
                }
                val effectiveRole = if (currentSession != null && currentSession.role != UserRole.NONE) {
                    currentSession.role
                } else {
                    roleFromDb
                }

                @Suppress("UNCHECKED_CAST")
                val clinicsRaw = snapshot.get("availableClinics") as? List<Map<String, String>>
                val availableClinics = clinicsRaw?.map { 
                    ClinicInfo(it["id"] ?: "", it["name"] ?: "", it["inviteCode"] ?: "")
                } ?: emptyList()

                val clinicIdFromDb = snapshot.getString("clinicId")
                val effectiveClinicId = if (currentSession != null && currentSession.activeClinicId.isNotBlank()) {
                    currentSession.activeClinicId
                } else if (!clinicIdFromDb.isNullOrBlank()) {
                    clinicIdFromDb
                } else {
                    availableClinics.firstOrNull()?.id ?: ""
                }

                _userProfile.value = UserProfile(
                    uid = uid,
                    email = auth.currentUser?.email ?: "",
                    name = snapshot.getString("name") ?: "",
                    clinicName = snapshot.getString("clinicName") ?: "",
                    role = effectiveRole,
                    clinicId = effectiveClinicId,
                    inviteCode = snapshot.getString("inviteCode") ?: "",
                    standardShare = snapshot.getDouble("standardShare") ?: 40.0,
                    specialShare = snapshot.getDouble("specialShare") ?: 50.0,
                    profileImage = snapshot.getString("profileImage"),
                    availableClinics = availableClinics
                )
            }
    }

    suspend fun checkUserByEmail(email: String): String? = null
    suspend fun migrateProfile(oldUid: String, newUid: String) {}
    fun isProfileComplete(uid: String): Boolean = true
    suspend fun fetchOrCreateUserProfile() {}
    suspend fun createOwnerProfile(uid: String, email: String, name: String, clinicName: String) {}
    suspend fun createSpecialistProfile(uid: String, email: String, name: String, clinicId: String, clinicName: String, inviteCode: String) {}
    suspend fun createAssistantProfile(uid: String, email: String, name: String, clinicId: String, clinicName: String, inviteCode: String) {}
    suspend fun createNewClinic(uid: String, clinicName: String): String = ""
    suspend fun joinClinicViaCode(uid: String, code: String): Boolean = false
    suspend fun switchClinic(uid: String, targetClinicId: String, clinicName: String = "", inviteCode: String = "") {
        sessionManager?.switchClinic(targetClinicId)
    }
    suspend fun linkStaffByEmail(email: String, clinicId: String, role: UserRole) {}
    suspend fun unlinkStaff(uid: String): AppResult<Unit> {
        val cid = sessionManager?.session?.value?.activeClinicId.orEmpty().ifBlank {
            userProfile.value?.clinicId.orEmpty()
        }
        if (cid.isBlank()) {
            return AppResult.Error(AppError.ValidationError("No active clinic to remove staff from"))
        }
        return try {
            val now = System.currentTimeMillis()
            db.collection("clinics").document(cid).collection("members").document(uid)
                .update(mapOf("status" to "REVOKED", "updatedAt" to now))
                .await()
            AppResult.Success(Unit)
        } catch (e: Exception) {
            Log.e("AuthManager", "Failed to revoke staff member $uid in clinic $cid", e)
            AppResult.Error(AppError.NetworkError(e.localizedMessage ?: "Failed to remove staff member", e))
        }
    }

    fun logout() {
        sessionManager?.logout() ?: auth.signOut()
    }

    suspend fun googleLogin(idToken: String): Boolean {
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            auth.signInWithCredential(credential).await()
            true
        } catch (e: Exception) {
            Log.e("AuthManager", "Google login failed", e)
            false
        }
    }

    suspend fun updateProfile(name: String, clinicName: String? = null, profileImage: String? = null) {
        val uid = currentUid ?: return
        val updates = mutableMapOf<String, Any>("name" to name)
        clinicName?.let { updates["clinicName"] = it }
        profileImage?.let { updates["profileImage"] = it }
        db.collection("users").document(uid).update(updates).await()
        ensureMemberProfile(nameOverride = name)
    }

    suspend fun changePassword(newPassword: String): Boolean {
        return try {
            auth.currentUser?.updatePassword(newPassword)?.await()
            true
        } catch (e: Exception) {
            Log.e("AuthManager", "Password change failed", e)
            false
        }
    }

    suspend fun getClinicStaff(clinicId: String): List<UserProfile> {
        return try {
            val snapshot = db.collection("clinics").document(clinicId).collection("members").get().await()
            snapshot.documents.mapNotNull { doc ->
                val uid = doc.id
                val email = doc.getString("email") ?: ""
                val rawName = doc.getString("name") ?: ""
                val name = rawName.ifBlank { email }
                val roleStr = doc.getString("role") ?: "NONE"
                val role = when(roleStr) {
                    "OWNER" -> UserRole.OWNER
                    "SPECIALIST" -> UserRole.SPECIALIST
                    "ASSISTANT" -> UserRole.ASSISTANT
                    "RECEPTION" -> UserRole.RECEPTION
                    else -> UserRole.NONE
                }
                UserProfile(uid = uid, email = email, name = name, role = role, clinicId = clinicId)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun hasAccess(requiredRole: UserRole): Boolean {
        val session = sessionManager?.session?.value
        if (session != null && session.isAuthorized) {
            return accessPolicy.can(
                when (requiredRole) {
                    UserRole.OWNER -> Capability.PRICE_LIST_MANAGE
                    UserRole.SPECIALIST -> Capability.CLINICAL_NOTE_EDIT
                    UserRole.ASSISTANT -> Capability.PAYMENT_RECORD
                    else -> Capability.SESSION_VIEW
                },
                session
            )
        }
        return false
    }
}
