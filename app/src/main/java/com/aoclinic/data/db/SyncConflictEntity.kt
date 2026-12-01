package com.aoclinic.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "sync_conflicts",
    indices = [Index(value = ["clinicId", "resolvedAt"])]
)
data class SyncConflictEntity(
    @PrimaryKey val id: String = IdGenerator.generate("CONF_"),
    val clinicId: String,
    val collection: String,
    val docId: String,
    val localJson: String,
    val remoteJson: String,
    val localVersion: Long,
    val remoteVersion: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null,
    val resolution: String? = null
)
