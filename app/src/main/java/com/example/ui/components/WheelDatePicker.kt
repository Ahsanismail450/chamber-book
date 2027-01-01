package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CourtDate
import com.example.ui.theme.WakeelColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Reusable iPhone-style 3D cylindrical wheel date picker tailored for court hearing schedules.
 * Highlights days and months that contain saved hearings (gold dot) or court clashes (red dot)
 * and delivers subtle haptic ticks while spinning.
 */
@Composable
fun IosWheelCalendarCard(
    selectedDateIso: String,
    yearRange: IntRange,
    hearingCountsByDate: Map<String, Int>,
    clashDates: Set<String>,
    isUrdu: Boolean,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val cardBg = MaterialTheme.colorScheme.surface
    val parts = remember(selectedDateIso) {
        CourtDate.parseDateTriple(selectedDateIso) ?: CourtDate.currentYearMonth().let { Triple(it.first, it.second, 1) }
    }
    val selectedYear = parts.first.coerceIn(yearRange.first, yearRange.last)
    val selectedMonth = parts.second.coerceIn(1, 12)
    val maxDay = remember(selectedYear, selectedMonth) {
        CourtDate.daysInMonth(selectedYear, selectedMonth)
    }
    val selectedDay = parts.third.coerceIn(1, maxDay)

    val years = remember(yearRange) { yearRange.toList() }
    val months = remember { (1..12).toList() }
    val days = remember(maxDay) { (1..maxDay).toList() }

    // Precompute hearing & clash presence for dots inside the Day and Month drums
    val monthHasHearing = remember(hearingCountsByDate, selectedYear) {
        val prefix = "$selectedYear-"
        val set = mutableSetOf<Int>()
        for ((iso, count) in hearingCountsByDate) {
            if (count > 0 && iso.startsWith(prefix)) {
                iso.substring(5, 7).toIntOrNull()?.let { set.add(it) }
            }
        }
        set
    }
    val monthHasClash = remember(clashDates, selectedYear) {
        val prefix = "$selectedYear-"
        val set = mutableSetOf<Int>()
        for (iso in clashDates) {
            if (iso.startsWith(prefix)) {
                iso.substring(5, 7).toIntOrNull()?.let { set.add(it) }
            }
        }
        set
    }
    val yearHasHearing = remember(hearingCountsByDate) {
        hearingCountsByDate.keys.mapNotNull { it.take(4).toIntOrNull() }.toSet()
    }

    val itemHeight = 48.dp
    val visibleCount = 5
    val wheelHeight = itemHeight * visibleCount

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("wheel_calendar_card"),
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (wc.isDark) 0.dp else 3.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            // Subtle iOS-style column headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isUrdu) "دن" else "DAY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1.05f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text(
                    text = if (isUrdu) "مہینہ" else "MONTH",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1.55f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text(
                    text = if (isUrdu) "سال" else "YEAR",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1.05f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3D Wheel Drum Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(wheelHeight),
                contentAlignment = Alignment.Center,
            ) {
                // Frosted iPhone center selection lens spanning all 3 wheels
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (wc.isDark) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                            } else {
                                wc.accentSoft.copy(alpha = 0.58f)
                            },
                        ),
                ) {
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.TopCenter),
                        thickness = 1.dp,
                        color = wc.accentBorder.copy(alpha = if (wc.isDark) 0.55f else 0.75f),
                    )
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        thickness = 1.dp,
                        color = wc.accentBorder.copy(alpha = if (wc.isDark) 0.55f else 0.75f),
                    )
                }

                // 3 Synchronized iPhone Wheel Drums
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IosWheelColumn(
                        items = days,
                        selectedIndex = (selectedDay - 1).coerceIn(0, days.lastIndex),
                        itemHeight = itemHeight,
                        visibleCount = visibleCount,
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("wheel_day"),
                        onSelectedIndexChange = { idx ->
                            val newDay = days.getOrElse(idx) { selectedDay }
                            val newIso = CourtDate.formatIso(selectedYear, selectedMonth, newDay)
                            if (newIso != selectedDateIso) onDateSelected(newIso)
                        },
                        itemContent = { day, isCentered ->
                            val iso = CourtDate.formatIso(selectedYear, selectedMonth, day)
                            val count = hearingCountsByDate[iso] ?: 0
                            val isClash = clashDates.contains(iso)
                            WheelRowLabel(
                                text = day.toString(),
                                isCentered = isCentered,
                                dotColor = when {
                                    isClash -> wc.dangerText
                                    count > 0 -> wc.accent
                                    else -> null
                                },
                                badgeCount = if (isCentered && count > 0) count else null,
                            )
                        },
                    )

                    IosWheelColumn(
                        items = months,
                        selectedIndex = (selectedMonth - 1).coerceIn(0, months.lastIndex),
                        itemHeight = itemHeight,
                        visibleCount = visibleCount,
                        modifier = Modifier
                            .weight(1.55f)
                            .testTag("wheel_month"),
                        onSelectedIndexChange = { idx ->
                            val newMonth = months.getOrElse(idx) { selectedMonth }
                            val clampedDay = selectedDay.coerceAtMost(CourtDate.daysInMonth(selectedYear, newMonth))
                            val newIso = CourtDate.formatIso(selectedYear, newMonth, clampedDay)
                            if (newIso != selectedDateIso) onDateSelected(newIso)
                        },
                        itemContent = { month, isCentered ->
                            WheelRowLabel(
                                text = CourtDate.monthName(month, isUrdu),
                                isCentered = isCentered,
                                dotColor = when {
                                    monthHasClash.contains(month) -> wc.dangerText
                                    monthHasHearing.contains(month) -> wc.accent
                                    else -> null
                                },
                            )
                        },
                    )

                    IosWheelColumn(
                        items = years,
                        selectedIndex = (selectedYear - yearRange.first).coerceIn(0, years.lastIndex),
                        itemHeight = itemHeight,
                        visibleCount = visibleCount,
                        modifier = Modifier
                            .weight(1.05f)
                            .testTag("wheel_year"),
                        onSelectedIndexChange = { idx ->
                            val newYear = years.getOrElse(idx) { selectedYear }
                            val clampedDay = selectedDay.coerceAtMost(CourtDate.daysInMonth(newYear, selectedMonth))
                            val newIso = CourtDate.formatIso(newYear, selectedMonth, clampedDay)
                            if (newIso != selectedDateIso) onDateSelected(newIso)
                        },
                        itemContent = { year, isCentered ->
                            WheelRowLabel(
                                text = year.toString(),
                                isCentered = isCentered,
                                dotColor = if (yearHasHearing.contains(year)) wc.accent else null,
                            )
                        },
                    )
                }

                // Top & bottom horizon fade masks for authentic curved iPhone wheel depth
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight * 1.45f)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(cardBg, cardBg.copy(alpha = 0.72f), Color.Transparent),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight * 1.45f)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, cardBg.copy(alpha = 0.72f), cardBg),
                            ),
                        ),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Compact dot legend matching the hearing & clash dots right inside the wheels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(color = wc.accent, label = if (isUrdu) "پیشی موجود" else "Has hearing")
                Spacer(modifier = Modifier.width(16.dp))
                LegendDot(color = wc.dangerText, label = if (isUrdu) "ٹکراؤ" else "Court clash")
            }
        }
    }
}

@Composable
private fun <T> IosWheelColumn(
    items: List<T>,
    selectedIndex: Int,
    itemHeight: Dp,
    visibleCount: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, isCentered: Boolean) -> Unit,
) {
    val safeInitial = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val itemHeightPx = with(density) { itemHeight.toPx() }
    val halfVisible = visibleCount / 2
    val latestOnSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)

    val centeredIndex by remember(items.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) {
                safeInitial
            } else {
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo
                    .minByOrNull { abs((it.offset + it.size / 2) - center) }
                    ?.index
                    ?.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                    ?: safeInitial
            }
        }
    }

    // Track last haptic tick so we click once per slot during user spin
    var lastHapticIndex by remember { mutableStateOf(safeInitial) }
    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .collect { idx ->
                if (listState.isScrollInProgress && idx != lastHapticIndex) {
                    lastHapticIndex = idx
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
    }

    // Commit snapped value only after scroll settles (keeps wheel smooth at 60/120fps)
    LaunchedEffect(listState) {
        snapshotFlow {
            if (!listState.isScrollInProgress) centeredIndex else null
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { settledIdx ->
                lastHapticIndex = settledIdx
                latestOnSelectedIndexChange(settledIdx)
            }
    }

    // Smoothly spin to externally chosen date (e.g. Today pill or Upcoming hearing chip)
    LaunchedEffect(selectedIndex, items.size) {
        val target = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (!listState.isScrollInProgress && centeredIndex != target) {
            lastHapticIndex = target
            listState.animateScrollToItem(target)
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = itemHeight * halfVisible),
        modifier = modifier.height(itemHeight * visibleCount),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        itemsIndexed(
            items = items,
            key = { index, item -> "${index}_$item" },
        ) { index, item ->
            val isCentered = index == centeredIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .graphicsLayer {
                        val info = listState.layoutInfo
                        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == index }
                        val centerPx = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                        val itemCenterPx = if (itemInfo != null) {
                            itemInfo.offset + itemInfo.size / 2f
                        } else {
                            centerPx
                        }
                        val maxDist = (itemHeightPx * (visibleCount / 2f)).coerceAtLeast(1f)
                        val fraction = ((itemCenterPx - centerPx) / maxDist).coerceIn(-1f, 1f)
                        val absFrac = abs(fraction)

                        rotationX = -fraction * 46f
                        scaleX = 1f - absFrac * 0.14f
                        scaleY = 1f - absFrac * 0.22f
                        alpha = (1f - absFrac * 0.72f).coerceIn(0.22f, 1f)
                        cameraDistance = 12f * density.density
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        scope.launch {
                            listState.animateScrollToItem(index)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                itemContent(item, isCentered)
            }
        }
    }
}

@Composable
private fun WheelRowLabel(
    text: String,
    isCentered: Boolean,
    dotColor: Color? = null,
    badgeCount: Int? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (isCentered) 19.sp else 17.sp,
                fontWeight = if (isCentered) FontWeight.ExtraBold else FontWeight.Medium,
            ),
            color = if (isCentered) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeCount != null && badgeCount > 0) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(dotColor ?: WakeelColors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeCount.coerceAtMost(9).toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = if (dotColor == WakeelColors.dangerText) Color.White else WakeelColors.accentInk,
                )
            }
        } else if (dotColor != null) {
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
