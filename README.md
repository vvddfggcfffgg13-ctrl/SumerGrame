# SumerGram (Android — Kotlin & Jetpack Compose)

SumerGram is a native Android social networking application with a **Dark Liquid Glass** iOS-inspired interface, connected directly to your **existing Supabase backend** and **LiveKit audio-only voice call infrastructure**.

## Existing Backend Configuration

- **Supabase Project URL**: `https://ukpmzhnmahlwvixblqfr.supabase.co`
- **Project ID**: `ukpmzhnmahlwvixblqfr`
- **LiveKit Server URL**: `wss://sumergram-g4ma4g6s.livekit.cloud`
- **Existing Tables (14)**: `profiles`, `posts`, `post_likes`, `comments`, `follows`, `saved_posts`, `stories`, `story_views`, `conversations`, `chat_messages`, `channels`, `channel_members`, `channel_messages`, `notifications`
- **Existing Storage Buckets (4)**: `avatars`, `post-media`, `story-media`, `chat-media`
- **Existing Edge Functions (2)**: `livekit-token`, `voice-call`

## Setup & Secrets

1. Open the **Secrets panel in AI Studio** (do not put keys in `local.properties` or commit `.env`).
2. Add your Supabase **publishable anon key** as:
   ```
   SUPABASE_ANON_KEY=<your-project-anon-key>
   ```
3. **Never** place `service_role` keys or LiveKit API secrets inside the Android application. LiveKit tokens are fetched strictly through your existing `livekit-token` Edge Function using the authenticated user's Supabase JWT.
4. Rebuild the app. The Secrets Gradle Plugin injects `SUPABASE_ANON_KEY` into `BuildConfig` at build time.

## Live Backend Verification & Diagnostics

Because `SUPABASE_ANON_KEY` is supplied at build/runtime via Secrets, schema columns, RLS policies, and Edge Function payloads should be verified directly against your live project:

- Sign in and navigate to **Profile → Settings → Backend diagnostics → Run live checks**.
- The diagnostics runner probes Auth (`auth/v1/settings`), all 14 database tables, all 4 storage buckets, Realtime WebSocket connection state, and both Edge Functions (`livekit-token` and `voice-call`).
- If any column name differs in your existing database schema, adjust the corresponding mapper in `AuthProfileRepository.kt`, `SocialRepository.kt`, or `MessagingChannelRepository.kt`.

## Key Features Included

- **Authentication**: Supabase Auth Sign Up, Sign In, email verification handling, password reset, Keystore AES-GCM encrypted persistent session tokens, and logout.
- **Profiles**: Display name, username, bio, avatar & cover upload (`avatars` bucket), follow/unfollow, followers & following lists, saved posts tab, privacy toggles.
- **Social Feed & Explore**: Paginated text, image, and Media3 video posts, likes, comments sheet, save/bookmark, native Android share, live search across Posts, People, and Channels.
- **Stories**: 24-hour expiring image/video stories (`story-media`), full-screen viewer with progress bars and tap-to-pause, view tracking (`story_views`).
- **Private Messaging & Voice Notes**: Real-time Phoenix WebSocket `chat_messages`, image/video/document attachments (`chat-media`), live AAC/M4A voice recorder with waveform amplitude feedback, Media3 inline voice playback, reply/edit/delete, read receipts, online indicator.
- **Channels**: Public & private channels, role-based moderation (`owner`, `admin`, `moderator`, `member`), member management & username invites, media attachments, pinned messages.
- **1-to-1 Voice Calls**: Audio-only LiveKit calls via `livekit-token` and `voice-call` Edge Functions with incoming/outgoing overlay, accept/decline, mute, speaker/earpiece routing, live timer, and reconnect state handling.
- **Appearance & Languages**: Dark Liquid Glass (default), Light Glass, and System modes; English (LTR) and Arabic (`العربية` RTL) instant switching with locally bundled **Inter** and **Noto Sans Arabic** fonts.

## Permissions

- `INTERNET`, `ACCESS_NETWORK_STATE` — Supabase REST/Realtime/Storage and LiveKit signaling
- `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `BLUETOOTH_CONNECT`, `WAKE_LOCK` — Voice messages & 1-to-1 LiveKit calls
- `POST_NOTIFICATIONS`, `VIBRATE` — Notifications & haptics
- Zero broad storage permissions: uses Android **Photo Picker** (`PickVisualMedia`) and **Storage Access Framework** (`OpenDocument`).

## Architecture

- **UI**: Jetpack Compose + Material 3 customized with Liquid Glass tokens + adaptive `NavigationRail` on expanded screens.
- **State**: MVVM (`MainViewModel`, `SocialViewModel`, `MessagingViewModel`) with Kotlin Coroutines and `StateFlow`.
- **Data**: Repository pattern backed by OkHttp/Retrofit, Phoenix Realtime WebSocket, Android Keystore AES-GCM session store, and Preferences DataStore.
- **Media & Calls**: AndroidX Media3 ExoPlayer (`1.11.2`), Android `MediaRecorder`, LiveKit Android SDK (`2.32.0`).

## Security Warning

> **Security Warning**: I have included your API keys in the generated APK file for this prototype. Please be aware that Android APKs can be easily decompiled, and these keys can be extracted by anyone who has access to the file. **Do not share this APK file publicly or with unauthorized individuals** to prevent potential misuse.
