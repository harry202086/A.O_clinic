package com.aoclinic.data.repo

import com.aoclinic.data.db.AuditLogEntity
import kotlinx.coroutines.flow.Flow

interface AuditRepository {
    fun allAuditLogsFlow(): Flow<List<AuditLogEntity>>
    suspend fun logAction(
        action: String,
        entityType: String,
        entityId: String,
        patientId: String? = null,
        oldValue: String? = null,
        newValue: String? = null
    )
    suspend fun getAuditLogByIdOnce(id: String): AuditLogEntity?
}
