package com.example.ads

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.WakeelColors
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Non-intrusive, ChamberBook-styled inline adaptive banner strictly for verified Free-tier users.
 *
 * Guarantees:
 * - Zero AndroidView / zero AdRequest created when [showAds] is false.
 * - Immediately tears down and destroys the AdView on upgrade approval or account switch.
 * - Hides cleanly (no blank box or error chrome) when offline or no-fill.
 */
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun AdBannerCard(
    showAds: Boolean,
    adMobManager: AdMobManager,
    placementKey: String,
    ownerUid: String,
    isUrdu: Boolean = false,
    onRemoveAds: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!showAds || ownerUid.isBlank()) return

    val sdkReady by adMobManager.sdkReady.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val wc = WakeelColors

    var adLoaded by remember(placementKey, ownerUid) { mutableStateOf(false) }
    var adFailed by remember(placementKey, ownerUid) { mutableStateOf(false) }

    // Ensure lazy init has started once a Free-tier user actually reaches a banner slot
    DisposableEffect(showAds, ownerUid) {
        adMobManager.ensureInitialized()
        onDispose { }
    }

    if (!sdkReady || adFailed) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Reserve horizontal card padding so the adaptive banner fits crisply with no clipping
        val availableWidthDp = (maxWidth.value - 24f).toInt().coerceAtLeast(280).coerceAtMost(728)

        val adView = remember(placementKey, ownerUid, availableWidthDp) {
            AdView(context).apply {
                adUnitId = AdConfig.bannerUnitId
                setAdSize(AdSize.getInlineAdaptiveBannerAdSize(availableWidthDp, 64))
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        adLoaded = true
                        adFailed = false
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        adLoaded = false
                        adFailed = true
                    }
                }
                loadAd(adMobManager.buildAdRequest())
            }
        }

        DisposableEffect(adView, lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                    Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                runCatching {
                    adView.adListener = object : AdListener() {}
                    adView.destroy()
                }
            }
        }

        AnimatedVisibility(
            visible = adLoaded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ad_banner_$placementKey"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = if (isUrdu) "اشتہار" else "Ad",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                            Text(
                                text = if (isUrdu) {
                                    "مفت پلان سپانسرڈ"
                                } else if (AdConfig.isUsingTestIds) {
                                    "Sponsored · Test mode"
                                } else {
                                    "Sponsored"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onRemoveAds)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("ad_remove_upgrade_$placementKey"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (isUrdu) "اشتہارات ہٹائیں" else "Remove ads",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = wc.accentSoftText,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView(
                            factory = { adView },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
