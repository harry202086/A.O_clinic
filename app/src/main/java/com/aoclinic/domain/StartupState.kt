package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class StartupState {
    INITIALIZING,
    HYDRATING,
    SAFE_READONLY,
    READY,
    RECOVERY_REQUIRED
}
