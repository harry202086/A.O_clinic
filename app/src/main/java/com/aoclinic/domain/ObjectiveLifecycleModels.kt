package com.aoclinic.domain

import kotlinx.serialization.Serializable

/**
 * DOMAIN MODEL: Objective Lifecycle Phases.
 * Represents the current clinical stage of a treatment intention.
 * SPECIALTY-AGNOSTIC.
 */
@Serializable
enum class ObjectiveLifecyclePhase {
    PLANNED,        // Objective created but no clinical actions yet
    INITIATED,      // First clinical actions recorded
    ACTIVE,         // Ongoing treatment sequence
    STABILIZATION,  // Provisional phase (e.g. temporary restoration, interim device)
    HEALING,        // Observational phase (e.g. post-surgical, post-obturation)
    FOLLOW_UP,      // Maintenance or review phase
    PAUSED,         // Intentionally stopped but not abandoned
    INTERRUPTED,    // Stalled progression (due to inactivity or clinical gaps)
    COMPLETED,      // All clinical goals achieved
    ARCHIVED        // Logically removed from active tracking
}

/**
 * Represents the calculated state of an objective.
 */
@Serializable
data class ObjectiveLifecycleState(
    val objectiveId: String,
    val phase: ObjectiveLifecyclePhase,
    val reachedAt: Long,
    val reason: String? = null,
    val isInterrupted: Boolean = false,
    val daysInPhase: Int = 0
)
