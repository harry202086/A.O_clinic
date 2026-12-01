package com.aoclinic.domain

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object MoneyFormat {
    fun format(piastres: Long): String {
        val absPiastres = abs(piastres)
        val pounds = absPiastres / 100
        val cents = (absPiastres % 100).toInt()
        val sign = if (piastres < 0) "-" else ""

        return if (cents == 0) {
            "$sign$pounds"
        } else {
            val centsStr = String.format(Locale.US, "%02d", cents)
            "$sign$pounds.$centsStr"
        }
    }

    fun format(piastres: Long, locale: Locale, grouping: Boolean = true): String {
        val absPiastres = abs(piastres)
        val pounds = absPiastres / 100.0
        val sign = if (piastres < 0) "-" else ""
        val cents = (absPiastres % 100).toInt()

        val nf = NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = grouping
            if (cents == 0) {
                minimumFractionDigits = 0
                maximumFractionDigits = 0
            } else {
                minimumFractionDigits = 2
                maximumFractionDigits = 2
            }
        }
        return "$sign${nf.format(pounds)}"
    }

    fun formatPounds(pounds: Double): String {
        return format(Math.round(pounds * 100))
    }

    fun formatPounds(pounds: Double, locale: Locale, grouping: Boolean = true): String {
        return format(Math.round(pounds * 100), locale, grouping)
    }
}
