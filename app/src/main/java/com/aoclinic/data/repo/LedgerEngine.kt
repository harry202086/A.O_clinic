package com.aoclinic.data.repo

import android.util.Log
import androidx.room.withTransaction
import com.aoclinic.ui.nav.Routes
import com.aoclinic.data.coordination.AuditActor
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.SettlementMath
import com.aoclinic.system.*
import com.aoclinic.data.repo.AuditActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton
import dagger.Lazy
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LedgerEngine @Inject constructor(
    private val db: AppDatabase,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager
) {
    private val syncManager get() = syncManagerLazy.get()
    private val deviceId get() = syncManager.deviceId

    private fun p(v: Double): Long = Math.round(v * 100)
    private fun entryAmountP(e: LedgerEntry): Long = if (e.amountPiastres != 0L || e.amount == 0.0) e.amountPiastres else Math.round(e.amount * 100)
    private fun entryLabFeeP(e: LedgerEntry): Long = if (e.labFeePiastres != 0L || e.labFee == 0.0) e.labFeePiastres else Math.round(e.labFee * 100)

    private fun getAuthenticatedClinicId(): String {
        val session = try { sessionManager.session.value } catch (_: Exception) { null }
        if (session != null && session.isAuthorized && session.activeClinicId.isNotBlank()) {
            return session.activeClinicId
        }
        val fallback = authManager.userProfile.value?.clinicId
        if (!fallback.isNullOrBlank() && fallback != "DEFAULT_CLINIC") {
            return fallback
        }
        throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found in LedgerEngine. Failing closed.")
    }

    private suspend fun push(entry: LedgerEntry) {
        try {
            syncManager.pushLedgerEntry(entry, entry.clinicId)
            db.pendingPushDao().updateStatus(entry.id, PendingPushStatus.SYNCED)
        } catch (_: Exception) {
        }
    }

    fun calculate(patientId: String, entries: List<LedgerEntry>): PatientFinance {
        val active = entries.filter { !it.isDeleted }

        val grossChargedP   = active.filter { it.type == LedgerEntryType.CHARGE }.sumOf { entryAmountP(it) }
        val discountP       = active.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { entryAmountP(it) }
        val netChargedP     = grossChargedP - discountP

        val normalPaidP     = active.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { entryAmountP(it) }
        val walletConsumedP = active.filter { it.type == LedgerEntryType.PAYMENT && it.source == TransactionSource.WALLET }.sumOf { entryAmountP(it) }
        val debtRefundP     = active.filter { it.type == LedgerEntryType.REFUND && it.source != TransactionSource.WALLET }.sumOf { entryAmountP(it) }

        val walletInP       = active.filter { it.type == LedgerEntryType.WALLET_IN }.sumOf { entryAmountP(it) }
        val walletOutP      = active.filter { it.type == LedgerEntryType.WALLET_OUT }.sumOf { entryAmountP(it) }
        val walletRefundP   = active.filter { it.type == LedgerEntryType.REFUND && it.source == TransactionSource.WALLET }.sumOf { entryAmountP(it) }

        var walletBalanceP  = (walletInP - walletConsumedP - walletOutP - walletRefundP).coerceAtLeast(0L)
        val totalPaymentsP  = normalPaidP + walletConsumedP
        val retainedPaidP   = (totalPaymentsP - debtRefundP).coerceAtLeast(0L)
        var debtP           = (netChargedP - retainedPaidP).coerceAtLeast(0L)

        if (walletBalanceP > 1L && debtP > 1L) {
            if (walletBalanceP >= debtP) {
                walletBalanceP -= debtP
                debtP = 0L
            } else {
                debtP -= walletBalanceP
                walletBalanceP = 0L
            }
        }

        val chargedFloorP = netChargedP.coerceAtLeast(0L)
        val cashRetainedP = (normalPaidP - debtRefundP).coerceAtLeast(0L)
        val paidCreditP = (cashRetainedP - (chargedFloorP - walletConsumedP).coerceAtLeast(0L)).coerceAtLeast(0L)
        walletBalanceP += paidCreditP

        return PatientFinance(
            patientId = patientId,
            totalCharged = grossChargedP / 100.0,
            totalPaid = retainedPaidP / 100.0,
            totalDiscount = discountP / 100.0,
            totalRefund = debtRefundP / 100.0,
            walletBalance = walletBalanceP / 100.0,
            debt = debtP / 100.0,
            paidCredit = paidCreditP / 100.0
        )
    }

    // ══════════════════════════════
    // WRITE operations (Atomic Outbox)
    // ══════════════════════════════

    private fun requireDiscountAllowed(discount: Double) {
        if (p(discount) <= 0L) return
        val role = try { sessionManager.session.value.role } catch (_: Exception) { UserRole.NONE }
        if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) throw IllegalStateException("DISCOUNT_NOT_ALLOWED: reception cannot give discounts.")
    }

    private fun validateIdentity(patientId: String, visitId: String?) {
        if (patientId.isBlank()) {
            throw IllegalStateException("SECURITY_VIOLATION: Cannot create Ledger entry with blank patientId.")
        }
        if (visitId == "current" || (visitId != null && visitId.isBlank())) {
            throw IllegalStateException("SECURITY_VIOLATION: Cannot create Ledger entry with synthetic or blank visitId.")
        }
    }

    suspend fun chargeForProcedure(
        recordId: String,
        patientId: String,
        visitId: String?,
        cost: Double,
        discount: Double,
        doctorId: String,
        labFee: Double,
        labOrderId: String? = null,
        date: Long
    ) {
        requireDiscountAllowed(discount)
        validateIdentity(patientId, visitId)
        val targetClinicId = getAuthenticatedClinicId()
        if (p(labFee) > 0L && labOrderId.isNullOrBlank()) {
            throw IllegalStateException("LAB_ORDER_REQUIRED: يجب تحديد طلب معمل (Lab Order) لتسجيل رسوم المعمل.")
        }
        var pushedLabExpId: String? = null
        var finalExpId = ""

        db.withTransaction {
            if (p(cost) > 0L) {
                val existingRev = db.ledgerDao().getById("REV_$recordId")
                if (existingRev != null && !existingRev.isDeleted) {
                    val now = System.currentTimeMillis()
                    val softDeletedRev = existingRev.copy(
                        isDeleted = true,
                        deletedAt = now,
                        updatedAt = now,
                        version = existingRev.version + 1
                    )
                    db.ledgerDao().upsert(softDeletedRev)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = softDeletedRev.id,
                            collection = "ledger_entries",
                            documentId = softDeletedRev.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    val auditLog = AuditLogEntity(
                        id = "AUD_${now}_REV_$recordId",
                        clinicId = targetClinicId,
                        doctorId = doctorId,
                        doctorName = "System Doctor",
                        patientId = patientId,
                        action = AuditActions.SOFT_DELETE_REVERSAL,
                        entityType = "LedgerEntry",
                        entityId = "REV_$recordId",
                        newValue = "DELETED",
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }

                val existingChg = db.ledgerDao().getById("CHG_$recordId")
                val entryDate = existingChg?.date?.takeIf { it > 0 } ?: date
                val entry = LedgerEntry(
                    id = "CHG_$recordId",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId, recordId = recordId,
                    type = LedgerEntryType.CHARGE, amount = cost,
                    amountPiastres = p(cost),
                    note = "Procedure charge", date = entryDate,
                    doctorId = doctorId, doctorShare = 0.0,
                    labFee = labFee, labFeePiastres = p(labFee),
                    updatedAt = System.currentTimeMillis(),
                    version = (existingChg?.version ?: 0) + 1,
                    deviceId = deviceId
                )
                db.ledgerDao().upsert(entry)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = entry.id,
                        collection = "ledger_entries",
                        documentId = entry.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = entryDate,
                        isDelete = false
                    )
                )
            } else {
                val existingChg = db.ledgerDao().getById("CHG_$recordId")
                val existingRev = db.ledgerDao().getById("REV_$recordId")
                val reversalDate = existingChg?.date?.takeIf { it > 0 } ?: date
                if (existingChg != null && !existingChg.isDeleted && (existingRev == null || existingRev.isDeleted)) {
                    reverseProcedureCharge(recordId, patientId, visitId, existingChg.amount, doctorId, LedgerEntryType.CHARGE, date = reversalDate)
                }
                db.expenseDao().getAllOnce(targetClinicId)
                    .filter { it.procedureId == recordId && it.id.startsWith("EXP_LAB_") && !it.isDeleted }
                    .forEach { exp ->
                        val retired = exp.copy(isDeleted = true, updatedAt = reversalDate, version = exp.version + 1)
                        db.expenseDao().upsert(retired)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = retired.id,
                                collection = "expenses",
                                documentId = retired.id,
                                clinicId = targetClinicId,
                                dataJson = "",
                                createdAt = reversalDate,
                                isDelete = false
                            )
                        )
                    }
            }
            if (p(discount) > 0L) {
                val existingRevDsc = db.ledgerDao().getById("REV_DSC_$recordId")
                if (existingRevDsc != null && !existingRevDsc.isDeleted) {
                    val now = System.currentTimeMillis()
                    val softDeletedRev = existingRevDsc.copy(
                        isDeleted = true,
                        deletedAt = now,
                        updatedAt = now,
                        version = existingRevDsc.version + 1
                    )
                    db.ledgerDao().upsert(softDeletedRev)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = softDeletedRev.id,
                            collection = "ledger_entries",
                            documentId = softDeletedRev.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }

                val existingDsc = db.ledgerDao().getById("DSC_$recordId")
                val disc = LedgerEntry(
                    id = "DSC_$recordId",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId, recordId = recordId,
                    type = LedgerEntryType.DISCOUNT, amount = discount,
                    amountPiastres = p(discount),
                    note = "Procedure discount", date = date,
                    doctorId = doctorId, updatedAt = System.currentTimeMillis(),
                    version = (existingDsc?.version ?: 0) + 1,
                    deviceId = deviceId
                )
                db.ledgerDao().upsert(disc)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = disc.id,
                        collection = "ledger_entries",
                        documentId = disc.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = date,
                        isDelete = false
                    )
                )
            } else {
                val existingDsc = db.ledgerDao().getById("DSC_$recordId")
                val existingRevDsc = db.ledgerDao().getById("REV_DSC_$recordId")
                if (existingDsc != null && !existingDsc.isDeleted && (existingRevDsc == null || existingRevDsc.isDeleted)) {
                    reverseProcedureCharge(recordId, patientId, visitId, existingDsc.amount, doctorId, LedgerEntryType.DISCOUNT)
                }
            }
            if (p(labFee) > 0L && !labOrderId.isNullOrBlank()) {
                val labOrder = db.labOrderDao().getByIdOnce(labOrderId)
                    ?: throw IllegalStateException("SECURITY_VIOLATION: Selected LabOrder not found.")
                if (labOrder.clinicId != targetClinicId || labOrder.patientId != patientId) {
                    throw IllegalStateException("SECURITY_VIOLATION: LabOrder clinicId or patientId mismatch with procedure.")
                }
                if (!labOrder.procedureId.isNullOrBlank() && labOrder.procedureId != recordId) {
                    throw IllegalStateException("SECURITY_VIOLATION: LabOrder is already linked to another procedure.")
                }

                val cycle = labOrder.remakeCount
                val activeExpenses = db.expenseDao().getAllOnce(targetClinicId).filter { 
                    (it.labOrderId == labOrderId || it.id.contains(labOrderId)) && !it.isDeleted 
                }
                val cycleExpId = "EXP_LAB_${recordId}_${labOrderId}_c$cycle"
                val exactCycleExpense = activeExpenses.find { it.id == cycleExpId || it.id.endsWith("_c$cycle") }
                val legacyCycle0Expense = if (cycle == 0) activeExpenses.find { !it.id.contains("_c") } ?: activeExpenses.firstOrNull() else null
                val currentCycleExpense = exactCycleExpense ?: legacyCycle0Expense
                val now = date

                finalExpId = currentCycleExpense?.id ?: cycleExpId

                val labExpense = ExpenseEntity(
                    id = finalExpId,
                    clinicId = targetClinicId,
                    patientId = patientId,
                    procedureId = recordId,
                    labOrderId = labOrderId,
                    amount = labFee,
                    amountPiastres = p(labFee),
                    category = "Laboratory",
                    description = "Lab Fee for Procedure #$recordId (LabOrder: $labOrderId) Cycle #$cycle",
                    date = if (currentCycleExpense != null && currentCycleExpense.date > 0) currentCycleExpense.date else now,
                    doctorId = doctorId,
                    updatedAt = now
                )
                db.expenseDao().upsert(labExpense)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = labExpense.id,
                        collection = "expenses",
                        documentId = labExpense.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )

                val updatedLabOrder = labOrder.copy(procedureId = recordId, updatedAt = now)
                db.labOrderDao().upsert(updatedLabOrder)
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
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById("CHG_$recordId")?.let { push(it) }
                db.ledgerDao().getById("DSC_$recordId")?.let { push(it) }
                if (p(labFee) > 0L && !labOrderId.isNullOrBlank()) {
                    db.expenseDao().getAnyByIdOnce(targetClinicId, finalExpId)?.let { exp ->
                        try { syncManager.pushExpense(exp) } catch (_: Exception) {}
                    }
                    db.labOrderDao().getByIdOnce(labOrderId)?.let { lo ->
                        try { syncManager.pushLabOrder(lo) } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun updateProcedureLabFee(
        labOrderId: String,
        newFee: Double?,
        doctorId: String,
        deferCloudSync: Boolean = false
    ) {
        val targetClinicId = getAuthenticatedClinicId()
        val labOrder = db.labOrderDao().getByIdOnce(labOrderId)
            ?: throw IllegalStateException("Lab Order $labOrderId not found.")
        val patientId = labOrder.patientId
        val procedureId = labOrder.procedureId
        val cycle = labOrder.remakeCount
        val now = System.currentTimeMillis()

        var expIdToPush: String? = null
        var expIdToDelete: String? = null

        val applyLocalMutation: suspend () -> Unit = {
            val activeExpenses = db.expenseDao().getAllOnce(targetClinicId).filter {
                (it.labOrderId == labOrderId || it.id.contains(labOrderId)) && !it.isDeleted
            }

            val cycleExpId = if (!procedureId.isNullOrBlank()) "EXP_LAB_${procedureId}_${labOrderId}_c$cycle" else "EXP_LAB_NO_PROC_${labOrderId}_c$cycle"
            val exactCycleExpense = activeExpenses.find { it.id == cycleExpId || it.id.endsWith("_c$cycle") }
            val legacyCycle0Expense = if (cycle == 0) activeExpenses.find { !it.id.contains("_c") } ?: activeExpenses.firstOrNull() else null
            val currentCycleExpense = exactCycleExpense ?: legacyCycle0Expense

            val finalExpId = currentCycleExpense?.id ?: cycleExpId

            val hasActiveExpenseCost = newFee != null && newFee > 0.0

            if (currentCycleExpense != null) {
                if (!hasActiveExpenseCost) {
                    val retiredX = currentCycleExpense.copy(isDeleted = true, updatedAt = now)
                    db.expenseDao().upsert(retiredX)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = retiredX.id,
                            collection = "expenses",
                            documentId = retiredX.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    expIdToDelete = retiredX.id
                } else {
                    val feeVal = newFee!!
                    expIdToPush = currentCycleExpense.id

                    val activeExpense = currentCycleExpense.copy(
                        amount = feeVal,
                        amountPiastres = p(feeVal),
                        procedureId = procedureId,
                        updatedAt = now
                    )
                    db.expenseDao().upsert(activeExpense)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = activeExpense.id,
                            collection = "expenses",
                            documentId = activeExpense.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            } else if (hasActiveExpenseCost) {
                val feeVal = newFee!!
                expIdToPush = finalExpId

                val activeExpense = ExpenseEntity(
                    id = finalExpId,
                    clinicId = targetClinicId,
                    patientId = patientId,
                    procedureId = procedureId,
                    labOrderId = labOrderId,
                    amount = feeVal,
                    amountPiastres = p(feeVal),
                    category = "Laboratory",
                    description = "Lab Fee for LabOrder #$labOrderId (${labOrder.workType}) Cycle #$cycle",
                    date = now,
                    doctorId = doctorId,
                    updatedAt = now
                )
                db.expenseDao().upsert(activeExpense)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = activeExpense.id,
                        collection = "expenses",
                        documentId = activeExpense.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )
            }

            if (!procedureId.isNullOrBlank()) {
                val ledgerEntry = db.ledgerDao().getById("CHG_$procedureId")
                if (ledgerEntry != null) {
                    val updatedLedger = ledgerEntry.copy(
                        labFee = newFee ?: 0.0,
                        labFeePiastres = p(newFee ?: 0.0),
                        updatedAt = now,
                        version = ledgerEntry.version + 1
                    )
                    db.ledgerDao().upsert(updatedLedger)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updatedLedger.id,
                            collection = "ledger_entries",
                            documentId = updatedLedger.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
        }
        if (deferCloudSync) applyLocalMutation() else db.withTransaction { applyLocalMutation() }

        if (!deferCloudSync) CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!procedureId.isNullOrBlank()) {
                    db.ledgerDao().getById("CHG_$procedureId")?.let { push(it) }
                }
                expIdToDelete?.let { id ->
                    try { syncManager.deleteExpense(id) } catch (_: Exception) {}
                }
                expIdToPush?.let { expId ->
                    db.expenseDao().getAnyByIdOnce(targetClinicId, expId)?.let { exp ->
                        try { 
                            syncManager.pushExpense(exp) 
                            db.pendingPushDao().updateStatus(exp.id, PendingPushStatus.SYNCED)
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun recordPayment(
        paymentId: String,
        patientId: String,
        visitId: String?,
        amount: Double,
        discount: Double = 0.0,
        doctorId: String = "",
        doctorName: String = "",
        doctorShare: Double = 0.0,
        labFee: Double = 0.0,
        note: String = "Payment",
        source: TransactionSource = TransactionSource.CASH,
        operationId: String = ""
    ) {
        requireDiscountAllowed(discount)
        validateIdentity(patientId, visitId)
        val targetClinicId = getAuthenticatedClinicId()
        if (!visitId.isNullOrBlank()) {
            val visitProcs = try { db.clinicalProcedureDao().getByVisitIdOnce(visitId) } catch (_: Exception) { emptyList() }
            if (visitProcs.any { it.lifecycle == ProcedureLifecycle.CANCELLED }) {
                throw IllegalStateException("PROCEDURE_CANCELLED: Cannot accept payment for a cancelled procedure. Reactivate first.")
            }
        }
        val now = System.currentTimeMillis()
        val auditIdBase = operationId.ifBlank { IdGenerator.audit() }

        db.withTransaction {
            if (db.ledgerDao().getById("PAY_$paymentId") != null || db.ledgerDao().getById("DSC_PAY_$paymentId") != null) {
                return@withTransaction
            }

            if (p(amount) > 0L) {
                if (source == TransactionSource.WALLET) {
                    // Wallet credit consumption payment
                    val entry = LedgerEntry(
                        id = "PAY_$paymentId",
                        clinicId = targetClinicId, patientId = patientId,
                        visitId = visitId,
                        type = LedgerEntryType.PAYMENT, amount = amount,
                        amountPiastres = p(amount),
                        source = source,
                        note = note, date = now,
                        doctorId = doctorId, doctorShare = doctorShare,
                        labFee = labFee, labFeePiastres = p(labFee),
                        updatedAt = now,
                        deviceId = deviceId
                    )
                    db.ledgerDao().upsert(entry)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entry.id,
                            collection = "ledger_entries",
                            documentId = entry.id,
                            clinicId = targetClinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                } else {
                    // Normal payment (always write ONE PAYMENT entry)
                    val entry = LedgerEntry(
                        id = "PAY_$paymentId",
                        clinicId = targetClinicId, patientId = patientId,
                        visitId = visitId,
                        type = LedgerEntryType.PAYMENT, amount = amount,
                        amountPiastres = p(amount),
                        source = source,
                        note = note, date = now,
                        doctorId = doctorId, doctorShare = doctorShare,
                        labFee = labFee, labFeePiastres = p(labFee),
                        updatedAt = now, deviceId = deviceId
                    )
                    db.ledgerDao().upsert(entry)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = entry.id, collection = "ledger_entries", documentId = entry.id,
                            clinicId = targetClinicId, dataJson = "", createdAt = now, isDelete = false
                        )
                    )
                }

                val (actorId, actorName) = AuditActor.resolve(sessionManager, authManager, doctorId, doctorName)
                val auditEntity = AuditLogEntity(
                    id = auditIdBase,
                    clinicId = targetClinicId,
                    doctorId = actorId,
                    doctorName = actorName,
                    patientId = patientId,
                    action = AuditActions.RECORD_PAYMENT,
                    entityType = "LEDGER_ENTRY",
                    entityId = "PAY_$paymentId",
                    newValue = amount.toString(),
                    timestamp = now
                )
                db.auditLogDao().insert(auditEntity)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = auditEntity.id,
                        collection = "audit_logs",
                        documentId = auditEntity.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )
            }

            if (p(discount) > 0L) {
                val disc = LedgerEntry(
                    id = "DSC_PAY_$paymentId",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId,
                    type = LedgerEntryType.DISCOUNT, amount = discount,
                    amountPiastres = p(discount),
                    note = "Payment discount", date = now,
                    doctorId = doctorId, updatedAt = now, deviceId = deviceId
                )
                db.ledgerDao().upsert(disc)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = disc.id, collection = "ledger_entries", documentId = disc.id,
                        clinicId = targetClinicId, dataJson = "", createdAt = now, isDelete = false
                    )
                )

                val (actorId, actorName) = AuditActor.resolve(sessionManager, authManager, doctorId, doctorName)
                val auditEntity = AuditLogEntity(
                    id = if (p(amount) > 0L) IdGenerator.audit() else auditIdBase,
                    clinicId = targetClinicId,
                    doctorId = actorId,
                    doctorName = actorName,
                    patientId = patientId,
                    action = AuditActions.RECORD_PAYMENT,
                    entityType = "LEDGER_ENTRY",
                    entityId = "DSC_PAY_$paymentId",
                    newValue = discount.toString(),
                    timestamp = now
                )
                db.auditLogDao().insert(auditEntity)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = auditEntity.id,
                        collection = "audit_logs",
                        documentId = auditEntity.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById("PAY_$paymentId")?.let { push(it) }
                db.ledgerDao().getById("WIN_$paymentId")?.let { push(it) }
                db.ledgerDao().getById("WIN_${paymentId}_OVR")?.let { push(it) }
                db.ledgerDao().getById("DSC_PAY_$paymentId")?.let { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun recordRefund(
        refundId: String,
        patientId: String,
        visitId: String?,
        amount: Double,
        doctorId: String = "",
        note: String = "Refund",
        source: TransactionSource? = null
    ) {
        if (p(amount) <= 0L) return
        validateIdentity(patientId, visitId)
        val targetClinicId = getAuthenticatedClinicId()
        val now = System.currentTimeMillis()

        db.withTransaction {
            val existingRef = db.ledgerDao().getAnyByIdOnce(targetClinicId, "REF_$refundId") ?: db.ledgerDao().getAnyByIdOnce(targetClinicId, "REF_${refundId}_W")
            if (existingRef != null) return@withTransaction

            val allEntries = db.ledgerDao().forPatientOnce(targetClinicId, patientId)
            val finance = calculate(patientId, allEntries)
            val walletAvailable = (finance.walletBalance - finance.paidCredit).coerceAtLeast(0.0)

            val totalNormalPaidP = allEntries.filter { !it.isDeleted && it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { entryAmountP(it) }
            val totalDebtRefundP = allEntries.filter { !it.isDeleted && it.type == LedgerEntryType.REFUND && it.source != TransactionSource.WALLET }.sumOf { entryAmountP(it) }
            val procedurePaidAvailable = (totalNormalPaidP - totalDebtRefundP).coerceAtLeast(0L)

            val maxRefundableP = p(walletAvailable) + procedurePaidAvailable

            if (p(amount) > maxRefundableP) {
                throw IllegalStateException("REFUND_EXCEEDS_LIMIT: Requested refund ($amount) exceeds maximum refundable limit (${maxRefundableP / 100.0}).")
            }

            if (source != null) {
                val entry = LedgerEntry(
                    id = "REF_$refundId",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId,
                    type = LedgerEntryType.REFUND, amount = amount,
                    amountPiastres = p(amount),
                    source = source,
                    note = note, date = now,
                    doctorId = doctorId, updatedAt = now, deviceId = deviceId
                )
                db.ledgerDao().upsert(entry)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = entry.id, collection = "ledger_entries", documentId = entry.id,
                        clinicId = targetClinicId, dataJson = "", createdAt = now, isDelete = false
                    )
                )
                return@withTransaction
            }

            // Automatic Multi-Source Allocation: Wallet first, Procedure-paid second
            var remaining = amount
            val walletComp = minOf(remaining, walletAvailable)
            remaining -= walletComp
            val procComp = remaining

            if (p(walletComp) > 0L) {
                val wEntry = LedgerEntry(
                    id = "REF_${refundId}_W",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId,
                    type = LedgerEntryType.REFUND, amount = walletComp,
                    amountPiastres = p(walletComp),
                    source = TransactionSource.WALLET,
                    note = note, date = now,
                    doctorId = doctorId, updatedAt = now, deviceId = deviceId
                )
                db.ledgerDao().upsert(wEntry)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = wEntry.id, collection = "ledger_entries", documentId = wEntry.id,
                        clinicId = targetClinicId, dataJson = "", createdAt = now, isDelete = false
                    )
                )
            }

            if (p(procComp) > 0L) {
                val pEntry = LedgerEntry(
                    id = "REF_${refundId}_P",
                    clinicId = targetClinicId, patientId = patientId,
                    visitId = visitId,
                    type = LedgerEntryType.REFUND, amount = procComp,
                    amountPiastres = p(procComp),
                    source = TransactionSource.CASH,
                    note = note, date = now,
                    doctorId = doctorId, updatedAt = now, deviceId = deviceId
                )
                db.ledgerDao().upsert(pEntry)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = pEntry.id, collection = "ledger_entries", documentId = pEntry.id,
                        clinicId = targetClinicId, dataJson = "", createdAt = now, isDelete = false
                    )
                )
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById("REF_$refundId")?.let { push(it) }
                db.ledgerDao().getById("REF_${refundId}_W")?.let { push(it) }
                db.ledgerDao().getById("REF_${refundId}_P")?.let { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun reverseProcedureCharge(
        procedureId: String,
        patientId: String,
        visitId: String?,
        amount: Double,
        doctorId: String = "",
        type: LedgerEntryType = LedgerEntryType.CHARGE,
        date: Long? = null
    ) {
        if (p(amount) <= 0L) return
        val targetClinicId = getAuthenticatedClinicId()
        val now = System.currentTimeMillis()
        val reversalDate = date ?: System.currentTimeMillis()
        val revId = if (type == LedgerEntryType.DISCOUNT) "REV_DSC_$procedureId" else "REV_$procedureId"
        db.withTransaction {
            val existingRev = db.ledgerDao().getById(revId)
            val entry = LedgerEntry(
                id = revId,
                clinicId = targetClinicId,
                patientId = patientId,
                visitId = visitId,
                recordId = procedureId,
                type = type,
                amount = -amount,
                amountPiastres = -p(amount),
                note = if (type == LedgerEntryType.DISCOUNT) "Reversal for cancelled discount" else "Reversal for cancelled procedure",
                date = reversalDate,
                doctorId = doctorId,
                isDeleted = false,
                updatedAt = now,
                version = (existingRev?.version ?: 0) + 1,
                deviceId = deviceId
            )
            db.ledgerDao().upsert(entry)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = entry.id,
                    collection = "ledger_entries",
                    documentId = entry.id,
                    clinicId = targetClinicId,
                    dataJson = "",
                    createdAt = entry.date,
                    isDelete = false
                )
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById(revId)?.let { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun walletDeposit(depositId: String, patientId: String, amount: Double, source: TransactionSource = TransactionSource.CASH) {
        if (p(amount) <= 0L) return
        val targetClinicId = getAuthenticatedClinicId()
        db.withTransaction {
            val entry = LedgerEntry(
                id = "WIN_$depositId",
                clinicId = targetClinicId, patientId = patientId,
                type = LedgerEntryType.WALLET_IN, amount = amount,
                amountPiastres = p(amount),
                source = source,
                note = "Wallet deposit", date = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(), deviceId = deviceId
            )
            db.ledgerDao().upsert(entry)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = entry.id,
                    collection = "ledger_entries",
                    documentId = entry.id,
                    clinicId = targetClinicId,
                    dataJson = "",
                    createdAt = entry.date,
                    isDelete = false
                )
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById("WIN_$depositId")?.let { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun updateSettlementEntry(
        entryId: String,
        doctorShare: Double,
        labFee: Double
    ) {
        val targetClinicId = getAuthenticatedClinicId()
        db.withTransaction {
            val existing = db.ledgerDao().getById(entryId) ?: return@withTransaction
            val updated = existing.copy(
                doctorShare = doctorShare,
                labFee = labFee,
                labFeePiastres = p(labFee),
                updatedAt = System.currentTimeMillis(),
                version = existing.version + 1
            )
            db.ledgerDao().upsert(updated)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = updated.id,
                    collection = "ledger_entries",
                    documentId = updated.id,
                    clinicId = targetClinicId,
                    dataJson = "",
                    createdAt = updated.updatedAt,
                    isDelete = false
                )
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().getById(entryId)?.let { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun reverseEntry(entryId: String) {
        val targetClinicId = getAuthenticatedClinicId()
        var revIdToPush: String? = null
        db.withTransaction {
            val existing = db.ledgerDao().getById(entryId) ?: return@withTransaction
            val canonicalRevId = when {
                existing.recordId.isNullOrBlank() -> "REV_${existing.id}"
                existing.id.startsWith("CHG_") -> "REV_${existing.recordId}"
                existing.id.startsWith("DSC_") -> "REV_DSC_${existing.recordId}"
                else -> "REV_${existing.id}"
            }
            revIdToPush = canonicalRevId
            val alreadyReversed = db.ledgerDao().getById(canonicalRevId)
            if (alreadyReversed != null && !alreadyReversed.isDeleted) {
                return@withTransaction
            }
            val now = System.currentTimeMillis()
            val reversal = existing.copy(
                id = canonicalRevId,
                clinicId = targetClinicId,
                amount = -existing.amount,
                amountPiastres = if (existing.amountPiastres != 0L) -existing.amountPiastres else p(-existing.amount),
                labFeePiastres = if (existing.labFeePiastres != 0L) -existing.labFeePiastres else p(-existing.labFee),
                note = "Deterministic canonical reversal for ${existing.id}",
                updatedAt = now,
                version = (alreadyReversed?.version ?: 0) + 1,
                isDeleted = false,
                deletedAt = null
            )
            db.ledgerDao().upsert(reversal)
            db.pendingPushDao().insert(
                PendingPushEntity(
                    id = reversal.id,
                    collection = "ledger_entries",
                    documentId = reversal.id,
                    clinicId = targetClinicId,
                    dataJson = "",
                    createdAt = reversal.updatedAt,
                    isDelete = false
                )
            )
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                revIdToPush?.let { id ->
                    db.ledgerDao().getById(id)?.let { push(it) }
                }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    suspend fun reverseAllForPatient(patientId: String) {
        val targetClinicId = getAuthenticatedClinicId()
        db.withTransaction {
            val now = System.currentTimeMillis()
            val entries = db.ledgerDao().forPatientOnce(targetClinicId, patientId)
            if (entries.isEmpty()) return@withTransaction
            
            val updated = entries.map {
                it.copy(
                    isDeleted = true,
                    deletedAt = now,
                    updatedAt = now,
                    version = it.version + 1
                )
            }
            db.ledgerDao().upsertAll(updated)
            updated.forEach { entry ->
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = entry.id,
                        collection = "ledger_entries",
                        documentId = entry.id,
                        clinicId = targetClinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.ledgerDao().forPatientOnce(targetClinicId, patientId).forEach { push(it) }
            } catch (e: Exception) {
                Log.w("LedgerEngine", "post-commit push deferred: ${e.javaClass.simpleName}")
            }
        }
    }

    // ══════════════════════════════
    // READ operations
    // ══════════════════════════════

    fun patientEntriesFlow(patientId: String): Flow<List<LedgerEntry>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized) db.ledgerDao().forPatientFlow(session.activeClinicId, patientId)
            else flowOf(emptyList())
        }

    fun clinicEntriesFlow(): Flow<List<LedgerEntry>> =
        sessionManager.session.flatMapLatest { session ->
            if (session.isAuthorized) db.ledgerDao().forClinicFlow(session.activeClinicId)
            else flowOf(emptyList())
        }

    fun patientFinanceFlow(patientId: String): Flow<PatientFinance> =
        patientEntriesFlow(patientId).map { calculate(patientId, it) }

    suspend fun getLedgerByRecordIdOnce(recordId: String): List<LedgerEntry> =
        db.ledgerDao().forRecordOnce(recordId)

    fun clinicFinanceFlow(cid: String = getAuthenticatedClinicId()): Flow<Map<String, PatientFinance>> =
        db.ledgerDao().forClinicFlow(cid).map { all ->
            all.groupBy { it.patientId }
               .mapValues { (pid, entries) -> calculate(pid, entries) }
        }

    fun getFinancialSummaryFlow(start: Long, until: Long? = null): Flow<FinancialSummary> =
        db.ledgerDao().forClinicFlow(getAuthenticatedClinicId()).map { all ->
            val active = all.filter { !it.isDeleted }
            val filtered = active.filter { it.date >= start && (until == null || it.date < until) }
            
            val incomeList = filtered.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }
                .map { IncomeEntry(it.date, "Patient", entryAmountP(it) / 100.0, it.type.name, it.id) }
            
            val refundEntries = filtered.filter { it.isCashRefund() }
                .map { IncomeEntry(it.date, "Patient", -(entryAmountP(it) / 100.0), "REFUND", it.id) }
            
            val discList = filtered.filter { it.type == LedgerEntryType.DISCOUNT }
                .map { DiscountEntry(it.date, "Patient", entryAmountP(it) / 100.0, it.note) }
            
            val totalPaymentsP = filtered.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { entryAmountP(it) }
            val totalRefundsP = filtered.filter { it.isCashRefund() }.sumOf { entryAmountP(it) }
            val netIncomeVal = SettlementMath.netCollections(totalPaymentsP.toDouble(), totalRefundsP.toDouble()) / 100.0
            val totalDiscountVal = discList.sumOf { it.amount }
            
            FinancialSummary(
                totalIncome = netIncomeVal,
                totalDiscounts = totalDiscountVal,
                detailedIncomeList = incomeList + refundEntries,
                doctorShares = emptyList(),
                discountList = discList
            )
        }
}
