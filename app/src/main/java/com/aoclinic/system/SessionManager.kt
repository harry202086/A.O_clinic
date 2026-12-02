package com.aoclinic.system

import android.content.Context
import android.content.Intent
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.data.DatabaseVaultResolver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val vaultResolver: DatabaseVaultResolver,
    private val vaultMigrator: VaultMigrator
) {
    private val scope = CoroutineScope(Dispatchers.IO)
    private var userListener: ListenerRegistration? = null
    private var memberListener: ListenerRegistration? = null

    private val _session = MutableStateFlow(ClinicSession(sessionState = SessionState.SIGNED_OUT))
    val session: StateFlow<ClinicSession> = _session

    init {
        auth.addAuthStateListener { firebaseAuth ->
            val firebaseUser = firebaseAuth.currentUser
            if (firebaseUser == null) {
                teardownSession()
            } else {
                scope.launch {
                    resolveSession(firebaseUser.uid, firebaseUser.email ?: "")
                }
            }
        }
    }

    private fun updateState(newState: ClinicSession, reason: String) {
        val oldState = _session.value.sessionState
        _session.value = newState
        if (BuildConfig.DEBUG && oldState != newState.sessionState) {
            Log.w("SESSION_STATE", "Transition: $oldState -> ${newState.sessionState} (Reason: $reason)")
        }
    }

    private fun teardownSession() {
        userListener?.remove()
        userListener = null
        memberListener?.remove()
        memberListener = null
        updateState(ClinicSession(sessionState = SessionState.SIGNED_OUT), "User signed out or session torn down")
    }

    fun updateDisplayName(name: String) {
        val current = _session.value
        if (current.uid.isNotBlank()) {
            updateState(current.copy(displayName = name.trim()), "Updated display name")
        }
    }

    fun resolveSession(uid: String, email: String, candidateClinicIdOverride: String? = null) {
        userListener?.remove()
        memberListener?.remove()

        updateState(
            _session.value.copy(
                uid = uid,
                email = email,
                sessionState = SessionState.RESOLVING_SESSION
            ),
            "Resolving session for $uid"
        )

        scope.launch {
            try {
                val userDocTask = db.collection("users").document(uid).get()
                val userSnapshot = try {
                    userDocTask.await()
                } catch (e: Exception) {
                    Log.e("SessionManager", "Failed to read user document for uid=$uid due to exception", e)
                    updateState(
                        ClinicSession(uid = uid, email = email, sessionState = SessionState.SESSION_ERROR),
                        "User document read failed: ${e.message}"
                    )
                    return@launch
                }

                val displayName = userSnapshot.getString("name") ?: ""

                val candidates = mutableListOf<String>()
                if (!candidateClinicIdOverride.isNullOrBlank()) {
                    candidates.add(candidateClinicIdOverride)
                }

                if (userSnapshot.exists()) {
                    val persistedClinicId = userSnapshot.getString("clinicId")
                    if (!persistedClinicId.isNullOrBlank() && !candidates.contains(persistedClinicId)) {
                        candidates.add(persistedClinicId)
                    }
                    @Suppress("UNCHECKED_CAST")
                    val clinicIds = userSnapshot.get("clinicIds") as? List<String> ?: emptyList()
                    clinicIds.forEach { id ->
                        if (id.isNotBlank() && !candidates.contains(id)) {
                            candidates.add(id)
                        }
                    }
                }

                if (candidates.isEmpty()) {
                    val firebaseUser = auth.currentUser
                    if (firebaseUser != null && !firebaseUser.isEmailVerified) {
                        Log.i("SessionManager", "Email unverified and no clinics for uid=$uid, routing to EMAIL_VERIFICATION_REQUIRED")
                        updateState(
                            ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.EMAIL_VERIFICATION_REQUIRED),
                            "Email unverified and no candidate clinics"
                        )
                    } else {
                        Log.i("SessionManager", "No candidate clinics found for uid=$uid, routing to ONBOARDING_REQUIRED")
                        updateState(
                            ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.ONBOARDING_REQUIRED),
                            "No candidate clinics found"
                        )
                    }
                    return@launch
                }

                data class VerifiedMembership(
                    val clinicId: String,
                    val role: UserRole,
                    val status: MembershipStatus
                )

                val activeMemberships = mutableListOf<VerifiedMembership>()
                val restrictedMemberships = mutableListOf<VerifiedMembership>()

                var memberReadFailed = false
                var memberReadErrorMsg: String? = null

                for (clinicId in candidates) {
                    try {
                        val memberDoc = db.collection("clinics").document(clinicId)
                            .collection("members").document(uid)
                            .get()
                            .await()

                        if (memberDoc.exists()) {
                            val statusStr = memberDoc.getString("status") ?: "REVOKED"
                            val roleStr = memberDoc.getString("role") ?: "NONE"

                            val membershipStatus = when (statusStr) {
                                "ACTIVE" -> MembershipStatus.ACTIVE
                                "INVITED" -> MembershipStatus.INVITED
                                "SUSPENDED" -> MembershipStatus.SUSPENDED
                                else -> MembershipStatus.REVOKED
                            }

                            val role = when (roleStr) {
                                "OWNER" -> UserRole.OWNER
                                "SPECIALIST" -> UserRole.SPECIALIST
                                "ASSISTANT" -> UserRole.ASSISTANT
                                "RECEPTION" -> UserRole.RECEPTION
                                else -> UserRole.NONE
                            }

                            val isDocIdMatched = memberDoc.id == uid

                            if (isDocIdMatched && role != UserRole.NONE) {
                                val info = VerifiedMembership(clinicId, role, membershipStatus)
                                if (membershipStatus == MembershipStatus.ACTIVE) {
                                    activeMemberships.add(info)
                                } else {
                                    restrictedMemberships.add(info)
                                }
                            }
                        } else {
                            Log.i("SessionManager", "Membership document absent for uid=$uid in clinic=$clinicId (stale candidate)")
                        }
                    } catch (e: Exception) {
                        Log.e("SessionManager", "Critical error reading membership for clinic $clinicId", e)
                        memberReadFailed = true
                        memberReadErrorMsg = e.message
                        break
                    }
                }

                if (memberReadFailed) {
                    Log.e("SessionManager", "Session resolution failed due to membership read error: $memberReadErrorMsg")
                    updateState(
                        ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.SESSION_ERROR),
                        "Membership read error: $memberReadErrorMsg"
                    )
                    return@launch
                }

                if (activeMemberships.isEmpty()) {
                    val firebaseUser = auth.currentUser
                    if (firebaseUser != null && !firebaseUser.isEmailVerified) {
                        Log.i("SessionManager", "Email unverified and no active memberships for uid=$uid, routing to EMAIL_VERIFICATION_REQUIRED")
                        updateState(
                            ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.EMAIL_VERIFICATION_REQUIRED),
                            "Email unverified and no active memberships"
                        )
                    } else if (restrictedMemberships.isNotEmpty()) {
                        updateState(
                            ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.SESSION_ERROR),
                            "Restricted memberships present"
                        )
                    } else {
                        updateState(
                            ClinicSession(uid = uid, email = email, displayName = displayName, sessionState = SessionState.ONBOARDING_REQUIRED),
                            "No active memberships"
                        )
                    }
                    return@launch
                }

                val selected = if (!candidateClinicIdOverride.isNullOrBlank()) {
                    activeMemberships.find { it.clinicId == candidateClinicIdOverride }
                } else {
                    val currentActive = _session.value.activeClinicId
                    if (currentActive.isNotBlank()) {
                        activeMemberships.find { it.clinicId == currentActive }
                    } else if (activeMemberships.size == 1) {
                        activeMemberships.first()
                    } else {
                        null
                    }
                }

                if (selected == null) {
                    Log.w("SessionManager", "Multiple active memberships found with no explicit valid selection. Requiring explicit selection.")
                    updateState(
                        ClinicSession(
                            uid = uid,
                            email = email,
                            displayName = displayName,
                            sessionState = SessionState.SESSION_ERROR
                        ),
                        "Multiple active memberships without valid selection"
                    )
                    return@launch
                }

                val migrationResult = vaultMigrator.migrateIfNeeded(selected.clinicId)
                if (migrationResult is VaultMigrationResult.Migrated || migrationResult is VaultMigrationResult.RecoveredOrphanVault) {
                    val msg = if (migrationResult is VaultMigrationResult.Migrated) "Vault migration newly completed for clinicId='${selected.clinicId}'. Restarting process to bind Room Singleton to ${migrationResult.vaultName}" else "Vault orphan recovery completed for clinicId='${selected.clinicId}'. Restarting process to bind Room Singleton."
                    Log.i("VAULT", msg)
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    if (launchIntent != null) {
                        val restartIntent = Intent.makeRestartActivityTask(launchIntent.component)
                        context.startActivity(restartIntent)
                        Runtime.getRuntime().exit(0)
                    }
                }

                updateState(
                    ClinicSession(
                        uid = uid,
                        email = email,
                        activeClinicId = selected.clinicId,
                        role = selected.role,
                        membershipStatus = MembershipStatus.ACTIVE,
                        sessionState = SessionState.SESSION_READY,
                        displayName = displayName
                    ),
                    "Session ready for clinic=${selected.clinicId}"
                )

            } catch (e: Exception) {
                Log.e("SessionManager", "Session resolution failed with exception", e)
                updateState(
                    ClinicSession(uid = uid, email = email, sessionState = SessionState.SESSION_ERROR),
                    "Resolution exception: ${e.message}"
                )
            }
        }
    }

    suspend fun switchClinic(targetClinicId: String) {
        val currentSession = _session.value
        if (!currentSession.isAuthorized) {
            throw IllegalStateException("Cannot switch clinic from unauthorized session state.")
        }

        updateState(currentSession.copy(sessionState = SessionState.SWITCHING_CLINIC), "Switching clinic to $targetClinicId")

        try {
            val memberDoc = db.collection("clinics").document(targetClinicId).collection("members").document(currentSession.uid).get().await()

            if (!memberDoc.exists()) {
                throw IllegalStateException("SECURITY_VIOLATION: No canonical membership found for target clinic $targetClinicId")
            }

            val statusStr = memberDoc.getString("status") ?: "REVOKED"
            val roleStr = memberDoc.getString("role") ?: "NONE"

            if (statusStr != "ACTIVE") {
                throw IllegalStateException("SECURITY_VIOLATION: Target clinic membership is not ACTIVE (status=$statusStr)")
            }

            val role = when (roleStr) {
                "OWNER" -> UserRole.OWNER
                "SPECIALIST" -> UserRole.SPECIALIST
                "ASSISTANT" -> UserRole.ASSISTANT
                "RECEPTION" -> UserRole.RECEPTION
                else -> UserRole.NONE
            }

            if (role == UserRole.NONE) {
                throw IllegalStateException("SECURITY_VIOLATION: Target clinic role is NONE")
            }

            vaultMigrator.migrateIfNeeded(targetClinicId)
            vaultResolver.setActiveVault(targetClinicId)

            Log.i("VAULT", "Switching clinic to '$targetClinicId'. Restarting process to bind Room Singleton.")
            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (launchIntent != null) {
                val restartIntent = Intent.makeRestartActivityTask(launchIntent.component)
                context.startActivity(restartIntent)
                Runtime.getRuntime().exit(0)
            }

            updateState(
                ClinicSession(
                    uid = currentSession.uid,
                    email = currentSession.email,
                    activeClinicId = targetClinicId,
                    role = role,
                    membershipStatus = MembershipStatus.ACTIVE,
                    sessionState = SessionState.SESSION_READY,
                    displayName = currentSession.displayName
                ),
                "Switched clinic to $targetClinicId successfully"
            )

        } catch (e: Exception) {
            Log.e("SessionManager", "Clinic switch failed", e)
            updateState(currentSession.copy(sessionState = SessionState.SESSION_READY), "Clinic switch failed, reverted")
            throw e
        }
    }

    fun logout() {
        teardownSession()
        auth.signOut()
    }

    fun retryResolve() {
        val currentUser = auth.currentUser
        if (currentUser != null) {
            resolveSession(currentUser.uid, currentUser.email ?: "")
        }
    }
}
