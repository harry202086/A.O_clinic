package com.aoclinic.data.repo

import com.aoclinic.data.db.AuditLogDao
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.data.db.PendingPushStatus
import com.aoclinic.system.AuthManager
import com.aoclinic.system.ClinicSession
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuditRepositoryImpl @Inject constructor(
    private val auditLogDao: AuditLogDao,
    private val pendingPushDao: PendingPushDao,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val syncManagerLazy: Lazy<SyncManager>
) : AuditRepository {

    private val syncManager get() = syncManagerLazy.get()

    private fun getActiveClinicId(): String {
        val session = sessionManager.session.value as? ClinicSession
        if (session == null || !session.isAuthorized || session.activeClinicId.isBlank()) {
            throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found for AuditLog. Failing closed.")
        }
        return session.activeClinicId
    }

    override fun allAuditLogsFlow(): Flow<List<AuditLogEntity>> = auditLogDao.allFlow(getActiveClinicId())

    override suspend fun logAction(
        action: String,
        entityType: String,
        entityId: String,
        patientId: String?,
        oldValue: String?,
        newValue: String?
    ) {
        require(action in AuditActions.ALL_ACTIONS) { "Unknown audit action: $action" }
        val session = sessionManager.session.value
        val user = authManager.userProfile.value
        val clinicId = getActiveClinicId()
        val log = AuditLogEntity(
            clinicId = clinicId,
            doctorId = session.uid.ifBlank { user?.uid ?: "" },
            doctorName = user?.name ?: "System",
            patientId = patientId,
            action = action,
            entityType = entityType,
            entityId = entityId,
            oldValue = oldValue,
            newValue = newValue,
            timestamp = System.currentTimeMillis()
        )
        auditLogDao.insert(log)
        pendingPushDao.insert(
            PendingPushEntity(
                id = log.id,
                collection = "audit_logs",
                documentId = log.id,
                clinicId = clinicId,
                dataJson = "",
                createdAt = System.currentTimeMillis(),
                isDelete = false
            )
        )
        try { 
            syncManager.pushAuditLog(log) 
            pendingPushDao.updateStatus(log.id, PendingPushStatus.SYNCED)
        } catch (_: Exception) {}
    }

    override suspend fun getAuditLogByIdOnce(id: String): AuditLogEntity? = auditLogDao.getByIdOnce(getActiveClinicId(), id)
}
