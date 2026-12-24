package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.media.Media3VideoPlayer
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.glassSpecularRim
import com.example.ui.theme.SumerTheme

/**
 * Custom iOS 26 Liquid Glass SumerGram Media Studio.
 * Uses zero-permission Android Photo Picker (Play Policy compliant), supports multi-select & reorder,
 * metadata preview, and routes into ImageEditorScreen or VideoEditorScreen.
 */
@Composable
fun MediaStudioScreen(
    mode: StudioMode,
    onDismiss: () -> Unit,
    onConfirm: (StudioResult) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val glass = SumerTheme.glass
    val items = remember { mutableStateListOf<StudioMediaItem>() }
    var selectedIndex by remember { mutableIntStateOf(0) }
    var editingItem by remember { mutableStateOf<StudioMediaItem?>(null) }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Photos, 2 = Videos

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val item = MediaStudioUtils.inspectUri(context, uri)
            if (!mode.allowVideo && item.isVideo) return@rememberLauncherForActivityResult
            if (!mode.allowMultiple) items.clear()
            items.add(item)
            selectedIndex = items.lastIndex.coerceAtLeast(0)
        }
    }

    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        uris.forEach { uri ->
            val item = MediaStudioUtils.inspectUri(context, uri)
            if (!mode.allowVideo && item.isVideo) return@forEach
            if (items.size < 10) items.add(item)
        }
        if (items.isNotEmpty() && selectedIndex >= items.size) selectedIndex = items.lastIndex
    }

    // Inline editor routing
    val editing = editingItem
    if (editing != null) {
        if (editing.isVideo) {
            VideoEditorScreen(
                sourceUri = editing.originalUri,
                initialDurationMs = editing.durationMs,
                onBack = { editingItem = null },
                onSaved = { aspectRatio, muted, trimStart, trimEnd, overlayJson ->
                    val idx = items.indexOfFirst { it.id == editing.id }
                    if (idx >= 0) {
                        items[idx] = items[idx].copy(
                            aspectRatio = aspectRatio,
                            muted = muted,
                            trimStartMs = trimStart,
                            trimEndMs = trimEnd,
                            overlayJson = overlayJson,
                            isEdited = true,
                        )
                    }
                    editingItem = null
                },
            )
        } else {
            val defaultAspect = when (mode) {
                StudioMode.AVATAR -> AspectPreset.SQUARE
                StudioMode.COVER -> AspectPreset.LANDSCAPE
                StudioMode.STORY -> AspectPreset.STORY
                else -> AspectPreset.FREE
            }
            ImageEditorScreen(
                sourceUri = editing.originalUri,
                initialAspect = defaultAspect,
                onBack = { editingItem = null },
                onSaved = { editedUri, aspectRatio, overlayJson ->
                    val idx = items.indexOfFirst { it.id == editing.id }
                    if (idx >= 0) {
                        items[idx] = items[idx].copy(
                            editedUri = editedUri,
                            aspectRatio = aspectRatio,
                            overlayJson = overlayJson,
                            isEdited = true,
                        )
                    }
                    editingItem = null
                },
            )
        }
        return
    }

    val displayed = when (filterTab) {
        1 -> items.filter { !it.isVideo }
        2 -> items.filter { it.isVideo }
        else -> items.toList()
    }
    val active = items.getOrNull(selectedIndex) ?: displayed.firstOrNull()

    LiquidGlassBackdrop(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("studio_close_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close), tint = glass.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = glass.textPrimary,
                    )
                    Text(
                        text = when (mode) {
                            StudioMode.POST -> stringResource(R.string.studio_mode_post)
                            StudioMode.STORY -> stringResource(R.string.studio_mode_story)
                            StudioMode.CHAT_MESSAGE -> stringResource(R.string.studio_mode_chat)
                            StudioMode.AVATAR -> stringResource(R.string.studio_mode_avatar)
                            StudioMode.COVER -> stringResource(R.string.studio_mode_cover)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                    )
                }
                GlassPrimaryButton(
                    text = stringResource(R.string.action_done),
                    enabled = items.isNotEmpty(),
                    icon = Icons.Rounded.Check,
                    testTag = "studio_confirm_button",
                    onClick = {
                        onConfirm(
                            StudioResult(
                                items = items.toList(),
                                primaryAspectRatio = active?.aspectRatio ?: 0f,
                            )
                        )
                    },
                )
            }

            // Large preview
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (active == null) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        elevated = true,
                        contentPadding = PaddingValues(28.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(glass.accent.copy(alpha = 0.16f))
                                    .border(0.9.dp, glassSpecularRim(glass), RoundedCornerShape(22.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = glass.accent, modifier = Modifier.size(34.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.studio_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = glass.textPrimary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.studio_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                GlassPrimaryButton(
                                    text = stringResource(R.string.studio_pick_photos),
                                    icon = Icons.Rounded.PhotoLibrary,
                                    testTag = "studio_pick_photos_button",
                                    onClick = {
                                        if (mode.allowMultiple) {
                                            multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        } else {
                                            singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                if (mode.allowVideo) {
                                    GlassPrimaryButton(
                                        text = stringResource(R.string.studio_pick_video),
                                        icon = Icons.Rounded.Videocam,
                                        containerColor = glass.surfaceMuted,
                                        contentColor = glass.textPrimary,
                                        testTag = "studio_pick_video_button",
                                        onClick = {
                                            singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.Black)
                                .border(0.9.dp, glassSpecularRim(glass), RoundedCornerShape(24.dp)),
                        ) {
                            if (active.isVideo) {
                                Media3VideoPlayer(
                                    videoUrl = active.activeUri.toString(),
                                    aspectRatio = 0f,
                                    externalMuted = active.muted,
                                    showMuteButton = true,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                AsyncImage(
                                    model = active.activeUri,
                                    contentDescription = "Selected media preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            // Edit pill
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .border(0.8.dp, Color.White.copy(0.28f), CircleShape)
                                    .clickable { editingItem = active }
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                                    .testTag("studio_open_editor_button"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (active.isVideo) stringResource(R.string.studio_edit_video) else stringResource(R.string.studio_edit_photo),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                )
                            }

                            // Edited badge
                            if (active.isEdited) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(12.dp)
                                        .clip(CircleShape)
                                        .background(glass.accent)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(stringResource(R.string.studio_edited_badge), style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        // Metadata & reorder bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = listOfNotNull(
                                    active.mimeType.substringAfter("/").uppercase(),
                                    active.formattedSize().takeIf { it.isNotBlank() },
                                    active.formattedDuration().takeIf { it.isNotBlank() },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (items.size > 1) {
                                    IconButton(
                                        onClick = {
                                            if (selectedIndex > 0) {
                                                val moved = items.removeAt(selectedIndex)
                                                items.add(selectedIndex - 1, moved)
                                                selectedIndex--
                                            }
                                        },
                                        enabled = selectedIndex > 0,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Move left", tint = glass.textPrimary)
                                    }
                                    IconButton(
                                        onClick = {
                                            if (selectedIndex < items.lastIndex) {
                                                val moved = items.removeAt(selectedIndex)
                                                items.add(selectedIndex + 1, moved)
                                                selectedIndex++
                                            }
                                        },
                                        enabled = selectedIndex < items.lastIndex,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Move right", tint = glass.textPrimary)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val idx = items.indexOfFirst { it.id == active.id }
                                        if (idx >= 0) {
                                            items.removeAt(idx)
                                            selectedIndex = (idx - 1).coerceAtLeast(0)
                                        }
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove item", tint = glass.destructive)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom strip for filter + carousel thumbnails + add more
            if (items.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    if (mode.allowVideo && items.size > 1) {
                        SumerSegmentedControl(
                            options = listOf("All (${items.size})", "Photos", "Videos"),
                            selectedIndex = filterTab,
                            onSelect = { filterTab = it },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
                            val isSelected = idx == selectedIndex
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (isSelected) 2.2.dp else 0.75.dp,
                                        color = if (isSelected) glass.accent else glass.glassBorder,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable { selectedIndex = idx },
                            ) {
                                AsyncImage(
                                    model = item.activeUri,
                                    contentDescription = "Selected item ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) glass.accent else Color.Black.copy(0.6f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                        if (mode.allowMultiple && items.size < 10) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(glass.glassFill)
                                        .border(0.9.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(14.dp))
                                        .clickable {
                                            multiPicker.launch(
                                                PickVisualMediaRequest(
                                                    if (mode.allowVideo) ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                                    else ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Add more media", tint = glass.accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
