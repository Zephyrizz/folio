package com.folio.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Strict 4-tier color & tactile materiality tokens derived from `UI_DESIGN_SYSTEM.md`.
 * Light: Apple pure white gallery + matte tactile surfaces.
 * Dark: Braun dark industrial + OLED anodized surfaces.
 */
@Immutable
data class FolioDesignTokens(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfacePressed: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val accent: Color,
    val accentPressed: Color,
    val semanticRed: Color,
    val searchBlue: Color,
    val searchBluePressed: Color,
    val glassBg: Color,
    val glassPopover: Color,
    val glassBorder: Color,
    val bevelTop: Color,
    val bevelBottom: Color,
    val recessedShadow: Color,
    val scrim: Color,
    val toastBg: Color,
    val toastInk: Color,
    val gutter: Dp = 20.dp,
)

val LightFolioTokens = FolioDesignTokens(
    isDark = false,
    canvas = Color(0xFFF5F5F5),
    surface = Color(0xFFECECEF),
    surfacePressed = Color(0xFFE1E1E6),
    hairline = Color(0x16111111),
    hairlineStrong = Color(0x26111111),
    inkPrimary = Color(0xFF111111),
    inkSecondary = Color(0x8F111111),
    accent = Color(0xFFD93829),
    accentPressed = Color(0xFFB92C1F),
    semanticRed = Color(0xFFD93829),
    searchBlue = Color(0xFF007AFF),
    searchBluePressed = Color(0xFF0062CC),
    glassBg = Color(0xDCECECEF),
    glassPopover = Color(0xF2F7F7F8),
    glassBorder = Color(0x1C111111),
    bevelTop = Color(0xE0FFFFFF),
    bevelBottom = Color(0x0D111111),
    recessedShadow = Color(0x12111111),
    scrim = Color(0x47111111),
    toastBg = Color(0xFF111111),
    toastInk = Color(0xFFF5F5F5),
)

val DarkFolioTokens = FolioDesignTokens(
    isDark = true,
    canvas = Color(0xFF121212),
    surface = Color(0xFF1E1E22),
    surfacePressed = Color(0xFF28282E),
    hairline = Color(0x17F5F5F7),
    hairlineStrong = Color(0x29F5F5F7),
    inkPrimary = Color(0xFFF5F5F7),
    inkSecondary = Color(0x8FF5F5F7),
    accent = Color(0xFFE5483A),
    accentPressed = Color(0xFFC93A2D),
    semanticRed = Color(0xFFE5483A),
    searchBlue = Color(0xFF0A84FF),
    searchBluePressed = Color(0xFF0066D6),
    glassBg = Color(0xDC1E1E23),
    glassPopover = Color(0xF2202026),
    glassBorder = Color(0x21F5F5F7),
    bevelTop = Color(0x17FFFFFF),
    bevelBottom = Color(0x73000000),
    recessedShadow = Color(0x8C000000),
    scrim = Color(0x9E000000),
    toastBg = Color(0xFFF5F5F7),
    toastInk = Color(0xFF121212),
)

enum class FolioAccentStyle {
    CLASSIC_GALLERY,
    APPLE_BLUE,
    BRAUN_ORANGE,
    FOREST_GREEN,
    GRAPHITE,
}

@Immutable
data class FolioReadingStyle(
    val statusFontSizeSp: Int = 16,
    val lineHeightMultiplier: Float = 1.48f,
    val exactTimeFormat: Boolean = false,
    val avatarCornerPercent: Int = 50,
    val gridImageCornerDp: Dp = 10.dp,
    val singleImageCornerDp: Dp = 14.dp,
    val showStatusDividers: Boolean = true,
    val imageQualityTier: Int = 2,
    val longPressLikeEnabled: Boolean = false,
    val showAuthorBadgeInComments: Boolean = true,
    val showMediaInfoBadges: Boolean = false,
)

val LocalFolioTokens = staticCompositionLocalOf { LightFolioTokens }
val LocalStatusFontSizeSp = staticCompositionLocalOf { 16 }
val LocalFolioReadingStyle = staticCompositionLocalOf { FolioReadingStyle() }
val LocalOnShowToast = staticCompositionLocalOf<(String) -> Unit> { {} }

object FolioDesign {
    val tokens: FolioDesignTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalFolioTokens.current

    val statusFontSizeSp: Int
        @Composable
        @ReadOnlyComposable
        get() = LocalStatusFontSizeSp.current

    val readingStyle: FolioReadingStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalFolioReadingStyle.current
}

private val FolioLightColorScheme = lightColorScheme(
    primary = LightFolioTokens.accent,
    onPrimary = Color.White,
    primaryContainer = LightFolioTokens.surface,
    onPrimaryContainer = LightFolioTokens.inkPrimary,
    secondary = LightFolioTokens.inkPrimary,
    onSecondary = Color.White,
    secondaryContainer = LightFolioTokens.surface,
    onSecondaryContainer = LightFolioTokens.inkPrimary,
    tertiary = LightFolioTokens.searchBlue,
    onTertiary = Color.White,
    tertiaryContainer = LightFolioTokens.surface,
    onTertiaryContainer = LightFolioTokens.inkPrimary,
    background = LightFolioTokens.canvas,
    onBackground = LightFolioTokens.inkPrimary,
    surface = LightFolioTokens.canvas,
    onSurface = LightFolioTokens.inkPrimary,
    surfaceVariant = LightFolioTokens.surface,
    onSurfaceVariant = LightFolioTokens.inkSecondary,
    surfaceContainerLowest = LightFolioTokens.canvas,
    surfaceContainerLow = LightFolioTokens.canvas,
    surfaceContainer = LightFolioTokens.surface,
    surfaceContainerHigh = LightFolioTokens.surface,
    surfaceContainerHighest = LightFolioTokens.surfacePressed,
    outline = LightFolioTokens.hairlineStrong,
    outlineVariant = LightFolioTokens.hairline,
    error = LightFolioTokens.accent,
    onError = Color.White,
    scrim = LightFolioTokens.scrim,
    inverseSurface = LightFolioTokens.toastBg,
    inverseOnSurface = LightFolioTokens.toastInk,
)

private val FolioDarkColorScheme = darkColorScheme(
    primary = DarkFolioTokens.accent,
    onPrimary = Color.White,
    primaryContainer = DarkFolioTokens.surface,
    onPrimaryContainer = DarkFolioTokens.inkPrimary,
    secondary = DarkFolioTokens.inkPrimary,
    onSecondary = DarkFolioTokens.canvas,
    secondaryContainer = DarkFolioTokens.surface,
    onSecondaryContainer = DarkFolioTokens.inkPrimary,
    tertiary = DarkFolioTokens.searchBlue,
    onTertiary = Color.White,
    tertiaryContainer = DarkFolioTokens.surface,
    onTertiaryContainer = DarkFolioTokens.inkPrimary,
    background = DarkFolioTokens.canvas,
    onBackground = DarkFolioTokens.inkPrimary,
    surface = DarkFolioTokens.canvas,
    onSurface = DarkFolioTokens.inkPrimary,
    surfaceVariant = DarkFolioTokens.surface,
    onSurfaceVariant = DarkFolioTokens.inkSecondary,
    surfaceContainerLowest = DarkFolioTokens.canvas,
    surfaceContainerLow = DarkFolioTokens.canvas,
    surfaceContainer = DarkFolioTokens.surface,
    surfaceContainerHigh = DarkFolioTokens.surface,
    surfaceContainerHighest = DarkFolioTokens.surfacePressed,
    outline = DarkFolioTokens.hairlineStrong,
    outlineVariant = DarkFolioTokens.hairline,
    error = DarkFolioTokens.accent,
    onError = Color.White,
    scrim = DarkFolioTokens.scrim,
    inverseSurface = DarkFolioTokens.toastBg,
    inverseOnSurface = DarkFolioTokens.toastInk,
)

private val FolioTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.42).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.38).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.16).sp,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.16).sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.12).sp,
    ),
    bodySmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        fontFeatureSettings = "tnum",
    ),
)

private val FolioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

/**
 * Braun / Apple HIG inspired tactile theme.
 * Uses strict 4-tier Light/Dark tokens by default; optional Android 12+ dynamic color when enabled.
 */
@Composable
fun FolioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accentStyle: FolioAccentStyle = FolioAccentStyle.CLASSIC_GALLERY,
    statusFontSizeSp: Int = 16,
    readingStyle: FolioReadingStyle = FolioReadingStyle(statusFontSizeSp = statusFontSizeSp),
    hapticsEnabled: Boolean = true,
    predictiveBackEnabled: Boolean = true,
    onShowHint: (String) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val baseTokens = if (darkTheme) DarkFolioTokens else LightFolioTokens
    val styledTokens = when (accentStyle) {
        FolioAccentStyle.CLASSIC_GALLERY -> baseTokens
        FolioAccentStyle.APPLE_BLUE -> {
            val main = if (darkTheme) Color(0xFF0A84FF) else Color(0xFF007AFF)
            val pressed = if (darkTheme) Color(0xFF0066D6) else Color(0xFF0062CC)
            baseTokens.copy(accent = main, accentPressed = pressed, searchBlue = main, searchBluePressed = pressed)
        }
        FolioAccentStyle.BRAUN_ORANGE -> {
            val main = if (darkTheme) Color(0xFFF27427) else Color(0xFFD95F18)
            val pressed = if (darkTheme) Color(0xFFD6601A) else Color(0xFFB84E10)
            baseTokens.copy(accent = main, accentPressed = pressed, searchBlue = main, searchBluePressed = pressed)
        }
        FolioAccentStyle.FOREST_GREEN -> {
            val main = if (darkTheme) Color(0xFF30A46C) else Color(0xFF1F7A53)
            val pressed = if (darkTheme) Color(0xFF258A59) else Color(0xFF165E3F)
            baseTokens.copy(accent = main, accentPressed = pressed, searchBlue = main, searchBluePressed = pressed)
        }
        FolioAccentStyle.GRAPHITE -> {
            val main = if (darkTheme) Color(0xFFA1A1AA) else Color(0xFF2C2C30)
            val pressed = if (darkTheme) Color(0xFF71717A) else Color(0xFF18181B)
            baseTokens.copy(accent = main, accentPressed = pressed, searchBlue = main, searchBluePressed = pressed)
        }
    }
    val baseColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FolioDarkColorScheme.copy(
            primary = styledTokens.accent,
            tertiary = styledTokens.searchBlue,
            error = styledTokens.semanticRed,
        )
        else -> FolioLightColorScheme.copy(
            primary = styledTokens.accent,
            tertiary = styledTokens.searchBlue,
            error = styledTokens.semanticRed,
        )
    }
    val effectiveTokens = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynAccent = baseColorScheme.primary
        val dynPressed = dynAccent.copy(alpha = 0.84f)
        styledTokens.copy(
            accent = dynAccent,
            accentPressed = dynPressed,
            searchBlue = dynAccent,
            searchBluePressed = dynPressed,
        )
    } else {
        styledTokens
    }

    val safeFontSp = readingStyle.statusFontSizeSp.coerceIn(13, 22)
    val effectiveReadingStyle = readingStyle.copy(statusFontSizeSp = safeFontSp)

    CompositionLocalProvider(
        LocalFolioTokens provides effectiveTokens,
        LocalStatusFontSizeSp provides safeFontSp,
        LocalFolioReadingStyle provides effectiveReadingStyle,
        LocalHapticsEnabled provides hapticsEnabled,
        LocalPredictiveBackEnabled provides predictiveBackEnabled,
        LocalOnShowToast provides onShowHint,
    ) {
        MaterialTheme(
            colorScheme = baseColorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content,
        )
    }
}
