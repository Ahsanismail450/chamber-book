package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.billing.EntitlementState
import com.example.billing.SubscriptionConfig
import com.example.core.CourtDate
import com.example.data.SettingsEntity
import com.example.ui.components.DiaryCard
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
    onUpdateLawyerProfile: (String, String, String, String, String, String, String, String) -> Unit,
    onOpenVisitingCard: () -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    onOpenPlans: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isUrdu = settings.language == "ur"
    val currentThemeMode = ThemeMode.fromKey(settings.themeMode)

    var lawyerName by remember(settings.lawyerName) { mutableStateOf(settings.lawyerName) }
    var barLicense by remember(settings.barLicenseNo) { mutableStateOf(settings.barLicenseNo) }
    var chamber by remember(settings.chamberName) { mutableStateOf(settings.chamberName) }
    var phone by remember(settings.lawyerPhone) { mutableStateOf(settings.lawyerPhone) }
    var lawyerCity by remember(settings.lawyerCity) { mutableStateOf(settings.lawyerCity) }
    var lawyerEmail by remember(settings.lawyerEmail) { mutableStateOf(settings.lawyerEmail) }
    var lawyerWebsite by remember(settings.lawyerWebsite) { mutableStateOf(settings.lawyerWebsite) }
    var lawyerBio by remember(settings.lawyerBio) { mutableStateOf(settings.lawyerBio) }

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

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Text(
                text = if (isUrdu) "سیٹنگز" else "Settings",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Text(
                text = if (isUrdu) "زبان، یاددہانی، کارڈ پروفائل اور بیک اپ" else "Language, internal alerts, card profile & backup",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                DiaryCard(
                    containerColor = wc.accentSoft,
                    borderColor = wc.accent,
                    onClick = onOpenPlans,
                    modifier = Modifier.testTag("open_plans_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(32.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("ChamberBook Pro", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = wc.accentSoftText)
                                StatusTagBadge("COMING SOON", JudicialNavy, Color.White)
                            }
                            Text(
                                text = entitlement.statusBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = wc.accentSoftText.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }

            // ChamberBook Digital Visiting Card Featured Shortcut
            item {
                DiaryCard(
                    containerColor = wc.planHighlightBg,
                    borderColor = wc.accent,
                    borderWidth = 1.5.dp,
                    onClick = onOpenVisitingCard,
                    modifier = Modifier.testTag("settings_open_visiting_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.Badge, contentDescription = null, tint = wc.accent, modifier = Modifier.size(34.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isUrdu) "میرا چیمبر بک وزٹنگ کارڈ" else "My ChamberBook Visiting Card",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = wc.planHighlightText,
                            )
                            Text(
                                text = if (isUrdu) "تصویر، بار لائسنس اور لنک شامل کر کے شیئر کریں" else "Customize photo, Bar license, link & share with clients",
                                style = MaterialTheme.typography.bodySmall,
                                color = wc.planHighlightText.copy(alpha = 0.78f),
                            )
                        }
                        StatusTagBadge(if (isUrdu) "کھولیں" else "OPEN", wc.accent, wc.accentInk)
                    }
                }
            }

            // Appearance: Instant System / Light / Dark Mode Switcher
            item {
                DiaryCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text(
                                text = if (isUrdu) "تھیم اور ظاہر" else "Appearance",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = if (isUrdu) "سسٹم، روشن یا تاریک موڈ منتخب کریں" else "Instant switch — follows your phone in System mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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

            // Internal Push Notifications & Time Pickers
            item {
                DiaryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Internal Push Alerts (PKT)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        StatusTagBadge(
                            text = if (notificationsAllowed) "ACTIVE" else "OFF",
                            bg = if (notificationsAllowed) wc.successBg else wc.warningBg,
                            fg = if (notificationsAllowed) wc.successText else wc.warningText,
                        )
                    }

                    if (!notificationsAllowed) {
                        DiaryNoticeBanner(
                            text = "Notification permission is off. Enable it to get evening, morning, 1h & auto-sync alerts.",
                            tone = DiaryNoticeTone.WARNING,
                            actionLabel = "Enable",
                            onAction = onRequestNotificationPermission,
                        )
                    } else {
                        DiaryNoticeBanner(
                            title = if (isUrdu) "24 گھنٹے UUID اپڈیٹ (بہترین کوشش)" else "Best-Effort 24h UUID Sync",
                            text = if (isUrdu) {
                                "پہلی بار کیس تلاش کے لیے دستی کیپچا ضروری ہے۔ UUID محفوظ ہونے کے بعد ایپ ہر 24 گھنٹے بعد تفصیل چیک کرتی ہے (کیپچا کے بغیر) — ہمیشہ عدالت سے دستی تصدیق کریں۔"
                            } else {
                                "First-time case lookup uses a manual captcha to capture the case UUID. Once saved, the app performs best-effort 24h detail refreshes via /casedetail/{uuid} (no captcha solving). Always double-check dates manually."
                            },
                            tone = DiaryNoticeTone.INFO,
                        )
                    }

                    ToggleRow("Evening before reminder", eveningEnabled) { eveningEnabled = it }
                    if (eveningEnabled) {
                        HourSelectorRow(
                            label = "Evening time:",
                            hours = listOf(18 to "6 PM", 19 to "7 PM", 20 to "8 PM", 21 to "9 PM"),
                            selectedHour = eveningHour,
                            onSelect = { eveningHour = it },
                        )
                    }

                    ToggleRow("Morning of hearing reminder", morningEnabled) { morningEnabled = it }
                    if (morningEnabled) {
                        HourSelectorRow(
                            label = "Morning time:",
                            hours = listOf(6 to "6 AM", 7 to "7 AM", 8 to "8 AM", 9 to "9 AM"),
                            selectedHour = morningHour,
                            onSelect = { morningHour = it },
                        )
                    }

                    ToggleRow("1 hour before hearing alert", remind1Hour) { remind1Hour = it }
                    if (remind1Hour) {
                        HourSelectorRow(
                            label = "Court start:",
                            hours = listOf(8 to "8 AM", 9 to "9 AM", 10 to "10 AM", 11 to "11 AM"),
                            selectedHour = hearingHour,
                            onSelect = { hearingHour = it },
                        )
                    }

                    ToggleRow("3 days before hearing", remind3Days) { remind3Days = it }
                    ToggleRow("7 days before hearing", remind7Days) { remind7Days = it }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DiaryPrimaryButton(
                            text = "Save schedule",
                            onClick = {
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
                            text = "Test",
                            icon = Icons.Default.NotificationsActive,
                            onClick = onSendTestNotification,
                            modifier = Modifier.weight(0.8f).height(52.dp).testTag("test_push_button"),
                        )
                    }
                }
            }

            // Language Switch
            item {
                DiaryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Language / زبان", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(if (isUrdu) "اردو (RTL)" else "English", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onUpdateLanguage("en") },
                                modifier = Modifier.height(48.dp),
                                colors = if (!isUrdu) ButtonDefaults.outlinedButtonColors(containerColor = wc.activeChipBg, contentColor = wc.activeChipText) else ButtonDefaults.outlinedButtonColors(),
                            ) { Text("EN") }
                            OutlinedButton(
                                onClick = { onUpdateLanguage("ur") },
                                modifier = Modifier.height(48.dp),
                                colors = if (isUrdu) ButtonDefaults.outlinedButtonColors(containerColor = wc.activeChipBg, contentColor = wc.activeChipText) else ButtonDefaults.outlinedButtonColors(),
                            ) { Text("اردو") }
                        }
                    }
                }
            }

            // Advocate Card Profile
            item {
                DiaryCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Advocate Card Profile", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    Text(
                        "Shown on shareable WhatsApp case cards sent to clients.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(value = lawyerName, onValueChange = { lawyerName = it }, label = { Text("Advocate name") }, placeholder = { Text("Adv. Tariq Mahmood") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = barLicense, onValueChange = { barLicense = it }, label = { Text("Bar Council license #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = chamber, onValueChange = { chamber = it }, label = { Text("Chamber / Law firm") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = lawyerCity, onValueChange = { lawyerCity = it }, label = { Text("City / Bar") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = lawyerEmail, onValueChange = { lawyerEmail = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lawyerWebsite, onValueChange = { lawyerWebsite = it }, label = { Text("Website / Profile Link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lawyerBio, onValueChange = { lawyerBio = it }, label = { Text("Practice Areas / Bio") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    DiaryPrimaryButton(
                        text = "Save card profile",
                        onClick = { onUpdateLawyerProfile(lawyerName, barLicense, chamber, phone, lawyerCity, lawyerEmail, lawyerWebsite, lawyerBio) },
                    )
                }
            }

            // Encrypted Backup & Restore
            item {
                DiaryCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Encrypted Local Backup", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    Text(
                        "Last backup: ${CourtDate.formatCheckedTimestamp(settings.lastBackupAt, isUrdu)}. Save encrypted .wdiary file to Drive or WhatsApp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    backupStatusMsg?.let {
                        DiaryNoticeBanner(text = it, tone = DiaryNoticeTone.INFO)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiaryPrimaryButton(
                            text = "Export",
                            onClick = { showExportDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        DiarySecondaryButton(
                            text = "Restore",
                            onClick = { showImportDialog = true },
                            modifier = Modifier.weight(1f).height(52.dp),
                        )
                    }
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
fun PlansScreen(
    entitlement: EntitlementState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ChamberBook Pro", style = MaterialTheme.typography.displaySmall, color = Color.White)
                StatusTagBadge("COMING SOON", ChamberGold, ChamberGoldInk)
            }
            Text(
                "Subscriptions are not active yet — enjoy full access during testing.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                DiaryNoticeBanner(
                    title = "Test Mode Active",
                    text = "Environment: ${SubscriptionConfig.ENVIRONMENT_LABEL}. Billing is disabled so lawyers can test unlimited cases, reminders, clashes, backups, and share cards free.",
                    tone = DiaryNoticeTone.SUCCESS,
                )
            }

            item {
                PlanTierCard(
                    title = "Free Diary",
                    price = "Rs. 0",
                    badge = "Always Free",
                    features = listOf(
                        "Up to ${SubscriptionConfig.FREE_TIER_CASE_LIMIT} saved cases",
                        "Full offline viewing & Urdu search",
                        "WhatsApp text & client case cards",
                        "Saved dates remain visible forever",
                    ),
                    highlight = false,
                )
            }

            item {
                PlanTierCard(
                    title = "ChamberBook Pro",
                    price = SubscriptionConfig.PLANNED_MONTHLY_PRICE_PKR,
                    badge = "Planned · Coming Soon",
                    features = listOf(
                        "Unlimited cases across all 36 Punjab districts",
                        "Evening & morning daily hearing reminders",
                        "Multi-court & district clash warnings",
                        "Password-encrypted backup & restore",
                        "Cause list serial number lookup",
                        "${SubscriptionConfig.OFFLINE_GRACE_DAYS}-day offline grace period",
                    ),
                    highlight = true,
                )
            }

            item {
                DiaryPrimaryButton(
                    text = "Payments Coming Soon (${SubscriptionConfig.PLANNED_YEARLY_PRICE_PKR})",
                    enabled = false,
                    onClick = onBack,
                )
                Spacer(modifier = Modifier.height(6.dp))
                UnofficialDisclaimerFooter(isUrdu = false)
            }
        }
    }
}

@Composable
private fun PlanTierCard(
    title: String,
    price: String,
    badge: String,
    features: List<String>,
    highlight: Boolean,
) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (highlight) wc.planHighlightBg else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (highlight) 2.dp else 1.dp, if (highlight) wc.accent else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = if (highlight) wc.planHighlightText else MaterialTheme.colorScheme.onSurface)
                StatusTagBadge(badge, if (highlight) wc.accent else wc.accentSoft, if (highlight) wc.accentInk else wc.accentSoftText)
            }
            Text(price, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (highlight) wc.accent else MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(4.dp))
            features.forEach { feat ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = if (highlight) wc.accent else wc.successText, modifier = Modifier.size(16.dp))
                    Text(feat, style = MaterialTheme.typography.bodySmall, color = if (highlight) wc.planHighlightText.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurface)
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
