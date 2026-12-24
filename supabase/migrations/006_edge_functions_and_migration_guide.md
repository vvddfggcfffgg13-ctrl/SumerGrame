# SumerGram Backend — Migrations, Edge Functions & Safety Checklist

## 1. Safe Migration Execution Order (Backup First!)
1. In **Supabase Dashboard → Database → Backups**, create a manual backup snapshot before applying schema changes.
2. Run in **SQL Editor** in this exact order:
   - `001_audit_indexes_and_constraints.sql` (read-only audit + indexes)
   - `002_rls_policies_audit.sql` (helper functions + baseline RLS)
   - `003_storage_policies_audit.sql` (storage buckets + least-privilege policies)
   - `004_unified_schema.sql` (new columns, tables, atomic first-account developer bootstrap trigger, story viewer-only RPCs, admin RPCs)
   - `005_strict_rls_and_storage.sql` (strict zero-trust RLS policies)
3. Verify `system_bootstrap` row (`id = 1`) — if your primary developer account already existed before running `004_unified_schema.sql`, promote that single existing user **once** via SQL Editor (service role):
   ```sql
   UPDATE public.profiles SET role = 'developer', is_verified = true, verified_at = now()
   WHERE id = '<YOUR_PRIMARY_AUTH_USER_UUID>';
   UPDATE public.system_bootstrap SET developer_user_id = '<YOUR_PRIMARY_AUTH_USER_UUID>', locked = true, locked_at = now()
   WHERE id = 1;
   ```

## 2. Edge Functions Contract (`livekit-token` & `voice-call`)
- **`livekit-token`**: accepts `{ room, roomName, participantName, identity, video: boolean }`. When `video: true`, mint a LiveKit JWT with `canPublish: true`, `canPublishData: true`, `canSubscribe: true` (both audio & video tracks). Keep `LIVEKIT_API_KEY` and `LIVEKIT_API_SECRET` strictly inside **Supabase Edge Function Secrets** (never in the APK).
- **`voice-call`**: accepts `{ action: "invite" | "accept" | "reject" | "hangup", target_user_id, receiver_id, room_name, call_id, call_type: "voice" | "video" }` and delivers push/realtime signaling.

## 3. Storage Buckets
Ensure these buckets exist in Supabase Storage:
- `avatars` (avatars & covers, `<uid>/...`)
- `post-media` (post images/videos/carousels, `<uid>/...`)
- `story-media` (story images/videos, `<uid>/story_<uuid>.*`)
- `chat-media` (DMs `<conversation_id>/...` and channels `channels/<channel_id>/...`)

## 4. Client Secrets
- Add `SUPABASE_ANON_KEY` in **AI Studio Secrets** (mapped to `BuildConfig.SUPABASE_ANON_KEY` via `.env`).
- Never place `service_role`, `LIVEKIT_API_SECRET`, or FCM Server Keys in the Android app.

## 5. FCM Push Notifications (Optional Firebase setup)
- Place your valid `google-services.json` in `app/` and deploy an Edge Function/webhook triggered on `notifications` / `call_logs` inserts to deliver FCM messages to tokens stored in `public.device_tokens`.
