package com.aoclinic.system

import com.aoclinic.data.db.LedgerEntry
import com.aoclinic.data.db.LedgerEntryType
import com.aoclinic.data.db.TransactionSource

typealias LedgerEntryEntity = LedgerEntry

fun collectedBetween(entries: List<LedgerEntry>, startMs: Long, endMs: Long): Long {
    val valid = entries.filter { !it.isDeleted && it.date in startMs until endMs }
    val payments = valid.filter { it.type == LedgerEntryType.PAYMENT && it.source != TransactionSource.WALLET }.sumOf { it.amount }
    val refunds = valid.filter { it.type == LedgerEntryType.REFUND }.sumOf { it.amount }
    return (payments - refunds).coerceAtLeast(0.0).toLong()
}
