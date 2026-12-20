package com.aoclinic.system

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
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

    private fun drawBoxedText(
        canvas: Canvas,
        text: String,
        boxLeft: Float,
        boxWidth: Float,
        baselineY: Float,
        paint: TextPaint,
        align: Layout.Alignment = Layout.Alignment.ALIGN_OPPOSITE,
        singleLine: Boolean = false
    ) {
        if (text.isEmpty()) return
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, boxWidth.toInt())
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(false)
        if (singleLine) {
            builder.setMaxLines(1)
            builder.setEllipsize(TextUtils.TruncateAt.END)
            builder.setEllipsizedWidth(boxWidth.toInt())
        }
        val layout = builder.build()
        canvas.save()
        canvas.translate(boxLeft, baselineY + layout.getLineAscent(0))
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
        val resolvedClinic = clinicName?.takeIf { it.isNotBlank() } ?: ""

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

        var logoDrawable: android.graphics.drawable.Drawable? = null
        if (context != null) {
            try {
                logoDrawable = ContextCompat.getDrawable(context, com.aoclinic.R.mipmap.ic_launcher_ao_new)
            } catch (_: Exception) {}
            if (logoDrawable == null) {
                try {
                    logoDrawable = ContextCompat.getDrawable(context, com.aoclinic.R.drawable.ic_clinic_logo_vector)
                } catch (_: Exception) {}
            }
        }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawFirstPageHeader() {
            if (logoDrawable != null) {
                logoDrawable.setBounds(0, 0, 56, 56)
                canvas.save()
                canvas.translate(503f, 36f)
                logoDrawable.draw(canvas)
                canvas.restore()
            }

            val hasClinic = resolvedClinic.isNotBlank()
            val hasSpecialty = !specialtyTitle.isNullOrBlank()
            if (hasClinic) {
                drawBoxedText(canvas, resolvedClinic, 300f, 259f, 58f, tpClinicTitle, Layout.Alignment.ALIGN_OPPOSITE, true)
            }
            val specY = if (hasClinic) 72f else 58f
            if (hasSpecialty) {
                drawBoxedText(canvas, specialtyTitle!!, 300f, 259f, specY, tpSpecialty, Layout.Alignment.ALIGN_OPPOSITE, true)
            }

            if (docNameFormatted.isNotBlank()) {
                drawBoxedText(canvas, docNameFormatted, 36f, 264f, 58f, tpDoctorName, Layout.Alignment.ALIGN_NORMAL, true)
            }

            val subList = listOfNotNull(phone?.takeIf { it.isNotBlank() }, address?.takeIf { it.isNotBlank() })
            if (subList.isNotEmpty()) {
                val subText = subList.joinToString(" • ")
                drawBoxedText(canvas, subText, 36f, 264f, 74f, tpSubLine, Layout.Alignment.ALIGN_NORMAL, true)
            }

            canvas.drawLine(36f, 118f, 559f, 118f, accentLinePaint)
        }

        fun drawPatientStrip() {
            val cells = listOf(
                Triple(36f, 133f, Pair(labels.doctorLabel, docNameFormatted.removePrefix("د. ").trim())),
                Triple(169f, 120f, Pair(labels.visitDateLabel, dateStr)),
                Triple(289f, 80f, Pair(labels.ageLabel, if (patientAge != null && patientAge > 0) "$patientAge ${labels.yearsSuffix}" else "")),
                Triple(369f, 190f, Pair(labels.patientLabel, patientName))
            )

            cells.forEachIndexed { idx, (left, width, pair) ->
                if (idx > 0) {
                    canvas.drawLine(left, 128f, left, 166f, linePaint)
                }
                val textLeft = left + 6f
                val textWidth = width - 12f
                drawBoxedText(canvas, pair.first, textLeft, textWidth, 140f, tpStripLabel, Layout.Alignment.ALIGN_OPPOSITE, true)
                drawBoxedText(canvas, pair.second, textLeft, textWidth, 158f, tpStripValue, Layout.Alignment.ALIGN_OPPOSITE, true)
            }

            canvas.drawLine(36f, 166f, 559f, 166f, linePaint)
        }

        fun drawRxBlock() {
            drawBoxedText(canvas, "Rx", 509f, 50f, 196f, tpRxMarker, Layout.Alignment.ALIGN_OPPOSITE, true)
            drawBoxedText(canvas, labels.dispenseNote, 36f, 300f, 190f, tpDispenseNote, Layout.Alignment.ALIGN_OPPOSITE, true)
            canvas.drawLine(36f, 204f, 559f, 204f, linePaint)
        }

        fun drawTableHeader() {
            val columns = listOf(
                Pair(Pair(36f, 80f), labels.colDur),
                Pair(Pair(116f, 110f), labels.colFreq),
                Pair(Pair(226f, 85f), labels.colDose),
                Pair(Pair(311f, 232f), labels.colDrug),
                Pair(Pair(543f, 16f), labels.colNo)
            )

            columns.forEach { (box, h) ->
                val textLeft = box.first + 6f
                val textWidth = box.second - 12f
                val align = if (box.first == 543f) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_OPPOSITE
                drawBoxedText(canvas, h, textLeft, textWidth, 216f, tpTableHeader, align, true)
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
                drawBoxedText(canvas, bottomText, 36f, USABLE_WIDTH, 826f, tpBottomLine, Layout.Alignment.ALIGN_CENTER, true)
            }

            if (isLastPage) {
                canvas.drawLine(36f, 790f, 156f, 790f, linePaint)
                drawBoxedText(canvas, labels.signatureLabel, 36f, 120f, 782f, tpFooterLabel, Layout.Alignment.ALIGN_NORMAL, true)
                if (docNameFormatted.isNotBlank()) {
                    drawBoxedText(canvas, docNameFormatted, 36f, 160f, 802f, tpFooterDoc, Layout.Alignment.ALIGN_NORMAL, true)
                }

                canvas.drawCircle(497f, 782f, 32f, dashPaint)
                drawBoxedText(canvas, labels.stampLabel, 465f, 64f, 782f, tpFooterLabel, Layout.Alignment.ALIGN_CENTER, true)
            }
        }

        drawFirstPageHeader()
        drawPatientStrip()
        drawRxBlock()
        drawTableHeader()

        var currentY = 228f
        val rowHeight = 26f

        fun getDrugLines(name: String, boxWidth: Float): List<String> {
            val p = TextPaint(tpRowDrug)
            val layout = StaticLayout.Builder.obtain(name, 0, name.length, p, boxWidth.toInt())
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

        val tableCols = listOf(
            Pair(36f, 80f),   // duration
            Pair(116f, 110f), // frequency
            Pair(226f, 85f),  // dose
            Pair(311f, 232f), // name
            Pair(543f, 16f)   // number
        )

        fun drawRow(noStr: String, drugName: String, dose: String, freq: String, dur: String, isRuledOnly: Boolean) {
            val nameBox = tableCols[3]
            val nameTextWidth = nameBox.second - 12f
            val nameLines = if (!isRuledOnly) getDrugLines(drugName, nameTextWidth) else emptyList()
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
                    drawBoxedText(canvas, resolvedClinic, 300f, 259f, compY, tpCompClinic, Layout.Alignment.ALIGN_OPPOSITE, true)
                }
                if (docNameFormatted.isNotBlank()) {
                    drawBoxedText(canvas, docNameFormatted, 36f, 264f, compY, tpCompDoc, Layout.Alignment.ALIGN_NORMAL, true)
                }
                canvas.drawLine(36f, 44f, 559f, 44f, linePaint)

                val columns = listOf(
                    Pair(Pair(36f, 80f), labels.colDur),
                    Pair(Pair(116f, 110f), labels.colFreq),
                    Pair(Pair(226f, 85f), labels.colDose),
                    Pair(Pair(311f, 232f), labels.colDrug),
                    Pair(Pair(543f, 16f), labels.colNo)
                )
                columns.forEach { (box, h) ->
                    val textLeft = box.first + 6f
                    val textWidth = box.second - 12f
                    val align = if (box.first == 543f) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_OPPOSITE
                    drawBoxedText(canvas, h, textLeft, textWidth, 56f, tpTableHeader, align, true)
                }
                canvas.drawLine(36f, 62f, 559f, 62f, linePaint)
                currentY = 68f
            }

            val baselineY = currentY + 17f
            if (!isRuledOnly) {
                val cellValues = listOf(dur, freq, dose, drugName, noStr)
                tableCols.forEachIndexed { idx, (left, width) ->
                    val textLeft = left + 6f
                    val textWidth = width - 12f
                    val valStr = cellValues[idx]
                    when (idx) {
                        3 -> { // Name (wrapped)
                            var lineY = baselineY
                            nameLines.forEach { l ->
                                drawBoxedText(canvas, l, textLeft, textWidth, lineY, tpRowDrug, Layout.Alignment.ALIGN_OPPOSITE, true)
                                lineY += 13f
                            }
                        }
                        4 -> { // Number
                            drawBoxedText(canvas, valStr, textLeft, textWidth, baselineY, tpRowNo, Layout.Alignment.ALIGN_CENTER, true)
                        }
                        else -> { // Dur, freq, dose
                            drawBoxedText(canvas, valStr, textLeft, textWidth, baselineY, tpRowCell, Layout.Alignment.ALIGN_OPPOSITE, true)
                        }
                    }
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
            drawBoxedText(canvas, labels.notesLabel, 44f, 480f, 714f, tpNotesHeader, Layout.Alignment.ALIGN_NORMAL, true)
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
                drawBoxedText(canvas, lineText, 44f, 480f, noteY, tpNotesBody, Layout.Alignment.ALIGN_NORMAL, true)
                noteY += 14f
            }
        }

        drawFooter(true)

        pdfDocument.finishPage(page)
        return pdfDocument
    }
}
