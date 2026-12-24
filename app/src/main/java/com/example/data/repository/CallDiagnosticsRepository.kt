package com.example.data.repository

import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.optAnyString
import com.example.domain.AppResult
import com.example.domain.CallType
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
     * Calls the existing `voice-call` Supabase Edge Function for voice or video call signaling.
     */
    suspend fun signalVoiceCall(
        action: String,
        targetUserId: String,
        roomName: String,
        callId: String,
        callType: CallType = CallType.VOICE,
    ): AppResult<JSONObject> {
        val payload = JSONObject()
            .put("action", action)
            .put("target_user_id", targetUserId)
            .put("receiver_id", targetUserId)
            .put("room_name", roomName)
            .put("call_id", callId)
            .put("call_type", callType.wireValue)
            .put("video", callType == CallType.VIDEO)
        return http.invokeFunction("voice-call", payload)
    }

    /**
     * Requests a short-lived LiveKit room token from the existing `livekit-token` Edge Function.
     * Supports both voice-only and video rooms. Secrets remain strictly on Supabase Edge Functions.
     */
    suspend fun fetchLiveKitToken(
        roomName: String,
        participantName: String,
        video: Boolean = false,
    ): AppResult<LiveKitTokenResponse> {
        val payload = JSONObject()
            .put("room", roomName)
            .put("roomName", roomName)
            .put("participantName", participantName)
            .put("identity", http.currentSession?.userId.orEmpty())
            .put("video", video)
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
     * Developer-only live verification suite probing Auth, base + extended tables, buckets, Realtime, and Edge Functions.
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

        val authRes = http.authGet("settings")
        results.add(
            when (authRes) {
                is AppResult.Success -> DiagnosticItem("Auth", "auth/v1/settings", DiagnosticStatus.PASS, "Reachable")
                is AppResult.Error -> DiagnosticItem("Auth", "auth/v1/settings", DiagnosticStatus.FAIL, authRes.message)
            }
        )

        SupabaseConfig.REQUIRED_TABLES.forEach { table ->
            val res = http.restGetArray(table, "select=*&limit=1")
            results.add(
                when (res) {
                    is AppResult.Success -> DiagnosticItem("Table", table, DiagnosticStatus.PASS, "Accessible (${res.data.length()} sample)")
                    is AppResult.Error -> {
                        val status = if (res.code == 401 || res.code == 403) DiagnosticStatus.WARN else DiagnosticStatus.FAIL
                        DiagnosticItem("Table", table, status, res.message)
                    }
                }
            )
        }

        SupabaseConfig.EXTENDED_TABLES.forEach { table ->
            val res = http.restGetArray(table, "select=*&limit=1")
            results.add(
                when (res) {
                    is AppResult.Success -> DiagnosticItem("Schema+", table, DiagnosticStatus.PASS, "Migrated & accessible")
                    is AppResult.Error -> DiagnosticItem("Schema+", table, DiagnosticStatus.WARN, "Run 004/005 SQL (${res.message})")
                }
            )
        }

        SupabaseConfig.REQUIRED_BUCKETS.forEach { bucket ->
            val res = http.listStorageBucket(bucket)
            results.add(
                when (res) {
                    is AppResult.Success -> DiagnosticItem("Bucket", bucket, DiagnosticStatus.PASS, "Accessible")
                    is AppResult.Error -> {
                        val status = if (res.code == 401 || res.code == 403) DiagnosticStatus.WARN else DiagnosticStatus.FAIL
                        DiagnosticItem("Bucket", bucket, status, res.message)
                    }
                }
            )
        }

        results.add(
            DiagnosticItem(
                category = "Realtime",
                name = "Phoenix WebSocket",
                status = if (realtime.connected.value) DiagnosticStatus.PASS else DiagnosticStatus.WARN,
                detail = if (realtime.connected.value) "Connected" else "Disconnected",
            )
        )

        SupabaseConfig.REQUIRED_FUNCTIONS.forEach { fn ->
            val res = http.invokeFunction(fn, JSONObject().put("action", "ping"))
            results.add(
                when (res) {
                    is AppResult.Success -> DiagnosticItem("Function", fn, DiagnosticStatus.PASS, "Deployed & responded")
                    is AppResult.Error -> when (res.code) {
                        400, 401, 422 -> DiagnosticItem("Function", fn, DiagnosticStatus.WARN, "Deployed (${res.message})")
                        else -> DiagnosticItem("Function", fn, DiagnosticStatus.FAIL, res.message)
                    }
                }
            )
        }

        return results
    }
}
