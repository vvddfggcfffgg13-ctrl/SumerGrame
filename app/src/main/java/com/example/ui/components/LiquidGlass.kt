package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IceCyan
import com.example.ui.theme.MintOnline
import com.example.ui.theme.SumerGlassTokens
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.VioletStory

/**
 * Hardware-safe iOS 26 Liquid Glass specular rim brush (bright top-left light catch, soft tail).
 */
@Composable
fun glassSpecularRim(glass: SumerGlassTokens = SumerTheme.glass, subtle: Boolean = false): Brush {
    val startAlpha = when {
        glass.isDark && subtle -> 0.16f
        glass.isDark -> 0.28f
        subtle -> 0.55f
        else -> 0.85f
    }
    val midAlpha = if (glass.isDark) 0.08f else 0.10f
    val endAlpha = if (glass.isDark) 0.14f else 0.07f
    return Brush.linearGradient(
        colors = listOf(
            glass.glassSpecular.copy(alpha = startAlpha),
            glass.hairline.copy(alpha = midAlpha),
            glass.glassBorder.copy(alpha = endAlpha),
        )
    )
}

/**
 * Subtle spring press scale modifier evoking iOS tactile button/card bounce.
 */
@Composable
fun Modifier.iosPressScale(pressed: Boolean, pressedScale: Float = 0.975f): Modifier {
    val reduceMotion = SumerTheme.reduceMotion
    if (reduceMotion) return this
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ios_press_scale",
    )
    return this.scale(scale)
}

/**
 * Clean SumerGram logo mark matching the launcher identity with subtle specular rim.
 */
@Composable
fun SumerGramLogoMark(
    size: Dp = 72.dp,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.sumergram_icon_fg_1798131587827)
    } else null
    val shape = RoundedCornerShape(size * 0.24f)
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (glass.isDark) 10.dp else 6.dp,
                shape = shape,
                ambientColor = ElectricBlue.copy(alpha = 0.20f),
                spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.5f else 0.15f),
            )
            .clip(shape)
            .border(width = 0.9.dp, brush = glassSpecularRim(glass), shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = R.drawable.sumergram_icon_fg_1798131587827,
            contentDescription = stringResource(R.string.app_name),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Minimal rotating arc loader replacing default Android CircularProgressIndicator.
 */
@Composable
fun SumerGlassSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    strokeWidth: Dp = 2.4.dp,
    primaryColor: Color = SumerTheme.glass.accent,
) {
    val reduceMotion = SumerTheme.reduceMotion
    val angle = if (reduceMotion) {
        45f
    } else {
        val transition = rememberInfiniteTransition(label = "sumer_spinner")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(880, easing = LinearEasing)),
            label = "spinner_angle",
        )
        animated
    }
    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
        drawArc(
            color = primaryColor.copy(alpha = 0.16f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        rotate(degrees = angle) {
            drawArc(
                color = primaryColor,
                startAngle = 0f,
                sweepAngle = 98f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Clean obsidian/frost canvas with restrained optical refraction orbs for iOS 26 Liquid Glass depth.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    ambientGlow: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val baseBrush = remember(glass) {
        if (glass.isDark) {
            Brush.verticalGradient(
                listOf(
                    glass.canvas,
                    glass.surfaceMuted.copy(alpha = 0.22f),
                    glass.canvas,
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    glass.canvas,
                    glass.accent.copy(alpha = 0.045f),
                    glass.canvas,
                )
            )
        }
    }
    Box(modifier = modifier.fillMaxSize().background(baseBrush)) {
        if (ambientGlow && !reduceTransparency) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topAlpha = if (glass.isDark) 0.14f else 0.09f
                val midAlpha = if (glass.isDark) 0.08f else 0.055f
                val bottomAlpha = if (glass.isDark) 0.10f else 0.07f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.accent.copy(alpha = topAlpha), Color.Transparent),
                        center = Offset(size.width * 0.16f, size.height * 0.08f),
                        radius = size.minDimension * 0.85f,
                    ),
                    radius = size.minDimension * 0.85f,
                    center = Offset(size.width * 0.16f, size.height * 0.08f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.accentSecondary.copy(alpha = midAlpha), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.42f),
                        radius = size.minDimension * 0.68f,
                    ),
                    radius = size.minDimension * 0.68f,
                    center = Offset(size.width * 0.86f, size.height * 0.42f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glass.accent.copy(alpha = bottomAlpha), Color.Transparent),
                        center = Offset(size.width * 0.28f, size.height * 0.90f),
                        radius = size.minDimension * 0.72f,
                    ),
                    radius = size.minDimension * 0.72f,
                    center = Offset(size.width * 0.28f, size.height * 0.90f),
                )
            }
        }
        content()
    }
}

/**
 * Layered translucent iOS 26 Liquid Glass card with specular gradient rim border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val surfaceBrush = remember(glass, elevated, reduceTransparency) {
        if (reduceTransparency) {
            val solid = (if (elevated) glass.glassElevated else glass.glassFill).copy(alpha = 1f)
            Brush.verticalGradient(listOf(solid, solid))
        } else if (glass.isDark) {
            val top = if (elevated) glass.glassElevated.copy(alpha = 0.86f) else glass.glassFill.copy(alpha = 0.78f)
            val bottom = if (elevated) glass.glassFill.copy(alpha = 0.78f) else glass.glassFill.copy(alpha = 0.66f)
            Brush.verticalGradient(listOf(top, bottom))
        } else {
            val top = if (elevated) glass.glassElevated.copy(alpha = 0.96f) else glass.glassFill.copy(alpha = 0.90f)
            val bottom = if (elevated) glass.canvas.copy(alpha = 0.90f) else glass.canvas.copy(alpha = 0.82f)
            Brush.verticalGradient(listOf(top, bottom))
        }
    }

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = glass.accent.copy(alpha = 0.14f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.iosPressScale(pressed, 0.985f) else Modifier)
            .shadow(
                elevation = if (elevated) (if (glass.isDark) 8.dp else 6.dp) else (if (glass.isDark) 2.dp else 2.dp),
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.36f else 0.06f),
                spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.36f else 0.06f),
            )
            .clip(shape)
            .background(brush = surfaceBrush, shape = shape)
            .border(width = 0.85.dp, brush = glassSpecularRim(glass, subtle = !elevated), shape = shape)
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    containerColor: Color = SumerTheme.glass.accent,
    contentColor: Color = Color.White,
    shape: Shape = CircleShape,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Button(
        onClick = { if (!loading) onClick() },
        enabled = enabled && !loading,
        interactionSource = interactionSource,
        shape = shape,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.35f),
            disabledContentColor = contentColor.copy(alpha = 0.65f),
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier
            .iosPressScale(pressed && enabled && !loading, 0.972f)
            .defaultMinSize(minHeight = 50.dp)
            .then(
                if (enabled) {
                    Modifier.border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.32f), Color.Transparent)
                        ),
                        shape = shape,
                    )
                } else Modifier
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        if (loading) {
            SumerGlassSpinner(size = 20.dp, strokeWidth = 2.2.dp, primaryColor = contentColor)
        } else {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    errorText: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    testTag: String? = null,
) {
    val glass = SumerTheme.glass
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = leadingIcon?.let {
                { Icon(it, contentDescription = null, tint = glass.textSecondary, modifier = Modifier.size(20.dp)) }
            },
            trailingIcon = trailingIcon,
            isError = !errorText.isNullOrBlank(),
            singleLine = singleLine,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = glass.glassElevated.copy(alpha = if (glass.isDark) 0.78f else 0.94f),
                unfocusedContainerColor = glass.glassFill.copy(alpha = if (glass.isDark) 0.62f else 0.84f),
                errorContainerColor = glass.glassFill,
                focusedBorderColor = glass.accent,
                unfocusedBorderColor = glass.glassBorder,
                errorBorderColor = glass.destructive,
                focusedTextColor = glass.textPrimary,
                unfocusedTextColor = glass.textPrimary,
                cursorColor = glass.accent,
                focusedLabelColor = glass.accent,
                unfocusedLabelColor = glass.textSecondary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
        if (!errorText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = glass.destructive,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * Clean iOS 26 Liquid Glass segmented control with elevated capsule thumb on frosted track.
 */
@Composable
fun SumerSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector>? = null,
    testTagPrefix: String? = null,
) {
    val glass = SumerTheme.glass
    val trackColor = glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.68f else 0.78f)
    val thumbColor = if (glass.isDark) glass.glassElevated.copy(alpha = 0.96f) else glass.glassElevated.copy(alpha = 1f)
    val haptics = LocalHapticFeedback.current
    val reduceMotion = SumerTheme.reduceMotion
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(trackColor)
            .border(0.75.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(16.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val active = selectedIndex == idx
            val textColor by animateColorAsState(
                targetValue = if (active) glass.textPrimary else glass.textSecondary,
                animationSpec = if (reduceMotion) tween(1) else spring(stiffness = Spring.StiffnessMedium),
                label = "seg_color",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .then(
                        if (active) {
                            Modifier.shadow(
                                elevation = if (glass.isDark) 4.dp else 3.dp,
                                shape = RoundedCornerShape(12.dp),
                                ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.35f else 0.12f),
                                spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.35f else 0.12f),
                            )
                        } else Modifier
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) thumbColor else Color.Transparent)
                    .then(
                        if (active) {
                            Modifier.border(0.6.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(12.dp))
                        } else Modifier
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = glass.accent.copy(alpha = 0.12f)),
                        onClick = {
                            if (!active) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(idx)
                        },
                    )
                    .then(if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_$idx") else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    val icon = icons?.getOrNull(idx)
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidAvatar(
    imageUrl: String?,
    displayName: String,
    size: Dp = 44.dp,
    showOnlineDot: Boolean = false,
    hasStoryRing: Boolean = false,
    storySeen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    val initials = remember(displayName) {
        displayName.trim().split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "S" }
    }
    val ringModifier = when {
        hasStoryRing && !storySeen -> Modifier
            .border(
                width = 2.2.dp,
                brush = Brush.sweepGradient(listOf(ElectricBlue, IceCyan, VioletStory, ElectricBlue)),
                shape = CircleShape,
            )
            .padding(3.dp)
        hasStoryRing && storySeen -> Modifier
            .border(width = 1.dp, color = glass.textTertiary.copy(alpha = 0.45f), shape = CircleShape)
            .padding(3.dp)
        else -> Modifier
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(ringModifier)
                .clip(CircleShape)
                .background(glass.surfaceMuted)
                .border(0.6.dp, glass.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!imageUrl.isNullOrBlank() && (imageUrl.startsWith("https://") || imageUrl.startsWith("http://"))) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                )
            } else {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = glass.textSecondary,
                )
            }
        }
        if (showOnlineDot) {
            val dotSize = (size * 0.26f).coerceIn(10.dp, 13.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-1).dp, y = (-1).dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(MintOnline)
                    .border(2.dp, glass.canvas, CircleShape),
            )
        }
    }
}

data class NavTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val testTag: String,
    val isProminentCenter: Boolean = false,
)

/**
 * Floating iOS 26 Liquid Glass tab bar capsule with specular rim border,
 * spring active pill, and optional prominent center Create/Post button.
 */
@Composable
fun GlassBottomNavBar(
    items: List<NavTabItem>,
    currentRoute: String,
    onSelect: (NavTabItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val reduceMotion = SumerTheme.reduceMotion
    val haptics = LocalHapticFeedback.current
    val capsuleFill = remember(glass, reduceTransparency) {
        if (reduceTransparency) {
            val solid = glass.glassElevated.copy(alpha = 1f)
            Brush.verticalGradient(listOf(solid, solid))
        } else if (glass.isDark) {
            Brush.verticalGradient(listOf(glass.glassElevated.copy(alpha = 0.86f), glass.glassFill.copy(alpha = 0.78f)))
        } else {
            Brush.verticalGradient(listOf(glass.glassElevated.copy(alpha = 0.95f), glass.canvas.copy(alpha = 0.88f)))
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (glass.isDark) 22.dp else 14.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (glass.isDark) 0.54f else 0.14f),
                    spotColor = Color.Black.copy(alpha = if (glass.isDark) 0.54f else 0.14f),
                )
                .clip(CircleShape)
                .background(brush = capsuleFill)
                .border(width = 1.dp, brush = glassSpecularRim(glass), shape = CircleShape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = currentRoute == item.route
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()

                if (item.isProminentCenter) {
                    val accentBrush = remember(glass, selected) {
                        if (selected) {
                            Brush.linearGradient(listOf(glass.accentSecondary, glass.accent))
                        } else {
                            Brush.linearGradient(listOf(glass.accent, glass.accentSecondary))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(0.92f)
                            .iosPressScale(pressed, 0.92f)
                            .defaultMinSize(minHeight = 52.dp)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(item)
                                },
                            )
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .shadow(
                                        elevation = if (selected) 10.dp else 6.dp,
                                        shape = CircleShape,
                                        ambientColor = glass.accent.copy(alpha = 0.45f),
                                        spotColor = glass.accent.copy(alpha = 0.45f),
                                    )
                                    .clip(CircleShape)
                                    .background(accentBrush)
                                    .border(
                                        width = if (selected) 1.4.dp else 0.9.dp,
                                        brush = Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.14f))
                                        ),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    return@forEach
                }

                val tint by animateColorAsState(
                    targetValue = if (selected) glass.accent else glass.textSecondary,
                    animationSpec = if (reduceMotion) tween(1) else spring(stiffness = Spring.StiffnessMedium),
                    label = "tab_tint",
                )
                val pillFill by animateColorAsState(
                    targetValue = if (selected) {
                        if (glass.isDark) glass.accent.copy(alpha = 0.18f) else glass.accent.copy(alpha = 0.12f)
                    } else Color.Transparent,
                    animationSpec = if (reduceMotion) tween(1) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tab_pill",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .iosPressScale(pressed, 0.94f)
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillFill)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 0.6.dp,
                                    color = glass.accent.copy(alpha = if (glass.isDark) 0.28f else 0.18f),
                                    shape = RoundedCornerShape(26.dp),
                                )
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = glass.accent.copy(alpha = 0.14f)),
                            onClick = {
                                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(item)
                            },
                        )
                        .testTag(item.testTag)
                        .padding(horizontal = 2.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp),
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 7.dp, y = (-4).dp)
                                        .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                        .clip(CircleShape)
                                        .background(glass.destructive)
                                        .border(1.dp, glass.canvas, CircleShape)
                                        .padding(horizontal = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val glass = SumerTheme.glass
    val reduceMotion = SumerTheme.reduceMotion
    val alpha = if (reduceMotion) {
        if (glass.isDark) 0.14f else 0.10f
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val animated by transition.animateFloat(
            initialValue = if (glass.isDark) 0.09f else 0.07f,
            targetValue = if (glass.isDark) 0.22f else 0.16f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
            label = "shimmer_alpha",
        )
        animated
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(glass.textSecondary.copy(alpha = alpha)),
    )
}

@Composable
fun SumerTopHeader(
    title: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    val reduceTransparency = SumerTheme.reduceTransparency
    val headerBg = when {
        reduceTransparency -> glass.canvas.copy(alpha = 1f)
        glass.isDark -> glass.glassElevated.copy(alpha = 0.72f)
        else -> glass.glassElevated.copy(alpha = 0.86f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(headerBg)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (actions != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    actions()
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, glass.glassBorder, Color.Transparent)
                    )
                ),
        )
    }
}

/**
 * Quiet, minimal empty state with clean icon and typography (no decorative artwork or circles).
 */
@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val glass = SumerTheme.glass
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(glass.glassFill.copy(alpha = 0.72f))
                .border(0.75.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = glass.textTertiary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = glass.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (body.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            GlassPrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ErrorStateBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = glass.destructive,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.action_retry),
                        tint = glass.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
