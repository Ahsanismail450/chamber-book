package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.billing.EntitlementState
import com.example.billing.SubscriptionConfig
import com.example.cloud.CloudSyncSummary
import com.example.core.CourtDate
import com.example.data.SettingsEntity
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.DiaryPrimaryButton
import com.example.ui.components.DiarySecondaryButton
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.JudicialNavy
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WakeelColors
import kotlinx.coroutines.launch

private enum class SettingsSection {
    ACCOUNT,
    CHAMBER,
    APPEARANCE,
    NOTIFICATIONS,
    LANGUAGE,
    BACKUP,
    PLANS,
}

private fun openSystemNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}

@Composable
fun SettingsScreen(
    settings: SettingsEntity,
    entitlement: EntitlementState,
    notificationsAllowed: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onBack: () -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onUpdateThemeMode: (String) -> Unit,
    onUpdateReminders: (Boolean, Int, Int, Boolean, Int, Int, Boolean, Boolean, Boolean, Int) -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    onOpenPlans: () -> Unit,
    onOpenChamber: () -> Unit = {},
    chamberSummary: String = "",
    chamberBadge: String = "TEAM",
    chamberBadgeActive: Boolean = false,
    userEmail: String = "",
    isAdmin: Boolean = false,
    syncSummary: CloudSyncSummary = CloudSyncSummary(),
    onSyncNow: () -> Unit = {},
    onOpenAdmin: () -> Unit = {},
    onSignOut: () -> Unit = {},
    showBackButton: Boolean = false,
    adBannerSlot: (@Composable () -> Unit)? = null,
    rewardedPerkSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isUrdu = settings.language == "ur"
    val currentThemeMode = ThemeMode.fromKey(settings.themeMode)

    // Keep notification permission badge 100% synced whenever user returns from Android OS Settings
    var osNotificationsEnabled by remember(notificationsAllowed) {
        mutableStateOf(
            NotificationManagerCompat.from(context).areNotificationsEnabled(),
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                osNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Accordion section expansion state — keep UI clean and scannable
    var expandedSection by remember { mutableStateOf<SettingsSection?>(SettingsSection.ACCOUNT) }

    var eveningEnabled by remember(settings.eveningReminderEnabled) { mutableStateOf(settings.eveningReminderEnabled) }
    var eveningHour by remember(settings.eveningReminderHour) { mutableIntStateOf(settings.eveningReminderHour) }
    var morningEnabled by remember(settings.morningReminderEnabled) { mutableStateOf(settings.morningReminderEnabled) }
    var morningHour by remember(settings.morningReminderHour) { mutableIntStateOf(settings.morningReminderHour) }
    var remind1Hour by remember(settings.remind1HourBefore) { mutableStateOf(settings.remind1HourBefore) }
    var hearingHour by remember(settings.hearingTimeHour) { mutableIntStateOf(settings.hearingTimeHour) }
    var remind3Days by remember(settings.remind3DaysBefore) { mutableStateOf(settings.remind3DaysBefore) }
    var remind7Days by remember(settings.remind7DaysBefore) { mutableStateOf(settings.remind7DaysBefore) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var pendingExportJson by remember { mutableStateOf<String?>(null) }
    var pendingImportPassword by remember { mutableStateOf("") }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val payload = pendingExportJson
        if (uri != null && payload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                backupStatusMsg = "Encrypted backup saved safely."
            }.onFailure {
                backupStatusMsg = "Could not write backup file."
            }
        }
        pendingExportJson = null
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && pendingImportPassword.isNotBlank()) {
            scope.launch {
                val json = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                if (json.isBlank()) {
                    backupStatusMsg = "Could not read selected backup file."
                } else {
                    onImportBackup(json, pendingImportPassword)
                        .onSuccess { count -> backupStatusMsg = "Restored $count case(s) successfully." }
                        .onFailure { backupStatusMsg = "Wrong password or invalid backup file." }
                }
                pendingImportPassword = ""
            }
        }
    }

    val toggleSection: (SettingsSection) -> Unit = { section ->
        expandedSection = if (expandedSection == section) null else section
    }

    // Helper: if user flips any reminder ON while OS notifications are disabled, trigger permission prompt
    val ensurePermissionWhenEnabling: (Boolean, (Boolean) -> Unit) -> Unit = { newValue, setter ->
        setter(newValue)
        if (newValue && !osNotificationsEnabled) {
            onRequestNotificationPermission()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = showBackButton, onBackClick = onBack) {
            Text(
                text = if (isUrdu) "سیٹنگز" else "Settings",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Text(
                text = if (isUrdu) "تھیم، یاددہانی، زبان اور بیک اپ" else "Appearance, alerts, language & encrypted backup",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 0. Cloud Account & Sync Accordion
            item {
                AccordionSectionCard(
                    icon = Icons.Default.CloudDone,
                    title = if (isUrdu) "اکاؤنٹ اور کلاؤڈ سنک" else "Account & Cloud Sync",
                    summary = if (userEmail.isNotBlank()) userEmail else "Offline mode",
                    badgeText = if (syncSummary.isSyncing) "SYNCING" else if (entitlement.isPaidActive) entitlement.planCode.code.take(7) else "FREE",
                    badgeBg = if (entitlement.isPaidActive) wc.accentSoft else wc.successBg,
                    badgeFg = if (entitlement.isPaidActive) wc.accentSoftText else wc.successText,
                    expanded = expandedSection == SettingsSection.ACCOUNT,
                    onToggle = { toggleSection(SettingsSection.ACCOUNT) },
                    testTag = "settings_section_account",
                ) {
                    Text(
                        text = if (syncSummary.lastSyncAtMillis > 0L) {
                            "Last cloud sync: ${CourtDate.formatCheckedTimestamp(syncSummary.lastSyncAtMillis, isUrdu)} · ${syncSummary.pendingCount} pending"
                        } else {
                            "Not synced to cloud yet · ${syncSummary.pendingCount} pending local change(s)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!syncSummary.errorMessage.isNullOrBlank()) {
                        DiaryNoticeBanner(text = syncSummary.errorMessage, tone = DiaryNoticeTone.WARNING)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DiaryPrimaryButton(
                            text = if (syncSummary.isSyncing) "Syncing…" else "Sync Now",
                            enabled = !syncSummary.isSyncing,
                            onClick = onSyncNow,
                            modifier = Modifier.weight(1f).testTag("cloud_sync_now_button"),
                        )
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.weight(0.9f).height(52.dp).testTag("sign_out_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign out", maxLines = 1)
                        }
                    }
                    if (rewardedPerkSlot != null) {
                        rewardedPerkSlot()
                    }
                    if (isAdmin) {
                        OutlinedButton(
                            onClick = onOpenAdmin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_admin_dashboard_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = wc.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Admin Dashboard", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 0b. Chamber & Seats Accordion (always visible so owners manage seats & staff enter invite codes)
            item {
                val resolvedChamberSummary = chamberSummary.ifBlank {
                    when {
                        entitlement.canUseSharedChamber -> {
                            if (isUrdu) "اپنا چیمبر بنائیں اور 5 سیٹیں منظم کریں" else "Set up your chamber & invite up to ${entitlement.seatLimit} seats"
                        }
                        else -> {
                            if (isUrdu) "انوائٹ کوڈ سے جوائن کریں یا چیمبر پیک دیکھیں" else "Join with an invite code or upgrade for 5 seats"
                        }
                    }
                }
                val isChamberHighlight = chamberBadgeActive || entitlement.canUseSharedChamber
                AccordionSectionCard(
                    icon = Icons.Default.Groups,
                    title = if (isUrdu) "چیمبر اور سیٹیں" else "Chamber & Seats",
                    summary = resolvedChamberSummary,
                    badgeText = chamberBadge,
                    badgeBg = if (isChamberHighlight) wc.successBg else wc.accentSoft,
                    badgeFg = if (isChamberHighlight) wc.successText else wc.accentSoftText,
                    expanded = expandedSection == SettingsSection.CHAMBER,
                    onToggle = { toggleSection(SettingsSection.CHAMBER) },
                    testTag = "settings_section_chamber",
                ) {
                    Text(
                        text = if (isUrdu) {
                            "ایسوسی ایٹس اور کلرکس کو سنگل یوز انوائٹ کوڈ کے ذریعے شامل کریں، رول تبدیل کریں، یا کسی بھی وقت سیٹ خالی کریں۔"
                        } else {
                            "Invite associates or clerks with a single-use code (WhatsApp share), switch roles, or remove seats anytime. Personal diaries stay private."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DiaryPrimaryButton(
                        text = when {
                            chamberBadgeActive -> if (isUrdu) "چیمبر اور سیٹیں منظم کریں" else "Manage Chamber & Seats"
                            entitlement.canUseSharedChamber -> if (isUrdu) "چیمبر بنائیں یا جوائن کریں" else "Create or Join Chamber"
                            else -> if (isUrdu) "انوائٹ کوڈ سے جوائن کریں" else "Join Chamber with Invite Code"
                        },
                        onClick = onOpenChamber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_chamber_seats_button"),
                    )
                }
            }

            // 1. Appearance Accordion
            item {
                AccordionSectionCard(
                    icon = Icons.Default.Palette,
                    title = if (isUrdu) "تھیم اور ظاہر" else "Appearance",
                    summary = if (isUrdu) currentThemeMode.labelUr else "${currentThemeMode.labelEn} theme",
                    expanded = expandedSection == SettingsSection.APPEARANCE,
                    onToggle = { toggleSection(SettingsSection.APPEARANCE) },
                    testTag = "settings_section_appearance",
                ) {
                    Text(
                        text = if (isUrdu) "سسٹم، روشن یا تاریک موڈ منتخب کریں" else "Instant switch — follows your phone in System mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = mode == currentThemeMode
                            val icon = when (mode) {
                                ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                ThemeMode.LIGHT -> Icons.Default.LightMode
                                ThemeMode.DARK -> Icons.Default.DarkMode
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clickable { onUpdateThemeMode(mode.key) }
                                    .testTag("theme_mode_${mode.key}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = mode.labelEn,
                                        tint = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = if (isUrdu) mode.labelUr else mode.labelEn,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Push Notifications & Sync Accordion (synced with OS permission on ON_RESUME)
            item {
                val activeCount = listOf(eveningEnabled, morningEnabled, remind1Hour, remind3Days, remind7Days).count { it }
                AccordionSectionCard(
                    icon = Icons.Default.Notifications,
                    title = if (isUrdu) "پش نوٹیفکیشن اور سنک" else "Push Notifications & Sync",
                    summary = if (osNotificationsEnabled) {
                        if (isUrdu) "فعال · $activeCount الرٹس آن" else "Active · $activeCount schedule(s) on"
                    } else {
                        if (isUrdu) "فون میں بند ہے — اجازت دیں" else "Off in Android — tap to allow"
                    },
                    badgeText = if (osNotificationsEnabled) "ACTIVE" else "OFF",
                    badgeBg = if (osNotificationsEnabled) wc.successBg else wc.warningBg,
                    badgeFg = if (osNotificationsEnabled) wc.successText else wc.warningText,
                    expanded = expandedSection == SettingsSection.NOTIFICATIONS,
                    onToggle = { toggleSection(SettingsSection.NOTIFICATIONS) },
                    testTag = "settings_section_notifications",
                ) {
                    if (!osNotificationsEnabled) {
                        DiaryNoticeBanner(
                            text = if (isUrdu) {
                                "نوٹیفکیشن کی اجازت بند ہے۔ شام، صبح، 1 گھنٹہ پہلے اور اپڈیٹ الرٹس کے لیے اسے آن کریں۔"
                            } else {
                                "OS notification permission is off. Enable it to receive hearing alerts and best-effort sync updates."
                            },
                            tone = DiaryNoticeTone.WARNING,
                            actionLabel = if (isUrdu) "آن کریں" else "Enable",
                            onAction = onRequestNotificationPermission,
                        )
                    } else {
                        DiaryNoticeBanner(
                            title = if (isUrdu) "24 گھنٹے UUID اپڈیٹ (بہترین کوشش)" else "Best-Effort 24h UUID Sync",
                            text = if (isUrdu) {
                                "پہلی بار کیس تلاش کے لیے دستی کیپچا ضروری ہے۔ UUID محفوظ ہونے کے بعد ایپ ہر 24 گھنٹے بعد تفصیل چیک کرتی ہے (کیپچا کے بغیر) — ہمیشہ عدالت سے دستی تصدیق کریں۔"
                            } else {
                                "First-time case lookup uses a manual captcha to capture the case UUID. Once saved, the app performs best-effort 24h detail refreshes via /casedetail/{uuid} (no captcha solving). Always verify dates manually."
                            },
                            tone = DiaryNoticeTone.INFO,
                        )
                    }

                    // Direct shortcut to Android OS App Notification Settings to turn OFF/ON at system level
                    OutlinedButton(
                        onClick = { openSystemNotificationSettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_os_notification_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (osNotificationsEnabled) {
                                if (isUrdu) "فون کی نوٹیفکیشن سیٹنگز کھولیں (بند/منظم کریں)" else "Open Phone Notification Settings"
                            } else {
                                if (isUrdu) "فون سیٹنگز سے نوٹیفکیشن آن کریں" else "Allow in Phone Notification Settings"
                            },
                            maxLines = 1,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    ToggleRow("Evening before reminder", eveningEnabled) { v ->
                        ensurePermissionWhenEnabling(v) { eveningEnabled = it }
                    }
                    if (eveningEnabled) {
                        HourSelectorRow(
                            label = "Evening time:",
                            hours = listOf(18 to "6 PM", 19 to "7 PM", 20 to "8 PM", 21 to "9 PM"),
                            selectedHour = eveningHour,
                            onSelect = { eveningHour = it },
                        )
                    }

                    ToggleRow("Morning of hearing reminder", morningEnabled) { v ->
                        ensurePermissionWhenEnabling(v) { morningEnabled = it }
                    }
                    if (morningEnabled) {
                        HourSelectorRow(
                            label = "Morning time:",
                            hours = listOf(6 to "6 AM", 7 to "7 AM", 8 to "8 AM", 9 to "9 AM"),
                            selectedHour = morningHour,
                            onSelect = { morningHour = it },
                        )
                    }

                    ToggleRow("1 hour before hearing alert", remind1Hour) { v ->
                        ensurePermissionWhenEnabling(v) { remind1Hour = it }
                    }
                    if (remind1Hour) {
                        HourSelectorRow(
                            label = "Court start:",
                            hours = listOf(8 to "8 AM", 9 to "9 AM", 10 to "10 AM", 11 to "11 AM"),
                            selectedHour = hearingHour,
                            onSelect = { hearingHour = it },
                        )
                    }

                    ToggleRow("3 days before hearing", remind3Days) { v ->
                        ensurePermissionWhenEnabling(v) { remind3Days = it }
                    }
                    ToggleRow("7 days before hearing", remind7Days) { v ->
                        ensurePermissionWhenEnabling(v) { remind7Days = it }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DiaryPrimaryButton(
                            text = if (isUrdu) "شیڈول محفوظ کریں" else "Save schedule",
                            onClick = {
                                if (!osNotificationsEnabled && (eveningEnabled || morningEnabled || remind1Hour || remind3Days || remind7Days)) {
                                    onRequestNotificationPermission()
                                }
                                onUpdateReminders(
                                    eveningEnabled, eveningHour, 0,
                                    morningEnabled, morningHour, 0,
                                    remind3Days, remind7Days,
                                    remind1Hour, hearingHour,
                                )
                            },
                            modifier = Modifier.weight(1.2f),
                        )
                        DiarySecondaryButton(
                            text = if (isUrdu) "ٹیسٹ" else "Test",
                            icon = Icons.Default.NotificationsActive,
                            onClick = onSendTestNotification,
                            modifier = Modifier
                                .weight(0.8f)
                                .height(52.dp)
                                .testTag("test_push_button"),
                        )
                    }
                }
            }

            // 3. Language Accordion
            item {
                AccordionSectionCard(
                    icon = Icons.Default.Translate,
                    title = "Language / زبان",
                    summary = if (isUrdu) "اردو (RTL)" else "English (LTR)",
                    expanded = expandedSection == SettingsSection.LANGUAGE,
                    onToggle = { toggleSection(SettingsSection.LANGUAGE) },
                    testTag = "settings_section_language",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onUpdateLanguage("en") },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (!isUrdu) ButtonDefaults.outlinedButtonColors(
                                containerColor = wc.activeChipBg,
                                contentColor = wc.activeChipText,
                            ) else ButtonDefaults.outlinedButtonColors(),
                        ) { Text("English") }
                        OutlinedButton(
                            onClick = { onUpdateLanguage("ur") },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = if (isUrdu) ButtonDefaults.outlinedButtonColors(
                                containerColor = wc.activeChipBg,
                                contentColor = wc.activeChipText,
                            ) else ButtonDefaults.outlinedButtonColors(),
                        ) { Text("اردو") }
                    }
                }
            }

            // 4. Encrypted Backup & Restore Accordion
            item {
                AccordionSectionCard(
                    icon = Icons.Default.Lock,
                    title = if (isUrdu) "انکرپٹڈ بیک اپ اور ریسٹور" else "Backup & Restore",
                    summary = if (settings.lastBackupAt > 0L) {
                        "Last: ${CourtDate.formatCheckedTimestamp(settings.lastBackupAt, isUrdu)}"
                    } else {
                        if (isUrdu) "ابھی تک کوئی بیک اپ نہیں" else "No backup created yet"
                    },
                    expanded = expandedSection == SettingsSection.BACKUP,
                    onToggle = { toggleSection(SettingsSection.BACKUP) },
                    testTag = "settings_section_backup",
                ) {
                    Text(
                        text = if (isUrdu) {
                            "اپنی ڈائری کی پاس ورڈ سے محفوظ .wdiary فائل بنائیں اور ڈرائیو یا واٹس ایپ پر رکھیں۔"
                        } else {
                            "Save a password-encrypted .wdiary file locally, to Google Drive, or WhatsApp."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    backupStatusMsg?.let {
                        DiaryNoticeBanner(text = it, tone = DiaryNoticeTone.INFO)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiaryPrimaryButton(
                            text = if (isUrdu) "ایکسپورٹ" else "Export",
                            onClick = { showExportDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        DiarySecondaryButton(
                            text = if (isUrdu) "ریسٹور" else "Restore",
                            onClick = { showImportDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                        )
                    }
                }
            }

            // 5. ChamberBook Plans Accordion
            item {
                AccordionSectionCard(
                    icon = Icons.Default.WorkspacePremium,
                    title = "Plans & Upgrades",
                    summary = entitlement.planCode.displayName,
                    badgeText = if (entitlement.isPaidActive) "ACTIVE" else "FREE",
                    badgeBg = if (entitlement.isPaidActive) wc.successBg else wc.accentSoft,
                    badgeFg = if (entitlement.isPaidActive) wc.successText else wc.accentSoftText,
                    expanded = expandedSection == SettingsSection.PLANS,
                    onToggle = { toggleSection(SettingsSection.PLANS) },
                    testTag = "settings_section_plans",
                ) {
                    Text(
                        text = entitlement.statusBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DiarySecondaryButton(
                        text = if (isUrdu) "پلانز اور اپ گریڈ دیکھیں" else "View Plans & Request Upgrade",
                        onClick = onOpenPlans,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_plans_card"),
                    )
                }
            }

            if (adBannerSlot != null) {
                item(key = "settings_ad_footer") {
                    adBannerSlot()
                }
            }

            item { UnofficialDisclaimerFooter(isUrdu = isUrdu) }
        }
    }

    if (showExportDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Encrypt backup file") },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (min 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = password.length >= 6,
                    onClick = {
                        showExportDialog = false
                        scope.launch {
                            onExportBackup(password)
                                .onSuccess { encrypted ->
                                    pendingExportJson = encrypted
                                    exportLauncher.launch("wakeel_diary_${CourtDate.todayIso()}.wdiary")
                                }
                                .onFailure { backupStatusMsg = it.message ?: "Export failed." }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) { Text("Create file") }
            },
            dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("Cancel") } },
        )
    }

    if (showImportDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Restore encrypted backup") },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Backup password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = password.length >= 6,
                    onClick = {
                        showImportDialog = false
                        pendingImportPassword = password
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) { Text("Select file") }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AccordionSectionCard(
    icon: ImageVector,
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    badgeText: String? = null,
    badgeBg: Color = Color.Transparent,
    badgeFg: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (expanded) 1.4.dp else 1.dp,
            color = if (expanded) wc.accentBorder else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Tappable header (>= 60.dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (expanded) wc.accentSoft else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (expanded) wc.accentSoftText else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (badgeText != null) {
                    StatusTagBadge(text = badgeText, bg = badgeBg, fg = badgeFg)
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse section" else "Expand section",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    content()
                }
            }
        }
    }
}

@Composable
private fun HourSelectorRow(
    label: String,
    hours: List<Pair<Int, String>>,
    selectedHour: Int,
    onSelect: (Int) -> Unit,
) {
    val wc = WakeelColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        hours.forEach { (hour, text) ->
            val active = hour == selectedHour
            Surface(
                modifier = Modifier
                    .height(48.dp)
                    .clickable { onSelect(hour) },
                shape = RoundedCornerShape(12.dp),
                color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}



@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
