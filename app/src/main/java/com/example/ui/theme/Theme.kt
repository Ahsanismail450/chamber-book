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
    val canvasTop: Color,
    val canvasBottom: Color,
    val canvasGlow: Color,
    val headerTop: Color,
    val headerBottom: Color,
    val headerGlow: Color,
    val headerEdge: Color,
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
    val navBarBorder: Color,
    val navBarHighlight: Color,
    val navIndicator: Color,
    val navSelectedIcon: Color,
    val navSelectedText: Color,
    val navUnselected: Color,
    val opaqueSheetBg: Color,
    val opaqueSheetElevated: Color,
    val todayBadgeBg: Color,
    val todayBadgeFg: Color,
    val inputInnerBg: Color,
    val planHighlightBg: Color,
    val planHighlightText: Color,
)

private val LightSemanticColors = WakeelSemanticColors(
    isDark = false,
    canvasTop = PaperCanvasTop,
    canvasBottom = PaperCanvasBottom,
    canvasGlow = PaperAmbientGlow,
    headerTop = JudicialNavy.copy(alpha = 0.96f),
    headerBottom = JudicialNavyMid.copy(alpha = 0.93f),
    headerGlow = ChamberGold.copy(alpha = 0.20f),
    headerEdge = ChamberGold.copy(alpha = 0.35f),
    accent = ChamberGold,
    accentInk = ChamberGoldInk,
    accentSoft = ChamberGoldSoft,
    accentSoftText = ChamberGoldInk,
    accentBorder = ChamberGoldBorder,
    primaryAction = JudicialNavy,
    primaryActionContent = Color.White,
    activeChipBg = JudicialNavy.copy(alpha = 0.92f),
    activeChipText = Color.White,
    activeChipBorder = JudicialNavy,
    heroCardBg = Color(0xF0F4E8CD),
    heroCardInk = ChamberGoldInk,
    searchFieldBg = Color(0xE8FFFFFF),
    searchFieldText = InkPrimary,
    searchFieldPlaceholder = InkTertiary,
    successBg = EmeraldDisposedSoft,
    successText = EmeraldDisposed,
    warningBg = SlateAwaitedSoft,
    warningText = SlateAwaited,
    dangerBg = CrimsonAlertSoft,
    dangerText = CrimsonAlert,
    infoBg = TealInfoSoft,
    infoText = TealInfo,
    navBarContainer = LightNavGlass,
    navBarBorder = LightNavGlassBorder,
    navBarHighlight = Color(0x66FFFFFF),
    navIndicator = JudicialNavy.copy(alpha = 0.92f),
    navSelectedIcon = Color(0xFFF6E7C8),
    navSelectedText = JudicialNavy,
    navUnselected = InkSecondary,
    opaqueSheetBg = LightOpaqueSheet,
    opaqueSheetElevated = Color(0xFFF2F5F9),
    todayBadgeBg = JudicialNavy,
    todayBadgeFg = Color(0xFFF5E2BA),
    inputInnerBg = Color(0xE6FFFFFF),
    planHighlightBg = JudicialNavy.copy(alpha = 0.94f),
    planHighlightText = Color(0xFFF4F6FA),
)

private val DarkSemanticColors = WakeelSemanticColors(
    isDark = true,
    canvasTop = DarkCanvasTop,
    canvasBottom = DarkCanvasBottom,
    canvasGlow = DarkAmbientGlow,
    headerTop = DarkHeaderTop,
    headerBottom = DarkHeaderBottom,
    headerGlow = ChamberGoldDarkMode.copy(alpha = 0.16f),
    headerEdge = ChamberGoldDarkMode.copy(alpha = 0.24f),
    accent = ChamberGoldDarkMode,
    accentInk = Color(0xFF231907),
    accentSoft = GoldDarkBg,
    accentSoftText = GoldDarkText,
    accentBorder = ChamberGoldDarkMode.copy(alpha = 0.42f),
    primaryAction = ChamberGoldDarkMode.copy(alpha = 0.92f),
    primaryActionContent = Color(0xFF201706),
    activeChipBg = ChamberGoldDarkMode.copy(alpha = 0.88f),
    activeChipText = Color(0xFF201706),
    activeChipBorder = ChamberGoldDarkMode.copy(alpha = 0.7f),
    heroCardBg = Color(0xD92B2418),
    heroCardInk = Color(0xFFF3E7C9),
    searchFieldBg = Color(0xC9233144),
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
    navBarContainer = DarkNavGlass,
    navBarBorder = DarkNavGlassBorder,
    navBarHighlight = Color(0x22FFFFFF),
    navIndicator = ChamberGoldDarkMode.copy(alpha = 0.24f),
    navSelectedIcon = ChamberGoldDarkMode,
    navSelectedText = ChamberGoldDarkMode,
    navUnselected = DarkInkSecondary,
    opaqueSheetBg = DarkOpaqueSheet,
    opaqueSheetElevated = Color(0xFF223043),
    todayBadgeBg = ChamberGoldDarkMode.copy(alpha = 0.88f),
    todayBadgeFg = Color(0xFF201706),
    inputInnerBg = Color(0xB8182230),
    planHighlightBg = Color(0xCC212F42),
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
    onPrimary = Color(0xFF201706),
    primaryContainer = DarkSurfaceHigh,
    onPrimaryContainer = DarkInkPrimary,
    secondary = ChamberGoldDarkMode,
    onSecondary = Color(0xFF201706),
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
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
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
