package com.example.data.repository

import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.optAnyString
import com.example.domain.AppResult
import com.example.domain.DiagnosticItem
import com.example.domain.DiagnosticStatus
import org.json.JSONObject

data class LiveKitTokenResponse(
    val token: String,
    val url: String,
    val roomName: String,
)

class CallDiagnosticsRepository(
    private val http: SupabaseHttpClient,
    private val realtime: SupabaseRealtimeClient,
) {
    /**
     * Calls the existing `voice-call` Supabase Edge Function for call signaling.
     */
    suspend fun signalVoiceCall(
        action: String,
        targetUserId: String,
        roomName: String,
        callId: String,
    ): AppResult<JSONObject> {
        val payload = JSONObject()
            .put("action", action)
            .put("target_user_id", targetUserId)
            .put("receiver_id", targetUserId)
            .put("room_name", roomName)
            .put("call_id", callId)
        return http.invokeFunction("voice-call", payload)
    }

    /**
     * Requests a short-lived LiveKit audio-only room token from the existing `livekit-token` Edge Function.
     * LiveKit API secrets remain strictly on Supabase Edge Function Secrets.
     */
    suspend fun fetchLiveKitToken(roomName: String, participantName: String): AppResult<LiveKitTokenResponse> {
        val payload = JSONObject()
            .put("room", roomName)
            .put("roomName", roomName)
            .put("participantName", participantName)
            .put("identity", http.currentSession?.userId.orEmpty())
            .put("video", false)
        return when (val res = http.invokeFunction("livekit-token", payload)) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                val json = res.data
                val token = json.optAnyString("token", "accessToken", "jwt")
                val url = json.optAnyString("url", "serverUrl", "wsUrl").ifBlank { SupabaseConfig.liveKitUrl }
                if (token.isBlank()) {
                    AppResult.Error("livekit-token function returned no token.")
                } else {
                    AppResult.Success(LiveKitTokenResponse(token = token, url = url, roomName = roomName))
                }
            }
        }
    }

    /**
     * Live verification suite probing Auth, all 14 tables, 4 buckets, Realtime WebSocket, and 2 Edge Functions.
     */
    suspend fun runLiveDiagnostics(): List<DiagnosticItem> {
        val results = mutableListOf<DiagnosticItem>()

        if (!SupabaseConfig.isConfigured) {
            results.add(
                DiagnosticItem(
                    category = "Config",
                    name = "SUPABASE_ANON_KEY",
                    status = DiagnosticStatus.FAIL,
                    detail = "Missing in AI Studio Secrets (.env). Add key and rebuild.",
                )
            )
            return results
        }

        // Auth settings check
        val authRes = http.authGet("settings")
        results.add(
            when (authRes) {
                is AppResult.Success -> DiagnosticItem("Auth", "auth/v1/settings", DiagnosticStatus.PASS, "Reachable")
                is AppResult.Error -> DiagnosticItem("Auth", "auth/v1/settings", DiagnosticStatus.FAIL, authRes.message)
            }
        )

        // All 14 required tables
        SupabaseConfig.REQUIRED_TABLES.forEach { table ->
            val res = http.restGetArray(table, "select=*&limit=1")
            val item = when (res) {
                is AppResult.Success -> DiagnosticItem(
                    "Table",
                    table,
                    DiagnosticStatus.PASS,
                    "Accessible (${res.data.length()} sample row)",
                )
                is AppResult.Error -> {
                    val status = if (res.code == 401 || res.code == 403) DiagnosticStatus.WARN else DiagnosticStatus.FAIL
                    DiagnosticItem("Table", table, status, res.message)
                }
            }
            results.add(item)
        }

        // All 4 storage buckets
        SupabaseConfig.REQUIRED_BUCKETS.forEach { bucket ->
            val res = http.listStorageBucket(bucket)
            val item = when (res) {
                is AppResult.Success -> DiagnosticItem("Bucket", bucket, DiagnosticStatus.PASS, "Accessible")
                is AppResult.Error -> {
                    val status = if (res.code == 401 || res.code == 403) DiagnosticStatus.WARN else DiagnosticStatus.FAIL
                    DiagnosticItem("Bucket", bucket, status, res.message)
                }
            }
            results.add(item)
        }

        // Realtime WebSocket state
        results.add(
            DiagnosticItem(
                category = "Realtime",
                name = "Phoenix WebSocket",
                status = if (realtime.connected.value) DiagnosticStatus.PASS else DiagnosticStatus.WARN,
                detail = if (realtime.connected.value) "Connected" else "Disconnected (sign in to open stream)",
            )
        )

        // Edge Functions reachability check (non-destructive ping)
        SupabaseConfig.REQUIRED_FUNCTIONS.forEach { fn ->
            val res = http.invokeFunction(fn, JSONObject().put("action", "ping"))
            val item = when (res) {
                is AppResult.Success -> DiagnosticItem("Function", fn, DiagnosticStatus.PASS, "Deployed & responded")
                is AppResult.Error -> when (res.code) {
                    400, 401, 422 -> DiagnosticItem("Function", fn, DiagnosticStatus.WARN, "Deployed (${res.message})")
                    else -> DiagnosticItem("Function", fn, DiagnosticStatus.FAIL, res.message)
                }
            }
            results.add(item)
        }

        return results
    }
}
