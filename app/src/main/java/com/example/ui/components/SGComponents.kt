package com.example.ui.components

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.SGColors
import com.example.ui.theme.SumerTheme

/**
 * Official verification badge rendered beside display names across the entire app.
 * Supports style ("check", "seal", "developer") and colorKey ("blue", "gold", "purple", "emerald", "rose", "silver").
 */
@Composable
fun VerifiedBadge(
    isVerified: Boolean,
    size: Dp = 16.dp,
    style: String? = null,
    colorKey: String? = null,
    modifier: Modifier = Modifier,
) {
    if (!isVerified) return
    val icon = when (style?.lowercase()?.trim()) {
        "check" -> androidx.compose.material.icons.Icons.Rounded.CheckCircle
        "developer" -> androidx.compose.material.icons.Icons.Rounded.Shield
        else -> Icons.Rounded.Verified
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.verified_badge_desc),
        tint = SGColors.verifiedColor(colorKey),
        modifier = modifier.size(size),
    )
}

/**
 * Compact glass pill badge distinguishing official SumerGram developers.
 */
@Composable
fun DeveloperBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tint = SGColors.SubtlePurple
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(0.75.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Rounded.Code,
            contentDescription = stringResource(R.string.developer_badge_label),
            tint = tint,
            modifier = Modifier.size(if (compact) 11.dp else 13.dp),
        )
        if (!compact) {
            Spacer(Modifier.width(3.dp))
            Text(
                text = stringResource(R.string.developer_badge_label),
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Displays a user's name cleanly paired with an optional styled verified badge and developer chip.
 */
@Composable
fun NameWithBadge(
    name: String,
    isVerified: Boolean,
    modifier: Modifier = Modifier,
    color: Color = SumerTheme.glass.textPrimary,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleSmall,
    badgeSize: Dp = 15.dp,
    verifiedStyle: String? = null,
    verifiedColorKey: String? = null,
    isDeveloper: Boolean = false,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (isVerified) {
            Spacer(Modifier.width(4.dp))
            VerifiedBadge(
                isVerified = true,
                size = badgeSize,
                style = verifiedStyle,
                colorKey = verifiedColorKey,
            )
        }
        if (isDeveloper) {
            Spacer(Modifier.width(5.dp))
            DeveloperBadge(compact = true)
        }
    }
}

/**
 * Frosted glass overlay masking spoiler posts until the user taps to reveal.
 */
@Composable
fun SpoilerMediaOverlay(
    isSpoiler: Boolean,
    revealed: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        Box(
            modifier = if (isSpoiler && !revealed) {
                Modifier.blur(26.dp)
            } else {
                Modifier
            }
        ) {
            content()
        }
        if (isSpoiler && !revealed) {
            val glass = SumerTheme.glass
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = if (glass.isDark) 0.56f else 0.48f))
                    .clickable(onClick = onReveal)
                    .testTag("spoiler_reveal_overlay"),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.VisibilityOff,
                        contentDescription = stringResource(R.string.spoiler_tap_to_reveal),
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.spoiler_badge_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.spoiler_tap_to_reveal),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

/**
 * Renders text with highlighted @mentions and #hashtags.
 */
@Composable
fun RichSocialText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = SumerTheme.glass.textPrimary,
    accentColor: Color = SumerTheme.glass.accentSecondary,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val annotated = remember(text, accentColor) {
        val pattern = Regex("([@#][\\p{L}0-9_]+)")
        buildAnnotatedString {
            var cursor = 0
            pattern.findAll(text).forEach { match ->
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
                    append(match.value)
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
    Text(text = annotated, style = style, color = color, modifier = modifier)
}

/**
 * Small glass pill badge used for announcements, maintenance mode, and statuses.
 */
@Composable
fun SGStatusPill(
    text: String,
    color: Color = SumerTheme.glass.accent,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.16f))
            .border(0.75.dp, color.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private tailrec fun Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Full-screen iOS 26 Liquid Glass Biometric / Device Credential App Lock overlay.
 * Uses Android platform BiometricPrompt (API 28+) with KeyguardManager fallback.
 */
@Composable
fun BiometricLockOverlay(
    onUnlocked: () -> Unit,
) {
    val glass = SumerTheme.glass
    val context = LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val titleText = stringResource(R.string.lock_prompt_title)
    val subtitleText = stringResource(R.string.lock_prompt_subtitle)
    val cancelText = stringResource(R.string.action_cancel)
    val unavailableText = stringResource(R.string.lock_no_hardware)

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            onUnlocked()
        } else {
            errorMessage = subtitleText
        }
    }

    fun triggerAuth() {
        errorMessage = null
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && context.findActivity() != null) {
            runCatching {
                val builder = BiometricPrompt.Builder(context)
                    .setTitle(titleText)
                    .setSubtitle(subtitleText)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    builder.setNegativeButton(cancelText, ContextCompat.getMainExecutor(context)) { _, _ -> }
                }
                val prompt = builder.build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onUnlocked()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            errorMessage = errString?.toString()
                        }

                        override fun onAuthenticationFailed() {
                            errorMessage = subtitleText
                        }
                    },
                )
            }.onFailure {
                val fallback = @Suppress("DEPRECATION") keyguard?.createConfirmDeviceCredentialIntent(titleText, subtitleText)
                if (fallback != null) credentialLauncher.launch(fallback) else errorMessage = unavailableText
            }
        } else {
            val fallback = @Suppress("DEPRECATION") keyguard?.createConfirmDeviceCredentialIntent(titleText, subtitleText)
            if (fallback != null) {
                credentialLauncher.launch(fallback)
            } else {
                // No screen lock configured on device: allow unlock with notice rather than locking out user forever.
                onUnlocked()
            }
        }
    }

    LaunchedEffect(Unit) { triggerAuth() }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(glass.accent.copy(alpha = 0.16f))
                    .border(1.dp, glassSpecularRim(glass), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = titleText,
                    tint = glass.accent,
                    modifier = Modifier.size(38.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = titleText,
                style = MaterialTheme.typography.headlineSmall,
                color = glass.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorMessage ?: subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (errorMessage != null) glass.warning else glass.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            GlassPrimaryButton(
                text = stringResource(R.string.lock_unlock_button),
                icon = Icons.Rounded.Fingerprint,
                onClick = { triggerAuth() },
                testTag = "biometric_unlock_button",
            )
        }
    }
}
