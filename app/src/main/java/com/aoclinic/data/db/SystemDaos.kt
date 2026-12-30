package com.aoclinic.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId ORDER BY timestamp DESC")
    fun allFlow(clinicId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId AND patientId = :patientId ORDER BY timestamp DESC")
    fun forPatient(clinicId: String, patientId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId AND entityType = 'LAB_ORDER' AND entityId = :entityId ORDER BY timestamp DESC")
    fun historyForLabOrder(clinicId: String, entityId: String): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId")
    suspend fun getAllOnce(clinicId: String): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId AND timestamp > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: String): AuditLogEntity?

    @Query("SELECT * FROM audit_logs WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): AuditLogEntity?

    @Query("DELETE FROM audit_logs WHERE clinicId = :clinicId AND timestamp < :expiry")
    suspend fun deleteOldLogs(clinicId: String, expiry: Long)

    @Query("DELETE FROM audit_logs WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)
}

@Dao
interface PendingPushDao {
    @Query("SELECT * FROM pending_pushes ORDER BY createdAt ASC LIMIT 50")
    suspend fun getAll(): List<PendingPushEntity>

    @Query("SELECT * FROM pending_pushes WHERE collection = :collection AND documentId = :documentId LIMIT 1")
    suspend fun getPendingPush(collection: String, documentId: String): PendingPushEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PendingPushEntity)

    @Query("DELETE FROM pending_pushes WHERE id = :id")
    suspend fun delete(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun update(entity: PendingPushEntity)

    @Query("UPDATE pending_pushes SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: PendingPushStatus)

    @Query("UPDATE pending_pushes SET status = :status, attempts = 0 WHERE id = :id")
    suspend fun resetAttemptsAndStatus(id: String, status: PendingPushStatus)

    @Query("""
        UPDATE pending_pushes SET status = 'PENDING'
        WHERE collection = 'expenses' AND status = 'PERMANENT_FAILURE'
          AND EXISTS (SELECT 1 FROM expenses e WHERE e.id = pending_pushes.documentId AND e.clinicId = pending_pushes.clinicId)
    """)
    suspend fun requeueParkedExpensePushes(): Int

    @Query("UPDATE pending_pushes SET attempts = :attempts, status = :status WHERE id = :id")
    suspend fun updateAttemptsAndStatus(id: String, attempts: Int, status: PendingPushStatus)

    @Query("SELECT * FROM pending_pushes WHERE status IN ('PENDING', 'RETRYABLE') ORDER BY createdAt ASC LIMIT 50")
    suspend fun getProcessablePushes(): List<PendingPushEntity>

    @Query("SELECT COUNT(*) FROM pending_pushes WHERE status IN ('PENDING', 'RETRYABLE')")
    fun countPendingFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_pushes WHERE status IN ('PERMANENT_FAILURE','AUTHORIZATION_BLOCKED')")
    fun countReviewableFlow(): Flow<Int>

    @Query("SELECT * FROM pending_pushes WHERE status IN ('PERMANENT_FAILURE','AUTHORIZATION_BLOCKED') ORDER BY createdAt DESC")
    fun getReviewableFlow(): Flow<List<PendingPushEntity>>

    @Query("SELECT * FROM pending_pushes WHERE status = 'AUTHORIZATION_BLOCKED' ORDER BY createdAt ASC")
    suspend fun getAuthorizationBlocked(): List<PendingPushEntity>

    @Query("UPDATE pending_pushes SET status = 'PENDING', retryCount = 0, attempts = 0 WHERE id = :id")
    suspend fun requeue(id: String)

    @Query("UPDATE pending_pushes SET status = 'PENDING', retryCount = 0, attempts = 0 WHERE status = 'AUTHORIZATION_BLOCKED' AND uid = :uid AND clinicId = :clinicId")
    suspend fun requeueBlockedForSession(uid: String, clinicId: String): Int

    @Query("SELECT COUNT(*) FROM pending_pushes WHERE status IN ('PENDING', 'RETRYABLE')")
    fun countFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_pushes WHERE clinicId = :clinicId AND isDelete = 0 AND status IN ('PENDING', 'RETRYABLE')")
    suspend fun countNonDeleteForClinic(clinicId: String): Int

    @Query("DELETE FROM pending_pushes WHERE retryCount >= :maxRetries")
    suspend fun deleteStale(maxRetries: Int)

    @Query("DELETE FROM pending_pushes")
    suspend fun deleteAll()

    @Query("DELETE FROM pending_pushes WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("SELECT * FROM pending_pushes WHERE clinicId = :clinicId")
    suspend fun getForClinic(clinicId: String): List<PendingPushEntity>
}

@Dao
interface PolicyDao {
    @Query("SELECT * FROM clinic_policies WHERE clinicId = :clinicId LIMIT 1")
    suspend fun getPolicy(clinicId: String): ClinicPolicyEntity?

    @Query("SELECT * FROM clinic_policies WHERE clinicId = :clinicId LIMIT 1")
    fun observePolicy(clinicId: String): Flow<ClinicPolicyEntity?>

    @Upsert
    suspend fun upsert(policy: ClinicPolicyEntity)
}

@Dao
interface ClinicSettingsDao {
    @Query("SELECT * FROM clinic_settings WHERE clinicId = :clinicId LIMIT 1")
    suspend fun getSettingsOnce(clinicId: String): ClinicSettingsEntity?

    @Query("SELECT * FROM clinic_settings WHERE clinicId = :clinicId LIMIT 1")
    fun observeSettings(clinicId: String): Flow<ClinicSettingsEntity?>

    @Upsert
    suspend fun upsert(settings: ClinicSettingsEntity)
}
