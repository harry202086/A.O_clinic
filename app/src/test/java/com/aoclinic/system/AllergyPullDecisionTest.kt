package com.aoclinic.system

import com.aoclinic.data.db.PatientAllergyEntity
import org.junit.Assert.*
import org.junit.Test

class AllergyPullDecisionTest {

    private fun base(
        id: String = "A1",
        clinicId: String = "C1",
        patientId: String = "P1",
        allergen: String = "Penicillin",
        allergyType: String = "DRUG",
        reactionDescription: String = "Rash",
        severity: String = "MODERATE",
        verificationState: String = "CONFIRMED",
        lifecycleState: String = "ACTIVE",
        provenanceSource: String = "CLINICIAN_ENTERED",
        actorId: String = "DOC1",
        actorName: String = "Dr Smith",
        createdAt: Long = 1000L,
        updatedAt: Long = 1000L,
        version: Long = 1L,
        revisionId: String = "R1",
        parentRevisionId: String? = null,
        sourceDeviceId: String = "D1",
        isDeleted: Boolean = false,
        syncStatus: String = "SYNCED"
    ): PatientAllergyEntity {
        return PatientAllergyEntity(
            id = id,
            clinicId = clinicId,
            patientId = patientId,
            allergen = allergen,
            allergyType = allergyType,
            reactionDescription = reactionDescription,
            severity = severity,
            verificationState = verificationState,
            lifecycleState = lifecycleState,
            provenanceSource = provenanceSource,
            actorId = actorId,
            actorName = actorName,
            createdAt = createdAt,
            updatedAt = updatedAt,
            version = version,
            revisionId = revisionId,
            parentRevisionId = parentRevisionId,
            sourceDeviceId = sourceDeviceId,
            isDeleted = isDeleted,
            syncStatus = syncStatus
        )
    }

    @Test
    fun nullLocalReturnsInsert() {
        assertEquals(AllergyPullAction.INSERT, decideAllergyPull(null, base()))
    }

    @Test
    fun higherRemoteVersionReturnsReplace() {
        val local = base(version = 1)
        val remote = base(version = 2)
        assertEquals(AllergyPullAction.REPLACE, decideAllergyPull(local, remote))
    }

    @Test
    fun lowerRemoteVersionReturnsIgnore() {
        val local = base(version = 2)
        val remote = base(version = 1)
        assertEquals(AllergyPullAction.IGNORE, decideAllergyPull(local, remote))
    }

    @Test
    fun identicalLocalAndRemoteReturnsIgnore() {
        val local = base()
        val remote = base()
        assertEquals(AllergyPullAction.IGNORE, decideAllergyPull(local, remote))
    }

    @Test
    fun allergenDiffersReturnsConflictCopy() {
        val local = base(allergen = "Penicillin")
        val remote = base(allergen = "Amoxicillin")
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_metadata_only_revisionId() {
        // pins today's behavior, not desired behavior
        val local = base(revisionId = "R1")
        val remote = base(revisionId = "R2")
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_metadata_only_sourceDeviceId() {
        // pins today's behavior, not desired behavior
        val local = base(sourceDeviceId = "D1")
        val remote = base(sourceDeviceId = "D2")
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_metadata_only_parentRevisionId() {
        // pins today's behavior, not desired behavior
        val local = base(parentRevisionId = null)
        val remote = base(parentRevisionId = "P1")
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_metadata_only_syncStatus() {
        // pins today's behavior, not desired behavior
        val local = base(syncStatus = "SYNCED")
        val remote = base(syncStatus = "PENDING")
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_metadata_only_updatedAt() {
        // pins today's behavior, not desired behavior
        val local = base(updatedAt = 1000L)
        val remote = base(updatedAt = 2000L)
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(local, remote))
    }

    @Test
    fun current_behavior_default_revisionId_random() {
        // pins today's behavior, not desired behavior
        val a1 = PatientAllergyEntity(id = "A1")
        val a2 = PatientAllergyEntity(id = "A1")
        assertNotEquals(a1.revisionId, a2.revisionId)
    }

    @Test
    fun current_behavior_repeated_pull_multiplies_copies() {
        // pins today's behavior, not desired behavior
        val store = mutableMapOf<String, PatientAllergyEntity>()
        val original = base(id = "A1", version = 1, revisionId = "R1")
        store[original.id] = original

        val remote = base(id = "A1", version = 1, revisionId = "R2", syncStatus = "SYNCED")

        val copyIds = listOf("C1", "C2", "C3")
        for (copyId in copyIds) {
            val local = store[remote.id]
            val action = decideAllergyPull(local, remote)
            assertEquals(AllergyPullAction.CONFLICT_COPY, action)
            val copy = buildAllergyConflictCopy(remote, copyId)
            store[copy.id] = copy
        }

        assertEquals(4, store.size)
        assertEquals(original, store["A1"])
        for (copyId in copyIds) {
            val copy = store[copyId]
            assertNotNull(copy)
            assertEquals("CONFLICT_PENDING", copy!!.lifecycleState)
            assertEquals("SYNCED", copy.syncStatus)
        }
    }
}
