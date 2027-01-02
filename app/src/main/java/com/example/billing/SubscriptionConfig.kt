package com.example.billing

/**
 * Authoritative subscription tier catalog and entitlement evaluation for ChamberBook.
 * Upgrades are handled via direct communication (Demo / Manual Payment Proof) and
 * approved server-side by an admin into Firestore `subscriptions/{uid}`.
 */
enum class PlanCode(
    val code: String,
    val displayName: String,
    val subtitle: String,
    val monthlyPricePkr: Int,
    val annualPricePkr: Int,
    val priceLabel: String,
    val seatLimit: Int,
    val caseLimit: Int?, // null = unlimited
) {
    FREE(
        code = "FREE",
        displayName = "Free (Diary Starter)",
        subtitle = "Juniors & trial users",
        monthlyPricePkr = 0,
        annualPricePkr = 0,
        priceLabel = "PKR 0",
        seatLimit = 1,
        caseLimit = 25,
    ),
    PRO_MONTHLY(
        code = "PRO_MONTHLY",
        displayName = "Advocate Pro",
        subtitle = "Solo practitioners · Monthly",
        monthlyPricePkr = 1499,
        annualPricePkr = 11999,
        priceLabel = "PKR 1,499/mo",
        seatLimit = 1,
        caseLimit = null,
    ),
    PRO_ANNUAL(
        code = "PRO_ANNUAL",
        displayName = "Advocate Pro (Annual)",
        subtitle = "Solo practitioners · Save 33%",
        monthlyPricePkr = 1499,
        annualPricePkr = 11999,
        priceLabel = "PKR 11,999/yr",
        seatLimit = 1,
        caseLimit = null,
    ),
    CHAMBER_MONTHLY(
        code = "CHAMBER_MONTHLY",
        displayName = "Chamber Pack",
        subtitle = "Small chambers (up to 5 seats) · Monthly",
        monthlyPricePkr = 4999,
        annualPricePkr = 39999,
        priceLabel = "PKR 4,999/mo",
        seatLimit = 5,
        caseLimit = null,
    ),
    CHAMBER_ANNUAL(
        code = "CHAMBER_ANNUAL",
        displayName = "Chamber Pack (Annual)",
        subtitle = "Small chambers (up to 5 seats) · Save 33%",
        monthlyPricePkr = 4999,
        annualPricePkr = 39999,
        priceLabel = "PKR 39,999/yr",
        seatLimit = 5,
        caseLimit = null,
    );

    val isPaid: Boolean get() = this != FREE
    val isChamber: Boolean get() = this == CHAMBER_MONTHLY || this == CHAMBER_ANNUAL
    val amountPkr: Int
        get() = when (this) {
            FREE -> 0
            PRO_MONTHLY -> monthlyPricePkr
            PRO_ANNUAL -> annualPricePkr
            CHAMBER_MONTHLY -> monthlyPricePkr
            CHAMBER_ANNUAL -> annualPricePkr
        }

    companion object {
        fun fromCode(raw: String?): PlanCode =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: FREE
    }
}

object SubscriptionConfig {
    const val ENVIRONMENT_LABEL: String = "DIRECT_MANUAL_BILLING"
    const val FREE_TIER_CASE_LIMIT: Int = 25
    const val OFFLINE_GRACE_DAYS: Int = 7
    const val PRO_MONTHLY_LABEL: String = "PKR 1,499/mo"
    const val PRO_ANNUAL_LABEL: String = "PKR 11,999/yr"
    const val CHAMBER_MONTHLY_LABEL: String = "PKR 4,999/mo"
    const val CHAMBER_ANNUAL_LABEL: String = "PKR 39,999/yr"
    const val ADMIN_EMAIL: String = "ahsanismail675@gmail.com"
    const val SUPPORT_EMAIL: String = "ahsanismail675@gmail.com"
    const val SUPPORT_WHATSAPP_DISPLAY: String = "0308-5142102"
    const val SUPPORT_WHATSAPP_INTL: String = "923085142102"
}

enum class SubscriptionStatus {
    FREE_TIER,
    PRO_ACTIVE,
    CHAMBER_ACTIVE,
    GRACE_PERIOD,
    EXPIRED_READ_ONLY,
}

data class EntitlementState(
    val status: SubscriptionStatus = SubscriptionStatus.FREE_TIER,
    val planCode: PlanCode = PlanCode.FREE,
    val seatLimit: Int = 1,
    val expiresAtMillis: Long = 0L,
    val maxCases: Int? = SubscriptionConfig.FREE_TIER_CASE_LIMIT,
    val canAddUnlimitedCases: Boolean = false,
    val canUseAllReminders: Boolean = true,
    val canUseClashWarnings: Boolean = false,
    val canUseBilingualTemplates: Boolean = false,
    val canUseSharedChamber: Boolean = false,
    val canExportBackup: Boolean = true, // Basic backup always accessible
    val statusBanner: String = "Free (Diary Starter) · Up to 25 active cases",
) {
    val isPaidActive: Boolean
        get() = status == SubscriptionStatus.PRO_ACTIVE ||
            status == SubscriptionStatus.CHAMBER_ACTIVE ||
            status == SubscriptionStatus.GRACE_PERIOD

    val showAds: Boolean
        get() = !isPaidActive
}

class SubscriptionManager {
    fun evaluate(
        planCodeRaw: String?,
        serverStatus: String?,
        expiresAtMillis: Long,
        seatLimit: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): EntitlementState {
        val plan = PlanCode.fromCode(planCodeRaw)
        val graceMs = SubscriptionConfig.OFFLINE_GRACE_DAYS * 24L * 60L * 60L * 1000L

        if (!plan.isPaid || serverStatus.equals("CANCELLED", ignoreCase = true)) {
            return EntitlementState(
                status = SubscriptionStatus.FREE_TIER,
                planCode = PlanCode.FREE,
                seatLimit = 1,
                expiresAtMillis = 0L,
                maxCases = SubscriptionConfig.FREE_TIER_CASE_LIMIT,
                canAddUnlimitedCases = false,
                canUseAllReminders = true,
                canUseClashWarnings = false,
                canUseBilingualTemplates = false,
                canUseSharedChamber = false,
                canExportBackup = true,
                statusBanner = "Free (Diary Starter) · Up to ${SubscriptionConfig.FREE_TIER_CASE_LIMIT} active cases",
            )
        }

        val isExpired = expiresAtMillis > 0L && nowMillis > expiresAtMillis
        val inGrace = isExpired && nowMillis <= (expiresAtMillis + graceMs)

        return when {
            isExpired && !inGrace -> EntitlementState(
                status = SubscriptionStatus.EXPIRED_READ_ONLY,
                planCode = plan,
                seatLimit = 1,
                expiresAtMillis = expiresAtMillis,
                maxCases = SubscriptionConfig.FREE_TIER_CASE_LIMIT,
                canAddUnlimitedCases = false,
                canUseAllReminders = true,
                canUseClashWarnings = false,
                canUseBilingualTemplates = false,
                canUseSharedChamber = false,
                canExportBackup = true,
                statusBanner = "${plan.displayName} expired — existing cases & backup stay safe. Contact support to renew.",
            )
            inGrace -> EntitlementState(
                status = SubscriptionStatus.GRACE_PERIOD,
                planCode = plan,
                seatLimit = seatLimit.coerceAtLeast(plan.seatLimit),
                expiresAtMillis = expiresAtMillis,
                maxCases = null,
                canAddUnlimitedCases = true,
                canUseAllReminders = true,
                canUseClashWarnings = true,
                canUseBilingualTemplates = true,
                canUseSharedChamber = plan.isChamber,
                canExportBackup = true,
                statusBanner = "${plan.displayName} · Offline grace period active (${SubscriptionConfig.OFFLINE_GRACE_DAYS}d). Contact support to renew.",
            )
            plan.isChamber -> EntitlementState(
                status = SubscriptionStatus.CHAMBER_ACTIVE,
                planCode = plan,
                seatLimit = seatLimit.coerceAtLeast(5),
                expiresAtMillis = expiresAtMillis,
                maxCases = null,
                canAddUnlimitedCases = true,
                canUseAllReminders = true,
                canUseClashWarnings = true,
                canUseBilingualTemplates = true,
                canUseSharedChamber = true,
                canExportBackup = true,
                statusBanner = "Chamber Pack active · Up to ${seatLimit.coerceAtLeast(5)} seats unlocked",
            )
            else -> EntitlementState(
                status = SubscriptionStatus.PRO_ACTIVE,
                planCode = plan,
                seatLimit = seatLimit.coerceAtLeast(1),
                expiresAtMillis = expiresAtMillis,
                maxCases = null,
                canAddUnlimitedCases = true,
                canUseAllReminders = true,
                canUseClashWarnings = true,
                canUseBilingualTemplates = true,
                canUseSharedChamber = false,
                canExportBackup = true,
                statusBanner = "Advocate Pro active · Unlimited cases & clash alerts",
            )
        }
    }

    fun currentEntitlement(): EntitlementState = evaluate(
        planCodeRaw = PlanCode.FREE.code,
        serverStatus = "ACTIVE",
        expiresAtMillis = 0L,
        seatLimit = 1,
    )
}
