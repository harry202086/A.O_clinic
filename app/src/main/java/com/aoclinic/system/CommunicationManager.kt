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
     * قالب: تذكير بمديونية
     */
    fun sendDebtReminder(phone: String, patientName: String, remainingAmount: Double) {
        val msg = L.whatsapp_debt_reminder
            .replace("{name}", patientName)
            .replace("{amount}", remainingAmount.toInt().toString())
        sendWhatsApp(phone, msg)
    }

    /**
     * قالب: تعليمات بعد العملية (خلع مثلاً)
     */
    fun sendPostOpInstructions(phone: String, patientName: String, instructions: String) {
        val msg = L.whatsapp_post_op
            .replace("{name}", patientName)
            .replace("{instructions}", instructions)
        sendWhatsApp(phone, msg)
    }

    /**
     * قالب: إيصال استلام نقدية للواتساب
     */
    fun sendPaymentReceipt(
        phone: String,
        patientName: String,
        paidAmount: Double,
        methodStr: String,
        remainingDebt: Double,
        clinicName: String = "عيادة AO Clinic للأسنان"
    ) {
        val msg = """
            🧾 *إيصال استلام نقدية - $clinicName*
            
            المريض: *$patientName*
            المبلغ المدفوع: *${paidAmount.toInt()} ج.م*
            طريقة الدفع: *$methodStr*
            المتبقي في الحساب: *${remainingDebt.toInt()} ج.م*
            
            شكراً لزيارتكم وثقتكم بنا! 🦷✨
        """.trimIndent()
        sendWhatsApp(phone, msg)
    }

    /**
     * رسالة مخصصة
     */
    fun sendCustomMessage(phone: String, message: String) {
        sendWhatsApp(phone, message)
    }
}
