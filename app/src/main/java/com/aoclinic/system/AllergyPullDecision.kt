package com.aoclinic.system

import com.aoclinic.data.db.PatientAllergyEntity

enum class AllergyPullAction {
    INSERT,
    REPLACE,
    IGNORE,
    CONFLICT_COPY
}

internal fun decideAllergyPull(local: PatientAllergyEntity?, remote: PatientAllergyEntity): AllergyPullAction {
    if (local == null) {
        return AllergyPullAction.INSERT
    }
    return when {
        remote.version > local.version -> AllergyPullAction.REPLACE
        remote.version == local.version && remote != local -> AllergyPullAction.CONFLICT_COPY
        else -> AllergyPullAction.IGNORE
    }
}

internal fun buildAllergyConflictCopy(remote: PatientAllergyEntity, newId: String): PatientAllergyEntity {
    return remote.copy(
        id = newId,
        lifecycleState = "CONFLICT_PENDING",
        reactionDescription = "CONFLICT: Remote update conflicted with local edit. Remote: ${remote.allergen} (${remote.verificationState})"
    )
}
