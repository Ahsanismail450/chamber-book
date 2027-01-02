package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages lazy, plan-gated Google AdMob initialization and optional Rewarded Ad perks.
 *
 * Key guarantees:
 * - MobileAds.initialize() is NEVER invoked on app launch for paid users; it runs lazily only
 *   after a verified Free-tier entitlement is confirmed.
 * - Immediately wipes cached ads and ignores stale callbacks on upgrade approval, sign-out,
 *   or account switch.
 */
class AdMobManager(context: Context) {
    private val appContext = context.applicationContext
    private val initialized = AtomicBoolean(false)
    private val initializing = AtomicBoolean(false)
    private val pendingReadyCallbacks = mutableListOf<() -> Unit>()

    private val _adsAllowed = MutableStateFlow(false)
    val adsAllowed: StateFlow<Boolean> = _adsAllowed.asStateFlow()

    private val _sdkReady = MutableStateFlow(false)
    val sdkReady: StateFlow<Boolean> = _sdkReady.asStateFlow()

    private val _rewardedReady = MutableStateFlow(false)
    val rewardedReady: StateFlow<Boolean> = _rewardedReady.asStateFlow()

    private val _rewardedLoading = MutableStateFlow(false)
    val rewardedLoading: StateFlow<Boolean> = _rewardedLoading.asStateFlow()

    @Volatile
    private var activeOwnerUid: String? = null

    @Volatile
    private var cachedRewardedAd: RewardedAd? = null

    @Volatile
    private var cachedRewardedOwnerUid: String? = null

    fun buildAdRequest(): AdRequest = AdRequest.Builder().build()

    /**
     * Reconciles ad eligibility with the current authenticated user and verified Firestore plan.
     * Clears any cached ad state immediately on account change, sign-out, or upgrade to paid.
     */
    fun updateEligibility(allowed: Boolean, ownerUid: String?) {
        val ownerChanged = ownerUid != activeOwnerUid
        activeOwnerUid = ownerUid
        _adsAllowed.value = allowed

        if (ownerChanged || !allowed || ownerUid == null) {
            clearAdState()
        }
        if (allowed && ownerUid != null) {
            ensureInitialized()
        }
    }

    /**
     * Lazily initializes the Google Mobile Ads SDK once, and ONLY when ads are allowed.
     */
    fun ensureInitialized(onReady: (() -> Unit)? = null) {
        if (!_adsAllowed.value) return
        if (initialized.get()) {
            onReady?.invoke()
            return
        }
        if (onReady != null) {
            synchronized(pendingReadyCallbacks) {
                pendingReadyCallbacks.add(onReady)
            }
        }
        if (!initializing.compareAndSet(false, true)) return

        runCatching {
            MobileAds.initialize(appContext) {
                initialized.set(true)
                initializing.set(false)
                _sdkReady.value = true
                val callbacks = synchronized(pendingReadyCallbacks) {
                    val copy = pendingReadyCallbacks.toList()
                    pendingReadyCallbacks.clear()
                    copy
                }
                if (_adsAllowed.value) {
                    callbacks.forEach { it() }
                }
            }
        }.onFailure { err ->
            initializing.set(false)
            synchronized(pendingReadyCallbacks) { pendingReadyCallbacks.clear() }
            Log.w(TAG, "AdMob initialization skipped: ${err.message}")
        }
    }

    /**
     * Clears all cached ad objects and resets state on upgrade, sign-out, or account switch.
     */
    fun clearAdState() {
        synchronized(pendingReadyCallbacks) { pendingReadyCallbacks.clear() }
        cachedRewardedAd = null
        cachedRewardedOwnerUid = null
        _rewardedReady.value = false
        _rewardedLoading.value = false
    }

    /**
     * Preloads a single optional Rewarded Ad for Free-tier users. No-op for Pro/Chamber users.
     */
    fun preloadRewardedAd() {
        val owner = activeOwnerUid ?: return
        if (!_adsAllowed.value) {
            clearAdState()
            return
        }
        if (cachedRewardedAd != null && cachedRewardedOwnerUid == owner) return
        if (_rewardedLoading.value) return

        ensureInitialized {
            val currentOwner = activeOwnerUid
            if (!_adsAllowed.value || currentOwner == null || currentOwner != owner) return@ensureInitialized
            if (cachedRewardedAd != null && cachedRewardedOwnerUid == owner) return@ensureInitialized

            _rewardedLoading.value = true
            runCatching {
                RewardedAd.load(
                    appContext,
                    AdConfig.rewardedUnitId,
                    buildAdRequest(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            _rewardedLoading.value = false
                            // Discard immediately if user upgraded or switched accounts during load
                            if (!_adsAllowed.value || activeOwnerUid != owner) {
                                return
                            }
                            cachedRewardedAd = ad
                            cachedRewardedOwnerUid = owner
                            _rewardedReady.value = true
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            _rewardedLoading.value = false
                            if (activeOwnerUid == owner) {
                                cachedRewardedAd = null
                                cachedRewardedOwnerUid = null
                                _rewardedReady.value = false
                            }
                            Log.d(TAG, "Rewarded ad unavailable: ${error.message}")
                        }
                    },
                )
            }.onFailure {
                _rewardedLoading.value = false
            }
        }
    }

    /**
     * Displays the optional Rewarded Ad perk (never blocking core diary reads or exports).
     */
    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit,
    ) {
        val owner = activeOwnerUid
        val ad = cachedRewardedAd
        if (!_adsAllowed.value || owner == null) {
            clearAdState()
            onUnavailable("No ad needed on your current plan.")
            return
        }
        if (ad == null || cachedRewardedOwnerUid != owner) {
            preloadRewardedAd()
            onUnavailable("Short ad is still loading — please try again in a moment.")
            return
        }

        // Consume reference immediately so double-taps cannot show twice
        cachedRewardedAd = null
        cachedRewardedOwnerUid = null
        _rewardedReady.value = false

        var rewardGranted = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (_adsAllowed.value && activeOwnerUid == owner) {
                    preloadRewardedAd()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                if (!rewardGranted) {
                    onUnavailable("Could not display ad right now.")
                }
                if (_adsAllowed.value && activeOwnerUid == owner) {
                    preloadRewardedAd()
                }
            }
        }

        runCatching {
            ad.show(activity) {
                rewardGranted = true
                if (_adsAllowed.value && activeOwnerUid == owner) {
                    onRewardEarned()
                }
            }
        }.onFailure {
            onUnavailable("Could not display ad right now.")
        }
    }

    companion object {
        private const val TAG = "ChamberBookAds"
    }
}
