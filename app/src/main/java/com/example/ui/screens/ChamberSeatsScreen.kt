package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.billing.EntitlementState
import com.example.cloud.ChamberInviteStatus
import com.example.cloud.ChamberRole
import com.example.cloud.CloudChamber
import com.example.cloud.CloudChamberInvite
import com.example.cloud.CloudChamberMember
import com.example.core.CourtDate
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.DiaryPrimaryButton
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.WakeelColors

private fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}

private fun shareInviteViaWhatsApp(context: Context, invite: CloudChamberInvite) {
    val restrictedNote = if (invite.inviteeEmail.isNotBlank()) {
        "\nSign in with Google email: ${invite.inviteeEmail}"
    } else {
        ""
    }
    val text = "Assalam-o-Alaikum!\n\nYou are invited to join \"${invite.chamberName}\" on ChamberBook as ${invite.parsedRole.label}.\n\n" +
        "Invite Code: ${invite.code}$restrictedNote\n\n" +
        "How to join:\n1. Open ChamberBook & sign in with Google\n2. Go to Settings → Chamber & Seats\n3. Enter code ${invite.code} and tap Join Chamber."

    val waUri = Uri.parse("https://wa.me/?text=${Uri.encode(text)}")
    val launched = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, waUri).setPackage("com.whatsapp"))
    }.isSuccess || runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, waUri).setPackage("com.whatsapp.w4b"))
    }.isSuccess
    if (!launched) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Chamber Invite")) }
    }
}

@Composable
fun ChamberSeatsScreen(
    entitlement: EntitlementState,
    currentUid: String,
    defaultChamberName: String,
    defaultCity: String,
    chamber: CloudChamber?,
    members: List<CloudChamberMember>,
    invites: List<CloudChamberInvite>,
    isBusy: Boolean,
    onCreateChamber: (name: String, city: String) -> Unit,
    onUpdateChamber: (name: String, city: String) -> Unit,
    onCreateInvite: (role: ChamberRole, email: String) -> Unit,
    onRevokeInvite: (code: String) -> Unit,
    onJoinWithCode: (code: String) -> Unit,
    onUpdateMemberRole: (memberUid: String, newRole: ChamberRole) -> Unit,
    onRemoveMember: (CloudChamberMember) -> Unit,
    onLeaveChamber: () -> Unit,
    onOpenPlans: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val isOwner = chamber != null && chamber.ownerUid == currentUid
    val myMember = remember(members, currentUid) { members.firstOrNull { it.uid == currentUid } }
    val seatsUsed = chamber?.memberUids?.size ?: 0
    val seatLimit = chamber?.seatLimit ?: entitlement.seatLimit.coerceAtLeast(5)
    val openSeats = (seatLimit - seatsUsed).coerceAtLeast(0)
    val openInvites = remember(invites) {
        invites.filter { it.parsedStatus == ChamberInviteStatus.OPEN && !it.isExpired() }
    }

    var showInviteDialog by remember { mutableStateOf(false) }
    var showEditChamberDialog by remember { mutableStateOf(false) }
    var memberToRemove by remember { mutableStateOf<CloudChamberMember?>(null) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showCreateFormInstead by remember { mutableStateOf(true) }

    val badgeLabel = when {
        chamber != null && isOwner -> "OWNER · $seatsUsed/$seatLimit"
        chamber != null -> myMember?.parsedRole?.label?.uppercase() ?: "MEMBER"
        entitlement.canUseSharedChamber -> "${entitlement.seatLimit.coerceAtLeast(5)} SEATS"
        else -> "TEAM"
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Chamber & Seats",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusTagBadge(
                    text = badgeLabel,
                    bg = ChamberGold,
                    fg = ChamberGoldInk,
                )
            }
            Text(
                text = when {
                    chamber != null && isOwner -> "${chamber.name} · Manage associates, clerks & invite codes"
                    chamber != null -> "Member of ${chamber.name}"
                    entitlement.canUseSharedChamber -> "Create your chamber workspace or join an existing team"
                    else -> "Join a Chamber Pack team with an invite code, or upgrade"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (chamber == null) {
                if (entitlement.canUseSharedChamber) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ModePill(
                                    label = "Create Chamber",
                                    selected = showCreateFormInstead,
                                    onClick = { showCreateFormInstead = true },
                                    modifier = Modifier.weight(1f),
                                )
                                ModePill(
                                    label = "Join with Code",
                                    selected = !showCreateFormInstead,
                                    onClick = { showCreateFormInstead = false },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    if (showCreateFormInstead) {
                        item {
                            CreateChamberCard(
                                initialName = defaultChamberName,
                                initialCity = defaultCity,
                                seatLimit = entitlement.seatLimit.coerceAtLeast(5),
                                isBusy = isBusy,
                                onCreate = onCreateChamber,
                            )
                        }
                    } else {
                        item {
                            JoinChamberCard(
                                isBusy = isBusy,
                                onJoin = onJoinWithCode,
                            )
                        }
                    }
                } else {
                    item {
                        JoinChamberCard(
                            isBusy = isBusy,
                            onJoin = onJoinWithCode,
                        )
                    }
                    item {
                        UpgradeChamberBanner(onOpenPlans = onOpenPlans)
                    }
                }
            } else {
                // Active Chamber Overview & Seat Quota Bar
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("chamber_overview_card"),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.2.dp, wc.accentBorder),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(wc.accentSoft),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = null,
                                            tint = wc.accentSoftText,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = chamber.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                chamber.city.takeIf { it.isNotBlank() },
                                                if (isOwner) "Owner workspace" else "Joined as ${myMember?.parsedRole?.label ?: "Member"}",
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isOwner) {
                                    IconButton(
                                        onClick = { showEditChamberDialog = true },
                                        modifier = Modifier.testTag("edit_chamber_button"),
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit chamber details")
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Seats used: $seatsUsed of $seatLimit",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (openSeats == 0) "Full" else "$openSeats open",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (openSeats == 0) wc.dangerText else wc.successText,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (seatsUsed.toFloat() / seatLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = if (openSeats == 0) wc.dangerText else wc.accent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }

                            if (isOwner) {
                                DiaryPrimaryButton(
                                    text = if (openSeats > 0) "Invite Associate / Clerk ($openSeats seat(s) left)" else "All $seatLimit Seats Used",
                                    enabled = !isBusy && openSeats > 0,
                                    icon = Icons.Default.GroupAdd,
                                    onClick = { showInviteDialog = true },
                                    modifier = Modifier.fillMaxWidth().testTag("invite_member_button"),
                                )
                                if (openSeats == 0) {
                                    Text(
                                        text = "Remove an existing member below to free up a seat, or contact support for extra seats.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showLeaveDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("leave_chamber_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = wc.dangerText),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Leave Chamber", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Active Roster
                item {
                    Text(
                        text = "Active Team Seats (${members.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (members.isEmpty()) {
                    item {
                        DiaryNoticeBanner(
                            text = "Loading chamber team seats…",
                            tone = DiaryNoticeTone.INFO,
                        )
                    }
                } else {
                    items(members, key = { it.uid }) { member ->
                        MemberSeatCard(
                            member = member,
                            isCurrentUser = member.uid == currentUid,
                            canManage = isOwner && member.uid != chamber.ownerUid,
                            isBusy = isBusy,
                            onToggleRole = {
                                val nextRole = if (member.parsedRole == ChamberRole.ASSOCIATE) {
                                    ChamberRole.CLERK
                                } else {
                                    ChamberRole.ASSOCIATE
                                }
                                onUpdateMemberRole(member.uid, nextRole)
                            },
                            onRemove = { memberToRemove = member },
                        )
                    }
                }

                // Pending & Recent Invite Codes (Owner only)
                if (isOwner) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Invite Codes (${openInvites.size} active)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            TextButton(
                                onClick = { showInviteDialog = true },
                                enabled = !isBusy && openSeats > 0,
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Code")
                            }
                        }
                    }

                    if (invites.isEmpty()) {
                        item {
                            DiaryNoticeBanner(
                                text = "No invite codes created yet. Tap \"Invite Associate / Clerk\" to generate a single-use 8-character code and share it on WhatsApp.",
                                tone = DiaryNoticeTone.INFO,
                            )
                        }
                    } else {
                        items(invites, key = { it.code }) { invite ->
                            InviteCodeCard(
                                invite = invite,
                                isBusy = isBusy,
                                onCopy = {
                                    copyToClipboard(context, "ChamberBook Invite Code", invite.code)
                                    onNotify("Copied invite code ${invite.code}")
                                },
                                onShareWhatsApp = { shareInviteViaWhatsApp(context, invite) },
                                onRevoke = { onRevokeInvite(invite.code) },
                            )
                        }
                    }
                }

                item {
                    DiaryNoticeBanner(
                        title = "Seat privacy guarantee",
                        text = "Each associate or clerk signs in with their own Google account and keeps their private notes & device cache isolated under their authorized account.",
                        tone = DiaryNoticeTone.INFO,
                    )
                }
            }

            item { UnofficialDisclaimerFooter(isUrdu = false) }
        }
    }

    if (showInviteDialog && chamber != null) {
        CreateInviteDialog(
            chamberName = chamber.name,
            isBusy = isBusy,
            onDismiss = { showInviteDialog = false },
            onCreate = { role, email ->
                onCreateInvite(role, email)
                showInviteDialog = false
            },
        )
    }

    if (showEditChamberDialog && chamber != null) {
        EditChamberDialog(
            currentName = chamber.name,
            currentCity = chamber.city,
            onDismiss = { showEditChamberDialog = false },
            onSave = { name, city ->
                onUpdateChamber(name, city)
                showEditChamberDialog = false
            },
        )
    }

    memberToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { memberToRemove = null },
            title = { Text("Remove seat?") },
            text = {
                Text(
                    "Remove ${target.displayName.ifBlank { target.email }} (${target.parsedRole.label}) from ${chamber?.name.orEmpty()}? This immediately frees 1 seat.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveMember(target)
                        memberToRemove = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = wc.dangerText, contentColor = Color.White),
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { memberToRemove = null }) { Text("Cancel") }
            },
        )
    }

    if (showLeaveDialog && chamber != null) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Leave chamber?") },
            text = {
                Text(
                    "Leave ${chamber.name}? Your personal diary cases remain safe in your own account. You will need a new invite code to rejoin.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveChamber()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = wc.dangerText, contentColor = Color.White),
                ) { Text("Leave") }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Stay") }
            },
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) wc.activeChipBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, wc.activeChipBorder) else null,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreateChamberCard(
    initialName: String,
    initialCity: String,
    seatLimit: Int,
    isBusy: Boolean,
    onCreate: (name: String, city: String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var city by remember(initialCity) { mutableStateOf(initialCity) }
    val wc = WakeelColors

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("create_chamber_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, wc.accentBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(24.dp))
                Column {
                    Text(
                        text = "Set Up Your Chamber",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Chamber Pack active · $seatLimit total seats (1 owner + ${seatLimit - 1} team)",
                        style = MaterialTheme.typography.labelSmall,
                        color = wc.successText,
                    )
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Chamber / Law Firm Name") },
                placeholder = { Text("e.g., Malik Law Associates") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("chamber_name_input"),
            )
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text("City / District Bar (optional)") },
                placeholder = { Text("e.g., Rawalpindi") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("chamber_city_input"),
            )
            DiaryPrimaryButton(
                text = if (isBusy) "Creating…" else "Create Chamber Workspace",
                enabled = !isBusy && name.trim().length >= 2,
                icon = Icons.Default.Add,
                onClick = { onCreate(name.trim(), city.trim()) },
                modifier = Modifier.fillMaxWidth().testTag("create_chamber_button"),
            )
        }
    }
}

@Composable
private fun JoinChamberCard(
    isBusy: Boolean,
    onJoin: (code: String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val wc = WakeelColors

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("join_chamber_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Key, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(22.dp))
                Column {
                    Text(
                        text = "Join a Chamber with Invite Code",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Ask your senior advocate / chamber owner for an 8-character code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(12) },
                label = { Text("Invite Code") },
                placeholder = { Text("e.g., CHB7K4M9") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("chamber_invite_code_input"),
            )
            DiaryPrimaryButton(
                text = if (isBusy) "Verifying…" else "Join Chamber",
                enabled = !isBusy && code.length >= 6,
                icon = Icons.Default.GroupAdd,
                onClick = { onJoin(code) },
                modifier = Modifier.fillMaxWidth().testTag("join_chamber_submit_button"),
            )
        }
    }
}

@Composable
private fun UpgradeChamberBanner(onOpenPlans: () -> Unit) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = wc.accentSoft.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, wc.accentBorder),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = wc.accentSoftText, modifier = Modifier.size(20.dp))
                Text(
                    text = "Need seats for your clerks & associates?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = wc.accentSoftText,
                )
            }
            Text(
                text = "Upgrade to Chamber Pack to create your own law firm workspace and manage up to 5 seats (owner + associates + munshis).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedButton(
                onClick = onOpenPlans,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("chamber_upgrade_cta"),
            ) {
                Text("View Chamber Pack Plan", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MemberSeatCard(
    member: CloudChamberMember,
    isCurrentUser: Boolean,
    canManage: Boolean,
    isBusy: Boolean,
    onToggleRole: () -> Unit,
    onRemove: () -> Unit,
) {
    val wc = WakeelColors
    val initials = remember(member.displayName, member.email) {
        val base = member.displayName.ifBlank { member.email }.trim()
        base.split(" ").filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "M" }
    }
    val (roleBg, roleFg) = when (member.parsedRole) {
        ChamberRole.OWNER -> ChamberGold to ChamberGoldInk
        ChamberRole.ASSOCIATE -> wc.accentSoft to wc.accentSoftText
        ChamberRole.CLERK -> wc.successBg to wc.successText
    }

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("chamber_member_${member.uid}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = member.displayName.ifBlank { "Chamber Member" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isCurrentUser) {
                            Text(
                                text = "(You)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = member.email.ifBlank { "Google Account" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusTagBadge(text = member.parsedRole.label.uppercase(), bg = roleBg, fg = roleFg)
            }

            if (canManage) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onToggleRole,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (member.parsedRole == ChamberRole.ASSOCIATE) "Make Clerk" else "Make Associate",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onRemove,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = wc.dangerText),
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove member", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteCodeCard(
    invite: CloudChamberInvite,
    isBusy: Boolean,
    onCopy: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onRevoke: () -> Unit,
) {
    val wc = WakeelColors
    val expired = invite.parsedStatus == ChamberInviteStatus.OPEN && invite.isExpired()
    val statusText = if (expired) "EXPIRED" else invite.parsedStatus.label.uppercase()
    val (bg, fg) = when {
        expired || invite.parsedStatus == ChamberInviteStatus.REVOKED -> wc.dangerBg to wc.dangerText
        invite.parsedStatus == ChamberInviteStatus.CLAIMED -> wc.successBg to wc.successText
        else -> wc.warningBg to wc.warningText
    }
    val canAct = invite.parsedStatus == ChamberInviteStatus.OPEN && !expired

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("chamber_invite_${invite.code}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invite.code,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = buildString {
                            append(invite.parsedRole.label)
                            if (invite.inviteeEmail.isNotBlank()) append(" · ${invite.inviteeEmail}")
                            if (invite.expiresAtMillis > 0L && canAct) {
                                append(" · Expires ${CourtDate.formatCheckedTimestamp(invite.expiresAtMillis, false)}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusTagBadge(text = statusText, bg = bg, fg = fg)
            }

            if (canAct) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onCopy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    OutlinedButton(
                        onClick = onShareWhatsApp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    OutlinedButton(
                        onClick = onRevoke,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = wc.dangerText),
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Icon(Icons.Default.Block, contentDescription = "Revoke invite", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateInviteDialog(
    chamberName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (ChamberRole, String) -> Unit,
) {
    var selectedRole by remember { mutableStateOf(ChamberRole.CLERK) }
    var email by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invite Team Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Generate a single-use 8-character invite code for $chamberName (valid 7 days).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModePill(
                        label = "Clerk (Munshi)",
                        selected = selectedRole == ChamberRole.CLERK,
                        onClick = { selectedRole = ChamberRole.CLERK },
                        modifier = Modifier.weight(1f),
                    )
                    ModePill(
                        label = "Associate",
                        selected = selectedRole == ChamberRole.ASSOCIATE,
                        onClick = { selectedRole = ChamberRole.ASSOCIATE },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Restrict to Google email (optional)") },
                    placeholder = { Text("Leave blank for anyone with code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_email_input"),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && (email.isBlank() || email.contains("@")),
                onClick = { onCreate(selectedRole, email.trim()) },
                modifier = Modifier.testTag("confirm_create_invite_button"),
            ) { Text("Generate Code") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun EditChamberDialog(
    currentName: String,
    currentCity: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    var city by remember(currentCity) { mutableStateOf(currentCity) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Chamber Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Chamber / Law Firm Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City / District Bar (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2,
                onClick = { onSave(name.trim(), city.trim()) },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
