package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IceCyan
import com.example.ui.theme.SumerTheme
import kotlinx.coroutines.delay

/**
 * Fast, non-blocking iOS 26 Liquid Glass launch overlay shown briefly while the first frame settles.
 */
@Composable
fun SumerGramSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    val logoScale = remember { Animatable(0.86f) }
    val contentAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    LaunchedEffect(Unit) {
        contentAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        )
        delay(420L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(260)) + scaleOut(targetScale = 1.04f, animationSpec = tween(260)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glass.canvas)
                .testTag("splash_overlay"),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle iOS 26 optical ambient light behind the glass emblem
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowAlpha = if (glass.isDark) 0.16f else 0.12f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricBlue.copy(alpha = glowAlpha), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = size.minDimension * 0.58f,
                    ),
                    radius = size.minDimension * 0.58f,
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(IceCyan.copy(alpha = glowAlpha * 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.62f, size.height * 0.52f),
                        radius = size.minDimension * 0.42f,
                    ),
                    radius = size.minDimension * 0.42f,
                    center = Offset(size.width * 0.62f, size.height * 0.52f),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .alpha(contentAlpha.value)
                    .scale(logoScale.value),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    glass.glassElevated.copy(alpha = if (glass.isDark) 0.72f else 0.85f),
                                    glass.glassFill.copy(alpha = if (glass.isDark) 0.55f else 0.72f),
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    glass.glassSpecular.copy(alpha = if (glass.isDark) 0.55f else 0.9f),
                                    glass.glassBorder.copy(alpha = 0.25f),
                                    ElectricBlue.copy(alpha = 0.30f),
                                )
                            ),
                            shape = RoundedCornerShape(30.dp),
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SumerGramLogoMark(size = 84.dp)
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                    ),
                    color = glass.textPrimary,
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                )
            }
        }
    }
}
