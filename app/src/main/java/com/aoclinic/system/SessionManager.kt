package com.aoclinic.system

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.data.DatabaseVaultResolver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ResolveFailureAction {
    USE_CACHE,
    ERROR
}

enum class MemberSnapshotAction {
    NO_CHANGE,
    UPDATE_ROLE,
    REVOKE
}

data class CachedSession(
    val uid: String,
    val clinicId: String,
    val role: UserRole,
    val displayName: String,
    val savedAt: Long
)

enum class ErrorKind {
    TRANSIENT,
    PERMISSION_DENIED,
    OTHER
}

fun decideOnResolveFailure(
    cached: CachedSession?,
    authUid: String?,
    errorKind: ErrorKind
): ResolveFailureAction {
    if (cached == null || authUid == null) return ResolveFailureAction.ERROR
    if (cached.uid != authUid) return ResolveFailureAction.ERROR
    if (errorKind == ErrorKind.TRANSIENT) {
        return ResolveFailureAction.USE_CACHE
    }
    return ResolveFailureAction.ERROR
}

fun decideOnMemberSnapshot(
    currentRole: UserRole,
    fromCache: Boolean,
    exists: Boolean,
    status: String?,
    roleStr: String?
): MemberSnapshotAction {
    if (fromCache) return MemberSnapshotAction.NO_CHANGE
    if (!exists) return MemberSnapshotAction.REVOKE
    if (status != "ACTIVE") return MemberSnapshotAction.REVOKE

    val newRole = when (roleStr) {
        "OWNER" -> UserRole.OWNER
        "SPECIALIST" -> UserRole.SPECIALIST
        "ASSISTANT" -> UserRole.ASSISTANT
        "RECEPTION" -> UserRole.RECEPTION
        else -> UserRole.NONE
    }
    if (newRole == UserRole.NONE || newRole != currentRole) {
        if (newRole == UserRole.NONE) return MemberSnapshotAction.REVOKE
        return MemberSnapshotAction.UPDATE_ROLE
    }
    return MemberSnapshotAction.NO_CHANGE
}

fun classifyError(e: Throwable): ErrorKind {
    if (e is FirebaseFirestoreException) {
        return when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> ErrorKind.PERMISSION_DENIED
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> ErrorKind.TRANSIENT
            else -> ErrorKind.TRANSIENT
        }
    }
    if (e is IOException || e is java.net.SocketTimeoutException || e is java.net.UnknownHostException) {
        return ErrorKind.TRANSIENT
    }
    val msg = e.message?.lowercase() ?: ""
    if (msg.contains("unavailable") || msg.contains("offline") || msg.contains("network") || msg.contains("timeout") || msg.contains("deadline")) {
        return ErrorKind.TRANSIENT
    }
    return ErrorKind.OTHER
}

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
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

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
        unregisterNetworkCallback()
        clearSessionCache()
        updateState(ClinicSession(sessionState = SessionState.SIGNED_OUT), "User signed out or session torn down")
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let {
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
            networkCallback = null
        }
    }

    private fun saveSessionCache(uid: String, clinicId: String, role: UserRole, displayName: String) {
        try {
            val prefs = context.getSharedPreferences("session_cache", Context.MODE_PRIVATE)
            prefs.edit()
                .putString("uid", uid)
                .putString("clinicId", clinicId)
                .putString("role", role.name)
                .putString("displayName", displayName)
                .putLong("savedAt", System.currentTimeMillis())
                .apply()
        } catch (e: Exception) {
            Log.e("SessionManager", "Failed to save session cache", e)
        }
    }

    private fun loadSessionCache(): CachedSession? {
        return try {
            val prefs = context.getSharedPreferences("session_cache", Context.MODE_PRIVATE)
            val uid = prefs.getString("uid", null) ?: return null
            val clinicId = prefs.getString("clinicId", null) ?: return null
            val roleName = prefs.getString("role", null) ?: return null
            val displayName = prefs.getString("displayName", "") ?: ""
            val savedAt = prefs.getLong("savedAt", 0L)
            val role = try { UserRole.valueOf(roleName) } catch (_: Exception) { UserRole.NONE }
            if (uid.isBlank() || clinicId.isBlank() || role == UserRole.NONE) return null
            CachedSession(uid, clinicId, role, displayName, savedAt)
        } catch (e: Exception) {
            null
        }
    }

    private fun clearSessionCache() {
        try {
            val prefs = context.getSharedPreferences("session_cache", Context.MODE_PRIVATE)
            prefs.edit().clear().apply()
        } catch (e: Exception) {
            Log.e("SessionManager", "Failed to clear session cache", e)
        }
    }

    fun updateDisplayName(name: String) {
        val current = _session.value
        if (current.uid.isNotBlank()) {
            updateState(current.copy(displayName = name.trim()), "Updated display name")
        }
    }

    private fun watchForNetworkRecovery(uid: String, email: String) {
        if (networkCallback != null) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    super.onAvailable(network)
                    Log.i("SessionManager", "Network reconnected, re-running resolveSession")
                    unregisterNetworkCallback()
                    scope.launch {
                        resolveSession(uid, email)
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback!!)
        } catch (e: Exception) {
            Log.e("SessionManager", "Failed to register network recovery callback", e)
        }
    }

    private fun startMembershipWatch(clinicId: String, uid: String) {
        memberListener?.remove()
        memberListener = db.collection("clinics").document(clinicId)
            .collection("members").document(uid)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.w("SessionManager", "Membership watch error: ${e.message}")
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                val fromCache = snapshot.metadata.isFromCache
                val exists = snapshot.exists()
                val status = snapshot.getString("status")
                val roleStr = snapshot.getString("role")

                val currentRole = _session.value.role
                val action = decideOnMemberSnapshot(currentRole, fromCache, exists, status, roleStr)

                when (action) {
                    MemberSnapshotAction.NO_CHANGE -> {}
                    MemberSnapshotAction.REVOKE -> {
                        Log.w("SessionManager", "Membership revoked or suspended/missing from server")
                        clearSessionCache()
                        userListener?.remove()
                        userListener = null
                        memberListener?.remove()
                        memberListener = null
                        updateState(
                            ClinicSession(
                                uid = uid,
                                email = _session.value.email,
                                displayName = _session.value.displayName,
                                sessionState = SessionState.SESSION_ERROR
                            ),
                            "Membership revoked/suspended by server"
                        )
                    }
                    MemberSnapshotAction.UPDATE_ROLE -> {
                        val newRole = when (roleStr) {
                            "OWNER" -> UserRole.OWNER
                            "SPECIALIST" -> UserRole.SPECIALIST
                            "ASSISTANT" -> UserRole.ASSISTANT
                            "RECEPTION" -> UserRole.RECEPTION
                            else -> UserRole.NONE
                        }
                        Log.i("SessionManager", "Membership role updated from $currentRole to $newRole")
                        val current = _session.value
                        updateState(
                            current.copy(role = newRole),
                            "Membership role updated from server"
                        )
                    }
                }
            }
    }

    fun resolveSession(uid: String, email: String, candidateClinicIdOverride: String? = null) {
        userListener?.remove()
        userListener = null
        memberListener?.remove()
        memberListener = null
        unregisterNetworkCallback()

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
                    val cached = loadSessionCache()
                    if (decideOnResolveFailure(cached, uid, classifyError(e)) == ResolveFailureAction.USE_CACHE && cached != null) {
                        Log.i("SessionManager", "Offline fallback on user doc read failure: restoring session from cache for clinic=${cached.clinicId}")
                        saveSessionCache(uid, cached.clinicId, cached.role, cached.displayName)
                        updateState(
                            ClinicSession(
                                uid = uid,
                                email = email,
                                activeClinicId = cached.clinicId,
                                role = cached.role,
                                membershipStatus = MembershipStatus.ACTIVE,
                                sessionState = SessionState.SESSION_READY,
                                displayName = cached.displayName
                            ),
                            "Restored session from offline cache (user doc)"
                        )
                        startMembershipWatch(cached.clinicId, uid)
                        watchForNetworkRecovery(uid, email)
                        return@launch
                    }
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
                    val cached = loadSessionCache()
                    val firebaseUser = auth.currentUser
                    if (cached != null && cached.uid == uid && firebaseUser != null && classifyError(Exception("no candidates")) == ErrorKind.TRANSIENT) {
                        // If offline/transient and cached exists, use cache
                    }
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
                var memberReadException: Throwable? = null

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
                        memberReadException = e
                        break
                    }
                }

                if (memberReadFailed) {
                    Log.e("SessionManager", "Session resolution failed due to membership read error: $memberReadErrorMsg")
                    val cached = loadSessionCache()
                    val err = memberReadException ?: Exception(memberReadErrorMsg)
                    if (decideOnResolveFailure(cached, uid, classifyError(err)) == ResolveFailureAction.USE_CACHE && cached != null) {
                        Log.i("SessionManager", "Offline fallback on membership read failure: restoring session from cache for clinic=${cached.clinicId}")
                        saveSessionCache(uid, cached.clinicId, cached.role, cached.displayName)
                        updateState(
                            ClinicSession(
                                uid = uid,
                                email = email,
                                activeClinicId = cached.clinicId,
                                role = cached.role,
                                membershipStatus = MembershipStatus.ACTIVE,
                                sessionState = SessionState.SESSION_READY,
                                displayName = cached.displayName
                            ),
                            "Restored session from offline cache (membership read)"
                        )
                        startMembershipWatch(cached.clinicId, uid)
                        watchForNetworkRecovery(uid, email)
                        return@launch
                    }
                    updateState(
                        ClinicSession(uid = uid, email = email, sessionState = SessionState.SESSION_ERROR),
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

                saveSessionCache(uid, selected.clinicId, selected.role, displayName)
                startMembershipWatch(selected.clinicId, uid)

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
                val cached = loadSessionCache()
                if (decideOnResolveFailure(cached, uid, classifyError(e)) == ResolveFailureAction.USE_CACHE && cached != null) {
                    Log.i("SessionManager", "Offline fallback on resolution exception: restoring session from cache for clinic=${cached.clinicId}")
                    saveSessionCache(uid, cached.clinicId, cached.role, cached.displayName)
                    updateState(
                        ClinicSession(
                            uid = uid,
                            email = email,
                            activeClinicId = cached.clinicId,
                            role = cached.role,
                            membershipStatus = MembershipStatus.ACTIVE,
                            sessionState = SessionState.SESSION_READY,
                            displayName = cached.displayName
                        ),
                        "Restored session from offline cache (exception)"
                    )
                    startMembershipWatch(cached.clinicId, uid)
                    watchForNetworkRecovery(uid, email)
                    return@launch
                }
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

            saveSessionCache(currentSession.uid, targetClinicId, role, currentSession.displayName)
            startMembershipWatch(targetClinicId, currentSession.uid)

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
