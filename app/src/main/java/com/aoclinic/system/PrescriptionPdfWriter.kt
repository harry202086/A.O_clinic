package com.aoclinic.system

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.aoclinic.domain.ProcedureDetails
import java.text.SimpleDateFormat
import java.util.*

const val ACCENT = 0xFF16A085.toInt()
const val INK = 0xFF111827.toInt()
const val MUTED = 0xFF6B7280.toInt()
const val HAIRLINE = 0xFFE5E7EB.toInt()

fun buildPrescriptionPdfFileName(recordId: String, version: Int): String {
    return "prescription_${recordId}_v${version}.pdf"
}

data class PrescriptionPdfLabels(
    val title: String,
    val defaultClinic: String,
    val patientLabel: String,
    val visitDateLabel: String,
    val doctorLabel: String,
    val colNo: String,
    val colDrug: String,
    val colDose: String,
    val colFreq: String,
    val colDur: String,
    val notesLabel: String,
    val isRtl: Boolean,
    val dispenseNote: String = "Please dispense the following medications",
    val signatureLabel: String = "Doctor Signature",
    val stampLabel: String = "Clinic Stamp",
    val yearsSuffix: String = "years",
    val ageLabel: String = "Age"
)

class PrescriptionPdfWriter {
    companion object {
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 36f
        const val USABLE_WIDTH = PAGE_WIDTH - (2 * MARGIN) // 523f
    }

    fun wrapText(text: String, width: Float, paint: Paint): List<String> {
        if (text.isBlank()) return emptyList()
        val lines = mutableListOf<String>()
        val paragraphs = text.split("\n")
        for (paragraph in paragraphs) {
            if (paragraph.isBlank()) {
                lines.add("")
                continue
            }
            val words = paragraph.split(" ")
            var currentLine = StringBuilder()
            for (word in words) {
                val candidate = if (currentLine.isEmpty()) word else "${currentLine} $word"
                if (paint.measureText(candidate) <= width) {
                    currentLine = StringBuilder(candidate)
                } else {
                    if (currentLine.isNotEmpty()) {
                        lines.add(currentLine.toString())
                        currentLine = StringBuilder()
                    }
                    if (paint.measureText(word) > width) {
                        var subWord = StringBuilder()
                        for (ch in word) {
                            if (paint.measureText("${subWord}$ch") <= width) {
                                subWord.append(ch)
                            } else {
                                if (subWord.isNotEmpty()) lines.add(subWord.toString())
                                subWord = StringBuilder(ch.toString())
                            }
                        }
                        if (subWord.isNotEmpty()) {
                            currentLine = StringBuilder(subWord.toString())
                        }
                    } else {
                        currentLine = StringBuilder(word)
                    }
                }
            }
            if (currentLine.isNotEmpty()) {
                lines.add(currentLine.toString())
            }
        }
        return lines
    }

    private fun drawStaticText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        paint: TextPaint,
        width: Float,
        align: Layout.Alignment = Layout.Alignment.ALIGN_OPPOSITE
    ) {
        if (text.isEmpty()) return
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, baselineY + layout.getLineAscent(0))
        layout.draw(canvas)
        canvas.restore()
    }

    fun generatePdf(
        details: ProcedureDetails.PrescriptionDetails,
        patientName: String,
        visitDateMillis: Long,
        clinicName: String?,
        doctorName: String?,
        labels: PrescriptionPdfLabels,
        specialtyTitle: String? = null,
        phone: String? = null,
        address: String? = null,
        @Suppress("UNUSED_PARAMETER") email: String? = null,
        patientAge: Int? = null,
        context: Context? = null
    ): PdfDocument {
        val pdfDocument = PdfDocument()
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(visitDateMillis))
        val resolvedClinic = if (!clinicName.isNullOrBlank()) clinicName else labels.defaultClinic

        val docNameFormatted = if (!doctorName.isNullOrBlank()) {
            if (doctorName.startsWith("د")) doctorName else "د. $doctorName"
        } else ""

        val validDrugs = details.drugs.filter { it.name.isNotBlank() }
        val notesStr = details.notes.trim()

        // Paints & TextPaints
        val paintBase = Paint()
        val tpClinicTitle = TextPaint(paintBase).apply { color = INK; textSize = 17f; isFakeBoldText = true; isAntiAlias = true }
        val tpSpecialty = TextPaint(paintBase).apply { color = MUTED; textSize = 8.5f; isAntiAlias = true }
        val tpDoctorName = TextPaint(paintBase).apply { color = INK; textSize = 21f; isFakeBoldText = true; isAntiAlias = true }
        val tpSubLine = TextPaint(paintBase).apply { color = MUTED; textSize = 8.5f; isAntiAlias = true }

        val tpStripLabel = TextPaint(paintBase).apply { color = MUTED; textSize = 7f; isAntiAlias = true }
        val tpStripValue = TextPaint(paintBase).apply { color = INK; textSize = 10.5f; isFakeBoldText = true; isAntiAlias = true }

        val tpRxMarker = TextPaint(paintBase).apply { color = INK; textSize = 28f; isFakeBoldText = true; isAntiAlias = true }
        val tpDispenseNote = TextPaint(paintBase).apply { color = MUTED; textSize = 8f; isAntiAlias = true }

        val tpTableHeader = TextPaint(paintBase).apply { color = MUTED; textSize = 7.5f; isAntiAlias = true }
        val tpRowNo = TextPaint(paintBase).apply { color = MUTED; textSize = 9f; isAntiAlias = true }
        val tpRowDrug = TextPaint(paintBase).apply { color = INK; textSize = 10.5f; isFakeBoldText = true; isAntiAlias = true }
        val tpRowCell = TextPaint(paintBase).apply { color = INK; textSize = 9.5f; isAntiAlias = true }

        val tpNotesHeader = TextPaint(paintBase).apply { color = MUTED; textSize = 7.5f; isAntiAlias = true }
        val tpNotesBody = TextPaint(paintBase).apply { color = INK; textSize = 9.5f; isAntiAlias = true }

        val tpFooterLabel = TextPaint(paintBase).apply { color = MUTED; textSize = 7f; isAntiAlias = true }
        val tpFooterDoc = TextPaint(paintBase).apply { color = INK; textSize = 10f; isFakeBoldText = true; isAntiAlias = true }
        val tpBottomLine = TextPaint(paintBase).apply { color = MUTED; textSize = 7.5f; isAntiAlias = true }

        val tpCompClinic = TextPaint(paintBase).apply { color = INK; textSize = 11f; isFakeBoldText = true; isAntiAlias = true }
        val tpCompDoc = TextPaint(paintBase).apply { color = INK; textSize = 9f; isFakeBoldText = true; isAntiAlias = true }

        val linePaint = Paint().apply { color = HAIRLINE; strokeWidth = 1f; style = Paint.Style.STROKE }
        val accentLinePaint = Paint().apply { color = ACCENT; strokeWidth = 2f; style = Paint.Style.STROKE }
        val accentVertPaint = Paint().apply { color = ACCENT; strokeWidth = 2f; style = Paint.Style.STROKE }
        val dashPaint = Paint().apply {
            color = MUTED
            strokeWidth = 1f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }

        var logoBitmap: Bitmap? = null
        if (context != null) {
            try {
                logoBitmap = BitmapFactory.decodeResource(context.resources, com.aoclinic.R.mipmap.ic_launcher_ao_new)
            } catch (_: Exception) {}
        }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawFirstPageHeader() {
            if (logoBitmap != null) {
                canvas.drawBitmap(logoBitmap, null, RectF(503f, 36f, 559f, 92f), null)
            }

            val hasClinic = resolvedClinic.isNotBlank()
            val hasSpecialty = !specialtyTitle.isNullOrBlank()
            if (hasClinic) {
                drawStaticText(canvas, resolvedClinic, 490f, 58f, tpClinicTitle, 400f, Layout.Alignment.ALIGN_OPPOSITE)
            }
            if (hasSpecialty) {
                val specY = if (hasClinic) 72f else 58f
                drawStaticText(canvas, specialtyTitle, 490f, specY, tpSpecialty, 400f, Layout.Alignment.ALIGN_OPPOSITE)
            }

            if (docNameFormatted.isNotBlank()) {
                drawStaticText(canvas, docNameFormatted, 36f, 58f, tpDoctorName, 400f, Layout.Alignment.ALIGN_NORMAL)
            }

            val subList = listOfNotNull(phone?.takeIf { it.isNotBlank() }, address?.takeIf { it.isNotBlank() })
            if (subList.isNotEmpty()) {
                val subText = subList.joinToString(" • ")
                drawStaticText(canvas, subText, 36f, 74f, tpSubLine, 400f, Layout.Alignment.ALIGN_NORMAL)
            }

            canvas.drawLine(36f, 118f, 559f, 118f, accentLinePaint)
        }

        fun drawPatientStrip() {
            val cellWidths = listOf(190f, 80f, 120f, 133f)
            var rightX = 559f

            val ageStr = if (patientAge != null && patientAge > 0) "$patientAge ${labels.yearsSuffix}" else ""
            val cellData = listOf(
                Pair(labels.patientLabel, patientName),
                Pair(labels.ageLabel, ageStr),
                Pair(labels.visitDateLabel, dateStr),
                Pair(labels.doctorLabel, docNameFormatted.removePrefix("د. ").trim())
            )

            cellData.forEachIndexed { idx, (lbl, valStr) ->
                val w = cellWidths[idx]
                val leftX = rightX - w
                if (idx > 0) {
                    canvas.drawLine(rightX, 128f, rightX, 166f, linePaint)
                }

                drawStaticText(canvas, lbl, rightX - 6f, 140f, tpStripLabel, w - 12f, Layout.Alignment.ALIGN_OPPOSITE)
                drawStaticText(canvas, valStr, rightX - 6f, 158f, tpStripValue, w - 12f, Layout.Alignment.ALIGN_OPPOSITE)

                rightX = leftX
            }

            canvas.drawLine(36f, 166f, 559f, 166f, linePaint)
        }

        fun drawRxBlock() {
            drawStaticText(canvas, "Rx", 559f, 196f, tpRxMarker, 100f, Layout.Alignment.ALIGN_OPPOSITE)
            drawStaticText(canvas, labels.dispenseNote, 36f, 190f, tpDispenseNote, 400f, Layout.Alignment.ALIGN_NORMAL)
            canvas.drawLine(36f, 204f, 559f, 204f, linePaint)
        }

        fun drawTableHeader() {
            val colWidths = listOf(16f, 232f, 85f, 110f, 80f)
            val headers = listOf(labels.colNo, labels.colDrug, labels.colDose, labels.colFreq, labels.colDur)
            var rightX = 559f

            headers.forEachIndexed { idx, h ->
                val w = colWidths[idx]
                val leftX = rightX - w
                val textX = if (idx == 0) rightX - (w / 2f) else rightX - 6f
                val align = if (idx == 0) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_OPPOSITE
                drawStaticText(canvas, h, textX, 216f, tpTableHeader, w - 12f, align)
                rightX = leftX
            }
            canvas.drawLine(36f, 222f, 559f, 222f, linePaint)
        }

        fun drawFooter(isLastPage: Boolean) {
            val bottomParts = listOfNotNull(
                resolvedClinic.takeIf { it.isNotBlank() },
                phone?.takeIf { it.isNotBlank() },
                address?.takeIf { it.isNotBlank() }
            )
            if (bottomParts.isNotEmpty()) {
                val bottomText = bottomParts.joinToString(" • ")
                drawStaticText(canvas, bottomText, (36f + 559f) / 2f, 826f, tpBottomLine, USABLE_WIDTH, Layout.Alignment.ALIGN_CENTER)
            }

            if (isLastPage) {
                canvas.drawLine(36f, 790f, 156f, 790f, linePaint)
                drawStaticText(canvas, labels.signatureLabel, 36f, 782f, tpFooterLabel, 120f, Layout.Alignment.ALIGN_NORMAL)
                if (docNameFormatted.isNotBlank()) {
                    drawStaticText(canvas, docNameFormatted, 36f, 802f, tpFooterDoc, 120f, Layout.Alignment.ALIGN_NORMAL)
                }

                canvas.drawCircle(497f, 782f, 32f, dashPaint)
                drawStaticText(canvas, labels.stampLabel, 497f, 782f, tpFooterLabel, 60f, Layout.Alignment.ALIGN_CENTER)
            }
        }

        drawFirstPageHeader()
        drawPatientStrip()
        drawRxBlock()
        drawTableHeader()

        var currentY = 228f
        val rowHeight = 26f

        fun getDrugLines(name: String): List<String> {
            val p = TextPaint(tpRowDrug)
            val layout = StaticLayout.Builder.obtain(name, 0, name.length, p, 220)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setIncludePad(false)
                .build()
            val lines = mutableListOf<String>()
            for (i in 0 until layout.lineCount) {
                lines.add(name.substring(layout.getLineStart(i), layout.getLineEnd(i)).trim())
            }
            return if (lines.isEmpty()) listOf(name) else lines
        }

        val colWidths = listOf(16f, 232f, 85f, 110f, 80f)

        fun drawRow(noStr: String, drugName: String, dose: String, freq: String, dur: String, isRuledOnly: Boolean) {
            val nameLines = if (!isRuledOnly) getDrugLines(drugName) else emptyList()
            val isWrapped = nameLines.size > 1
            val currentH = if (isWrapped) rowHeight + 13f else rowHeight

            if (currentY + currentH > 700f) {
                pdfDocument.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas

                val compY = 28f
                if (resolvedClinic.isNotBlank()) {
                    drawStaticText(canvas, resolvedClinic, 559f, compY, tpCompClinic, 300f, Layout.Alignment.ALIGN_OPPOSITE)
                }
                if (docNameFormatted.isNotBlank()) {
                    drawStaticText(canvas, docNameFormatted, 36f, compY, tpCompDoc, 300f, Layout.Alignment.ALIGN_NORMAL)
                }
                canvas.drawLine(36f, 44f, 559f, 44f, linePaint)

                var rightX = 559f
                val headers = listOf(labels.colNo, labels.colDrug, labels.colDose, labels.colFreq, labels.colDur)
                headers.forEachIndexed { idx, h ->
                    val w = colWidths[idx]
                    val leftX = rightX - w
                    val textX = if (idx == 0) rightX - (w / 2f) else rightX - 6f
                    val align = if (idx == 0) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_OPPOSITE
                    drawStaticText(canvas, h, textX, 56f, tpTableHeader, w - 12f, align)
                    rightX = leftX
                }
                canvas.drawLine(36f, 62f, 559f, 62f, linePaint)
                currentY = 68f
            }

            val baselineY = currentY + 17f
            if (!isRuledOnly) {
                var rightX = 559f
                val cells = listOf(noStr, drugName, dose, freq, dur)
                cells.forEachIndexed { idx, cellVal ->
                    val w = colWidths[idx]
                    val leftX = rightX - w
                    when (idx) {
                        0 -> {
                            drawStaticText(canvas, cellVal, rightX - (w / 2f), baselineY, tpRowNo, w, Layout.Alignment.ALIGN_CENTER)
                        }
                        1 -> {
                            var lineY = baselineY
                            nameLines.forEach { l ->
                                drawStaticText(canvas, l, rightX - 6f, lineY, tpRowDrug, w - 12f, Layout.Alignment.ALIGN_OPPOSITE)
                                lineY += 13f
                            }
                        }
                        else -> {
                            drawStaticText(canvas, cellVal, rightX - 6f, baselineY, tpRowCell, w - 12f, Layout.Alignment.ALIGN_OPPOSITE)
                        }
                    }
                    rightX = leftX
                }
            }

            canvas.drawLine(36f, currentY + currentH, 559f, currentY + currentH, linePaint)
            currentY += currentH
        }

        validDrugs.forEachIndexed { index, drug ->
            drawRow((index + 1).toString(), drug.name, drug.dose, drug.frequency, drug.duration, false)
        }

        while (currentY + rowHeight <= 700f) {
            drawRow("", "", "", "", "", true)
        }

        if (notesStr.isNotBlank()) {
            val notesTopY = 706f
            canvas.drawLine(36f, notesTopY, 36f, notesTopY + 59f, accentVertPaint)
            drawStaticText(canvas, labels.notesLabel, 44f, 714f, tpNotesHeader, 480f, Layout.Alignment.ALIGN_NORMAL)
            val notesLines = StaticLayout.Builder.obtain(notesStr, 0, notesStr.length, tpNotesBody, 480)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setIncludePad(false)
                .build()
            val maxLinesToDraw = minOf(notesLines.lineCount, 3)
            var noteY = 730f
            for (i in 0 until maxLinesToDraw) {
                val start = notesLines.getLineStart(i)
                val end = notesLines.getLineEnd(i)
                val lineText = notesStr.substring(start, end).trim()
                drawStaticText(canvas, lineText, 44f, noteY, tpNotesBody, 480f, Layout.Alignment.ALIGN_NORMAL)
                noteY += 14f
            }
        }

        drawFooter(true)

        pdfDocument.finishPage(page)
        return pdfDocument
    }
}
