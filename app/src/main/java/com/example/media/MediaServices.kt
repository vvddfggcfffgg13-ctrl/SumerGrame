package com.example.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.ui.theme.SumerTheme
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

// ── Android Notification Channels Helper ────────────────────────────────────

object NotificationHelper {
    const val CHANNEL_MESSAGES = "sg_messages"
    const val CHANNEL_CALLS = "sg_calls"
    const val CHANNEL_SOCIAL = "sg_social"
    const val CHANNEL_SYSTEM = "sg_system"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Direct messages and channel updates"
            },
            NotificationChannel(CHANNEL_CALLS, "Voice & Video Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming voice and video calls"
            },
            NotificationChannel(CHANNEL_SOCIAL, "Social Activity", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Likes, comments, mentions, and new followers"
            },
            NotificationChannel(CHANNEL_SYSTEM, "System & Verification", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Announcements and verification updates"
            },
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }
}

// ── Cache Storage Helper ────────────────────────────────────────────────────

object CacheStorageHelper {
    fun cacheSizeBytes(context: Context): Long {
        val dir = context.cacheDir ?: return 0L
        return dirSize(dir)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun clearCache(context: Context): Long {
        val dir = context.cacheDir ?: return 0L
        dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        return cacheSizeBytes(context)
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}

// ── Voice Note Recorder (AAC / M4A) ─────────────────────────────────────────

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    fun startRecording(): File? = runCatching {
        stopAndDiscard()
        val file = File(context.cacheDir, "sumergram_voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioEncodingBitRate(96_000)
        mr.setAudioSamplingRate(44_100)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        outputFile = file
        startedAtMs = System.currentTimeMillis()
        file
    }.getOrNull()

    fun pollAmplitude(): Float {
        val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        val norm = (raw / 32767f).coerceIn(0.05f, 1f)
        _amplitude.value = norm
        return norm
    }

    fun stopAndReturn(): Pair<File, Int>? {
        val file = outputFile ?: return null
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
        _amplitude.value = 0f
        return if (file.exists() && file.length() > 0L) file to durationSec else null
    }

    fun stopAndDiscard() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile?.delete()
        outputFile = null
        _amplitude.value = 0f
    }
}

// ── LiveKit Voice & Video Call Manager ──────────────────────────────────────

class LiveKitVoiceManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var room: Room? = null
    private var eventsJob: Job? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _reconnecting = MutableStateFlow(false)
    val reconnecting: StateFlow<Boolean> = _reconnecting.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    val currentRoom: Room?
        get() = room

    suspend fun connectAudioRoom(url: String, token: String): Result<Unit> =
        connectRoom(url, token, enableVideo = false)

    suspend fun connectRoom(url: String, token: String, enableVideo: Boolean): Result<Unit> = runCatching {
        disconnect()
        _error.value = null
        val newRoom = LiveKit.create(appContext = context)
        room = newRoom
        eventsJob = scope.launch {
            newRoom.events.collect { event ->
                when (event) {
                    is RoomEvent.Connected -> {
                        _connected.value = true
                        _reconnecting.value = false
                        refreshVideoTracks(newRoom)
                    }
                    is RoomEvent.Reconnecting -> _reconnecting.value = true
                    is RoomEvent.Reconnected -> _reconnecting.value = false
                    is RoomEvent.TrackSubscribed,
                    is RoomEvent.TrackUnsubscribed,
                    is RoomEvent.TrackPublished,
                    is RoomEvent.TrackUnpublished -> refreshVideoTracks(newRoom)
                    is RoomEvent.Disconnected -> {
                        _connected.value = false
                        _reconnecting.value = false
                        _localVideoTrack.value = null
                        _remoteVideoTrack.value = null
                    }
                    is RoomEvent.FailedToConnect -> {
                        _error.value = event.error.message ?: "Call connection failed"
                        _connected.value = false
                    }
                    else -> Unit
                }
            }
        }
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        newRoom.connect(url = url, token = token)
        newRoom.localParticipant.setMicrophoneEnabled(true)
        newRoom.localParticipant.setCameraEnabled(enableVideo)
        setSpeakerEnabled(enableVideo)
        refreshVideoTracks(newRoom)
        _connected.value = true
    }.onFailure {
        val msg = it.message ?: "Unable to connect to LiveKit room."
        disconnect()
        _error.value = msg
    }

    private fun refreshVideoTracks(activeRoom: Room) {
        _localVideoTrack.value = activeRoom.localParticipant
            .getTrackPublication(Track.Source.CAMERA)?.track as? VideoTrack
        _remoteVideoTrack.value = activeRoom.remoteParticipants.values
            .firstNotNullOfOrNull { p -> p.getTrackPublication(Track.Source.CAMERA)?.track as? VideoTrack }
    }

    suspend fun setMuted(muted: Boolean) {
        runCatching { room?.localParticipant?.setMicrophoneEnabled(!muted) }
    }

    suspend fun setCameraEnabled(enabled: Boolean) {
        runCatching {
            room?.localParticipant?.setCameraEnabled(enabled)
            room?.let(::refreshVideoTracks)
        }
    }

    fun switchCamera() {
        runCatching {
            val localTrack = room?.localParticipant
                ?.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack
            localTrack?.switchCamera()
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        runCatching {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = enabled
        }
    }

    fun disconnect() {
        eventsJob?.cancel()
        eventsJob = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        runCatching { room?.disconnect() }
        runCatching { room?.release() }
        room = null
        runCatching {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
        _connected.value = false
        _reconnecting.value = false
    }
}

@Composable
fun LiveKitVideoRendererView(
    room: Room?,
    videoTrack: VideoTrack?,
    mirror: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (room == null || videoTrack == null) {
        Box(modifier = modifier.background(Color(0xFF101014)))
        return
    }
    AndroidView(
        factory = { ctx ->
            TextureViewRenderer(ctx).apply {
                room.initVideoRenderer(this)
                setMirror(mirror)
            }
        },
        update = { renderer ->
            renderer.setMirror(mirror)
            runCatching { videoTrack.addRenderer(renderer) }
        },
        onRelease = { renderer ->
            runCatching { videoTrack.removeRenderer(renderer) }
            runCatching { renderer.release() }
        },
        modifier = modifier,
    )
}

// ── Media3 Video Player Composable ──────────────────────────────────────────

@Composable
fun Media3VideoPlayer(
    videoUrl: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    looping: Boolean = true,
    aspectRatio: Float = 4f / 5f,
    paused: Boolean = false,
    externalMuted: Boolean? = null,
    showMuteButton: Boolean = true,
    onBufferingChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    var muted by remember { mutableStateOf(true) }
    val effectiveMuted = externalMuted ?: muted

    val exoPlayer = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUrl))
            repeatMode = if (looping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (effectiveMuted) 0f else 1f
            playWhenReady = autoPlay && !paused
            prepare()
        }
    }

    var hasError by remember(videoUrl) { mutableStateOf(false) }

    LaunchedEffect(paused) {
        exoPlayer.playWhenReady = autoPlay && !paused
    }

    LaunchedEffect(effectiveMuted) {
        exoPlayer.volume = if (effectiveMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onBufferingChanged(playbackState == Player.STATE_BUFFERING)
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                hasError = true
                onBufferingChanged(false)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (aspectRatio > 0f) Modifier.aspectRatio(aspectRatio) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (hasError) {
            Text(
                text = "Video unavailable",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
            return@Box
        }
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
        if (showMuteButton && externalMuted == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(48.dp)
                    .clickable {
                        muted = !muted
                        exoPlayer.volume = if (muted) 0f else 1f
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (muted) "Unmute video" else "Mute video",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// ── Media3 Voice Message Player Bubble ──────────────────────────────────────

@Composable
fun VoiceMessagePlayer(
    audioUrl: String,
    durationSec: Int,
    onLightBubble: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val glass = SumerTheme.glass
    var isPlaying by remember { mutableStateOf(false) }
    var progressMs by remember { mutableIntStateOf(0) }
    val exoPlayer = remember(audioUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(audioUrl))
            prepare()
        }
    }

    var playError by remember(audioUrl) { mutableStateOf(false) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    exoPlayer.seekTo(0)
                    exoPlayer.pause()
                    progressMs = 0
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playError = true
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isActive && isPlaying) {
            progressMs = exoPlayer.currentPosition.toInt()
            delay(150L)
        }
    }

    val fg = if (onLightBubble) Color.White else glass.textPrimary
    val accent = if (onLightBubble) Color.White else glass.accent
    val bars = remember(audioUrl) { List(16) { idx -> 0.25f + ((idx * 37 + audioUrl.hashCode().coerceAtLeast(0)) % 75) / 100f } }
    val totalMs = (exoPlayer.duration.takeIf { it > 0 } ?: (durationSec * 1000L)).coerceAtLeast(1000L)
    val frac = (progressMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable {
                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (onLightBubble) 0.24f else 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Row(
            modifier = Modifier.height(28.dp),
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bars.forEachIndexed { i, h ->
                val active = (i.toFloat() / bars.size) <= frac
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((24.dp * h).coerceAtLeast(5.dp))
                        .clip(CircleShape)
                        .background(if (active) fg else fg.copy(alpha = 0.35f)),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        val sec = if (isPlaying) progressMs / 1000 else durationSec
        Text(
            text = if (playError) "!" else String.format(Locale.US, "%d:%02d", sec / 60, sec % 60),
            style = MaterialTheme.typography.labelSmall,
            color = fg.copy(alpha = 0.85f),
        )
    }
}
