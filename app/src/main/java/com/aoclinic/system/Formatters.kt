package com.aoclinic.system

import com.aoclinic.ui.theme.GlobalStrings as L
import java.text.SimpleDateFormat
import java.util.*

object AOFormatter {
    private val timeFormat = SimpleDateFormat("h:mm a", Locale.ENGLISH)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy h:mm a", Locale.ENGLISH)

    fun formatDate(timestamp: Long): String {
        return dateFormat.format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long): String {
        return dateTimeFormat.format(Date(timestamp))
    }
}
