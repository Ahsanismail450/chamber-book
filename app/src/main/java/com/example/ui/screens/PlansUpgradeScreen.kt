package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.billing.EntitlementState
import com.example.billing.PlanCode
import com.example.billing.SubscriptionConfig
import com.example.cloud.CloudPaymentRequest
import com.example.cloud.PaymentMethod
import com.example.cloud.PaymentRequestStatus
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.WakeelColors

private fun openSupportEmail(context: Context, planLabel: String, userEmail: String) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:${SubscriptionConfig.SUPPORT_EMAIL}")
        putExtra(Intent.EXTRA_SUBJECT, "ChamberBook Demo / Upgrade Request — $planLabel")
        putExtra(
            Intent.EXTRA_TEXT,
            "Assalam-o-Alaikum ChamberBook Team,\n\nI would like a demo / upgrade to $planLabel.\nAccount email: $userEmail\nChamber / City: \nContact phone: \n",
        )
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Contact ChamberBook Support")) }
}

private fun openWhatsAppSupport(context: Context, planLabel: String, userEmail: String) {
    val message = Uri.encode(
        "Assalam-o-Alaikum! I want a demo / upgrade for ChamberBook ($planLabel). My account: $userEmail",
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        setPackage("com.whatsapp")
        putExtra(Intent.EXTRA_TEXT, Uri.decode(message))
    }
    runCatching { context.startActivity(intent) }.onFailure {
        openSupportEmail(context, planLabel, userEmail)
    }
}

@Composable
fun PlansUpgradeScreen(
    entitlement: EntitlementState,
    userEmail: String,
    lawyerName: String,
    myRequests: List<CloudPaymentRequest>,
    onSubmitPaymentRequest: (PlanCode, PaymentMethod, String, String, String, (Boolean) -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    var annualBilling by remember { mutableStateOf(false) }
    var paymentDialogPlan by remember { mutableStateOf<PlanCode?>(null) }

    val proPlan = if (annualBilling) PlanCode.PRO_ANNUAL else PlanCode.PRO_MONTHLY
    val chamberPlan = if (annualBilling) PlanCode.CHAMBER_ANNUAL else PlanCode.CHAMBER_MONTHLY

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Plans & Upgrades",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                )
                StatusTagBadge(
                    text = entitlement.planCode.code.replace("_", " "),
                    bg = ChamberGold,
                    fg = ChamberGoldInk,
                )
            }
            Text(
                entitlement.statusBanner,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.80f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Direct communication notice
            item {
                DiaryNoticeBanner(
                    title = "Direct Activation — No Auto-Billing",
                    text = "Upgrades are handled personally via demo & direct payment (JazzCash, Easypaisa, Raast, or Bank Transfer). Tap Contact Support or submit your payment reference below.",
                    tone = DiaryNoticeTone.INFO,
                )
            }

            // Billing cycle switcher
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BillingCyclePill(
                            label = "Monthly",
                            selected = !annualBilling,
                            onClick = { annualBilling = false },
                            modifier = Modifier.weight(1f).testTag("billing_monthly_pill"),
                        )
                        BillingCyclePill(
                            label = "Annual (Save 33%)",
                            selected = annualBilling,
                            onClick = { annualBilling = true },
                            modifier = Modifier.weight(1f).testTag("billing_annual_pill"),
                        )
                    }
                }
            }

            // Tier 1: Free (Diary Starter)
            item {
                TierCard(
                    title = "Free (Diary Starter)",
                    targetUser = "Juniors & trial users",
                    price = "PKR 0",
                    subPrice = "Always free",
                    badge = if (entitlement.planCode == PlanCode.FREE) "CURRENT PLAN" else "STARTER",
                    features = listOf(
                        "Manual peshi diary & fast offline reading",
                        "Basic hearing reminders (evening/morning/1h)",
                        "Up to ${SubscriptionConfig.FREE_TIER_CASE_LIMIT} active cases",
                        "Basic digital visiting card & export backup",
                    ),
                    highlight = false,
                    accentColor = wc.successText,
                    footer = null,
                )
            }

            // Tier 2: Advocate Pro
            item {
                val isCurrent = entitlement.planCode == PlanCode.PRO_MONTHLY || entitlement.planCode == PlanCode.PRO_ANNUAL
                TierCard(
                    title = "Advocate Pro",
                    targetUser = "Solo practitioners",
                    price = if (annualBilling) SubscriptionConfig.PRO_ANNUAL_LABEL else SubscriptionConfig.PRO_MONTHLY_LABEL,
                    subPrice = if (annualBilling) "Or ${SubscriptionConfig.PRO_MONTHLY_LABEL}" else "Or ${SubscriptionConfig.PRO_ANNUAL_LABEL}",
                    badge = if (isCurrent) "ACTIVE" else "MOST POPULAR",
                    features = listOf(
                        "Unlimited cases across all 36 Punjab districts",
                        "Court-clash & overlapping hearing alerts",
                        "Bilingual Urdu/English WhatsApp templates",
                        "Clean shareable chamber visiting card",
                        "Encrypted cloud + local backup (${SubscriptionConfig.OFFLINE_GRACE_DAYS}-day grace)",
                    ),
                    highlight = true,
                    accentColor = wc.accent,
                    footer = {
                        TierActionButtons(
                            planCode = proPlan,
                            userEmail = userEmail,
                            onRequestDemo = { openWhatsAppSupport(context, proPlan.displayName, userEmail) },
                            onEmailSupport = { openSupportEmail(context, proPlan.displayName, userEmail) },
                            onSubmitProof = { paymentDialogPlan = proPlan },
                            isHighlighted = true,
                        )
                    },
                )
            }

            // Tier 3: Chamber Pack
            item {
                val isCurrent = entitlement.planCode == PlanCode.CHAMBER_MONTHLY || entitlement.planCode == PlanCode.CHAMBER_ANNUAL
                TierCard(
                    title = "Chamber Pack",
                    targetUser = "Small chambers (up to 5 seats)",
                    price = if (annualBilling) SubscriptionConfig.CHAMBER_ANNUAL_LABEL else SubscriptionConfig.CHAMBER_MONTHLY_LABEL,
                    subPrice = if (annualBilling) "Or ${SubscriptionConfig.CHAMBER_MONTHLY_LABEL}" else "Or ${SubscriptionConfig.CHAMBER_ANNUAL_LABEL}",
                    badge = if (isCurrent) "ACTIVE" else "UP TO 5 SEATS",
                    features = listOf(
                        "Everything in Advocate Pro",
                        "Shared clerk & associate seat access (up to 5)",
                        "\"Today's Court Run\" printable/shareable sheets",
                        "Firm-branded visiting cards & case updates",
                        "Client fee & balance ledger",
                    ),
                    highlight = false,
                    accentColor = MaterialTheme.colorScheme.primary,
                    footer = {
                        TierActionButtons(
                            planCode = chamberPlan,
                            userEmail = userEmail,
                            onRequestDemo = { openWhatsAppSupport(context, chamberPlan.displayName, userEmail) },
                            onEmailSupport = { openSupportEmail(context, chamberPlan.displayName, userEmail) },
                            onSubmitProof = { paymentDialogPlan = chamberPlan },
                            isHighlighted = false,
                        )
                    },
                )
            }

            // Submitted Payment Requests History
            if (myRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "Your Upgrade Requests",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(myRequests, key = { it.id }) { req ->
                    val status = PaymentRequestStatus.fromCode(req.status)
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
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = PlanCode.fromCode(req.planCode).displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                StatusTagBadge(text = status.label.uppercase(), bg = bg, fg = fg)
                            }
                            Text(
                                text = "PKR ${req.amountPkr} · ${PaymentMethod.fromCode(req.method).label} · Ref: ${req.referenceNo}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (req.reviewNote.isNotBlank()) {
                                Text(
                                    text = "Admin note: ${req.reviewNote}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg,
                                )
                            }
                        }
                    }
                }
            }

            item { UnofficialDisclaimerFooter(isUrdu = false) }
        }
    }

    paymentDialogPlan?.let { targetPlan ->
        SubmitPaymentProofDialog(
            planCode = targetPlan,
            onDismiss = { paymentDialogPlan = null },
            onSubmit = { method, refNo, note ->
                onSubmitPaymentRequest(targetPlan, method, refNo, note, lawyerName) { ok ->
                    if (ok) paymentDialogPlan = null
                }
            },
        )
    }
}

@Composable
private fun BillingCyclePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    Surface(
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) wc.activeChipBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, wc.activeChipBorder) else null,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) wc.activeChipText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TierCard(
    title: String,
    targetUser: String,
    price: String,
    subPrice: String,
    badge: String,
    features: List<String>,
    highlight: Boolean,
    accentColor: Color,
    footer: (@Composable () -> Unit)?,
) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (highlight) wc.planHighlightBg else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlight) 2.dp else 1.dp,
            color = if (highlight) wc.accent else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (highlight) wc.planHighlightText else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = targetUser,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (highlight) wc.planHighlightText.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusTagBadge(
                    text = badge,
                    bg = if (highlight) wc.accent else wc.accentSoft,
                    fg = if (highlight) wc.accentInk else wc.accentSoftText,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = price,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = accentColor,
                )
                Text(
                    text = subPrice,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlight) wc.planHighlightText.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            features.forEach { feat ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.padding(top = 2.dp).size(16.dp),
                    )
                    Text(
                        text = feat,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (highlight) wc.planHighlightText.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (footer != null) {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(
                    color = if (highlight) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.outlineVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                footer()
            }
        }
    }
}

@Composable
private fun TierActionButtons(
    planCode: PlanCode,
    userEmail: String,
    onRequestDemo: () -> Unit,
    onEmailSupport: () -> Unit,
    onSubmitProof: () -> Unit,
    isHighlighted: Boolean,
) {
    val wc = WakeelColors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onRequestDemo,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("contact_support_${planCode.code}"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isHighlighted) wc.accent else wc.primaryAction,
                contentColor = if (isHighlighted) wc.accentInk else wc.primaryActionContent,
            ),
        ) {
            Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Contact Support for Demo / Upgrade", fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSubmitProof,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("submit_proof_${planCode.code}"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Payment Proof", maxLines = 1)
            }
            OutlinedButton(
                onClick = onEmailSupport,
                modifier = Modifier
                    .weight(0.7f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Email", maxLines = 1)
            }
        }
        if (userEmail.isNotBlank()) {
            Text(
                text = "Include account: $userEmail",
                style = MaterialTheme.typography.labelSmall,
                color = if (isHighlighted) wc.planHighlightText.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SubmitPaymentProofDialog(
    planCode: PlanCode,
    onDismiss: () -> Unit,
    onSubmit: (PaymentMethod, String, String) -> Unit,
) {
    val wc = WakeelColors
    var selectedMethod by remember { mutableStateOf(PaymentMethod.JAZZCASH) }
    var referenceNo by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = wc.accent)
                Text("Submit Payment Proof", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${planCode.displayName} — PKR ${planCode.amountPkr}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "Select method:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PaymentMethod.entries.forEach { method ->
                        val active = method == selectedMethod
                        Surface(
                            modifier = Modifier
                                .height(40.dp)
                                .clickable { selectedMethod = method },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = method.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = referenceNo,
                    onValueChange = { referenceNo = it },
                    label = { Text("Transaction ID / Reference #") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_ref_input"),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Sender phone / note (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = referenceNo.trim().length >= 3,
                onClick = { onSubmit(selectedMethod, referenceNo, note) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = wc.primaryAction,
                    contentColor = wc.primaryActionContent,
                ),
                modifier = Modifier.testTag("submit_payment_request_confirm"),
            ) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
