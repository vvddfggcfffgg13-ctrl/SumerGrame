# SumerGram R8 / ProGuard Rules
# Keep line numbers and source file info for readable crash diagnostics.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep domain models & BuildConfig
-keep class com.example.domain.** { *; }
-keep class com.example.BuildConfig { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# OkHttp3 & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepattributes Signature,InnerClasses,EnclosingMethod

# LiveKit Android SDK & WebRTC native bindings
-keep class io.livekit.android.** { *; }
-keep class livekit.** { *; }
-keep class org.webrtc.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn io.livekit.android.**
-dontwarn org.webrtc.**
-dontwarn org.slf4j.**
-dontwarn livekit.org.jni_zero.JniZeroJni

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Coil
-dontwarn coil.**

# AndroidX DataStore
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# org.json
-keep class org.json.** { *; }
