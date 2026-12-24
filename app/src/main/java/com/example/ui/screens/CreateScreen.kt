package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SumerTopHeader
import com.example.ui.theme.SumerTheme

@Composable
fun CreateScreen(
    isPublishing: Boolean,
    uploadProgress: Int?,
    initialTab: Int = 0,
    onPublishPost: (String, Uri?, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onPublishStory: (Uri, Boolean, String, (Boolean, String?) -> Unit) -> Unit,
    onCreateChannel: (String, String, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onSuccessNavigateHome: () -> Unit,
    contentBottomPadding: Dp = 100.dp,
) {
    val glass = SumerTheme.glass
    val context = LocalContext.current
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var caption by remember { mutableStateOf("") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedIsVideo by remember { mutableStateOf(false) }

    var channelName by remember { mutableStateOf("") }
    var channelDesc by remember { mutableStateOf("") }
    var channelPrivate by remember { mutableStateOf(false) }

    val postSuccessMsg = stringResource(R.string.create_success_post)
    val storySuccessMsg = stringResource(R.string.create_success_story)
    val channelSuccessMsg = stringResource(R.string.create_success_channel)

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            val mime = context.contentResolver.getType(uri).orEmpty()
            selectedIsVideo = mime.startsWith("video/")
        }
    }

    val tabs = listOf(
        stringResource(R.string.create_tab_post),
        stringResource(R.string.create_tab_story),
        stringResource(R.string.create_tab_channel),
    )

    Column(modifier = Modifier.fillMaxSize().background(glass.canvas)) {
        SumerTopHeader(title = stringResource(R.string.create_title))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = contentBottomPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(glass.glassFill)
                    .padding(4.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val active = tab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) glass.accent else Color.Transparent)
                            .clickable { tab = idx }
                            .testTag("create_tab_$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color.White else glass.textSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            GlassCard(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                shape = RoundedCornerShape(24.dp),
            ) {
                if (tab == 2) {
                    // Create Channel Form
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
                        value = channelDesc,
                        onValueChange = { channelDesc = it },
                        label = stringResource(R.string.create_channel_desc),
                        singleLine = false,
                        maxLines = 4,
                        testTag = "create_channel_desc",
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.create_channel_private),
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = channelPrivate,
                            onCheckedChange = { channelPrivate = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = glass.accent),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    GlassPrimaryButton(
                        text = stringResource(R.string.create_channel_cta),
                        enabled = channelName.trim().length >= 2,
                        loading = isPublishing,
                        onClick = {
                            onCreateChannel(channelName, channelDesc, channelPrivate) { ok, err ->
                                if (ok) {
                                    channelName = ""
                                    channelDesc = ""
                                    onShowMessage(channelSuccessMsg)
                                    onSuccessNavigateHome()
                                } else {
                                    onShowMessage(err ?: "Failed to create channel.")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "create_channel_submit",
                    )
                } else {
                    // Post or Story Form
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (tab == 1) 4f / 5f else 16f / 10f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(glass.canvas.copy(alpha = 0.65f))
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                            .testTag("create_pick_media"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selectedUri != null) {
                            AsyncImage(
                                model = selectedUri,
                                contentDescription = "Selected media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (selectedIsVideo) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(30.dp))
                                }
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = glass.accent,
                                    modifier = Modifier.size(36.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.create_pick_media),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = glass.textSecondary,
                                )
                            }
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
                        Text(
                            text = stringResource(R.string.create_uploading, uploadProgress),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.accentSecondary,
                        )
                        Spacer(Modifier.height(4.dp))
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
                        enabled = if (tab == 0) (caption.isNotBlank() || selectedUri != null) else (selectedUri != null),
                        onClick = {
                            if (tab == 0) {
                                onPublishPost(caption, selectedUri, selectedIsVideo) { ok, err ->
                                    if (ok) {
                                        caption = ""
                                        selectedUri = null
                                        onShowMessage(postSuccessMsg)
                                        onSuccessNavigateHome()
                                    } else {
                                        onShowMessage(err ?: "Failed to publish post.")
                                    }
                                }
                            } else {
                                val uri = selectedUri ?: return@GlassPrimaryButton
                                onPublishStory(uri, selectedIsVideo, caption) { ok, err ->
                                    if (ok) {
                                        caption = ""
                                        selectedUri = null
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
