package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.billing.EntitlementState
import com.example.core.rememberDebouncedClick
import com.example.data.SettingsEntity
import com.example.share.CardTheme
import com.example.share.LawyerCardRenderer
import com.example.ui.components.DiaryCard
import com.example.ui.components.DiaryNoticeBanner
import com.example.ui.components.DiaryNoticeTone
import com.example.ui.components.DiaryPrimaryButton
import com.example.ui.components.JudicialCurvedHeader
import com.example.ui.components.StatusTagBadge
import com.example.ui.components.UnofficialDisclaimerFooter
import com.example.ui.theme.ChamberGold
import com.example.ui.theme.ChamberGoldInk
import com.example.ui.theme.WakeelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun VisitingCardScreen(
    settings: SettingsEntity,
    entitlement: EntitlementState = EntitlementState(),
    trackedCaseCount: Int,
    onBack: () -> Unit,
    onSaveProfile: (
        name: String,
        barLicense: String,
        chamber: String,
        phone: String,
        city: String,
        email: String,
        website: String,
        bio: String,
    ) -> Unit,
    onPickProfilePhoto: (Uri) -> Unit,
    onRemoveProfilePhoto: () -> Unit,
    onShareVisitingCard: (CardTheme) -> Unit,
    onOpenPlans: () -> Unit = {},
    showBackButton: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val wc = WakeelColors
    val context = LocalContext.current
    val isUrdu = settings.language == "ur"

    var selectedTheme by remember { mutableStateOf(CardTheme.MIDNIGHT_GOLD) }
    var lawyerName by remember(settings.lawyerName) { mutableStateOf(settings.lawyerName) }
    var barLicense by remember(settings.barLicenseNo) { mutableStateOf(settings.barLicenseNo) }
    var chamber by remember(settings.chamberName) { mutableStateOf(settings.chamberName) }
    var phone by remember(settings.lawyerPhone) { mutableStateOf(settings.lawyerPhone) }
    var city by remember(settings.lawyerCity) { mutableStateOf(settings.lawyerCity) }
    var email by remember(settings.lawyerEmail) { mutableStateOf(settings.lawyerEmail) }
    var website by remember(settings.lawyerWebsite) { mutableStateOf(settings.lawyerWebsite) }
    var bio by remember(settings.lawyerBio) { mutableStateOf(settings.lawyerBio) }

    val draftSettings = remember(
        lawyerName, barLicense, chamber, phone, city, email, website, bio, settings.lawyerPhotoPath,
    ) {
        settings.copy(
            lawyerName = lawyerName,
            barLicenseNo = barLicense,
            chamberName = chamber,
            lawyerPhone = phone,
            lawyerCity = city,
            lawyerEmail = email,
            lawyerWebsite = website,
            lawyerBio = bio,
        )
    }

    val previewBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        draftSettings,
        selectedTheme,
        trackedCaseCount,
    ) {
        value = withContext(Dispatchers.Default) {
            LawyerCardRenderer.renderVisitingCardBitmap(context, draftSettings, selectedTheme, trackedCaseCount)
        }
    }

    val avatarBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        settings.lawyerPhotoPath,
    ) {
        value = withContext(Dispatchers.IO) {
            LawyerCardRenderer.loadProfileBitmap(settings.lawyerPhotoPath)
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoHintMessage by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Play-policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        photoHintMessage = null
        if (uri != null) onPickProfilePhoto(uri)
    }

    // Direct Camera capture via FileProvider URI
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { saved ->
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (saved && capturedUri != null) {
            photoHintMessage = null
            onPickProfilePhoto(capturedUri)
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val photoFile = File(dir, "profile_capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            photoHintMessage = "Could not open camera on this device. Please choose a photo from Gallery."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            photoHintMessage = null
            launchCameraCapture()
        } else {
            photoHintMessage = "Camera permission denied. Allow camera in settings or pick a photo from Gallery."
        }
    }

    val safeShare = rememberDebouncedClick(windowMs = 600L) {
        onSaveProfile(lawyerName, barLicense, chamber, phone, city, email, website, bio)
        onShareVisitingCard(selectedTheme)
    }

    Column(modifier = modifier.fillMaxSize()) {
        JudicialCurvedHeader(showBackButton = showBackButton, onBackClick = onBack) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (isUrdu) "پروفائل اور وزٹنگ کارڈ" else "Advocate Profile",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        val badgeText = when {
                            entitlement.planCode.isChamber -> "CHAMBER"
                            entitlement.isPaidActive -> "PRO"
                            else -> "FREE"
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = when {
                                entitlement.planCode.isChamber -> ChamberGold.copy(alpha = 0.28f)
                                entitlement.isPaidActive -> wc.accent.copy(alpha = 0.26f)
                                else -> Color.White.copy(alpha = 0.16f)
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    entitlement.planCode.isChamber -> ChamberGold
                                    entitlement.isPaidActive -> wc.accent
                                    else -> Color.White.copy(alpha = 0.5f)
                                },
                            ),
                            modifier = Modifier.clickable(onClick = onOpenPlans),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
                            ) {
                                if (entitlement.isPaidActive) {
                                    Text(
                                        text = "★",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (entitlement.planCode.isChamber) ChamberGold else wc.accent,
                                    )
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                    ),
                                    color = when {
                                        entitlement.planCode.isChamber -> ChamberGold
                                        entitlement.isPaidActive -> wc.accent
                                        else -> Color.White
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Text(
                        text = if (isUrdu) "تصویر، بار لائسنس اور ڈیجیٹل کارڈ شیئر کریں" else "Chamber identity, Bar license & shareable visiting card",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
                IconButton(
                    onClick = safeShare,
                    modifier = Modifier.testTag("visiting_card_share_top"),
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share visiting card", tint = wc.accent)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live Rendered Card Preview
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1080f / 680f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "ChamberBook Advocate Visiting Card preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = wc.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            // 3 Luxury Themes
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CardTheme.entries.forEach { theme ->
                        val isSel = theme == selectedTheme
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clickable { selectedTheme = theme }
                                .testTag("vcard_theme_${theme.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(theme.bgTop),
                            border = BorderStroke(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) wc.accent else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color(theme.primaryText),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Share Card + Link Primary CTA
            item {
                Button(
                    onClick = safeShare,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("visiting_card_share_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = wc.primaryAction,
                        contentColor = wc.primaryActionContent,
                    ),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isUrdu) "وزٹنگ کارڈ + لنک شیئر کریں" else "Share Visiting Card & Link",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Portrait Photo Picker
            item {
                DiaryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(wc.accentSoft)
                                .border(2.dp, wc.accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            val av = avatarBitmap
                            if (av != null) {
                                Image(
                                    bitmap = av.asImageBitmap(),
                                    contentDescription = "Advocate profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.chamberbook_logo_watermark),
                                    contentDescription = "ChamberBook logo",
                                    colorFilter = ColorFilter.tint(wc.accentSoftText),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isUrdu) "پروفائل تصویر" else "Profile Portrait",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = if (isUrdu) "کیمرہ یا گیلری سے منتخب کریں — آف لائن محفوظ رہتی ہے" else "Take a photo or choose from Gallery. Stored offline on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    photoHintMessage?.let { hint ->
                        DiaryNoticeBanner(text = hint, tone = DiaryNoticeTone.WARNING)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    launchCameraCapture()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("capture_profile_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isUrdu) "کیمرہ" else "Camera", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_profile_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isUrdu) "گیلری" else "Gallery", maxLines = 1)
                        }
                        if (avatarBitmap != null) {
                            IconButton(
                                onClick = onRemoveProfilePhoto,
                                modifier = Modifier.size(48.dp).testTag("remove_profile_photo_button"),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove profile photo", tint = wc.dangerText)
                            }
                        }
                    }
                }
            }

            // Editable Details Form
            item {
                DiaryCard {
                    Text(
                        text = if (isUrdu) "وکیل کی تفصیلات" else "Advocate Details",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    OutlinedTextField(
                        value = lawyerName,
                        onValueChange = { lawyerName = it },
                        label = { Text("Advocate name") },
                        placeholder = { Text("Adv. Tariq Mahmood") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vcard_name_input"),
                    )
                    OutlinedTextField(
                        value = chamber,
                        onValueChange = { chamber = it },
                        label = { Text("Chamber / Law firm") },
                        placeholder = { Text("Mahmood Law Associates") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = barLicense,
                            onValueChange = { barLicense = it },
                            label = { Text("Bar License #") },
                            placeholder = { Text("LHC-12345") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text("City / Bar") },
                            placeholder = { Text("Rawalpindi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Practice areas / Bio") },
                        placeholder = { Text("Criminal, Civil, Family & Narcotics Appeals") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone / WhatsApp") },
                        placeholder = { Text("0300-1234567") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        placeholder = { Text("advocate@example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = website,
                        onValueChange = { website = it },
                        label = { Text("Website / Profile link (optional)") },
                        placeholder = { Text("https://mychamber.pk") },
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DiaryPrimaryButton(
                        text = if (isUrdu) "کارڈ محفوظ کریں" else "Save Visiting Card",
                        onClick = {
                            onSaveProfile(lawyerName, barLicense, chamber, phone, city, email, website, bio)
                        },
                        modifier = Modifier.testTag("vcard_save_button"),
                    )
                }
            }

            item { UnofficialDisclaimerFooter(isUrdu = isUrdu) }
        }
    }
}
