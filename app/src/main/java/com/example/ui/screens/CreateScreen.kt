package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.StoryPrivacy
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.IOSSettingsGroup
import com.example.ui.components.IOSSettingsRow
import com.example.ui.components.IOSSwitch
import com.example.ui.components.SumerSegmentedControl
import com.example.ui.components.SumerTopHeader
import com.example.ui.components.glassSpecularRim
import com.example.ui.studio.MediaStudioScreen
import com.example.ui.studio.StudioMediaItem
import com.example.ui.studio.StudioMode
import com.example.ui.theme.SumerTheme

@Composable
fun CreateScreen(
    isPublishing: Boolean,
    uploadProgress: Int?,
    initialTab: Int = 0,
    defaultStoryPrivacy: StoryPrivacy = StoryPrivacy.PUBLIC,
    onPublishPostMulti: (String, List<Pair<Uri, Boolean>>, Float, String, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onPublishStory: (Uri, Boolean, String, StoryPrivacy, String?, Int, (Boolean, String?) -> Unit) -> Unit,
    onCreateChannel: (String, String, String, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onCancelUpload: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    onSuccessNavigateHome: () -> Unit,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var caption by remember { mutableStateOf("") }
    var selectedItems by remember { mutableStateOf<List<StudioMediaItem>>(emptyList()) }
    var primaryAspect by remember { mutableStateOf(0f) }
    var postVisibility by remember { mutableStateOf("public") }
    var postIsSpoiler by remember { mutableStateOf(false) }
    var storyPrivacy by remember(defaultStoryPrivacy) { mutableStateOf(defaultStoryPrivacy) }
    var showStudio by remember { mutableStateOf(false) }

    var channelName by remember { mutableStateOf("") }
    var channelUsername by remember { mutableStateOf("") }
    var channelDesc by remember { mutableStateOf("") }
    var channelPrivate by remember { mutableStateOf(false) }

    val postSuccessMsg = stringResource(R.string.create_success_post)
    val storySuccessMsg = stringResource(R.string.create_success_story)
    val channelSuccessMsg = stringResource(R.string.create_success_channel)

    if (showStudio) {
        MediaStudioScreen(
            mode = if (tab == 1) StudioMode.STORY else StudioMode.POST,
            onDismiss = { showStudio = false },
            onConfirm = { result ->
                selectedItems = result.items
                primaryAspect = result.primaryAspectRatio
                showStudio = false
            },
        )
        return
    }

    val tabs = listOf(
        stringResource(R.string.create_tab_post),
        stringResource(R.string.create_tab_story),
        stringResource(R.string.create_tab_channel),
    )

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(title = stringResource(R.string.create_title))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = contentBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SumerSegmentedControl(
                options = tabs,
                selectedIndex = tab,
                onSelect = {
                    tab = it
                    if (it == 1 && selectedItems.size > 1) {
                        selectedItems = selectedItems.take(1)
                    }
                },
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                testTagPrefix = "create_tab",
            )

            Spacer(Modifier.height(16.dp))

            GlassCard(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                if (tab == 2) {
                    Icon(
                        imageVector = Icons.Outlined.Campaign,
                        contentDescription = null,
                        tint = glass.accent,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        value = channelName,
                        onValueChange = { channelName = it },
                        label = stringResource(R.string.create_channel_name),
                        testTag = "create_channel_name",
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        value = channelUsername,
                        onValueChange = { channelUsername = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '@' } },
                        label = stringResource(R.string.create_channel_username),
                        testTag = "create_channel_username",
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        value = channelDesc,
                        onValueChange = { channelDesc = it },
                        label = stringResource(R.string.create_channel_desc),
                        singleLine = false,
                        maxLines = 4,
                        testTag = "create_channel_desc",
                    )
                    Spacer(Modifier.height(12.dp))
                    IOSSettingsGroup {
                        IOSSettingsRow(
                            title = stringResource(R.string.create_channel_private),
                            trailing = {
                                IOSSwitch(
                                    checked = channelPrivate,
                                    onCheckedChange = { channelPrivate = it },
                                    activeColor = glass.accent,
                                )
                            },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    GlassPrimaryButton(
                        text = stringResource(R.string.create_channel_cta),
                        enabled = channelName.trim().length >= 2,
                        loading = isPublishing,
                        shape = CircleShape,
                        onClick = {
                            onCreateChannel(channelName, channelUsername, channelDesc, channelPrivate) { ok, err ->
                                if (ok) {
                                    channelName = ""
                                    channelUsername = ""
                                    channelDesc = ""
                                    channelPrivate = false
                                    onShowMessage(channelSuccessMsg)
                                    onSuccessNavigateHome()
                                } else {
                                    val rawErr = err?.takeIf { it.isNotBlank() } ?: "Channel insert failed (no error returned from Supabase)."
                                    runCatching { android.util.Log.e("SumerGramChannel", "Snackbar raw error: $rawErr") }
                                    onShowMessage(rawErr)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "create_channel_submit",
                    )
                } else {
                    // Launch SumerGram Media Studio
                    val lead = selectedItems.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (tab == 1) 4f / 5f else 16f / 10f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(glass.canvas.copy(alpha = 0.65f))
                            .border(0.85.dp, glassSpecularRim(glass), RoundedCornerShape(18.dp))
                            .clickable { showStudio = true }
                            .testTag("create_pick_media"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lead != null) {
                            AsyncImage(
                                model = lead.activeUri,
                                contentDescription = "Selected media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (lead.isVideo) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                            }
                            if (selectedItems.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("+${selectedItems.size - 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(10.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.create_edit_in_studio),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = glass.accent,
                                    modifier = Modifier.size(38.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.studio_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = glass.textPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.create_pick_media),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary,
                                )
                            }
                        }
                    }

                    // Carousel thumbnail strip with remove button
                    if (selectedItems.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(selectedItems, key = { _, it -> it.id }) { idx, item ->
                                Box(modifier = Modifier.size(64.dp)) {
                                    AsyncImage(
                                        model = item.activeUri,
                                        contentDescription = "Item ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(0.75.dp, glass.glassBorder, RoundedCornerShape(12.dp)),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable { selectedItems = selectedItems.filterNot { it.id == item.id } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Story privacy selector
                    if (tab == 1) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.story_privacy_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = glass.textSecondary,
                        )
                        Spacer(Modifier.height(6.dp))
                        val privacyOptions = listOf(
                            StoryPrivacy.PUBLIC to stringResource(R.string.privacy_public),
                            StoryPrivacy.FOLLOWERS to stringResource(R.string.privacy_followers),
                            StoryPrivacy.SELECTED to stringResource(R.string.privacy_selected),
                            StoryPrivacy.HIDDEN to stringResource(R.string.privacy_hidden),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(privacyOptions) { _, (value, label) ->
                                val active = storyPrivacy == value
                                FilterChip(
                                    selected = active,
                                    onClick = { storyPrivacy = value },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = glass.accent.copy(alpha = 0.2f),
                                        selectedLabelColor = glass.accent,
                                    ),
                                    shape = CircleShape,
                                )
                            }
                        }
                    }

                    if (tab == 0) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.create_visibility_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = glass.textSecondary,
                        )
                        Spacer(Modifier.height(6.dp))
                        val visOptions = listOf(
                            "public" to stringResource(R.string.privacy_public),
                            "followers" to stringResource(R.string.privacy_followers),
                            "private" to stringResource(R.string.privacy_nobody),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(visOptions) { _, (value, label) ->
                                val active = postVisibility == value
                                FilterChip(
                                    selected = active,
                                    onClick = { postVisibility = value },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                                        selectedLabelColor = glass.accent,
                                        containerColor = glass.glassFill.copy(alpha = 0.72f),
                                        labelColor = glass.textSecondary,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = active,
                                        borderColor = glass.glassBorder,
                                        selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                                    ),
                                    shape = CircleShape,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        IOSSettingsGroup {
                            IOSSettingsRow(
                                title = stringResource(R.string.create_spoiler_toggle),
                                trailing = {
                                    IOSSwitch(
                                        checked = postIsSpoiler,
                                        onCheckedChange = { postIsSpoiler = it },
                                        activeColor = glass.accent,
                                    )
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    GlassTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = stringResource(R.string.create_caption_hint),
                        singleLine = false,
                        maxLines = 5,
                        testTag = "create_caption_input",
                    )

                    if (uploadProgress != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.create_uploading, uploadProgress),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.accentSecondary,
                            )
                            TextButton(onClick = onCancelUpload) {
                                Text(stringResource(R.string.action_cancel), color = glass.destructive)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (uploadProgress / 100f).coerceIn(0f, 1f) },
                            color = glass.accent,
                            trackColor = glass.glassBorder,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)),
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    GlassPrimaryButton(
                        text = if (tab == 0) stringResource(R.string.create_publish_post) else stringResource(R.string.create_publish_story),
                        loading = isPublishing,
                        enabled = if (tab == 0) (caption.isNotBlank() || selectedItems.isNotEmpty()) else (selectedItems.isNotEmpty()),
                        onClick = {
                            if (tab == 0) {
                                val pairs = selectedItems.map { it.activeUri to it.isVideo }
                                onPublishPostMulti(caption, pairs, primaryAspect, postVisibility, postIsSpoiler) { ok, err ->
                                    if (ok) {
                                        caption = ""
                                        selectedItems = emptyList()
                                        postIsSpoiler = false
                                        postVisibility = "public"
                                        onShowMessage(postSuccessMsg)
                                        onSuccessNavigateHome()
                                    } else {
                                        onShowMessage(err ?: "Failed to publish post.")
                                    }
                                }
                            } else {
                                val item = selectedItems.firstOrNull() ?: return@GlassPrimaryButton
                                val durationSec = if (item.isVideo) {
                                    ((item.trimEndMs - item.trimStartMs) / 1000L).toInt().coerceIn(3, 60)
                                } else 5
                                onPublishStory(
                                    item.activeUri,
                                    item.isVideo,
                                    caption,
                                    storyPrivacy,
                                    item.overlayJson,
                                    durationSec,
                                ) { ok, err ->
                                    if (ok) {
                                        caption = ""
                                        selectedItems = emptyList()
                                        onShowMessage(storySuccessMsg)
                                        onSuccessNavigateHome()
                                    } else {
                                        onShowMessage(err ?: "Failed to share story.")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "create_publish_button",
                    )
                }
            }
        }
    }
}
