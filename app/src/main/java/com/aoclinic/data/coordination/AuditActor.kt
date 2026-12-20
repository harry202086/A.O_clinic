package com.aoclinic.data.coordination

import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager

object AuditActor {
    fun resolve(
        sessionManager: SessionManager?,
        authManager: AuthManager?,
        passedId: String,
        passedName: String
    ): Pair<String, String> {
        val session = try { sessionManager?.session?.value } catch (_: Exception) { null }
        val profile = authManager?.userProfile?.value
        val sessionUid = session?.uid ?: ""
        val activeUid = sessionUid.ifBlank { authManager?.currentUid ?: "" }

        if (passedId.isNotBlank() && passedId != "SYSTEM" && activeUid.isNotBlank() && passedId == activeUid) {
            val name = when {
                session != null && session.uid.isNotBlank() && passedId == session.uid ->
                    session.actorName.ifBlank { "Doctor" }
                passedName.isNotBlank() ->
                    passedName
                else ->
                    "Doctor"
            }
            return Pair(passedId, name)
        }
        if (session != null && session.uid.isNotBlank()) {
            return Pair(session.uid, session.actorName.ifBlank { "Doctor" })
        }
        if (profile != null && profile.uid.isNotBlank()) {
            return Pair(profile.uid, profile.name.ifBlank { "Doctor" })
        }
        return Pair(activeUid, "System Actor")
    }
}
