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
}
