package com.aoclinic.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.aoclinic.ui.theme.GlobalStrings as L
import java.net.URLEncoder

class CommunicationManager(private val context: Context) {

    /**
     * مبدأ: توحيد تنسيق أرقام الهواتف (خاصة المصرية) لضمان عمل WhatsApp
     */
    fun normalizePhone(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return when {
            digits.startsWith("01") && digits.length == 11 -> "2$digits" // رقم مصري محلي
            digits.startsWith("201") && digits.length == 12 -> digits // رقم مصري دولي
            else -> digits
        }
    }

    private fun sendWhatsApp(phone: String, message: String) {
        try {
            val cleanPhone = normalizePhone(phone)
            val url = "https://api.whatsapp.com/send?phone=$cleanPhone&text=${URLEncoder.encode(message, "UTF-8")}"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse(url)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * قالب: تذكير بموعد
     */
    fun sendAppointmentReminder(phone: String, patientName: String, dateStr: String, timeStr: String) {
        val msg = L.whatsapp_appt_reminder
            .replace("{name}", patientName)
            .replace("{date}", dateStr)
            .replace("{time}", timeStr)
        sendWhatsApp(phone, msg)
    }



    /**
     * رسالة مخصصة
     */
    fun sendCustomMessage(phone: String, message: String) {
        sendWhatsApp(phone, message)
    }
}
