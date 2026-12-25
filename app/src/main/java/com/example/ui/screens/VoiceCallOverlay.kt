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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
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
import com.example.media.LiveKitVideoRendererView
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.iosPressScale
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IceCyan
import com.example.ui.theme.MintOnline
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.RoseDestructive
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import io.livekit.android.room.Room
import io.livekit.android.room.track.VideoTrack
import java.util.Locale

@Composable
fun VoiceCallOverlay(
    session: VoiceCallSession,
    liveKitRoom: Room? = null,
    localVideoTrack: VideoTrack? = null,
    remoteVideoTrack: VideoTrack? = null,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit = {},
    onSwitchCamera: () -> Unit = {},
    onHangUp: () -> Unit,
) {
    BackHandler { onHangUp() }
    val glass = SumerTheme.glass
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) onAccept() else onDecline()
    }

    val statusText = when (session.phase) {
        CallPhase.OUTGOING_RINGING -> stringResource(R.string.call_calling)
        CallPhase.INCOMING_RINGING -> if (session.isVideoCall) stringResource(R.string.call_incoming_video) else stringResource(R.string.call_incoming)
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
        if (session.isVideoCall && remoteVideoTrack != null) {
            LiveKitVideoRendererView(
                room = liveKitRoom,
                videoTrack = remoteVideoTrack,
                mirror = false,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
        } else {
            // Atmospheric optical refraction aura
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
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (session.isVideoCall) stringResource(R.string.call_video_label) else stringResource(R.string.call_voice_only),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.72f),
            )

            if (!session.isVideoCall || remoteVideoTrack == null) {
                Spacer(Modifier.height(48.dp))
                LiquidAvatar(
                    imageUrl = session.peerAvatarUrl,
                    displayName = session.peerName.ifBlank { "S" },
                    size = 116.dp,
                )
                Spacer(Modifier.height(22.dp))
            } else {
                Spacer(Modifier.height(10.dp))
            }

            Text(
                text = session.peerName.ifBlank { "SumerGram User" },
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = when (session.phase) {
                    CallPhase.CONNECTED -> MintOnline
                    CallPhase.FAILED -> RoseDestructive
                    else -> Color.White.copy(alpha = 0.72f)
                },
            )

            Spacer(Modifier.weight(1f))

            // Local camera PiP for video calls
            if (session.isVideoCall && session.isCameraEnabled && localVideoTrack != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(bottom = 18.dp)
                        .width(106.dp)
                        .height(148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                        .background(Color.Black),
                ) {
                    LiveKitVideoRendererView(
                        room = liveKitRoom,
                        videoTrack = localVideoTrack,
                        mirror = session.isFrontCamera,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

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
                        icon = if (session.isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        label = stringResource(R.string.call_accept),
                        bgColor = MintOnline,
                        onClick = {
                            val needed = buildList {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                    add(Manifest.permission.RECORD_AUDIO)
                                }
                                if (session.isVideoCall && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                    add(Manifest.permission.CAMERA)
                                }
                            }
                            if (needed.isEmpty()) onAccept() else permLauncher.launch(needed.toTypedArray())
                        },
                        testTag = "call_accept_button",
                    )
                }
            } else {
                if (session.isVideoCall) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        CallActionButton(
                            icon = if (session.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (session.isCameraEnabled) stringResource(R.string.call_camera_on) else stringResource(R.string.call_camera_off),
                            bgColor = if (session.isCameraEnabled) glass.glassElevated.copy(alpha = 0.62f) else Color.White,
                            iconTint = if (session.isCameraEnabled) Color.White else glass.canvas,
                            onClick = onToggleCamera,
                            testTag = "call_camera_button",
                        )
                        CallActionButton(
                            icon = Icons.Rounded.Cameraswitch,
                            label = stringResource(R.string.call_flip_camera),
                            bgColor = glass.glassElevated.copy(alpha = 0.62f),
                            onClick = onSwitchCamera,
                            testTag = "call_flip_camera_button",
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 26.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallActionButton(
                        icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (session.isMuted) stringResource(R.string.call_unmute) else stringResource(R.string.call_mute),
                        bgColor = if (session.isMuted) Color.White else glass.glassElevated.copy(alpha = 0.62f),
                        iconTint = if (session.isMuted) glass.canvas else Color.White,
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
                        bgColor = if (session.isSpeakerOn) ElectricBlue else glass.glassElevated.copy(alpha = 0.62f),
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
                .size(64.dp)
                .clip(CircleShape)
                .background(bgColor)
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
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.86f))
    }
}
