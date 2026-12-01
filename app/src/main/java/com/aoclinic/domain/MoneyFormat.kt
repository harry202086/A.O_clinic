package com.aoclinic.domain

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

    fun formatPounds(pounds: Double): String {
        return format(Math.round(pounds * 100))
    }
}
