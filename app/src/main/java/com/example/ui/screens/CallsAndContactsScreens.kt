package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CallLogEntry
import com.example.domain.CallType
import com.example.domain.Conversation
import com.example.domain.Profile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.IOSHairlineDivider
import com.example.ui.components.IOSSearchBar
import com.example.ui.components.IOSSettingsGroup
import com.example.ui.components.IOSSettingsSectionHeader
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.components.SumerTopHeader
import com.example.ui.components.glassSpecularRim
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Formats an ISO-8601 timestamp into a compact Telegram-style clock/date label.
 */
fun formatCompactTimestamp(iso: String): String {
    if (iso.isBlank()) return ""
    val parsed = parseIsoTimestamp(iso) ?: return ""
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { time = parsed }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) {
        SimpleDateFormat("HH:mm", Locale.US).format(parsed)
    } else if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR)) {
        SimpleDateFormat("MMM d", Locale.US).format(parsed)
    } else {
        SimpleDateFormat("yy/MM/dd", Locale.US).format(parsed)
    }
}

private fun parseIsoTimestamp(iso: String): Date? {
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
    )
    for (p in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(p, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(iso)
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}

private fun formatCallDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) String.format(Locale.US, "%d:%02d", mins, secs) else "${secs}s"
}

/**
 * Telegram-style Contacts tab backed directly by live SocialViewModel explorePeople / searchExplore.
 * Provides quick online row, search, message, voice/video calls, follow toggle, and one-tap
 * access to the full Explore (posts/channels) and Home feed views.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    query: String,
    people: List<Profile>,
    loading: Boolean,
    myUserId: String?,
    blockedIds: Set<String> = emptySet(),
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenUserProfile: (Profile) -> Unit,
    onMessageUser: (Profile) -> Unit,
    onCallUser: (Profile) -> Unit,
    onVideoCallUser: (Profile) -> Unit,
    onToggleFollow: (Profile) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenExplore: () -> Unit,
    contentBottomPadding: Dp = 108.dp,
) {
    val glass = SumerTheme.glass

    LaunchedEffect(Unit) {
        if (people.isEmpty() && query.isBlank()) {
            onRefresh()
        }
    }

    val visiblePeople = remember(people, blockedIds, myUserId) {
        people.filterNot { it.id in blockedIds || it.isSuspended || it.id == myUserId }
    }
    val onlinePeople = remember(visiblePeople) {
        visiblePeople.filter { it.isOnline }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(
            title = stringResource(R.string.contacts_title),
            actions = {
                IconButton(
                    onClick = onOpenFeed,
                    modifier = Modifier.size(48.dp).testTag("contacts_open_feed_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DynamicFeed,
                        contentDescription = stringResource(R.string.nav_feed),
                        tint = glass.textPrimary,
                    )
                }
                IconButton(
                    onClick = onOpenExplore,
                    modifier = Modifier.size(48.dp).testTag("contacts_open_explore_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = stringResource(R.string.contacts_open_explore),
                        tint = glass.accent,
                    )
                }
            },
        )

        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            IOSSearchBar(
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.contacts_search_hint),
                testTag = "contacts_search_input",
            )
        }

        PullToRefreshBox(
            isRefreshing = loading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (loading && visiblePeople.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SumerGlassSpinner(size = 34.dp)
                }
            } else if (visiblePeople.isEmpty()) {
                LazyColumn(
                    contentPadding = PaddingValues(top = 24.dp, bottom = contentBottomPadding),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.PeopleOutline,
                            title = stringResource(R.string.contacts_empty_title),
                            body = stringResource(R.string.contacts_empty_body),
                            actionLabel = stringResource(R.string.contacts_open_explore),
                            onAction = onOpenExplore,
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = contentBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (onlinePeople.isNotEmpty() && query.isBlank()) {
                        item(key = "online_contacts") {
                            Column {
                                IOSSettingsSectionHeader(stringResource(R.string.contacts_online_section))
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(onlinePeople.take(15), key = { "online_${it.id}" }) { person ->
                                        Column(
                                            modifier = Modifier
                                                .width(68.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onMessageUser(person) }
                                                .padding(vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            LiquidAvatar(
                                                imageUrl = person.avatarUrl,
                                                displayName = person.resolvedFullName,
                                                size = 54.dp,
                                                showOnlineDot = true,
                                            )
                                            Spacer(Modifier.height(5.dp))
                                            Text(
                                                text = person.resolvedFullName.substringBefore(" "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = glass.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "all_contacts_group") {
                        Column {
                            IOSSettingsSectionHeader(stringResource(R.string.contacts_all_section))
                            IOSSettingsGroup(elevated = false) {
                                visiblePeople.forEachIndexed { idx, person ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenUserProfile(person) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LiquidAvatar(
                                            imageUrl = person.avatarUrl,
                                            displayName = person.resolvedFullName,
                                            size = 48.dp,
                                            showOnlineDot = person.isOnline,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            NameWithBadge(
                                                name = person.resolvedFullName,
                                                isVerified = person.isVerified,
                                                verifiedStyle = person.verifiedStyle,
                                                verifiedColorKey = person.verifiedColorKey,
                                                isDeveloper = person.isDeveloper,
                                                style = MaterialTheme.typography.titleSmall,
                                                badgeSize = 14.dp,
                                            )
                                            Text(
                                                text = if (person.isOnline) {
                                                    stringResource(R.string.chat_online)
                                                } else {
                                                    bidiLtr("@${person.username}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (person.isOnline) glass.online else glass.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onMessageUser(person) },
                                            modifier = Modifier.size(48.dp).testTag("contact_msg_${person.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                                contentDescription = stringResource(R.string.profile_message),
                                                tint = glass.accent,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onCallUser(person) },
                                            modifier = Modifier.size(48.dp).testTag("contact_call_${person.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Phone,
                                                contentDescription = stringResource(R.string.profile_call),
                                                tint = glass.online,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onVideoCallUser(person) },
                                            modifier = Modifier.size(48.dp).testTag("contact_video_${person.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Videocam,
                                                contentDescription = stringResource(R.string.profile_video_call),
                                                tint = glass.accentSecondary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    if (idx < visiblePeople.lastIndex) {
                                        IOSHairlineDivider(indented = true)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "contacts_explore_footer") {
                        GlassCard(
                            onClick = onOpenExplore,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(glass.accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.Explore, contentDescription = null, tint = glass.accent)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.contacts_open_explore),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = glass.textPrimary,
                                        )
                                        Text(
                                            text = "${stringResource(R.string.explore_tab_posts)} · ${stringResource(R.string.explore_tab_channels)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = glass.textSecondary,
                                        )
                                    }
                                }
                                GlassPrimaryButton(
                                    text = stringResource(R.string.nav_feed),
                                    onClick = onOpenFeed,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Telegram-style Calls tab backed directly by real callLogs and conversations peers
 * wired into LiveKit voice/video call initiation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    callLogs: List<CallLogEntry>,
    conversations: List<Conversation>,
    myUserId: String?,
    refreshing: Boolean = false,
    onRefresh: () -> Unit,
    onStartVoiceCall: (Profile) -> Unit,
    onStartVideoCall: (Profile) -> Unit,
    onOpenUserProfile: (Profile) -> Unit,
    contentBottomPadding: Dp = 108.dp,
) {
    val glass = SumerTheme.glass
    var filterTab by remember { mutableIntStateOf(0) } // 0 = All, 1 = Missed

    val filteredLogs = remember(callLogs, filterTab) {
        if (filterTab == 1) {
            callLogs.filter { it.status.equals("missed", ignoreCase = true) || it.status.equals("declined", ignoreCase = true) }
        } else {
            callLogs
        }
    }

    val quickPeers = remember(conversations) {
        conversations.mapNotNull { it.peer }.distinctBy { it.id }.take(12)
    }

    val statusMissed = stringResource(R.string.calls_status_missed)
    val statusEnded = stringResource(R.string.calls_status_ended)
    val statusDeclined = stringResource(R.string.calls_status_declined)
    val statusIncoming = stringResource(R.string.calls_status_incoming)
    val statusOutgoing = stringResource(R.string.calls_status_outgoing)

    Column(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        SumerTopHeader(title = stringResource(R.string.calls_title))

        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                stringResource(R.string.calls_filter_all),
                stringResource(R.string.calls_filter_missed),
            ).forEachIndexed { idx, label ->
                val active = filterTab == idx
                FilterChip(
                    selected = active,
                    onClick = { filterTab = idx },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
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
                    modifier = Modifier.testTag("calls_filter_$idx"),
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = contentBottomPadding),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (quickPeers.isNotEmpty()) {
                    item(key = "quick_call_strip") {
                        Column {
                            IOSSettingsSectionHeader(stringResource(R.string.calls_quick_section))
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(quickPeers, key = { "qc_${it.id}" }) { peer ->
                                    Column(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(glass.glassFill.copy(alpha = 0.68f))
                                            .border(0.7.dp, glassSpecularRim(glass, subtle = true), RoundedCornerShape(16.dp))
                                            .clickable { onStartVoiceCall(peer) }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        LiquidAvatar(
                                            imageUrl = peer.avatarUrl,
                                            displayName = peer.resolvedFullName,
                                            size = 46.dp,
                                            showOnlineDot = peer.isOnline,
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            text = peer.resolvedFullName.substringBefore(" "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = glass.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredLogs.isEmpty()) {
                    item(key = "calls_empty") {
                        EmptyStateView(
                            icon = Icons.Outlined.Phone,
                            title = stringResource(R.string.call_logs_empty),
                            body = stringResource(R.string.calls_empty_body),
                        )
                    }
                } else {
                    item(key = "calls_history_group") {
                        Column {
                            IOSSettingsSectionHeader(stringResource(R.string.calls_history_section))
                            IOSSettingsGroup {
                                filteredLogs.forEachIndexed { idx, log ->
                                    val isOutgoing = myUserId != null && log.callerId == myUserId
                                    val isMissed = log.status.equals("missed", ignoreCase = true)
                                    val isDeclined = log.status.equals("declined", ignoreCase = true)
                                    val statusText = when {
                                        isMissed -> statusMissed
                                        isDeclined -> statusDeclined
                                        isOutgoing -> statusOutgoing
                                        else -> statusIncoming
                                    }.ifBlank { statusEnded }
                                    val statusColor = when {
                                        isMissed || isDeclined -> glass.destructive
                                        else -> glass.textSecondary
                                    }
                                    val durationStr = formatCallDuration(log.durationSec)
                                    val timeStr = formatCompactTimestamp(log.startedAt)
                                    val directionIcon = when {
                                        isMissed || isDeclined -> Icons.AutoMirrored.Rounded.CallMissed
                                        isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                                        else -> Icons.AutoMirrored.Rounded.CallReceived
                                    }
                                    val subtitle = buildString {
                                        append(statusText)
                                        if (durationStr.isNotEmpty()) append(" · $durationStr")
                                        if (timeStr.isNotEmpty()) append(" · $timeStr")
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 64.dp)
                                            .clickable { log.peer?.let(onOpenUserProfile) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LiquidAvatar(
                                            imageUrl = log.peer?.avatarUrl,
                                            displayName = log.peer?.resolvedFullName ?: "C",
                                            size = 46.dp,
                                            showOnlineDot = log.peer?.isOnline == true,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            NameWithBadge(
                                                name = log.peer?.resolvedFullName ?: "User",
                                                isVerified = log.peer?.isVerified == true,
                                                verifiedStyle = log.peer?.verifiedStyle,
                                                verifiedColorKey = log.peer?.verifiedColorKey,
                                                isDeveloper = log.peer?.isDeveloper == true,
                                                color = if (isMissed || isDeclined) glass.destructive else glass.textPrimary,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                badgeSize = 14.dp,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = directionIcon,
                                                    contentDescription = null,
                                                    tint = statusColor,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                                    color = statusColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        log.peer?.let { peer ->
                                            IconButton(
                                                onClick = { onStartVoiceCall(peer) },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Phone,
                                                    contentDescription = stringResource(R.string.profile_call),
                                                    tint = glass.online,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartVideoCall(peer) },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Videocam,
                                                    contentDescription = stringResource(R.string.profile_video_call),
                                                    tint = glass.accent,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (idx < filteredLogs.lastIndex) {
                                        IOSHairlineDivider(indented = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
