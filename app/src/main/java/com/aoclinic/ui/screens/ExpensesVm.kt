package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.ExpenseEntity
import com.aoclinic.data.repo.ExpenseRepository
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

@HiltViewModel
class ExpensesVm @Inject constructor(
    private val expenseRepo: ExpenseRepository,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(Calendar.getInstance())
    val selectedMonth = _selectedMonth.asStateFlow()

    val expenses: StateFlow<List<ExpenseEntity>> = combine(
        expenseRepo.allExpensesFlow(),
        _selectedMonth
    ) { all, month ->
        val targetMonth = month.get(Calendar.MONTH)
        val targetYear = month.get(Calendar.YEAR)
        
        all.filter { 
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.MONTH) == targetMonth && cal.get(Calendar.YEAR) == targetYear
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addExpense(amount: Double, category: String, description: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val uid = sessionManager.session.value.uid.takeIf { it.isNotBlank() } ?: authManager.currentUid ?: return@launch
            val expense = ExpenseEntity(
                id = UUID.randomUUID().toString(),
                amount = amount,
                category = category,
                description = description,
                date = System.currentTimeMillis(),
                doctorId = uid,
                updatedAt = System.currentTimeMillis()
            )
            expenseRepo.upsertExpense(expense)
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            expenseRepo.deleteExpense(id)
        }
    }

    fun setMonth(month: Int, year: Int) {
        _selectedMonth.value = Calendar.getInstance().apply {
            set(Calendar.MONTH, month)
            set(Calendar.YEAR, year)
        }
    }

    fun getActiveClinicId(): String = sessionManager.session.value.activeClinicId
}
