package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.billing.PlanCode
import com.example.cloud.CloudPaymentRequest
import com.example.cloud.CloudSubscription
import com.example.cloud.CloudUserProfile
import com.example.cloud.PaymentMethod
import com.example.cloud.PaymentRequestStatus
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.WakeelColors

private enum class AdminTab(val label: String) {
    PAYMENTS("Payment Queue"),
    ADVOCATES("Advocates & Plans"),
}

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    paymentRequests: List<CloudPaymentRequest>,
    users: List<CloudUserProfile>,
    subscriptions: Map<String, CloudSubscription>,
    onApproveRequest: (CloudPaymentRequest, String) -> Unit,
    onRejectRequest: (CloudPaymentRequest, String) -> Unit,
    onAssignPlan: (String, PlanCode, Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    var activeTab by remember { mutableStateOf(AdminTab.PAYMENTS) }
    var statusFilter by remember { mutableStateOf("ALL") }
    var rejectingReq by remember { mutableStateOf<CloudPaymentRequest?>(null) }
    var assigningUser by remember { mutableStateOf<CloudUserProfile?>(null) }

    val pendingCount = remember(paymentRequests) {
        paymentRequests.count { it.status == PaymentRequestStatus.PENDING.code }
    }
    val filteredRequests = remember(paymentRequests, statusFilter) {
        if (statusFilter == "ALL") paymentRequests
        else paymentRequests.filter { it.status.equals(statusFilter, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = ChamberGold)
                Text(
                    "Admin Dashboard",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                )
            }
            Text(
                "$pendingCount pending · ${users.size} advocates registered",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        if (!isAdmin) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                DiaryNoticeBanner(
                    title = "Restricted Access",
                    text = "This dashboard is restricted to verified ChamberBook administrators.",
                    tone = DiaryNoticeTone.DANGER,
                )
            }
            return@Column
        }

        // Top Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AdminTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { activeTab = tab }
                        .testTag("admin_tab_${tab.name}"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) wc.activeChipBg else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (selected) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (tab == AdminTab.PAYMENTS) Icons.Default.ReceiptLong else Icons.Default.People,
                            contentDescription = null,
                            tint = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (tab == AdminTab.PAYMENTS && pendingCount > 0) "Queue ($pendingCount)" else tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        when (activeTab) {
            AdminTab.PAYMENTS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("ALL", "PENDING", "APPROVED", "REJECTED").forEach { filter ->
                        val active = statusFilter == filter
                        Surface(
                            modifier = Modifier
                                .height(40.dp)
                                .clickable { statusFilter = filter },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) wc.accentSoft else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) wc.accentBorder else Color.Transparent),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = filter,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) wc.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (filteredRequests.isEmpty()) {
                        item {
                            DiaryNoticeBanner(
                                text = "No payment requests in this filter yet.",
                                tone = DiaryNoticeTone.INFO,
                            )
                        }
                    }
                    items(filteredRequests, key = { it.id }) { req ->
                        AdminPaymentRequestCard(
                            request = req,
                            onApprove = { onApproveRequest(req, "Approved via Admin Dashboard") },
                            onReject = { rejectingReq = req },
                        )
                    }
                }
            }

            AdminTab.ADVOCATES -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(users, key = { it.uid }) { profile ->
                        val sub = subscriptions[profile.uid]
                        val plan = PlanCode.fromCode(sub?.planCode)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = profile.lawyerName.ifBlank { profile.displayName }.ifBlank { "Advocate" },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = profile.email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusTagBadge(
                                            text = plan.code.replace("_", " "),
                                            bg = if (plan.isPaid) wc.accentSoft else MaterialTheme.colorScheme.surfaceVariant,
                                            fg = if (plan.isPaid) wc.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (profile.city.isNotBlank()) {
                                            Text(
                                                text = profile.city,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = { assigningUser = profile },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("Set Plan")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectingReq?.let { req ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingReq = null },
            title = { Text("Reject Request") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason (shown to advocate)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectRequest(req, note)
                        rejectingReq = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = wc.dangerText, contentColor = Color.White),
                ) { Text("Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectingReq = null }) { Text("Cancel") } },
        )
    }

    assigningUser?.let { profile ->
        var chosen by remember { mutableStateOf(PlanCode.PRO_MONTHLY) }
        var daysText by remember { mutableStateOf("30") }
        AlertDialog(
            onDismissRequest = { assigningUser = null },
            title = { Text("Assign Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(profile.email, style = MaterialTheme.typography.bodySmall)
                    PlanCode.entries.forEach { plan ->
                        val active = chosen == plan
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable { chosen = plan },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) wc.activeChipBorder else Color.Transparent),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(plan.displayName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                Text(plan.priceLabel, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (chosen.isPaid) {
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = { daysText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Validity (days)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val days = daysText.toIntOrNull() ?: if (chosen == PlanCode.PRO_ANNUAL || chosen == PlanCode.CHAMBER_ANNUAL) 365 else 30
                        onAssignPlan(profile.uid, chosen, days)
                        assigningUser = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChamberGold, contentColor = ChamberGoldInk),
                ) { Text("Save Plan") }
            },
            dismissButton = { TextButton(onClick = { assigningUser = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminPaymentRequestCard(
    request: CloudPaymentRequest,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val wc = WakeelColors
    val status = PaymentRequestStatus.fromCode(request.status)
    val (bg, fg) = when (status) {
        PaymentRequestStatus.APPROVED -> wc.successBg to wc.successText
        PaymentRequestStatus.REJECTED -> wc.dangerBg to wc.dangerText
        PaymentRequestStatus.PENDING -> wc.warningBg to wc.warningText
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.userName.ifBlank { "Advocate" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = request.userEmail,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusTagBadge(text = status.label.uppercase(), bg = bg, fg = fg)
            }
            Text(
                text = "${PlanCode.fromCode(request.planCode).displayName} · PKR ${request.amountPkr} · ${PaymentMethod.fromCode(request.method).label}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = "Ref: ${request.referenceNo}" + if (request.proofNote.isNotBlank()) " · ${request.proofNote}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (status == PaymentRequestStatus.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onApprove,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = wc.successText, contentColor = Color.White),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reject")
                    }
                }
            }
        }
    }
}
