package com.example.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

data class RealtimeEvent(
    val table: String,
    val eventType: String,
    val record: JSONObject,
)

data class IncomingCallSignal(
    val callId: String,
    val roomName: String,
    val callerId: String,
    val callerName: String,
    val callerAvatarUrl: String?,
    val action: String, // "invite", "accept", "reject", "hangup"
)

/**
 * Supabase Realtime client over OkHttp WebSocket speaking the Phoenix v1 protocol.
 * Fixes call-broadcast delivery by joining target topics prior to sending, refreshes
 * access tokens across active channels, and uses bounded exponential backoff on reconnect.
 */
class SupabaseRealtimeClient(
    private val okHttp: OkHttpClient,
    private val accessTokenProvider: () -> String?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)
    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var shouldStayConnected = false
    private var reconnectAttempt = 0

    private val joinedTopics = ConcurrentHashMap.newKeySet<String>()
    private val pendingBroadcasts = ConcurrentHashMap<String, ConcurrentLinkedQueue<JSONObject>>()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _dbEvents = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val dbEvents: SharedFlow<RealtimeEvent> = _dbEvents.asSharedFlow()

    private val _callSignals = MutableSharedFlow<IncomingCallSignal>(extraBufferCapacity = 16)
    val callSignals: SharedFlow<IncomingCallSignal> = _callSignals.asSharedFlow()

    private var activeUserId: String? = null

    fun connect(userId: String) {
        if (!SupabaseConfig.isConfigured) return
        activeUserId = userId
        shouldStayConnected = true
        reconnectAttempt = 0
        openSocket()
    }

    fun disconnect() {
        shouldStayConnected = false
        activeUserId = null
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        joinedTopics.clear()
        pendingBroadcasts.clear()
        webSocket?.close(1000, "Client sign out")
        webSocket = null
        _connected.value = false
    }

    fun updateAccessToken(newJwt: String) {
        if (newJwt.isBlank()) return
        joinedTopics.forEach { topic ->
            val frame = JSONObject()
                .put("topic", topic)
                .put("event", "access_token")
                .put("payload", JSONObject().put("access_token", newJwt))
                .put("ref", refCounter.getAndIncrement().toString())
            webSocket?.send(frame.toString())
        }
    }

    private fun openSocket() {
        webSocket?.cancel()
        joinedTopics.clear()
        val request = Request.Builder().url(SupabaseConfig.realtimeWebSocketUrl).build()
        webSocket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _connected.value = true
                startHeartbeat()
                joinPostgresTopic("realtime:sumergram_db")
                activeUserId?.let { joinCallTopic("realtime:calls:$it") }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleFrame(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
                heartbeatJob?.cancel()
                joinedTopics.clear()
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
                heartbeatJob?.cancel()
                joinedTopics.clear()
                if (shouldStayConnected) scheduleReconnect()
            }
        })
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && _connected.value) {
                delay(25_000L)
                val frame = JSONObject()
                    .put("topic", "phoenix")
                    .put("event", "heartbeat")
                    .put("payload", JSONObject())
                    .put("ref", refCounter.getAndIncrement().toString())
                webSocket?.send(frame.toString())
            }
        }
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected) return
        reconnectJob?.cancel()
        val delayMs = (2_000L shl reconnectAttempt.coerceAtMost(4)).coerceAtMost(30_000L)
        reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(5)
        reconnectJob = scope.launch {
            delay(delayMs)
            if (shouldStayConnected) openSocket()
        }
    }

    private fun joinPostgresTopic(topic: String) {
        val changes = JSONArray()
            .put(changeConfig("chat_messages"))
            .put(changeConfig("channel_messages"))
            .put(changeConfig("notifications"))
        val payload = JSONObject()
            .put("config", JSONObject().put("postgres_changes", changes))
        accessTokenProvider()?.let { payload.put("access_token", it) }
        sendJoin(topic, payload)
    }

    private fun changeConfig(table: String): JSONObject =
        JSONObject()
            .put("event", "*")
            .put("schema", "public")
            .put("table", table)

    private fun joinCallTopic(topic: String) {
        val payload = JSONObject()
            .put("config", JSONObject().put("broadcast", JSONObject().put("self", false)))
        accessTokenProvider()?.let { payload.put("access_token", it) }
        sendJoin(topic, payload)
    }

    private fun sendJoin(topic: String, payload: JSONObject) {
        val frame = JSONObject()
            .put("topic", topic)
            .put("event", "phx_join")
            .put("payload", payload)
            .put("ref", refCounter.getAndIncrement().toString())
        webSocket?.send(frame.toString())
    }

    fun sendCallBroadcast(targetUserId: String, signal: IncomingCallSignal) {
        val topic = "realtime:calls:$targetUserId"
        val body = JSONObject()
            .put("call_id", signal.callId)
            .put("room_name", signal.roomName)
            .put("caller_id", signal.callerId)
            .put("caller_name", signal.callerName)
            .put("caller_avatar_url", signal.callerAvatarUrl ?: "")
            .put("action", signal.action)
        val frame = JSONObject()
            .put("topic", topic)
            .put("event", "broadcast")
            .put("payload", JSONObject().put("type", "broadcast").put("event", "voice_call").put("payload", body))
            .put("ref", refCounter.getAndIncrement().toString())

        if (joinedTopics.contains(topic)) {
            webSocket?.send(frame.toString())
        } else {
            val queue = pendingBroadcasts.computeIfAbsent(topic) { ConcurrentLinkedQueue() }
            while (queue.size >= 10) queue.poll()
            queue.add(frame)
            joinCallTopic(topic)
        }
    }

    internal fun handleFrame(raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val topic = json.optString("topic")
        val event = json.optString("event")
        val payload = json.optJSONObject("payload") ?: return
        when (event) {
            "phx_reply" -> {
                if (payload.optString("status") == "ok" && topic.isNotBlank()) {
                    joinedTopics.add(topic)
                    pendingBroadcasts.remove(topic)?.let { queue ->
                        while (true) {
                            val next = queue.poll() ?: break
                            webSocket?.send(next.toString())
                        }
                    }
                }
            }
            "postgres_changes" -> {
                val data = payload.optJSONObject("data") ?: return
                val table = data.optString("table")
                val type = data.optString("type")
                val record = data.optJSONObject("record") ?: data.optJSONObject("old_record") ?: JSONObject()
                if (table.isNotBlank()) {
                    _dbEvents.tryEmit(RealtimeEvent(table = table, eventType = type, record = record))
                }
            }
            "broadcast" -> {
                if (payload.optString("event") == "voice_call") {
                    val body = payload.optJSONObject("payload") ?: return
                    _callSignals.tryEmit(
                        IncomingCallSignal(
                            callId = body.optString("call_id"),
                            roomName = body.optString("room_name"),
                            callerId = body.optString("caller_id"),
                            callerName = body.optString("caller_name"),
                            callerAvatarUrl = body.optNullableString("caller_avatar_url"),
                            action = body.optString("action"),
                        )
                    )
                }
            }
        }
    }
}
