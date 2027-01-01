package com.example.billing

/**
 * Subscription environment configuration.
 * Currently set to Coming Soon mode so lawyers can test all features without payment.
 * Toggle PAYMENTS_ENABLED = true once Google Play Billing merchant SKU is configured.
 */
object SubscriptionConfig {
    const val PAYMENTS_ENABLED: Boolean = false
    const val ENVIRONMENT_LABEL: String = "COMING_SOON"
    const val FREE_TIER_CASE_LIMIT: Int = 3
    const val OFFLINE_GRACE_DAYS: Int = 7
    const val PLANNED_MONTHLY_PRICE_PKR: String = "Rs. 500 / month"
    const val PLANNED_YEARLY_PRICE_PKR: String = "Rs. 4,500 / year"
}

enum class SubscriptionStatus {
    COMING_SOON_UNLOCKED,
    FREE_TIER,
    PRO_ACTIVE,
    GRACE_PERIOD,
    EXPIRED_READ_ONLY,
}

data class EntitlementState(
    val status: SubscriptionStatus = SubscriptionStatus.COMING_SOON_UNLOCKED,
    val paymentsEnabled: Boolean = SubscriptionConfig.PAYMENTS_ENABLED,
    val canAddUnlimitedCases: Boolean = true,
    val canUseAllReminders: Boolean = true,
    val canUseClashWarnings: Boolean = true,
    val canExportBackup: Boolean = true,
    val statusBanner: String = "Coming Soon — Full access unlocked for testing",
)

class SubscriptionManager {
    fun currentEntitlement(): EntitlementState {
        return if (!SubscriptionConfig.PAYMENTS_ENABLED) {
            EntitlementState(
                status = SubscriptionStatus.COMING_SOON_UNLOCKED,
                paymentsEnabled = false,
                canAddUnlimitedCases = true,
                canUseAllReminders = true,
                canUseClashWarnings = true,
                canExportBackup = true,
                statusBanner = "Coming Soon — All ChamberBook Pro features are unlocked for testing.",
            )
        } else {
            EntitlementState(
                status = SubscriptionStatus.FREE_TIER,
                paymentsEnabled = true,
                canAddUnlimitedCases = false,
                canUseAllReminders = false,
                canUseClashWarnings = false,
                canExportBackup = false,
                statusBanner = "Free plan (up to ${SubscriptionConfig.FREE_TIER_CASE_LIMIT} cases).",
            )
        }
    }
}
