package com.aoclinic.persistence

import com.aoclinic.data.db.*
import org.junit.Test
import org.junit.Assert.*

class PurePersistenceTest {

    @Test
    fun testSyncIntentV2EntityCreation() {
        val intent = SyncIntentV2Entity(
            id = "test-1",
            clinicId = "clinic-A",
            collection = "patients",
            documentId = "p-1",
            isDelete = false,
            status = SyncIntentStatus.PENDING,
            attempts = 1,
            lastAttemptTimestamp = 123456789L,
            errorMessage = null
        )
        assertEquals("test-1", intent.id)
        assertEquals(SyncIntentStatus.PENDING, intent.status)
        assertEquals("clinic-A", intent.clinicId)
    }
}
