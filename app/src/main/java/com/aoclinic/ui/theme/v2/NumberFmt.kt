package com.aoclinic.ui.theme.v2

private fun toArabicDigitsAndPunctuation(s: String): String {
    val sb = StringBuilder()
    for (ch in s) {
        when (ch) {
            in '0'..'9' -> sb.append((ch.code - '0'.code + 0x0660).toChar())
            ',' -> sb.append('٬')
            '.' -> sb.append('٫')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun formatMoney(v: Long, arabic: Boolean): String {
    val formatted = String.format(java.util.Locale.US, "%,d", v)
    return if (arabic) toArabicDigitsAndPunctuation(formatted) else formatted
}

fun formatCount(v: Int, arabic: Boolean): String {
    val formatted = v.toString()
    return if (arabic) toArabicDigitsAndPunctuation(formatted) else formatted
}

fun normalizeDigits(s: String): String {
    val sb = StringBuilder()
    for (ch in s) {
        when (ch) {
            in '٠'..'٩' -> sb.append((ch.code - '٠'.code + '0'.code).toChar())
            in '۰'..'۹' -> sb.append((ch.code - '۰'.code + '0'.code).toChar())
            '٬', ',' -> { /* removed */ }
            '٫' -> sb.append('.')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun parseWholeAmount(s: String): Long? {
    val normalized = normalizeDigits(s)
    if (normalized.isEmpty()) return null
    return if (normalized.all { it in '0'..'9' }) normalized.toLongOrNull() else null
}
