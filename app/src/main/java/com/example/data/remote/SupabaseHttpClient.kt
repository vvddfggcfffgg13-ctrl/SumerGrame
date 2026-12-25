package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.local.SecureSessionStore
import com.example.domain.AppResult
import com.example.domain.AuthSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class SupabaseHttpClient(
    private val context: Context,
    private val sessionStore: SecureSessionStore,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshMutex = Mutex()

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    var currentSession: AuthSession? = sessionStore.loadSession()
        private set

    @Volatile
    var onSessionRefreshed: ((String) -> Unit)? = null

    fun updateSession(session: AuthSession?) {
        currentSession = session
        if (session == null) sessionStore.clearSession() else sessionStore.saveSession(session)
    }

    fun setActiveSessionInMemory(session: AuthSession?) {
        currentSession = session
    }

    private fun requireConfigured(): String? {
        if (!SupabaseConfig.isConfigured) {
            return "Supabase key missing. Add SUPABASE_ANON_KEY and rebuild."
        }
        return null
    }

    private fun Request.Builder.applySupabaseAuth(userJwt: String?): Request.Builder {
        addHeader("apikey", SupabaseConfig.anonKey)
        if (!userJwt.isNullOrBlank()) {
            addHeader("Authorization", "Bearer $userJwt")
        } else if (SupabaseConfig.isLegacyJwtKey) {
            addHeader("Authorization", "Bearer ${SupabaseConfig.anonKey}")
        }
        return this
    }

    suspend fun ensureFreshToken(forceRefresh: Boolean = false): String? {
        val session = currentSession ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        if (!forceRefresh && session.expiresAtEpochSec > nowSec + 60) {
            return session.accessToken
        }
        if (session.refreshToken.isBlank()) return session.accessToken
        return refreshMutex.withLock {
            val latest = currentSession ?: return@withLock null
            if (!forceRefresh && latest.expiresAtEpochSec > (System.currentTimeMillis() / 1000L) + 60) {
                return@withLock latest.accessToken
            }
            when (val refreshed = refreshTokenInternal(latest.refreshToken)) {
                is AppResult.Success -> {
                    updateSession(refreshed.data)
                    onSessionRefreshed?.invoke(refreshed.data.accessToken)
                    refreshed.data.accessToken
                }
                is AppResult.Error -> {
                    if (refreshed.code == 400 || refreshed.code == 401 || refreshed.code == 403) {
                        updateSession(null)
                        null
                    } else {
                        latest.accessToken
                    }
                }
            }
        }
    }

    private suspend fun refreshTokenInternal(refreshToken: String): AppResult<AuthSession> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("refresh_token", refreshToken)
            val request = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", SupabaseConfig.anonKey)
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
            executeSessionRequest(request)
        }

    suspend fun authPost(path: String, payload: JSONObject, useBearer: Boolean = false): AppResult<JSONObject> =
        withContext(Dispatchers.IO) {
            requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
            val jwt = if (useBearer) ensureFreshToken() else null
            val request = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/$path")
                .addHeader("apikey", SupabaseConfig.anonKey)
                .addHeader("Content-Type", "application/json")
                .apply {
                    if (!jwt.isNullOrBlank()) addHeader("Authorization", "Bearer $jwt")
                }
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            executeJsonObject(request)
        }

    suspend fun authPut(path: String, payload: JSONObject): AppResult<JSONObject> =
        withContext(Dispatchers.IO) {
            requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
            val jwt = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
            val request = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/$path")
                .addHeader("apikey", SupabaseConfig.anonKey)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer $jwt")
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
            val first = executeJsonObject(request)
            if (first is AppResult.Error && first.code == 401) {
                val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
                executeJsonObject(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
            } else {
                first
            }
        }

    suspend fun authGet(path: String, useBearer: Boolean = false): AppResult<JSONObject> =
        withContext(Dispatchers.IO) {
            requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
            val jwt = if (useBearer) ensureFreshToken() else null
            if (useBearer && jwt.isNullOrBlank()) {
                return@withContext AppResult.Error("Session expired. Please sign in again.", 401)
            }
            val request = Request.Builder()
                .url("${SupabaseConfig.supabaseUrl}/auth/v1/$path")
                .addHeader("apikey", SupabaseConfig.anonKey)
                .apply {
                    if (!jwt.isNullOrBlank()) addHeader("Authorization", "Bearer $jwt")
                }
                .get()
                .build()
            val first = executeJsonObject(request)
            if (useBearer && first is AppResult.Error && first.code == 401) {
                val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
                val retryReq = request.newBuilder().header("Authorization", "Bearer $refreshed").build()
                executeJsonObject(retryReq)
            } else {
                first
            }
        }

    suspend fun restGetArray(
        table: String,
        query: String = "select=*",
    ): AppResult<JSONArray> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken()
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query")
            .applySupabaseAuth(token)
            .addHeader("Accept", "application/json")
            .get()
            .build()
        val first = executeJsonArray(request)
        if (first is AppResult.Error && first.code == 401 && currentSession != null) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeJsonArray(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun restPost(
        table: String,
        body: JSONObject,
        prefer: String = "return=representation",
        query: String = "",
    ): AppResult<JSONArray> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        val url = if (query.isBlank()) {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table"
        } else {
            "${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query"
        }
        val request = Request.Builder()
            .url(url)
            .applySupabaseAuth(token)
            .addHeader("Prefer", prefer)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        val first = executeJsonArray(request)
        if (first is AppResult.Error && first.code == 401) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeJsonArray(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun restPatch(
        table: String,
        query: String,
        body: JSONObject,
    ): AppResult<JSONArray> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query")
            .applySupabaseAuth(token)
            .addHeader("Prefer", "return=representation")
            .patch(body.toString().toRequestBody(jsonMediaType))
            .build()
        val first = executeJsonArray(request)
        if (first is AppResult.Error && first.code == 401) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeJsonArray(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun restDelete(
        table: String,
        query: String,
    ): AppResult<Unit> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/$table?$query")
            .applySupabaseAuth(token)
            .delete()
            .build()
        val executeDelete: (Request) -> AppResult<Unit> = { req ->
            runCatching {
                okHttp.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) AppResult.Success(Unit)
                    else AppResult.Error(extractErrorMessage(resp.body?.string(), resp.code), resp.code)
                }
            }.getOrElse { AppResult.Error(friendlyNetworkError(it)) }
        }
        val first = executeDelete(request)
        if (first is AppResult.Error && first.code == 401) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeDelete(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun restRpcRaw(
        functionName: String,
        params: JSONObject = JSONObject(),
        allowAnon: Boolean = false,
    ): AppResult<String> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken()
        if (!allowAnon && token.isNullOrBlank()) {
            return@withContext AppResult.Error("Please sign in first.", 401)
        }
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/rest/v1/rpc/$functionName")
            .applySupabaseAuth(token)
            .addHeader("Content-Type", "application/json")
            .post(params.toString().toRequestBody(jsonMediaType))
            .build()
        val exec: (Request) -> AppResult<String> = { req ->
            runCatching {
                okHttp.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) AppResult.Success(raw)
                    else AppResult.Error(extractErrorMessage(raw, resp.code), resp.code)
                }
            }.getOrElse { AppResult.Error(friendlyNetworkError(it)) }
        }
        val first = exec(request)
        if (first is AppResult.Error && first.code == 401 && currentSession != null) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            exec(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun restRpcObject(
        functionName: String,
        params: JSONObject = JSONObject(),
        allowAnon: Boolean = false,
    ): AppResult<JSONObject> = when (val raw = restRpcRaw(functionName, params, allowAnon)) {
        is AppResult.Error -> raw
        is AppResult.Success -> runCatching {
            val trimmed = raw.data.trim()
            if (trimmed.isBlank() || trimmed == "null") AppResult.Success(JSONObject())
            else AppResult.Success(JSONObject(trimmed))
        }.getOrElse { AppResult.Error("Invalid RPC JSON response.") }
    }

    suspend fun restRpcArray(
        functionName: String,
        params: JSONObject = JSONObject(),
        allowAnon: Boolean = false,
    ): AppResult<JSONArray> = when (val raw = restRpcRaw(functionName, params, allowAnon)) {
        is AppResult.Error -> raw
        is AppResult.Success -> runCatching {
            val trimmed = raw.data.trim()
            when {
                trimmed.isBlank() || trimmed == "null" -> AppResult.Success(JSONArray())
                trimmed.startsWith("[") -> AppResult.Success(JSONArray(trimmed))
                trimmed.startsWith("{") -> AppResult.Success(JSONArray().put(JSONObject(trimmed)))
                else -> AppResult.Success(JSONArray())
            }
        }.getOrElse { AppResult.Error("Invalid RPC JSON array response.") }
    }

    suspend fun invokeFunction(
        name: String,
        payload: JSONObject,
    ): AppResult<JSONObject> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/functions/v1/$name")
            .applySupabaseAuth(token)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        val first = executeJsonObject(request)
        if (first is AppResult.Error && first.code == 401) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeJsonObject(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun listStorageBucket(bucket: String): AppResult<JSONArray> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken()
        val payload = JSONObject().put("prefix", "").put("limit", 1)
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/storage/v1/object/list/$bucket")
            .applySupabaseAuth(token)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        val first = executeJsonArray(request)
        if (first is AppResult.Error && first.code == 401 && currentSession != null) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeJsonArray(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    suspend fun uploadUri(
        bucket: String,
        objectPath: String,
        uri: Uri,
        mimeType: String,
        maxBytes: Long = 50L * 1024L * 1024L,
        onProgress: (Int) -> Unit = {},
    ): AppResult<String> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        onProgress(5)
        val bytes = runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext AppResult.Error("Unable to open selected file.")
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        return@withContext AppResult.Error("File exceeds ${maxBytes / (1024 * 1024)} MB limit.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }.getOrElse { return@withContext AppResult.Error(it.message ?: "Failed to read file.") }
        onProgress(20)
        uploadBytes(bucket, objectPath, bytes, mimeType, token, onProgress)
    }

    suspend fun uploadBytes(
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String,
        tokenOverride: String? = null,
        onProgress: (Int) -> Unit = {},
    ): AppResult<String> = withContext(Dispatchers.IO) {
        requireConfigured()?.let { return@withContext AppResult.Error(it, 0) }
        val token = tokenOverride ?: ensureFreshToken() ?: return@withContext AppResult.Error("Please sign in first.", 401)
        val safePath = objectPath.trimStart('/').replace("..", "")
        onProgress(40)
        val request = Request.Builder()
            .url("${SupabaseConfig.supabaseUrl}/storage/v1/object/$bucket/$safePath")
            .applySupabaseAuth(token)
            .addHeader("x-upsert", "true")
            .addHeader("Content-Type", mimeType)
            .post(bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        val executeUpload: (Request) -> AppResult<String> = { req ->
            runCatching {
                okHttp.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        onProgress(100)
                        val publicUrl = "${SupabaseConfig.supabaseUrl}/storage/v1/object/public/$bucket/$safePath"
                        AppResult.Success(publicUrl)
                    } else {
                        AppResult.Error(extractErrorMessage(resp.body?.string(), resp.code), resp.code)
                    }
                }
            }.getOrElse { AppResult.Error(friendlyNetworkError(it)) }
        }
        val first = executeUpload(request)
        if (first is AppResult.Error && first.code == 401) {
            val refreshed = ensureFreshToken(forceRefresh = true) ?: return@withContext first
            executeUpload(request.newBuilder().header("Authorization", "Bearer $refreshed").build())
        } else {
            first
        }
    }

    private fun executeSessionRequest(request: Request): AppResult<AuthSession> =
        when (val result = executeJsonObject(request)) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val json = result.data
                val access = json.optString("access_token")
                val refresh = json.optString("refresh_token")
                val expiresIn = json.optLong("expires_in", 3600L)
                val userObj = json.optJSONObject("user")
                val userId = userObj?.optString("id").orEmpty()
                val email = userObj?.optString("email").orEmpty()
                if (access.isBlank() || userId.isBlank()) {
                    AppResult.Error("Confirm your email before signing in.")
                } else {
                    AppResult.Success(
                        AuthSession(
                            accessToken = access,
                            refreshToken = refresh,
                            expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                            userId = userId,
                            email = email,
                        )
                    )
                }
            }
        }

    private fun executeJsonObject(request: Request): AppResult<JSONObject> = runCatching {
        okHttp.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                if (raw.isBlank()) AppResult.Success(JSONObject())
                else AppResult.Success(JSONObject(raw))
            } else {
                runCatching { android.util.Log.e("SupabaseHttp", "HTTP ${resp.code} ${request.method} ${request.url} raw=$raw") }
                AppResult.Error(extractErrorMessage(raw, resp.code), resp.code)
            }
        }
    }.getOrElse { AppResult.Error(friendlyNetworkError(it)) }

    private fun executeJsonArray(request: Request): AppResult<JSONArray> = runCatching {
        okHttp.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                when {
                    raw.isBlank() -> AppResult.Success(JSONArray())
                    raw.trimStart().startsWith("[") -> AppResult.Success(JSONArray(raw))
                    raw.trimStart().startsWith("{") -> AppResult.Success(JSONArray().put(JSONObject(raw)))
                    else -> AppResult.Success(JSONArray())
                }
            } else {
                runCatching { android.util.Log.e("SupabaseHttp", "HTTP ${resp.code} ${request.method} ${request.url} raw=$raw") }
                AppResult.Error(extractErrorMessage(raw, resp.code), resp.code)
            }
        }
    }.getOrElse { AppResult.Error(friendlyNetworkError(it)) }

    private fun friendlyNetworkError(t: Throwable): String = when (t) {
        is UnknownHostException -> "No internet connection."
        is SocketTimeoutException -> "Connection timed out."
        else -> "Network error. Please try again."
    }

    private fun extractErrorMessage(raw: String?, code: Int): String {
        if (!raw.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(raw)
                val errorCode = obj.optString("error_code").lowercase()
                when (errorCode) {
                    "invalid_credentials" -> return "Invalid email or password."
                    "email_not_confirmed" -> return "Confirm your email address first."
                    "user_already_exists", "email_exists" -> return "Account already exists."
                    "weak_password" -> return "Choose a stronger password."
                    "over_email_send_rate_limit", "over_request_rate_limit" -> return "Too many attempts. Try again shortly."
                    "validation_failed" -> return "Check your email and password."
                    "user_banned" -> return "This account is suspended."
                }
                val pgCode = obj.optString("code").trim()
                val msg = obj.optString("msg")
                    .ifBlank { obj.optString("message") }
                    .ifBlank { obj.optString("error_description") }
                    .ifBlank { obj.optString("error") }
                    .trim()
                val details = obj.optString("details").takeIf { it.isNotBlank() && it != "null" }?.trim().orEmpty()
                val hint = obj.optString("hint").takeIf { it.isNotBlank() && it != "null" }?.trim().orEmpty()

                if (pgCode.isNotBlank() || msg.isNotBlank() || details.isNotBlank() || hint.isNotBlank()) {
                    val lower = msg.lowercase()
                    when {
                        lower.contains("invalid login credentials") -> return "Invalid email or password."
                        lower.contains("email not confirmed") -> return "Confirm your email address first."
                        lower.contains("already registered") -> return "Account already exists."
                        lower.contains("invalid api key") -> return "Invalid Supabase API key."
                        lower.contains("no api key") -> return "Supabase API key missing."
                    }
                    return buildList {
                        if (pgCode.isNotBlank()) add("code=$pgCode")
                        if (msg.isNotBlank()) add("message=$msg")
                        if (details.isNotBlank()) add("details=$details")
                        if (hint.isNotBlank()) add("hint=$hint")
                    }.joinToString(" | ")
                }
            }
            return "HTTP $code | raw=$raw"
        }
        return when (code) {
            401 -> "Session expired or invalid API key."
            403 -> "Access denied."
            404 -> "Resource not found."
            409 -> "This record already exists."
            else -> "Server error ($code)."
        }
    }
}

fun JSONObject.optAnyString(vararg keys: String): String {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val value = optString(key)
            if (value.isNotBlank() && value != "null") return value
        }
    }
    return ""
}

fun JSONObject.optNullableString(vararg keys: String): String? =
    optAnyString(*keys).takeIf { it.isNotBlank() }

fun JSONObject.optAnyInt(vararg keys: String, default: Int = 0): Int {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            return optInt(key, default)
        }
    }
    return default
}

fun JSONObject.optAnyBool(vararg keys: String, default: Boolean = false): Boolean {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            return optBoolean(key, default)
        }
    }
    return default
}

fun JSONObject.optStringList(key: String): List<String> {
    if (!has(key) || isNull(key)) return emptyList()
    val arr = optJSONArray(key) ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val v = arr.optString(i)
            if (v.isNotBlank() && v != "null") add(v)
        }
    }
}
