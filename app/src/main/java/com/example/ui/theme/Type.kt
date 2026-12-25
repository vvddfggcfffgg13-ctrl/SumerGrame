package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

// Real multi-weight OFL-licensed SF Pro-inspired English & Arabic typefaces
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val ArabicFontFamily = FontFamily(
    Font(R.font.arabic_regular, FontWeight.Normal),
    Font(R.font.arabic_medium, FontWeight.Medium),
    Font(R.font.arabic_semibold, FontWeight.SemiBold),
    Font(R.font.arabic_bold, FontWeight.Bold),
)

private val emojiSafeLineStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

@Suppress("DEPRECATION")
private val emojiSafePlatformStyle = PlatformTextStyle(
    includeFontPadding = true,
)

private fun baseTextStyle(
    family: FontFamily,
    weight: FontWeight,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    letterSpacing: TextUnit,
): TextStyle = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = letterSpacing,
    platformStyle = emojiSafePlatformStyle,
    lineHeightStyle = emojiSafeLineStyle,
)

fun sumerTypography(isArabic: Boolean): Typography {
    val family = if (isArabic) ArabicFontFamily else InterFontFamily
    val tight = if (isArabic) 0.sp else (-0.4).sp
    val normalSpacing = if (isArabic) 0.sp else (-0.15).sp
    return Typography(
        displaySmall = baseTextStyle(family, FontWeight.Bold, 32.sp, 40.sp, if (isArabic) 0.sp else (-0.8).sp),
        headlineMedium = baseTextStyle(family, FontWeight.Bold, 26.sp, 34.sp, if (isArabic) 0.sp else (-0.5).sp),
        headlineSmall = baseTextStyle(family, FontWeight.SemiBold, 22.sp, 30.sp, tight),
        titleLarge = baseTextStyle(family, FontWeight.SemiBold, 19.sp, 26.sp, normalSpacing),
        titleMedium = baseTextStyle(family, FontWeight.SemiBold, 16.sp, 24.sp, normalSpacing),
        titleSmall = baseTextStyle(family, FontWeight.Medium, 14.sp, 21.sp, if (isArabic) 0.sp else (-0.05).sp),
        bodyLarge = baseTextStyle(family, FontWeight.Normal, 15.sp, 24.sp, 0.sp),
        bodyMedium = baseTextStyle(family, FontWeight.Normal, 14.sp, 22.sp, 0.sp),
        bodySmall = baseTextStyle(family, FontWeight.Normal, 12.sp, 18.sp, 0.sp),
        labelLarge = baseTextStyle(family, FontWeight.SemiBold, 14.sp, 20.sp, if (isArabic) 0.sp else (-0.05).sp),
        labelMedium = baseTextStyle(family, FontWeight.Medium, 12.sp, 18.sp, 0.sp),
        labelSmall = baseTextStyle(family, FontWeight.Medium, 10.sp, 14.sp, 0.sp),
    )
}

val Typography = sumerTypography(isArabic = false)

/**
 * Ensures numeric timers and counters do not jitter horizontally when updating.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum, lnum")

/**
 * Isolates LTR tokens (e.g. @username, emails, URLs, timers) inside Arabic RTL text.
 */
fun bidiLtr(value: String): String = "\u2066$value\u2069"

/**
 * Dedicated style for standalone emoji glyphs so they render with generous vertical breathing room.
 */
fun emojiStyle(size: TextUnit): TextStyle = TextStyle(
    fontSize = size,
    lineHeight = size * 1.25f,
    platformStyle = emojiSafePlatformStyle,
    lineHeightStyle = emojiSafeLineStyle,
)
