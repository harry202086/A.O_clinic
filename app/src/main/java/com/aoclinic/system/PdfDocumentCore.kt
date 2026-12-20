package com.aoclinic.system

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils

const val PAGE_WIDTH = 595
const val PAGE_HEIGHT = 842
const val MARGIN = 36f
const val USABLE_WIDTH = PAGE_WIDTH - (2 * MARGIN) // 523f

const val ACCENT = 0xFF16A085.toInt()
const val INK = 0xFF111827.toInt()
const val MUTED = 0xFF6B7280.toInt()
const val HAIRLINE = 0xFFE5E7EB.toInt()

fun textPaint(size: Float, bold: Boolean = false, color: Int = INK): TextPaint {
    return TextPaint().apply {
        this.textSize = size
        this.isFakeBoldText = bold
        this.color = color
        this.isAntiAlias = true
    }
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

fun drawBoxedText(
    canvas: Canvas,
    text: String,
    boxLeft: Float,
    boxWidth: Float,
    baselineY: Float,
    paint: TextPaint,
    align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    singleLine: Boolean = false
) {
    if (text.isEmpty()) return
    val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, boxWidth.toInt())
        .setAlignment(align)
        .setTextDirection(TextDirectionHeuristics.LTR)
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
