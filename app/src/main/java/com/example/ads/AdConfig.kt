package com.example.ads

import com.example.BuildConfig
import com.example.billing.EntitlementState
import com.example.billing.SubscriptionStatus

/**
 * Central configuration and strict server-entitlement gate for Google AdMob in ChamberBook.
 * Defaults safely to Google's official test IDs unless real IDs are injected via build env/secrets.
 */
object AdConfig {
    const val TEST_APP_ID: String = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_BANNER_UNIT_ID: String = "ca-app-pub-3940256099942544/9214589741"
    const val TEST_REWARDED_UNIT_ID: String = "ca-app-pub-3940256099942544/5224354917"

    val appId: String
        get() = BuildConfig.ADMOB_APP_ID.trim().ifBlank { TEST_APP_ID }

    val bannerUnitId: String
        get() = BuildConfig.ADMOB_BANNER_UNIT_ID.trim().ifBlank { TEST_BANNER_UNIT_ID }

    val rewardedUnitId: String
        get() = BuildConfig.ADMOB_REWARDED_UNIT_ID.trim().ifBlank { TEST_REWARDED_UNIT_ID }

    val isUsingTestIds: Boolean
        get() = appId == TEST_APP_ID ||
            bannerUnitId == TEST_BANNER_UNIT_ID ||
            rewardedUnitId == TEST_REWARDED_UNIT_ID

    /**
     * Strict plan gate: ads are permitted ONLY when:
     * 1) User is authenticated,
     * 2) Their entitlement has been reconciled from Firestore (prevents flashing ads to paid users),
     * 3) Their verified plan is NOT active Pro, Chamber Pack, or Grace Period.
     */
    fun shouldShowAds(
        isAuthenticated: Boolean,
        entitlementSynced: Boolean,
        entitlement: EntitlementState,
    ): Boolean {
        if (!isAuthenticated || !entitlementSynced) return false
        if (entitlement.isPaidActive) return false
        return entitlement.status == SubscriptionStatus.FREE_TIER ||
            entitlement.status == SubscriptionStatus.EXPIRED_READ_ONLY
    }
}
