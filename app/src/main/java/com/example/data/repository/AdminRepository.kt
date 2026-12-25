package com.example.data.repository

import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.optAnyInt
import com.example.data.remote.optAnyString
import com.example.data.remote.optNullableString
import com.example.domain.AdminStats
import com.example.domain.AppConfig
import com.example.domain.AppResult
import com.example.domain.AuditLogEntry
import com.example.domain.MigrationFileType
import com.example.domain.MigrationPreview
import com.example.domain.MigrationReport
import com.example.domain.Profile
import com.example.domain.ReportItem
import com.example.domain.VerificationRequest
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Developer-only administrative repository.
 * Every privileged operation executes strictly via Supabase RLS, SECURITY DEFINER RPCs,
 * or Edge Functions verifying developer privileges server-side. No service_role or raw SQL
 * execution exists on the Android client.
 */
class AdminRepository(
    private val http: SupabaseHttpClient,
    private val profiles: AuthProfileRepository,
) {
    suspend fun fetchStats(): AppResult<AdminStats> =
        when (val res = http.restRpcObject("admin_get_stats")) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val o = res.data
                AppResult.Success(
                    AdminStats(
                        totalUsers = o.optAnyInt("total_users"),
                        totalPosts = o.optAnyInt("total_posts"),
                        totalStories = o.optAnyInt("total_stories"),
                        totalMessages = o.optAnyInt("total_messages"),
                        verifiedUsers = o.optAnyInt("verified_users"),
                        suspendedUsers = o.optAnyInt("suspended_users"),
                        pendingReports = o.optAnyInt("pending_reports"),
                        pendingVerifications = o.optAnyInt("pending_verifications"),
                    )
                )
            }
        }

    suspend fun searchUsers(query: String): AppResult<List<Profile>> =
        profiles.searchProfiles(query, limit = 50, includeSuspended = true)

    suspend fun setUserSuspension(targetUserId: String, suspended: Boolean, reason: String = ""): AppResult<Unit> {
        val params = JSONObject()
            .put("p_target_user_id", targetUserId)
            .put("p_suspended", suspended)
            .put("p_reason", reason.trim())
        return when (val r = http.restRpcRaw("admin_set_user_suspension", params)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun setUserVerificationDirect(
        targetUserId: String,
        approve: Boolean,
        style: String = "seal",
        colorKey: String = "blue",
        note: String = "",
    ): AppResult<Profile> {
        val me = profiles.currentUserId ?: return AppResult.Error("Not signed in", 401)
        val patch = JSONObject()
            .put("is_verified", approve)
            .put("verified_at", if (approve) isoNow() else JSONObject.NULL)
            .put("verified_style", if (approve) style.lowercase().trim() else JSONObject.NULL)
            .put("verified_color_key", if (approve) colorKey.lowercase().trim() else JSONObject.NULL)
        val res = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(targetUserId)}", patch)
        val effectiveRes = if (res is AppResult.Error && (res.code == 400 || res.message.contains("column", ignoreCase = true))) {
            val minimal = JSONObject()
                .put("is_verified", approve)
                .put("verified_at", if (approve) isoNow() else JSONObject.NULL)
            http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(targetUserId)}", minimal)
        } else res
        if (effectiveRes is AppResult.Error) return effectiveRes

        http.restPost(
            "admin_audit_logs",
            JSONObject()
                .put("admin_id", me)
                .put("action", if (approve) "direct_verify" else "revoke_verify")
                .put("target_type", "profile")
                .put("target_id", targetUserId)
                .put("details", "$note [style=$style, color=$colorKey]".trim()),
        )
        // Re-fetch authoritative profile state to guarantee persistence
        return profiles.getProfile(targetUserId)
    }

    suspend fun fetchPendingVerifications(): AppResult<List<VerificationRequest>> {
        val q = "select=*&order=created_at.desc&limit=50"
        return when (val res = http.restGetArray("verification_requests", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val ids = mutableSetOf<String>()
                val raw = mutableListOf<VerificationRequest>()
                for (i in 0 until res.data.length()) {
                    val req = AuthProfileRepository.parseVerificationRequest(res.data.getJSONObject(i))
                    if (req.userId.isNotBlank()) ids.add(req.userId)
                    raw.add(req)
                }
                val profMap = profiles.getProfilesByIds(ids)
                AppResult.Success(raw.map { it.copy(profile = profMap[it.userId]) })
            }
        }
    }

    suspend fun reviewVerification(
        requestId: String,
        decision: String, // "approved", "rejected", "revoked"
        note: String = "",
        style: String = "seal",
        colorKey: String = "blue",
        targetUserId: String = "",
    ): AppResult<Profile?> {
        val params = JSONObject()
            .put("p_request_id", requestId)
            .put("p_decision", decision)
            .put("p_note", note.trim())
        val r = http.restRpcRaw("admin_review_verification", params)
        if (r is AppResult.Error) return r

        if (targetUserId.isNotBlank()) {
            if (decision == "approved") {
                val stylePatch = JSONObject()
                    .put("verified_style", style.lowercase().trim())
                    .put("verified_color_key", colorKey.lowercase().trim())
                http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(targetUserId)}", stylePatch)
            }
            val refetched = profiles.getProfile(targetUserId)
            return AppResult.Success((refetched as? AppResult.Success)?.data)
        }
        return AppResult.Success(null)
    }

    // ── Database Migration Center (Server-Side Edge Function Only) ───────────

    fun inspectMigrationFile(fileName: String, content: String, sizeBytes: Long): MigrationPreview {
        val type = MigrationFileType.classify(fileName, content.take(4096))
        val lines = if (content.isEmpty()) 0 else content.lines().size
        val upper = content.uppercase()
        val destructive = type == MigrationFileType.SQL_SCHEMA && listOf(
            "DROP TABLE", "DROP COLUMN", "TRUNCATE ", "DELETE FROM", "ALTER TABLE", "GRANT ALL", "REVOKE ",
        ).any { token ->
            if (token == "ALTER TABLE") Regex("ALTER\\s+TABLE\\s+\\S+\\s+DROP\\b").containsMatchIn(upper)
            else upper.contains(token)
        }
        val entities = when (type) {
            MigrationFileType.SQL_SCHEMA -> Regex("CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?(?:public\\.)?([a-zA-Z0-9_]+)", RegexOption.IGNORE_CASE)
                .findAll(content).map { it.groupValues[1] }.distinct().take(20).toList()
            MigrationFileType.JSON_DATA, MigrationFileType.APP_CONFIG -> runCatching {
                val trimmed = content.trim()
                if (trimmed.startsWith("{")) JSONObject(trimmed).keys().asSequence().take(20).toList()
                else if (trimmed.startsWith("[")) listOf("array_items:${JSONArray(trimmed).length()}")
                else emptyList()
            }.getOrDefault(emptyList())
            MigrationFileType.CSV_DATA -> content.lineSequence().firstOrNull()
                ?.split(",")?.map { it.trim().trim('"') }?.filter { it.isNotBlank() }?.take(15).orEmpty()
            MigrationFileType.UNSUPPORTED -> emptyList()
        }
        val summary = when {
            sizeBytes > MAX_MIGRATION_BYTES -> "File exceeds 2 MB safety limit."
            type == MigrationFileType.SQL_SCHEMA -> "SQL schema script ($lines lines) — routed strictly to db-migration-runner Edge Function."
            type == MigrationFileType.APP_CONFIG -> "App configuration JSON — validated before updating app_config."
            type == MigrationFileType.JSON_DATA -> "JSON data bundle ($lines lines) — staged for server-side validation."
            type == MigrationFileType.CSV_DATA -> "CSV table import ($lines lines) — staged for server-side validation."
            else -> "Unsupported file type. Select .sql, .json, or .csv."
        }
        return MigrationPreview(
            fileName = fileName,
            fileType = type,
            sizeBytes = sizeBytes,
            lineCount = lines,
            hasDestructiveOps = destructive,
            summary = summary,
            detectedEntities = entities,
        )
    }

    suspend fun submitDatabaseMigration(
        fileName: String,
        content: String,
        fileType: MigrationFileType,
        sizeBytes: Long = content.toByteArray(Charsets.UTF_8).size.toLong(),
        dryRun: Boolean = true,
    ): AppResult<MigrationReport> {
        val now = isoNow()
        if (sizeBytes > MAX_MIGRATION_BYTES) {
            return AppResult.Error("Migration file exceeds the 2 MB limit.", 400)
        }
        if (fileType == MigrationFileType.UNSUPPORTED) {
            return AppResult.Error("Unsupported file type. Use .sql, .json, or .csv.", 400)
        }
        val payload = MigrationRequestDto(
            fileName = fileName,
            fileType = fileType,
            content = content,
            sizeBytes = sizeBytes,
            dryRun = dryRun,
        ).toJson()
        return when (val res = http.invokeFunction("db-migration-runner", payload)) {
            is AppResult.Success -> {
                val obj = res.data
                val affected = mutableListOf<String>()
                obj.optJSONArray("affected_items")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i)
                        if (v.isNotBlank()) affected.add(v)
                    }
                }
                val warnings = mutableListOf<String>()
                obj.optJSONArray("warnings")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i)
                        if (v.isNotBlank()) warnings.add(v)
                    }
                }
                val executed = obj.optBoolean("executed", false)
                val serverDryRun = obj.optBoolean("dry_run", dryRun)
                val blocked = obj.optBoolean("blocked", false)
                val auditLogged = obj.optBoolean("audit_logged", false)
                val msg = obj.optString("message").ifBlank {
                    if (serverDryRun) "Dry run completed by db-migration-runner."
                    else "Migration processed by db-migration-runner."
                }
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val reportJson = JSONObject()
                    .put("id", id)
                    .put("file_name", fileName)
                    .put("file_type", fileType.name)
                    .put("dry_run", serverDryRun)
                    .put("executed", executed)
                    .put("blocked", blocked)
                    .put("audit_logged", auditLogged)
                    .put("message", msg)
                    .put("timestamp", now)
                    .put("affected_items", JSONArray(affected))
                    .put("warnings", JSONArray(warnings))
                    .toString(2)
                AppResult.Success(
                    MigrationReport(
                        id = id,
                        fileName = fileName,
                        fileType = fileType,
                        executed = executed,
                        message = msg,
                        timestampIso = now,
                        affectedItems = affected,
                        rawJson = reportJson,
                    )
                )
            }
            is AppResult.Error -> {
                val honestMsg = if (res.code == 404 || res.message.contains("not found", ignoreCase = true)) {
                    "Edge Function 'db-migration-runner' is not deployed on Supabase yet. No changes were executed from Android."
                } else {
                    res.message
                }
                val id = UUID.randomUUID().toString()
                val reportJson = JSONObject()
                    .put("id", id)
                    .put("file_name", fileName)
                    .put("file_type", fileType.name)
                    .put("dry_run", dryRun)
                    .put("executed", false)
                    .put("status_code", res.code ?: -1)
                    .put("message", honestMsg)
                    .put("timestamp", now)
                    .toString(2)
                AppResult.Success(
                    MigrationReport(
                        id = id,
                        fileName = fileName,
                        fileType = fileType,
                        executed = false,
                        message = honestMsg,
                        timestampIso = now,
                        affectedItems = emptyList(),
                        rawJson = reportJson,
                    )
                )
            }
        }
    }

    private fun isoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    companion object {
        const val MAX_MIGRATION_BYTES = 2L * 1024L * 1024L
    }

    suspend fun fetchReports(): AppResult<List<ReportItem>> {
        val q = "select=*&order=created_at.desc&limit=60"
        return when (val res = http.restGetArray("reports", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = buildList {
                    for (i in 0 until res.data.length()) {
                        val o = res.data.getJSONObject(i)
                        add(
                            ReportItem(
                                id = o.optAnyString("id"),
                                reporterId = o.optAnyString("reporter_id"),
                                targetType = o.optAnyString("target_type"),
                                targetId = o.optAnyString("target_id"),
                                reason = o.optAnyString("reason"),
                                details = o.optAnyString("details"),
                                status = o.optAnyString("status").ifBlank { "pending" },
                                resolutionNote = o.optNullableString("resolution_note"),
                                createdAt = o.optAnyString("created_at"),
                            )
                        )
                    }
                }
                AppResult.Success(list)
            }
        }
    }

    suspend fun resolveReport(reportId: String, status: String, note: String = ""): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Not signed in", 401)
        val body = JSONObject()
            .put("status", status)
            .put("resolution_note", note.trim())
            .put("reviewed_by", me)
        return when (val r = http.restPatch("reports", "id=eq.${SupabaseConfig.encodeQuery(reportId)}", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun deletePostAsAdmin(postId: String): AppResult<Unit> =
        http.restDelete("posts", "id=eq.${SupabaseConfig.encodeQuery(postId)}")

    suspend fun deleteStoryAsAdmin(storyId: String): AppResult<Unit> =
        http.restDelete("stories", "id=eq.${SupabaseConfig.encodeQuery(storyId)}")

    suspend fun updateAppConfig(config: AppConfig): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Not signed in", 401)
        val body = JSONObject()
            .put("maintenance_mode", config.maintenanceMode)
            .put("maintenance_message", config.maintenanceMessage.trim())
            .put("min_android_version", config.minAndroidVersion.trim())
            .put("announcement_banner", config.announcementBanner.trim())
            .put("stories_enabled", config.storiesEnabled)
            .put("calls_enabled", config.callsEnabled)
            .put("registrations_enabled", config.registrationsEnabled)
            .put("updated_by", me)
        return when (val r = http.restPatch("app_config", "id=eq.1", body)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
    }

    suspend fun fetchAuditLogs(): AppResult<List<AuditLogEntry>> {
        val q = "select=*&order=created_at.desc&limit=50"
        return when (val res = http.restGetArray("admin_audit_logs", q)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val list = buildList {
                    for (i in 0 until res.data.length()) {
                        val o = res.data.getJSONObject(i)
                        add(
                            AuditLogEntry(
                                id = o.optAnyString("id"),
                                adminId = o.optAnyString("admin_id"),
                                action = o.optAnyString("action"),
                                targetType = o.optNullableString("target_type"),
                                targetId = o.optNullableString("target_id"),
                                details = o.optAnyString("details"),
                                createdAt = o.optAnyString("created_at"),
                            )
                        )
                    }
                }
                AppResult.Success(list)
            }
        }
    }
}
