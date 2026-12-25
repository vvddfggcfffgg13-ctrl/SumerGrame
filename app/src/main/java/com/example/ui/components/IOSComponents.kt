package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SGColors
import com.example.ui.theme.SumerTheme

/**
 * Navigation item model for [IOSFloatingCapsuleNavBar].
 * Supports separated sections: Posts, Stories, Channels, Chats, Profile.
 */
data class IOSNavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val isProfileAvatar: Boolean = false,
)

/**
 * Floating Liquid Glass capsule bottom bar inspired by iOS with active #0A84FF pill,
 * unread badge support, and circular profile avatar slot.
 */
@Composable
fun IOSFloatingCapsuleNavBar(
    items: List<IOSNavTabItem>,
    selectedRoute: String,
    onSelect: (IOSNavTabItem) -> Unit,
    modifier: Modifier = Modifier,
    profileAvatar: (@Composable () -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    val haptics = LocalHapticFeedback.current
    val containerColor = if (glass.isDark) Color(0xD9161B24) else Color(0xEBF8F9FC)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(0.85.dp, glassSpecularRim(glass, subtle = true), CircleShape)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = item.route == selectedRoute
            val pillBg by animateColorAsState(
                targetValue = if (selected) Color(0xFF0A84FF) else Color.Transparent,
                animationSpec = tween(180),
                label = "nav_pill_bg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) Color.White else glass.textSecondary,
                animationSpec = tween(180),
                label = "nav_pill_fg",
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 46.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .clickable(
                        role = Role.Tab,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(item)
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    if (item.isProfileAvatar && profileAvatar != null) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (selected) 1.5.dp else 0.8.dp,
                                    color = if (selected) Color.White else glass.hairline,
                                    shape = CircleShape,
                                ),
                        ) {
                            profileAvatar()
                        }
                    } else {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    if (item.badgeCount > 0) {
                        val badgeText = if (item.badgeCount > 99) "99+" else item.badgeCount.toString()
                        Box(
                            modifier = Modifier
                                .offset(x = 7.dp, y = (-5).dp)
                                .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF3B30))
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (selected) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Capsule chat header matching the reference: separate back pill, main identity pill
 * (avatar + name + presence), and separate call & menu action pills.
 */
@Composable
fun IOSChatCapsuleHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onCall: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    avatar: (@Composable () -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    val pillColor = if (glass.isDark) Color(0xE61A202C) else Color(0xF5FFFFFF)
    val rim = glassSpecularRim(glass, subtle = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(pillColor)
                .border(0.8.dp, rim, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "رجوع",
                tint = glass.textPrimary,
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(CircleShape)
                .background(pillColor)
                .border(0.8.dp, rim, CircleShape)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (avatar != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape),
                ) {
                    avatar()
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier
                .height(44.dp)
                .clip(CircleShape)
                .background(pillColor)
                .border(0.8.dp, rim, CircleShape)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCall),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "اتصال",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "خيارات",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Authentic iOS rounded pill search bar with soft translucent fill, leading search glyph,
 * and trailing circular clear button. Automatically mirrors for Arabic RTL.
 */
@Composable
fun IOSSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    testTag: String? = null,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val containerColor = when {
        reduceTransparency -> glass.surfaceMuted.copy(alpha = 1f)
        glass.isDark -> glass.glassFill.copy(alpha = 0.78f)
        else -> glass.glassElevated.copy(alpha = 0.88f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(0.8.dp, glassSpecularRim(glass, subtle = true), CircleShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = glass.textSecondary,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = glass.textPrimary),
                cursorBrush = SolidColor(glass.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onValueChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cancel,
                    contentDescription = "Clear",
                    tint = glass.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Authentic Apple iOS pill toggle switch with crisp circular white thumb,
 * spring animation (respecting Reduce Motion), subtle haptic tap, and 48.dp touch target.
 */
@Composable
fun IOSSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeColor: Color = SGColors.MintOnline,
) {
    val glass = SumerTheme.glass
    val reduceMotion = SumerTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val trackWidth = 51.dp
    val trackHeight = 31.dp
    val thumbSize = 27.dp
    val padding = 2.dp

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.92f else 1f),
        animationSpec = if (reduceMotion) tween(1) else tween(180),
        label = "ios_switch_track",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) (trackWidth - thumbSize - padding * 2) else 0.dp,
        animationSpec = if (reduceMotion) tween(1) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ios_switch_thumb",
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 51.dp, minHeight = 48.dp)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(if (enabled) trackColor else trackColor.copy(alpha = 0.5f))
                .padding(padding),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize)
                    .shadow(elevation = 2.dp, shape = CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f))
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/**
 * Colored rounded-square icon tile mirroring iPhone Settings badges.
 */
@Composable
fun IOSIconTile(
    icon: ImageVector,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    iconTint: Color = Color.White,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.6f),
        )
    }
}

/**
 * Inset section header styled like iOS grouped tables.
 */
@Composable
fun IOSSettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = SumerTheme.glass.textSecondary,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/**
 * Inset rounded grouped card container matching iOS Settings & Forms.
 */
@Composable
fun IOSSettingsGroup(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val fill = when {
        reduceTransparency -> (if (elevated) glass.glassElevated else glass.glassFill).copy(alpha = 1f)
        glass.isDark -> if (elevated) glass.glassElevated.copy(alpha = 0.86f) else glass.glassFill.copy(alpha = 0.76f)
        else -> glass.glassElevated.copy(alpha = if (elevated) 0.96f else 0.90f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .border(0.7.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(18.dp)),
        content = content,
    )
}

/**
 * Single row inside an [IOSSettingsGroup] with optional colored icon tile, value text,
 * disclosure chevron (auto-mirrored for RTL), or Apple-style toggle.
 */
@Composable
fun IOSSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconBackground: Color = SumerTheme.glass.accent,
    subtitle: String? = null,
    trailingValue: String? = null,
    showChevron: Boolean = false,
    titleColor: Color = SumerTheme.glass.textPrimary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = glass.accent.copy(alpha = 0.1f)),
            onClick = onClick,
        )
    } else Modifier

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .background(if (pressed && onClick != null) glass.surfaceMuted.copy(alpha = 0.4f) else Color.Transparent)
            .then(clickMod)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IOSIconTile(icon = icon, backgroundColor = iconBackground)
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = glass.textTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Indented hairline divider matching iOS grouped list rows.
 */
@Composable
fun IOSHairlineDivider(
    indented: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (indented) 56.dp else 14.dp)
            .height(0.6.dp)
            .background(SumerTheme.glass.hairline),
    )
}

/**
 * Compact capsule pill for channel visibility (Public / Private) and subtle status tags.
 */
@Composable
fun IOSBadgePill(
    text: String,
    color: Color = SumerTheme.glass.accent,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(0.6.dp, color.copy(alpha = 0.3f), CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * iMessage-inspired bubble shape with subtle asymmetric tail corner on the bottom-end
 * (outgoing) or bottom-start (incoming), automatically mirrored for Arabic RTL.
 */
@Composable
fun iosMessageBubbleShape(isMine: Boolean): Shape {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tailRight = (isMine && !isRtl) || (!isMine && isRtl)
    return if (tailRight) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }
}

/**
 * Floating translucent pill text field used inside iMessage-style chat & channel composers.
 */
@Composable
fun IOSComposerPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val glass = SumerTheme.glass
    val fill = if (glass.isDark) Color(0xD91E1E24) else Color(0xF5FFFFFF)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(fill)
            .border(0.75.dp, glass.glassBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = glass.textPrimary),
            cursorBrush = SolidColor(glass.accent),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}
