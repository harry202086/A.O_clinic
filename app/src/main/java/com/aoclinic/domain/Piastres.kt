package com.aoclinic.domain

object Piastres {
    fun fromPounds(pounds: Double): Long = Math.round(pounds * 100)
    fun resolve(pounds: Double, piastres: Long): Long = if (piastres != 0L || pounds == 0.0) piastres else Math.round(pounds * 100)
}

fun com.aoclinic.data.db.LedgerEntry.amountP(): Long = Piastres.resolve(amount, amountPiastres)
