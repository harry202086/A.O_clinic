package com.aoclinic.data.repo

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.*
import dagger.Lazy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

const val LAB_ORDER_CONFIRMATION_REQUIRED = "LAB_ORDER_CONFIRMATION_REQUIRED"
private class LabOrderConfirmationRequired : IllegalStateException()

@Singleton
class LabOrderRepository @Inject constructor(
    private val db: AppDatabase,
    private val labDao: LabOrderDao,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val accessPolicy: AccessPolicy,
    private val ledgerEngine: LedgerEngine
) {
    var testFailureHook: (() -> Unit)? = null
    private val syncManager: SyncManager get() = syncManagerLazy.get()

    fun labOrdersFlow(patientId: String): Flow<List<LabOrderEntity>> = labDao.forPatient(patientId)

    fun labOrdersForPatient(clinicId: String, patientId: String): Flow<List<LabOrderEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) labDao.labOrdersForPatient(clinicId, patientId)
        else flowOf(emptyList())
    }

    fun allLabOrdersFlowForClinic(clinicId: String): Flow<List<LabOrderEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) labDao.allFlowForClinic(clinicId)
        else flowOf(emptyList())
    }

    fun allLabOrdersFlow(): Flow<List<LabOrderEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) labDao.allFlowForClinic(session.activeClinicId)
        else flowOf(emptyList())
    }

    suspend fun getAllLabOrdersOnce(): List<LabOrderEntity> = labDao.getAllOnce()
    suspend fun getLabOrderByIdOnce(id: String): LabOrderEntity? = labDao.getByIdOnce(id)
    suspend fun getLabOrdersByPatientOnce(patientId: String): List<LabOrderEntity> = labDao.forPatientOnce(patientId)
    suspend fun getLabOrdersForProcedureOnce(clinicId: String, procedureId: String): List<LabOrderEntity> =
        labDao.labOrdersForProcedureOnce(clinicId, procedureId)

    fun historyForLabOrder(labOrderId: String): Flow<List<LabOrderHistoryEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) db.labOrderHistoryDao().historyForLabOrder(session.activeClinicId, labOrderId)
        else flowOf(emptyList())
    }

    /**
     * Canonical creation for NEW Lab Order.
     * Enforces: patientId, procedureId, clinicId must all be valid and non-blank.
     */
    suspend fun createLabOrder(
        patientId: String,
        procedureId: String,
        labName: String,
        labPhone: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        expectedDate: Long,
        confirmedExistingOrderIds: Set<String>? = null
    ): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_CREATE, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User role ${session.role} cannot create Lab Orders."))
            }
            if (patientId.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Cannot create Lab Order with blank patientId."))
            }
            if (procedureId.isBlank()) {
                return AppResult.Error(AppError.ValidationError("PROCEDURE_REQUIRED: NEW Lab Order must be linked to an existing Procedure."))
            }

            val clinicId = session.activeClinicId
            val patientObj = db.patientDao().getByIdOnce(clinicId, patientId)
            val toothRecord = db.toothRecordDao().getByIdOnce(procedureId)
            val procType = toothRecord?.procedureType ?: ProcedureType.CROWN
            val details = if (toothRecord != null) ProcedureSerializer.parse(toothRecord.detailsJson, procType) else null
            val snapshot = LabPrescriptionSerializer.fromProcedureDetails(procType, details, workType, toothNumbers, units, shade)
            val snapshotJson = LabPrescriptionSerializer.encode(snapshot)

            val now = clock.now()
            val order = LabOrderEntity(
                id = IdGenerator.lab(),
                patientId = patientId,
                patientName = patientObj?.name ?: "Patient",
                clinicId = clinicId,
                procedureId = procedureId,
                labName = labName.ifBlank { "Default Lab" },
                labPhone = labPhone,
                workType = workType,
                units = units.coerceAtLeast(1),
                cost = null,
                toothNumbers = toothNumbers,
                shade = shade,
                sentDate = 0L,
                expectedDate = if (expectedDate == 0L) now + (7 * 24 * 60 * 60 * 1000L) else expectedDate,
                status = "CREATED",
                prescriptionSnapshotJson = snapshotJson,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now
            )

        var auditLogToPush: AuditLogEntity? = null
        try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val existingLinkedIds = labDao.labOrdersForProcedureOnce(clinicId, procedureId)
                        .map { it.id }
                        .toSet()
                    if (existingLinkedIds.isNotEmpty() && existingLinkedIds != confirmedExistingOrderIds) {
                        throw LabOrderConfirmationRequired()
                    }
                    labDao.upsert(order)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = order.id,
                            collection = "lab_orders",
                            documentId = order.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.LAB_ORDER_CREATED,
                        entityType = "LAB_ORDER",
                        entityId = order.id,
                        newValue = "WorkType: $workType, Procedure: $procedureId",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit

                    val visitId = db.toothRecordDao().getByIdOnce(procedureId)?.visitId
                    if (!visitId.isNullOrBlank()) {
                        val link = LabOrderVisitEntity(labOrderId = order.id, visitId = visitId)
                        db.labOrderVisitDao().linkVisit(link)
                    }

                    val initHistory = LabOrderHistoryEntity(
                        id = "LOH_CRT_${order.id}_v${order.version}",
                        labOrderId = order.id,
                        clinicId = clinicId,
                        eventType = "CREATED",
                        cycleNumber = 0,
                        actorId = session.uid,
                        actorName = session.actorName,
                        timestamp = now,
                        notes = "Lab order created"
                    )
                    insertLabHistoryAndOutbox(initHistory)
                }
            }
        } catch (_: LabOrderConfirmationRequired) {
            return AppResult.Error(AppError.ValidationError(LAB_ORDER_CONFIRMATION_REQUIRED))
        } catch (e: Exception) {
            return AppResult.Error(AppError.DatabaseError("Create Lab Order failed", e))
        }

        try {
            syncManager.pushLabOrder(order)
            val visitIdToPush = db.toothRecordDao().getByIdOnce(procedureId)?.visitId
            if (!visitIdToPush.isNullOrBlank()) {
                syncManager.pushLabOrderVisit(LabOrderVisitEntity(labOrderId = order.id, visitId = visitIdToPush))
            }
        } catch (_: Exception) {}

        AppResult.Success(order)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Create Lab Order failed", e))
    }
}

    /**
     * Updates Doctor-owned fields for a Lab Order.
     * Tooth numbers update is documentation only and does NOT alter procedures or dental chart.
     */
    suspend fun updateLabOrderFields(
        labOrderId: String,
        labName: String,
        labPhone: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        expectedDate: Long
    ): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: Only doctors can edit Lab Order details."))
            }

            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            if (existing.status != "CREATED") {
                if (existing.workType != workType || existing.units != units || existing.toothNumbers != toothNumbers || existing.shade != shade) {
                    return AppResult.Error(AppError.ValidationError("PRESCRIPTION_LOCKED: Sent lab orders cannot be edited"))
                }
            } else if (!existing.procedureId.isNullOrBlank()) {
                return updateLabOrderOperationalFields(labOrderId, labName, labPhone, expectedDate)
            }

            val snapshotJson = if (existing.status == "CREATED" && existing.prescriptionSnapshotJson != null) {
                val parsed = LabPrescriptionSerializer.parse(existing.prescriptionSnapshotJson)
                if (parsed != null) {
                    val updatedSnap = when (parsed) {
                        is LabPrescriptionSnapshot.Crown -> parsed.copy(workType = workType, unitsCount = 1.coerceAtLeast(units), toothNumbers = toothNumbers, shade = shade)
                        is LabPrescriptionSnapshot.Bridge -> parsed.copy(workType = workType, unitsCount = units.coerceAtLeast(1), toothNumbers = toothNumbers, shade = shade)
                        is LabPrescriptionSnapshot.Veneer -> parsed.copy(workType = workType, unitsCount = units.coerceAtLeast(1), toothNumbers = toothNumbers, shade = shade)
                        is LabPrescriptionSnapshot.CompleteDenture -> parsed.copy(workType = workType, unitsCount = 1, toothNumbers = toothNumbers, shade = shade)
                        is LabPrescriptionSnapshot.Rpd -> parsed.copy(workType = workType, unitsCount = units.coerceAtLeast(1), toothNumbers = toothNumbers, shade = shade)
                    }
                    LabPrescriptionSerializer.encode(updatedSnap)
                } else {
                    null
                }
            } else {
                existing.prescriptionSnapshotJson
            }

            val now = clock.now()
            val updated = existing.copy(
                labName = labName,
                labPhone = labPhone,
                workType = workType,
                units = units,
                toothNumbers = toothNumbers,
                shade = shade,
                expectedDate = expectedDate,
                prescriptionSnapshotJson = snapshotJson,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = updated.clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = updated.patientId,
                        action = AuditActions.LAB_ORDER_EDITED,
                        entityType = "LAB_ORDER",
                        entityId = updated.id,
                        oldValue = "WorkType: ${existing.workType}, Teeth: ${existing.toothNumbers}",
                        newValue = "WorkType: $workType, Teeth: $toothNumbers",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit

                    if (existing.labName != labName || existing.labPhone != labPhone) {
                        val changedFields = buildList {
                            if (existing.labName != labName) add("labName")
                            if (existing.labPhone != labPhone) add("labPhone")
                        }
                        val oldValues = buildList {
                            if (existing.labName != labName) add("labName=${existing.labName}")
                            if (existing.labPhone != labPhone) add("labPhone=${existing.labPhone}")
                        }.joinToString("; ")
                        val newValues = buildList {
                            if (existing.labName != labName) add("labName=$labName")
                            if (existing.labPhone != labPhone) add("labPhone=$labPhone")
                        }.joinToString("; ")
                        val labChangeHistory = LabOrderHistoryEntity(
                            id = "LOH_CHG_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "LAB_CHANGED",
                            fieldChanged = changedFields.joinToString(","),
                            oldValue = oldValues,
                            newValue = newValues,
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Laboratory identity changed: $oldValues -> $newValues"
                        )
                        insertLabHistoryAndOutbox(labChangeHistory)
                    } else if (existing.status != "CREATED") {
                        val rev = LabOrderHistoryEntity(
                            id = "LOH_REV_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "FIELD_REVISION",
                            fieldChanged = "Order Details",
                            oldValue = "WorkType: ${existing.workType}, Shade: ${existing.shade}",
                            newValue = "WorkType: $workType, Shade: $shade",
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Post-send revision"
                        )
                        insertLabHistoryAndOutbox(rev)
                    }
                }
            }

            syncManager.pushLabOrder(updated)

            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update Lab Order fields failed", e))
        }
    }

    suspend fun markReceivedAtClinic(labOrderId: String): AppResult<LabOrderEntity> {
        return updateOrderStatus(labOrderId, "RECEIVED", null)
    }

    suspend fun doctorReviewAccept(labOrderId: String): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: Only Doctors can perform Doctor Review."))
            }
            val existing = labDao.getByIdOnce(labOrderId) ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))
            val now = clock.now()
            val updated = existing.copy(
                status = "ACCEPTED",
                doctorReviewStatus = "ACCEPTED",
                deliveredDate = now,
                updatedAt = now,
                version = existing.version + 1
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    insertLabHistoryAndOutbox(
                        LabOrderHistoryEntity(
                            id = "LOH_ACC_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "DOCTOR_ACCEPTED",
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Accepted by Doctor"
                        )
                    )
                }
            }
            syncManager.pushLabOrder(updated)
            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Accept lab order failed", e))
        }
    }

    suspend fun doctorReviewReject(labOrderId: String, rejectionReason: String): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: Only Doctors can perform Doctor Review."))
            }
            if (rejectionReason.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Rejection reason is required."))
            }
            val existing = labDao.getByIdOnce(labOrderId) ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))
            val now = clock.now()
            val updated = existing.copy(
                status = "REMAKE_REQUIRED",
                doctorReviewStatus = "REJECTED",
                rejectionReason = rejectionReason,
                updatedAt = now,
                version = existing.version + 1
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    insertLabHistoryAndOutbox(
                        LabOrderHistoryEntity(
                            id = "LOH_REJ_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "DOCTOR_REJECTED",
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Rejection Reason: $rejectionReason"
                        )
                    )
                }
            }
            syncManager.pushLabOrder(updated)
            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Reject lab order failed", e))
        }
    }

    suspend fun createRemakeLabOrder(labOrderId: String, newExpectedDate: Long = 0L, expectedVersion: Long): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_CREATE, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User lacks capability to create remake Lab Orders."))
            }

            val requestHistoryId = "LOH_REM_${labOrderId}_v$expectedVersion"
            var remakeOrder: LabOrderEntity? = null
            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    val existingRequest = db.labOrderHistoryDao().getByIdOnce(requestHistoryId)
                    if (existingRequest != null) {
                        remakeOrder = labDao.getByIdOnce(labOrderId)
                            ?: throw IllegalStateException("Lab order $labOrderId missing for committed Remake request")
                    } else {
                        val original = labDao.getByIdOnce(labOrderId)
                            ?: throw IllegalStateException("Lab order $labOrderId not found.")
                        if (original.version != expectedVersion) {
                            throw IllegalStateException("Stale Remake request for Lab order $labOrderId (expected version $expectedVersion, current ${original.version}).")
                        }
                        val now = clock.now()
                        val newRemakeCount = original.remakeCount + 1
                        val updatedOrder = original.copy(
                            status = "CREATED",
                            cost = null,
                            sentDate = 0L,
                            receivedDate = null,
                            deliveredDate = null,
                            remakeCount = newRemakeCount,
                            doctorReviewStatus = "PENDING",
                            rejectionReason = null,
                            expectedDate = if (newExpectedDate == 0L) now + (7 * 24 * 60 * 60 * 1000L) else newExpectedDate,
                            lastModifiedBy = syncManager.deviceId,
                            updatedAt = now,
                            version = original.version + 1
                        )
                        val history = LabOrderHistoryEntity(
                            id = requestHistoryId,
                            labOrderId = updatedOrder.id,
                            clinicId = updatedOrder.clinicId,
                            eventType = "REMAKE_REQUESTED",
                            cycleNumber = updatedOrder.remakeCount,
                            fieldChanged = "remakeCount",
                            oldValue = "Cycle ${original.remakeCount} (${original.status})",
                            newValue = "Cycle ${updatedOrder.remakeCount} (CREATED)",
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Remake requested for cycle #${updatedOrder.remakeCount} for LabOrder #${original.id}"
                        )
                        insertLabHistoryAndOutbox(history)
                        labDao.upsert(updatedOrder)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = updatedOrder.id,
                                collection = "lab_orders",
                                documentId = updatedOrder.id,
                                clinicId = updatedOrder.clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        val audit = AuditLogEntity(
                            id = IdGenerator.audit(),
                            clinicId = updatedOrder.clinicId,
                            doctorId = session.uid,
                            doctorName = session.actorName,
                            patientId = updatedOrder.patientId,
                            action = AuditActions.LAB_REMAKE_CREATED,
                            entityType = "LAB_ORDER",
                            entityId = updatedOrder.id,
                            timestamp = now
                        )
                        db.auditLogDao().insert(audit)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = audit.id,
                                collection = "audit_logs",
                                documentId = audit.id,
                                clinicId = updatedOrder.clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        auditLogToPush = audit
                        remakeOrder = updatedOrder
                    }
                }
            }

            val resultOrder = remakeOrder ?: return AppResult.Error(AppError.DatabaseError("Remake request failed."))

            syncManager.pushLabOrder(resultOrder)

            AppResult.Success(resultOrder)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Create Remake Lab Order failed", e))
        }
    }

    suspend fun resendRemake(labOrderId: String, newExpectedDate: Long, expectedVersion: Long): AppResult<LabOrderEntity> {
        return createRemakeLabOrder(labOrderId, newExpectedDate, expectedVersion)
    }

    /**
     * Updates status of Lab Order.
     */
    suspend fun updateOrderStatus(
        labOrderId: String,
        newStatus: String,
        returnReason: String? = null
    ): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }

            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            val now = clock.now()
            val mappedStatus = when (newStatus) {
                "DELIVERED" -> "RECEIVED"
                "RETURNED" -> "RETURNED_TO_LAB"
                else -> newStatus
            }

            val updated = existing.copy(
                status = mappedStatus,
                returnReason = returnReason ?: existing.returnReason,
                receivedDate = if (mappedStatus == "RECEIVED") now else existing.receivedDate,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    insertLabHistoryAndOutbox(
                        LabOrderHistoryEntity(
                            id = "LOH_ST_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = mappedStatus,
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Status set to $mappedStatus"
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = updated.clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = updated.patientId,
                        action = AuditActions.labOrderStatus(mappedStatus),
                        entityType = "LAB_ORDER",
                        entityId = updated.id,
                        oldValue = existing.status,
                        newValue = mappedStatus,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit
                }
            }

            syncManager.pushLabOrder(updated)

            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update Lab Order status failed", e))
        }
    }

    suspend fun sendLabOrder(labOrderId: String): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User lacks Capability.LAB_ORDER_EDIT."))
            }

            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            val now = clock.now()
            val updated = existing.copy(
                status = "SENT",
                sentDate = if (existing.sentDate <= 0L) now else existing.sentDate,
                prescriptionSnapshotJson = existing.prescriptionSnapshotJson,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    insertLabHistoryAndOutbox(
                        LabOrderHistoryEntity(
                            id = "LOH_SENT_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "SENT",
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Lab order sent to laboratory"
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = updated.clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = updated.patientId,
                        action = AuditActions.LAB_ORDER_SENT,
                        entityType = "LAB_ORDER",
                        entityId = updated.id,
                        oldValue = existing.status,
                        newValue = "SENT",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit
                }
            }

            syncManager.pushLabOrder(updated)

            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Send Lab Order failed", e))
        }
    }

    suspend fun returnToLab(labOrderId: String, returnReason: String): AppResult<LabOrderEntity> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User lacks Capability.LAB_ORDER_EDIT."))
            }
            if (returnReason.isBlank()) {
                return AppResult.Error(AppError.ValidationError("Return reason is required."))
            }

            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            val now = clock.now()
            val updated = existing.copy(
                status = "RETURNED_TO_LAB",
                returnReason = returnReason,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    insertLabHistoryAndOutbox(
                        LabOrderHistoryEntity(
                            id = "LOH_RET_${updated.id}_v${updated.version}",
                            labOrderId = updated.id,
                            clinicId = updated.clinicId,
                            eventType = "RETURNED",
                            cycleNumber = updated.remakeCount,
                            actorId = session.uid,
                            actorName = session.actorName,
                            timestamp = now,
                            notes = "Returned to lab. Reason: $returnReason"
                        )
                    )
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = updated.clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = updated.patientId,
                        action = AuditActions.LAB_ORDER_RETURNED,
                        entityType = "LAB_ORDER",
                        entityId = updated.id,
                        oldValue = existing.status,
                        newValue = "RETURNED_TO_LAB",
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit
                    testFailureHook?.invoke()
                }
            }

            syncManager.pushLabOrder(updated)

            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Return to Lab failed", e))
        }
    }

    /**
     * Returns cumulative actual clinic expense for a LabOrder across all manufacturing cycles.
     */
    suspend fun getCumulativeLabExpense(labOrderId: String): Double {
        val session = sessionManager.session.value
        val cid = if (session.isAuthorized) session.activeClinicId else ""
        val expenses = if (cid.isNotBlank()) db.expenseDao().getExpensesForLabOrderOnce(cid, labOrderId)
                       else db.expenseDao().getExpensesForLabOrderOnce(labOrderId)
        return expenses.sumOf { it.amount }
    }

    /**
     * Canonical Lab Fee mutation path for a Lab Order.
     * Replaces previous active Expense with a new ExpenseEntity revision (historical safe, idempotent).
     */
    suspend fun updateLabFee(
        labOrderId: String,
        newFee: Double?,
        doctorId: String
    ): AppResult<Unit> {
        return try {
            if (newFee != null && newFee < 0.0) {
                return AppResult.Error(AppError.ValidationError("Actual lab cost cannot be negative."))
            }
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User lacks Capability.LAB_ORDER_EDIT."))
            }

            val labOrder = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab Order $labOrderId not found."))

            val targetClinicId = session.activeClinicId
            val patientId = labOrder.patientId
            val now = clock.now()

            val updatedLabOrder = labOrder.copy(
                cost = newFee,
                costPiastres = newFee?.let { Piastres.fromPounds(it) },
                updatedAt = now,
                version = labOrder.version + 1
            )

            var auditLogToPush: AuditLogEntity? = null
            withContext(NonCancellable) {
                db.withTransaction {
                    // LedgerEngine performs the existing expense/ledger mutation; defer all cloud work
                    // until this outer transaction commits so both local projections are atomic.
                    ledgerEngine.updateProcedureLabFee(
                        labOrderId,
                        newFee,
                        doctorId.ifBlank { session.uid },
                        deferCloudSync = true
                    )
                    labDao.upsert(updatedLabOrder)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updatedLabOrder.id,
                            collection = "lab_orders",
                            documentId = updatedLabOrder.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val audit = AuditLogEntity(
                        id = IdGenerator.audit(),
                        clinicId = targetClinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.LAB_FEE_UPDATED,
                        entityType = "LAB_ORDER",
                        entityId = labOrderId,
                        timestamp = now
                    )
                    db.auditLogDao().insert(audit)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = audit.id,
                            collection = "audit_logs",
                            documentId = audit.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    auditLogToPush = audit
                }
            }

            syncManager.pushLabOrder(updatedLabOrder)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update Lab Fee failed", e))
        }
    }

    suspend fun upsertLabOrder(order: LabOrderEntity): AppResult<Unit> {
        return try {
            val session = sessionManager.session.value
            val existing = labDao.getByIdOnce(order.id)
            val capability = if (existing == null) Capability.LAB_ORDER_CREATE else Capability.LAB_ORDER_EDIT
            if (!accessPolicy.can(capability, session)) {
                return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: $capability"))
            }

            val now = clock.now()
            val newVersion = maxOf(existing?.version ?: order.version, order.version) + 1L
            val updated = order.copy(
                clinicId = order.clinicId.ifBlank { session.activeClinicId },
                sentDate = if (order.sentDate == 0L) now else order.sentDate,
                expectedDate = if (order.expectedDate == 0L) now + (7 * 24 * 60 * 60 * 1000L) else order.expectedDate,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = newVersion
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    val rowId = labDao.upsert(updated)
                    if (rowId != -1L) {
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = updated.id,
                                collection = "lab_orders",
                                documentId = updated.id,
                                clinicId = updated.clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }
                }
            }
            syncManager.pushLabOrder(updated)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert lab order failed", e))
        }
    }

    suspend fun upsertLabOrderLocallyOnly(order: LabOrderEntity): AppResult<Unit> = try {
        labDao.upsert(order)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert lab order failed", e))
    }

    suspend fun deleteLabOrder(id: String): AppResult<Unit> {
        return try {
            val session = sessionManager.session.value
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: LAB_ORDER_EDIT"))
            }

            val order = labDao.getByIdOnce(id) ?: return AppResult.Success(Unit)
            val now = clock.now()
            val updated = order.copy(
                isDeleted = true,
                deletedAt = now,
                deletedBy = syncManager.getCurrentUserUid(),
                updatedAt = now,
                version = order.version + 1
            )
            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = order.id,
                            collection = "lab_orders",
                            documentId = order.id,
                            clinicId = order.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            syncManager.pushLabOrder(updated, null)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Soft delete lab order failed", e))
        }
    }

    suspend fun deleteLabOrderLocallyOnly(id: String): AppResult<Unit> = try {
        labDao.delete(id)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete lab order failed", e))
    }

    private suspend fun insertLabHistoryAndOutbox(history: LabOrderHistoryEntity) {
        db.labOrderHistoryDao().insert(history)
        db.pendingPushDao().insert(
            PendingPushEntity(
                id = "PUSH_LAB_HISTORY_${history.id}",
                collection = "lab_order_history",
                documentId = history.id,
                clinicId = history.clinicId,
                dataJson = "",
                createdAt = history.timestamp,
                isDelete = false
            )
        )
    }

    suspend fun unlinkLabOrder(labOrderId: String): AppResult<Unit> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized session."))
            }
            if (!accessPolicy.can(Capability.LAB_ORDER_EDIT, session)) {
                return AppResult.Error(AppError.DatabaseError("RBAC_VIOLATION: User lacks Capability.LAB_ORDER_EDIT."))
            }
            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            if (existing.status != "CREATED") {
                return AppResult.Error(AppError.ValidationError("UNLINK_REJECTED: Only CREATED lab orders can be unlinked."))
            }

            val procedureId = existing.procedureId
            val toothRecord = if (!procedureId.isNullOrBlank()) {
                db.toothRecordDao().getByIdOnce(procedureId)
            } else null

            val now = clock.now()
            val updatedLabOrder = existing.copy(
                procedureId = null,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            var updatedToothRecord: ToothRecordEntity? = null
            if (toothRecord != null) {
                val details = ProcedureDetails.parse(toothRecord.detailsJson, toothRecord.procedureType)
                val updatedDetails = when (details) {
                    is ProcedureDetails.ProsthodonticDetails -> details.copy(labOrderId = "")
                    is ProcedureDetails.RestorativeIndirectDetails -> details.copy(labOrderId = "")
                    else -> details
                }
                val updatedDetailsJson = ProcedureDetails.encode(updatedDetails)
                updatedToothRecord = toothRecord.copy(
                    detailsJson = updatedDetailsJson,
                    updatedAt = now,
                    version = toothRecord.version + 1,
                    lastModifiedBy = syncManager.deviceId
                )
            }

            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updatedLabOrder)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updatedLabOrder.id,
                            collection = "lab_orders",
                            documentId = updatedLabOrder.id,
                            clinicId = updatedLabOrder.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    if (updatedToothRecord != null) {
                        db.toothRecordDao().upsert(updatedToothRecord)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = updatedToothRecord.id,
                                collection = "tooth_records",
                                documentId = updatedToothRecord.id,
                                clinicId = updatedToothRecord.clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }
                }
            }

            syncManager.pushLabOrder(updatedLabOrder)
            if (updatedToothRecord != null) {
                try {
                    syncManager.pushToothRecord(updatedToothRecord)
                } catch (_: Exception) {}
            }

            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Unlink lab order failed", e))
        }
    }

    suspend fun updateLabOrderPrescriptionFromWorkspace(
        labOrderId: String,
        workType: String,
        units: Int,
        toothNumbers: String,
        shade: String,
        prescriptionSnapshotJson: String?
    ): AppResult<LabOrderEntity> {
        return try {
            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))
            if (existing.status != "CREATED") {
                return AppResult.Error(AppError.ValidationError("PRESCRIPTION_LOCKED: Sent lab orders cannot be edited"))
            }

            val now = clock.now()
            val updated = existing.copy(
                workType = workType,
                units = units,
                toothNumbers = toothNumbers,
                shade = shade,
                prescriptionSnapshotJson = prescriptionSnapshotJson,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            syncManager.pushLabOrder(updated)
            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update lab order prescription from workspace failed", e))
        }
    }

    suspend fun updateLabOrderOperationalFields(
        labOrderId: String,
        labName: String,
        labPhone: String,
        expectedDate: Long
    ): AppResult<LabOrderEntity> {
        return try {
            val existing = labDao.getByIdOnce(labOrderId)
                ?: return AppResult.Error(AppError.DatabaseError("Lab order $labOrderId not found."))

            val now = clock.now()
            val updated = existing.copy(
                labName = labName,
                labPhone = labPhone,
                expectedDate = expectedDate,
                lastModifiedBy = syncManager.deviceId,
                updatedAt = now,
                version = existing.version + 1
            )

            withContext(NonCancellable) {
                db.withTransaction {
                    labDao.upsert(updated)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "lab_orders",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            syncManager.pushLabOrder(updated)
            AppResult.Success(updated)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Update lab order operational fields failed", e))
        }
    }
}
