package com.aoclinic.usecase.finance

import com.aoclinic.data.repo.LedgerEngine
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.system.IdGenerator
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RecordPaymentUseCase @Inject constructor(
    private val ledgerEngine: LedgerEngine
) {
    suspend operator fun invoke(
        patientId: String,
        amount: Double,
        discount: Double = 0.0,
        source: TransactionSource = TransactionSource.CASH,
        note: String = "Payment",
        doctorId: String = "",
        labFee: Double = 0.0,
        visitId: String? = null,
        paymentId: String? = null
    ) {
        val payId = paymentId ?: IdGenerator.transaction()
        ledgerEngine.recordPayment(
            paymentId = payId,
            patientId = patientId,
            visitId = visitId,
            amount = amount,
            discount = discount,
            doctorId = doctorId,
            doctorShare = 0.0,
            labFee = labFee,
            note = note,
            source = source
        )
    }
}
