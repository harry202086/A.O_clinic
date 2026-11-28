package com.aoclinic.data.migration

import androidx.room.withTransaction
import com.aoclinic.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FinancialMigrationReport(
    val totalRecordsProcessed: Int,
    val chargesMigrated: Int,
    val paymentsMigrated: Int,
    val discountsMigrated: Int,
    val refundsMigrated: Int,
    val anomaliesRecorded: Int,
    val success: Boolean,
    val errors: List<String> = emptyList()
)

class FinancialMigrationWorker(
    private val database: AppDatabase,
    private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { block -> database.withTransaction(block) }
) {

    suspend fun runFinancialMigration(): FinancialMigrationReport = withContext(Dispatchers.IO) {
        val toothRecordDao = database.toothRecordDao()
        val ledgerDao = database.ledgerDao()
        val anomalyDao = database.migrationAnomalyDao()

        val errors = mutableListOf<String>()
        var charges = 0
        var payments = 0
        var discounts = 0
        var refunds = 0
        var anomalies = 0
        var processed = 0

        try {
            val legacyRecords = toothRecordDao.getAllOnce()
            val existingLedger = ledgerDao.getAllOnce().associateBy { it.id }

            transactionRunner {
                for (record in legacyRecords) {
                    processed++
                    try {
                        val patientId = getPatientIdForVisit(database, record.visitId)
                        val timestamp = if (record.creationTimestamp > 0) record.creationTimestamp else System.currentTimeMillis()

                        // 1. Charge Fact
                        if (record.cost > 0.001) {
                            val chargeId = "MIG_CHG_${record.id}"
                            if (!existingLedger.containsKey(chargeId)) {
                                val chargeEntry = LedgerEntry(
                                    id = chargeId,
                                    clinicId = "",
                                    patientId = patientId,
                                    visitId = record.visitId,
                                    recordId = record.id,
                                    type = LedgerEntryType.CHARGE,
                                    amount = record.cost,
                                    source = TransactionSource.CASH,
                                    note = "Migrated legacy charge for ${record.procedureType}",
                                    date = timestamp,
                                    doctorId = record.doctorId,
                                    doctorShare = record.doctorShareAmount,
                                    updatedAt = System.currentTimeMillis()
                                )
                                ledgerDao.upsert(chargeEntry)
                                charges++
                            }
                        }

                        // 2. Discount Fact
                        if (record.discount > 0.001) {
                            val discId = "MIG_DSC_${record.id}"
                            if (!existingLedger.containsKey(discId)) {
                                val discEntry = LedgerEntry(
                                    id = discId,
                                    clinicId = "",
                                    patientId = patientId,
                                    visitId = record.visitId,
                                    recordId = record.id,
                                    type = LedgerEntryType.DISCOUNT,
                                    amount = record.discount,
                                    source = TransactionSource.CASH,
                                    note = "Migrated legacy discount",
                                    date = timestamp,
                                    doctorId = record.doctorId,
                                    updatedAt = System.currentTimeMillis()
                                )
                                ledgerDao.upsert(discEntry)
                                discounts++
                            }
                        }

                        // 3. Refund Fact
                        if (record.refund > 0.001) {
                            val refId = "MIG_REF_${record.id}"
                            if (!existingLedger.containsKey(refId)) {
                                val refEntry = LedgerEntry(
                                    id = refId,
                                    clinicId = "",
                                    patientId = patientId,
                                    visitId = record.visitId,
                                    recordId = record.id,
                                    type = LedgerEntryType.REFUND,
                                    amount = record.refund,
                                    source = TransactionSource.CASH,
                                    note = "Migrated legacy refund",
                                    date = timestamp,
                                    doctorId = record.doctorId,
                                    updatedAt = System.currentTimeMillis()
                                )
                                ledgerDao.upsert(refEntry)
                                refunds++
                            }
                        }

                        // 4. Payment Fact (amountPaid)
                        if (record.amountPaid > 0.001) {
                            val payId = "MIG_PAY_${record.id}"
                            if (!existingLedger.containsKey(payId)) {
                                val payEntry = LedgerEntry(
                                    id = payId,
                                    clinicId = "",
                                    patientId = patientId,
                                    visitId = record.visitId,
                                    recordId = record.id,
                                    type = LedgerEntryType.PAYMENT,
                                    amount = record.amountPaid,
                                    source = TransactionSource.CASH,
                                    note = "Migrated legacy payment",
                                    date = timestamp,
                                    doctorId = record.doctorId,
                                    updatedAt = System.currentTimeMillis()
                                )
                                ledgerDao.upsert(payEntry)
                                payments++
                            }
                        }
                    } catch (e: Exception) {
                        anomalies++
                        errors.add("Failed financial migration for record ${record.id}: ${e.localizedMessage}")
                        anomalyDao.insert(
                            MigrationAnomalyLogEntity(
                                id = "ANOM_FIN_${record.id}",
                                legacyRecordId = record.id,
                                sourceField = "financials",
                                sourceValue = "cost=${record.cost}, paid=${record.amountPaid}",
                                anomalyType = "FINANCIAL_MIGRATION_ERROR",
                                message = e.localizedMessage ?: "Unknown error",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }

            FinancialMigrationReport(
                totalRecordsProcessed = processed,
                chargesMigrated = charges,
                paymentsMigrated = payments,
                discountsMigrated = discounts,
                refundsMigrated = refunds,
                anomaliesRecorded = anomalies,
                success = errors.isEmpty(),
                errors = errors
            )
        } catch (e: Exception) {
            FinancialMigrationReport(
                totalRecordsProcessed = processed,
                chargesMigrated = charges,
                paymentsMigrated = payments,
                discountsMigrated = discounts,
                refundsMigrated = refunds,
                anomaliesRecorded = anomalies,
                success = false,
                errors = errors + listOf("Financial transaction batch failure: ${e.localizedMessage}")
            )
        }
    }

    private suspend fun getPatientIdForVisit(database: AppDatabase, visitId: String): String {
        if (visitId.isBlank()) return "UNKNOWN_PATIENT"
        val visit = database.visitDao().getByIdOnce(visitId)
        return visit?.patientId ?: "UNKNOWN_PATIENT"
    }
}
