package com.aoclinic.data.db

import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseVersionCheckTest {

    @Test
    fun testDecideBelow() {
        val decision = DatabaseVersionCheck.decide(140, 149)
        assertEquals(DatabaseVersionDecision.BELOW, decision)
    }

    @Test
    fun testDecideOk() {
        val decision = DatabaseVersionCheck.decide(149, 149)
        assertEquals(DatabaseVersionDecision.OK, decision)
    }

    @Test
    fun testDecideAbove() {
        val decision = DatabaseVersionCheck.decide(150, 149)
        assertEquals(DatabaseVersionDecision.ABOVE, decision)
    }

    @Test
    fun testDecideFromCacheOk() {
        val decision = DatabaseVersionCheck.decideFromCache(149, true, 149)
        assertEquals(CacheDecision.OK, decision)
    }

    @Test
    fun testDecideFromCacheFresh() {
        val decision = DatabaseVersionCheck.decideFromCache(0, false, 149)
        assertEquals(CacheDecision.FRESH, decision)
    }

    @Test
    fun testDecideFromCacheCheck() {
        val decision = DatabaseVersionCheck.decideFromCache(100, true, 149)
        assertEquals(CacheDecision.CHECK, decision)
    }
}
