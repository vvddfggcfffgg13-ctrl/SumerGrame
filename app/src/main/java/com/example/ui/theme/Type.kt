package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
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

private val emojiSafePlatformStyle = PlatformTextStyle(
    includeFontPadding = true,
)

fun sumerTypography(isArabic: Boolean): Typography {
    val family = if (isArabic) ArabicFontFamily else InterFontFamily
    return Typography(
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 40.sp,
            letterSpacing = if (isArabic) 0.sp else (-0.8).sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 34.sp,
            letterSpacing = if (isArabic) 0.sp else (-0.5).sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 30.sp,
            letterSpacing = if (isArabic) 0.sp else (-0.3).sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 26.sp,
            letterSpacing = if (isArabic) 0.sp else (-0.2).sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = if (isArabic) 0.sp else (-0.15).sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            platformStyle = emojiSafePlatformStyle,
            lineHeightStyle = emojiSafeLineStyle,
        ),
    )
}

val Typography = sumerTypography(isArabic = false)

/**
 * Ensures numeric timers and counters do not jitter horizontally when updating.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Isolates LTR tokens (e.g. @username, emails, URLs, timers) inside Arabic RTL text.
 */
fun bidiLtr(value: String): String = "\u2066$value\u2069"

