package com.aoclinic.data.db

import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseGateTest {

    @Test
    fun testDecideBelow() {
        assertEquals(DatabaseDecision.BELOW, DatabaseGate.decide(148, 149, 150))
    }

    @Test
    fun testDecideOkMin() {
        assertEquals(DatabaseDecision.OK, DatabaseGate.decide(149, 149, 150))
    }

    @Test
    fun testDecideOkCurrent() {
        assertEquals(DatabaseDecision.OK, DatabaseGate.decide(150, 149, 150))
    }

    @Test
    fun testDecideAbove() {
        assertEquals(DatabaseDecision.ABOVE, DatabaseGate.decide(151, 149, 150))
    }
}
