package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.CourtDate
import com.example.core.rememberDebouncedClick
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.ShareLawyerCardSheet
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.UrduSubtitleStyle
import com.example.ui.theme.WakeelColors

@Composable
fun CaseDetailScreen(
    item: CaseWithDetails?,
    settings: SettingsEntity,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClearChangeFlag: () -> Unit,
    onSaveLawyerFields: (String, String, String, String, String, String, Boolean) -> Unit,
    onAddManualDate: (String, String) -> Unit,
    onDeleteManualDate: (Long) -> Unit,
    onShareImage: (CardTheme) -> Unit,
    onShareText: () -> Unit,
    onDeleteCase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val isUrdu = settings.language == "ur"
    val todayIso = remember { CourtDate.todayIso() }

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

    // Group hearing history by judge preserving newest-first order
    val courtGroups = remember(item.hearings) {
        val groups = mutableListOf<Pair<String, List<com.example.data.HearingEntity>>>()
        var currentJudge = ""
        var currentList = mutableListOf<com.example.data.HearingEntity>()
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
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    if (c.titleUr.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = c.titleUr,
                                style = UrduSubtitleStyle,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (c.uuid.isNotBlank()) {
                    IconButton(
                        onClick = safeRefresh,
                        modifier = Modifier.testTag("detail_refresh_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh case from court portal", tint = wc.accent)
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

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Hero Amber Next Hearing Card (matching mockup!)
            item {
                val cardBg = if (isDisposed) wc.successBg else wc.heroCardBg
                val cardFg = if (isDisposed) wc.successText else wc.heroCardInk
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    shadowElevation = 3.dp,
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val kicker = when {
                                isDisposed -> "CASE DECIDED"
                                effectiveDate != null -> "NEXT HEARING · ${CourtDate.relativeLabel(effectiveDate, todayIso, isUrdu).uppercase()}"
                                else -> "DATE AWAITED"
                            }
                            Text(
                                text = "● $kicker",
                                style = MaterialTheme.typography.labelSmall,
                                color = cardFg.copy(alpha = 0.85f),
                            )
                            StatusTagBadge(
                                text = c.status,
                                bg = Color.White.copy(alpha = 0.45f),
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
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = cardFg,
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        if (c.stage.isNotBlank()) {
                            Text(
                                text = c.stage,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = cardFg,
                            )
                        }
                        if (c.judgeName.isNotBlank()) {
                            Text(
                                text = c.judgeName,
                                style = MaterialTheme.typography.bodySmall,
                                color = cardFg.copy(alpha = 0.85f),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Last checked: ${CourtDate.formatCheckedTimestamp(c.lastCheckedAt, isUrdu)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cardFg.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            // Change alert banner
            if (c.changedFlag && c.changeMessage.isNotBlank()) {
                item {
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
                item {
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
                                    text = "Two different dates recorded",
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

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (c.clientPhone.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.clientPhone}"))
                                context.startActivity(dial)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("call_client_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Call", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = { showNoteDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("edit_notes_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Notes", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { showManualDateDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_manual_date_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Date", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Prominent Share Lawyer Card CTA (matching mockup!)
            item {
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
                        text = if (isUrdu) "کلائنٹ کو تاریخ / کارڈ بھیجیں" else "Send date & card to client",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Case Metadata Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MetaRow("Case No.", "${c.caseNo} · ${c.districtName}")
                        if (c.category.isNotBlank()) MetaRow("Category", c.category)
                        if (c.firNo.isNotBlank()) {
                            MetaRow("FIR", "${c.firNo}/${c.firYear} · PS ${c.policeStation}")
                        }
                        if (c.offence.isNotBlank()) MetaRow("Offence", c.offence)
                        if (c.institutionDate != null) {
                            MetaRow("Instituted", "${c.institutionNo.ifEmpty { "0" }} / ${CourtDate.toDisplayDmy(c.institutionDate)}")
                        }
                        if (c.causeListSerialNo != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Cause list serial", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusTagBadge("Sr #${c.causeListSerialNo} (${c.causeListDateIso?.let { CourtDate.formatDayMonth(it) }.orEmpty()})", wc.infoBg, wc.infoText)
                            }
                        }
                    }
                }
            }

            // Lawyer Private Notes Card
            if (c.clientName.isNotBlank() || c.mySide.isNotBlank() || c.notes.isNotBlank() || c.feeNote.isNotBlank() || c.tag.isNotBlank()) {
                item {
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
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Private Lawyer Diary", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            if (c.clientName.isNotBlank()) MetaRow("Client", "${c.clientName}${if (c.clientPhone.isNotBlank()) " · ${c.clientPhone}" else ""}")
                            if (c.mySide.isNotBlank()) MetaRow("My side", c.mySide)
                            if (c.tag.isNotBlank()) MetaRow("Tag", c.tag)
                            if (c.feeNote.isNotBlank()) MetaRow("Fee note", c.feeNote)
                            if (c.notes.isNotBlank()) {
                                Text(
                                    text = c.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            // Manual Dates (told in court, not yet online)
            if (item.manualDates.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Manual Diary Dates", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            item.manualDates.forEach { md ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(CourtDate.formatFriendlyDate(md.date, true, isUrdu), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                        if (md.note.isNotBlank()) Text(md.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            // Disposal Detail (for decided cases)
            item.disposal?.let { disp ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = wc.successBg.copy(alpha = if (wc.isDark) 0.9f else 0.7f),
                        border = BorderStroke(1.dp, wc.successText.copy(alpha = 0.35f)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Disposal Detail", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = wc.successText)
                            if (disp.decidedBy.isNotBlank()) MetaRow("Decided by", disp.decidedBy)
                            disp.decisionDate?.let { MetaRow("Decision date", CourtDate.formatFriendlyDate(it)) }
                            if (disp.decisionType.isNotBlank()) MetaRow("Decision type", disp.decisionType)
                            if (disp.result.isNotBlank()) MetaRow("Result", disp.result)
                            if (disp.shortOrder.isNotBlank()) MetaRow("Short order", disp.shortOrder)
                        }
                    }
                }
            }

            // Proceeding History grouped by Judge (current court expanded, earlier courts collapsible!)
            if (courtGroups.isNotEmpty()) {
                item {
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
                            Text("Proceeding History", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                            val currentGroup = courtGroups.first()
                            CourtHistoryGroup(judge = currentGroup.first, rows = currentGroup.second)

                            if (courtGroups.size > 1) {
                                val earlierCount = courtGroups.size - 1
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { expandEarlierCourts = !expandEarlierCourts }
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Earlier courts ($earlierCount)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(
                                        imageVector = if (expandEarlierCourts) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = "Toggle earlier courts",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                AnimatedVisibility(visible = expandEarlierCourts) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        courtGroups.drop(1).forEach { (judge, rows) ->
                                            CourtHistoryGroup(judge = judge, rows = rows)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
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
                    Text("Remove from diary", color = wc.dangerText)
                }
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
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CourtHistoryGroup(
    judge: String,
    rows: List<com.example.data.HearingEntity>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = judge,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
        )
        rows.forEach { h ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(WakeelColors.accent),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = CourtDate.toDisplayShortDate(h.date),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = h.stage.ifEmpty { "Proceeding" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (h.shortOrder.isNotBlank()) {
                        Text(
                            text = h.shortOrder,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }
    }
}
