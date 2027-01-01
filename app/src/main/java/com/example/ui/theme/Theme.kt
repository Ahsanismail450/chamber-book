package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val key: String, val labelEn: String, val labelUr: String) {
    SYSTEM("system", "System", "سسٹم"),
    LIGHT("light", "Light", "روشن"),
    DARK("dark", "Dark", "تاریک");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}

@Immutable
data class WakeelSemanticColors(
    val isDark: Boolean,
    val headerTop: Color,
    val headerBottom: Color,
    val headerGlow: Color,
    val accent: Color,
    val accentInk: Color,
    val accentSoft: Color,
    val accentSoftText: Color,
    val accentBorder: Color,
    val primaryAction: Color,
    val primaryActionContent: Color,
    val activeChipBg: Color,
    val activeChipText: Color,
    val activeChipBorder: Color,
    val heroCardBg: Color,
    val heroCardInk: Color,
    val searchFieldBg: Color,
    val searchFieldText: Color,
    val searchFieldPlaceholder: Color,
    val successBg: Color,
    val successText: Color,
    val warningBg: Color,
    val warningText: Color,
    val dangerBg: Color,
    val dangerText: Color,
    val infoBg: Color,
    val infoText: Color,
    val navBarContainer: Color,
    val navIndicator: Color,
    val navSelectedIcon: Color,
    val navSelectedText: Color,
    val navUnselected: Color,
    val todayBadgeBg: Color,
    val todayBadgeFg: Color,
    val inputInnerBg: Color,
    val planHighlightBg: Color,
    val planHighlightText: Color,
)

private val LightSemanticColors = WakeelSemanticColors(
    isDark = false,
    headerTop = JudicialNavy,
    headerBottom = JudicialNavyMid,
    headerGlow = ChamberGold.copy(alpha = 0.14f),
    accent = ChamberGold,
    accentInk = ChamberGoldInk,
    accentSoft = ChamberGoldSoft,
    accentSoftText = ChamberGoldInk,
    accentBorder = ChamberGold.copy(alpha = 0.7f),
    primaryAction = JudicialNavy,
    primaryActionContent = Color.White,
    activeChipBg = JudicialNavy,
    activeChipText = Color.White,
    activeChipBorder = JudicialNavy,
    heroCardBg = ChamberGold,
    heroCardInk = ChamberGoldInk,
    searchFieldBg = Color.White,
    searchFieldText = JudicialNavy,
    searchFieldPlaceholder = InkTertiary,
    successBg = EmeraldDisposedSoft,
    successText = EmeraldDisposed,
    warningBg = ChamberGoldSoft,
    warningText = ChamberGoldInk,
    dangerBg = CrimsonAlertSoft,
    dangerText = CrimsonAlert,
    infoBg = TealInfoSoft,
    infoText = TealInfo,
    navBarContainer = PaperSurface,
    navIndicator = JudicialNavy,
    navSelectedIcon = Color.White,
    navSelectedText = JudicialNavy,
    navUnselected = InkSecondary,
    todayBadgeBg = JudicialNavy,
    todayBadgeFg = ChamberGold,
    inputInnerBg = Color.White,
    planHighlightBg = JudicialNavy,
    planHighlightText = Color.White,
)

private val DarkSemanticColors = WakeelSemanticColors(
    isDark = true,
    headerTop = DarkHeaderTop,
    headerBottom = DarkHeaderBottom,
    headerGlow = ChamberGoldDarkMode.copy(alpha = 0.16f),
    accent = ChamberGoldDarkMode,
    accentInk = Color(0xFF281A00),
    accentSoft = GoldDarkBg,
    accentSoftText = GoldDarkText,
    accentBorder = ChamberGoldDarkMode.copy(alpha = 0.5f),
    primaryAction = ChamberGoldDarkMode,
    primaryActionContent = Color(0xFF241600),
    activeChipBg = ChamberGoldDarkMode,
    activeChipText = Color(0xFF241600),
    activeChipBorder = ChamberGoldDarkMode,
    heroCardBg = ChamberGoldDarkMode,
    heroCardInk = Color(0xFF241600),
    searchFieldBg = DarkSurfaceHigh,
    searchFieldText = DarkInkPrimary,
    searchFieldPlaceholder = DarkInkSecondary,
    successBg = EmeraldDarkBg,
    successText = EmeraldDarkText,
    warningBg = GoldDarkBg,
    warningText = GoldDarkText,
    dangerBg = CrimsonDarkBg,
    dangerText = CrimsonDarkText,
    infoBg = TealDarkBg,
    infoText = TealDarkText,
    navBarContainer = DarkSurface,
    navIndicator = ChamberGoldDarkMode,
    navSelectedIcon = Color(0xFF241600),
    navSelectedText = ChamberGoldDarkMode,
    navUnselected = DarkInkSecondary,
    todayBadgeBg = ChamberGoldDarkMode,
    todayBadgeFg = Color(0xFF241600),
    inputInnerBg = DarkBackground,
    planHighlightBg = DarkSurfaceHigh,
    planHighlightText = DarkInkPrimary,
)

val LocalWakeelColors = staticCompositionLocalOf { LightSemanticColors }

val WakeelColors: WakeelSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalWakeelColors.current

private val LightColorScheme = lightColorScheme(
    primary = JudicialNavy,
    onPrimary = Color.White,
    primaryContainer = JudicialNavyContainer,
    onPrimaryContainer = JudicialNavy,
    secondary = ChamberGold,
    onSecondary = ChamberGoldInk,
    secondaryContainer = ChamberGoldSoft,
    onSecondaryContainer = ChamberGoldInk,
    tertiary = EmeraldDisposed,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldDisposedSoft,
    onTertiaryContainer = EmeraldDisposed,
    background = PaperBackground,
    onBackground = InkPrimary,
    surface = PaperSurface,
    onSurface = InkPrimary,
    surfaceVariant = PaperSurfaceMuted,
    onSurfaceVariant = InkSecondary,
    outline = PaperOutline,
    outlineVariant = PaperOutlineSubtle,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonAlertSoft,
    onErrorContainer = CrimsonAlert,
)

private val DarkColorScheme = darkColorScheme(
    primary = ChamberGoldDarkMode,
    onPrimary = Color(0xFF241600),
    primaryContainer = DarkSurfaceHigh,
    onPrimaryContainer = DarkInkPrimary,
    secondary = ChamberGoldDarkMode,
    onSecondary = Color(0xFF241600),
    secondaryContainer = GoldDarkBg,
    onSecondaryContainer = GoldDarkText,
    tertiary = EmeraldDarkText,
    onTertiary = EmeraldDarkBg,
    tertiaryContainer = EmeraldDarkBg,
    onTertiaryContainer = EmeraldDarkText,
    background = DarkBackground,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle,
    error = CrimsonDarkText,
    onError = CrimsonDarkBg,
    errorContainer = CrimsonDarkBg,
    onErrorContainer = CrimsonDarkText,
)

val WakeelShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun WakeelDiaryTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    darkTheme: Boolean = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    },
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalWakeelColors provides semantic) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WakeelTypography,
            shapes = WakeelShapes,
            content = content,
        )
    }
}
