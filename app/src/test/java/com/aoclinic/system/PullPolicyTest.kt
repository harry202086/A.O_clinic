package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class PullPolicyTest {

    @Test
    fun testApplyToothState() {
        assertTrue(PullPolicy.applyToothState(null, 100L))
        assertTrue(PullPolicy.applyToothState(50L, 100L))
        assertFalse(PullPolicy.applyToothState(100L, 100L))
        assertFalse(PullPolicy.applyToothState(150L, 100L))
    }

    @Test
    fun testApplyFact() {
        assertTrue(PullPolicy.applyFact(null, 2L))
        assertTrue(PullPolicy.applyFact(1L, 2L))
        assertFalse(PullPolicy.applyFact(2L, 2L))
        assertFalse(PullPolicy.applyFact(3L, 2L))
    }

    @Test
    fun testCanonicalProcedureDecision_pendingLocalPushTrue_remoteNewer_contentDiffersTrue_givesSkip() {
        val decision = PullPolicy.canonicalProcedureDecision(
            localUpdatedAt = 100L,
            remoteUpdatedAt = 200L,
            contentDiffers = true,
            hasPendingLocalPush = true
        )
        assertEquals(PullDecision.SKIP, decision)
    }

    @Test
    fun testCanonicalProcedureDecision_pendingLocalPushFalse_remoteNewer_contentDiffersTrue_givesApply() {
        val decision = PullPolicy.canonicalProcedureDecision(
            localUpdatedAt = 100L,
            remoteUpdatedAt = 200L,
            contentDiffers = true,
            hasPendingLocalPush = false
        )
        assertEquals(PullDecision.APPLY, decision)
    }
}
