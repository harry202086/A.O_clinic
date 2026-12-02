package com.aoclinic.system

import org.junit.Assert.*
import org.junit.Test

class SyncBadgeTextTest {

    @Test
    fun testSyncBadgeTextDecision() {
        // pending 0 and nothing else -> no badge
        assertNull(syncBadgeText(pendingCount = 0, reviewableCount = 0, hasDeniedCollections = false))

        // pending 3 -> "3"
        assertEquals("3", syncBadgeText(pendingCount = 3, reviewableCount = 0, hasDeniedCollections = false))

        // reviewable 1 -> "!"
        assertEquals("!", syncBadgeText(pendingCount = 0, reviewableCount = 1, hasDeniedCollections = false))

        // denied non-empty -> "!"
        assertEquals("!", syncBadgeText(pendingCount = 0, reviewableCount = 0, hasDeniedCollections = true))

        // precedence: errors/denied take precedence over pending
        assertEquals("!", syncBadgeText(pendingCount = 5, reviewableCount = 2, hasDeniedCollections = false))
        assertEquals("!", syncBadgeText(pendingCount = 5, reviewableCount = 0, hasDeniedCollections = true))
    }
}
