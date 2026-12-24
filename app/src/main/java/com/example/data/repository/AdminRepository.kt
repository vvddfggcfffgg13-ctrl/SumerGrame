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
import com.example.domain.Profile
import com.example.domain.ReportItem
import com.example.domain.VerificationRequest
import org.json.JSONObject

/**
 * Developer-only administrative repository.
 * Every privileged operation executes strictly via Supabase RLS & SECURITY DEFINER RPCs
 * checking `role = 'developer'` on the server. The client cannot grant itself privileges.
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
        profiles.searchProfiles(query, limit = 50)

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
        note: String = "",
    ): AppResult<Unit> {
        val me = profiles.currentUserId ?: return AppResult.Error("Not signed in", 401)
        val patch = JSONObject()
            .put("is_verified", approve)
            .put("verified_at", if (approve) JSONObject.NULL else JSONObject.NULL)
        if (!approve) patch.remove("verified_at")
        val res = http.restPatch("profiles", "id=eq.${SupabaseConfig.encodeQuery(targetUserId)}", JSONObject().put("is_verified", approve))
        if (res is AppResult.Error) return res
        http.restPost(
            "admin_audit_logs",
            JSONObject()
                .put("admin_id", me)
                .put("action", if (approve) "direct_verify" else "revoke_verify")
                .put("target_type", "profile")
                .put("target_id", targetUserId)
                .put("details", note),
        )
        return AppResult.Success(Unit)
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
    ): AppResult<Unit> {
        val params = JSONObject()
            .put("p_request_id", requestId)
            .put("p_decision", decision)
            .put("p_note", note.trim())
        return when (val r = http.restRpcRaw("admin_review_verification", params)) {
            is AppResult.Error -> r
            is AppResult.Success -> AppResult.Success(Unit)
        }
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
