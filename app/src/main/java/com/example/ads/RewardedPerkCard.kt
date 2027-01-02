package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.WakeelColors

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Optional convenience-perk Rewarded Ad card for verified Free-tier users.
 * Never blocks core diary reads, edits, or encrypted backups.
 */
@Composable
fun RewardedPerkCard(
    showAds: Boolean,
    adMobManager: AdMobManager,
    isUrdu: Boolean = false,
    onRewardEarned: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!showAds) return

    val context = LocalContext.current
    val wc = WakeelColors
    val rewardedReady by adMobManager.rewardedReady.collectAsStateWithLifecycle()
    val rewardedLoading by adMobManager.rewardedLoading.collectAsStateWithLifecycle()

    LaunchedEffect(showAds) {
        if (showAds) {
            adMobManager.preloadRewardedAd()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("rewarded_perk_card"),
        shape = RoundedCornerShape(14.dp),
        color = wc.accentSoft.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, wc.accentBorder.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isUrdu) {
                    "اختیاری: مختصر اشتہار دیکھ کر فوری ریفریش حاصل کریں"
                } else {
                    "Optional perk: Watch a short ad for a bonus court refresh"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = wc.accentSoftText,
            )
            OutlinedButton(
                onClick = {
                    val activity = context.findActivity()
                    if (activity == null) {
                        onMessage("Unable to open ad right now.")
                        return@OutlinedButton
                    }
                    adMobManager.showRewardedAd(
                        activity = activity,
                        onRewardEarned = onRewardEarned,
                        onUnavailable = onMessage,
                    )
                },
                enabled = !rewardedLoading,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("watch_rewarded_ad_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (rewardedLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            rewardedLoading -> if (isUrdu) "اشتہار لوڈ ہو رہا ہے…" else "Loading short ad…"
                            rewardedReady -> if (isUrdu) "اشتہار دیکھیں اور ریفریش کریں" else "Watch short ad & refresh"
                            else -> if (isUrdu) "اختیاری اشتہار لوڈ کریں" else "Load optional perk ad"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
