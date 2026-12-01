package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.system.AuthManager
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltViewModel
class AssistantPaymentVm @Inject constructor(
    private val ledgerEngine: LedgerEngine,
    private val authManager: AuthManager
) : ViewModel() {

    private val isRecording = AtomicBoolean(false)

    /**
     * المساعد يمكنه فقط إضافة مبلغ إلى "amountPaid" الحالي.
     * لا يمكنه تعديل totalCost أو discount أو refund.
     */
    fun addPayment(visit: VisitEntity, amountToAdd: Double) {
        if (amountToAdd <= 0) return
        if (!authManager.hasAccess(UserRole.ASSISTANT)) return
        if (!isRecording.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                ledgerEngine.recordPayment(
                    paymentId = IdGenerator.transaction(),
                    patientId = visit.patientId,
                    visitId = visit.id,
                    amount = amountToAdd,
                    discount = 0.0,
                    doctorId = authManager.currentUid ?: "",
                    note = "Payment via Visit Screen",
                    source = TransactionSource.CASH
                )
            } finally {
                isRecording.set(false)
            }
        }
    }
}
