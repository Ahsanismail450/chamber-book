package com.example.ui.screens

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CourtDate
import com.example.data.SettingsEntity
import com.example.ui.components.ClashWarningBanner
import com.example.ui.components.HearingCaseCard
import com.example.ui.components.IosWheelCalendarCard
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.state.FilteredCasesSummary
import com.example.ui.theme.WakeelColors

@Composable
fun CalendarScreen(
    summary: FilteredCasesSummary,
    settings: SettingsEntity,
    initialSelectedDateIso: String? = null,
    onOpenCase: (Long) -> Unit,
    adSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val isUrdu = settings.language == "ur"
    val todayIso = remember { CourtDate.todayIso() }
    val (initYear, _) = remember { CourtDate.currentYearMonth() }
    val yearRange = remember(initYear) { (initYear - 2)..(initYear + 5) }

    var selectedDateIso by remember(initialSelectedDateIso) {
        mutableStateOf(initialSelectedDateIso ?: todayIso)
    }

    val casesByDate = remember(summary.allCases, todayIso) {
        summary.allCases
            .filter { !it.caseEntity.archived && !it.caseEntity.status.contains("disposed", true) }
            .groupBy { it.effectiveNextDate(todayIso) }
            .filterKeys { it != null }
            .mapKeys { it.key!! }
    }
    val hearingCountsByDate = remember(casesByDate) {
        casesByDate.mapValues { it.value.size }
    }
    val upcomingHearingDates = remember(casesByDate, todayIso) {
        casesByDate.keys
            .filter { it >= todayIso }
            .sorted()
            .take(8)
    }
    val selectedDayCases = remember(casesByDate, selectedDateIso) {
        casesByDate[selectedDateIso].orEmpty()
    }
    val selectedDayClash = summary.clashesByDate[selectedDateIso]

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = CourtDate.formatFriendlyDate(selectedDateIso, includeYear = true, isUrdu = isUrdu),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = if (isUrdu) {
                            "${CourtDate.relativeLabel(selectedDateIso, todayIso, true)} · تاریخ گھمائیں"
                        } else {
                            "${CourtDate.relativeLabel(selectedDateIso, todayIso, false)} · Spin wheel to pick date"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.76f),
                    )
                }
                if (selectedDateIso != todayIso) {
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { selectedDateIso = todayIso }
                            .padding(vertical = 8.dp)
                            .testTag("calendar_jump_today"),
                        shape = RoundedCornerShape(999.dp),
                        color = wc.accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, wc.accent.copy(alpha = 0.7f)),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isUrdu) "آج" else "Today",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = wc.accent,
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // iPhone-style 3D cylindrical Day / Month / Year wheel calendar
            item(key = "wheel_calendar", contentType = "calendar") {
                IosWheelCalendarCard(
                    selectedDateIso = selectedDateIso,
                    yearRange = yearRange,
                    hearingCountsByDate = hearingCountsByDate,
                    clashDates = summary.clashesByDate.keys,
                    isUrdu = isUrdu,
                    onDateSelected = { selectedDateIso = it },
                )
            }

            // One-tap Upcoming Hearing date pills that smoothly spin the wheel straight to court dates
            if (upcomingHearingDates.isNotEmpty()) {
                item(key = "upcoming_jump_pills", contentType = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        upcomingHearingDates.forEach { dateIso ->
                            val isSelected = dateIso == selectedDateIso
                            val count = hearingCountsByDate[dateIso] ?: 0
                            val isClash = summary.clashesByDate.containsKey(dateIso)
                            Surface(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable { selectedDateIso = dateIso }
                                    .testTag("calendar_quick_date_$dateIso"),
                                shape = RoundedCornerShape(24.dp),
                                color = when {
                                    isSelected -> wc.activeChipBg
                                    isClash -> wc.dangerBg
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = when {
                                        isSelected -> wc.activeChipBorder
                                        isClash -> wc.dangerText.copy(alpha = 0.5f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isClash -> wc.dangerText
                                                    isSelected -> if (wc.isDark) wc.activeChipText else wc.accent
                                                    else -> wc.accent
                                                },
                                            ),
                                    )
                                    Text(
                                        text = if (dateIso == todayIso) {
                                            if (isUrdu) "آج" else "Today"
                                        } else {
                                            CourtDate.formatDayMonth(dateIso)
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = when {
                                            isSelected -> wc.activeChipText
                                            isClash -> wc.dangerText
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                    Text(
                                        text = "· $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isSelected -> wc.activeChipText.copy(alpha = 0.8f)
                                            isClash -> wc.dangerText.copy(alpha = 0.85f)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Selected Day Heading
            item(key = "day_header", contentType = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isUrdu) "منتخب تاریخ کی پیشیاں" else "Scheduled hearings",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${selectedDayCases.size} ${if (selectedDayCases.size == 1) "hearing" else "hearings"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (selectedDayClash != null) {
                item(key = "day_clash", contentType = "banner") {
                    ClashWarningBanner(clashes = listOf(selectedDayClash), isUrdu = isUrdu)
                }
            }

            if (selectedDayCases.isEmpty()) {
                item(key = "day_empty", contentType = "empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(
                            modifier = Modifier.padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isUrdu) "اس تاریخ پر کوئی پیشی نہیں۔" else "No hearings scheduled on this date.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = selectedDayCases,
                    key = { it.caseEntity.id },
                    contentType = { "case" },
                ) { item ->
                    HearingCaseCard(
                        item = item,
                        hasClash = selectedDayClash != null,
                        isUrdu = isUrdu,
                        todayIso = todayIso,
                        onClick = { onOpenCase(item.caseEntity.id) },
                    )
                }
            }

            if (adSlot != null) {
                item(key = "sponsored_footer", contentType = "ad") {
                    adSlot()
                }
            }

            item(key = "footer", contentType = "footer") {
                UnofficialDisclaimerFooter(isUrdu = isUrdu)
            }
        }
    }
}
