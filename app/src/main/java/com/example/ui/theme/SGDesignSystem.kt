package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Unified iOS 26 Liquid Glass Design System for SumerGram.
 * Exposes SGColors, SGTypography, SGShapes, SGSpacing, SGMotion, SGLiquidGlass, SGIcons.
 */
object SGColors {
    val ElectricBlue = com.example.ui.theme.ElectricBlue
    val ElectricBlueLight = com.example.ui.theme.ElectricBlueLight
    val IceCyan = com.example.ui.theme.IceCyan
    val DeepSapphire = com.example.ui.theme.DeepSapphire
    val SubtlePurple = com.example.ui.theme.SubtlePurple
    val SoftSilver = com.example.ui.theme.SoftSilver
    val MidnightNavy = com.example.ui.theme.MidnightNavy
    val BadgeGold = com.example.ui.theme.BadgeGold
    val MintOnline = com.example.ui.theme.MintOnline
    val RoseDestructive = com.example.ui.theme.RoseDestructive
    val AmberWarning = com.example.ui.theme.AmberWarning
    val VioletStory = com.example.ui.theme.VioletStory
    val VerifiedBlue = Color(0xFF0A84FF)

    val StoryRingGradient = listOf(ElectricBlue, IceCyan, SubtlePurple, ElectricBlue)

    fun verifiedColor(key: String?): Color = when (key?.lowercase()?.trim()) {
        "gold", "amber" -> BadgeGold
        "purple", "violet" -> SubtlePurple
        "emerald", "green" -> MintOnline
        "rose", "red" -> RoseDestructive
        "silver", "gray", "grey" -> SoftSilver
        "cyan" -> IceCyan
        "blue", null, "" -> VerifiedBlue
        else -> VerifiedBlue
    }
}

object SGShapes {
    val Small = RoundedCornerShape(12.dp)
    val Medium = RoundedCornerShape(18.dp)
    val Card = RoundedCornerShape(22.dp)
    val Sheet = RoundedCornerShape(28.dp)
    val Capsule = RoundedCornerShape(32.dp)
}

object SGSpacing {
    val XXS = 4.dp
    val XS = 8.dp
    val SM = 12.dp
    val MD = 16.dp
    val LG = 20.dp
    val XL = 24.dp
    val XXL = 32.dp
    val ScreenHorizontal = 14.dp
    val BottomNavClearance = 108.dp
    val MinTouchTarget = 48.dp
}

object SGMotion {
    fun <T> bouncySpring(reduceMotion: Boolean = false) =
        if (reduceMotion) tween<T>(durationMillis = 1)
        else spring<T>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)

    fun <T> smoothSpring(reduceMotion: Boolean = false) =
        if (reduceMotion) tween<T>(durationMillis = 1)
        else spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    fun <T> fadeTween(reduceMotion: Boolean = false, millis: Int = 220) =
        tween<T>(durationMillis = if (reduceMotion) 1 else millis)
}

object SGTypography {
    @Composable
    @ReadOnlyComposable
    fun headline(isArabic: Boolean) = sumerTypography(isArabic).headlineSmall

    @Composable
    @ReadOnlyComposable
    fun body(isArabic: Boolean) = sumerTypography(isArabic).bodyLarge
}

@Immutable
data class SGGlassSurface(
    val fill: Brush,
    val border: Brush,
    val elevationDp: Float,
)

object SGLiquidGlass {
    @Composable
    @ReadOnlyComposable
    fun surface(
        elevated: Boolean = false,
        reduceTransparency: Boolean = LocalReduceTransparency.current,
    ): SGGlassSurface {
        val g = SumerTheme.glass
        val fill = if (reduceTransparency) {
            val solid = if (g.isDark) {
                if (elevated) Color(0xFF1E1E22) else Color(0xFF141418)
            } else {
                if (elevated) Color(0xFFFFFFFF) else Color(0xFFF6F6F9)
            }
            Brush.verticalGradient(listOf(solid, solid))
        } else if (g.isDark) {
            val top = if (elevated) Color(0xD924242A) else Color(0xBF18181D)
            val bottom = if (elevated) Color(0xC718181E) else Color(0xAD111116)
            Brush.verticalGradient(listOf(top, bottom))
        } else {
            val top = if (elevated) Color(0xF7FFFFFF) else Color(0xEDFFFFFF)
            val bottom = if (elevated) Color(0xEAF4F6FB) else Color(0xE0F6F7FC)
            Brush.verticalGradient(listOf(top, bottom))
        }

        val border = Brush.linearGradient(
            listOf(
                g.glassSpecular.copy(alpha = if (g.isDark) 0.34f else 0.9f),
                g.hairline.copy(alpha = if (g.isDark) 0.12f else 0.14f),
                g.glassBorder.copy(alpha = if (g.isDark) 0.22f else 0.12f),
            )
        )
        return SGGlassSurface(fill = fill, border = border, elevationDp = if (elevated) 10f else 3f)
    }
}

object SGIcons {
    val Back = Icons.AutoMirrored.Rounded.ArrowBack
    val Send = Icons.AutoMirrored.Rounded.Send
    val LikeFilled = Icons.Rounded.Favorite
    val LikeOutline = Icons.Outlined.FavoriteBorder
    val Comment = Icons.Outlined.ChatBubbleOutline
    val SaveFilled = Icons.Rounded.Bookmark
    val SaveOutline = Icons.Outlined.BookmarkBorder
    val Verified = Icons.Rounded.Verified
    val VerificationRequest = Icons.Outlined.VerifiedUser
    val Admin = Icons.Outlined.AdminPanelSettings
    val VideoCall = Icons.Outlined.Videocam
    val MediaStudio = Icons.Outlined.PhotoLibrary
    val Notifications = Icons.Outlined.Notifications
    val Settings = Icons.Outlined.Settings
    val Lock = Icons.Outlined.Lock
}
