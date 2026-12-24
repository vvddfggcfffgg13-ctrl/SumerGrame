package com.example.ui.studio

import android.content.Context
import android.graphics.ColorMatrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.util.Locale

enum class StudioMode(val allowMultiple: Boolean, val allowVideo: Boolean) {
    POST(allowMultiple = true, allowVideo = true),
    STORY(allowMultiple = false, allowVideo = true),
    CHAT_MESSAGE(allowMultiple = true, allowVideo = true),
    AVATAR(allowMultiple = false, allowVideo = false),
    COVER(allowMultiple = false, allowVideo = false),
}

enum class StudioFilter(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("Mono"),
    FADE("Fade"),
    NOIR("Noir"),
    FILM("Film"),
}

enum class AspectPreset(val label: String, val ratio: Float) {
    FREE("Free", 0f),
    SQUARE("1:1", 1f),
    PORTRAIT("4:5", 4f / 5f),
    LANDSCAPE("16:9", 16f / 9f),
    STORY("9:16", 9f / 16f),
}

data class StudioMediaItem(
    val id: String,
    val originalUri: Uri,
    val editedUri: Uri? = null,
    val isVideo: Boolean,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val aspectRatio: Float = 0f,
    val isEdited: Boolean = false,
    val muted: Boolean = false,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val overlayJson: String? = null,
) {
    val activeUri: Uri
        get() = editedUri ?: originalUri

    fun formattedSize(): String {
        if (sizeBytes <= 0L) return ""
        val kb = sizeBytes / 1024.0
        return if (kb < 1024.0) String.format(Locale.US, "%.0f KB", kb)
        else String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    fun formattedDuration(): String {
        if (durationMs <= 0L) return ""
        val sec = (durationMs / 1000L).toInt()
        return String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)
    }
}

data class StudioResult(
    val items: List<StudioMediaItem>,
    val primaryAspectRatio: Float,
)

object MediaStudioUtils {
    fun buildColorMatrix(
        filter: StudioFilter,
        brightness: Float,
        contrast: Float,
        saturation: Float,
    ): ColorMatrix {
        val matrix = ColorMatrix()
        // Preset matrix first
        val preset = ColorMatrix()
        when (filter) {
            StudioFilter.ORIGINAL -> Unit
            StudioFilter.VIVID -> {
                preset.setSaturation(1.42f)
                val boost = floatArrayOf(
                    1.08f, 0f, 0f, 0f, 6f,
                    0f, 1.06f, 0f, 0f, 4f,
                    0f, 0f, 1.08f, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f,
                )
                preset.postConcat(ColorMatrix(boost))
            }
            StudioFilter.WARM -> preset.set(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 12f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            StudioFilter.COOL -> preset.set(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -6f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.16f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            StudioFilter.MONO -> preset.setSaturation(0f)
            StudioFilter.FADE -> preset.set(
                floatArrayOf(
                    0.92f, 0f, 0f, 0f, 20f,
                    0f, 0.92f, 0f, 0f, 18f,
                    0f, 0f, 0.95f, 0f, 24f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            StudioFilter.NOIR -> {
                preset.setSaturation(0f)
                val noir = floatArrayOf(
                    1.32f, 0f, 0f, 0f, -32f,
                    0f, 1.32f, 0f, 0f, -32f,
                    0f, 0f, 1.32f, 0f, -32f,
                    0f, 0f, 0f, 1f, 0f,
                )
                preset.postConcat(ColorMatrix(noir))
            }
            StudioFilter.FILM -> {
                preset.setSaturation(0.84f)
                val film = floatArrayOf(
                    1.06f, 0.04f, 0f, 0f, 8f,
                    0f, 1.03f, 0.02f, 0f, 6f,
                    0f, 0f, 0.92f, 0f, 12f,
                    0f, 0f, 0f, 1f, 0f,
                )
                preset.postConcat(ColorMatrix(film))
            }
        }
        matrix.postConcat(preset)

        // Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(saturation.coerceIn(0f, 2f)) }
        matrix.postConcat(satMatrix)

        // Contrast & Brightness
        val c = contrast.coerceIn(0.5f, 1.8f)
        val t = (1f - c) * 128f
        val b = (brightness.coerceIn(-1f, 1f)) * 90f
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t + b,
                    0f, c, 0f, 0f, t + b,
                    0f, 0f, c, 0f, t + b,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        return matrix
    }

    fun inspectUri(context: Context, uri: Uri): StudioMediaItem {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val isVideo = mime.startsWith("video/") || uri.toString().lowercase().let {
            it.endsWith(".mp4") || it.endsWith(".mov") || it.endsWith(".webm")
        }
        var size = 0L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) size = cursor.getLong(idx)
                }
            }
        }
        var durationMs = 0L
        var ratio = 0f
        if (isVideo) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 0f
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 0f
                if (w > 0f && h > 0f) ratio = w / h
                retriever.release()
            }
        }
        return StudioMediaItem(
            id = "${System.nanoTime()}_${uri.hashCode()}",
            originalUri = uri,
            isVideo = isVideo,
            mimeType = mime.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" },
            sizeBytes = size,
            durationMs = durationMs,
            aspectRatio = ratio,
            trimEndMs = durationMs,
        )
    }

    fun buildOverlayJson(text: String, emoji: String, muted: Boolean, trimStartMs: Long, trimEndMs: Long): String? {
        if (text.isBlank() && emoji.isBlank() && !muted && trimStartMs == 0L) return null
        return JSONObject()
            .put("text", text.trim())
            .put("emoji", emoji)
            .put("muted", muted)
            .put("trim_start_ms", trimStartMs)
            .put("trim_end_ms", trimEndMs)
            .toString()
    }
}
