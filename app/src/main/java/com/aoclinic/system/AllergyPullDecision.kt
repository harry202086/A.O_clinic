package com.aoclinic.system

import com.aoclinic.data.db.PatientAllergyEntity
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import java.security.MessageDigest

enum class AllergyPullAction {
    INSERT,
    REPLACE,
    IGNORE,
    IGNORE_METADATA_ONLY,
    IGNORE_CLINIC_MISMATCH,
    ID_COLLISION,
    CONFLICT_COPY
}

internal fun allergyContentHash(e: PatientAllergyEntity): String {
    val arr = buildJsonArray {
        add(JsonPrimitive(e.id))
        add(JsonPrimitive(e.version))
        add(JsonPrimitive(e.clinicId))
        add(JsonPrimitive(e.patientId))
        add(JsonPrimitive(e.allergen))
        add(JsonPrimitive(e.allergyType))
        add(JsonPrimitive(e.reactionDescription))
        add(JsonPrimitive(e.severity))
        add(JsonPrimitive(e.verificationState))
        add(JsonPrimitive(e.lifecycleState))
        add(JsonPrimitive(e.provenanceSource))
        add(JsonPrimitive(e.actorId))
        add(JsonPrimitive(e.actorName))
        add(JsonPrimitive(e.createdAt))
        add(JsonPrimitive(e.updatedAt))
        add(JsonPrimitive(e.isDeleted))
    }
    val jsonText = arr.toString()
    val bytes = MessageDigest.getInstance("SHA-256").digest(jsonText.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

internal fun allergyConflictCopyId(remote: PatientAllergyEntity): String {
    return "ALG_CONFLICT_" + remote.id + "_" + remote.version + "_" + allergyContentHash(remote)
}

internal fun decideAllergyPull(
    local: PatientAllergyEntity?,
    remote: PatientAllergyEntity,
    pathClinicId: String,
    existingAtCopyId: PatientAllergyEntity?
): AllergyPullAction {
    if (local == null) {
        return AllergyPullAction.INSERT
    }
    if (remote.version > local.version) {
        return AllergyPullAction.REPLACE
    }
    if (remote.version < local.version) {
        return AllergyPullAction.IGNORE
    }
    // Equal version
    if (remote == local) {
        return AllergyPullAction.IGNORE
    }
    if (remote.copy(
            revisionId = local.revisionId,
            parentRevisionId = local.parentRevisionId,
            sourceDeviceId = local.sourceDeviceId,
            syncStatus = local.syncStatus
        ) == local
    ) {
        return AllergyPullAction.IGNORE_METADATA_ONLY
    }
    if (remote.clinicId != pathClinicId || local.clinicId != pathClinicId) {
        return AllergyPullAction.IGNORE_CLINIC_MISMATCH
    }
    if (existingAtCopyId != null) {
        return if (existingAtCopyId.clinicId == pathClinicId && existingAtCopyId.patientId == remote.patientId) {
            AllergyPullAction.IGNORE
        } else {
            AllergyPullAction.ID_COLLISION
        }
    }
    return AllergyPullAction.CONFLICT_COPY
}

internal fun buildAllergyConflictCopy(remote: PatientAllergyEntity, newId: String): PatientAllergyEntity {
    return remote.copy(
        id = newId,
        lifecycleState = "CONFLICT_PENDING",
        reactionDescription = "CONFLICT: Remote update conflicted with local edit. Remote: ${remote.allergen} (${remote.verificationState})"
    )
}
