package com.aoclinic.system

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.aoclinic.data.db.ClinicSettingsEntity
import java.text.SimpleDateFormat
import java.util.*

class PdfCanvasRenderer {

    companion object {
        const val PAGE_WIDTH = 595
        const val PAGE_HEIGHT = 842
        const val MARGIN = 36f
        const val USABLE_WIDTH = PAGE_WIDTH - (2 * MARGIN)
        const val CONTENT_BOTTOM_LIMIT = 770f
    }

    data class TableColumn(val title: String, val width: Float)

    data class DocumentSection(
        val title: String,
        val lines: List<String>
    )

    fun renderComplexReport(
        title: String,
        subtitle: String,
        settings: ClinicSettingsEntity?,
        userName: String,
        sections: List<DocumentSection>,
        headers: List<TableColumn>,
        rows: List<List<String>>
    ): PdfDocument {
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()

        var pageNum = 1
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B132B")
            textSize = 16f
            isFakeBoldText = true
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
        }
        val sectionTitlePaint = Paint().apply {
            color = Color.parseColor("#0284C7")
            textSize = 11f
            isFakeBoldText = true
        }
        val textPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 9f
        }
        val headerPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 9f
            isFakeBoldText = true
        }
        val rowPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 8.5f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }

        var yPos = MARGIN + 15f

        fun drawHeaderBlock() {
            canvas.drawText(settings?.clinicName ?: "A.O Clinic Dental Center", MARGIN, yPos, titlePaint)
            yPos += 14f
            val clinicDetails = listOfNotNull(
                settings?.address,
                settings?.phone,
                settings?.email
            ).joinToString(" • ")
            if (clinicDetails.isNotBlank()) {
                canvas.drawText(clinicDetails, MARGIN, yPos, subPaint)
                yPos += 12f
            }
            canvas.drawText(title, MARGIN, yPos, titlePaint.let { Paint(it).apply { textSize = 13f } })
            yPos += 12f
            canvas.drawText(subtitle, MARGIN, yPos, subPaint)
            yPos += 12f
            canvas.drawText("Generated: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH).format(Date())} by $userName", MARGIN, yPos, subPaint)
            yPos += 18f
            canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
            yPos += 16f
        }

        fun startNewPage() {
            drawFooter(canvas, pageNum, userName)
            pdfDocument.finishPage(page)
            pageNum++
            val newPageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = pdfDocument.startPage(newPageInfo)
            canvas = page.canvas
            yPos = MARGIN + 15f
        }

        drawHeaderBlock()

        // Draw sections
        sections.forEach { sec ->
            if (yPos > CONTENT_BOTTOM_LIMIT - 40f) {
                startNewPage()
            }
            canvas.drawText(sec.title.uppercase(), MARGIN, yPos, sectionTitlePaint)
            yPos += 14f

            sec.lines.forEach { line ->
                if (yPos > CONTENT_BOTTOM_LIMIT) {
                    startNewPage()
                }
                canvas.drawText(line, MARGIN + 8f, yPos, textPaint)
                yPos += 12f
            }
            yPos += 8f
        }

        if (headers.isNotEmpty() && rows.isNotEmpty()) {
            if (yPos > CONTENT_BOTTOM_LIMIT - 50f) {
                startNewPage()
            }

            fun drawTableHeaders() {
                var xPos = MARGIN
                headers.forEach { col ->
                    canvas.drawText(col.title, xPos, yPos, headerPaint)
                    xPos += col.width
                }
                yPos += 6f
                canvas.drawLine(MARGIN, yPos, PAGE_WIDTH - MARGIN, yPos, linePaint)
                yPos += 14f
            }

            drawTableHeaders()

            rows.forEach { row ->
                if (yPos > CONTENT_BOTTOM_LIMIT) {
                    startNewPage()
                    drawTableHeaders()
                }

                var xPos = MARGIN
                row.forEachIndexed { index, cell ->
                    val colWidth = if (index < headers.size) headers[index].width else 100f
                    val truncated = if (rowPaint.measureText(cell) > colWidth) {
                        cell.take(35) + ".."
                    } else {
                        cell
                    }
                    canvas.drawText(truncated, xPos, yPos, rowPaint)
                    xPos += colWidth
                }
                yPos += 16f
            }
        }

        drawFooter(canvas, pageNum, userName)
        pdfDocument.finishPage(page)
        return pdfDocument
    }

    fun renderSimpleReport(
        title: String,
        subtitle: String,
        settings: ClinicSettingsEntity?,
        userName: String,
        headers: List<TableColumn>,
        rows: List<List<String>>
    ): PdfDocument {
        return renderComplexReport(title, subtitle, settings, userName, emptyList(), headers, rows)
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, userName: String) {
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
        }
        val footerY = 815f
        canvas.drawText("Page $pageNum • Generated by A.O Clinic System • Exported by $userName", MARGIN, footerY, footerPaint)
    }
}
