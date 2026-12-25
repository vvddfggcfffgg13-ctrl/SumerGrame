package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.AdminRepository
import com.example.domain.AdminStats
import com.example.domain.AppConfig
import com.example.domain.AuditLogEntry
import com.example.domain.DiagnosticItem
import com.example.domain.DiagnosticStatus
import com.example.domain.MigrationFileType
import com.example.domain.MigrationPreview
import com.example.domain.MigrationReport
import com.example.domain.Profile
import com.example.domain.ReportItem
import com.example.domain.VERIFIED_BADGE_COLORS
import com.example.domain.VERIFIED_BADGE_STYLES
import com.example.domain.VerificationRequest
import com.example.domain.VerificationStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.IOSSettingsRow
import com.example.ui.components.IOSSwitch
import com.example.ui.components.LiquidAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.NameWithBadge
import com.example.ui.components.SGStatusPill
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.components.SumerTopHeader
import com.example.ui.theme.SGColors
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr
import com.example.ui.theme.tabular

/**
 * SumerGram Developer Admin Dashboard.
 * Strictly gated on backend-verified role == "developer" (UI & server RPCs).
 */
@Composable
fun AdminDashboardScreen(
    myProfile: Profile?,
    stats: AdminStats,
    users: List<Profile>,
    verifications: List<VerificationRequest>,
    reports: List<ReportItem>,
    auditLogs: List<AuditLogEntry>,
    appConfig: AppConfig,
    diagnostics: List<DiagnosticItem>,
    diagnosticsRunning: Boolean,
    loading: Boolean,
    statusMessage: String?,
    migrationPreview: MigrationPreview? = null,
    migrationReport: MigrationReport? = null,
    migrationRunning: Boolean = false,
    onRefresh: () -> Unit,
    onSearchUsers: (String) -> Unit,
    onToggleSuspend: (Profile) -> Unit,
    onToggleVerify: (Profile) -> Unit,
    onSetVerify: (Profile, Boolean, String, String) -> Unit = { p, _, _, _ -> onToggleVerify(p) },
    onReviewVerification: (VerificationRequest, String, String) -> Unit,
    onReviewVerificationStyled: ((VerificationRequest, String, String, String, String) -> Unit)? = null,
    onResolveReport: (ReportItem, String) -> Unit,
    onDeleteReportedTarget: (ReportItem) -> Unit,
    onSaveAppConfig: (AppConfig) -> Unit,
    onRunDiagnostics: () -> Unit,
    onInspectMigration: (String, String, Long) -> Unit = { _, _, _ -> },
    onRunMigration: (String, String, MigrationFileType, Long, Boolean) -> Unit = { _, _, _, _, _ -> },
    onClearMigration: () -> Unit = {},
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    // Hard client-side defense-in-depth guard (backend RPCs also enforce developer role).
    if (myProfile?.isDeveloper != true) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(Unit) { onRefresh() }

    val glass = SumerTheme.glass
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableIntStateOf(0) }
    var migrationContent by remember { mutableStateOf("") }
    var migrationSize by remember { mutableStateOf(0L) }
    var migrationName by remember { mutableStateOf("") }
    var migrationDryRun by remember { mutableStateOf(true) }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var resolvedName = "migration.sql"
        var resolvedSize = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) resolvedName = cursor.getString(nameIdx) ?: resolvedName
                    if (sizeIdx >= 0) resolvedSize = cursor.getLong(sizeIdx)
                }
            }
        }
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val maxRead = AdminRepository.MAX_MIGRATION_BYTES.toInt() + 1024
                val bytes = stream.readBytes().take(maxRead).toByteArray()
                resolvedSize = bytes.size.toLong()
                String(bytes, Charsets.UTF_8)
            }.orEmpty()
        }.getOrDefault("")
        migrationName = resolvedName
        migrationContent = text
        migrationSize = resolvedSize
        onInspectMigration(resolvedName, text, resolvedSize)
    }

    val tabs = listOf(
        stringResource(R.string.admin_tab_stats),
        stringResource(R.string.admin_tab_users),
        stringResource(R.string.admin_tab_verifications),
        stringResource(R.string.admin_tab_reports),
        stringResource(R.string.admin_tab_config),
        stringResource(R.string.settings_diagnostics),
        stringResource(R.string.admin_tab_migrations),
        stringResource(R.string.admin_tab_audit),
    )

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SumerTopHeader(
                title = stringResource(R.string.admin_dashboard_title),
                leading = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = glass.accent)
                    }
                },
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(tabs.size) { idx ->
                    val selected = activeTab == idx
                    FilterChip(
                        selected = selected,
                        onClick = { activeTab = idx },
                        label = { Text(tabs[idx], style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                            selectedLabelColor = glass.accent,
                            containerColor = glass.glassFill.copy(alpha = 0.72f),
                            labelColor = glass.textSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = glass.glassBorder,
                            selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                        ),
                        shape = CircleShape,
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    SGStatusPill(text = statusMessage, color = glass.accentSecondary)
                }
            }

            if (loading && activeTab != 4 && activeTab != 5 && activeTab != 6) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    SumerGlassSpinner(size = 30.dp)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    // Stats
                    0 -> {
                        item {
                            GlassCard(elevated = true) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = glass.accent, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(stringResource(R.string.admin_role_badge), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                        Text(bidiLtr("@${myProfile.username}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                    }
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatTile(stringResource(R.string.admin_stat_users), stats.totalUsers, glass.accent, Modifier.weight(1f))
                                StatTile(stringResource(R.string.admin_stat_posts), stats.totalPosts, glass.accentSecondary, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatTile(stringResource(R.string.admin_stat_stories), stats.totalStories, glass.online, Modifier.weight(1f))
                                StatTile(stringResource(R.string.admin_stat_messages), stats.totalMessages, glass.accent, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatTile(stringResource(R.string.admin_stat_verified), stats.verifiedUsers, SGColors.VerifiedBlue, Modifier.weight(1f))
                                StatTile(stringResource(R.string.admin_stat_suspended), stats.suspendedUsers, glass.destructive, Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatTile(stringResource(R.string.admin_stat_reports), stats.pendingReports, glass.warning, Modifier.weight(1f))
                                StatTile(stringResource(R.string.admin_stat_verifications), stats.pendingVerifications, SGColors.VerifiedBlue, Modifier.weight(1f))
                            }
                        }
                    }
                    // Users Management
                    1 -> {
                        item {
                            var userQuery by remember { mutableStateOf("") }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassTextField(
                                    value = userQuery,
                                    onValueChange = { userQuery = it; onSearchUsers(it) },
                                    label = stringResource(R.string.explore_search_hint),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        items(users, key = { it.id }) { user ->
                            var selectedStyle by remember(user.id, user.verifiedStyle) { mutableStateOf(user.verifiedStyle ?: "seal") }
                            var selectedColor by remember(user.id, user.verifiedColorKey) { mutableStateOf(user.verifiedColorKey ?: "blue") }
                            var showBadgePicker by remember(user.id) { mutableStateOf(false) }
                            GlassCard(contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LiquidAvatar(user.avatarUrl, user.resolvedFullName, size = 42.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        NameWithBadge(
                                            name = user.resolvedFullName,
                                            isVerified = user.isVerified,
                                            verifiedStyle = user.verifiedStyle,
                                            verifiedColorKey = user.verifiedColorKey,
                                            isDeveloper = user.isDeveloper,
                                            badgeSize = 14.dp,
                                        )
                                        Text(bidiLtr("@${user.username} · ${user.role.wireValue}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                        if (user.isSuspended) {
                                            SGStatusPill(stringResource(R.string.user_suspended_badge), color = glass.destructive)
                                        }
                                    }
                                    IconButton(onClick = { showBadgePicker = !showBadgePicker }, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            Icons.Rounded.Verified,
                                            contentDescription = "Configure badge",
                                            tint = if (user.isVerified) SGColors.verifiedColor(user.verifiedColorKey) else glass.textTertiary,
                                        )
                                    }
                                    if (!user.isDeveloper) {
                                        IconButton(onClick = { onToggleSuspend(user) }, modifier = Modifier.size(48.dp)) {
                                            Icon(
                                                Icons.Rounded.Block,
                                                contentDescription = "Toggle suspend",
                                                tint = if (user.isSuspended) glass.destructive else glass.textSecondary,
                                            )
                                        }
                                    }
                                }
                                if (showBadgePicker) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(stringResource(R.string.admin_badge_style), style = MaterialTheme.typography.labelSmall, color = glass.textSecondary)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(VERIFIED_BADGE_STYLES) { st ->
                                            val stActive = selectedStyle == st
                                            FilterChip(
                                                selected = stActive,
                                                onClick = { selectedStyle = st },
                                                label = { Text(st, style = MaterialTheme.typography.labelSmall) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = glass.accent.copy(alpha = 0.22f),
                                                    selectedLabelColor = glass.accent,
                                                    containerColor = glass.glassFill.copy(alpha = 0.72f),
                                                    labelColor = glass.textSecondary,
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = stActive,
                                                    borderColor = glass.glassBorder,
                                                    selectedBorderColor = glass.accent.copy(alpha = 0.55f),
                                                ),
                                                shape = CircleShape,
                                            )
                                        }
                                    }
                                    Text(stringResource(R.string.admin_badge_color), style = MaterialTheme.typography.labelSmall, color = glass.textSecondary)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(VERIFIED_BADGE_COLORS) { ck ->
                                            val ckActive = selectedColor == ck
                                            val ckColor = SGColors.verifiedColor(ck)
                                            FilterChip(
                                                selected = ckActive,
                                                onClick = { selectedColor = ck },
                                                label = { Text(ck, style = MaterialTheme.typography.labelSmall, color = ckColor) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ckColor.copy(alpha = 0.20f),
                                                    selectedLabelColor = ckColor,
                                                    containerColor = glass.glassFill.copy(alpha = 0.72f),
                                                    labelColor = ckColor,
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = ckActive,
                                                    borderColor = glass.glassBorder,
                                                    selectedBorderColor = ckColor.copy(alpha = 0.65f),
                                                ),
                                                shape = CircleShape,
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            onSetVerify(user, true, selectedStyle, selectedColor)
                                            showBadgePicker = false
                                        }) {
                                            Text(stringResource(R.string.admin_apply_badge), color = glass.accent)
                                        }
                                        if (user.isVerified) {
                                            TextButton(onClick = {
                                                onSetVerify(user, false, selectedStyle, selectedColor)
                                                showBadgePicker = false
                                            }) {
                                                Text(stringResource(R.string.admin_revoke), color = glass.destructive)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Verifications Queue
                    2 -> {
                        if (verifications.isEmpty()) {
                            item { Text(stringResource(R.string.admin_empty_queue), color = glass.textSecondary) }
                        } else {
                            items(verifications, key = { it.id }) { req ->
                                GlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.weight(1f)) {
                                            Text(req.profile?.displayName ?: req.userId.take(8), style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                            Text(bidiLtr("@${req.profile?.username ?: "user"} · ${req.category}"), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                        }
                                        SGStatusPill(
                                            text = req.status.wireValue.uppercase(),
                                            color = when (req.status) {
                                                VerificationStatus.APPROVED -> glass.online
                                                VerificationStatus.REJECTED, VerificationStatus.REVOKED -> glass.destructive
                                                else -> glass.warning
                                            },
                                        )
                                    }
                                    if (req.reason.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(req.reason, style = MaterialTheme.typography.bodySmall, color = glass.textPrimary)
                                    }
                                    if (!req.referenceUrl.isNullOrBlank()) {
                                        Text(bidiLtr(req.referenceUrl), style = MaterialTheme.typography.labelSmall, color = glass.accentSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { onReviewVerification(req, "approved", "Verified by developer") }) {
                                            Text(stringResource(R.string.admin_approve), color = glass.online)
                                        }
                                        TextButton(onClick = { onReviewVerification(req, "rejected", "Insufficient proof") }) {
                                            Text(stringResource(R.string.admin_reject), color = glass.destructive)
                                        }
                                        if (req.status == VerificationStatus.APPROVED) {
                                            TextButton(onClick = { onReviewVerification(req, "revoked", "Revoked by admin") }) {
                                                Text(stringResource(R.string.admin_revoke), color = glass.warning)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Reports & Moderation
                    3 -> {
                        if (reports.isEmpty()) {
                            item { Text(stringResource(R.string.admin_empty_queue), color = glass.textSecondary) }
                        } else {
                            items(reports, key = { it.id }) { report ->
                                GlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${report.targetType.uppercase()} · ${report.reason}", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary, modifier = Modifier.weight(1f))
                                        SGStatusPill(report.status.uppercase(), color = if (report.status == "pending") glass.warning else glass.online)
                                    }
                                    if (report.details.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(report.details, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (report.targetType.lowercase() in setOf("post", "story")) {
                                            TextButton(onClick = { onDeleteReportedTarget(report) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = glass.destructive, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.admin_remove_content), color = glass.destructive)
                                            }
                                        }
                                        TextButton(onClick = { onResolveReport(report, "dismissed") }) {
                                            Text(stringResource(R.string.admin_dismiss), color = glass.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // App Config
                    4 -> {
                        item {
                            var maintenance by remember(appConfig) { mutableStateOf(appConfig.maintenanceMode) }
                            var maintMsg by remember(appConfig) { mutableStateOf(appConfig.maintenanceMessage) }
                            var announcement by remember(appConfig) { mutableStateOf(appConfig.announcementBanner) }
                            var minVer by remember(appConfig) { mutableStateOf(appConfig.minAndroidVersion) }
                            var storiesOn by remember(appConfig) { mutableStateOf(appConfig.storiesEnabled) }
                            var callsOn by remember(appConfig) { mutableStateOf(appConfig.callsEnabled) }
                            var regsOn by remember(appConfig) { mutableStateOf(appConfig.registrationsEnabled) }

                            GlassCard {
                                ConfigSwitchRow(stringResource(R.string.admin_maintenance_mode), maintenance) { maintenance = it }
                                ConfigSwitchRow(stringResource(R.string.admin_stories_enabled), storiesOn) { storiesOn = it }
                                ConfigSwitchRow(stringResource(R.string.admin_calls_enabled), callsOn) { callsOn = it }
                                ConfigSwitchRow(stringResource(R.string.admin_registrations_enabled), regsOn) { regsOn = it }
                                Spacer(Modifier.height(10.dp))
                                GlassTextField(announcement, { announcement = it }, stringResource(R.string.admin_announcement_hint))
                                Spacer(Modifier.height(10.dp))
                                GlassTextField(maintMsg, { maintMsg = it }, stringResource(R.string.admin_maintenance_msg_hint))
                                Spacer(Modifier.height(10.dp))
                                GlassTextField(minVer, { minVer = it }, stringResource(R.string.admin_min_version_hint))
                                Spacer(Modifier.height(14.dp))
                                GlassPrimaryButton(
                                    text = stringResource(R.string.profile_save_changes),
                                    onClick = {
                                        onSaveAppConfig(
                                            AppConfig(
                                                maintenanceMode = maintenance,
                                                maintenanceMessage = maintMsg.trim(),
                                                minAndroidVersion = minVer.trim().ifBlank { "1.0" },
                                                announcementBanner = announcement.trim(),
                                                storiesEnabled = storiesOn,
                                                callsEnabled = callsOn,
                                                registrationsEnabled = regsOn,
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    // Live Diagnostics (developer-only)
                    5 -> {
                        item {
                            GlassCard {
                                Text(stringResource(R.string.settings_diagnostics), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(stringResource(R.string.diagnostics_subtitle), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                Spacer(Modifier.height(10.dp))
                                GlassPrimaryButton(
                                    text = stringResource(R.string.settings_run_checks),
                                    loading = diagnosticsRunning,
                                    onClick = onRunDiagnostics,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "admin_run_diagnostics",
                                )
                                if (diagnostics.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    diagnostics.forEach { item ->
                                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = when (item.status) {
                                                    DiagnosticStatus.PASS -> Icons.Rounded.CheckCircle
                                                    DiagnosticStatus.WARN -> Icons.Rounded.WarningAmber
                                                    DiagnosticStatus.FAIL -> Icons.Rounded.ErrorOutline
                                                },
                                                contentDescription = item.status.name,
                                                tint = when (item.status) {
                                                    DiagnosticStatus.PASS -> glass.online
                                                    DiagnosticStatus.WARN -> glass.warning
                                                    DiagnosticStatus.FAIL -> glass.destructive
                                                },
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("${item.category} · ${item.name}", style = MaterialTheme.typography.labelLarge, color = glass.textPrimary)
                                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Database Migration Center (Edge Function only)
                    6 -> {
                        item {
                            GlassCard(elevated = true) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = glass.accent, modifier = Modifier.size(26.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.admin_migration_title), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                        Text(stringResource(R.string.admin_migration_subtitle), style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                GlassPrimaryButton(
                                    text = stringResource(R.string.admin_migration_pick_file),
                                    icon = Icons.Rounded.UploadFile,
                                    onClick = {
                                        docPicker.launch(arrayOf("*/*"))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "admin_pick_migration_file",
                                )
                            }
                        }
                        if (migrationPreview != null) {
                            item {
                                GlassCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(migrationPreview.fileName, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        SGStatusPill(
                                            text = migrationPreview.fileType.label,
                                            color = if (migrationPreview.fileType == MigrationFileType.UNSUPPORTED) glass.destructive else glass.accent,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(migrationPreview.summary, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                    Text("${migrationPreview.sizeBytes} bytes · ${migrationPreview.lineCount} lines", style = MaterialTheme.typography.labelSmall.tabular(), color = glass.textTertiary)
                                    if (migrationPreview.detectedEntities.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = migrationPreview.detectedEntities.joinToString(", "),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = glass.accentSecondary,
                                        )
                                    }
                                    if (migrationPreview.hasDestructiveOps) {
                                        Spacer(Modifier.height(8.dp))
                                        SGStatusPill(stringResource(R.string.admin_migration_destructive_warn), color = glass.destructive)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    ConfigSwitchRow(
                                        label = stringResource(R.string.admin_migration_dry_run_toggle),
                                        checked = migrationDryRun,
                                        onChange = { migrationDryRun = it },
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassPrimaryButton(
                                            text = if (migrationDryRun) stringResource(R.string.admin_migration_run_dry) else stringResource(R.string.admin_migration_run),
                                            loading = migrationRunning,
                                            enabled = migrationPreview.fileType != MigrationFileType.UNSUPPORTED &&
                                                migrationPreview.sizeBytes <= AdminRepository.MAX_MIGRATION_BYTES &&
                                                (migrationDryRun || !migrationPreview.hasDestructiveOps),
                                            onClick = { onRunMigration(migrationName, migrationContent, migrationPreview.fileType, migrationSize, migrationDryRun) },
                                            modifier = Modifier.weight(1f),
                                            testTag = "admin_run_migration",
                                        )
                                        TextButton(onClick = {
                                            migrationContent = ""
                                            migrationName = ""
                                            migrationSize = 0L
                                            onClearMigration()
                                        }) {
                                            Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                        if (migrationReport != null) {
                            item {
                                GlassCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(stringResource(R.string.admin_migration_report_title), style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                        SGStatusPill(
                                            text = if (migrationReport.executed) "EXECUTED" else "NOT EXECUTED",
                                            color = if (migrationReport.executed) glass.online else glass.warning,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(migrationReport.message, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = migrationReport.rawJson,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = glass.textPrimary,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            clipboard.setText(AnnotatedString(migrationReport.rawJson))
                                        }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = glass.accent)
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.admin_migration_copy_report), color = glass.accent)
                                        }
                                        TextButton(onClick = {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/json"
                                                putExtra(Intent.EXTRA_TEXT, migrationReport.rawJson)
                                            }
                                            try {
                                                context.startActivity(Intent.createChooser(send, migrationReport.fileName))
                                            } catch (_: ActivityNotFoundException) {
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = glass.accentSecondary)
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.admin_migration_share_report), color = glass.accentSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Audit Logs
                    else -> {
                        if (auditLogs.isEmpty()) {
                            item { Text(stringResource(R.string.admin_empty_queue), color = glass.textSecondary) }
                        } else {
                            items(auditLogs, key = { it.id }) { entry ->
                                GlassCard(contentPadding = PaddingValues(12.dp)) {
                                    Text(entry.action, style = MaterialTheme.typography.labelLarge, color = glass.accentSecondary)
                                    if (!entry.targetType.isNullOrBlank()) {
                                        Text("${entry.targetType}: ${entry.targetId.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = glass.textPrimary)
                                    }
                                    if (entry.details.isNotBlank()) {
                                        Text(entry.details, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun StatTile(label: String, value: Int, tint: Color, modifier: Modifier = Modifier) {
    val glass = SumerTheme.glass
    GlassCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Text("$value", style = MaterialTheme.typography.headlineMedium.tabular(), fontWeight = FontWeight.Bold, color = tint)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = glass.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ConfigSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    IOSSettingsRow(
        title = label,
        trailing = {
            IOSSwitch(
                checked = checked,
                onCheckedChange = onChange,
                activeColor = SumerTheme.glass.accent,
            )
        },
    )
}
