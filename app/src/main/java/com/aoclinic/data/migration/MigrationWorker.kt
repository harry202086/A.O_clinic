package com.aoclinic.data.migration

import androidx.room.withTransaction
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.MigrationAnomalyLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MigrationReport(
    val totalProcessed: Int,
    val migratedCount: Int,
    val anomalyCount: Int,
    val success: Boolean,
    val errors: List<String> = emptyList()
)

class MigrationWorker(
    private val database: AppDatabase,
    private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { block -> database.withTransaction(block) },
    private val mapper: ClinicalProcedureMapper = ClinicalProcedureMapper(),
    private val batchSize: Int = 100
) {

    suspend fun runMigration(): MigrationReport = withContext(Dispatchers.IO) {
        val toothRecordDao = database.toothRecordDao()
        val visitDao = database.visitDao()
        val procedureDao = database.clinicalProcedureDao()
        val sessionDao = database.treatmentSessionDao()
        val canalDao = database.canalDao()
        val anomalyDao = database.migrationAnomalyDao()

        val errors = mutableListOf<String>()
        var migratedCount = 0
        var anomalyCount = 0
        var totalProcessed = 0

        try {
            val legacyRecords = toothRecordDao.getAllOnce()
            val visits = visitDao.getAllOnce().associateBy { it.id }

            val chunks = legacyRecords.chunked(batchSize)

            for (chunk in chunks) {
                transactionRunner {
                    for (record in chunk) {
                        totalProcessed++
                        try {
                            val visit = visits[record.visitId]
                            val (procedureDomain, anomalies) = mapper.mapToDomain(record, visit)
                            val (procedureEntity, sessions, canals) = mapper.mapToRoomEntities(procedureDomain)

                            // Idempotent upsert
                            procedureDao.upsert(procedureEntity)
                            sessions.forEach { sessionDao.upsert(it) }
                            canals.forEach { canalDao.upsert(it) }

                            // Log anomalies if any
                            anomalies.forEach { anomaly ->
                                anomalyCount++
                                anomalyDao.insert(
                                    MigrationAnomalyLogEntity(
                                        id = anomaly.id,
                                        legacyRecordId = anomaly.legacyRecordId,
                                        sourceField = anomaly.sourceField,
                                        sourceValue = anomaly.sourceValue,
                                        anomalyType = anomaly.anomalyType,
                                        message = anomaly.message,
                                        timestamp = anomaly.timestamp
                                    )
                                )
                            }

                            migratedCount++
                        } catch (e: Exception) {
                            errors.add("Failed to migrate legacy record ${record.id}: ${e.localizedMessage}")
                        }
                    }
                }
            }

            MigrationReport(
                totalProcessed = totalProcessed,
                migratedCount = migratedCount,
                anomalyCount = anomalyCount,
                success = errors.isEmpty(),
                errors = errors
            )
        } catch (e: Exception) {
            MigrationReport(
                totalProcessed = totalProcessed,
                migratedCount = migratedCount,
                anomalyCount = anomalyCount,
                success = false,
                errors = errors + listOf("Batch transaction failure: ${e.localizedMessage}")
            )
        }
    }
}
