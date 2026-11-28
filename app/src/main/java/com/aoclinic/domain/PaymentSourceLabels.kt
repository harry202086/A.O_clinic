package com.aoclinic.domain

import com.aoclinic.data.db.TransactionSource

fun TransactionSource.displayLabel(): String = when (this) {
    TransactionSource.CASH -> "Cash"
    TransactionSource.WALLET -> "Patient credit"
    TransactionSource.BANK_TRANSFER -> "Bank transfer"
    TransactionSource.VISA -> "Card"
    TransactionSource.INSTAPAY -> "InstaPay"
    TransactionSource.VODAFONE_CASH -> "Vodafone Cash"
    TransactionSource.OTHER -> "Other"
    TransactionSource.UNKNOWN -> "Unknown"
}

val PAYMENT_PICKER_SOURCES: List<TransactionSource> = listOf(
    TransactionSource.CASH, TransactionSource.INSTAPAY, TransactionSource.VODAFONE_CASH,
    TransactionSource.VISA, TransactionSource.BANK_TRANSFER, TransactionSource.OTHER
)
