package com.example.core

object UrduText {
    private val diacriticsRegex = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val multiSpaceRegex = Regex("\\s+")

    /**
     * Normalizes Urdu/Arabic text for reliable offline matching:
     * - Replaces U+200C (Zero-Width Non-Joiner) with space
     * - Removes Arabic diacritics/harakaat
     * - Unifies Arabic ي / ى -> Urdu ی and ك -> ک
     * - Unifies أ / إ / آ -> ا and ة -> ہ (for loose search matching)
     * - Collapses multiple spaces and lowercases Latin text
     */
    fun normalize(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return input
            .replace('\u200C', ' ')
            .replace('\u200D', ' ')
            .replace('\u00A0', ' ')
            .replace('\u064A', '\u06CC') // ي -> ی
            .replace('\u0649', '\u06CC') // ى -> ی
            .replace('\u0643', '\u06A9') // ك -> ک
            .replace('\u0629', '\u06C1') // ة -> ہ
            .replace('\u0623', '\u0627') // أ -> ا
            .replace('\u0625', '\u0627') // إ -> ا
            .replace('\u0622', '\u0627') // آ -> ا
            .replace(diacriticsRegex, "")
            .replace(multiSpaceRegex, " ")
            .trim()
            .lowercase()
    }

    fun matchesQuery(query: String, vararg candidates: String?): Boolean {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return true
        return candidates.any { candidate ->
            !candidate.isNullOrBlank() && normalize(candidate).contains(normQuery)
        }
    }

    fun isUrduScript(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF' }
    }
}
