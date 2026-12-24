package com.aoclinic.domain.workspace

object OptionPickerSelection {
    fun resolve(input: String, options: List<Pair<String, String>>, rejectedWords: List<String>): String? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        if (rejectedWords.any { it.equals(trimmed, true) }) return null
        options.find { it.first.equals(trimmed, true) }?.let { return it.first }
        options.find { it.second.equals(trimmed, true) }?.let { return it.first }
        return trimmed
    }
}
