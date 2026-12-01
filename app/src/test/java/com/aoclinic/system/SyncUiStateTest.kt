package com.aoclinic.system

import com.aoclinic.data.sync.SyncUiState
import com.aoclinic.ui.components.SyncStateIndicator
import com.aoclinic.ui.components.toIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncUiStateTest {

    @Test
    fun testToIndicatorMapping() {
        // SYNCED + 0 pending -> null
        val state1 = SyncUiState(status = SyncStatus.SYNCED, pendingCount = 0)
        assertNull(state1.toIndicator())

        // SYNCED + 3 pending -> SYNCING
        val state2 = SyncUiState(status = SyncStatus.SYNCED, pendingCount = 3)
        assertEquals(SyncStateIndicator.SYNCING, state2.toIndicator())

        // NO_INTERNET + 5 pending -> SAVED_LOCALLY (offline beats pending)
        val state3 = SyncUiState(status = SyncStatus.NO_INTERNET, pendingCount = 5)
        assertEquals(SyncStateIndicator.SAVED_LOCALLY, state3.toIndicator())

        // FIREBASE_ERROR + 0 -> NEEDS_ATTENTION
        val state4 = SyncUiState(status = SyncStatus.FIREBASE_ERROR, pendingCount = 0)
        assertEquals(SyncStateIndicator.NEEDS_ATTENTION, state4.toIndicator())

        // SYNCED + reviewableCount > 0 -> NEEDS_ATTENTION
        val state5 = SyncUiState(status = SyncStatus.SYNCED, pendingCount = 0, reviewableCount = 2)
        assertEquals(SyncStateIndicator.NEEDS_ATTENTION, state5.toIndicator())
    }
}
