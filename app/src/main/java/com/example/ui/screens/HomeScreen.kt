package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.share.MessageLanguage
import com.example.ui.components.AlertsBottomSheet
import com.example.ui.components.ClashWarningBanner
import com.example.ui.components.DiaryCard
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.EmptyDiaryState
import com.example.ui.components.FilterBottomSheet
import com.example.ui.components.HearingCaseCard
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.ShareLawyerCardSheet
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.components.UpNextHeroCard
import com.example.ui.state.AlertAction
import com.example.ui.state.CaseFilters
import com.example.ui.state.FilteredCasesSummary
import com.example.ui.state.QuickFilter
import com.example.ui.state.RefreshProgress
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.UrduHeaderStyle
import com.example.ui.theme.WakeelColors

@Composable
fun HomeScreen(
    summary: FilteredCasesSummary,
    filters: CaseFilters,
    searchQuery: String,
    settings: SettingsEntity,
    refreshProgress: RefreshProgress,
    onSearchChange: (String) -> Unit,
    onQuickFilterChange: (QuickFilter) -> Unit,
    onApplyFilters: (CaseFilters) -> Unit,
    onResetFilters: () -> Unit,
    onRefreshAll: () -> Unit,
    onRefreshSingle: (Long) -> Unit,
    onCancelRefresh: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVisitingCard: () -> Unit,
    onOpenCauseList: () -> Unit,
    onOpenCase: (Long) -> Unit,
    onAddCaseClick: () -> Unit,
    onLoadSampleCases: () -> Unit,
    onClearSampleCases: () -> Unit,
    onShareImage: (CaseWithDetails, CardTheme, MessageLanguage) -> Unit,
    onShareText: (CaseWithDetails, MessageLanguage) -> Unit,
    onSendTestPush: () -> Unit,
    signedInDisplayName: String = "",
    planBadgeLabel: String = "",
    onOpenChamber: () -> Unit = {},
    onOpenPlans: () -> Unit = {},
    adSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val isUrdu = settings.language == "ur"
    val todayIso = remember { CourtDate.todayIso() }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var heroShareItem by remember { mutableStateOf<CaseWithDetails?>(null) }

    val safeRefreshAll = rememberDebouncedClick(windowMs = 700L, onClick = onRefreshAll)
    val safeOpenCauseList = rememberDebouncedClick(onClick = onOpenCauseList)
    val safeOpenChamber = rememberDebouncedClick(onClick = onOpenChamber)
    val safeOpenPlans = rememberDebouncedClick(onClick = onOpenPlans)
    val safeToggleLanguage = rememberDebouncedClick(windowMs = 300L, onClick = onToggleLanguage)

    val hasSampleCases = remember(summary.allCases) {
        summary.allCases.any { it.isSample }
    }
    val hasOnlinePending = remember(summary.allCases) {
        summary.allCases.any { !it.caseEntity.archived && !it.caseEntity.status.contains("disposed", true) && it.caseEntity.uuid.isNotBlank() && !it.isSample }
    }
    val isStale = remember(summary.stats.latestCheckedAt, hasOnlinePending) {
        hasOnlinePending && CourtDate.isOlderThanHours(summary.stats.latestCheckedAt, 24)
    }
    val grouped = remember(summary.filteredCases, todayIso) {
        summary.filteredCases.groupBy { it.effectiveNextDate(todayIso) }
    }
    val heroItem = summary.nextUpcomingCase

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val lawyerHeaderTitle = remember(settings.lawyerName, signedInDisplayName, isUrdu) {
                    val raw = settings.lawyerName.ifBlank { signedInDisplayName }.trim()
                    when {
                        raw.isBlank() && isUrdu -> "میری ڈائری"
                        raw.isBlank() -> "My Hearings"
                        raw.startsWith("Adv.", ignoreCase = true) ||
                            raw.startsWith("Adv ", ignoreCase = true) ||
                            raw.startsWith("ایڈووکیٹ") -> raw
                        isUrdu -> raw
                        else -> "Adv. $raw"
                    }
                }
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isUrdu && settings.lawyerName.isBlank() && signedInDisplayName.isBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = lawyerHeaderTitle,
                                    style = UrduHeaderStyle,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        } else {
                            Text(
                                text = lawyerHeaderTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    lineHeight = 24.sp,
                                    letterSpacing = (-0.3).sp,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }

                        // Always-visible plan tier badge (CHAMBER, PRO, or FREE)
                        val badgeText = planBadgeLabel.ifBlank { "FREE" }
                        val isChamberBadge = badgeText.equals("CHAMBER", ignoreCase = true)
                        val isProBadge = badgeText.equals("PRO", ignoreCase = true)

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    onClick = if (isChamberBadge) safeOpenChamber else safeOpenPlans,
                                )
                                .testTag("home_header_plan_badge"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = when {
                                    isChamberBadge -> ChamberGold.copy(alpha = 0.28f)
                                    isProBadge -> wc.accent.copy(alpha = 0.26f)
                                    else -> Color.White.copy(alpha = 0.16f)
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = when {
                                        isChamberBadge -> ChamberGold
                                        isProBadge -> wc.accent
                                        else -> Color.White.copy(alpha = 0.5f)
                                    },
                                ),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
                                ) {
                                    if (isChamberBadge || isProBadge) {
                                        Text(
                                            text = "★",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (isChamberBadge) ChamberGold else wc.accent,
                                        )
                                    }
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.4.sp,
                                        ),
                                        color = when {
                                            isChamberBadge -> ChamberGold
                                            isProBadge -> wc.accent
                                            else -> Color.White
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "${CourtDate.formatFriendlyDate(todayIso, includeYear = false, isUrdu = isUrdu)} · ${
                            if (isUrdu) "چیک کیا: " else "Checked: "
                        }${CourtDate.formatCheckedTimestamp(summary.stats.latestCheckedAt, isUrdu)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Internal Alerts bell with live badge count
                    IconButton(
                        onClick = { showAlertsSheet = true },
                        modifier = Modifier.testTag("alerts_bell_button"),
                    ) {
                        Box {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Internal alerts",
                                tint = if (summary.alerts.isNotEmpty()) ChamberGold else Color.White,
                            )
                            if (summary.alerts.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFDC2626)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = summary.alerts.size.coerceAtMost(9).toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = safeToggleLanguage,
                        modifier = Modifier.testTag("toggle_language_button"),
                    ) {
                        Icon(Icons.Outlined.Translate, contentDescription = "Switch language", tint = Color.White)
                    }
                    IconButton(
                        onClick = safeRefreshAll,
                        modifier = Modifier.testTag("refresh_all_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh all pending cases", tint = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = if (isUrdu) "نام، کیس نمبر یا ایف آئی آر تلاش کریں" else "Search name, Urdu title, case # or FIR",
                        style = MaterialTheme.typography.bodyMedium,
                        color = wc.searchFieldPlaceholder,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = wc.searchFieldPlaceholder)
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = wc.searchFieldPlaceholder)
                            }
                        }
                        IconButton(
                            onClick = { showFilterSheet = true },
                            modifier = Modifier.testTag("open_filters_button"),
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = "Filter cases",
                                    tint = if (filters.activeFacetCount > 0) wc.accent else wc.searchFieldText,
                                )
                                if (filters.activeFacetCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(wc.accent),
                                    )
                                }
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = wc.searchFieldBg,
                    unfocusedContainerColor = wc.searchFieldBg,
                    focusedBorderColor = wc.accent,
                    unfocusedBorderColor = if (wc.isDark) MaterialTheme.colorScheme.outline else Color.Transparent,
                    focusedTextColor = wc.searchFieldText,
                    unfocusedTextColor = wc.searchFieldText,
                    cursorColor = wc.accent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_input"),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        AnimatedVisibility(visible = refreshProgress.isRunning) {
            Surface(modifier = Modifier.fillMaxWidth(), color = wc.warningBg) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (refreshProgress.total > 1) {
                                "Refreshing ${refreshProgress.current} of ${refreshProgress.total} (#${refreshProgress.currentCaseNo})"
                            } else {
                                "Refreshing court status..."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = wc.warningText,
                        )
                        TextButton(onClick = onCancelRefresh) {
                            Text("Cancel", color = wc.warningText, fontWeight = FontWeight.Bold)
                        }
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (refreshProgress.total > 0) refreshProgress.current.toFloat() / refreshProgress.total.toFloat() else 0f
                        },
                        modifier = Modifier.fillMaxWidth(),
                        color = wc.accent,
                        trackColor = wc.warningText.copy(alpha = 0.25f),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Instant Top-of-Screen Snapshot: [Today] [Tomorrow] [7 Days]
            if (summary.allCases.isNotEmpty()) {
                item(key = "stats_row", contentType = "stats") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatCounterPill(
                            label = if (isUrdu) "آج" else "Today",
                            count = summary.stats.todayCount,
                            isSelected = filters.quickFilter == QuickFilter.TODAY,
                            onClick = {
                                onQuickFilterChange(
                                    if (filters.quickFilter == QuickFilter.TODAY) QuickFilter.ALL_UPCOMING else QuickFilter.TODAY,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        StatCounterPill(
                            label = if (isUrdu) "کل" else "Tomorrow",
                            count = summary.stats.tomorrowCount,
                            isSelected = filters.quickFilter == QuickFilter.TOMORROW,
                            onClick = {
                                onQuickFilterChange(
                                    if (filters.quickFilter == QuickFilter.TOMORROW) QuickFilter.ALL_UPCOMING else QuickFilter.TOMORROW,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        StatCounterPill(
                            label = if (isUrdu) "اگلے 7 دن" else "7 Days",
                            count = summary.stats.weekCount,
                            isSelected = filters.quickFilter == QuickFilter.THIS_WEEK,
                            onClick = {
                                onQuickFilterChange(
                                    if (filters.quickFilter == QuickFilter.THIS_WEEK) QuickFilter.ALL_UPCOMING else QuickFilter.THIS_WEEK,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Most Important Hearing ALWAYS ON TOP (zero taps to see date, court & share!)
            if (heroItem != null && searchQuery.isBlank() && filters.activeFacetCount == 0 && filters.quickFilter == QuickFilter.ALL_UPCOMING) {
                val heroDate = heroItem.effectiveNextDate(todayIso)
                item(key = "hero_card", contentType = "hero") {
                    UpNextHeroCard(
                        item = heroItem,
                        todayIso = todayIso,
                        isUrdu = isUrdu,
                        hasClash = heroDate != null && summary.clashesByDate.containsKey(heroDate),
                        onOpen = { onOpenCase(heroItem.caseEntity.id) },
                        onQuickShare = { heroShareItem = heroItem },
                        onQuickRefresh = { onRefreshSingle(heroItem.caseEntity.id) },
                    )
                }
            }

            if (hasSampleCases) {
                item(key = "sample_banner", contentType = "banner") {
                    DiaryNoticeBanner(
                        title = if (isUrdu) "نمونہ مقدمات دکھائے جا رہے ہیں" else "Viewing sample cases",
                        text = if (isUrdu) {
                            "فوجداری، سول اور فیملی کی ٹائم لائن، اردو مراحل اور فلٹرز آزمائیں۔"
                        } else {
                            "Explore timelines, Urdu stages, CNSA/FIR search & date confidence badges."
                        },
                        tone = DiaryNoticeTone.INFO,
                        actionLabel = if (isUrdu) "ہٹائیں" else "Clear samples",
                        onAction = onClearSampleCases,
                    )
                }
            }

            if (isStale && !refreshProgress.isRunning) {
                item(key = "stale_banner", contentType = "banner") {
                    DiaryNoticeBanner(
                        text = if (isUrdu) "آن لائن تاریخیں 24 گھنٹے سے پرانی ہیں — ریفریش یا تصدیق کریں" else "Saved dates over 24h old — refresh (best-effort) or verify",
                        tone = DiaryNoticeTone.WARNING,
                        actionLabel = "Refresh",
                        onAction = safeRefreshAll,
                    )
                }
            }

            if (summary.clashesByDate.isNotEmpty()) {
                item(key = "clash_banner", contentType = "banner") {
                    ClashWarningBanner(
                        clashes = summary.clashesByDate.values.toList(),
                        isUrdu = isUrdu,
                    )
                }
            }

            // Quick filter pills + Cause list serial lookup shortcut
            item(key = "quick_filters", contentType = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickFilter.entries.forEach { qf ->
                        val active = filters.quickFilter == qf
                        val chipBg by animateColorAsState(
                            targetValue = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surface,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "quickFilterBg",
                        )
                        val chipText by animateColorAsState(
                            targetValue = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "quickFilterText",
                        )
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { onQuickFilterChange(qf) }
                                .testTag("quick_filter_${qf.name.lowercase()}"),
                            shape = RoundedCornerShape(24.dp),
                            color = chipBg,
                            border = BorderStroke(1.dp, if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outline),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isUrdu) qf.labelUr else qf.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = chipText,
                                )
                            }
                        }
                    }
                    if (summary.allCases.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clickable(onClick = safeOpenCauseList)
                                .testTag("open_causelist_button"),
                            shape = RoundedCornerShape(24.dp),
                            color = wc.accentSoft,
                            border = BorderStroke(1.dp, wc.accentBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.FormatListNumbered, contentDescription = "Cause list serial lookup", tint = wc.accentSoftText, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (isUrdu) "سیریل نمبر" else "Serial #",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = wc.accentSoftText,
                                )
                            }
                        }
                    }
                }
            }

            // 1-tap Category Breakdown Pill Strip
            if (summary.categoryCounts.size >= 1) {
                item(key = "category_strip", contentType = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        summary.categoryCounts.forEach { (mainEn, count) ->
                            val active = filters.mainCategory.equals(mainEn, ignoreCase = true)
                            val parsed = CourtTaxonomy.parseCategory(mainEn)
                            val label = if (isUrdu && parsed.mainUr.isNotBlank()) parsed.mainUr else mainEn
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable {
                                        onApplyFilters(
                                            filters.copy(
                                                mainCategory = if (active) null else mainEn,
                                                subCategory = null,
                                            ),
                                        )
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) wc.activeChipBg else wc.accentSoft.copy(alpha = 0.7f),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) wc.activeChipBorder else wc.accentBorder.copy(alpha = 0.7f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (active) wc.activeChipText else wc.accentSoftText,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (active) wc.accent else wc.accentSoftText,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filters.activeFacetCount > 0) {
                item(key = "active_facets", contentType = "banner") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${filters.activeFacetCount} active filter(s)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = onResetFilters) { Text("Clear filters") }
                    }
                }
            }

            if (summary.allCases.isEmpty()) {
                item(key = "empty_diary", contentType = "empty") {
                    EmptyDiaryState(
                        isUrdu = isUrdu,
                        onAddCaseClick = onAddCaseClick,
                        onLoadSampleCases = onLoadSampleCases,
                    )
                }
            } else if (summary.filteredCases.isEmpty()) {
                item(key = "empty_filter", contentType = "empty") {
                    DiaryCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (isUrdu) "اس فلٹر میں کوئی مقدمہ نہیں ملا" else "No hearings match this filter",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            TextButton(onClick = {
                                onQuickFilterChange(QuickFilter.ALL_UPCOMING)
                                onResetFilters()
                            }) {
                                Text(if (isUrdu) "تمام مقدمات دکھائیں" else "Show all upcoming")
                            }
                        }
                    }
                }
            } else {
                grouped.forEach { (dateIso, dayItems) ->
                    item(key = "hdr_${dateIso ?: "none"}", contentType = "header") {
                        val headerText = if (dateIso != null) {
                            "${CourtDate.dayOfWeekHeader(dateIso, isUrdu)}  ·  ${CourtDate.relativeLabel(dateIso, todayIso, isUrdu)}"
                        } else if (filters.quickFilter == QuickFilter.DISPOSED) {
                            if (isUrdu) "فیصلہ شدہ مقدمات" else "Disposed Cases"
                        } else {
                            if (isUrdu) "تاریخ منتظر — ریفریش کریں" else "Date awaited — refresh"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = headerText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (dateIso != null && summary.clashesByDate.containsKey(dateIso)) {
                                Text(
                                    text = if (isUrdu) "مختلف عدالتیں" else "Multiple courts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    items(
                        items = dayItems,
                        key = { it.caseEntity.id },
                        contentType = { "case" },
                    ) { item ->
                        HearingCaseCard(
                            item = item,
                            hasClash = dateIso != null && summary.clashesByDate.containsKey(dateIso),
                            isUrdu = isUrdu,
                            todayIso = todayIso,
                            onClick = { onOpenCase(item.caseEntity.id) },
                        )
                    }
                }
            }

            if (adSlot != null) {
                item(key = "sponsored_footer", contentType = "ad") {
                    adSlot()
                }
            }

            item(key = "footer", contentType = "footer") {
                UnofficialDisclaimerFooter(isUrdu = isUrdu)
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            allCases = summary.allCases,
            currentFilters = filters,
            onApply = onApplyFilters,
            onReset = onResetFilters,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showAlertsSheet) {
        AlertsBottomSheet(
            alerts = summary.alerts,
            isUrdu = isUrdu,
            onOpenCase = onOpenCase,
            onTriggerAction = { alert ->
                when (alert.actionType) {
                    AlertAction.REFRESH_ALL -> onRefreshAll()
                    AlertAction.OPEN_SETTINGS -> onOpenSettings()
                    else -> Unit
                }
            },
            onSendTestPush = onSendTestPush,
            onDismiss = { showAlertsSheet = false },
        )
    }

    heroShareItem?.let { shareItem ->
        ShareLawyerCardSheet(
            item = shareItem,
            lawyer = settings,
            onShareImage = { theme, mode -> onShareImage(shareItem, theme, mode) },
            onShareText = { mode -> onShareText(shareItem, mode) },
            onAddToCalendar = if (shareItem.effectiveNextDate(todayIso) != null && !shareItem.caseEntity.status.contains("disposed", true)) {
                { CourtTaxonomy.launchCalendarInsert(context, shareItem, todayIso, settings.hearingTimeHour) }
            } else null,
            onDismiss = { heroShareItem = null },
        )
    }
}

@Composable
private fun StatCounterPill(
    label: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val bg by animateColorAsState(
        targetValue = if (isSelected) wc.activeChipBg else MaterialTheme.colorScheme.surface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "statPillBg",
    )
    val countColor by animateColorAsState(
        targetValue = if (isSelected) {
            if (wc.isDark) wc.activeChipText else ChamberGold
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "statPillCount",
    )
    Surface(
        modifier = modifier
            .height(54.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, if (isSelected) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = countColor,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
