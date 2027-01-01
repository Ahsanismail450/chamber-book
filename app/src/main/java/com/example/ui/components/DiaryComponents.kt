package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.CourtDate
import com.example.core.rememberDebouncedClick
import com.example.data.CaseWithDetails
import com.example.network.DistrictOption
import com.example.ui.state.AlertSeverity
import com.example.ui.state.InternalAlert
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.JudicialNavy
import com.example.ui.theme.UrduSubtitleStyle
import com.example.ui.theme.WakeelColors

/**
 * Reusable design-system components ensuring consistent spacing, borders,
 * elevation, typography, and >= 48.dp touch targets across every screen.
 */

enum class DiaryNoticeTone { INFO, WARNING, DANGER, SUCCESS }

@Composable
fun DiaryCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clickableModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Surface(
        modifier = clickableModifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = elevation,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
fun DiaryPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String = text,
    icon: ImageVector? = null,
    containerColor: Color = WakeelColors.primaryAction,
    contentColor: Color = WakeelColors.primaryActionContent,
) {
    val safeOnClick = rememberDebouncedClick(onClick = onClick)
    Button(
        onClick = safeOnClick,
        enabled = enabled && !isLoading,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = contentColor,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = loadingText, style = MaterialTheme.typography.labelLarge)
        } else {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun DiarySecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val safeOnClick = rememberDebouncedClick(onClick = onClick)
    OutlinedButton(
        onClick = safeOnClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = contentColor, maxLines = 1)
    }
}

@Composable
fun DiaryNoticeBanner(
    text: String,
    tone: DiaryNoticeTone,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val wc = WakeelColors
    val bg: Color
    val fg: Color
    val icon: ImageVector
    when (tone) {
        DiaryNoticeTone.INFO -> {
            bg = wc.infoBg
            fg = wc.infoText
            icon = Icons.Default.Info
        }
        DiaryNoticeTone.WARNING -> {
            bg = wc.warningBg
            fg = wc.warningText
            icon = Icons.Default.Warning
        }
        DiaryNoticeTone.DANGER -> {
            bg = wc.dangerBg
            fg = wc.dangerText
            icon = Icons.Default.Warning
        }
        DiaryNoticeTone.SUCCESS -> {
            bg = wc.successBg
            fg = wc.successText
            icon = Icons.Default.Info
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.92f),
                )
            }
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fg,
                        contentColor = if (wc.isDark) Color(0xFF0A1424) else Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(text = actionLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryDistrictDropdown(
    districts: List<DistrictOption>,
    selectedDistrictId: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    testTag: String = "district_dropdown",
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = districts.firstOrNull { it.id == selectedDistrictId }?.name ?: "Rawalpindi"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = label?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .testTag(testTag),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            districts.forEach { d ->
                DropdownMenuItem(
                    text = { Text(d.name) },
                    onClick = {
                        expanded = false
                        onSelect(d.id)
                    },
                )
            }
        }
    }
}

@Composable
fun DiaryCaptchaCard(
    title: String,
    question: String?,
    isLoading: Boolean,
    answer: String,
    onAnswerChange: (String) -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
    hasActiveSession: Boolean = false,
    cookieCount: Int = 0,
    onResetSession: (() -> Unit)? = null,
    inputTestTag: String = "captcha_answer_input",
    reloadTestTag: String = "reload_captcha_button",
) {
    val wc = WakeelColors
    DiaryCard(
        modifier = modifier,
        containerColor = wc.accentSoft,
        borderColor = wc.accentBorder,
        contentPadding = PaddingValues(14.dp),
        elevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = wc.accentSoftText,
                )
                Text(
                    text = when {
                        isLoading -> "Loading captcha from dsj.punjab.gov.pk..."
                        question != null -> question
                        else -> "Unavailable — tap reload"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = wc.accentSoftText,
                )
            }
            IconButton(
                onClick = onReload,
                modifier = Modifier.testTag(reloadTestTag),
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Reload captcha",
                    tint = wc.accentSoftText,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusBg = if (hasActiveSession) wc.successBg else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            val statusFg = if (hasActiveSession) wc.successText else wc.accentSoftText
            val statusText = when {
                isLoading -> "Connecting session..."
                hasActiveSession && cookieCount > 0 -> "Session active ($cookieCount cookies)"
                hasActiveSession -> "Session active"
                else -> "Session pending"
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = statusBg,
                border = BorderStroke(1.dp, statusFg.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusFg),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusFg,
                    )
                }
            }

            if (onResetSession != null) {
                TextButton(
                    onClick = onResetSession,
                    enabled = !isLoading,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("${reloadTestTag}_reset_session"),
                ) {
                    Text(
                        text = "Reset session",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = wc.accentSoftText,
                    )
                }
            }
        }

        OutlinedTextField(
            value = answer,
            onValueChange = onAnswerChange,
            placeholder = { Text("Type your answer") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = wc.inputInnerBg,
                unfocusedContainerColor = wc.inputInnerBg,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = wc.accent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(inputTestTag),
        )
    }
}

/**
 * Spotlight hero card pinned right at the top of Home so the lawyer sees
 * their very next upcoming hearing with zero taps required.
 */
@Composable
fun UpNextHeroCard(
    item: CaseWithDetails,
    todayIso: String,
    isUrdu: Boolean,
    hasClash: Boolean,
    onOpen: () -> Unit,
    onQuickShare: () -> Unit,
    onQuickRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val c = item.caseEntity
    val dateIso = item.effectiveNextDate(todayIso) ?: return
    val relative = CourtDate.relativeLabel(dateIso, todayIso, isUrdu).uppercase()
    val safeOpen = rememberDebouncedClick(windowMs = 400L, onClick = onOpen)
    val safeShare = rememberDebouncedClick(windowMs = 400L, onClick = onQuickShare)
    val safeRefresh = rememberDebouncedClick(windowMs = 700L, onClick = onQuickRefresh)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = safeOpen)
            .testTag("up_next_hero_card"),
        shape = RoundedCornerShape(22.dp),
        color = wc.heroCardBg,
        shadowElevation = if (wc.isDark) 2.dp else 4.dp,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (hasClash) Color(0xFF991B1B) else wc.heroCardInk),
                    )
                    Text(
                        text = if (isUrdu) "اگلی اہم پیشی · $relative" else "UP NEXT · $relative",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = wc.heroCardInk,
                    )
                }
                if (c.causeListSerialNo != null && c.causeListDateIso == dateIso) {
                    StatusTagBadge("Sr #${c.causeListSerialNo}", JudicialNavy, Color.White)
                } else if (hasClash) {
                    StatusTagBadge(if (isUrdu) "ٹکراؤ" else "CLASH", Color(0xFFB91C1C), Color.White)
                } else {
                    StatusTagBadge("#${c.caseNo}", Color.White.copy(alpha = 0.55f), wc.heroCardInk)
                }
            }

            Text(
                text = CourtDate.formatFriendlyDate(dateIso, includeYear = false, isUrdu = isUrdu),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = wc.heroCardInk,
            )

            Text(
                text = c.titleEn,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = wc.heroCardInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (c.titleUr.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = c.titleUr,
                        style = UrduSubtitleStyle,
                        color = wc.heroCardInk.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val meta = listOfNotNull(
                c.stage.takeIf { it.isNotBlank() },
                c.judgeName.substringBefore(",").takeIf { it.isNotBlank() },
                c.districtName.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = wc.heroCardInk.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val heroConfidence = remember(item, todayIso) { item.dateConfidence(todayIso) }
            val heroConfTs = remember(item, todayIso) { item.confidenceTimestamp(todayIso) }
            DateConfidenceBadge(
                confidence = heroConfidence,
                timestampMillis = heroConfTs,
                isUrdu = isUrdu,
                isSample = item.isSample,
                isManualOnly = c.uuid.isBlank() && !item.isSample,
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Instant 1-tap actions directly on the hero card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = safeShare,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("hero_share_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialNavy,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isUrdu) "کارڈ بھیجیں" else "Send Card", style = MaterialTheme.typography.labelMedium)
                }

                if (c.uuid.isNotBlank()) {
                    OutlinedButton(
                        onClick = safeRefresh,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_refresh_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, wc.heroCardInk.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh case", tint = wc.heroCardInk, modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedButton(
                    onClick = safeOpen,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, wc.heroCardInk.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open case", tint = wc.heroCardInk, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Self-contained Internal Alerts & Push Notification Center sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsBottomSheet(
    alerts: List<InternalAlert>,
    isUrdu: Boolean,
    onOpenCase: (Long) -> Unit,
    onTriggerAction: (InternalAlert) -> Unit,
    onSendTestPush: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isUrdu) "الارٹ اور یاددہانی" else "Internal Alerts",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close alerts")
                }
            }

            if (alerts.isEmpty()) {
                DiaryCard(elevation = 0.dp) {
                    Text(
                        text = if (isUrdu) "ابھی کوئی نیا الرٹ نہیں۔" else "All clear — no urgent alerts right now.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                alerts.forEach { alert ->
                    val tone = when (alert.severity) {
                        AlertSeverity.CRITICAL -> DiaryNoticeTone.DANGER
                        AlertSeverity.WARNING -> DiaryNoticeTone.WARNING
                        AlertSeverity.INFO -> DiaryNoticeTone.INFO
                    }
                    DiaryNoticeBanner(
                        title = alert.title,
                        text = alert.message,
                        tone = tone,
                        actionLabel = alert.actionLabel,
                        onAction = {
                            onDismiss()
                            if (alert.caseId != null) {
                                onOpenCase(alert.caseId)
                            } else {
                                onTriggerAction(alert)
                            }
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            DiarySecondaryButton(
                text = if (isUrdu) "ٹیسٹ نوٹیفکیشن بھیجیں" else "Send test push notification",
                icon = Icons.Default.NotificationsActive,
                onClick = {
                    onSendTestPush()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
