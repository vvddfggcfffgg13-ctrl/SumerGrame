package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.CallPhase
import com.example.domain.VoiceCallSession
import com.example.ui.components.LiquidAvatar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MintOnline
import com.example.ui.theme.RoseDestructive
import java.util.Locale

@Composable
fun VoiceCallOverlay(
    session: VoiceCallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onHangUp: () -> Unit,
) {
    BackHandler { onHangUp() }
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onAccept() else onDecline()
    }

    val pulse = rememberInfiniteTransition(label = "call_pulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse_scale",
    )

    val statusText = when (session.phase) {
        CallPhase.OUTGOING_RINGING -> stringResource(R.string.call_calling)
        CallPhase.INCOMING_RINGING -> stringResource(R.string.call_incoming)
        CallPhase.CONNECTING -> stringResource(R.string.call_connecting)
        CallPhase.RECONNECTING -> stringResource(R.string.call_reconnecting)
        CallPhase.CONNECTED -> String.format(
            Locale.US,
            "%02d:%02d",
            session.durationSeconds / 60,
            session.durationSeconds % 60,
        )
        CallPhase.FAILED -> session.statusMessage ?: stringResource(R.string.call_failed)
        else -> stringResource(R.string.call_ended)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040914), Color(0xFF000000), Color(0xFF061529))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.call_voice_only),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.65f),
            )
            Spacer(Modifier.height(52.dp))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(if (session.phase == CallPhase.CONNECTED) 1.04f else pulse.value)
                        .clip(CircleShape)
                        .background(ElectricBlue.copy(alpha = 0.16f)),
                )
                LiquidAvatar(
                    imageUrl = session.peerAvatarUrl,
                    displayName = session.peerName.ifBlank { "S" },
                    size = 128.dp,
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = session.peerName.ifBlank { "SumerGram User" },
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = when (session.phase) {
                    CallPhase.CONNECTED -> MintOnline
                    CallPhase.FAILED -> RoseDestructive
                    else -> Color.White.copy(alpha = 0.72f)
                },
            )

            Spacer(Modifier.weight(1f))

            if (session.phase == CallPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    CallActionButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.call_decline),
                        bgColor = RoseDestructive,
                        onClick = onDecline,
                        testTag = "call_decline_button",
                    )
                    CallActionButton(
                        icon = Icons.Rounded.Call,
                        label = stringResource(R.string.call_accept),
                        bgColor = MintOnline,
                        onClick = {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (ok) onAccept() else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        testTag = "call_accept_button",
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallActionButton(
                        icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (session.isMuted) stringResource(R.string.call_unmute) else stringResource(R.string.call_mute),
                        bgColor = if (session.isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                        iconTint = if (session.isMuted) Color.Black else Color.White,
                        onClick = onToggleMute,
                        testTag = "call_mute_button",
                    )
                    CallActionButton(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(R.string.call_hang_up),
                        bgColor = RoseDestructive,
                        onClick = onHangUp,
                        testTag = "call_hangup_button",
                    )
                    CallActionButton(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = if (session.isSpeakerOn) stringResource(R.string.call_speaker) else stringResource(R.string.call_earpiece),
                        bgColor = if (session.isSpeakerOn) ElectricBlue else Color.White.copy(alpha = 0.16f),
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button",
                    )
                }
            }
        }
    }
}

@Composable
private fun CallActionButton(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(0.8.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
    }
}
