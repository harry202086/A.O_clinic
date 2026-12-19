package com.aoclinic.system

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.aoclinic.domain.ProcedureDetails
import java.text.SimpleDateFormat
import java.util.*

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
    val isRtl: Boolean
)

data class PrescriptionPaginationResult(
    val totalPages: Int,
    val totalDrugsProcessed: Int
)

fun calculatePrescriptionPdfPagination(
    drugs: List<ProcedureDetails.PrescriptionDetails.DrugEntry>,
    notes: String
): PrescriptionPaginationResult {
    val validDrugs = drugs.filter { it.name.isNotBlank() }
    val pageCapacity = 22
    val totalPages = if (validDrugs.isEmpty()) 1 else maxOf(1, (validDrugs.size + pageCapacity - 1) / pageCapacity)
    return PrescriptionPaginationResult(
        totalPages = totalPages,
        totalDrugsProcessed = validDrugs.size
    )
}

class PrescriptionPdfWriter {
    companion object {
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 36f
        const val USABLE_WIDTH = PAGE_WIDTH - (2 * MARGIN)
        const val CONTENT_BOTTOM_LIMIT = 770f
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

    data class WrappedDrugRow(
        val noStr: String,
        val nameLines: List<String>,
        val doseLines: List<String>,
        val freqLines: List<String>,
        val durLines: List<String>,
        val maxLines: Int
    )

    fun generatePdf(
        details: ProcedureDetails.PrescriptionDetails,
        patientName: String,
        visitDateMillis: Long,
        clinicName: String?,
        doctorName: String?,
        labels: PrescriptionPdfLabels
    ): PdfDocument {
        val pdfDocument = PdfDocument()
        val paint = Paint().apply { typeface = Typeface.DEFAULT }

        val titlePaint = Paint(paint).apply {
            color = Color.parseColor("#0B132B")
            textSize = 16f
            isFakeBoldText = true
        }
        val subPaint = Paint(paint).apply {
            color = Color.parseColor("#334155")
            textSize = 11f
        }
        val headerPaint = Paint(paint).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10f
            isFakeBoldText = true
        }
        val rowPaint = Paint(paint).apply {
            color = Color.parseColor("#334155")
            textSize = 9.5f
        }
        val linePaint = Paint(paint).apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(visitDateMillis))
        val validDrugs = details.drugs.filter { it.name.isNotBlank() }
        val colWidths = listOf(35f, 178f, 95f, 115f, 100f)

        val wrappedRows = validDrugs.mapIndexed { index, drug ->
            val noStr = (index + 1).toString()
            val nameLines = wrapText(drug.name, colWidths[1] - 8f, rowPaint)
            val doseLines = wrapText(drug.dose, colWidths[2] - 8f, rowPaint)
            val freqLines = wrapText(drug.frequency, colWidths[3] - 8f, rowPaint)
            val durLines = wrapText(drug.duration, colWidths[4] - 8f, rowPaint)
            val maxL = maxOf(nameLines.size, doseLines.size, freqLines.size, durLines.size, 1)
            WrappedDrugRow(noStr, nameLines, doseLines, freqLines, durLines, maxL)
        }

        val notesLines = if (details.notes.isNotBlank()) {
            wrapText(details.notes.trim(), USABLE_WIDTH - 16f, rowPaint)
        } else {
            emptyList()
        }

        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        fun drawPageHeader(isFirstPage: Boolean) {
            var y = MARGIN + 20f
            val resolvedClinic = if (!clinicName.isNullOrBlank()) clinicName else labels.defaultClinic
            val leftText = if (labels.isRtl) labels.title else resolvedClinic
            val rightText = if (labels.isRtl) resolvedClinic else "${labels.title} • $dateStr"

            val leftAlign = if (labels.isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val rightAlign = if (labels.isRtl) Paint.Align.LEFT else Paint.Align.RIGHT
            val leftX = if (labels.isRtl) PAGE_WIDTH - MARGIN else MARGIN
            val rightX = if (labels.isRtl) MARGIN else PAGE_WIDTH - MARGIN

            val pLeft = Paint(titlePaint).apply { textAlign = leftAlign }
            val pRight = Paint(titlePaint).apply { textAlign = rightAlign; textSize = 13f }

            canvas.drawText(leftText, leftX, y, pLeft)
            canvas.drawText(rightText, rightX, y, pRight)
            y += 24f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 20f

            if (isFirstPage) {
                val pSub = Paint(subPaint).apply { textAlign = leftAlign }
                val pSubRight = Paint(subPaint).apply { textAlign = rightAlign }
                val patientText = "${labels.patientLabel} $patientName"
                val visitText = "${labels.visitDateLabel} $dateStr"

                canvas.drawText(patientText, leftX, y, pSub)
                canvas.drawText(visitText, rightX, y, pSubRight)
                y += 24f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 20f
            }
        }

        fun drawTableHeaders(y: Float) {
            val headers = if (labels.isRtl) {
                listOf(labels.colDur, labels.colFreq, labels.colDose, labels.colDrug, labels.colNo)
            } else {
                listOf(labels.colNo, labels.colDrug, labels.colDose, labels.colFreq, labels.colDur)
            }

            var currentX = if (labels.isRtl) PAGE_WIDTH - MARGIN else MARGIN
            headers.forEachIndexed { idx, h ->
                val w = colWidths[if (labels.isRtl) 4 - idx else idx]
                val align = if (labels.isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
                val textX = if (labels.isRtl) currentX - 2f else currentX + 2f
                val p = Paint(headerPaint).apply { textAlign = align }
                canvas.drawText(h, textX, y, p)
                currentX = if (labels.isRtl) currentX - w else currentX + w
            }
        }

        var yPos = MARGIN + 20f
        drawPageHeader(true)
        yPos = MARGIN + 20f + 24f + 20f + 24f + 20f + 20f
        drawTableHeaders(yPos)
        yPos += 8f
        canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
        yPos += 16f

        val rowHeightBase = 14f

        wrappedRows.forEach { row ->
            val neededHeight = row.maxLines * rowHeightBase + 6f
            if (yPos + neededHeight > CONTENT_BOTTOM_LIMIT) {
                pdfDocument.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                yPos = MARGIN + 20f
                drawPageHeader(false)
                yPos = MARGIN + 20f + 24f + 20f + 20f
                drawTableHeaders(yPos)
                yPos += 8f
                canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
                yPos += 16f
            }

            val cells = if (labels.isRtl) {
                listOf(row.durLines, row.freqLines, row.doseLines, row.nameLines, listOf(row.noStr))
            } else {
                listOf(listOf(row.noStr), row.nameLines, row.doseLines, row.freqLines, row.durLines)
            }

            var currentX = if (labels.isRtl) PAGE_WIDTH - MARGIN else MARGIN
            val startY = yPos

            cells.forEachIndexed { idx, lines ->
                val w = colWidths[if (labels.isRtl) 4 - idx else idx]
                val align = if (labels.isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
                val textX = if (labels.isRtl) currentX - 2f else currentX + 2f
                var lineY = startY
                lines.forEach { line ->
                    val p = Paint(rowPaint).apply { textAlign = align }
                    canvas.drawText(line, textX, lineY, p)
                    lineY += rowHeightBase
                }
                currentX = if (labels.isRtl) currentX - w else currentX + w
            }

            yPos = startY + (row.maxLines * rowHeightBase) + 4f
            canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, Paint(linePaint).apply { strokeWidth = 0.5f })
            yPos += 12f
        }

        if (notesLines.isNotEmpty()) {
            val notesHeaderHeight = 24f
            val notesContentHeight = notesLines.size * 14f + 10f
            if (yPos + notesHeaderHeight + notesContentHeight > CONTENT_BOTTOM_LIMIT) {
                pdfDocument.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                yPos = MARGIN + 20f
                drawPageHeader(false)
            }

            yPos += 10f
            canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
            yPos += 16f
            val align = if (labels.isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val textX = if (labels.isRtl) PAGE_WIDTH - MARGIN else MARGIN
            val pNotesHead = Paint(headerPaint).apply { textAlign = align }
            canvas.drawText(labels.notesLabel, textX, yPos, pNotesHead)
            yPos += 16f

            notesLines.forEach { line ->
                if (yPos > CONTENT_BOTTOM_LIMIT) {
                    pdfDocument.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    yPos = MARGIN + 20f
                    drawPageHeader(false)
                }
                val pNotes = Paint(rowPaint).apply { textAlign = align }
                canvas.drawText(line, textX, yPos, pNotes)
                yPos += 14f
            }
        }

        if (!doctorName.isNullOrBlank()) {
            val footerY = PAGE_HEIGHT - 36f
            val docText = "${labels.doctorLabel} $doctorName"
            val align = if (labels.isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val docX = if (labels.isRtl) PAGE_WIDTH - MARGIN else MARGIN
            val pDoc = Paint(subPaint).apply { textAlign = align }
            canvas.drawText(docText, docX, footerY, pDoc)
        }

        pdfDocument.finishPage(page)
        return pdfDocument
    }
}
