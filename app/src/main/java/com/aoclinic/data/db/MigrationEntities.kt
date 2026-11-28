package com.aoclinic.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "migration_anomaly_logs")
data class MigrationAnomalyLogEntity(
    @PrimaryKey val id: String,
    val legacyRecordId: String,
    val sourceField: String,
    val sourceValue: String,
    val anomalyType: String,
    val message: String,
    val timestamp: Long
)

@Serializable
@Entity(tableName = "migration_quarantine_entities")
data class MigrationQuarantineEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val recordJson: String,
    val reason: String,
    val timestamp: Long
)

@Dao
interface MigrationAnomalyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(anomaly: MigrationAnomalyLogEntity)

    @Query("SELECT * FROM migration_anomaly_logs")
    suspend fun getAllOnce(): List<MigrationAnomalyLogEntity>

    @Query("DELETE FROM migration_anomaly_logs")
    suspend fun deleteAll()
}

@Dao
interface MigrationQuarantineDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MigrationQuarantineEntity)

    @Query("SELECT * FROM migration_quarantine_entities")
    suspend fun getAllOnce(): List<MigrationQuarantineEntity>

    @Query("DELETE FROM migration_quarantine_entities")
    suspend fun deleteAll()
}
