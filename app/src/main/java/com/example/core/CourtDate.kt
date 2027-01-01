package com.example.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object CourtDate {
    val PK_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Karachi")

    private val isoRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val dmyDashRegex = Regex("(\\d{1,2})-(\\d{1,2})-(\\d{4})")
    private val dmyDotRegex = Regex("(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})")
    private val dmySlashRegex = Regex("(\\d{1,2})/(\\d{1,2})/(\\d{4})")

    private val monthShort = arrayOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
    )
    private val monthShortTitle = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    private val monthFull = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val monthUrdu = arrayOf(
        "جنوری", "فروری", "مارچ", "اپریل", "مئی", "جون",
        "جولائی", "اگست", "ستمبر", "اکتوبر", "نومبر", "دسمبر",
    )
    private val dayShort = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val dayShortUpper = arrayOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT")
    private val dayUrdu = arrayOf("اتوار", "پیر", "منگل", "بدھ", "جمعرات", "جمعہ", "ہفتہ")

    fun todayIso(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(PK_TIMEZONE)
        cal.timeInMillis = nowMillis
        return formatIso(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    fun addDays(iso: String, days: Int): String {
        val cal = toCalendar(iso) ?: return iso
        cal.add(Calendar.DAY_OF_MONTH, days)
        return formatIso(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    fun formatIso(year: Int, month1Based: Int, day: Int): String {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, day)
    }

    /** Parse DD-MM-YYYY, DD.MM.YYYY, DD/MM/YYYY, or YYYY-MM-DD into ISO YYYY-MM-DD */
    fun parseToIso(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (isoRegex.matches(text)) return text

        dmyDashRegex.find(text)?.let {
            val d = it.groupValues[1].toIntOrNull() ?: return null
            val m = it.groupValues[2].toIntOrNull() ?: return null
            val y = it.groupValues[3].toIntOrNull() ?: return null
            if (isValid(y, m, d)) return formatIso(y, m, d)
        }
        dmyDotRegex.find(text)?.let {
            val d = it.groupValues[1].toIntOrNull() ?: return null
            val m = it.groupValues[2].toIntOrNull() ?: return null
            val y = it.groupValues[3].toIntOrNull() ?: return null
            if (isValid(y, m, d)) return formatIso(y, m, d)
        }
        dmySlashRegex.find(text)?.let {
            val d = it.groupValues[1].toIntOrNull() ?: return null
            val m = it.groupValues[2].toIntOrNull() ?: return null
            val y = it.groupValues[3].toIntOrNull() ?: return null
            if (isValid(y, m, d)) return formatIso(y, m, d)
        }
        return null
    }

    fun toDsjQueryDate(iso: String): String {
        val parts = parseParts(iso) ?: return iso
        return String.format(Locale.US, "%02d-%02d-%04d", parts.day, parts.month, parts.year)
    }

    fun toDisplayShortDate(iso: String): String {
        val parts = parseParts(iso) ?: return iso
        return String.format(Locale.US, "%02d-%02d-%02d", parts.day, parts.month, parts.year % 100)
    }

    fun toDisplayDmy(iso: String): String {
        val parts = parseParts(iso) ?: return iso
        return String.format(Locale.US, "%02d-%02d-%04d", parts.day, parts.month, parts.year)
    }

    fun dayNumber(iso: String): String = parseParts(iso)?.day?.toString() ?: "--"

    fun monthAbbrevUpper(iso: String): String {
        val parts = parseParts(iso) ?: return "---"
        return monthShort.getOrElse(parts.month - 1) { "---" }
    }

    fun dayOfWeekHeader(iso: String, isUrdu: Boolean): String {
        val cal = toCalendar(iso) ?: return iso
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val m = cal.get(Calendar.MONTH)
        return if (isUrdu) {
            "${dayUrdu.getOrElse(dow) { "" }}، $d ${monthShortTitle.getOrElse(m) { "" }}"
        } else {
            "${dayShortUpper.getOrElse(dow) { "" }} $d ${monthShort.getOrElse(m) { "" }}"
        }
    }

    fun formatFriendlyDate(iso: String, includeYear: Boolean = true, isUrdu: Boolean = false): String {
        val cal = toCalendar(iso) ?: return iso
        val dow = cal.get(Calendar.DAY_OF_WEEK) - 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val m = cal.get(Calendar.MONTH)
        val y = cal.get(Calendar.YEAR)
        return if (isUrdu) {
            if (includeYear) "${dayUrdu.getOrElse(dow) { "" }}، $d ${monthShortTitle.getOrElse(m) { "" }} $y"
            else "${dayUrdu.getOrElse(dow) { "" }}، $d ${monthShortTitle.getOrElse(m) { "" }}"
        } else {
            if (includeYear) "${dayShort.getOrElse(dow) { "" }} $d ${monthShortTitle.getOrElse(m) { "" }} $y"
            else "${dayShort.getOrElse(dow) { "" }} $d ${monthShortTitle.getOrElse(m) { "" }}"
        }
    }

    fun formatDayMonth(iso: String): String {
        val parts = parseParts(iso) ?: return iso
        return "${parts.day} ${monthShortTitle.getOrElse(parts.month - 1) { "" }}"
    }

    fun formatMonthYear(year: Int, month1Based: Int): String {
        return "${monthFull.getOrElse(month1Based - 1) { "" }} $year"
    }

    fun daysBetween(fromIso: String, toIso: String): Int {
        val from = toCalendar(fromIso) ?: return 0
        val to = toCalendar(toIso) ?: return 0
        val diffMillis = to.timeInMillis - from.timeInMillis
        return Math.round(diffMillis.toDouble() / (24L * 60L * 60L * 1000L)).toInt()
    }

    fun relativeLabel(targetIso: String, todayIso: String = todayIso(), isUrdu: Boolean = false): String {
        val diff = daysBetween(todayIso, targetIso)
        return when {
            diff == 0 -> if (isUrdu) "آج" else "Today"
            diff == 1 -> if (isUrdu) "کل" else "Tomorrow"
            diff > 1 -> if (isUrdu) "$diff دن بعد" else "in $diff days"
            diff == -1 -> if (isUrdu) "کل گزر گئی" else "Yesterday"
            else -> if (isUrdu) "${abs(diff)} دن پہلے" else "${abs(diff)} days ago"
        }
    }

    fun formatCheckedTimestamp(millis: Long, isUrdu: Boolean = false): String {
        if (millis <= 0L) return if (isUrdu) "ابھی تک چیک نہیں ہوا" else "Not checked yet"
        val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.US)
        fmt.timeZone = PK_TIMEZONE
        return fmt.format(Date(millis))
    }

    fun isOlderThanHours(millis: Long, hours: Int, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (millis <= 0L) return true
        return (nowMillis - millis) > hours * 60L * 60L * 1000L
    }

    fun currentYearMonth(nowMillis: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val cal = Calendar.getInstance(PK_TIMEZONE)
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    fun daysInMonth(year: Int, month1Based: Int): Int {
        val cal = Calendar.getInstance(PK_TIMEZONE)
        cal.clear()
        cal.set(year, (month1Based - 1).coerceIn(0, 11), 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun monthName(month1Based: Int, isUrdu: Boolean = false): String {
        val idx = (month1Based - 1).coerceIn(0, 11)
        return if (isUrdu) monthUrdu[idx] else monthFull[idx]
    }

    fun parseDateTriple(iso: String): Triple<Int, Int, Int>? {
        val p = parseParts(iso) ?: return null
        return Triple(p.year, p.month, p.day)
    }

    /** Returns Monday-first cells for a calendar grid (null for empty leading/trailing slots) */
    fun buildMonthGrid(year: Int, month1Based: Int): List<String?> {
        val cal = Calendar.getInstance(PK_TIMEZONE)
        cal.clear()
        cal.set(year, month1Based - 1, 1)
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
        val mondayOffset = if (firstDayOfWeek == Calendar.SUNDAY) 6 else firstDayOfWeek - 2
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val cells = mutableListOf<String?>()
        repeat(mondayOffset) { cells.add(null) }
        for (day in 1..daysInMonth) {
            cells.add(formatIso(year, month1Based, day))
        }
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }

    fun epochAtLocalTime(iso: String, hour24: Int, minute: Int): Long {
        val cal = toCalendar(iso) ?: return System.currentTimeMillis()
        cal.set(Calendar.HOUR_OF_DAY, hour24)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun parseParts(iso: String): DateParts? {
        if (!isoRegex.matches(iso)) return null
        val y = iso.substring(0, 4).toIntOrNull() ?: return null
        val m = iso.substring(5, 7).toIntOrNull() ?: return null
        val d = iso.substring(8, 10).toIntOrNull() ?: return null
        if (!isValid(y, m, d)) return null
        return DateParts(y, m, d)
    }

    private fun toCalendar(iso: String): Calendar? {
        val p = parseParts(iso) ?: return null
        val cal = Calendar.getInstance(PK_TIMEZONE)
        cal.clear()
        cal.set(p.year, p.month - 1, p.day, 12, 0, 0)
        return cal
    }

    private fun isValid(year: Int, month: Int, day: Int): Boolean {
        return year in 1900..2100 && month in 1..12 && day in 1..31
    }

    private data class DateParts(val year: Int, val month: Int, val day: Int)
}
