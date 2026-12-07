package com.aoclinic.system

import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.domain.amountP

typealias LedgerEntryEntity = LedgerEntry

fun LedgerEntry.isCashRefund(): Boolean = type == LedgerEntryType.REFUND && source != TransactionSource.WALLET

fun collectedBetween(entries: List<LedgerEntry>, startMs: Long, endMs: Long): Long {
    val valid = entries.filter { !it.isDeleted && it.date in startMs until endMs }
    val payments = valid.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amountP() } / 100.0
    val refunds = valid.filter { it.isCashRefund() }.sumOf { it.amountP() } / 100.0
    return (payments - refunds).coerceAtLeast(0.0).toLong()
}
