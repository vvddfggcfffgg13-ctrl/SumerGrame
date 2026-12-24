package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.ui.components.iosPressScale
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IceCyan
import com.example.ui.theme.MintOnline
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoseDestructive
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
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

    val statusText = when (session.phase) {
        CallPhase.OUTGOING_RINGING -> stringResource(R.string.call_calling)
        CallPhase.INCOMING_RINGING -> stringResource(R.string.call_incoming)
        CallPhase.CONNECTING -> stringResource(R.string.call_connecting)
        CallPhase.RECONNECTING -> stringResource(R.string.call_reconnecting)
        CallPhase.CONNECTED -> bidiLtr(
            String.format(
                Locale.US,
                "%02d:%02d",
                session.durationSeconds / 60,
                session.durationSeconds % 60,
            )
        )
        CallPhase.FAILED -> session.statusMessage ?: stringResource(R.string.call_failed)
        else -> stringResource(R.string.call_ended)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        // Atmospheric optical refraction aura for voice calls
        Canvas(modifier = Modifier.fillMaxSize()) {
            val accentColor = when (session.phase) {
                CallPhase.CONNECTED -> MintOnline
                CallPhase.FAILED -> RoseDestructive
                else -> ElectricBlue
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.34f),
                    radius = size.minDimension * 0.72f,
                ),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 0.5f, size.height * 0.34f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(IceCyan.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(size.width * 0.3f, size.height * 0.78f),
                    radius = size.minDimension * 0.58f,
                ),
                radius = size.minDimension * 0.58f,
                center = Offset(size.width * 0.3f, size.height * 0.78f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.call_voice_only),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(64.dp))

            LiquidAvatar(
                imageUrl = session.peerAvatarUrl,
                displayName = session.peerName.ifBlank { "S" },
                size = 116.dp,
            )

            Spacer(Modifier.height(24.dp))
            Text(
                text = session.peerName.ifBlank { "SumerGram User" },
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = when (session.phase) {
                    CallPhase.CONNECTED -> MintOnline
                    CallPhase.FAILED -> RoseDestructive
                    else -> Color.White.copy(alpha = 0.68f)
                },
            )

            Spacer(Modifier.weight(1f))

            if (session.phase == CallPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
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
                    modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallActionButton(
                        icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (session.isMuted) stringResource(R.string.call_unmute) else stringResource(R.string.call_mute),
                        bgColor = if (session.isMuted) Color.White else Color(0xFF1C1C1E),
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
                        bgColor = if (session.isSpeakerOn) ElectricBlue else Color(0xFF1C1C1E),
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .iosPressScale(pressed, 0.92f)
                .size(68.dp)
                .clip(CircleShape)
                .background(if (bgColor == Color(0xFF1C1C1E)) Color(0x8A26262E) else bgColor)
                .border(
                    width = 0.9.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.08f))
                    ),
                    shape = CircleShape,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.86f))
    }
}
