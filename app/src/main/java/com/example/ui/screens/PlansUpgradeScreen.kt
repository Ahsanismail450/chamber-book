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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.billing.EntitlementState
import com.example.billing.PlanCode
import com.example.billing.SubscriptionConfig
import com.example.cloud.CloudPaymentRequest
import com.example.cloud.PaymentMethod
import com.example.cloud.PaymentRequestStatus
import com.example.core.CourtDate
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.WakeelColors

private fun openSupportEmail(
    context: Context,
    subject: String,
    body: String,
) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:${SubscriptionConfig.SUPPORT_EMAIL}")
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Email ChamberBook Support")) }
}

private fun openWhatsAppSupport(
    context: Context,
    messageText: String,
    fallbackSubject: String,
) {
    val waUri = Uri.parse(
        "https://wa.me/${SubscriptionConfig.SUPPORT_WHATSAPP_INTL}?text=${Uri.encode(messageText)}",
    )
    // Try official WhatsApp, then WhatsApp Business, then generic browser/app link, then Email
    val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
    for (pkg in candidates) {
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage(pkg)
            }
            context.startActivity(intent)
        }.isSuccess
        if (launched) return
    }
    val openedBrowser = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
    }.isSuccess
    if (!openedBrowser) {
        openSupportEmail(context, fallbackSubject, messageText)
    }
}

private enum class TierActionMode {
    UPGRADE,
    CURRENT_PLAN,
    INCLUDED_DOWNGRADE,
    FREE_CANCEL,
}

@Composable
fun PlansUpgradeScreen(
    entitlement: EntitlementState,
    userEmail: String,
    lawyerName: String,
    myRequests: List<CloudPaymentRequest>,
    onSubmitPaymentRequest: (PlanCode, PaymentMethod, String, String, String, (Boolean) -> Unit) -> Unit,
    onOpenChamber: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    var annualBilling by remember {
        mutableStateOf(
            entitlement.planCode == PlanCode.PRO_ANNUAL || entitlement.planCode == PlanCode.CHAMBER_ANNUAL,
        )
    }
    var paymentDialogPlan by remember { mutableStateOf<PlanCode?>(null) }
    var cancelDialogPlan by remember { mutableStateOf<PlanCode?>(null) }

    val proPlan = if (annualBilling) PlanCode.PRO_ANNUAL else PlanCode.PRO_MONTHLY
    val chamberPlan = if (annualBilling) PlanCode.CHAMBER_ANNUAL else PlanCode.CHAMBER_MONTHLY

    val currentPlan = entitlement.planCode
    val isProActive = currentPlan == PlanCode.PRO_MONTHLY || currentPlan == PlanCode.PRO_ANNUAL
    val isChamberActive = currentPlan == PlanCode.CHAMBER_MONTHLY || currentPlan == PlanCode.CHAMBER_ANNUAL
    val isPaidActive = isProActive || isChamberActive

    val expiryLabel = remember(entitlement.expiresAtMillis) {
        if (entitlement.expiresAtMillis > 0L) {
            "Active until ${CourtDate.formatCheckedTimestamp(entitlement.expiresAtMillis, false)}"
        } else {
            ""
        }
    }

    val sendUpgradeWhatsApp: (PlanCode) -> Unit = { target ->
        val actionWord = if (currentPlan == target) "renew / extend" else "upgrade to"
        val msg = "Assalam-o-Alaikum! I would like to $actionWord ChamberBook ${target.displayName} (${target.priceLabel}).\n" +
            "Current plan: ${currentPlan.displayName}\n" +
            "Account email: ${userEmail.ifBlank { "N/A" }}\n" +
            "Advocate: ${lawyerName.ifBlank { "N/A" }}"
        openWhatsAppSupport(context, msg, "ChamberBook Plan Request — ${target.displayName}")
    }

    val sendUpgradeEmail: (PlanCode) -> Unit = { target ->
        val actionWord = if (currentPlan == target) "Renewal / Extension" else "Demo / Upgrade"
        val body = "Assalam-o-Alaikum ChamberBook Team,\n\n" +
            "I would like a $actionWord for ${target.displayName} (${target.priceLabel}).\n" +
            "Current plan: ${currentPlan.displayName}\n" +
            "Account email: $userEmail\n" +
            "Advocate name: $lawyerName\n" +
            "Chamber / City: \n" +
            "WhatsApp phone: \n"
        openSupportEmail(context, "ChamberBook $actionWord — ${target.displayName}", body)
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = true, onBackClick = onBack) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Plans & Upgrades",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusTagBadge(
                    text = when {
                        isChamberActive -> "CHAMBER"
                        isProActive -> "PRO"
                        else -> "FREE"
                    },
                    bg = ChamberGold,
                    fg = ChamberGoldInk,
                )
            }
            Text(
                text = entitlement.statusBanner,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.82f),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Direct Admin Support Contact Card
            item {
                SupportContactCard(
                    userEmail = userEmail,
                    currentPlan = currentPlan,
                    expiryLabel = expiryLabel,
                    onWhatsApp = {
                        val msg = "Assalam-o-Alaikum ChamberBook Support! I need help with my account (${userEmail.ifBlank { "N/A" }}). Current plan: ${currentPlan.displayName}."
                        openWhatsAppSupport(context, msg, "ChamberBook Support Request")
                    },
                    onEmail = {
                        openSupportEmail(
                            context,
                            "ChamberBook Support Request",
                            "Assalam-o-Alaikum,\n\nAccount: $userEmail\nCurrent plan: ${currentPlan.displayName}\n\nHow can we help:\n",
                        )
                    },
                    onManageChamber = if (isChamberActive) onOpenChamber else null,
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
                    badge = if (!isPaidActive) "CURRENT PLAN" else "STARTER",
                    features = listOf(
                        "Manual peshi diary & fast offline reading",
                        "Basic hearing reminders (evening/morning/1h)",
                        "Up to ${SubscriptionConfig.FREE_TIER_CASE_LIMIT} active cases",
                        "Basic digital visiting card & export backup",
                        "Small banner ads (upgrade to remove)",
                    ),
                    highlight = false,
                    accentColor = wc.successText,
                    footer = if (isPaidActive) {
                        {
                            TierActionButtons(
                                planCode = PlanCode.FREE,
                                actionMode = TierActionMode.FREE_CANCEL,
                                primaryLabel = "Cancel Paid Plan & Return to Free",
                                isHighlighted = false,
                                onPrimary = { cancelDialogPlan = currentPlan },
                                onEmailSupport = { sendUpgradeEmail(PlanCode.FREE) },
                                onSubmitProof = {},
                                onCancelPlan = { cancelDialogPlan = currentPlan },
                            )
                        }
                    } else null,
                )
            }

            // Tier 2: Advocate Pro
            item {
                val proMode = when {
                    isProActive -> TierActionMode.CURRENT_PLAN
                    isChamberActive -> TierActionMode.INCLUDED_DOWNGRADE
                    else -> TierActionMode.UPGRADE
                }
                val proBadge = when {
                    currentPlan == proPlan -> "CURRENT PLAN"
                    isProActive -> "YOUR TIER"
                    isChamberActive -> "INCLUDED"
                    else -> "MOST POPULAR"
                }
                val proPrimaryLabel = when {
                    currentPlan == proPlan -> "Renew / Extend Plan"
                    isProActive -> if (annualBilling) "Switch to Annual (Save 33%)" else "Switch to Monthly"
                    isChamberActive -> "Switch to Advocate Pro"
                    else -> "Upgrade via WhatsApp"
                }
                TierCard(
                    title = "Advocate Pro",
                    targetUser = "Solo practitioners",
                    price = if (annualBilling) SubscriptionConfig.PRO_ANNUAL_LABEL else SubscriptionConfig.PRO_MONTHLY_LABEL,
                    subPrice = if (annualBilling) "Or ${SubscriptionConfig.PRO_MONTHLY_LABEL}" else "Or ${SubscriptionConfig.PRO_ANNUAL_LABEL}",
                    badge = proBadge,
                    features = listOf(
                        "Unlimited cases across all 36 Punjab districts",
                        "Court-clash & overlapping hearing alerts",
                        "Bilingual Urdu/English WhatsApp templates",
                        "Clean shareable chamber visiting card",
                        "Encrypted cloud + local backup (${SubscriptionConfig.OFFLINE_GRACE_DAYS}-day grace)",
                        "Ad-free experience (zero ads)",
                    ),
                    highlight = true,
                    accentColor = wc.accent,
                    footer = {
                        TierActionButtons(
                            planCode = proPlan,
                            actionMode = proMode,
                            primaryLabel = proPrimaryLabel,
                            isHighlighted = true,
                            onPrimary = {
                                if (isChamberActive) cancelDialogPlan = currentPlan
                                else sendUpgradeWhatsApp(proPlan)
                            },
                            onEmailSupport = { sendUpgradeEmail(proPlan) },
                            onSubmitProof = { paymentDialogPlan = proPlan },
                            onCancelPlan = { cancelDialogPlan = currentPlan },
                        )
                    },
                )
            }

            // Tier 3: Chamber Pack
            item {
                val chamberMode = when {
                    isChamberActive -> TierActionMode.CURRENT_PLAN
                    else -> TierActionMode.UPGRADE
                }
                val chamberBadge = when {
                    currentPlan == chamberPlan -> "CURRENT PLAN"
                    isChamberActive -> "YOUR TIER"
                    isProActive -> "UPGRADE"
                    else -> "UP TO 5 SEATS"
                }
                val chamberPrimaryLabel = when {
                    currentPlan == chamberPlan -> "Renew / Extend Plan"
                    isChamberActive -> if (annualBilling) "Switch to Annual (Save 33%)" else "Switch to Monthly"
                    isProActive -> "Upgrade to Chamber Pack"
                    else -> "Upgrade via WhatsApp"
                }
                TierCard(
                    title = "Chamber Pack",
                    targetUser = "Small chambers (up to 5 seats)",
                    price = if (annualBilling) SubscriptionConfig.CHAMBER_ANNUAL_LABEL else SubscriptionConfig.CHAMBER_MONTHLY_LABEL,
                    subPrice = if (annualBilling) "Or ${SubscriptionConfig.CHAMBER_MONTHLY_LABEL}" else "Or ${SubscriptionConfig.CHAMBER_ANNUAL_LABEL}",
                    badge = chamberBadge,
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isChamberActive) {
                                Button(
                                    onClick = onOpenChamber,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("plans_manage_chamber_seats_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = wc.accent,
                                        contentColor = wc.accentInk,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Manage Chamber & Seats",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            TierActionButtons(
                                planCode = chamberPlan,
                                actionMode = chamberMode,
                                primaryLabel = chamberPrimaryLabel,
                                isHighlighted = false,
                                onPrimary = { sendUpgradeWhatsApp(chamberPlan) },
                                onEmailSupport = { sendUpgradeEmail(chamberPlan) },
                                onSubmitProof = { paymentDialogPlan = chamberPlan },
                                onCancelPlan = { cancelDialogPlan = currentPlan },
                            )
                        }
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
                                    modifier = Modifier.weight(1f),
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

    cancelDialogPlan?.let { activePlan ->
        CancelSubscriptionDialog(
            activePlan = activePlan,
            onDismiss = { cancelDialogPlan = null },
            onCancelViaWhatsApp = { reason ->
                val msg = "Assalam-o-Alaikum ChamberBook Admin,\n\nI would like to cancel / change my subscription.\n" +
                    "Current plan: ${activePlan.displayName}\n" +
                    "Account email: ${userEmail.ifBlank { "N/A" }}\n" +
                    if (reason.isNotBlank()) "Reason: $reason\n" else ""
                openWhatsAppSupport(context, msg, "ChamberBook Cancel / Change Subscription")
                cancelDialogPlan = null
            },
            onCancelViaEmail = { reason ->
                val body = "Assalam-o-Alaikum ChamberBook Admin,\n\nI would like to cancel / change my subscription.\n" +
                    "Current plan: ${activePlan.displayName}\n" +
                    "Account email: $userEmail\n" +
                    if (reason.isNotBlank()) "Reason: $reason\n" else ""
                openSupportEmail(context, "Cancel / Change Subscription — ${activePlan.displayName}", body)
                cancelDialogPlan = null
            },
        )
    }
}

@Composable
private fun SupportContactCard(
    userEmail: String,
    currentPlan: PlanCode,
    expiryLabel: String,
    onWhatsApp: () -> Unit,
    onEmail: () -> Unit,
    onManageChamber: (() -> Unit)? = null,
) {
    val wc = WakeelColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, wc.accentBorder),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.SupportAgent,
                    contentDescription = null,
                    tint = wc.accentSoftText,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Direct Activation — No Auto-Billing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Current: ${currentPlan.displayName}" + if (expiryLabel.isNotBlank()) " · $expiryLabel" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = "Upgrades, renewals & cancellations are handled personally via JazzCash, Easypaisa, Raast, or Bank Transfer. Reach support directly:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onWhatsApp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("support_whatsapp_direct"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SubscriptionConfig.SUPPORT_WHATSAPP_DISPLAY,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onEmail,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("support_email_direct"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Email Support",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onManageChamber != null) {
                Button(
                    onClick = onManageChamber,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("support_manage_chamber_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Manage Chamber Seats",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = "${SubscriptionConfig.SUPPORT_EMAIL}" + if (userEmail.isNotBlank()) " · Account: $userEmail" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) wc.activeChipBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, wc.activeChipBorder) else null,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                    bg = if (badge == "CURRENT PLAN") wc.successBg else if (highlight) wc.accent else wc.accentSoft,
                    fg = if (badge == "CURRENT PLAN") wc.successText else if (highlight) wc.accentInk else wc.accentSoftText,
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
                    color = if (highlight) wc.planHighlightText.copy(alpha = 0.18f) else MaterialTheme.colorScheme.outlineVariant,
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
    actionMode: TierActionMode,
    primaryLabel: String,
    isHighlighted: Boolean,
    onPrimary: () -> Unit,
    onEmailSupport: () -> Unit,
    onSubmitProof: () -> Unit,
    onCancelPlan: () -> Unit,
) {
    val wc = WakeelColors
    val secondaryContentColor = if (isHighlighted) wc.planHighlightText else MaterialTheme.colorScheme.onSurface
    val secondaryBorderColor = if (isHighlighted) {
        wc.planHighlightText.copy(alpha = 0.34f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (actionMode == TierActionMode.FREE_CANCEL) {
            OutlinedButton(
                onClick = onCancelPlan,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cancel_subscription_free_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, wc.dangerText.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = wc.dangerText),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            return@Column
        }

        if (actionMode == TierActionMode.INCLUDED_DOWNGRADE) {
            OutlinedButton(
                onClick = onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("downgrade_plan_${planCode.code}"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, secondaryBorderColor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = secondaryContentColor),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            return@Column
        }

        Button(
            onClick = onPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("contact_support_${planCode.code}"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isHighlighted) wc.accent else wc.primaryAction,
                contentColor = if (isHighlighted) wc.accentInk else wc.primaryActionContent,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = primaryLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onSubmitProof,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("submit_proof_${planCode.code}"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, secondaryBorderColor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = secondaryContentColor),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Payment Proof",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            OutlinedButton(
                onClick = onEmailSupport,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, secondaryBorderColor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = secondaryContentColor),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Email Support",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
        }

        if (actionMode == TierActionMode.CURRENT_PLAN) {
            OutlinedButton(
                onClick = onCancelPlan,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cancel_subscription_${planCode.code}"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (isHighlighted) Color(0xFFFCA5A5).copy(alpha = 0.6f) else wc.dangerText.copy(alpha = 0.45f),
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isHighlighted) Color(0xFFFCA5A5) else wc.dangerText,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Cancel Subscription",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun CancelSubscriptionDialog(
    activePlan: PlanCode,
    onDismiss: () -> Unit,
    onCancelViaWhatsApp: (String) -> Unit,
    onCancelViaEmail: (String) -> Unit,
) {
    val wc = WakeelColors
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Default.Cancel, contentDescription = null, tint = wc.dangerText)
                Text("Cancel or Change Plan", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your current plan is ${activePlan.displayName}. ChamberBook uses direct billing with no auto-charges — your data and backups always remain safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason or requested change (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Send request directly to Admin Support:\nWhatsApp: ${SubscriptionConfig.SUPPORT_WHATSAPP_DISPLAY}\nEmail: ${SubscriptionConfig.SUPPORT_EMAIL}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCancelViaWhatsApp(reason.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = wc.dangerText,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("confirm_cancel_whatsapp"),
            ) { Text("WhatsApp Admin") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onCancelViaEmail(reason.trim()) }) { Text("Email") }
                TextButton(onClick = onDismiss) { Text("Keep Plan") }
            }
        },
    )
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
                    text = "Need payment details or want to send a screenshot? WhatsApp ${SubscriptionConfig.SUPPORT_WHATSAPP_DISPLAY} or email ${SubscriptionConfig.SUPPORT_EMAIL}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                .heightIn(min = 44.dp)
                                .clickable { selectedMethod = method },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) wc.activeChipBg else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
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
