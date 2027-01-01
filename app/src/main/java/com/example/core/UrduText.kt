package com.example.core

object UrduText {
    private val diacriticsRegex = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val multiSpaceRegex = Regex("\\s+")
    private val sectionPunctRegex = Regex("[()\\[\\]{}_.,:;\\-–—]+")
    private val slashAroundDigitsRegex = Regex("\\s*/\\s*")

    /**
     * Bidirectional alias clusters covering English, Roman-Urdu, Urdu script,
     * Punjab police station spelling variants, and common offence sections.
     */
    private val aliasGroups: List<Set<String>> = listOf(
        setOf("bail", "zamanat", "ضمانت", "post arrest", "pre arrest", "bail petition"),
        setOf("narcotics", "cnsa", "manshiyat", "منشیات", "9c", "9(1)3c", "9 1 3c", "913c", "charas", "heroin"),
        setOf("murder", "qatl", "302", "قتل", "302 ppc", "qatal"),
        setOf("cheque", "check", "489f", "489 f", "489-f", "dishonour", "چیک"),
        setOf("ppc", "section", "sec", "offence", "offense", "دفعہ", "جرم"),
        setOf("fir", "f.i.r", "ایف ائی ار", "ایف آئی آر", "مقدمہ", "thana", "ps", "police station", "تھانہ"),
        setOf("charge", "framing of charge", "fard", "fard e jurm", "fard jurm", "فرد جرم"),
        setOf("evidence", "shahadat", "gawahi", "شہادت", "گواہی", "prosecution evidence", "pe", "de"),
        setOf("argument", "arguments", "bahas", "بحث", "behs"),
        setOf("disposed", "disposed off", "decided", "faisla", "فیصلہ", "dismissed", "accepted", "خارج", "منظور"),
        setOf("family", "khula", "talaq", "nikah", "maintenance", "nan nafqa", "nafaq", "dower", "haq mehar", "فیملی", "خلع", "طلاق", "نان نفقہ", "نکاح"),
        setOf("civil", "diwani", "دیوانی", "civil suit"),
        setOf("declaration", "isteqrar", "استقرار", "isteqrar e haq", "suit for declaration"),
        setOf("injunction", "stay", "hukm imtinai", "حکم امتناعی"),
        setOf("recovery", "wasooli", "وصولی"),
        setOf("notice", "نوٹس"),
        setOf("summon", "summons", "سمن", "talbi", "طلبی"),
        setOf("proclamation", "ishtihar", "اشتہار", "87/88"),
        setOf("challan", "چالان", "report u/s 173"),
        setOf("transfer", "entrustment", "ٹرانسفر", "منتقلی"),
        setOf("appeal", "اپیل"),
        setOf("revision", "نگرانی", "nigraani"),
        setOf("criminal", "fojdari", "فوجداری", "misc criminal"),
        setOf("gujar khan", "gujjar khan", "گوجرخان", "گوجر خان"),
        setOf("rawalpindi", "pindi", "راولپنڈی"),
        setOf("lahore", "لاہور"),
    )

    private val aliasLookup: Map<String, Set<String>> by lazy {
        val map = mutableMapOf<String, MutableSet<String>>()
        for (group in aliasGroups) {
            val normalizedGroup = group.map { normalize(it) }.filter { it.isNotEmpty() }.toSet()
            for (term in normalizedGroup) {
                map.getOrPut(term) { mutableSetOf() }.addAll(normalizedGroup)
            }
        }
        map
    }

    /**
     * Normalizes Urdu/Arabic/English text for reliable offline matching:
     * - Replaces U+200C/U+200D/NBSP with space
     * - Removes Arabic diacritics/harakaat
     * - Unifies Arabic ي / ى -> Urdu ی, ك -> ک, أ / إ / آ -> ا, ة -> ہ
     * - Normalizes common Punjab spelling variants (e.g. "gujjar" -> "gujar")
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
            .replace(slashAroundDigitsRegex, "/")
            .replace(multiSpaceRegex, " ")
            .trim()
            .lowercase()
            .replace("gujjar", "gujar")
            .replace("offense", "offence")
    }

    /** Extra aggressive normalization stripping offence-section punctuation like 9(1)3C -> 913c */
    private fun compactToken(input: String): String {
        return input
            .replace(sectionPunctRegex, "")
            .replace("/", "")
            .replace(" ", "")
    }

    private fun expandAliases(normTerm: String): Set<String> {
        val result = mutableSetOf(normTerm)
        aliasLookup[normTerm]?.let { result.addAll(it) }
        val compact = compactToken(normTerm)
        if (compact.isNotEmpty() && compact != normTerm) {
            result.add(compact)
            aliasLookup[compact]?.let { result.addAll(it) }
        }
        return result
    }

    /**
     * Multi-token Urdu/Roman-Urdu/English/FIR/Offence matcher.
     * Supports:
     * - Full phrase match (including legal aliases like "zamanat" <-> "bail" <-> "ضمانت")
     * - Combined tokens across fields (e.g. "968/2026 gujar", "cnsa gujjar", "fard jurm")
     * - Compact offence section tokens (e.g. "9(1)3c", "9-1-3c", "913c", "489f")
     */
    fun matchesQuery(query: String, vararg candidates: String?): Boolean {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return true

        val normCandidates = candidates.mapNotNull { candidate ->
            val n = normalize(candidate)
            if (n.isEmpty()) null else n
        }
        if (normCandidates.isEmpty()) return false

        val haystack = normCandidates.joinToString(" | ")
        val compactHaystack = normCandidates.joinToString(" ") { compactToken(it) }

        // 1. Direct phrase match or whole-query alias match
        val phraseTerms = expandAliases(normQuery)
        if (phraseTerms.any { term ->
                haystack.contains(term) || (compactToken(term).length >= 2 && compactHaystack.contains(compactToken(term)))
            }
        ) {
            return true
        }

        // 2. Multi-token AND match across fields (supports "968/2026 gujar khan", "302 ppc", "fard jurm")
        val phraseCanonicalized = normQuery
            .replace("fard e jurm", "framing of charge")
            .replace("fard jurm", "framing of charge")
            .replace("nan nafqa", "maintenance")
            .replace("haq mehar", "dower")
            .replace("hukm imtinai", "injunction")
            .replace("isteqrar e haq", "declaration")
            .replace("gujar khan", "gujar_khan")
            .replace("police station", "police_station")
        val tokens = phraseCanonicalized
            .replace(sectionPunctRegex, " ")
            .replace("/", " ")
            .split(multiSpaceRegex)
            .filter { it.isNotBlank() }
            .map { it.replace('_', ' ') }

        if (tokens.size <= 1) return false

        return tokens.all { tok ->
            // Ignore tiny filler connector words when matching multi-word Roman-Urdu phrases
            if (tok == "e" || tok == "of" || tok == "u" || tok == "s" || tok == "vs") return@all true
            val alts = expandAliases(tok)
            alts.any { alt ->
                val compactAlt = compactToken(alt)
                haystack.contains(alt) || (compactAlt.length >= 2 && compactHaystack.contains(compactAlt))
            }
        }
    }

    fun isUrduScript(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\uFB50'..'\uFDFF' || ch in '\uFE70'..'\uFEFF' }
    }
}
