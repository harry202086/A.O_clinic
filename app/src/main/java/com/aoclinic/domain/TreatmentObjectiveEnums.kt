package com.aoclinic.domain

import kotlinx.serialization.Serializable

@Serializable
enum class ObjectiveStatus {
    PLANNED, ACTIVE, ON_HOLD, COMPLETED, CANCELLED
}

@Serializable
enum class ObjectivePriority {
    LOW, NORMAL, HIGH, URGENT
}

@Serializable
enum class ObjectiveType {
    RCT, CROWN, FILLING, EXTRACTION, SCALING, IMPLANT, ORTHO, PROSTHETIC, SURGERY, CONSULTATION
}
