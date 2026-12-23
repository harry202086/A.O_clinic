package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.domain.ProcedureType
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY date DESC")
    fun allExpensesFlow(clinicId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY date DESC")
    fun allExpensesFlow(): Flow<List<ExpenseEntity>> = allExpensesFlow("DEFAULT_CLINIC")
    
    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND date >= :since AND isDeleted = 0 ORDER BY date DESC")
    fun allSince(clinicId: String, since: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getAnyByIdOnce(clinicId: String, id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): ExpenseEntity? = getByIdOnce("DEFAULT_CLINIC", id)

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND isDeleted = 0")
    suspend fun getAllOnce(clinicId: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<ExpenseEntity> = getAllOnce("DEFAULT_CLINIC")

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND updatedAt > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: ExpenseEntity): Long

    @Query("SELECT SUM(amount) FROM expenses WHERE clinicId = :clinicId AND date >= :since AND isDeleted = 0")
    fun getTotalExpensesFlow(clinicId: String, since: Long): Flow<Double>

    @Query("SELECT SUM(amount) FROM expenses WHERE date >= :since AND isDeleted = 0")
    fun getTotalExpensesFlow(since: Long): Flow<Double> = getTotalExpensesFlow("DEFAULT_CLINIC", since)

    @Query("SELECT SUM(amount) FROM expenses WHERE clinicId = :clinicId AND date >= :since AND (date < :until OR :until IS NULL) AND isDeleted = 0")
    fun getTotalExpensesFlow(clinicId: String, since: Long, until: Long?): Flow<Double>

    @Query("SELECT SUM(amount) FROM expenses WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0")
    suspend fun getTotalExpensesOnce(clinicId: String, start: Long, end: Long): Double

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 ORDER BY date DESC")
    fun getExpensesForPeriod(clinicId: String, start: Long, end: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT category, SUM(amount) as totalAmount FROM expenses WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 GROUP BY category")
    suspend fun getExpensesByCategoryOnce(clinicId: String, start: Long, end: Long): List<ExpenseCategoryStatDto>

    @Query("SELECT * FROM expenses WHERE clinicId = :clinicId AND (labOrderId = :labOrderId OR id LIKE '%_' || :labOrderId || '%') AND isDeleted = 0")
    suspend fun getExpensesForLabOrderOnce(clinicId: String, labOrderId: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE (labOrderId = :labOrderId OR id LIKE '%_' || :labOrderId || '%') AND isDeleted = 0")
    suspend fun getExpensesForLabOrderOnce(labOrderId: String): List<ExpenseEntity>

    @Query("DELETE FROM expenses WHERE clinicId = :clinicId AND id = :id")
    suspend fun delete(clinicId: String, id: String)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM expenses WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface PriceListDao {
    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId AND isActive = 1 ORDER BY procedureType ASC")
    fun priceListFlow(clinicId: String): Flow<List<PriceListEntity>>

    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId AND isActive = 1")
    suspend fun getPriceListOnce(clinicId: String): List<PriceListEntity>

    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId AND updatedAt > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<PriceListEntity>

    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId AND procedureType = :type AND isActive = 1")
    suspend fun getPricesForProcedure(clinicId: String, type: ProcedureType): List<PriceListEntity>

    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId")
    suspend fun getAllOnce(clinicId: String): List<PriceListEntity>

    @Query("SELECT * FROM price_list WHERE clinicId = :clinicId AND isActive = 0 ORDER BY procedureType ASC")
    fun hiddenPriceListFlow(clinicId: String): Flow<List<PriceListEntity>>

    @Query("SELECT * FROM price_list WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: String): PriceListEntity?

    @Upsert
    suspend fun upsert(item: PriceListEntity)

    @Query("DELETE FROM price_list WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM price_list WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)
    @Query("DELETE FROM price_list")
    suspend fun deleteAll()
}

data class ReversalAnomalyProjection(
    val patientId: String,
    val recordId: String,
    val chargeAmount: Double,
    val reversalAmount: Double,
    val status: String
)

@Dao
interface LedgerDao {
    @Query("""
        SELECT 
            rev.patientId AS patientId,
            rev.recordId AS recordId,
            chg.amount AS chargeAmount,
            rev.amount AS reversalAmount,
            tr.status AS status
        FROM ledger_entries AS rev
        INNER JOIN tooth_records AS tr 
            ON rev.recordId = tr.id 
            AND (tr.status = 'ACTIVE' OR tr.status = 'COMPLETED')
            AND tr.isDeleted = 0
        INNER JOIN ledger_entries AS chg 
            ON rev.recordId = chg.recordId 
            AND chg.id LIKE 'CHG_%' 
            AND chg.isDeleted = 0
        WHERE rev.id LIKE 'REV_%' 
            AND rev.type = 'CHARGE' 
            AND rev.isDeleted = 0
    """)
    suspend fun getReversalAnomalies(): List<ReversalAnomalyProjection>
    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY date DESC")
    fun forPatientFlow(clinicId: String, patientId: String): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND patientId = :patientId ORDER BY date DESC")
    fun forPatientIncludingDeletedFlow(clinicId: String, patientId: String): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY date DESC")
    suspend fun forPatientOnce(clinicId: String, patientId: String): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND patientId = :patientId ORDER BY date DESC")
    suspend fun forPatientIncludingDeletedOnce(clinicId: String, patientId: String): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY date DESC")
    fun forClinicFlow(clinicId: String): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY date DESC")
    suspend fun forClinicOnce(clinicId: String): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LedgerEntry?

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getAnyByIdOnce(clinicId: String, id: String): LedgerEntry?

    @Query("SELECT * FROM ledger_entries WHERE visitId = :visitId AND isDeleted = 0")
    suspend fun forVisitOnce(visitId: String): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE recordId = :recordId AND isDeleted = 0")
    suspend fun forRecordOnce(recordId: String): List<LedgerEntry>

    @Query("SELECT * FROM ledger_entries WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 ORDER BY date DESC")
    fun getEntriesForPeriod(clinicId: String, start: Long, end: Long): Flow<List<LedgerEntry>>

    @Query("""
        SELECT 
            SUM(CASE WHEN type IN ('PAYMENT', 'WALLET_IN') THEN amount ELSE 0 END) as totalIn,
            SUM(CASE WHEN type IN ('REFUND', 'WALLET_OUT') THEN amount ELSE 0 END) as totalOut
        FROM ledger_entries 
        WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 AND source = 'WALLET'
    """)
    suspend fun getWalletSummaryOnce(clinicId: String, start: Long, end: Long): WalletSummaryDto

    @Query("SELECT * FROM ledger_entries WHERE updatedAt > :since AND clinicId = :clinicId")
    suspend fun updatedSince(clinicId: String, since: Long): List<LedgerEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LedgerEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<LedgerEntry>)

    @Query("UPDATE ledger_entries SET isDeleted = 1, updatedAt = :time WHERE id = :id")
    suspend fun deleteById(id: String, time: Long = System.currentTimeMillis())

    @Query("UPDATE ledger_entries SET isDeleted = 1, updatedAt = :time WHERE patientId = :patientId")
    suspend fun deleteByPatientId(patientId: String, time: Long = System.currentTimeMillis())

    @Query("DELETE FROM ledger_entries WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAll()

    @Query("""
        SELECT 
            SUM(CASE WHEN type = 'CHARGE' THEN amount ELSE 0 END) as totalCharges,
            SUM(CASE WHEN type = 'PAYMENT' AND source != 'WALLET' THEN amount ELSE 0 END) as totalPayments,
            SUM(CASE WHEN type = 'DISCOUNT' THEN amount ELSE 0 END) as totalDiscounts,
            SUM(CASE WHEN type = 'CHARGE' THEN labFee ELSE 0 END) as totalLabFees,
            SUM(CASE WHEN type = 'REFUND' THEN amount ELSE 0 END) as totalRefunds
        FROM ledger_entries 
        WHERE isDeleted = 0 AND clinicId = :clinicId AND date >= :since AND (date < :until OR :until IS NULL)
    """)
    fun getStatSummary(clinicId: String, since: Long, until: Long?): Flow<StatSummaryDto>

    @Query("""
        SELECT 
            SUM(CASE WHEN type = 'CHARGE' THEN amount ELSE 0 END) as totalCharges,
            SUM(CASE WHEN type = 'PAYMENT' AND source != 'WALLET' THEN amount ELSE 0 END) as totalPayments,
            SUM(CASE WHEN type = 'DISCOUNT' THEN amount ELSE 0 END) as totalDiscounts,
            SUM(CASE WHEN type = 'CHARGE' THEN labFee ELSE 0 END) as totalLabFees,
            SUM(CASE WHEN type = 'REFUND' THEN amount ELSE 0 END) as totalRefunds
        FROM ledger_entries 
        WHERE isDeleted = 0 AND clinicId = :clinicId AND date >= :since AND date < :until
    """)
    suspend fun getStatSummaryOnce(clinicId: String, since: Long, until: Long): StatSummaryDto



    @Query("""
        SELECT 
            source, 
            SUM(amount) as total
        FROM ledger_entries
        WHERE isDeleted = 0 AND clinicId = :clinicId AND type = 'PAYMENT' AND source != 'WALLET' AND date >= :since AND (date < :until OR :until IS NULL)
        GROUP BY source
    """)
    fun getSourceBreakdown(clinicId: String, since: Long, until: Long?): Flow<List<SourceBreakdownDto>>

    @Query("""
        SELECT SUM(patientDebt) FROM (
            SELECT MAX(0.0, 
                SUM(CASE WHEN type = 'CHARGE' THEN amount ELSE 0 END) - 
                SUM(CASE WHEN type = 'PAYMENT' AND source != 'WALLET' THEN amount ELSE 0 END) - 
                SUM(CASE WHEN type = 'DISCOUNT' THEN amount ELSE 0 END)
            ) as patientDebt
            FROM ledger_entries
            WHERE isDeleted = 0 AND clinicId = :clinicId
            GROUP BY patientId
        )
    """)
    fun getTotalPatientDebt(clinicId: String): Flow<Double>

    @Query("""
        SELECT le.date, p.name as patientName, le.amount, le.type, le.id
        FROM ledger_entries le
        LEFT JOIN patients p ON le.patientId = p.id
        WHERE le.isDeleted = 0 AND le.clinicId = :clinicId AND le.type = 'PAYMENT' AND le.date >= :since AND (le.date < :until OR :until IS NULL)
        ORDER BY le.date DESC
    """)
    fun getDetailedIncome(clinicId: String, since: Long, until: Long?): Flow<List<IncomeEntryDto>>

    @Query("""
        SELECT le.date, p.name as patientName, le.amount, le.note
        FROM ledger_entries le
        LEFT JOIN patients p ON le.patientId = p.id
        WHERE le.isDeleted = 0 AND le.clinicId = :clinicId AND le.type = 'DISCOUNT' AND le.date >= :since AND (le.date < :until OR :until IS NULL)
        ORDER BY le.date DESC
    """)
    fun getDetailedDiscounts(clinicId: String, since: Long, until: Long?): Flow<List<DiscountEntryDto>>

    @Query("""
        SELECT patientId, patientName, remainingAmount, firstVisit FROM (
            SELECT 
                le.patientId, 
                MAX(p.name) as patientName,
                SUM(CASE WHEN le.type = 'CHARGE' THEN le.amount ELSE 0 END) - 
                SUM(CASE WHEN le.type = 'PAYMENT' AND le.source != 'WALLET' THEN le.amount ELSE 0 END) - 
                SUM(CASE WHEN le.type = 'DISCOUNT' THEN le.amount ELSE 0 END) as remainingAmount,
                MIN(le.date) as firstVisit
            FROM ledger_entries le
            LEFT JOIN patients p ON le.patientId = p.id
            WHERE le.isDeleted = 0 AND le.clinicId = :clinicId
            GROUP BY le.patientId
        ) WHERE remainingAmount > 1.0
        ORDER BY remainingAmount DESC
    """)
    fun getDebtorsList(clinicId: String): Flow<List<DebtorEntryDto>>

    @Query("""
        SELECT 
            CAST(strftime('%d', date / 1000, 'unixepoch') AS INTEGER) as day,
            CAST(strftime('%m', date / 1000, 'unixepoch') AS INTEGER) as month,
            SUM(amount) as amount
        FROM ledger_entries
        WHERE isDeleted = 0 AND clinicId = :clinicId AND type = 'CHARGE' AND date >= :since AND (date < :until OR :until IS NULL)
        GROUP BY month, day
        ORDER BY month ASC, day ASC
    """)
    fun getDailyProductionTrend(clinicId: String, since: Long, until: Long?): Flow<List<DailyTrendDto>>
}
