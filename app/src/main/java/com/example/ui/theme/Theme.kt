package com.example.ui.theme

import android.app.Activity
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Immutable
data class SumerGlassTokens(
    val isDark: Boolean,
    val glassFill: Color,
    val glassElevated: Color,
    val glassBorder: Color,
    val glassSpecular: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentSecondary: Color,
    val online: Color,
    val destructive: Color,
    val warning: Color,
    val canvas: Color,
    val surfaceMuted: Color,
)

private val DarkGlassTokens = SumerGlassTokens(
    isDark = true,
    glassFill = GlassDarkFill,
    glassElevated = GlassDarkElevated,
    glassBorder = GlassDarkBorder,
    glassSpecular = GlassDarkSpecular,
    hairline = DarkHairline,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textTertiary = DarkTextTertiary,
    accent = ElectricBlue,
    accentSecondary = IceCyan,
    online = MintOnline,
    destructive = RoseDestructive,
    warning = AmberWarning,
    canvas = ObsidianBlack,
    surfaceMuted = SurfaceMutedDark,
)

private val LightGlassTokens = SumerGlassTokens(
    isDark = false,
    glassFill = GlassLightFill,
    glassElevated = GlassLightElevated,
    glassBorder = GlassLightBorder,
    glassSpecular = GlassLightSpecular,
    hairline = LightHairline,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textTertiary = LightTextTertiary,
    accent = ElectricBlueLight,
    accentSecondary = ElectricBlue,
    online = MintOnline,
    destructive = RoseDestructive,
    warning = AmberWarning,
    canvas = FrostCanvas,
    surfaceMuted = SurfaceMutedLight,
)

val LocalSumerGlass = staticCompositionLocalOf { DarkGlassTokens }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalReduceTransparency = staticCompositionLocalOf { false }

object SumerTheme {
    val glass: SumerGlassTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalSumerGlass.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current

    val reduceTransparency: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceTransparency.current
}

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A2A52),
    onPrimaryContainer = IceCyan,
    secondary = IceCyan,
    onSecondary = Color(0xFF001C33),
    secondaryContainer = Color(0xFF161C29),
    onSecondaryContainer = DarkTextPrimary,
    tertiary = VioletStory,
    onTertiary = Color.White,
    background = ObsidianBlack,
    onBackground = DarkTextPrimary,
    surface = VoidSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = CardObsidian,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = VoidSurface,
    surfaceContainer = ElevatedObsidian,
    surfaceContainerHigh = CardObsidian,
    surfaceContainerHighest = SurfaceMutedDark,
    outline = GlassDarkBorder,
    outlineVariant = DarkHairline,
    error = RoseDestructive,
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = DeepSapphire,
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7ECF4),
    onSecondaryContainer = LightTextPrimary,
    tertiary = VioletStory,
    onTertiary = Color.White,
    background = FrostCanvas,
    onBackground = LightTextPrimary,
    surface = FrostSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = FrostElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = FrostSurface,
    surfaceContainerLow = FrostElevated,
    surfaceContainer = Color(0xFFEBEBF0),
    surfaceContainerHigh = SurfaceMutedLight,
    surfaceContainerHighest = Color(0xFFDCDCE2),
    outline = GlassLightBorder,
    outlineVariant = LightHairline,
    error = RoseDestructive,
    onError = Color.White,
)

val SumerShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SumerGramTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    isArabic: Boolean = false,
    reduceMotion: Boolean = false,
    reduceTransparency: Boolean = false,
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = remember(themeMode, systemDark) {
        when (themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
    }
    val glassTokens = remember(darkTheme) { if (darkTheme) DarkGlassTokens else LightGlassTokens }
    val colorScheme = remember(darkTheme) { if (darkTheme) DarkColorScheme else LightColorScheme }
    val typography = remember(isArabic) { sumerTypography(isArabic) }
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    val view = LocalView.current
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity.density, baseDensity.fontScale, fontScaleMultiplier) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * fontScaleMultiplier).coerceIn(0.8f, 1.5f),
        )
    }

    if (!view.isInEditMode) {
        SideEffect {
            runCatching {
                val window = (view.context as? Activity)?.window ?: return@runCatching
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalSumerGlass provides glassTokens,
        LocalLayoutDirection provides layoutDirection,
        LocalReduceMotion provides reduceMotion,
        LocalReduceTransparency provides reduceTransparency,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SumerShapes,
            content = content,
        )
    }
}
