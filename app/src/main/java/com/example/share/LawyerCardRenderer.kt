package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.CourtDate
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity
import java.io.File
import java.io.FileOutputStream

enum class CardTheme(
    val displayName: String,
    val bgTop: Int,
    val bgBottom: Int,
    val surface: Int,
    val accent: Int,
    val accentText: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val divider: Int,
) {
    MIDNIGHT_GOLD(
        displayName = "Midnight Gold",
        bgTop = 0xFF0C1829.toInt(),
        bgBottom = 0xFF152946.toInt(),
        surface = 0xFF13243D.toInt(),
        accent = 0xFFF5B638.toInt(),
        accentText = 0xFF3E2800.toInt(),
        primaryText = 0xFFFFFFFF.toInt(),
        secondaryText = 0xFFCBD5E1.toInt(),
        divider = 0xFF284166.toInt(),
    ),
    IVORY_CLASSIC(
        displayName = "Ivory Classic",
        bgTop = 0xFFFAF8F3.toInt(),
        bgBottom = 0xFFF1ECE1.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        accent = 0xFF0C1829.toInt(),
        accentText = 0xFFFFFFFF.toInt(),
        primaryText = 0xFF0F172A.toInt(),
        secondaryText = 0xFF475569.toInt(),
        divider = 0xFFE2D9C8.toInt(),
    ),
    EMERALD_BAR(
        displayName = "Emerald Bar",
        bgTop = 0xFF0B3B2B.toInt(),
        bgBottom = 0xFF07251B.toInt(),
        surface = 0xFF104936.toInt(),
        accent = 0xFFF5B638.toInt(),
        accentText = 0xFF3E2800.toInt(),
        primaryText = 0xFFFFFFFF.toInt(),
        secondaryText = 0xFFD1FAE5.toInt(),
        divider = 0xFF1E664D.toInt(),
    ),
}

object LawyerCardRenderer {
    @Volatile private var cachedSerif: Typeface? = null
    @Volatile private var cachedSans: Typeface? = null
    @Volatile private var cachedUrdu: Typeface? = null

    private val cardCache = object : LruCache<String, Bitmap>(6) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private fun getSerif(context: Context): Typeface =
        cachedSerif ?: (ResourcesCompat.getFont(context, R.font.playfair_display) ?: Typeface.SERIF)
            .also { cachedSerif = it }

    private fun getSans(context: Context): Typeface =
        cachedSans ?: (ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF)
            .also { cachedSans = it }

    private fun getUrdu(context: Context): Typeface =
        cachedUrdu ?: (ResourcesCompat.getFont(context, R.font.noto_nastaliq_urdu) ?: Typeface.DEFAULT)
            .also { cachedUrdu = it }

    private fun cacheKey(item: CaseWithDetails, lawyer: SettingsEntity, theme: CardTheme, todayIso: String): String {
        val c = item.caseEntity
        return listOf(
            c.id, c.lastCheckedAt, c.nextDate.orEmpty(), c.titleEn, c.titleUr,
            c.stage, c.judgeName, c.causeListSerialNo ?: -1,
            item.effectiveNextDate(todayIso).orEmpty(),
            lawyer.lawyerName, lawyer.barLicenseNo, lawyer.chamberName, lawyer.lawyerPhone, lawyer.lawyerCity,
            theme.name, todayIso,
        ).joinToString("|")
    }

    fun buildPlainTextSummary(
        item: CaseWithDetails,
        lawyer: SettingsEntity,
        todayIso: String = CourtDate.todayIso(),
    ): String {
        val c = item.caseEntity
        val effectiveDate = item.effectiveNextDate(todayIso)
        val dateText = when {
            c.status.contains("disposed", true) -> "Disposed-Off (${item.disposal?.decisionType.orEmpty().ifEmpty { "Decided" }})"
            effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, includeYear = true, isUrdu = false)
            else -> "Date awaited — will update once posted"
        }
        val sb = StringBuilder()
        sb.appendLine("⚖️ *COURT HEARING UPDATE*")
        sb.appendLine("━━━━━━━━━━━━━━")
        sb.appendLine("*Case:* ${c.titleEn}")
        if (c.titleUr.isNotBlank()) sb.appendLine(c.titleUr)
        sb.appendLine("*Case No:* ${c.caseNo} (${c.districtName})")
        if (c.firNo.isNotBlank()) {
            sb.appendLine("*FIR:* ${c.firNo}/${c.firYear} • PS ${c.policeStation}")
        }
        if (c.offence.isNotBlank()) sb.appendLine("*Offence:* ${c.offence}")
        sb.appendLine()
        sb.appendLine("*Next Date:* $dateText")
        if (c.stage.isNotBlank()) sb.appendLine("*Stage:* ${c.stage}")
        if (c.judgeName.isNotBlank()) sb.appendLine("*Court:* ${c.judgeName}")
        if (c.causeListSerialNo != null) sb.appendLine("*Cause List Serial #:* ${c.causeListSerialNo}")
        sb.appendLine()
        if (lawyer.lawyerName.isNotBlank()) {
            sb.appendLine("— *${lawyer.lawyerName}*")
            if (lawyer.chamberName.isNotBlank()) sb.appendLine(lawyer.chamberName)
            if (lawyer.barLicenseNo.isNotBlank()) sb.appendLine("Bar License: ${lawyer.barLicenseNo}")
            if (lawyer.lawyerPhone.isNotBlank()) sb.appendLine("Ph: ${lawyer.lawyerPhone}")
            sb.appendLine()
        }
        sb.append("Last checked: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt)} • Unofficial diary, confirm date with court.")
        return sb.toString()
    }

    fun renderCardBitmap(
        context: Context,
        item: CaseWithDetails,
        lawyer: SettingsEntity,
        theme: CardTheme,
        todayIso: String = CourtDate.todayIso(),
    ): Bitmap {
        val key = cacheKey(item, lawyer, theme, todayIso)
        cardCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val width = 1080
        val height = 1350
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val serif = getSerif(context)
        val sans = getSans(context)
        val urdu = getUrdu(context)

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Outer ornamental double border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = theme.accent
            alpha = 180
        }
        canvas.drawRoundRect(RectF(42f, 42f, width - 42f, height - 42f), 32f, 32f, borderPaint)

        // Top gold header bar accent
        val goldBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        canvas.drawRoundRect(RectF(84f, 88f, 200f, 98f), 5f, 5f, goldBarPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.14f
            color = theme.accent
        }
        canvas.drawText("CASE HEARING NOTICE", 84f, 148f, brandPaint)

        // Small scales badge on top right
        drawScalesEmblem(canvas, width - 140f, 128f, theme.accent)

        val c = item.caseEntity
        val effectiveDate = item.effectiveNextDate(todayIso)
        val isDisposed = c.status.contains("disposed", true)

        // Case Title (English)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 56f
            color = theme.primaryText
        }
        var y = 225f
        val titleLayout = StaticLayout.Builder.obtain(c.titleEn, 0, c.titleEn.length, titlePaint, width - 168)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(84f, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 16f

        // Urdu Title
        if (c.titleUr.isNotBlank()) {
            val urduPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = urdu
                textSize = 40f
                color = theme.secondaryText
            }
            val urLayout = StaticLayout.Builder.obtain(c.titleUr, 0, c.titleUr.length, urduPaint, width - 168)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(84f, y)
            urLayout.draw(canvas)
            canvas.restore()
            y += urLayout.height + 36f
        } else {
            y += 28f
        }

        // Prominent Next Hearing Date Card
        val dateCardRect = RectF(84f, y, width - 84f, y + 250f)
        val dateCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        canvas.drawRoundRect(dateCardRect, 28f, 28f, dateCardPaint)

        val dateKicker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 24f
            letterSpacing = 0.12f
            color = theme.accentText
            alpha = 200
        }
        val kickerText = when {
            isDisposed -> "CASE STATUS"
            effectiveDate != null -> "NEXT HEARING DATE · ${CourtDate.relativeLabel(effectiveDate, todayIso).uppercase()}"
            else -> "NEXT HEARING"
        }
        canvas.drawText(kickerText, 128f, y + 66f, dateKicker)

        val bigDateText = when {
            isDisposed -> "Disposed-Off"
            effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, includeYear = true)
            else -> "Date Awaited"
        }
        val bigDatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 68f
            color = theme.accentText
        }
        canvas.drawText(bigDateText, 128f, y + 150f, bigDatePaint)

        val stageText = c.stage.ifEmpty { if (isDisposed) "Decided" else "Hearing Scheduled" }
        val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 30f
            color = theme.accentText
        }
        canvas.drawText(stageText.take(42), 128f, y + 206f, stagePaint)

        y += 300f

        // Court & Case metadata panel
        val infoTop = y
        val infoRect = RectF(84f, infoTop, width - 84f, infoTop + 335f)
        val surfacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.surface }
        canvas.drawRoundRect(infoRect, 24f, 24f, surfacePaint)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = theme.divider
        }
        canvas.drawRoundRect(infoRect, 24f, 24f, strokePaint)

        val rowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 22f
            letterSpacing = 0.08f
            color = theme.secondaryText
        }
        val rowValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 30f
            color = theme.primaryText
        }
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.divider
            strokeWidth = 2f
        }

        var ry = infoTop + 52f
        // Row 1: Case No & District
        canvas.drawText("CASE NUMBER & DISTRICT", 124f, ry, rowLabelPaint)
        canvas.drawText("#${c.caseNo}  •  ${c.districtName}", 124f, ry + 42f, rowValuePaint)
        canvas.drawLine(124f, ry + 64f, width - 124f, ry + 64f, divPaint)

        // Row 2: Court / Judge
        ry += 102f
        canvas.drawText("HON'BLE COURT", 124f, ry, rowLabelPaint)
        val courtText = c.judgeName.ifEmpty { "District Court, ${c.districtName}" }
        val courtLayout = StaticLayout.Builder.obtain(courtText, 0, courtText.length, rowValuePaint, width - 250)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(124f, ry + 14f)
        courtLayout.draw(canvas)
        canvas.restore()
        canvas.drawLine(124f, ry + 96f, width - 124f, ry + 96f, divPaint)

        // Row 3: FIR & Offence
        ry += 134f
        canvas.drawText("FIR / POLICE STATION / OFFENCE", 124f, ry, rowLabelPaint)
        val firLine = listOfNotNull(
            if (c.firNo.isNotBlank()) "FIR ${c.firNo}/${c.firYear}" else null,
            c.policeStation.takeIf { it.isNotBlank() },
            c.offence.takeIf { it.isNotBlank() },
        ).joinToString("  •  ").ifEmpty { c.category.ifEmpty { "—" } }
        canvas.drawText(firLine.take(48), 124f, ry + 40f, rowValuePaint)

        // Lawyer Signature Footer
        val footerTop = height - 295f
        canvas.drawLine(84f, footerTop, width - 84f, footerTop, divPaint)

        val lawyerName = lawyer.lawyerName.ifEmpty { "Advocate, High Court / District Courts" }
        val lawyerNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 40f
            color = theme.primaryText
        }
        canvas.drawText(lawyerName, 84f, footerTop + 62f, lawyerNamePaint)

        val lawyerMeta = listOfNotNull(
            lawyer.chamberName.takeIf { it.isNotBlank() },
            lawyer.barLicenseNo.takeIf { it.isNotBlank() }?.let { "Bar: $it" },
            lawyer.lawyerCity.takeIf { it.isNotBlank() },
        ).joinToString("  •  ").ifEmpty { "ChamberBook — Personal Legal Diary" }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 26f
            color = theme.secondaryText
        }
        canvas.drawText(lawyerMeta.take(56), 84f, footerTop + 108f, metaPaint)

        if (lawyer.lawyerPhone.isNotBlank()) {
            val phonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(sans, Typeface.BOLD)
                textSize = 28f
                color = theme.accent
            }
            canvas.drawText("Ph: ${lawyer.lawyerPhone}", 84f, footerTop + 150f, phonePaint)
        }

        // Unofficial disclaimer & checked time
        val disclaimerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 21f
            color = theme.secondaryText
            alpha = 185
        }
        val checkedStr = "Last checked: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt)}  •  Unofficial app — confirm date with court."
        canvas.drawText(checkedStr, 84f, height - 86f, disclaimerPaint)

        cardCache.put(key, bitmap)
        return bitmap
    }

    fun shareCardImage(context: Context, bitmap: Bitmap, caseNo: String, caption: String) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(dir, "case_card_$caseNo.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share case card"))
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Send date to client"))
    }

    private fun drawScalesEmblem(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        // Pillar
        canvas.drawLine(cx, cy - 32f, cx, cy + 32f, stroke)
        // Base
        canvas.drawLine(cx - 22f, cy + 32f, cx + 22f, cy + 32f, stroke)
        // Beam
        canvas.drawLine(cx - 34f, cy - 18f, cx + 34f, cy - 18f, stroke)
        // Pans
        canvas.drawLine(cx - 34f, cy - 18f, cx - 46f, cy + 6f, stroke)
        canvas.drawLine(cx - 34f, cy - 18f, cx - 22f, cy + 6f, stroke)
        canvas.drawArc(RectF(cx - 48f, cy - 4f, cx - 20f, cy + 16f), 0f, 180f, true, fill)

        canvas.drawLine(cx + 34f, cy - 18f, cx + 22f, cy + 6f, stroke)
        canvas.drawLine(cx + 34f, cy - 18f, cx + 46f, cy + 6f, stroke)
        canvas.drawArc(RectF(cx + 20f, cy - 4f, cx + 48f, cy + 16f), 0f, 180f, true, fill)
        // Top dot
        canvas.drawCircle(cx, cy - 34f, 6f, fill)
    }
}
