package com.aoclinic.domain.workspace

object OptionPickerSelection {
    fun resolve(input: String, options: List<Pair<String, String>>, rejectedWords: List<String>): String? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        if (rejectedWords.any { it.equals(trimmed, true) }) return null
        val otherCode = options.find { it.first.equals("OTHER", true) || it.second.equals("OTHER", true) }?.first
        val matched = options.find { it.first.equals(trimmed, true) } ?: options.find { it.second.equals(trimmed, true) }
        val resolvedCode = matched?.first ?: trimmed
        if (otherCode != null && resolvedCode.equals(otherCode, true)) return null
        if (trimmed.equals("OTHER", true)) return null
        return resolvedCode
    }
}
