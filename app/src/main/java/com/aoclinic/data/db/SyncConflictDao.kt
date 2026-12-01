package com.aoclinic.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncConflictDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SyncConflictEntity)

    @Query("SELECT * FROM sync_conflicts WHERE clinicId = :clinicId AND resolvedAt IS NULL ORDER BY createdAt DESC")
    fun unresolvedFlow(clinicId: String): Flow<List<SyncConflictEntity>>

    @Query("SELECT COUNT(*) FROM sync_conflicts WHERE clinicId = :clinicId AND resolvedAt IS NULL")
    fun unresolvedCount(clinicId: String): Flow<Int>

    @Query("UPDATE sync_conflicts SET resolvedAt = :resolvedAt, resolution = :resolution WHERE id = :id")
    suspend fun markResolved(id: String, resolvedAt: Long, resolution: String)

    @Query("SELECT * FROM sync_conflicts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SyncConflictEntity?

    @Query("SELECT * FROM sync_conflicts WHERE clinicId = :clinicId AND docId = :docId AND localVersion = :localVersion AND remoteVersion = :remoteVersion AND resolvedAt IS NULL LIMIT 1")
    suspend fun getUnresolvedByDocAndVersions(clinicId: String, docId: String, localVersion: Long, remoteVersion: Long): SyncConflictEntity?
}
