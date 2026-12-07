package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.*
import com.aoclinic.domain.SettlementMath
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.system.isCashRefund
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

data class SettlementCollectionItem(
    val id: String,
    val patientId: String,
    val patientName: String,
    val procedureName: String,
    val amount: Double,
    val date: Long,
    val source: TransactionSource
)

data class SettlementExpenseItem(
    val id: String,
    val category: String,
    val description: String,
    val amount: Double,
    val date: Long,
    val isLaboratory: Boolean
)

data class SettlementAdjustmentItem(
    val id: String,
    val type: String, // DISCOUNT, REFUND, REVERSAL
    val patientId: String,
    val patientName: String,
    val amount: Double,
    val date: Long,
    val note: String
)

data class SettlementWalletItem(
    val id: String,
    val patientId: String,
    val patientName: String,
    val amount: Double,
    val date: Long,
    val type: String // DEPOSIT, USAGE, REFUND
)

data class DailySettlementSnapshot(
    val totalProduction: Double = 0.0,
    val totalCollections: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val totalRefunds: Double = 0.0,
    val totalReversals: Double = 0.0,
    val laboratoryExpenses: Double = 0.0,
    val otherExpenses: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netIncome: Double = 0.0,
    val periodOutstanding: Double = 0.0,
    val currentPatientDebt: Double = 0.0,
    val collectionItems: List<SettlementCollectionItem> = emptyList(),
    val expenseItems: List<SettlementExpenseItem> = emptyList(),
    val adjustmentItems: List<SettlementAdjustmentItem> = emptyList(),
    val walletItems: List<SettlementWalletItem> = emptyList()
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class DailySettlementVm @Inject constructor(
    private val db: AppDatabase,
    private val ledgerEngine: LedgerEngine,
    private val patientRepo: PatientRepository,
    private val authManager: AuthManager
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(Calendar.getInstance())
    val selectedDate: StateFlow<Calendar> = _selectedDate.asStateFlow()

    private val _isMonthly = MutableStateFlow(false)
    val isMonthly: StateFlow<Boolean> = _isMonthly.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = authManager.userProfile
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val userRole: StateFlow<UserRole> = userProfile.map { it?.role ?: UserRole.ASSISTANT }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserRole.ASSISTANT)

    val snapshot: StateFlow<DailySettlementSnapshot> = combine(
        userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged(),
        _selectedDate,
        _isMonthly
    ) { cid, date, isMonthly ->
        val cal = date.clone() as Calendar
        if (isMonthly) cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis

        val endCal = cal.clone() as Calendar
        if (isMonthly) endCal.add(Calendar.MONTH, 1) else endCal.add(Calendar.DAY_OF_YEAR, 1)
        val end = endCal.timeInMillis

        Triple(start, end, cid)
    }.flatMapLatest { (start, end, cid) ->
        if (cid.isBlank()) {
            return@flatMapLatest flowOf(DailySettlementSnapshot())
        }
        combine(
            db.ledgerDao().getEntriesForPeriod(cid, start, end),
            db.expenseDao().getExpensesForPeriod(cid, start, end),
            patientRepo.patientsFlow(cid),
            ledgerEngine.clinicFinanceFlow(cid)
        ) { entries, expenses, patients, financeMap ->
            val pMap = patients.associateBy { it.id }

            // Active filtered lists
            val activeEntries = entries.filter { !it.isDeleted }
            val activeExpenses = expenses.filter { !it.isDeleted }

            // 1. Production (CHARGE)
            val charges = activeEntries.filter { it.type == LedgerEntryType.CHARGE }
            val production = charges.sumOf { it.amountP() } / 100.0

            // 2. Collections (PAYMENT excluding WALLET minus REFUND)
            val paymentsExWallet = activeEntries.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }
            val rawCollections = paymentsExWallet.sumOf { it.amountP() } / 100.0
            val refundsTotal = activeEntries.filter { it.isCashRefund() }.sumOf { it.amountP() } / 100.0
            val collections = SettlementMath.netCollections(rawCollections, refundsTotal)

            // 3. Adjustments (Discounts, Refunds, Reversals)
            val discounts = activeEntries.filter { it.type == LedgerEntryType.DISCOUNT }.sumOf { it.amountP() } / 100.0
            val refunds = activeEntries.filter { it.isCashRefund() }.sumOf { it.amountP() } / 100.0
            val reversals = activeEntries.filter { it.id.startsWith("REV_") || it.amountP() < 0L }.sumOf { it.amountP() } / 100.0

            // 4. Expenses (Laboratory vs Other)
            val labExps = activeExpenses.filter { it.category.equals("Laboratory", ignoreCase = true) }
            val otherExps = activeExpenses.filter { !it.category.equals("Laboratory", ignoreCase = true) }
            val labExpTotal = labExps.sumOf { it.amount }
            val otherExpTotal = otherExps.sumOf { it.amount }
            val totalExpenses = labExpTotal + otherExpTotal

            // 5. Net Income & Period Outstanding
            val netIncome = collections - totalExpenses
            val periodOutstanding = maxOf(0.0, production - discounts - collections)

            // 6. Current Patient Debt (Cumulative State)
            val currentPatientDebt = financeMap.values.sumOf { it.debt }

            // 7. Wallet Activity
            val walletEntries = activeEntries.filter { it.source == TransactionSource.WALLET || it.type == LedgerEntryType.WALLET_IN || it.type == LedgerEntryType.WALLET_OUT }

            // Itemized Collections
            val collectionItems = paymentsExWallet.map { entry ->
                SettlementCollectionItem(
                    id = entry.id,
                    patientId = entry.patientId,
                    patientName = pMap[entry.patientId]?.name ?: "Unknown Patient",
                    procedureName = entry.note.ifBlank { "Procedure Charge" },
                    amount = entry.amount,
                    date = entry.date,
                    source = entry.source
                )
            }

            // Itemized Expenses
            val expenseItems = activeExpenses.map { exp ->
                SettlementExpenseItem(
                    id = exp.id,
                    category = exp.category,
                    description = exp.description.ifBlank { "Clinic Expense" },
                    amount = exp.amount,
                    date = exp.date,
                    isLaboratory = exp.category.equals("Laboratory", ignoreCase = true)
                )
            }

            // Itemized Adjustments
            val adjustmentItems = mutableListOf<SettlementAdjustmentItem>()
            activeEntries.filter { it.type == LedgerEntryType.DISCOUNT }.forEach {
                adjustmentItems.add(SettlementAdjustmentItem(it.id, "DISCOUNT", it.patientId, pMap[it.patientId]?.name ?: "Unknown", it.amount, it.date, it.note))
            }
            activeEntries.filter { it.type == LedgerEntryType.REFUND }.forEach {
                adjustmentItems.add(SettlementAdjustmentItem(it.id, "REFUND", it.patientId, pMap[it.patientId]?.name ?: "Unknown", it.amount, it.date, it.note))
            }
            activeEntries.filter { it.id.startsWith("REV_") }.forEach {
                adjustmentItems.add(SettlementAdjustmentItem(it.id, "REVERSAL", it.patientId, pMap[it.patientId]?.name ?: "Unknown", it.amount, it.date, it.note))
            }

            // Wallet Items
            val walletItems = walletEntries.map { w ->
                SettlementWalletItem(
                    id = w.id,
                    patientId = w.patientId,
                    patientName = pMap[w.patientId]?.name ?: "Unknown Patient",
                    amount = w.amount,
                    date = w.date,
                    type = if (w.type == LedgerEntryType.PAYMENT || w.type == LedgerEntryType.WALLET_IN) "DEPOSIT" else "USAGE"
                )
            }

            DailySettlementSnapshot(
                totalProduction = production,
                totalCollections = collections,
                totalDiscounts = discounts,
                totalRefunds = refunds,
                totalReversals = reversals,
                laboratoryExpenses = labExpTotal,
                otherExpenses = otherExpTotal,
                totalExpenses = totalExpenses,
                netIncome = netIncome,
                periodOutstanding = periodOutstanding,
                currentPatientDebt = currentPatientDebt,
                collectionItems = collectionItems,
                expenseItems = expenseItems,
                adjustmentItems = adjustmentItems,
                walletItems = walletItems
            )
        }
    }.flowOn(Dispatchers.Default)
     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailySettlementSnapshot())

    fun setDate(year: Int, month: Int, day: Int) {
        val cal = Calendar.getInstance()
        cal.set(year, month, day)
        _selectedDate.value = cal
        _isMonthly.value = false
    }

    fun setMonthlyReport() {
        _isMonthly.value = true
    }
}
