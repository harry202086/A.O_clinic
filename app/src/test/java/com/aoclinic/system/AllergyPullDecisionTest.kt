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
        assertEquals(AllergyPullAction.INSERT, decideAllergyPull(null, base(), "C1", null))
    }

    @Test
    fun higherRemoteVersionReturnsReplace() {
        val local = base(version = 1)
        val remote = base(version = 2)
        assertEquals(AllergyPullAction.REPLACE, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun lowerRemoteVersionReturnsIgnore() {
        val local = base(version = 2)
        val remote = base(version = 1)
        assertEquals(AllergyPullAction.IGNORE, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun identicalLocalAndRemoteReturnsIgnore() {
        val local = base()
        val remote = base()
        assertEquals(AllergyPullAction.IGNORE, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun metadataOnly_revisionId() {
        val local = base(revisionId = "R1")
        val remote = base(revisionId = "R2")
        assertEquals(AllergyPullAction.IGNORE_METADATA_ONLY, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun metadataOnly_sourceDeviceId() {
        val local = base(sourceDeviceId = "D1")
        val remote = base(sourceDeviceId = "D2")
        assertEquals(AllergyPullAction.IGNORE_METADATA_ONLY, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun metadataOnly_parentRevisionId() {
        val local = base(parentRevisionId = null)
        val remote = base(parentRevisionId = "P1")
        assertEquals(AllergyPullAction.IGNORE_METADATA_ONLY, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun metadataOnly_parentRevisionId_nullVsEmpty() {
        val local = base(parentRevisionId = null)
        val remote = base(parentRevisionId = "")
        assertEquals(AllergyPullAction.IGNORE_METADATA_ONLY, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun metadataOnly_syncStatus() {
        val local = base(syncStatus = "SYNCED")
        val remote = base(syncStatus = "PENDING")
        assertEquals(AllergyPullAction.IGNORE_METADATA_ONLY, decideAllergyPull(local, remote, "C1", null))
    }

    @Test
    fun clinicIdMismatch_returnsIgnoreClinicMismatch() {
        val local = base(clinicId = "C1")
        val remote = base(clinicId = "C2", allergen = "Amoxicillin")
        assertEquals(AllergyPullAction.IGNORE_CLINIC_MISMATCH, decideAllergyPull(local, remote, "C1", null))
        assertEquals(AllergyPullAction.IGNORE_CLINIC_MISMATCH, decideAllergyPull(local, base(clinicId = "C1", allergen = "Amoxicillin"), "C2", null))
    }

    @Test
    fun contentDifference_patientId() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(patientId = "P1"), base(patientId = "P2"), "C1", null))
    }

    @Test
    fun contentDifference_allergen() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(allergen = "Penicillin"), base(allergen = "Amoxicillin"), "C1", null))
    }

    @Test
    fun contentDifference_allergyType() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(allergyType = "DRUG"), base(allergyType = "FOOD"), "C1", null))
    }

    @Test
    fun contentDifference_reactionDescription() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(reactionDescription = "Rash"), base(reactionDescription = "Hives"), "C1", null))
    }

    @Test
    fun contentDifference_severity() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(severity = "MILD"), base(severity = "SEVERE"), "C1", null))
    }

    @Test
    fun contentDifference_verificationState() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(verificationState = "UNVERIFIED"), base(verificationState = "CONFIRMED"), "C1", null))
    }

    @Test
    fun contentDifference_lifecycleState() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(lifecycleState = "ACTIVE"), base(lifecycleState = "RESOLVED"), "C1", null))
    }

    @Test
    fun contentDifference_provenanceSource() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(provenanceSource = "PATIENT_REPORTED"), base(provenanceSource = "CLINICIAN_ENTERED"), "C1", null))
    }

    @Test
    fun contentDifference_actorId() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(actorId = "DOC1"), base(actorId = "DOC2"), "C1", null))
    }

    @Test
    fun contentDifference_actorName() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(actorName = "Dr Smith"), base(actorName = "Dr Jones"), "C1", null))
    }

    @Test
    fun contentDifference_createdAt() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(createdAt = 1000L), base(createdAt = 2000L), "C1", null))
    }

    @Test
    fun contentDifference_updatedAt() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(updatedAt = 1000L), base(updatedAt = 2000L), "C1", null))
    }

    @Test
    fun contentDifference_isDeleted() {
        assertEquals(AllergyPullAction.CONFLICT_COPY, decideAllergyPull(base(isDeleted = false), base(isDeleted = true), "C1", null))
    }

    @Test
    fun hash_isStableAnd64HexChars() {
        val h1 = allergyContentHash(base())
        val h2 = allergyContentHash(base())
        assertEquals(64, h1.length)
        assertTrue(h1.matches(Regex("^[0-9a-f]{64}$")))
        assertEquals(h1, h2)
    }

    @Test
    fun hash_everyHashedFieldChangesHash() {
        val b = base()
        val hBase = allergyContentHash(b)

        assertNotEquals(hBase, allergyContentHash(b.copy(id = "A2")))
        assertNotEquals(hBase, allergyContentHash(b.copy(version = 2L)))
        assertNotEquals(hBase, allergyContentHash(b.copy(clinicId = "C2")))
        assertNotEquals(hBase, allergyContentHash(b.copy(patientId = "P2")))
        assertNotEquals(hBase, allergyContentHash(b.copy(allergen = "Aspirin")))
        assertNotEquals(hBase, allergyContentHash(b.copy(allergyType = "FOOD")))
        assertNotEquals(hBase, allergyContentHash(b.copy(reactionDescription = "Hives")))
        assertNotEquals(hBase, allergyContentHash(b.copy(severity = "SEVERE")))
        assertNotEquals(hBase, allergyContentHash(b.copy(verificationState = "UNVERIFIED")))
        assertNotEquals(hBase, allergyContentHash(b.copy(lifecycleState = "INACTIVE")))
        assertNotEquals(hBase, allergyContentHash(b.copy(provenanceSource = "PATIENT_REPORTED")))
        assertNotEquals(hBase, allergyContentHash(b.copy(actorId = "DOC2")))
        assertNotEquals(hBase, allergyContentHash(b.copy(actorName = "Dr Jones")))
        assertNotEquals(hBase, allergyContentHash(b.copy(createdAt = 2000L)))
        assertNotEquals(hBase, allergyContentHash(b.copy(updatedAt = 2000L)))
        assertNotEquals(hBase, allergyContentHash(b.copy(isDeleted = true)))
    }

    @Test
    fun hash_concatenationBoundary_allergenAndAllergyType() {
        val h1 = allergyContentHash(base(allergen = "a", allergyType = "bc"))
        val h2 = allergyContentHash(base(allergen = "ab", allergyType = "c"))
        assertNotEquals(h1, h2)
    }

    @Test
    fun hash_specialCharactersArabicEmoji() {
        val oddText = "special , \" \\ [ ] | \u0001 حساسية 🤧"
        val h1 = allergyContentHash(base(reactionDescription = oddText))
        val h2 = allergyContentHash(base(reactionDescription = oddText))
        assertEquals(h1, h2)

        val h3 = allergyContentHash(base(reactionDescription = oddText + " "))
        assertNotEquals(h1, h3)
    }

    @Test
    fun hash_metadataChangesKeepHashIdentical() {
        val h1 = allergyContentHash(base(revisionId = "R1", parentRevisionId = null, sourceDeviceId = "D1", syncStatus = "SYNCED"))
        val h2 = allergyContentHash(base(revisionId = "R2", parentRevisionId = "P1", sourceDeviceId = "D2", syncStatus = "PENDING"))
        assertEquals(h1, h2)
    }

    @Test
    fun fakeStore_threeIdenticalPullsGivesOriginalPlusOneCopy() {
        val store = mutableMapOf<String, PatientAllergyEntity>()
        val original = base(id = "A1", version = 1, allergen = "Penicillin")
        store[original.id] = original

        val remote = base(id = "A1", version = 1, allergen = "Amoxicillin", syncStatus = "SYNCED")

        for (i in 1..3) {
            val local = store[remote.id]
            val copyId = allergyConflictCopyId(remote)
            val existingAtCopyId = store[copyId]
            val action = decideAllergyPull(local, remote, "C1", existingAtCopyId)

            when (action) {
                AllergyPullAction.INSERT, AllergyPullAction.REPLACE -> store[remote.id] = remote
                AllergyPullAction.CONFLICT_COPY -> {
                    val copy = buildAllergyConflictCopy(remote, copyId)
                    store[copy.id] = copy
                }
                AllergyPullAction.IGNORE, AllergyPullAction.IGNORE_METADATA_ONLY -> {}
                AllergyPullAction.IGNORE_CLINIC_MISMATCH -> {}
                AllergyPullAction.ID_COLLISION -> fail("Unexpected ID_COLLISION")
            }
        }

        assertEquals(2, store.size)
        assertEquals(original, store["A1"])

        val copyId = allergyConflictCopyId(remote)
        val copy = store[copyId]
        assertNotNull(copy)
        assertEquals("CONFLICT_PENDING", copy!!.lifecycleState)
        assertEquals("SYNCED", copy.syncStatus)
    }

    @Test
    fun fakeStore_differentSeverityAddsAnotherCopy() {
        val store = mutableMapOf<String, PatientAllergyEntity>()
        val original = base(id = "A1", version = 1, allergen = "Penicillin", severity = "MILD")
        store[original.id] = original

        // First remote pull
        val remote1 = base(id = "A1", version = 1, allergen = "Penicillin", severity = "MODERATE")
        val copyId1 = allergyConflictCopyId(remote1)
        val action1 = decideAllergyPull(store[remote1.id], remote1, "C1", store[copyId1])
        assertEquals(AllergyPullAction.CONFLICT_COPY, action1)
        store[copyId1] = buildAllergyConflictCopy(remote1, copyId1)

        // Second remote pull with different severity
        val remote2 = base(id = "A1", version = 1, allergen = "Penicillin", severity = "SEVERE")
        val copyId2 = allergyConflictCopyId(remote2)
        val action2 = decideAllergyPull(store[remote2.id], remote2, "C1", store[copyId2])
        assertEquals(AllergyPullAction.CONFLICT_COPY, action2)
        store[copyId2] = buildAllergyConflictCopy(remote2, copyId2)

        assertEquals(3, store.size)
    }

    @Test
    fun fakeStore_copySetToInactiveIsNotOverwritten() {
        val store = mutableMapOf<String, PatientAllergyEntity>()
        val original = base(id = "A1", version = 1, allergen = "Penicillin")
        store[original.id] = original

        val remote = base(id = "A1", version = 1, allergen = "Amoxicillin")
        val copyId = allergyConflictCopyId(remote)

        // First pull creates conflict copy
        val action1 = decideAllergyPull(store[remote.id], remote, "C1", store[copyId])
        assertEquals(AllergyPullAction.CONFLICT_COPY, action1)
        store[copyId] = buildAllergyConflictCopy(remote, copyId)

        // User sets copy to INACTIVE
        val inactivated = store[copyId]!!.copy(lifecycleState = "INACTIVE")
        store[copyId] = inactivated

        // Pull same remote again
        val action2 = decideAllergyPull(store[remote.id], remote, "C1", store[copyId])
        assertEquals(AllergyPullAction.IGNORE, action2)

        assertEquals("INACTIVE", store[copyId]!!.lifecycleState)
    }

    @Test
    fun fakeStore_occupiedIdWithAnotherPatientIdGivesIdCollision() {
        val local = base(id = "A1", patientId = "P1")
        val remote = base(id = "A1", patientId = "P1", allergen = "Amoxicillin")
        val copyId = allergyConflictCopyId(remote)

        val occupiedByOtherPatient = base(id = copyId, clinicId = "C1", patientId = "P999")

        val action = decideAllergyPull(local, remote, "C1", occupiedByOtherPatient)
        assertEquals(AllergyPullAction.ID_COLLISION, action)
    }
}
