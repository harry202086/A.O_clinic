package com.aoclinic.system

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.aoclinic.domain.ProcedureDetails
import java.text.SimpleDateFormat
import java.util.*

fun buildPrescriptionPdfFileName(recordId: String, timestamp: Long = System.currentTimeMillis()): String {
    val dateStr = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(timestamp))
    val uniqueSuffix = UUID.randomUUID().toString().take(6)
    return "prescription_${recordId}_${dateStr}_$uniqueSuffix.pdf"
}

class PrescriptionPdfWriter {
    companion object {
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 36f
    }

    fun generatePdf(
        details: ProcedureDetails.PrescriptionDetails,
        patientName: String,
        visitDateMillis: Long,
        clinicName: String?,
        doctorName: String?
    ): PdfDocument {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B132B")
            textSize = 16f
            isFakeBoldText = true
            typeface = Typeface.DEFAULT
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            typeface = Typeface.DEFAULT
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 10f
            isFakeBoldText = true
            typeface = Typeface.DEFAULT
        }
        val rowPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 9.5f
            typeface = Typeface.DEFAULT
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        var yPos = MARGIN + 20f
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(visitDateMillis))

        // Header: Clinic name on left, prescription title and date on right header block
        val resolvedClinic = if (!clinicName.isNullOrBlank()) clinicName else "\u0639\u064A\u0627\u062F\u0629 AO"
        canvas.drawText(resolvedClinic, MARGIN, yPos, titlePaint)

        val rxAndDate = "\u0631\u0648\u0634\u062A\u0629 \u2022 $dateStr"
        val isRxRtl = rxAndDate.any { it in '\u0600'..'\u06FF' }
        val rxPaint = Paint(titlePaint).apply { textAlign = if (isRxRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
        canvas.drawText(rxAndDate, PAGE_WIDTH - MARGIN, yPos, rxPaint)

        yPos += 24f
        canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
        yPos += 20f

        // Patient block: Name and Visit Date
        val patientText = "Patient: $patientName"
        val patientIsRtl = patientText.any { it in '\u0600'..'\u06FF' }
        val patientPaint = Paint(subPaint).apply { textAlign = if (patientIsRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
        canvas.drawText(patientText, if (patientIsRtl) PAGE_WIDTH - MARGIN else MARGIN, yPos, patientPaint)
        yPos += 16f

        val visitText = "Visit Date: $dateStr"
        val visitIsRtl = visitText.any { it in '\u0600'..'\u06FF' }
        val visitPaint = Paint(subPaint).apply { textAlign = if (visitIsRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
        canvas.drawText(visitText, if (visitIsRtl) PAGE_WIDTH - MARGIN else MARGIN, yPos, visitPaint)
        yPos += 24f

        canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
        yPos += 20f

        // Drugs table headers: Number, Medication, Dose, Frequency, Duration
        val colWidths = listOf(30f, 180f, 100f, 120f, 93f)
        var xPos = MARGIN
        val headers = listOf("No.", "Medication", "Dose", "Frequency", "Duration")
        headers.forEachIndexed { idx, h ->
            val isRtl = h.any { it in '\u0600'..'\u06FF' }
            val p = Paint(headerPaint).apply { textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
            val drawX = if (isRtl) xPos + colWidths[idx] else xPos
            canvas.drawText(h, drawX, yPos, p)
            xPos += colWidths[idx]
        }
        yPos += 8f
        canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
        yPos += 16f

        // Drugs rows (skip blank-named drugs)
        val validDrugs = details.drugs.filter { it.name.isNotBlank() }
        validDrugs.forEachIndexed { index, drug ->
            if (yPos > PAGE_HEIGHT - 100f) return@forEachIndexed
            var rx = MARGIN
            val rowValues = listOf(
                (index + 1).toString(),
                drug.name,
                drug.dose,
                drug.frequency,
                drug.duration
            )
            rowValues.forEachIndexed { idx, valStr ->
                val cellWidth = colWidths[idx]
                val isRtl = valStr.any { it in '\u0600'..'\u06FF' }
                val p = Paint(rowPaint).apply { textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
                val drawX = if (isRtl) rx + cellWidth else rx
                canvas.drawText(valStr.take(35), drawX, yPos, p)
                rx += cellWidth
            }
            yPos += 18f
        }

        yPos += 10f

        // Notes block (only when details.notes is not blank)
        if (details.notes.isNotBlank()) {
            canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
            yPos += 16f
            canvas.drawText("Notes:", MARGIN, yPos, headerPaint)
            yPos += 14f
            val notesIsRtl = details.notes.any { it in '\u0600'..'\u06FF' }
            val notesPaint = Paint(rowPaint).apply { textAlign = if (notesIsRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
            val notesX = if (notesIsRtl) PAGE_WIDTH - MARGIN else MARGIN + 8f
            canvas.drawText(details.notes.trim(), notesX, yPos, notesPaint)
            yPos += 24f
        }

        // Footer: Doctor's name if session has one, otherwise nothing
        if (!doctorName.isNullOrBlank()) {
            val footerY = PAGE_HEIGHT - 36f
            val docText = "Doctor: $doctorName"
            val docIsRtl = docText.any { it in '\u0600'..'\u06FF' }
            val docPaint = Paint(subPaint).apply { textAlign = if (docIsRtl) Paint.Align.RIGHT else Paint.Align.LEFT }
            canvas.drawText(docText, if (docIsRtl) PAGE_WIDTH - MARGIN else MARGIN, footerY, docPaint)
        }

        pdfDocument.finishPage(page)
        return pdfDocument
    }
}
