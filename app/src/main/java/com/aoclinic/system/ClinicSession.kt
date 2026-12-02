package com.aoclinic.system

enum class MembershipStatus {
    ACTIVE,
    INVITED,
    SUSPENDED,
    REVOKED
}

enum class SessionState {
    SIGNED_OUT,
    AUTHENTICATING,
    IDENTITY_READY,
    RESOLVING_SESSION,
    SESSION_READY,
    SWITCHING_CLINIC,
    SESSION_ERROR,
    ONBOARDING_REQUIRED,
    EMAIL_VERIFICATION_REQUIRED
}

data class ClinicSession(
    val uid: String = "",
    val email: String = "",
    val activeClinicId: String = "",
    val role: UserRole = UserRole.NONE,
    val membershipStatus: MembershipStatus = MembershipStatus.REVOKED,
    val sessionState: SessionState = SessionState.SIGNED_OUT,
    val displayName: String = ""
) {
    val actorName: String
        get() = displayName.trim().ifBlank { email.ifBlank { "Doctor" } }

    val isAuthorized: Boolean
        get() = sessionState == SessionState.SESSION_READY &&
                activeClinicId.isNotBlank() &&
                membershipStatus == MembershipStatus.ACTIVE &&
                role != UserRole.NONE
}
