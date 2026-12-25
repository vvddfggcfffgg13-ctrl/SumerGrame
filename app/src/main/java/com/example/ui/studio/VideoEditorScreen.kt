package com.example.ui.studio

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.theme.SumerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

@Composable
fun VideoEditorScreen(
    sourceUri: Uri,
    initialDurationMs: Long,
    onBack: () -> Unit,
    onSaved: (aspectRatio: Float, muted: Boolean, trimStartMs: Long, trimEndMs: Long, overlayJson: String?) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val glass = SumerTheme.glass

    var durationMs by remember { mutableLongStateOf(initialDurationMs.coerceAtLeast(1000L)) }
    var trimRange by remember { mutableStateOf(0f..1f) }
    var muted by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var aspect by remember { mutableStateOf(AspectPreset.STORY) }
    var overlayText by remember { mutableStateOf("") }
    var overlayEmoji by remember { mutableStateOf("") }

    val exoPlayer = remember(sourceUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(sourceUri))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val d = exoPlayer.duration
                if (d > 0L) durationMs = d
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(muted) {
        exoPlayer.volume = if (muted) 0f else 1f
    }

    LaunchedEffect(playing, trimRange, durationMs) {
        val endMs = (trimRange.endInclusive * durationMs).toLong()
        val startMs = (trimRange.start * durationMs).toLong()
        while (isActive && playing) {
            if (exoPlayer.currentPosition >= endMs && endMs > startMs + 300L) {
                exoPlayer.seekTo(startMs)
            }
            delay(180L)
        }
    }

    val startMs = (trimRange.start * durationMs).toLong()
    val endMs = (trimRange.endInclusive * durationMs).toLong().coerceAtLeast(startMs + 500L)
    val trimmedSec = ((endMs - startMs) / 1000L).coerceAtLeast(1L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(com.example.ui.theme.ObsidianBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                }
                Text(
                    text = stringResource(R.string.studio_edit_video),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { muted = !muted }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (muted) "Unmute" else "Mute",
                        tint = Color.White,
                    )
                }
                IconButton(
                    onClick = { if (playing) exoPlayer.pause() else exoPlayer.play() },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Color.White,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val ratio = if (aspect.ratio > 0f) aspect.ratio else 4f / 5f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (overlayEmoji.isNotBlank()) {
                        Text(
                            text = overlayEmoji,
                            fontSize = 48.sp,
                            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                        )
                    }
                    if (overlayText.isNotBlank()) {
                        Text(
                            text = overlayText,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(16.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.studio_trim_range),
                        style = MaterialTheme.typography.labelLarge,
                        color = glass.textPrimary,
                    )
                    Text(
                        text = String.format(Locale.US, "%ds selected", trimmedSec),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.accent,
                    )
                }
                RangeSlider(
                    value = trimRange,
                    onValueChange = { r ->
                        trimRange = r
                        exoPlayer.seekTo((r.start * durationMs).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = glass.accent,
                        activeTrackColor = glass.accent,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AspectPreset.entries.filter { it != AspectPreset.FREE }.forEach { preset ->
                        val active = aspect == preset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) glass.accent else glass.glassFill)
                                .clickable { aspect = preset }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(preset.label, style = MaterialTheme.typography.labelMedium, color = if (active) Color.White else glass.textPrimary)
                        }
                    }
                    listOf("🔥", "✨", "🎵", "❤️", "📍").forEach { e ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (overlayEmoji == e) glass.accent.copy(0.25f) else glass.glassFill)
                                .clickable { overlayEmoji = if (overlayEmoji == e) "" else e }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) { Text(e, fontSize = 18.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                GlassTextField(
                    value = overlayText,
                    onValueChange = { overlayText = it.take(80) },
                    label = stringResource(R.string.studio_text_hint),
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                GlassPrimaryButton(
                    text = stringResource(R.string.action_save),
                    icon = Icons.Rounded.Check,
                    testTag = "studio_save_video_button",
                    onClick = {
                        val overlay = MediaStudioUtils.buildOverlayJson(overlayText, overlayEmoji, muted, startMs, endMs)
                        onSaved(aspect.ratio, muted, startMs, endMs, overlay)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
