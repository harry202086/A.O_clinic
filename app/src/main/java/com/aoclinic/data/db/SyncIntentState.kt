package com.aoclinic.data.db

import androidx.room.*

enum class SyncIntentStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    RETRYABLE,
    DEAD_LETTER
}

@Entity(
    tableName = "sync_intents_v2",
    indices = [Index("status"), Index("clinicId")]
)
data class SyncIntentV2Entity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val collection: String,
    val documentId: String,
    val isDelete: Boolean,
    val status: SyncIntentStatus,
    val attempts: Int,
    val lastAttemptTimestamp: Long,
    val errorMessage: String?
)

@Dao
interface SyncIntentV2Dao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(intent: SyncIntentV2Entity)

    @Query("SELECT * FROM sync_intents_v2 WHERE status IN ('PENDING', 'RETRYABLE')")
    suspend fun getPendingOrRetryable(): List<SyncIntentV2Entity>

    @Query("SELECT * FROM sync_intents_v2 WHERE status = 'PROCESSING' AND lastAttemptTimestamp < :staleThreshold")
    suspend fun getStaleProcessing(staleThreshold: Long): List<SyncIntentV2Entity>

    @Query("SELECT * FROM sync_intents_v2 WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SyncIntentV2Entity?

    @Query("DELETE FROM sync_intents_v2 WHERE id = :id")
    suspend fun delete(id: String)
}
