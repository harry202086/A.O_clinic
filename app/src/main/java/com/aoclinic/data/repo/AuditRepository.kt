package com.aoclinic.data.repo

import com.aoclinic.data.db.AuditLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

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

object NoOpAuditRepository : AuditRepository {
    override fun allAuditLogsFlow(): Flow<List<AuditLogEntity>> = flowOf(emptyList())
    override suspend fun logAction(
        action: String,
        entityType: String,
        entityId: String,
        patientId: String?,
        oldValue: String?,
        newValue: String?
    ) {}
    override suspend fun getAuditLogByIdOnce(id: String): AuditLogEntity? = null
}
