package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CourtDate
import com.example.core.CourtTaxonomy
import com.example.core.rememberDebouncedClick
import com.example.data.CaseWithDetails
import com.example.data.DateConfidence
import com.example.data.DisposalEntity
import com.example.data.HearingEntity
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.share.MessageLanguage
import com.example.ui.components.DateConfidenceBadge
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.ShareLawyerCardSheet
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.UrduCaptionStyle
import com.example.ui.theme.UrduSubtitleStyle
import com.example.ui.theme.WakeelColors

private enum class DetailTab(val labelEn: String, val labelUr: String) {
    OVERVIEW("Overview", "تفصیل"),
    TIMELINE("Timeline", "کاروائی"),
    DIARY("Diary & Notes", "نوٹس"),
}

@Composable
fun CaseDetailScreen(
    item: CaseWithDetails?,
    settings: SettingsEntity,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMarkVerified: (String) -> Unit,
    onClearChangeFlag: () -> Unit,
    onSaveLawyerFields: (String, String, String, String, String, String, Boolean) -> Unit,
    onAddManualDate: (String, String) -> Unit,
    onDeleteManualDate: (Long) -> Unit,
    onShareImage: (CardTheme, MessageLanguage) -> Unit,
    onShareText: (MessageLanguage) -> Unit,
    onDeleteCase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val isUrdu = settings.language == "ur"
    val todayIso = remember { CourtDate.todayIso() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showManualDateDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var expandEarlierCourts by remember { mutableStateOf(false) }

    val safeRefresh = rememberDebouncedClick(windowMs = 700L, onClick = onRefresh)
    val safeOpenShare = rememberDebouncedClick(windowMs = 400L) { showShareSheet = true }
    val safeDelete = rememberDebouncedClick(windowMs = 600L) {
        showDeleteConfirm = false
        onDeleteCase()
    }

    if (item == null) {
        Column(modifier = modifier.fillMaxSize()) {
            JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
                Text("Case detail", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Case not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val c = item.caseEntity
    val isDisposed = c.status.contains("disposed", true)
    val effectiveDate = item.effectiveNextDate(todayIso)
    val hasConflict = item.hasDateConflict(todayIso)
    val parsedCat = remember(c.category) { CourtTaxonomy.parseCategory(c.category) }
    val stageUr = remember(c.stage) { CourtTaxonomy.stageUrdu(c.stage) }
    val dateConfidence = remember(item, todayIso) { item.dateConfidence(todayIso) }
    val confidenceTs = remember(item, todayIso) { item.confidenceTimestamp(todayIso) }
    val verifyTargetDate = if (isDisposed) {
        item.disposal?.decisionDate ?: c.nextDate ?: "DISPOSED"
    } else {
        effectiveDate.orEmpty()
    }

    val safeAddToCalendar = rememberDebouncedClick(windowMs = 500L) {
        val ok = CourtTaxonomy.launchCalendarInsert(context, item, todayIso, settings.hearingTimeHour)
        if (!ok) {
            Toast.makeText(
                context,
                if (isUrdu) "کیلنڈر میں شامل کرنے کے لیے کوئی آئندہ تاریخ موجود نہیں" else "No upcoming date available to add to calendar.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    // Group hearing history by judge preserving newest-first order
    val courtGroups = remember(item.hearings, c.judgeName) {
        val groups = mutableListOf<Pair<String, List<HearingEntity>>>()
        var currentJudge = ""
        var currentList = mutableListOf<HearingEntity>()
        for (h in item.hearings) {
            val judgeKey = h.judgeName.ifEmpty { c.judgeName.ifEmpty { "Court Proceeding" } }
            if (judgeKey != currentJudge) {
                if (currentList.isNotEmpty()) groups.add(currentJudge to currentList)
                currentJudge = judgeKey
                currentList = mutableListOf(h)
            } else {
                currentList.add(h)
            }
        }
        if (currentList.isNotEmpty()) groups.add(currentJudge to currentList)
        groups
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = c.titleEn,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (c.titleUr.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = c.titleUr,
                                style = UrduSubtitleStyle,
                                color = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    // Category & Case # pills directly in header
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusTagBadge(
                            text = "#${c.caseNo}",
                            bg = Color.White.copy(alpha = 0.16f),
                            fg = Color.White,
                        )
                        if (parsedCat.hasCategory) {
                            StatusTagBadge(
                                text = if (isUrdu) parsedCat.displayUr() else parsedCat.displayEn(),
                                bg = wc.accent.copy(alpha = 0.24f),
                                fg = wc.accent,
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (effectiveDate != null && !isDisposed) {
                        IconButton(
                            onClick = safeAddToCalendar,
                            modifier = Modifier.testTag("detail_calendar_header_button"),
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Add hearing to calendar", tint = Color.White)
                        }
                    }
                    if (c.uuid.isNotBlank()) {
                        IconButton(
                            onClick = safeRefresh,
                            modifier = Modifier.testTag("detail_refresh_button"),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh via UUID (no captcha)", tint = wc.accent)
                        }
                    }
                }
            }
        }

        if (isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = wc.accent,
                trackColor = wc.headerBottom,
            )
        }

        // Animated 3-Tab Pill Switcher (Overview | Timeline | Diary & Notes)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DetailTab.entries.forEachIndexed { idx, tab ->
                    val active = selectedTab == idx
                    val bg by animateColorAsState(
                        targetValue = if (active) wc.activeChipBg else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "detailTabBg",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "detailTabFg",
                    )
                    val tabLabel = if (tab == DetailTab.TIMELINE && item.hearings.isNotEmpty()) {
                        "${if (isUrdu) tab.labelUr else tab.labelEn} (${item.hearings.size})"
                    } else {
                        if (isUrdu) tab.labelUr else tab.labelEn
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable { selectedTab = idx }
                            .testTag("detail_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = fg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero Next Hearing Card always visible at the top
            item(key = "hero") {
                val cardBg = if (isDisposed) wc.successBg else wc.heroCardBg
                val cardFg = if (isDisposed) wc.successText else wc.heroCardInk
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    shadowElevation = if (wc.isDark) 0.dp else 3.dp,
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val kicker = when {
                                isDisposed -> if (isUrdu) "فیصلہ شدہ مقدمہ" else "CASE DECIDED"
                                effectiveDate != null -> "${if (isUrdu) "آئندہ پیشی" else "NEXT HEARING"} · ${CourtDate.relativeLabel(effectiveDate, todayIso, isUrdu).uppercase()}"
                                else -> if (isUrdu) "تاریخ منتظر" else "DATE AWAITED"
                            }
                            Text(
                                text = "● $kicker",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = cardFg.copy(alpha = 0.85f),
                            )
                            StatusTagBadge(
                                text = c.status,
                                bg = Color.White.copy(alpha = 0.48f),
                                fg = cardFg,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
                                isDisposed -> item.disposal?.decisionDate?.let { CourtDate.formatFriendlyDate(it, true, isUrdu) } ?: "Disposed-Off"
                                effectiveDate != null -> CourtDate.formatFriendlyDate(effectiveDate, true, isUrdu)
                                else -> if (isUrdu) "تاریخ منتظر — ریفریش کریں" else "Date awaited: refresh"
                            },
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = cardFg,
                        )
                        if (c.stage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = c.stage,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cardFg,
                                    modifier = Modifier.weight(1f),
                                )
                                if (stageUr.isNotBlank()) {
                                    Text(
                                        text = stageUr,
                                        style = UrduCaptionStyle.copy(fontWeight = FontWeight.Bold),
                                        color = cardFg.copy(alpha = 0.9f),
                                    )
                                }
                            }
                        }
                        if (c.judgeName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = c.judgeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = cardFg.copy(alpha = 0.84f),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DateConfidenceBadge(
                                confidence = dateConfidence,
                                timestampMillis = confidenceTs,
                                isUrdu = isUrdu,
                                isSample = item.isSample,
                                isManualOnly = c.uuid.isBlank() && !item.isSample,
                            )
                            if (c.causeListSerialNo != null) {
                                StatusTagBadge(
                                    text = "Serial #${c.causeListSerialNo}",
                                    bg = Color.Black.copy(alpha = 0.14f),
                                    fg = cardFg,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                if (c.uuid.isNotBlank()) {
                                    append(if (isUrdu) "آخری چیک (UUID): " else "Synced (UUID, no captcha): ")
                                } else if (item.isSample) {
                                    append(if (isUrdu) "نمونہ اندراج · " else "Sample record · ")
                                } else {
                                    append(if (isUrdu) "محفوظ شدہ: " else "Saved locally: ")
                                }
                                append(CourtDate.formatCheckedTimestamp(c.lastCheckedAt, isUrdu))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = cardFg.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            // Change alert banner
            if (c.changedFlag && c.changeMessage.isNotBlank()) {
                item(key = "change_banner") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = wc.warningBg,
                        border = BorderStroke(1.dp, wc.accent),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Update: ${c.changeMessage}",
                                style = MaterialTheme.typography.labelMedium,
                                color = wc.warningText,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearChangeFlag) {
                                Text("Got it", color = wc.warningText)
                            }
                        }
                    }
                }
            }

            // Conflict warning when manual date differs from online date
            if (hasConflict) {
                val manual = item.manualDates.filter { it.date >= todayIso }.minByOrNull { it.date }
                item(key = "conflict_banner") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = wc.dangerBg,
                        border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = wc.dangerText)
                            Column {
                                Text(
                                    text = if (isUrdu) "دو مختلف تاریخیں درج ہیں" else "Two different dates recorded",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = wc.dangerText,
                                )
                                Text(
                                    text = "Online: ${c.nextDate?.let { CourtDate.formatDayMonth(it) }} · Manual diary: ${manual?.date?.let { CourtDate.formatDayMonth(it) }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = wc.dangerText,
                                )
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                // ======================== TAB 0: OVERVIEW ========================
                0 -> {
                    // Compact stat strip
                    item(key = "stat_strip") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DetailStatChip(
                                icon = Icons.Default.History,
                                value = item.hearings.size.toString(),
                                label = if (isUrdu) "پیشیاں" else "Hearings",
                                modifier = Modifier.weight(1f),
                            )
                            DetailStatChip(
                                icon = Icons.Default.AccountBalance,
                                value = courtGroups.size.coerceAtLeast(1).toString(),
                                label = if (isUrdu) "عدالتیں" else "Courts",
                                modifier = Modifier.weight(1f),
                            )
                            DetailStatChip(
                                icon = Icons.Default.Event,
                                value = c.institutionDate?.let { CourtDate.formatDayMonth(it) } ?: "—",
                                label = if (isUrdu) "دائر تاریخ" else "Filed",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Primary Share CTA
                    item(key = "share_cta") {
                        Button(
                            onClick = safeOpenShare,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("share_client_card_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = wc.primaryAction,
                                contentColor = wc.primaryActionContent,
                            ),
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isUrdu) "اردو + انگلش یاددہانی و کارڈ بھیجیں" else "Send Urdu + EN Reminder & Card",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    // Quick Action Strip (Call | Calendar | Notes | Date)
                    item(key = "quick_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (c.clientPhone.isNotBlank()) {
                                QuickActionPill(
                                    icon = Icons.Default.Call,
                                    label = if (isUrdu) "کال" else "Call",
                                    onClick = {
                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.clientPhone}"))
                                        context.startActivity(dial)
                                    },
                                    modifier = Modifier.weight(1f).testTag("call_client_button"),
                                )
                            }
                            if (effectiveDate != null && !isDisposed) {
                                QuickActionPill(
                                    icon = Icons.Default.CalendarMonth,
                                    label = if (isUrdu) "کیلنڈر" else "Calendar",
                                    onClick = safeAddToCalendar,
                                    modifier = Modifier.weight(1f).testTag("add_to_calendar_button"),
                                )
                            }
                            QuickActionPill(
                                icon = Icons.Default.EditNote,
                                label = if (isUrdu) "نوٹس" else "Notes",
                                onClick = { showNoteDialog = true },
                                modifier = Modifier.weight(1f).testTag("edit_notes_button"),
                            )
                            QuickActionPill(
                                icon = Icons.Default.Event,
                                label = if (isUrdu) "تاریخ" else "Date",
                                onClick = { showManualDateDialog = true },
                                modifier = Modifier.weight(1f).testTag("add_manual_date_button"),
                            )
                        }
                    }

                    // 1-tap Mark Verified bar so lawyers can confirm dates after checking court register
                    if (verifyTargetDate.isNotBlank()) {
                        item(key = "verify_bar") {
                            val isVerified = dateConfidence == DateConfidence.VERIFIED
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .clickable(enabled = !isVerified) {
                                        onMarkVerified(verifyTargetDate)
                                    }
                                    .testTag("mark_date_verified_button"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (isVerified) wc.successBg else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isVerified) wc.successText.copy(alpha = 0.45f) else wc.accentBorder,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Verified,
                                            contentDescription = null,
                                            tint = if (isVerified) wc.successText else wc.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (isVerified) {
                                                if (isUrdu) "تاریخ عدالت سے تصدیق شدہ ہے" else "Date confirmed & verified"
                                            } else {
                                                if (isUrdu) "عدالت سے تصدیق کر لی؟ نشان زد کریں" else "Confirmed with court? Mark Verified"
                                            },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isVerified) wc.successText else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    if (!isVerified) {
                                        StatusTagBadge(
                                            text = if (isUrdu) "تصدیق کریں" else "Verify",
                                            bg = wc.accentSoft,
                                            fg = wc.accentSoftText,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Disposal / Prior Decision Detail (ALWAYS shown when present, even if Pending!)
                    item.disposal?.let { disp ->
                        item(key = "disposal_card") {
                            DisposalDetailCard(
                                disposal = disp,
                                isCasePending = !isDisposed,
                                isUrdu = isUrdu,
                            )
                        }
                    }

                    // Case Metadata Grid — strictly hides empty FIR/PS/Offence rows for Civil/Family cases
                    item(key = "metadata_card") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (isUrdu) "مقدمے کی مکمل تفصیل" else "Case Information",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MetaRow(if (isUrdu) "کیس نمبر" else "Case No.", "${c.caseNo} · ${c.districtName}")
                                if (parsedCat.hasCategory) {
                                    MetaRow(
                                        if (isUrdu) "مین زمرہ" else "Main Category",
                                        buildString {
                                            append(parsedCat.mainEn)
                                            if (parsedCat.mainUr.isNotBlank()) append(" (${parsedCat.mainUr})")
                                        },
                                    )
                                }
                                if (parsedCat.hasSubCategory) {
                                    MetaRow(
                                        if (isUrdu) "ذیلی زمرہ" else "Sub-Category",
                                        buildString {
                                            append(parsedCat.subEn)
                                            if (parsedCat.subUr.isNotBlank()) append(" (${parsedCat.subUr})")
                                        },
                                    )
                                }
                                if (c.institutionDate != null) {
                                    MetaRow(
                                        if (isUrdu) "دائر نمبر/تاریخ" else "Instituted",
                                        "${c.institutionNo.ifEmpty { "0" }} / ${CourtDate.toDisplayDmy(c.institutionDate)}",
                                    )
                                }
                                // Only show criminal FIR / Police Station / Offence fields when actually non-empty
                                val hasFirData = c.firNo.isNotBlank() || c.policeStation.isNotBlank() || c.offence.isNotBlank()
                                if (hasFirData) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                    if (c.firNo.isNotBlank()) {
                                        val firStr = if (c.firYear.isNotBlank()) "${c.firNo} / ${c.firYear}" else c.firNo
                                        MetaRow(if (isUrdu) "ایف آئی آر" else "FIR No.", firStr)
                                    }
                                    if (c.policeStation.isNotBlank()) {
                                        MetaRow(if (isUrdu) "تھانہ" else "Police Station", c.policeStation)
                                    }
                                    if (c.offence.isNotBlank()) {
                                        MetaRow(if (isUrdu) "دفعہ / جرم" else "Offence", c.offence)
                                    }
                                }
                                if (c.causeListSerialNo != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (isUrdu) "کاز لسٹ سیریل" else "Cause list serial",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        StatusTagBadge(
                                            "Sr #${c.causeListSerialNo}${c.causeListDateIso?.let { " · ${CourtDate.formatDayMonth(it)}" }.orEmpty()}",
                                            wc.infoBg,
                                            wc.infoText,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Preview of latest 2 hearings with jump to full Timeline tab
                    if (item.hearings.isNotEmpty()) {
                        item(key = "timeline_preview") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (isUrdu) "تازہ کاروائی" else "Recent Proceedings",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                        TextButton(onClick = { selectedTab = 1 }) {
                                            Text(
                                                text = if (isUrdu) "سب دیکھیں (${item.hearings.size})" else "View all (${item.hearings.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        }
                                    }
                                    TimelineNodeList(
                                        rows = item.hearings.take(3),
                                        isUrdu = isUrdu,
                                    )
                                }
                            }
                        }
                    }
                }

                // ======================== TAB 1: FULL TIMELINE ========================
                1 -> {
                    item.disposal?.let { disp ->
                        item(key = "timeline_disposal") {
                            DisposalDetailCard(
                                disposal = disp,
                                isCasePending = !isDisposed,
                                isUrdu = isUrdu,
                            )
                        }
                    }

                    if (courtGroups.isEmpty()) {
                        item(key = "timeline_empty") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                                    Text(
                                        text = if (isUrdu) "ابھی تک کوئی کاروائی محفوظ نہیں" else "No proceeding history yet",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = if (isUrdu) "آن لائن تفصیل حاصل کرنے کے لیے ریفریش کریں۔" else "Tap refresh above to pull the latest history from dsj.punjab.gov.pk.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        // Current court always expanded
                        val currentGroup = courtGroups.first()
                        item(key = "court_current") {
                            CourtTimelineCard(
                                judge = currentGroup.first,
                                rows = currentGroup.second,
                                isCurrent = true,
                                isUrdu = isUrdu,
                            )
                        }

                        if (courtGroups.size > 1) {
                            val earlierGroups = courtGroups.drop(1)
                            item(key = "earlier_toggle") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .clickable { expandEarlierCourts = !expandEarlierCourts }
                                        .testTag("toggle_earlier_courts"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = wc.accentSoft,
                                    border = BorderStroke(1.dp, wc.accentBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = if (isUrdu) "پچھلی عدالتیں / ٹرانسفر ہسٹری (${earlierGroups.size})" else "Earlier courts / Transfers (${earlierGroups.size})",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = wc.accentSoftText,
                                            )
                                        }
                                        Icon(
                                            imageVector = if (expandEarlierCourts) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Toggle earlier courts",
                                            tint = wc.accentSoftText,
                                        )
                                    }
                                }
                            }
                            item(key = "earlier_list") {
                                AnimatedVisibility(visible = expandEarlierCourts) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        earlierGroups.forEach { (judge, rows) ->
                                            CourtTimelineCard(
                                                judge = judge,
                                                rows = rows,
                                                isCurrent = false,
                                                isUrdu = isUrdu,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ======================== TAB 2: DIARY & NOTES ========================
                2 -> {
                    item(key = "private_notes_card") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showNoteDialog = true },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, wc.accentBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isUrdu) "وکیل کی نجی ڈائری" else "Private Lawyer Diary",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    TextButton(onClick = { showNoteDialog = true }) {
                                        Text(if (isUrdu) "ترمیم کریں" else "Edit")
                                    }
                                }
                                val hasAny = c.clientName.isNotBlank() || c.mySide.isNotBlank() || c.notes.isNotBlank() || c.feeNote.isNotBlank() || c.tag.isNotBlank()
                                if (!hasAny) {
                                    Text(
                                        text = if (isUrdu) "کلائنٹ کا نام، فون، فیس اور کیس نوٹس شامل کرنے کے لیے ٹیپ کریں۔" else "Tap Edit to record client name, phone, party side, fee note, and private strategy notes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    if (c.clientName.isNotBlank()) {
                                        MetaRow(
                                            if (isUrdu) "کلائنٹ" else "Client",
                                            "${c.clientName}${if (c.clientPhone.isNotBlank()) " · ${c.clientPhone}" else ""}",
                                        )
                                    }
                                    if (c.mySide.isNotBlank()) MetaRow(if (isUrdu) "میری جانب" else "My side", c.mySide)
                                    if (c.tag.isNotBlank()) MetaRow(if (isUrdu) "ٹیگ" else "Tag", c.tag)
                                    if (c.feeNote.isNotBlank()) MetaRow(if (isUrdu) "فیس نوٹ" else "Fee note", c.feeNote)
                                    if (c.notes.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = c.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(12.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "manual_dates_card") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isUrdu) "دستی تاریخیں (آف لائن ڈائری)" else "Manual Diary Dates",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    TextButton(onClick = { showManualDateDialog = true }) {
                                        Text(if (isUrdu) "+ تاریخ" else "+ Add date")
                                    }
                                }
                                if (item.manualDates.isEmpty()) {
                                    Text(
                                        text = if (isUrdu) "اگر عدالت نے تاریخ دی ہے اور آن لائن ابھی اپلوڈ نہیں ہوئی تو یہاں درج کریں۔" else "Add a court-announced date here before it appears on dsj.punjab.gov.pk.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    item.manualDates.forEach { md ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    CourtDate.formatFriendlyDate(md.date, true, isUrdu),
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                )
                                                if (md.note.isNotBlank()) {
                                                    Text(md.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            IconButton(onClick = { onDeleteManualDate(md.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete manual date", tint = wc.dangerText)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "remove_case") {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("delete_case_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.5f)),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = wc.dangerText, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isUrdu) "ڈائری سے حذف کریں" else "Remove from diary", color = wc.dangerText)
                        }
                    }
                }
            }

            item(key = "footer") {
                UnofficialDisclaimerFooter(isUrdu = isUrdu)
            }
        }
    }

    if (showShareSheet) {
        ShareLawyerCardSheet(
            item = item,
            lawyer = settings,
            onShareImage = onShareImage,
            onShareText = onShareText,
            onAddToCalendar = if (effectiveDate != null && !isDisposed) safeAddToCalendar else null,
            onDismiss = { showShareSheet = false },
        )
    }

    if (showNoteDialog) {
        var clientName by remember { mutableStateOf(c.clientName) }
        var clientPhone by remember { mutableStateOf(c.clientPhone) }
        var mySide by remember { mutableStateOf(c.mySide) }
        var tag by remember { mutableStateOf(c.tag) }
        var feeNote by remember { mutableStateOf(c.feeNote) }
        var notes by remember { mutableStateOf(c.notes) }
        var archived by remember { mutableStateOf(c.archived) }

        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Client & Lawyer Notes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Client name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = clientPhone, onValueChange = { clientPhone = it }, label = { Text("Client phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mySide, onValueChange = { mySide = it }, label = { Text("My side (e.g. Defence / Petitioner)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text("Tag (e.g. Bail, Urgent, Family)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = feeNote, onValueChange = { feeNote = it }, label = { Text("Fee note (private)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Case notes") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Archive case")
                        Switch(checked = archived, onCheckedChange = { archived = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveLawyerFields(clientName, clientPhone, mySide, notes, feeNote, tag, archived)
                        showNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } },
        )
    }

    if (showManualDateDialog) {
        var rawDate by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualDateDialog = false },
            title = { Text("Add court date (not yet online)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rawDate,
                        onValueChange = { rawDate = it },
                        label = { Text("Date (DD-MM-YYYY)") },
                        placeholder = { Text("e.g. 22-01-2027") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        placeholder = { Text("e.g. Judge announced in court") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddManualDate(rawDate, note)
                        showManualDateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Text("Save date")
                }
            },
            dismissButton = { TextButton(onClick = { showManualDateDialog = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove this case?") },
            text = { Text("This deletes the local copy of #${c.caseNo} and its notes from this phone.") },
            confirmButton = {
                Button(
                    onClick = safeDelete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.dangerText,
                        contentColor = if (wc.isDark) Color(0xFF280B0F) else Color.White,
                    ),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DetailStatChip(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, contentDescription = null, tint = WakeelColors.accent, modifier = Modifier.size(16.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DisposalDetailCard(
    disposal: DisposalEntity,
    isCasePending: Boolean,
    isUrdu: Boolean,
) {
    val wc = WakeelColors
    val bg = if (isCasePending) wc.warningBg else wc.successBg.copy(alpha = if (wc.isDark) 0.92f else 0.78f)
    val fg = if (isCasePending) wc.warningText else wc.successText
    val typeUr = CourtTaxonomy.disposalTypeUrdu(disposal.decisionType)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Gavel, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Text(
                        text = when {
                            isCasePending -> if (isUrdu) "پچھلا فیصلہ / ڈسپوزل ریکارڈ" else "Prior Disposal Detail"
                            else -> if (isUrdu) "فیصلہ کی تفصیل" else "Disposal Detail"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                    )
                }
                if (isCasePending) {
                    StatusTagBadge(
                        text = if (isUrdu) "مقدمہ ابھی زیرِ سماعت" else "Active / Pending",
                        bg = Color.White.copy(alpha = 0.45f),
                        fg = fg,
                    )
                }
            }
            if (disposal.decidedBy.isNotBlank()) MetaRow(if (isUrdu) "فیصلہ کنندہ" else "Decided by", disposal.decidedBy, fg)
            disposal.decisionDate?.let {
                MetaRow(if (isUrdu) "تاریخ فیصلہ" else "Decision date", CourtDate.formatFriendlyDate(it, true, isUrdu), fg)
            }
            if (disposal.decisionType.isNotBlank()) {
                val typeStr = if (typeUr.isNotBlank()) "${disposal.decisionType} ($typeUr)" else disposal.decisionType
                MetaRow(if (isUrdu) "نوعیت فیصلہ" else "Decision type", typeStr, fg)
            }
            if (disposal.result.isNotBlank()) MetaRow(if (isUrdu) "نتیجہ" else "Result", disposal.result, fg)
            if (disposal.shortOrder.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = if (wc.isDark) 0.1f else 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isUrdu) "مختصر حکم" else "SHORT ORDER",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = fg.copy(alpha = 0.8f),
                        )
                        Text(
                            text = disposal.shortOrder,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CourtTimelineCard(
    judge: String,
    rows: List<HearingEntity>,
    isCurrent: Boolean,
    isUrdu: Boolean,
) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isCurrent) wc.accentBorder else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isCurrent) wc.accentSoft else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = if (isCurrent) wc.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = judge,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isCurrent) {
                            "${if (isUrdu) "موجودہ عدالت" else "Current Court"} · ${rows.size} ${if (rows.size == 1) "hearing" else "hearings"}"
                        } else {
                            "${if (isUrdu) "سابقہ عدالت" else "Previous Court"} · ${rows.size} ${if (rows.size == 1) "hearing" else "hearings"}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TimelineNodeList(rows = rows, isUrdu = isUrdu)
        }
    }
}

@Composable
private fun TimelineNodeList(
    rows: List<HearingEntity>,
    isUrdu: Boolean,
) {
    val wc = WakeelColors
    Column(modifier = Modifier.fillMaxWidth()) {
        rows.forEachIndexed { idx, h ->
            val isLast = idx == rows.lastIndex
            val isNewest = idx == 0
            val stageUr = CourtTaxonomy.stageUrdu(h.stage)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Vertical connector + Sr # circle badge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(30.dp).fillMaxHeight(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isNewest) wc.accent else MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (h.srNo > 0) h.srNo.toString() else "•",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                            ),
                            color = if (isNewest) wc.accentInk else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .weight(1f)
                                .padding(vertical = 2.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }

                // Hearing details
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else 14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = CourtDate.formatFriendlyDate(h.date, true, isUrdu),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (isNewest) {
                            StatusTagBadge(
                                text = if (isUrdu) "تازہ ترین" else "LATEST",
                                bg = wc.accentSoft,
                                fg = wc.accentSoftText,
                            )
                        }
                    }
                    Text(
                        text = h.stage.ifEmpty { if (isUrdu) "کاروائی" else "Proceeding" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (stageUr.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = stageUr,
                                style = UrduCaptionStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (h.shortOrder.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = wc.infoBg,
                            border = BorderStroke(1.dp, wc.infoText.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text(
                                    text = if (isUrdu) "مختصر حکم" else "SHORT ORDER",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                    color = wc.infoText.copy(alpha = 0.8f),
                                )
                                Text(
                                    text = h.shortOrder,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = wc.infoText,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor.copy(alpha = 0.72f),
            modifier = Modifier.width(106.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            modifier = Modifier.weight(1f),
        )
    }
}
