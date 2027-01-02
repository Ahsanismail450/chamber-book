package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.CourtDate
import com.example.core.rememberDebouncedClick
import com.example.data.CaseWithDetails
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.share.LawyerCardRenderer
import com.example.share.MessageLanguage
import com.example.ui.theme.WakeelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Strictly opaque dual-mode Share Sheet:
 * - Mode 0 ("Case Card"): Shows theme swatches + live PNG card preview + single "Share Case Card" CTA.
 * - Mode 1 ("Text Message"): Shows language pills + exact live message preview + single "Send Message" CTA.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLawyerCardSheet(
    item: CaseWithDetails,
    lawyer: SettingsEntity,
    onShareImage: (CardTheme, MessageLanguage) -> Unit,
    onShareText: (MessageLanguage) -> Unit,
    onAddToCalendar: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val wc = WakeelColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var shareMode by remember { mutableIntStateOf(0) } // 0 = Case Card Image, 1 = Text Message
    var selectedTheme by remember { mutableStateOf(CardTheme.MIDNIGHT_GOLD) }
    var selectedLang by remember { mutableStateOf(MessageLanguage.BILINGUAL) }

    val previewBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        item,
        lawyer,
        selectedTheme,
        shareMode,
    ) {
        if (shareMode == 0) {
            value = withContext(Dispatchers.Default) {
                LawyerCardRenderer.renderCardBitmap(context, item, lawyer, selectedTheme)
            }
        }
    }

    val messagePreview = remember(item, lawyer, selectedLang) {
        LawyerCardRenderer.buildPlainTextSummary(
            item = item,
            lawyer = lawyer,
            todayIso = CourtDate.todayIso(),
            mode = selectedLang,
        )
    }

    val safeShareImage = rememberDebouncedClick {
        onShareImage(selectedTheme, selectedLang)
        onDismiss()
    }
    val safeShareText = rememberDebouncedClick {
        onShareText(selectedLang)
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Strictly solid opaque surface so background cards never bleed through
        containerColor = wc.opaqueSheetBg,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wc.opaqueSheetBg)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Share Case Update",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Clear 2-mode toggle: Case Card (Image) vs Text Message (WhatsApp/SMS)
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_mode_toggle"),
            ) {
                SegmentedButton(
                    selected = shareMode == 0,
                    onClick = { shareMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("share_mode_card"),
                ) {
                    Text("Case Card", maxLines = 1)
                }
                SegmentedButton(
                    selected = shareMode == 1,
                    onClick = { shareMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("share_mode_text"),
                ) {
                    Text("Text Message", maxLines = 1)
                }
            }

            if (shareMode == 0) {
                // MODE 0: Visual Case Card Preview
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CardTheme.entries.forEach { theme ->
                        val isSel = theme == selectedTheme
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { selectedTheme = theme }
                                .border(
                                    width = if (isSel) 2.dp else 1.dp,
                                    color = if (isSel) wc.accent else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(theme.bgTop),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = theme.displayName.substringBefore(" "),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = Color(theme.primaryText),
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(wc.opaqueSheetElevated)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Shareable lawyer case card preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = wc.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Button(
                    onClick = safeShareImage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("share_image_card_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share Case Card", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                // MODE 1: Live Text Message Preview (WhatsApp / SMS)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MessageLanguage.entries.forEach { mode ->
                        val active = mode == selectedLang
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { selectedLang = mode }
                                .testTag("share_lang_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) wc.activeChipBg else wc.opaqueSheetElevated,
                            border = BorderStroke(
                                1.dp,
                                if (active) wc.activeChipBorder else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) wc.activeChipText else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Exact live message preview box
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 280.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = wc.opaqueSheetElevated,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    val dir = if (selectedLang == MessageLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Text(
                            text = messagePreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                        )
                    }
                }

                Button(
                    onClick = safeShareText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("share_text_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (selectedLang) {
                            MessageLanguage.BILINGUAL -> "Send Urdu + EN Message"
                            MessageLanguage.URDU -> "Send اردو Message"
                            MessageLanguage.ENGLISH -> "Send English Message"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (onAddToCalendar != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                OutlinedButton(
                    onClick = {
                        onAddToCalendar()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_add_calendar_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Hearing to Phone Calendar")
                }
            }
        }
    }
}
