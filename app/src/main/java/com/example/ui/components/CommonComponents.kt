package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.CourtDate
import com.example.core.CourtTaxonomy
import com.example.core.rememberDebouncedClick
import com.example.data.CaseWithDetails
import com.example.data.DateConfidence
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.share.LawyerCardRenderer
import com.example.share.MessageLanguage
import com.example.ui.state.CaseFilters
import com.example.ui.state.DayClash
import com.example.ui.theme.JudicialNavy
import com.example.ui.theme.UrduCaptionStyle
import com.example.ui.theme.UrduSubtitleStyle
import com.example.ui.theme.WakeelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Curved midnight judicial navy top banner matching the mockup's signature silhouette.
 */
@Composable
fun JudicialCurvedHeader(
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val wc = WakeelColors
    val goldGlow = wc.headerGlow
    val edgeColor = wc.headerEdge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(wc.headerTop, wc.headerBottom),
                ),
            )
            .border(
                width = 1.dp,
                color = edgeColor,
                shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
            )
            .drawBehind {
                drawCircle(
                    color = goldGlow,
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.90f, -size.height * 0.12f),
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            if (showBackButton) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .testTag("back_button")
                            .padding(end = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "Back",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
            content()
        }
    }
}

/**
 * Date-first hearing card with optional Urdu Nastaliq subtitle and clear color+word badges.
 */
@Composable
fun HearingCaseCard(
    item: CaseWithDetails,
    hasClash: Boolean,
    isUrdu: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    todayIso: String = remember { CourtDate.todayIso() },
) {
    val wc = WakeelColors
    val c = item.caseEntity
    val effDate = item.effectiveNextDate(todayIso)
    val isDisposed = c.status.contains("disposed", true)
    val isConflict = item.hasDateConflict(todayIso)
    val tomorrowIso = remember(todayIso) { CourtDate.addDays(todayIso, 1) }
    val safeClick = rememberDebouncedClick(windowMs = 400L, onClick = onClick)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = safeClick)
            .testTag("case_item_card_${c.caseNo}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (hasClash || isConflict) 1.5.dp else 1.dp,
            color = when {
                hasClash -> wc.dangerText.copy(alpha = 0.6f)
                c.changedFlag -> wc.accent
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Bold date-first badge
            DateFirstBadge(
                dateIso = effDate,
                isDisposed = isDisposed,
                isToday = effDate == todayIso,
                isTomorrow = effDate == tomorrowIso,
            )
            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = c.titleEn,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (c.titleUr.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = c.titleUr,
                            style = UrduSubtitleStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val stageAndCourt = listOfNotNull(
                    c.stage.takeIf { it.isNotBlank() },
                    c.judgeName.substringBefore(",").takeIf { it.isNotBlank() },
                    c.districtName.takeIf { it.isNotBlank() },
                ).joinToString(" · ")

                if (stageAndCourt.isNotBlank()) {
                    Text(
                        text = stageAndCourt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Case # and accessible word+color badges
                val parsedCat = remember(c.category) { CourtTaxonomy.parseCategory(c.category) }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "#${c.caseNo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    )
                    if (parsedCat.hasCategory) {
                        StatusTagBadge(
                            text = parsedCat.shortLabel(isUrdu),
                            bg = wc.accentSoft,
                            fg = wc.accentSoftText,
                        )
                    }

                    if (c.changedFlag) {
                        StatusTagBadge(
                            text = if (isUrdu) "تبدیل شدہ" else "Changed",
                            bg = wc.warningBg,
                            fg = wc.warningText,
                        )
                    }
                    if (isDisposed) {
                        StatusTagBadge(
                            text = if (isUrdu) "فیصلہ شدہ" else "Disposed",
                            bg = wc.successBg,
                            fg = wc.successText,
                        )
                    } else if (effDate == null) {
                        StatusTagBadge(
                            text = if (isUrdu) "تاریخ منتظر" else "Date awaited",
                            bg = wc.warningBg,
                            fg = wc.warningText,
                        )
                    }
                    if (hasClash) {
                        StatusTagBadge(
                            text = if (isUrdu) "ٹکراؤ" else "Clash",
                            bg = wc.dangerBg,
                            fg = wc.dangerText,
                        )
                    }
                    if (c.causeListSerialNo != null && c.causeListDateIso == effDate) {
                        StatusTagBadge(
                            text = "Sr #${c.causeListSerialNo}",
                            bg = wc.infoBg,
                            fg = wc.infoText,
                        )
                    }
                    if (item.isSample) {
                        StatusTagBadge(
                            text = if (isUrdu) "نمونہ" else "Sample",
                            bg = wc.infoBg,
                            fg = wc.infoText,
                        )
                    }
                    if (isConflict) {
                        StatusTagBadge(
                            text = if (isUrdu) "2 تاریخیں" else "Date mismatch",
                            bg = wc.dangerBg,
                            fg = wc.dangerText,
                        )
                    }
                }

                // Clear confidence + timestamp row on every hearing card
                Spacer(modifier = Modifier.height(6.dp))
                val confidence = remember(item, todayIso) { item.dateConfidence(todayIso) }
                val confTs = remember(item, todayIso) { item.confidenceTimestamp(todayIso) }
                DateConfidenceBadge(
                    confidence = confidence,
                    timestampMillis = confTs,
                    isUrdu = isUrdu,
                    isSample = item.isSample,
                    isManualOnly = c.uuid.isBlank() && !item.isSample,
                )
            }
        }
    }
}

@Composable
fun DateFirstBadge(
    dateIso: String?,
    isDisposed: Boolean,
    isToday: Boolean,
    isTomorrow: Boolean,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val bg: Color
    val fg: Color
    when {
        isDisposed -> {
            bg = wc.successBg
            fg = wc.successText
        }
        isToday -> {
            bg = wc.todayBadgeBg
            fg = wc.todayBadgeFg
        }
        isTomorrow -> {
            bg = wc.heroCardBg
            fg = wc.heroCardInk
        }
        dateIso != null -> {
            bg = wc.accentSoft
            fg = wc.accentSoftText
        }
        else -> {
            bg = wc.warningBg
            fg = wc.warningText
        }
    }

    Box(
        modifier = modifier
            .width(58.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (isDisposed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Disposed",
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "DONE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = fg,
                )
            }
        } else if (dateIso != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = CourtDate.dayNumber(dateIso),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        lineHeight = 24.sp,
                    ),
                    color = fg,
                )
                Text(
                    text = CourtDate.monthAbbrevUpper(dateIso),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = fg.copy(alpha = 0.85f),
                )
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "Date awaited",
                    tint = fg,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "TBD",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = fg,
                )
            }
        }
    }
}

@Composable
fun StatusTagBadge(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Compact confidence & timestamp pill separating lawyer-verified dates
 * from best-effort portal syncs and records needing manual verification.
 */
@Composable
fun DateConfidenceBadge(
    confidence: DateConfidence,
    timestampMillis: Long,
    isUrdu: Boolean,
    modifier: Modifier = Modifier,
    isSample: Boolean = false,
    isManualOnly: Boolean = false,
    compact: Boolean = false,
) {
    val wc = WakeelColors
    val bg: Color
    val fg: Color
    val icon: androidx.compose.ui.graphics.vector.ImageVector
    val label: String

    when (confidence) {
        DateConfidence.VERIFIED -> {
            bg = wc.successBg
            fg = wc.successText
            icon = Icons.Default.Verified
            label = if (isUrdu) "تصدیق شدہ" else "Verified"
        }
        DateConfidence.SYNCED -> {
            bg = wc.infoBg
            fg = wc.infoText
            icon = Icons.Default.CloudDone
            label = if (isUrdu) "آن لائن ہم آہنگ" else "Synced"
        }
        DateConfidence.NEEDS_VERIFICATION -> {
            bg = wc.warningBg
            fg = wc.warningText
            icon = Icons.Default.Warning
            label = when {
                isSample -> if (isUrdu) "نمونہ — تصدیق درکار" else "Sample · needs check"
                isManualOnly -> if (isUrdu) "دستی — تصدیق درکار" else "Manual · needs check"
                else -> if (isUrdu) "تصدیق درکار" else "Needs manual verification"
            }
        }
    }

    val tsLabel = if (!compact && timestampMillis > 0L) {
        " · ${CourtDate.formatCheckedTimestamp(timestampMillis, isUrdu)}"
    } else ""

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "$label$tsLabel",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ClashWarningBanner(
    clashes: List<DayClash>,
    isUrdu: Boolean,
    modifier: Modifier = Modifier,
) {
    if (clashes.isEmpty()) return
    val wc = WakeelColors
    val first = clashes.first()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = wc.dangerBg,
        border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(wc.dangerText),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Court clash warning",
                    tint = if (wc.isDark) Color(0xFF280B0F) else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isUrdu) {
                        "توجہ: ایک ہی دن مختلف عدالتوں میں پیشی"
                    } else {
                        "Court clash on ${CourtDate.formatDayMonth(first.dateIso)}"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = wc.dangerText,
                )
                Text(
                    text = "${first.caseCount} hearings across ${first.courts.take(2).joinToString(" & ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = wc.dangerText.copy(alpha = 0.88f),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
fun UnofficialDisclaimerFooter(
    isUrdu: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Balance,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (isUrdu) {
                "غیر سرکاری ایپ — تاریخوں کی تصدیق عدالت سے کریں۔"
            } else {
                "Unofficial app. Confirm dates with the court."
            },
            style = if (isUrdu) UrduCaptionStyle else MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        )
    }
}

@Composable
fun EmptyDiaryState(
    isUrdu: Boolean,
    onAddCaseClick: () -> Unit,
    onLoadSampleCases: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(JudicialNavy),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_chamberbook_mark),
                    contentDescription = "ChamberBook emblem",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(54.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isUrdu) "آپ کی ڈائری ابھی خالی ہے" else "Your court diary is ready",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isUrdu) {
                    "اپنا پہلا مقدمہ نمبر ایک بار شامل کریں — یا فوری نمونہ مقدمات (فوجداری، سول، فیملی) کھول کر ایپ آزمائیں۔"
                } else {
                    "Link your cases once with manual captcha from District Judiciary Punjab to get best-effort UUID updates — or explore sample cases right away."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(22.dp))
            val safeAddClick = rememberDebouncedClick(onClick = onAddCaseClick)
            Button(
                onClick = safeAddClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("empty_add_case_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = wc.primaryAction,
                    contentColor = wc.primaryActionContent,
                ),
            ) {
                Text(
                    text = if (isUrdu) "+ پہلا مقدمہ شامل کریں" else "+ Add your first case",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (onLoadSampleCases != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val safeSampleClick = rememberDebouncedClick(windowMs = 600L, onClick = onLoadSampleCases)
                OutlinedButton(
                    onClick = safeSampleClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("empty_load_samples_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, wc.accentBorder),
                ) {
                    Icon(
                        imageVector = Icons.Default.Gavel,
                        contentDescription = null,
                        tint = wc.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isUrdu) "نمونہ مقدمات آزمائیں (فوجداری · سول · فیملی)" else "Try sample cases (Civil · Criminal · Family)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterBottomSheet(
    allCases: List<CaseWithDetails>,
    currentFilters: CaseFilters,
    onApply: (CaseFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf(currentFilters) }

    val districts = remember(allCases) { allCases.map { it.caseEntity.districtName }.filter { it.isNotBlank() }.distinct().sorted() }
    val judges = remember(allCases) { allCases.map { it.caseEntity.judgeName }.filter { it.isNotBlank() }.distinct().sorted() }
    val stages = remember(allCases) { allCases.map { it.caseEntity.stage }.filter { it.isNotBlank() }.distinct().sorted() }
    val stations = remember(allCases) { allCases.map { it.caseEntity.policeStation }.filter { it.isNotBlank() }.distinct().sorted() }
    val mainCategories = remember(allCases) {
        allCases.map { CourtTaxonomy.parseCategory(it.caseEntity.category).mainEn }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val subCategories = remember(allCases, draft.mainCategory) {
        allCases.map { CourtTaxonomy.parseCategory(it.caseEntity.category) }
            .filter { draft.mainCategory == null || it.mainEn.equals(draft.mainCategory, true) }
            .map { it.subEn }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val tags = remember(allCases) { allCases.map { it.caseEntity.tag }.filter { it.isNotBlank() }.distinct().sorted() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Filter cases", style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close filters")
                }
            }

            if (districts.isNotEmpty()) {
                FacetRow("District", districts, draft.district) { draft = draft.copy(district = it) }
            }
            FacetRow("Status", listOf("Pending", "Disposed-Off"), draft.status) { draft = draft.copy(status = it) }
            if (judges.isNotEmpty()) {
                FacetRow("Court / Judge", judges, draft.judge) { draft = draft.copy(judge = it) }
            }
            if (stages.isNotEmpty()) {
                FacetRow("Stage", stages, draft.stage) { draft = draft.copy(stage = it) }
            }
            if (stations.isNotEmpty()) {
                FacetRow("Police Station", stations, draft.policeStation) { draft = draft.copy(policeStation = it) }
            }
            if (mainCategories.isNotEmpty()) {
                FacetRow("Main Category", mainCategories, draft.mainCategory) {
                    draft = draft.copy(mainCategory = it, subCategory = null)
                }
            }
            if (subCategories.isNotEmpty()) {
                FacetRow("Sub-Category", subCategories, draft.subCategory) {
                    draft = draft.copy(subCategory = it)
                }
            }
            if (tags.isNotEmpty()) {
                FacetRow("Tag", tags, draft.tag) { draft = draft.copy(tag = it) }
            }

            val safeReset = rememberDebouncedClick {
                onReset()
                onDismiss()
            }
            val safeApply = rememberDebouncedClick {
                onApply(draft)
                onDismiss()
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = safeReset,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Reset")
                }
                Button(
                    onClick = safeApply,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("apply_filters_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WakeelColors.primaryAction,
                        contentColor = WakeelColors.primaryActionContent,
                    ),
                ) {
                    Text("Apply filters")
                }
            }
        }
    }
}

@Composable
private fun FacetRow(
    title: String,
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { opt ->
                val active = opt == selected
                FilterChip(
                    selected = active,
                    onClick = { onSelect(if (active) null else opt) },
                    label = {
                        Text(
                            text = opt.substringBefore(",").take(26),
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = WakeelColors.activeChipBg,
                        selectedLabelColor = WakeelColors.activeChipText,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLawyerCardSheet(
    item: CaseWithDetails,
    lawyer: SettingsEntity,
    onShareImage: (CardTheme, MessageLanguage) -> Unit,
    onShareText: (MessageLanguage) -> Unit,
    onAddToCalendar: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val wc = WakeelColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTheme by remember { mutableStateOf(CardTheme.MIDNIGHT_GOLD) }
    var selectedLang by remember { mutableStateOf(MessageLanguage.BILINGUAL) }

    val previewBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        item,
        lawyer,
        selectedTheme,
    ) {
        value = withContext(Dispatchers.Default) {
            LawyerCardRenderer.renderCardBitmap(context, item, lawyer, selectedTheme)
        }
    }
    val safeShareText = rememberDebouncedClick {
        onShareText(selectedLang)
        onDismiss()
    }
    val safeShareImage = rememberDebouncedClick {
        onShareImage(selectedTheme, selectedLang)
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Client Reminder & Case Card",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Message language pills (Urdu + EN default, Urdu only, English only)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                MessageLanguage.entries.forEach { mode ->
                    val active = mode == selectedLang
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { selectedLang = mode }
                            .testTag("share_lang_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Theme selector
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                CardTheme.entries.forEach { theme ->
                    val isSel = theme == selectedTheme
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { selectedTheme = theme }
                            .border(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) wc.accent else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(12.dp),
                            ),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(theme.bgTop),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = theme.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(theme.primaryText),
                            )
                        }
                    }
                }
            }

            // Live PNG preview (rendered off main thread with LRU caching)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Shareable lawyer case card preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(290.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        color = wc.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = safeShareText,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("share_text_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = when (selectedLang) {
                            MessageLanguage.BILINGUAL -> "Send Urdu+EN"
                            MessageLanguage.URDU -> "Send اردو"
                            MessageLanguage.ENGLISH -> "Send Text"
                        },
                        maxLines = 1,
                    )
                }
                Button(
                    onClick = safeShareImage,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("share_image_card_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share Card")
                }
            }

            if (onAddToCalendar != null) {
                OutlinedButton(
                    onClick = {
                        onAddToCalendar()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_add_calendar_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Hearing to Phone Calendar")
                }
            }
        }
    }
}
