package com.example.core

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.example.data.CaseWithDetails
import java.util.Locale

data class ParsedCategory(
    val raw: String,
    val mainEn: String,
    val subEn: String,
    val mainUr: String,
    val subUr: String,
) {
    val hasCategory: Boolean get() = mainEn.isNotBlank()
    val hasSubCategory: Boolean get() = subEn.isNotBlank()

    fun displayEn(): String = when {
        mainEn.isBlank() -> ""
        subEn.isBlank() -> mainEn
        else -> "$mainEn · $subEn"
    }

    fun displayUr(): String = when {
        mainUr.isBlank() && subUr.isBlank() -> displayEn()
        subUr.isBlank() -> mainUr
        mainUr.isBlank() -> subUr
        else -> "$mainUr · $subUr"
    }

    fun shortLabel(isUrdu: Boolean): String = if (isUrdu) {
        subUr.ifBlank { mainUr.ifBlank { displayEn() } }
    } else {
        subEn.ifBlank { mainEn }
    }
}

/**
 * Pakistan District Judiciary (Punjab / dsj.punjab.gov.pk) taxonomy & Urdu equivalents.
 * Built directly from real dsj.punjab.gov.pk case-detail HTML and cause-list categories.
 */
object CourtTaxonomy {

    private val mainCategoryUrduMap = mapOf(
        "narcotics cases (s)" to "منشیات مقدمات",
        "narcotics cases" to "منشیات مقدمات",
        "civil appeal" to "اپیل دیوانی",
        "family appeal" to "اپیل فیملی",
        "criminal appeal" to "اپیل فوجداری",
        "criminal revision" to "نگرانی فوجداری",
        "civil revision" to "نگرانی دیوانی",
        "other cases (s)" to "متفرق مقدمات",
        "other cases" to "متفرق مقدمات",
        "regular civil suit" to "دعویٰ دیوانی",
        "civil suit" to "دعویٰ دیوانی",
        "family suit" to "فیملی مقدمہ",
        "rent case" to "مقدمہ کرایہ داری",
        "rent cases" to "مقدمات کرایہ داری",
        "bail petition" to "درخواست ضمانت",
        "bail application" to "درخواست ضمانت",
        "bail cases" to "ضمانت مقدمات",
        "murder trial" to "قتل مقدمہ",
        "sessions trial" to "سیشن ٹرائل",
        "sessions cases" to "سیشن مقدمات",
        "execution petition" to "درخواست اجراء",
        "guardianship" to "سرپرستی مقدمہ",
        "succession" to "جانشینی سرٹیفکیٹ",
        "habeas corpus" to "حبس بے جا",
        "consolidation" to "درخواست ہائے یکجائی سول",
        "transfer" to "درخواست ہائے منتقلی سول",
        "waqf" to "مقدمات بابت وقف",
        "misc" to "متفرق درخواست",
    )

    private val subCategoryUrduMap = mapOf(
        "family appeal" to "اپیل فیملی",
        "misc criminal" to "متفرق فوجداری",
        "misc civil" to "متفرق سول",
        "suit for declaration" to "دعویٰ استقرار حق",
        "suit for possession" to "دعویٰ قبضہ",
        "suit for injunction" to "دعویٰ حکم امتناعی",
        "suit for recovery" to "دعویٰ ریکوری / وصولی",
        "suit for specific performance" to "دعویٰ تعمیل مختص",
        "suit for partition" to "دعویٰ تقسیم",
        "suit for dissolution of marriage" to "دعویٰ تنسیخ نکاح",
        "maintenance" to "دعویٰ نان و نفقہ",
        "dower" to "دعویٰ حق مہر",
        "dowry" to "دعویٰ جہیز",
        "custody of minor" to "حوالگی بچہ",
        "pre-arrest bail" to "ضمانت قبل از گرفتاری",
        "post-arrest bail" to "ضمانت بعد از گرفتاری",
        "bail cancellation" to "منسوخی ضمانت",
        "superdari" to "سپرداری",
        "final order" to "برخلاف حکم آخیر",
        "interim order" to "برخلاف حکم درمیانی",
        "consolidation" to "یکجائی سول",
        "transfer application" to "منتقلی مقدمہ",
        "waqf" to "بابت وقف",
        "22-a" to "درخواست 22-A",
        "22-b" to "درخواست 22-B",
        "491" to "درخواست 491 (حبس بے جا)",
        "revision" to "نگرانی",
        "appeal" to "اپیل",
    )

    private val stageUrduRules = listOf(
        "framing of charge" to "فرد جرم",
        "distribution of copies" to "تقسیم نقول",
        "further proceedings & appropriate order" to "مزید کاروائی برائے مناسب حکم",
        "further proceedings" to "مزید کاروائی",
        "appropriate order" to "مناسب حکم",
        "requisitioning complete challan" to "طلبی چالان مکمل",
        "complete challan" to "چالان مکمل",
        "challan" to "طلبی چالان",
        "argument" to "برائے بحث",
        "final argument" to "حتمی بحث",
        "notice" to "نوٹس",
        "summon" to "سمن",
        "proclamation" to "اشتہار",
        "warrant" to "وارنٹ",
        "comments/report" to "جواب / رپورٹ",
        "report" to "رپورٹ",
        "comments" to "جواب / تبصرہ",
        "written statement" to "جواب دعویٰ",
        "evidence" to "برائے شہادت",
        "cross examination" to "جرح",
        "342" to "بیان ملزم زیر دفعہ 342",
        "statement of accused" to "بیان ملزم",
        "compromise" to "راضی نامہ",
        "issues" to "تنقیحات",
        "record" to "طلبی ریکارڈ",
        "order" to "برائے حکم",
        "judgment" to "برائے فیصلہ",
        "announcement" to "اعلان فیصلہ",
        "transfer" to "ٹرانسفر",
        "consign" to "داخل دفتر",
        "disposed" to "فیصلہ شدہ",
        "dismissed" to "خارج شدہ",
        "accepted" to "منظور شدہ",
        "appearance" to "حاضری",
        "hearing" to "سماعت",
        "execution" to "کاروائی اجراء",
        "objection" to "اعتراضات",
        "amendment" to "ترمیم",
    )

    fun parseCategory(raw: String): ParsedCategory {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) {
            return ParsedCategory("", "", "", "", "")
        }
        val parts = cleaned.split("/", limit = 2).map { it.trim() }
        val mainEn = parts.getOrElse(0) { "" }
        val subEn = parts.getOrElse(1) { "" }
        val mainUr = matchUrduCategory(mainEn, mainCategoryUrduMap)
        val subUr = if (subEn.isNotBlank()) {
            matchUrduCategory(subEn, subCategoryUrduMap).ifBlank {
                matchUrduCategory(subEn, mainCategoryUrduMap)
            }
        } else {
            ""
        }
        return ParsedCategory(
            raw = cleaned,
            mainEn = mainEn,
            subEn = subEn,
            mainUr = mainUr,
            subUr = subUr,
        )
    }

    private fun matchUrduCategory(english: String, dict: Map<String, String>): String {
        val key = english.trim().lowercase(Locale.US)
        if (key.isEmpty()) return ""
        dict[key]?.let { return it }
        // Substring fallback matching longest keyword first
        return dict.entries
            .sortedByDescending { it.key.length }
            .firstOrNull { (k, _) -> key.contains(k) }
            ?.value
            .orEmpty()
    }

    fun stageUrdu(stageEn: String): String {
        val key = stageEn.trim().lowercase(Locale.US)
        if (key.isEmpty()) return ""
        return stageUrduRules
            .firstOrNull { (token, _) -> key.contains(token) }
            ?.second
            .orEmpty()
    }

    fun disposalTypeUrdu(typeEn: String): String {
        val key = typeEn.trim().lowercase(Locale.US)
        return when {
            key.isEmpty() -> ""
            key.contains("non prosecution") -> "عدم پیروی میں خارج"
            key.contains("accepted") || key.contains("allowed") -> "منظور شدہ"
            key.contains("dismissed") -> "خارج شدہ"
            key.contains("disposed") -> "فیصلہ شدہ"
            key.contains("withdrawn") -> "واپس لیا گیا"
            key.contains("compromise") -> "راضی نامہ کی بناء پر"
            key.contains("decreed") -> "ڈگری شدہ"
            key.contains("acquitted") -> "بری"
            key.contains("convicted") -> "سزا یافتہ"
            key.contains("transferred") -> "منتقل شدہ"
            else -> ""
        }
    }

    /**
     * Zero-permission Android Calendar insert intent pre-filled with hearing details.
     */
    fun buildCalendarIntent(
        item: CaseWithDetails,
        todayIso: String = CourtDate.todayIso(),
        hearingHour24: Int = 9,
    ): Intent? {
        val c = item.caseEntity
        val dateIso = item.effectiveNextDate(todayIso) ?: return null
        val startMillis = CourtDate.epochAtLocalTime(dateIso, hearingHour24.coerceIn(7, 17), 0)
        val endMillis = startMillis + 60L * 60L * 1000L

        val parsedCat = parseCategory(c.category)
        val stageUr = stageUrdu(c.stage)
        val descLines = buildList {
            if (c.titleUr.isNotBlank()) add(c.titleUr)
            add("Case No: ${c.caseNo} (${c.districtName})")
            if (parsedCat.hasCategory) {
                val catUr = parsedCat.displayUr()
                add("Category: ${parsedCat.displayEn()}${if (catUr.isNotBlank() && catUr != parsedCat.displayEn()) " ($catUr)" else ""}")
            }
            if (c.stage.isNotBlank()) {
                add("Stage: ${c.stage}${if (stageUr.isNotBlank()) " — $stageUr" else ""}")
            }
            if (c.firNo.isNotBlank()) {
                add("FIR: ${c.firNo}/${c.firYear} • PS ${c.policeStation}${if (c.offence.isNotBlank()) " • ${c.offence}" else ""}")
            }
            if (c.causeListSerialNo != null) {
                add("Cause List Serial #: ${c.causeListSerialNo}")
            }
            if (c.clientName.isNotBlank()) {
                add("Client: ${c.clientName}${if (c.clientPhone.isNotBlank()) " (${c.clientPhone})" else ""}")
            }
            add("Managed by ChamberBook — confirm date with court.")
        }

        val location = listOfNotNull(
            c.judgeName.takeIf { it.isNotBlank() },
            c.districtName.takeIf { it.isNotBlank() }?.let { "District Courts $it" },
        ).distinct().joinToString(", ")

        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "⚖️ ${c.titleEn} (#${c.caseNo})")
            putExtra(CalendarContract.Events.DESCRIPTION, descLines.joinToString("\n"))
            putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
    }

    fun launchCalendarInsert(
        context: Context,
        item: CaseWithDetails,
        todayIso: String = CourtDate.todayIso(),
        hearingHour24: Int = 9,
    ): Boolean {
        val intent = buildCalendarIntent(item, todayIso, hearingHour24) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
