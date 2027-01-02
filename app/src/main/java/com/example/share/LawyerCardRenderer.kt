package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.billing.PlanCode
import com.example.core.CourtDate
import com.example.core.CourtTaxonomy
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class MessageLanguage(val label: String) {
    BILINGUAL("Urdu + EN"),
    URDU("اردو"),
    ENGLISH("English"),
}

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
    @Volatile private var cachedLogoMark: Bitmap? = null

    private val cardCache = object : LruCache<String, Bitmap>(8) {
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

    private fun getChamberLogo(context: Context): Bitmap? {
        val current = cachedLogoMark
        if (current != null && !current.isRecycled) return current
        return runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.chamberbook_logo_watermark)
        }.getOrNull()?.also { cachedLogoMark = it }
    }

    private fun cacheKey(item: CaseWithDetails, lawyer: SettingsEntity, theme: CardTheme, todayIso: String): String {
        val c = item.caseEntity
        return listOf(
            "case_v2_logo",
            c.id, c.lastCheckedAt, c.nextDate.orEmpty(), c.titleEn, c.titleUr,
            c.stage, c.category, c.judgeName, c.causeListSerialNo ?: -1,
            item.effectiveNextDate(todayIso).orEmpty(),
            lawyer.lawyerName, lawyer.barLicenseNo, lawyer.chamberName, lawyer.lawyerPhone,
            lawyer.lawyerCity, lawyer.lawyerEmail, lawyer.lawyerWebsite, lawyer.lawyerPhotoPath,
            theme.name, todayIso,
        ).joinToString("|")
    }

    private fun visitingCardCacheKey(lawyer: SettingsEntity, theme: CardTheme, caseCount: Int): String =
        listOf(
            "vcard_v3_plan",
            lawyer.lawyerName, lawyer.barLicenseNo, lawyer.chamberName, lawyer.lawyerPhone,
            lawyer.lawyerCity, lawyer.lawyerEmail, lawyer.lawyerWebsite, lawyer.lawyerBio,
            lawyer.lawyerPhotoPath, lawyer.serverPlanCode,
            File(lawyer.lawyerPhotoPath).takeIf { lawyer.lawyerPhotoPath.isNotBlank() }?.lastModified() ?: 0L,
            theme.name, caseCount,
        ).joinToString("|")

    /**
     * Copies a photo from Android Photo Picker or Camera into app-private storage,
     * corrects EXIF rotation, center-crops & scales to 512x512 JPEG for offline use on the visiting card.
     */
    fun saveProfilePhotoFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { exifStream ->
                    ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, boundsOpts)
            }
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 1024)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotated = applyExifOrientation(decoded, orientation)
            if (rotated != decoded) decoded.recycle()

            val side = min(rotated.width, rotated.height)
            val x = (rotated.width - side) / 2
            val y = (rotated.height - side) / 2
            val cropped = Bitmap.createBitmap(rotated, x, y, side, side)
            val scaled = Bitmap.createScaledBitmap(cropped, 512, 512, true)
            if (cropped != rotated && cropped != scaled) cropped.recycle()
            if (rotated != scaled) rotated.recycle()

            val outFile = File(context.filesDir, "lawyer_profile.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            scaled.recycle()
            cardCache.evictAll()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = maxOf(width, height)
        while (largest / sample > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    fun loadProfileBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun buildPlainTextSummary(
        item: CaseWithDetails,
        lawyer: SettingsEntity,
        todayIso: String = CourtDate.todayIso(),
        mode: MessageLanguage = MessageLanguage.BILINGUAL,
    ): String {
        val c = item.caseEntity
        val effectiveDate = item.effectiveNextDate(todayIso)
        val isDisposed = c.status.contains("disposed", true)
        val parsedCat = CourtTaxonomy.parseCategory(c.category)
        val stageUr = CourtTaxonomy.stageUrdu(c.stage)
        val dispType = item.disposal?.decisionType.orEmpty().ifEmpty { "Decided" }
        val dispTypeUr = CourtTaxonomy.disposalTypeUrdu(dispType).ifEmpty { "فیصلہ شدہ" }
        val daysLeft = effectiveDate?.let { CourtDate.daysBetween(todayIso, it) }

        val dateEn = when {
            isDisposed -> "Disposed-Off ($dispType)"
            effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, includeYear = true, isUrdu = false)
            else -> "Date awaited — will inform once posted"
        }
        val dateUr = when {
            isDisposed -> "فیصلہ شدہ ($dispTypeUr)"
            effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, includeYear = true, isUrdu = true)
            else -> "تاریخ ابھی جاری نہیں ہوئی — اپلوڈ ہوتے ہی مطلع کیا جائے گا"
        }

        val greetingUr = when {
            isDisposed -> "السلام علیکم! آپ کے مقدمہ کے فیصلہ کی اطلاع درج ذیل ہے:"
            daysLeft == 0 -> "السلام علیکم! یاد دہانی: آج آپ کے مقدمہ کی عدالت میں پیشی ہے۔ براہِ کرم وقت پر تشریف لائیں۔"
            daysLeft == 1 -> "السلام علیکم! یاد دہانی: کل آپ کے مقدمہ کی عدالت میں پیشی ہے۔ براہِ کرم وقت پر تشریف لائیں۔"
            effectiveDate != null -> "السلام علیکم! آپ کے مقدمہ کی آئندہ تاریخِ پیشی کی اطلاع درج ذیل ہے:"
            else -> "السلام علیکم! آپ کے مقدمہ کی تازہ صورتحال درج ذیل ہے:"
        }
        val greetingEn = when {
            isDisposed -> "Assalam-o-Alaikum! Your case decision update is below:"
            daysLeft == 0 -> "Reminder: Your court hearing is *TODAY*. Please arrive on time."
            daysLeft == 1 -> "Reminder: Your court hearing is *TOMORROW*. Please arrive on time."
            effectiveDate != null -> "Court Hearing Update — your next scheduled date is below:"
            else -> "Case Status Update from ChamberBook:"
        }

        val sb = StringBuilder()
        when (mode) {
            MessageLanguage.URDU -> {
                sb.appendLine("⚖️ *اطلاعِ پیشی — چیمبر بک*")
                sb.appendLine("━━━━━━━━━━━━━━")
                sb.appendLine(greetingUr)
                sb.appendLine()
                sb.appendLine("*مقدمہ:* ${c.titleUr.ifBlank { c.titleEn }}")
                sb.appendLine("*کیس نمبر:* ${c.caseNo} (${c.districtName})")
                if (parsedCat.hasCategory) sb.appendLine("*زمرہ:* ${parsedCat.displayUr()}")
                if (c.firNo.isNotBlank()) sb.appendLine("*ایف آئی آر:* ${c.firNo}/${c.firYear} • تھانہ ${c.policeStation}")
                if (c.offence.isNotBlank()) sb.appendLine("*دفعہ:* ${c.offence}")
                sb.appendLine()
                sb.appendLine("*آئندہ تاریخ:* $dateUr")
                if (c.stage.isNotBlank()) sb.appendLine("*کاروائی:* ${stageUr.ifBlank { c.stage }}")
                if (c.judgeName.isNotBlank()) sb.appendLine("*عدالت:* ${c.judgeName}")
                if (c.causeListSerialNo != null) sb.appendLine("*سیریل نمبر:* ${c.causeListSerialNo}")
                appendLawyerSignature(sb, lawyer, urduOnly = true)
                sb.append("آخری تصدیق: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt, true)} • براہِ کرم عدالت سے تاریخ کی تصدیق کر لیں۔")
            }

            MessageLanguage.ENGLISH -> {
                sb.appendLine("⚖️ *COURT HEARING UPDATE*")
                sb.appendLine("━━━━━━━━━━━━━━")
                sb.appendLine(greetingEn)
                sb.appendLine()
                sb.appendLine("*Case:* ${c.titleEn}")
                sb.appendLine("*Case No:* ${c.caseNo} (${c.districtName})")
                if (parsedCat.hasCategory) sb.appendLine("*Category:* ${parsedCat.displayEn()}")
                if (c.firNo.isNotBlank()) sb.appendLine("*FIR:* ${c.firNo}/${c.firYear} • PS ${c.policeStation}")
                if (c.offence.isNotBlank()) sb.appendLine("*Offence:* ${c.offence}")
                sb.appendLine()
                sb.appendLine("*Next Date:* $dateEn")
                if (c.stage.isNotBlank()) sb.appendLine("*Stage:* ${c.stage}")
                if (c.judgeName.isNotBlank()) sb.appendLine("*Court:* ${c.judgeName}")
                if (c.causeListSerialNo != null) sb.appendLine("*Cause List Serial #:* ${c.causeListSerialNo}")
                appendLawyerSignature(sb, lawyer, urduOnly = false)
                sb.append("Last checked: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt)} • Unofficial diary, confirm date with court.")
            }

            MessageLanguage.BILINGUAL -> {
                sb.appendLine("⚖️ *COURT HEARING UPDATE | اطلاعِ پیشی*")
                sb.appendLine("━━━━━━━━━━━━━━")
                sb.appendLine(greetingUr)
                sb.appendLine(greetingEn)
                sb.appendLine()
                sb.appendLine("*Case:* ${c.titleEn}")
                if (c.titleUr.isNotBlank()) sb.appendLine(c.titleUr)
                sb.appendLine("*Case No:* ${c.caseNo} (${c.districtName})")
                if (parsedCat.hasCategory) {
                    val catUr = parsedCat.displayUr()
                    sb.appendLine("*Category:* ${parsedCat.displayEn()}${if (catUr != parsedCat.displayEn()) " | $catUr" else ""}")
                }
                if (c.firNo.isNotBlank()) sb.appendLine("*FIR:* ${c.firNo}/${c.firYear} • PS ${c.policeStation}")
                if (c.offence.isNotBlank()) sb.appendLine("*Offence:* ${c.offence}")
                sb.appendLine()
                sb.appendLine("*Next Date / آئندہ تاریخ:*")
                sb.appendLine("📅 $dateEn")
                sb.appendLine("📅 $dateUr")
                if (c.stage.isNotBlank()) {
                    sb.appendLine("*Stage / کاروائی:* ${c.stage}${if (stageUr.isNotBlank()) " ($stageUr)" else ""}")
                }
                if (c.judgeName.isNotBlank()) sb.appendLine("*Court / عدالت:* ${c.judgeName}")
                if (c.causeListSerialNo != null) sb.appendLine("*Serial # / سیریل نمبر:* ${c.causeListSerialNo}")
                appendLawyerSignature(sb, lawyer, urduOnly = false)
                sb.append("Last checked: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt)} • براہِ کرم عدالت سے تاریخ کی تصدیق کر لیں۔")
            }
        }
        return sb.toString()
    }

    private fun appendLawyerSignature(sb: StringBuilder, lawyer: SettingsEntity, urduOnly: Boolean) {
        sb.appendLine()
        if (lawyer.lawyerName.isNotBlank()) {
            sb.appendLine("— *${lawyer.lawyerName}*")
            if (lawyer.chamberName.isNotBlank()) sb.appendLine(lawyer.chamberName)
            if (lawyer.barLicenseNo.isNotBlank()) {
                sb.appendLine(if (urduOnly) "بار لائسنس: ${lawyer.barLicenseNo}" else "Bar License: ${lawyer.barLicenseNo}")
            }
            if (lawyer.lawyerPhone.isNotBlank()) sb.appendLine("📞 ${lawyer.lawyerPhone}")
            if (lawyer.lawyerEmail.isNotBlank()) sb.appendLine("✉️ ${lawyer.lawyerEmail}")
            if (lawyer.lawyerWebsite.isNotBlank()) sb.appendLine("🔗 ${normalizeLink(lawyer.lawyerWebsite)}")
            sb.appendLine()
        }
    }

    fun buildVisitingCardCaption(lawyer: SettingsEntity): String {
        val sb = StringBuilder()
        sb.appendLine("⚖️ *${lawyer.lawyerName.ifBlank { "Advocate" }}*")
        if (lawyer.chamberName.isNotBlank()) sb.appendLine(lawyer.chamberName)
        if (lawyer.barLicenseNo.isNotBlank()) sb.appendLine("Bar Council License: ${lawyer.barLicenseNo}")
        if (lawyer.lawyerBio.isNotBlank()) sb.appendLine(lawyer.lawyerBio)
        if (lawyer.lawyerCity.isNotBlank()) sb.appendLine("📍 ${lawyer.lawyerCity}")
        if (lawyer.lawyerPhone.isNotBlank()) sb.appendLine("📞 ${lawyer.lawyerPhone}")
        if (lawyer.lawyerEmail.isNotBlank()) sb.appendLine("✉️ ${lawyer.lawyerEmail}")
        if (lawyer.lawyerWebsite.isNotBlank()) sb.appendLine("🔗 ${normalizeLink(lawyer.lawyerWebsite)}")
        sb.append("\nShared via ChamberBook")
        return sb.toString()
    }

    private fun normalizeLink(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed
        else "https://$trimmed"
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

        // Outer ornamental border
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

        drawChamberLogoEmblem(context, canvas, width - 134f, 124f, 76f, theme.accent, alpha = 235)

        val c = item.caseEntity
        val effectiveDate = item.effectiveNextDate(todayIso)
        val isDisposed = c.status.contains("disposed", true)
        val parsedCat = CourtTaxonomy.parseCategory(c.category)
        val stageUr = CourtTaxonomy.stageUrdu(c.stage)

        // Case Title (English)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 54f
            color = theme.primaryText
        }
        var y = 216f
        val titleLayout = StaticLayout.Builder.obtain(c.titleEn, 0, c.titleEn.length, titlePaint, width - 168)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(84f, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 12f

        // Urdu Title
        if (c.titleUr.isNotBlank()) {
            val urduPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = urdu
                textSize = 38f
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
            y += urLayout.height + 28f
        } else {
            y += 20f
        }

        // Prominent Next Hearing Date Card
        val dateCardRect = RectF(84f, y, width - 84f, y + 258f)
        val dateCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent }
        canvas.drawRoundRect(dateCardRect, 28f, 28f, dateCardPaint)

        val dateKicker = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 23f
            letterSpacing = 0.12f
            color = theme.accentText
            alpha = 205
        }
        val kickerText = when {
            isDisposed -> "CASE STATUS"
            effectiveDate != null -> "NEXT HEARING · ${CourtDate.relativeLabel(effectiveDate, todayIso).uppercase()}"
            else -> "NEXT HEARING"
        }
        canvas.drawText(kickerText, 128f, y + 62f, dateKicker)

        val bigDateText = when {
            isDisposed -> "Disposed-Off"
            effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, includeYear = true)
            else -> "Date Awaited"
        }
        val bigDatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 66f
            color = theme.accentText
        }
        canvas.drawText(bigDateText, 128f, y + 144f, bigDatePaint)

        val stageText = c.stage.ifEmpty { if (isDisposed) "Decided" else "Hearing Scheduled" }
        val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 28f
            color = theme.accentText
        }
        canvas.drawText(stageText.take(40), 128f, y + 202f, stagePaint)
        if (stageUr.isNotBlank()) {
            val stageUrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = urdu
                textSize = 26f
                color = theme.accentText
                alpha = 215
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(stageUr, width - 128f, y + 208f, stageUrPaint)
        }

        y += 302f

        // Court & Case metadata panel
        val infoTop = y
        val infoRect = RectF(84f, infoTop, width - 84f, infoTop + 340f)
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
            textSize = 21f
            letterSpacing = 0.08f
            color = theme.secondaryText
        }
        val rowValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 29f
            color = theme.primaryText
        }
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.divider
            strokeWidth = 2f
        }

        var ry = infoTop + 50f
        canvas.drawText("CASE NUMBER & DISTRICT", 124f, ry, rowLabelPaint)
        canvas.drawText("#${c.caseNo}  •  ${c.districtName}", 124f, ry + 40f, rowValuePaint)
        canvas.drawLine(124f, ry + 64f, width - 124f, ry + 64f, divPaint)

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

        ry += 134f
        val hasFir = c.firNo.isNotBlank() || c.policeStation.isNotBlank() || c.offence.isNotBlank()
        canvas.drawText(if (hasFir) "FIR / POLICE STATION / CATEGORY" else "CASE CATEGORY", 124f, ry, rowLabelPaint)
        val thirdLine = if (hasFir) {
            listOfNotNull(
                if (c.firNo.isNotBlank()) "FIR ${c.firNo}/${c.firYear}" else null,
                c.policeStation.takeIf { it.isNotBlank() },
                c.offence.takeIf { it.isNotBlank() },
                parsedCat.mainEn.takeIf { it.isNotBlank() },
            ).joinToString("  •  ")
        } else {
            parsedCat.displayEn().ifEmpty { "District Judiciary Punjab" }
        }
        canvas.drawText(thirdLine.take(50), 124f, ry + 40f, rowValuePaint)

        // Lawyer Signature Footer (with mini circular portrait if set)
        val footerTop = height - 292f
        canvas.drawLine(84f, footerTop, width - 84f, footerTop, divPaint)

        val photo = loadProfileBitmap(lawyer.lawyerPhotoPath)
        val textStartX = if (photo != null) 216f else 84f
        if (photo != null) {
            drawCircularPortrait(canvas, photo, 138f, footerTop + 98f, 52f, theme.accent)
            photo.recycle()
        }

        val lawyerName = lawyer.lawyerName.ifEmpty { "Advocate, High Court / District Courts" }
        val lawyerNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 38f
            color = theme.primaryText
        }
        canvas.drawText(lawyerName.take(30), textStartX, footerTop + 62f, lawyerNamePaint)

        val lawyerMeta = listOfNotNull(
            lawyer.chamberName.takeIf { it.isNotBlank() },
            lawyer.barLicenseNo.takeIf { it.isNotBlank() }?.let { "Bar: $it" },
            lawyer.lawyerCity.takeIf { it.isNotBlank() },
        ).joinToString("  •  ").ifEmpty { "ChamberBook — Personal Legal Diary" }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 24f
            color = theme.secondaryText
        }
        canvas.drawText(lawyerMeta.take(48), textStartX, footerTop + 104f, metaPaint)

        val contactLine = listOfNotNull(
            lawyer.lawyerPhone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            lawyer.lawyerEmail.takeIf { it.isNotBlank() },
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            val phonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(sans, Typeface.BOLD)
                textSize = 24f
                color = theme.accent
            }
            canvas.drawText(contactLine.take(48), textStartX, footerTop + 144f, phonePaint)
        }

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

    /**
     * Renders the advocate's luxury shareable ChamberBook Digital Visiting Card (1080x680 PNG).
     */
    fun renderVisitingCardBitmap(
        context: Context,
        lawyer: SettingsEntity,
        theme: CardTheme,
        trackedCaseCount: Int = 0,
    ): Bitmap {
        val key = visitingCardCacheKey(lawyer, theme, trackedCaseCount)
        cardCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val width = 1080
        val height = 680
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val serif = getSerif(context)
        val sans = getSans(context)

        // Luxury gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle decorative gold corner arc
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            alpha = 24
        }
        canvas.drawCircle(width * 0.92f, height * 0.1f, 340f, glowPaint)

        // Centered ChamberBook logo watermark background
        val watermarkAlpha = if (theme == CardTheme.IVORY_CLASSIC) 22 else 28
        drawChamberLogoEmblem(
            context = context,
            canvas = canvas,
            cx = width / 2f,
            cy = height / 2f,
            size = 430f,
            tintColor = theme.accent,
            alpha = watermarkAlpha,
        )

        // Double gold hairline border
        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = theme.accent
            alpha = 190
        }
        canvas.drawRoundRect(RectF(28f, 28f, width - 28f, height - 28f), 28f, 28f, outerBorder)

        val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = theme.accent
            alpha = 90
        }
        canvas.drawRoundRect(RectF(40f, 40f, width - 40f, height - 40f), 22f, 22f, innerBorder)

        // Top-left ChamberBook label
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 20f
            letterSpacing = 0.16f
            color = theme.accent
        }
        canvas.drawText("CHAMBERBOOK  •  ADVOCATE CARD", 74f, 92f, brandPaint)

        // Top-right ChamberBook scroll-and-quill logo mark
        drawChamberLogoEmblem(
            context = context,
            canvas = canvas,
            cx = width - 108f,
            cy = 88f,
            size = 64f,
            tintColor = theme.accent,
            alpha = 240,
        )

        // Circular gold-ringed advocate portrait (left column)
        val cx = 208f
        val cy = 304f
        val radius = 114f
        val photo = loadProfileBitmap(lawyer.lawyerPhotoPath)
        if (photo != null) {
            drawCircularPortrait(canvas, photo, cx, cy, radius, theme.accent)
            photo.recycle()
        } else {
            // Elegant initials crest fallback
            val circleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.surface }
            canvas.drawCircle(cx, cy, radius, circleFill)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = theme.accent
            }
            canvas.drawCircle(cx, cy, radius, ring)
            val initials = lawyer.lawyerName
                .replace("Adv.", "", ignoreCase = true)
                .trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifEmpty { "CB" }
            val initPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(serif, Typeface.BOLD)
                textSize = 72f
                color = theme.accent
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(initials, cx, cy + 24f, initPaint)
        }

        // Right column: Name, Chamber, Bar #, Specialties
        val rx = 368f
        val maxW = (width - rx - 72f).toInt()
        var ry = 186f

        val nameStr = lawyer.lawyerName.ifBlank { "Advocate Name" }
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(serif, Typeface.BOLD)
            textSize = 50f
            color = theme.primaryText
        }
        val nameLayout = StaticLayout.Builder.obtain(nameStr, 0, nameStr.length, namePaint, maxW)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(rx, ry)
        nameLayout.draw(canvas)
        canvas.restore()
        ry += nameLayout.height + 10f

        val chamberText = lawyer.chamberName.ifBlank { "High Court & District Courts" }
        val chamberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 26f
            color = theme.accent
        }
        canvas.drawText(chamberText.take(40), rx, ry + 26f, chamberPaint)
        ry += 44f

        val plan = PlanCode.fromCode(lawyer.serverPlanCode)
        val planBadgeText = when {
            plan.isChamber -> "★ CHAMBER"
            plan.isPaid -> "★ PRO"
            else -> "ADVOCATE"
        }
        val planBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (plan.isPaid) theme.accent else theme.surface
        }
        val planBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 17f
            letterSpacing = 0.08f
            color = if (plan.isPaid) theme.accentText else theme.secondaryText
        }
        val pw = planBadgeTextPaint.measureText(planBadgeText) + 28f

        if (lawyer.barLicenseNo.isNotBlank()) {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.surface }
            val barText = "BAR LICENSE: ${lawyer.barLicenseNo.uppercase()}"
            val barTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(sans, Typeface.BOLD)
                textSize = 19f
                letterSpacing = 0.06f
                color = theme.secondaryText
            }
            val bw = barTextPaint.measureText(barText) + 34f
            canvas.drawRoundRect(RectF(rx, ry + 6f, rx + bw, ry + 48f), 10f, 10f, badgePaint)
            canvas.drawText(barText, rx + 17f, ry + 34f, barTextPaint)

            // Draw verified plan badge pill beside the Bar License
            val px = rx + bw + 12f
            if (px + pw <= width - 40f) {
                canvas.drawRoundRect(RectF(px, ry + 6f, px + pw, ry + 48f), 10f, 10f, planBadgePaint)
                canvas.drawText(planBadgeText, px + 14f, ry + 34f, planBadgeTextPaint)
            }
            ry += 62f
        } else {
            // Draw verified plan badge pill
            canvas.drawRoundRect(RectF(rx, ry + 6f, rx + pw, ry + 48f), 10f, 10f, planBadgePaint)
            canvas.drawText(planBadgeText, rx + 14f, ry + 34f, planBadgeTextPaint)
            ry += 62f
        }

        if (lawyer.lawyerBio.isNotBlank()) {
            val bioPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(sans, Typeface.NORMAL)
                textSize = 23f
                color = theme.secondaryText
            }
            val bioLayout = StaticLayout.Builder.obtain(lawyer.lawyerBio, 0, lawyer.lawyerBio.length, bioPaint, maxW)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(rx, ry + 6f)
            bioLayout.draw(canvas)
            canvas.restore()
        }

        // Bottom contact strip
        val divY = 468f
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.divider
            strokeWidth = 2f
        }
        canvas.drawLine(74f, divY, width - 74f, divY, divPaint)

        val contactLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 18f
            letterSpacing = 0.1f
            color = theme.accent
        }
        val contactVal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(sans, Typeface.NORMAL)
            textSize = 25f
            color = theme.primaryText
        }

        // Left contact column
        canvas.drawText("PHONE / WHATSAPP", 74f, divY + 46f, contactLabel)
        canvas.drawText(lawyer.lawyerPhone.ifBlank { "Add phone in card editor" }, 74f, divY + 80f, contactVal)

        canvas.drawText("EMAIL", 74f, divY + 128f, contactLabel)
        canvas.drawText(lawyer.lawyerEmail.ifBlank { "Add email in card editor" }.take(34), 74f, divY + 162f, contactVal)

        // Right contact column
        canvas.drawText("CHAMBER / BAR CITY", 560f, divY + 46f, contactLabel)
        canvas.drawText(lawyer.lawyerCity.ifBlank { "Punjab, Pakistan" }.take(30), 560f, divY + 80f, contactVal)

        canvas.drawText(if (lawyer.lawyerWebsite.isNotBlank()) "PROFILE / WEBSITE LINK" else "CHAMBERBOOK DIARY", 560f, divY + 128f, contactLabel)
        val linkText = if (lawyer.lawyerWebsite.isNotBlank()) {
            lawyer.lawyerWebsite.take(36)
        } else {
            if (trackedCaseCount > 0) "$trackedCaseCount Active Cases Managed" else "Digital Legal Practice"
        }
        canvas.drawText(linkText, 560f, divY + 162f, contactVal)

        cardCache.put(key, bitmap)
        return bitmap
    }

    private fun drawCircularPortrait(
        canvas: Canvas,
        source: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        ringColor: Int,
    ) {
        val diameter = radius * 2f
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = diameter / min(source.width, source.height).toFloat()
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(cx - (source.width * scale) / 2f, cy - (source.height * scale) / 2f)
        }
        shader.setLocalMatrix(matrix)

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
        canvas.drawCircle(cx, cy, radius, imgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
            color = ringColor
        }
        canvas.drawCircle(cx, cy, radius, ringPaint)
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

    fun shareVisitingCard(context: Context, bitmap: Bitmap, caption: String) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(dir, "chamberbook_visiting_card.png")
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
        context.startActivity(Intent.createChooser(intent, "Share ChamberBook Visiting Card"))
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Send hearing reminder"))
    }

    private fun drawChamberLogoEmblem(
        context: Context,
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        tintColor: Int,
        alpha: Int = 255,
    ) {
        val logo = getChamberLogo(context)
        if (logo != null) {
            val aspect = logo.width.toFloat() / logo.height.toFloat().coerceAtLeast(1f)
            val drawW = if (aspect >= 1f) size else size * aspect
            val drawH = if (aspect >= 1f) size / aspect else size
            val dst = RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
                this.alpha = alpha
            }
            canvas.drawBitmap(logo, null, dst, paint)
        } else {
            drawScalesEmblem(canvas, cx, cy, tintColor, alpha)
        }
    }

    private fun drawScalesEmblem(canvas: Canvas, cx: Float, cy: Float, color: Int, alpha: Int = 255) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = alpha
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = alpha
            style = Paint.Style.FILL
        }
        canvas.drawLine(cx, cy - 32f, cx, cy + 32f, stroke)
        canvas.drawLine(cx - 22f, cy + 32f, cx + 22f, cy + 32f, stroke)
        canvas.drawLine(cx - 34f, cy - 18f, cx + 34f, cy - 18f, stroke)
        canvas.drawLine(cx - 34f, cy - 18f, cx - 46f, cy + 6f, stroke)
        canvas.drawLine(cx - 34f, cy - 18f, cx - 22f, cy + 6f, stroke)
        canvas.drawArc(RectF(cx - 48f, cy - 4f, cx - 20f, cy + 16f), 0f, 180f, true, fill)
        canvas.drawLine(cx + 34f, cy - 18f, cx + 22f, cy + 6f, stroke)
        canvas.drawLine(cx + 34f, cy - 18f, cx + 46f, cy + 6f, stroke)
        canvas.drawArc(RectF(cx + 20f, cy - 4f, cx + 48f, cy + 16f), 0f, 180f, true, fill)
        canvas.drawCircle(cx, cy - 34f, 6f, fill)
    }
}
