package com.example

import android.app.Application
import android.util.Log
import com.example.data.local.AppPreferences
import com.example.data.local.SecureSessionStore
import com.example.data.remote.SupabaseHttpClient
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.repository.AuthProfileRepository
import com.example.data.repository.CallDiagnosticsRepository
import com.example.data.repository.MessagingChannelRepository
import com.example.data.repository.SocialRepository
import com.example.media.LiveKitVoiceManager
import com.example.media.VoiceNoteRecorder

class AppContainer(context: Application) {
    val sessionStore = SecureSessionStore(context)
    val preferences = AppPreferences(context)
    val httpClient = SupabaseHttpClient(context, sessionStore)
    val realtimeClient = SupabaseRealtimeClient(
        okHttp = httpClient.okHttp,
        accessTokenProvider = { httpClient.currentSession?.accessToken },
    )

    init {
        httpClient.onSessionRefreshed = { newJwt ->
            realtimeClient.updateAccessToken(newJwt)
        }
    }

    val authProfileRepo = AuthProfileRepository(httpClient, realtimeClient)
    val socialRepo = SocialRepository(httpClient, authProfileRepo)
    val messagingRepo = MessagingChannelRepository(httpClient, authProfileRepo)
    val callDiagnosticsRepo = CallDiagnosticsRepository(httpClient, realtimeClient)

    val voiceRecorder = VoiceNoteRecorder(context)
    val liveKitManager = LiveKitVoiceManager(context)
}

class SumerGramApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val userId = runCatching { container.authProfileRepo.currentUserId }
            .onFailure { Log.w(TAG, "Session restore deferred: ${it.javaClass.simpleName}") }
            .getOrNull()
        if (!userId.isNullOrBlank()) {
            runCatching { container.realtimeClient.connect(userId) }
                .onFailure { Log.w(TAG, "Realtime connect deferred: ${it.javaClass.simpleName}") }
        }
    }

    companion object {
        private const val TAG = "SumerGramApp"
    }
}
