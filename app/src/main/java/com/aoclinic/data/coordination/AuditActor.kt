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
        if (passedId.isNotBlank() && passedId != "SYSTEM") {
            return Pair(passedId, passedName.ifBlank { "Doctor" })
        }
        val session = try { sessionManager?.session?.value } catch (_: Exception) { null }
        if (session != null && session.uid.isNotBlank()) {
            val name = session.actorName
            return Pair(session.uid, if (name.isNotBlank()) name else "Doctor")
        }
        val profile = authManager?.userProfile?.value
        if (profile != null && profile.uid.isNotBlank()) {
            val name = profile.name.ifBlank { "Doctor" }
            return Pair(profile.uid, name)
        }
        return Pair("SYSTEM", "System Actor")
    }
}
