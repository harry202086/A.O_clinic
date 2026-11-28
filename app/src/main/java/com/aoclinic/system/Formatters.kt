package com.aoclinic.system

import com.aoclinic.ui.theme.GlobalStrings as L
import java.text.SimpleDateFormat
import java.util.*

object AOFormatter {
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy h:mm a", Locale.ENGLISH)

    fun formatCurrency(amount: Double): String {
        return "${amount.toInt()} ${L.currency}"
    }

    fun formatTime(timestamp: Long): String {
        return timeFormat.format(Date(timestamp))
    }

    fun formatDate(timestamp: Long): String {
        return dateFormat.format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long): String {
        return dateTimeFormat.format(Date(timestamp))
    }

    /**
     * تنسيق رقم الهاتف للعرض (01x xxxx xxxx)
     */
    fun formatPhone(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length == 11 && digits.startsWith("01")) {
            "${digits.substring(0, 3)} ${digits.substring(3, 7)} ${digits.substring(7)}"
        } else {
            phone
        }
    }
}
