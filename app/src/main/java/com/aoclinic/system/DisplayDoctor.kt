package com.aoclinic.system

fun displayDoctor(stored: String?, session: ClinicSession): String {
    if (stored.isNullOrBlank()) return "N/A"
    if (stored.equals(session.email, ignoreCase = true)) {
        return session.actorName
    }
    return stored
}
