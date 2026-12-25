-- =============================================================================
-- SumerGram — COMPLETE REBUILD DATABASE SCHEMA (Single Self-Contained Script)
-- =============================================================================
-- Project ID     : ukpmzhnmahlwvixblqfr
-- GitHub Repo    : https://github.com/vvddfggcfffgg13-ctrl/SumerGrame (branch: main)
-- Source Audit   : Extracted line-by-line from the actual Kotlin repositories:
--                    • AuthProfileRepository.kt
--                    • SocialRepository.kt
--                    • MessagingChannelRepository.kt
--                    • CallDiagnosticsRepository.kt
--                    • AdminRepository.kt
--                    • SupabaseConfig.kt / SupabaseHttpClient.kt / SupabaseRealtimeClient.kt
--                    • MainViewModel.kt / AdminViewModel.kt / MainActivity.kt
--
-- EXECUTION SAFETY & GUARANTEES:
--   • NO DROP TABLE, NO TRUNCATE, NO DELETE of existing user data.
--   • 100% Idempotent (safe to run on a fresh database OR re-run).
--   • NO service_role keys, NO LiveKit secrets, NO API keys inside this file.
--   • Zero-trust RLS enabled on ALL 25 public tables (never disabled).
--   • Anti-escalation triggers prevent ANY client from modifying `role`,
--     `is_verified`, `verified_at`, `is_suspended`, or `suspend_reason`.
--   • First account registered after initialization becomes `role = 'developer'`
--     atomically via transaction advisory lock + single-row lock (`system_bootstrap`).
--   • Note: Legacy columns `passcode_hash` and `is_developer` do NOT exist in
--     the current Kotlin codebase; privilege checks use `public.profiles.role`.
--
-- RUN ORDER IN SUPABASE SQL EDITOR:
--   Run this entire file once from top to bottom as the project SQL role.
--   If a section reports an error because you have a pre-existing mismatched
--   column from an older schema, check the verification queries at Section 11.
-- =============================================================================

-- =============================================================================
-- SECTION 1: EXTENSIONS
-- =============================================================================
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =============================================================================
-- SECTION 2: ALL TABLES (25 tables: 14 core + 10 extended + 1 bootstrap lock)
-- =============================================================================

-- 2.1 Single-row atomic lock guaranteeing ONLY the first registered user ever
--     becomes the primary developer. NEVER readable/writable directly by clients.
CREATE TABLE IF NOT EXISTS public.system_bootstrap (
    id                 smallint PRIMARY KEY CHECK (id = 1),
    developer_user_id  uuid UNIQUE REFERENCES auth.users(id) ON DELETE SET NULL,
    locked             boolean NOT NULL DEFAULT false,
    locked_at          timestamptz
);

INSERT INTO public.system_bootstrap (id, locked)
VALUES (1, false)
ON CONFLICT (id) DO NOTHING;

-- 2.2 profiles (Core)
-- Matches AuthProfileRepository.kt (parseProfile, updateProfile, ensureProfileRow,
-- setOnlineStatus, setPrivateAccount) & AdminRepository.kt.
CREATE TABLE IF NOT EXISTS public.profiles (
    id                  uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    auth_uid            uuid UNIQUE REFERENCES auth.users(id) ON DELETE CASCADE,
    auto_code           text UNIQUE,
    username            text NOT NULL,
    first_name          text NOT NULL DEFAULT '',
    last_name           text NOT NULL DEFAULT '',
    bio                 text NOT NULL DEFAULT '',
    avatar_url          text,
    cover_url           text,
    is_online           boolean NOT NULL DEFAULT false,
    is_private          boolean NOT NULL DEFAULT false,
    privacy_calls       text NOT NULL DEFAULT 'everyone' CHECK (privacy_calls IN ('everyone', 'followers', 'nobody')),
    followers_count     integer NOT NULL DEFAULT 0 CHECK (followers_count >= 0),
    following_count     integer NOT NULL DEFAULT 0 CHECK (following_count >= 0),
    posts_count         integer NOT NULL DEFAULT 0 CHECK (posts_count >= 0),
    role                text NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'moderator', 'developer')),
    is_developer        boolean NOT NULL DEFAULT false,
    is_verified         boolean NOT NULL DEFAULT false,
    verified_at         timestamptz,
    verified_style      text NOT NULL DEFAULT 'seal' CHECK (verified_style IN ('seal', 'check', 'developer')),
    verified_color_key  text NOT NULL DEFAULT 'blue' CHECK (verified_color_key IN ('blue', 'gold', 'purple', 'emerald', 'rose', 'silver')),
    is_suspended        boolean NOT NULL DEFAULT false,
    suspend_reason      text,
    last_seen_at        timestamptz NOT NULL DEFAULT now(),
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now()
);

-- 2.3 user_settings (Extended)
-- Matches AuthProfileRepository.kt lines 483-526 EXACTLY.
CREATE TABLE IF NOT EXISTS public.user_settings (
    user_id                uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    allow_messages_from    text NOT NULL DEFAULT 'everyone' CHECK (allow_messages_from IN ('everyone', 'followers', 'nobody')),
    default_story_privacy  text NOT NULL DEFAULT 'public' CHECK (default_story_privacy IN ('public', 'followers', 'selected', 'hidden')),
    allow_comments_from    text NOT NULL DEFAULT 'everyone' CHECK (allow_comments_from IN ('everyone', 'followers', 'nobody')),
    allow_mentions_from    text NOT NULL DEFAULT 'everyone' CHECK (allow_mentions_from IN ('everyone', 'followers', 'nobody')),
    show_last_seen         boolean NOT NULL DEFAULT true,
    show_online_status     boolean NOT NULL DEFAULT true,
    read_receipts_enabled  boolean NOT NULL DEFAULT true,
    notify_messages        boolean NOT NULL DEFAULT true,
    notify_calls           boolean NOT NULL DEFAULT true,
    notify_social          boolean NOT NULL DEFAULT true,
    notify_system          boolean NOT NULL DEFAULT true,
    hidden_words           text[] NOT NULL DEFAULT ARRAY[]::text[],
    updated_at             timestamptz NOT NULL DEFAULT now()
);

-- 2.4 follows (Core)
-- Matches AuthProfileRepository.kt lines 384-426, 625-642.
CREATE TABLE IF NOT EXISTS public.follows (
    follower_id   uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    following_id  uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (follower_id, following_id),
    CHECK (follower_id <> following_id)
);

-- 2.5 blocks (Extended)
-- Matches AuthProfileRepository.kt lines 430-464.
CREATE TABLE IF NOT EXISTS public.blocks (
    blocker_id  uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    blocked_id  uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

-- 2.6 posts (Core)
-- Matches SocialRepository.kt lines 30-223, 532-554.
CREATE TABLE IF NOT EXISTS public.posts (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    owner_username  text NOT NULL DEFAULT '',
    caption         text NOT NULL DEFAULT '',
    content         text NOT NULL DEFAULT '',
    media_url       text NOT NULL DEFAULT '',
    media_urls      text[] NOT NULL DEFAULT ARRAY[]::text[],
    media_type      text NOT NULL DEFAULT 'text' CHECK (media_type IN ('text', 'image', 'video', 'audio', 'document')),
    is_video        boolean NOT NULL DEFAULT false,
    duration_sec    integer NOT NULL DEFAULT 0 CHECK (duration_sec >= 0),
    aspect_ratio    real NOT NULL DEFAULT 0.0,
    likes_count     integer NOT NULL DEFAULT 0 CHECK (likes_count >= 0),
    comments_count  integer NOT NULL DEFAULT 0 CHECK (comments_count >= 0),
    views_count     integer NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    is_pinned       boolean NOT NULL DEFAULT false,
    is_archived     boolean NOT NULL DEFAULT false,
    is_spoiler      boolean NOT NULL DEFAULT false,
    visibility      text NOT NULL DEFAULT 'public' CHECK (visibility IN ('public', 'followers', 'private')),
    hashtags        text[] NOT NULL DEFAULT ARRAY[]::text[],
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);

-- 2.7 post_likes (Core)
-- Matches SocialRepository.kt lines 103-112, 225-240.
CREATE TABLE IF NOT EXISTS public.post_likes (
    post_id     uuid NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (post_id, user_id)
);

-- 2.8 comments (Core)
-- Matches SocialRepository.kt lines 259-312.
CREATE TABLE IF NOT EXISTS public.comments (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id     uuid NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    content     text NOT NULL CHECK (char_length(trim(content)) > 0),
    created_at  timestamptz NOT NULL DEFAULT now()
);

-- 2.9 saved_posts (Core)
-- Matches SocialRepository.kt lines 75-112, 242-257.
CREATE TABLE IF NOT EXISTS public.saved_posts (
    post_id     uuid NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (post_id, user_id)
);

-- 2.10 stories (Core)
-- Matches SocialRepository.kt lines 316-449.
CREATE TABLE IF NOT EXISTS public.stories (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    media_url         text NOT NULL,
    media_type        text NOT NULL DEFAULT 'image' CHECK (media_type IN ('image', 'video')),
    caption           text NOT NULL DEFAULT '',
    views_count       integer NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    privacy           text NOT NULL DEFAULT 'public' CHECK (privacy IN ('public', 'followers', 'selected', 'hidden')),
    allowed_user_ids  uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    hidden_user_ids   uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    overlay_json      text,
    duration_sec      integer NOT NULL DEFAULT 5 CHECK (duration_sec BETWEEN 3 AND 60),
    created_at        timestamptz NOT NULL DEFAULT now(),
    expires_at        timestamptz NOT NULL DEFAULT (now() + interval '24 hours')
);

-- 2.11 story_views (Core)
-- Matches SocialRepository.kt lines 365-374, 451-518.
-- Note: Kotlin fallback selects `viewer_id,created_at`; RPC returns `viewed_at`.
CREATE TABLE IF NOT EXISTS public.story_views (
    story_id    uuid NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    viewer_id   uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    viewed_at   timestamptz NOT NULL DEFAULT now(),
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (story_id, viewer_id)
);

-- 2.12 story_reactions (Extended)
-- Matches SocialRepository.kt lines 520-530 (`Prefer: resolution=merge-duplicates`).
CREATE TABLE IF NOT EXISTS public.story_reactions (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    story_id    uuid NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    emoji       text NOT NULL CHECK (char_length(emoji) BETWEEN 1 AND 16),
    reply_text  text,
    created_at  timestamptz NOT NULL DEFAULT now(),
    UNIQUE (story_id, user_id)
);

-- 2.13 conversations (Core)
-- Matches live Supabase schema (`user_a`, `user_b`, `created_by`, `last_message_at`, `updated_at`).
-- Per-user pin / archive / mute flags are persisted locally in AppPreferences on Android.
CREATE TABLE IF NOT EXISTS public.conversations (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_a           uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    user_b           uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_by       uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    last_message     text NOT NULL DEFAULT '',
    last_message_at  timestamptz,
    unread_count     integer NOT NULL DEFAULT 0 CHECK (unread_count >= 0),
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    CHECK (user_a <> user_b)
);

-- 2.14 chat_messages (Core)
-- Matches MessagingChannelRepository.kt lines 137-339, 666-684 EXACTLY.
CREATE TABLE IF NOT EXISTS public.chat_messages (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id    uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id          uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    content            text NOT NULL DEFAULT '',
    media_url          text,
    media_type         text NOT NULL DEFAULT 'text' CHECK (media_type IN ('text', 'image', 'video', 'audio', 'document')),
    reply_to_id        uuid REFERENCES public.chat_messages(id) ON DELETE SET NULL,
    forwarded_from_id  uuid REFERENCES public.chat_messages(id) ON DELETE SET NULL,
    is_edited          boolean NOT NULL DEFAULT false,
    is_deleted         boolean NOT NULL DEFAULT false,
    is_pinned          boolean NOT NULL DEFAULT false,
    is_read            boolean NOT NULL DEFAULT false,
    duration_sec       integer NOT NULL DEFAULT 0 CHECK (duration_sec >= 0),
    deleted_for        uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    created_at         timestamptz NOT NULL DEFAULT now(),
    edited_at          timestamptz
);

-- 2.15 message_reactions (Extended)
-- Matches MessagingChannelRepository.kt lines 156-201 EXACTLY.
CREATE TABLE IF NOT EXISTS public.message_reactions (
    message_id  uuid NOT NULL REFERENCES public.chat_messages(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    emoji       text NOT NULL CHECK (char_length(emoji) BETWEEN 1 AND 16),
    created_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (message_id, user_id, emoji)
);

-- 2.16 channels (Core)
-- Matches MessagingChannelRepository.kt lines 403-490.
CREATE TABLE IF NOT EXISTS public.channels (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    name           text NOT NULL CHECK (char_length(trim(name)) > 0),
    username       text UNIQUE,
    description    text NOT NULL DEFAULT '',
    avatar_url     text,
    visibility     text NOT NULL DEFAULT 'public' CHECK (visibility IN ('public', 'private')),
    is_private     boolean NOT NULL DEFAULT false,
    owner_id       uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    members_count  integer NOT NULL DEFAULT 0 CHECK (members_count >= 0),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now()
);

-- 2.17 channel_members (Core)
-- Matches MessagingChannelRepository.kt lines 443-551.
CREATE TABLE IF NOT EXISTS public.channel_members (
    channel_id  uuid NOT NULL REFERENCES public.channels(id) ON DELETE CASCADE,
    user_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    role        text NOT NULL DEFAULT 'member' CHECK (role IN ('owner', 'admin', 'moderator', 'member')),
    joined_at   timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (channel_id, user_id)
);

-- 2.18 channel_messages (Core)
-- Matches MessagingChannelRepository.kt lines 553-626.
CREATE TABLE IF NOT EXISTS public.channel_messages (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    channel_id  uuid NOT NULL REFERENCES public.channels(id) ON DELETE CASCADE,
    sender_id   uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    content     text NOT NULL DEFAULT '',
    media_url   text,
    media_type  text NOT NULL DEFAULT 'text' CHECK (media_type IN ('text', 'image', 'video', 'audio', 'document')),
    is_pinned   boolean NOT NULL DEFAULT false,
    created_at  timestamptz NOT NULL DEFAULT now()
);

-- 2.19 call_logs (Extended)
-- Matches MessagingChannelRepository.kt lines 343-399 & MainViewModel.kt lines 797, 885.
-- Note: `room_name` defaults to '' because Kotlin recordCallLog does not send it.
CREATE TABLE IF NOT EXISTS public.call_logs (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    room_name     text NOT NULL DEFAULT '',
    caller_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    callee_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    call_type     text NOT NULL DEFAULT 'voice' CHECK (call_type IN ('voice', 'video')),
    status        text NOT NULL DEFAULT 'ended' CHECK (status IN ('ringing', 'connected', 'missed', 'declined', 'ended', 'failed')),
    duration_sec  integer NOT NULL DEFAULT 0 CHECK (duration_sec >= 0),
    started_at    timestamptz NOT NULL DEFAULT now(),
    ended_at      timestamptz,
    CHECK (caller_id <> callee_id)
);

-- 2.20 device_tokens (Extended)
-- Matches AuthProfileRepository.kt lines 609-620.
CREATE TABLE IF NOT EXISTS public.device_tokens (
    user_id       uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    token         text NOT NULL CHECK (char_length(token) > 0),
    platform      text NOT NULL DEFAULT 'android',
    device_label  text,
    updated_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, token)
);

-- 2.21 notifications (Core)
-- Matches live Supabase schema (`recipient_id`, `content`).
CREATE TABLE IF NOT EXISTS public.notifications (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id  uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    actor_id      uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    type          text NOT NULL DEFAULT 'message',
    title         text NOT NULL DEFAULT 'SumerGram',
    content       text NOT NULL DEFAULT '',
    reference_id  text,
    is_read       boolean NOT NULL DEFAULT false,
    created_at    timestamptz NOT NULL DEFAULT now()
);

-- 2.22 reports (Extended)
-- Matches AuthProfileRepository.kt lines 530-550, AdminRepository.kt lines 117-155,
-- MainActivity.kt line 654 (`target_type = 'user'`), and AdminViewModel.kt line 126 (`status = 'actioned'`).
CREATE TABLE IF NOT EXISTS public.reports (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id      uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    target_type      text NOT NULL CHECK (target_type IN ('post', 'story', 'user', 'profile', 'comment', 'message', 'channel')),
    target_id        text NOT NULL,
    reason           text NOT NULL CHECK (char_length(reason) BETWEEN 1 AND 1000),
    details          text NOT NULL DEFAULT '',
    status           text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'open', 'reviewing', 'actioned', 'resolved', 'dismissed')),
    resolution_note  text,
    reviewed_by      uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    resolved_at      timestamptz
);

-- 2.23 verification_requests (Extended)
-- Matches AuthProfileRepository.kt lines 554-588, 678-688 & AdminRepository.kt lines 84-115.
-- Note: `full_name` is nullable with default '' because Kotlin does not send it.
CREATE TABLE IF NOT EXISTS public.verification_requests (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name      text DEFAULT '',
    category       text NOT NULL DEFAULT 'creator',
    reason         text NOT NULL CHECK (char_length(trim(reason)) > 0),
    reference_url  text,
    status         text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected', 'revoked')),
    admin_note     text,
    reviewed_by    uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    reviewed_at    timestamptz
);

-- 2.24 app_config (Extended)
-- Matches AuthProfileRepository.kt lines 592-605 & AdminRepository.kt lines 163-178 EXACTLY.
CREATE TABLE IF NOT EXISTS public.app_config (
    id                     smallint PRIMARY KEY CHECK (id = 1),
    maintenance_mode       boolean NOT NULL DEFAULT false,
    maintenance_message    text NOT NULL DEFAULT '',
    min_android_version    text NOT NULL DEFAULT '1.0',
    announcement_banner    text NOT NULL DEFAULT '',
    stories_enabled        boolean NOT NULL DEFAULT true,
    calls_enabled          boolean NOT NULL DEFAULT true,
    registrations_enabled  boolean NOT NULL DEFAULT true,
    updated_at             timestamptz NOT NULL DEFAULT now(),
    updated_by             uuid REFERENCES auth.users(id) ON DELETE SET NULL
);

INSERT INTO public.app_config (id)
VALUES (1)
ON CONFLICT (id) DO NOTHING;

-- 2.25 admin_audit_logs (Extended)
-- Matches AdminRepository.kt lines 72-80, 180-204 EXACTLY (`admin_id`, `details text`).
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id     uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    action       text NOT NULL,
    target_type  text,
    target_id    text,
    details      text NOT NULL DEFAULT '',
    created_at   timestamptz NOT NULL DEFAULT now()
);

-- =============================================================================
-- SECTION 3: INDEXES & UNIQUE CONSTRAINTS
-- =============================================================================

-- profiles: case-insensitive unique username lookup
CREATE UNIQUE INDEX IF NOT EXISTS uq_profiles_username_lower
    ON public.profiles (lower(username));
CREATE INDEX IF NOT EXISTS idx_profiles_role
    ON public.profiles (role);
CREATE INDEX IF NOT EXISTS idx_profiles_last_seen
    ON public.profiles (last_seen_at DESC);

-- follows & blocks
CREATE INDEX IF NOT EXISTS idx_follows_following_id ON public.follows (following_id);
CREATE INDEX IF NOT EXISTS idx_follows_follower_id  ON public.follows (follower_id);
CREATE INDEX IF NOT EXISTS idx_blocks_blocked_id    ON public.blocks (blocked_id);

-- posts, likes, comments, saved_posts
CREATE INDEX IF NOT EXISTS idx_posts_user_created   ON public.posts (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_created_desc   ON public.posts (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_hashtags_gin   ON public.posts USING gin (hashtags);
CREATE INDEX IF NOT EXISTS idx_post_likes_user_post ON public.post_likes (user_id, post_id);
CREATE INDEX IF NOT EXISTS idx_post_likes_post_id   ON public.post_likes (post_id);
CREATE INDEX IF NOT EXISTS idx_comments_post_created ON public.comments (post_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_saved_posts_user_post ON public.saved_posts (user_id, post_id);

-- stories, story_views, story_reactions
CREATE INDEX IF NOT EXISTS idx_stories_expires_created ON public.stories (expires_at, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_stories_user_id         ON public.stories (user_id);
CREATE INDEX IF NOT EXISTS idx_story_views_story_id    ON public.story_views (story_id, viewed_at DESC);
CREATE INDEX IF NOT EXISTS idx_story_views_viewer_id   ON public.story_views (viewer_id, story_id);
CREATE INDEX IF NOT EXISTS idx_story_reactions_story   ON public.story_reactions (story_id, created_at DESC);

-- conversations (canonical unordered pair uniqueness prevents duplicate DMs)
CREATE UNIQUE INDEX IF NOT EXISTS uq_conversations_pair
    ON public.conversations (LEAST(user_a, user_b), GREATEST(user_a, user_b));
CREATE INDEX IF NOT EXISTS idx_conversations_user_a_updated ON public.conversations (user_a, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_conversations_user_b_updated ON public.conversations (user_b, updated_at DESC);

-- chat_messages & message_reactions
CREATE INDEX IF NOT EXISTS idx_chat_messages_conv_created ON public.chat_messages (conversation_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_chat_messages_sender_id    ON public.chat_messages (sender_id);
CREATE INDEX IF NOT EXISTS idx_message_reactions_msg_id   ON public.message_reactions (message_id);

-- channels, channel_members, channel_messages
CREATE INDEX IF NOT EXISTS idx_channels_created_desc          ON public.channels (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_channels_owner_id              ON public.channels (owner_id);
CREATE INDEX IF NOT EXISTS idx_channel_members_user_channel   ON public.channel_members (user_id, channel_id);
CREATE INDEX IF NOT EXISTS idx_channel_members_channel_id     ON public.channel_members (channel_id);
CREATE INDEX IF NOT EXISTS idx_channel_messages_chan_created  ON public.channel_messages (channel_id, created_at ASC);

-- call_logs, notifications, reports, verification_requests, audit logs
CREATE INDEX IF NOT EXISTS idx_call_logs_caller          ON public.call_logs (caller_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_call_logs_callee          ON public.call_logs (callee_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_recipient_created ON public.notifications (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_reports_status_created    ON public.reports (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_verification_user_created ON public.verification_requests (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_verification_status       ON public.verification_requests (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created_desc   ON public.admin_audit_logs (created_at DESC);

-- =============================================================================
-- SECTION 4: RECURSION-SAFE SECURITY DEFINER HELPER FUNCTIONS
-- =============================================================================

CREATE OR REPLACE FUNCTION public.sg_is_developer(p_user_id uuid DEFAULT auth.uid())
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id = COALESCE(p_user_id, auth.uid())
          AND p.role = 'developer'
          AND p.is_suspended = false
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_staff(p_user_id uuid DEFAULT auth.uid())
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id = COALESCE(p_user_id, auth.uid())
          AND p.role IN ('developer', 'moderator')
          AND p.is_suspended = false
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_blocked_between(p_a uuid, p_b uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.blocks b
        WHERE (b.blocker_id = p_a AND b.blocked_id = p_b)
           OR (b.blocker_id = p_b AND b.blocked_id = p_a)
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_following(p_follower uuid, p_following uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.follows f
        WHERE f.follower_id = p_follower
          AND f.following_id = p_following
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_conversation_participant(p_conv_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.conversations c
        WHERE c.id = p_conv_id
          AND (c.user_a = p_user_id OR c.user_b = p_user_id)
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_channel_member(p_channel_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.channel_members cm
        WHERE cm.channel_id = p_channel_id
          AND cm.user_id = p_user_id
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_is_channel_admin(p_channel_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.channel_members cm
        WHERE cm.channel_id = p_channel_id
          AND cm.user_id = p_user_id
          AND lower(cm.role) IN ('owner', 'admin', 'moderator')
    )
    OR EXISTS (
        SELECT 1
        FROM public.channels c
        WHERE c.id = p_channel_id
          AND c.owner_id = p_user_id
    );
$$;

CREATE OR REPLACE FUNCTION public.sg_can_view_story(p_story_id uuid, p_viewer_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.stories s
        WHERE s.id = p_story_id
          AND (
              s.user_id = p_viewer_id
              OR public.sg_is_developer(p_viewer_id)
              OR (
                  s.expires_at > now()
                  AND NOT public.sg_is_blocked_between(s.user_id, p_viewer_id)
                  AND NOT (p_viewer_id = ANY(COALESCE(s.hidden_user_ids, ARRAY[]::uuid[])))
                  AND (
                      s.privacy = 'public'
                      OR s.privacy = 'hidden'
                      OR (s.privacy = 'followers' AND public.sg_is_following(p_viewer_id, s.user_id))
                      OR (s.privacy = 'selected' AND p_viewer_id = ANY(COALESCE(s.allowed_user_ids, ARRAY[]::uuid[])))
                  )
              )
          )
    );
$$;

-- Restrict helper execution cleanly
REVOKE ALL ON FUNCTION public.sg_is_developer(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_staff(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_blocked_between(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_following(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_conversation_participant(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_channel_member(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_is_channel_admin(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.sg_can_view_story(uuid, uuid) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.sg_is_developer(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_staff(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_blocked_between(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_following(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_conversation_participant(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_channel_member(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_is_channel_admin(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.sg_can_view_story(uuid, uuid) TO authenticated;

-- =============================================================================
-- SECTION 5: SECURITY & INTEGRITY TRIGGERS
-- =============================================================================

-- 5.1 Atomic first-account developer bootstrap trigger on auth.users
CREATE OR REPLACE FUNCTION public.sg_handle_new_auth_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_base_username   text;
    v_final_username  text;
    v_display         text;
    v_is_first        boolean := false;
    v_locked          boolean := true;
    v_existing_count  bigint := 0;
    v_suffix          integer := 0;
BEGIN
    -- Serialize concurrent signups so two simultaneous signups cannot both claim developer.
    PERFORM pg_advisory_xact_lock(90421001);

    SELECT locked INTO v_locked
    FROM public.system_bootstrap
    WHERE id = 1
    FOR UPDATE;

    SELECT count(*) INTO v_existing_count FROM public.profiles;

    IF COALESCE(v_locked, false) = false AND v_existing_count = 0 THEN
        v_is_first := true;
    END IF;

    v_base_username := lower(regexp_replace(
        COALESCE(NEW.raw_user_meta_data->>'username', split_part(NEW.email, '@', 1), 'user'),
        '[^a-z0-9_]', '', 'g'
    ));
    v_base_username := left(v_base_username, 20);
    IF length(v_base_username) < 3 THEN
        v_base_username := 'user_' || substr(replace(NEW.id::text, '-', ''), 1, 6);
    END IF;

    -- Guarantee collision-free unique username (never aborts signup on duplicate username).
    v_final_username := v_base_username;
    WHILE EXISTS (SELECT 1 FROM public.profiles WHERE lower(username) = lower(v_final_username)) LOOP
        v_suffix := v_suffix + 1;
        v_final_username := left(v_base_username, 18) || '_' || v_suffix::text;
    END LOOP;

    v_display := COALESCE(
        NULLIF(trim(NEW.raw_user_meta_data->>'first_name'), ''),
        NULLIF(trim(NEW.raw_user_meta_data->>'full_name'), ''),
        NULLIF(trim(NEW.raw_user_meta_data->>'display_name'), ''),
        v_final_username
    );

    -- Internal session flag allowing only this trigger to set developer role on bootstrap.
    PERFORM set_config('sg.allow_bootstrap_insert', 'true', true);

    INSERT INTO public.profiles (id, auth_uid, username, first_name, last_name, role, is_developer, is_verified, verified_at, verified_style, verified_color_key)
    VALUES (
        NEW.id,
        NEW.id,
        v_final_username,
        v_display,
        COALESCE(NULLIF(trim(NEW.raw_user_meta_data->>'last_name'), ''), ''),
        CASE WHEN v_is_first THEN 'developer' ELSE 'user' END,
        v_is_first,
        v_is_first,
        CASE WHEN v_is_first THEN now() ELSE NULL END,
        CASE WHEN v_is_first THEN 'developer' ELSE 'seal' END,
        CASE WHEN v_is_first THEN 'purple' ELSE 'blue' END
    )
    ON CONFLICT (id) DO NOTHING;

    PERFORM set_config('sg.allow_bootstrap_insert', 'false', true);

    INSERT INTO public.user_settings (user_id)
    VALUES (NEW.id)
    ON CONFLICT (user_id) DO NOTHING;

    IF v_is_first THEN
        UPDATE public.system_bootstrap
        SET developer_user_id = NEW.id,
            locked = true,
            locked_at = now()
        WHERE id = 1 AND locked = false;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created_sumergram ON auth.users;
CREATE TRIGGER on_auth_user_created_sumergram
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.sg_handle_new_auth_user();

-- 5.2 Block privilege escalation on direct client INSERT into public.profiles
CREATE OR REPLACE FUNCTION public.sg_prevent_profile_insert_escalation()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF current_setting('sg.allow_bootstrap_insert', true) = 'true'
       OR current_setting('role', true) = 'service_role'
       OR public.sg_is_developer(auth.uid()) THEN
        RETURN NEW;
    END IF;

    NEW.role := 'user';
    NEW.is_developer := false;
    NEW.is_verified := false;
    NEW.verified_at := NULL;
    NEW.verified_style := 'seal';
    NEW.verified_color_key := 'blue';
    NEW.is_suspended := false;
    NEW.suspend_reason := NULL;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_profile_insert_escalation ON public.profiles;
CREATE TRIGGER trg_prevent_profile_insert_escalation
    BEFORE INSERT ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.sg_prevent_profile_insert_escalation();

-- 5.3 Block privilege escalation on UPDATE of public.profiles
CREATE OR REPLACE FUNCTION public.sg_protect_profile_privileged_cols()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF current_setting('role', true) = 'service_role'
       OR public.sg_is_developer(auth.uid()) THEN
        NEW.id := OLD.id;
        NEW.created_at := OLD.created_at;
        NEW.updated_at := now();
        RETURN NEW;
    END IF;

    IF NEW.id IS DISTINCT FROM OLD.id
       OR NEW.auth_uid IS DISTINCT FROM OLD.auth_uid
       OR NEW.role IS DISTINCT FROM OLD.role
       OR NEW.is_developer IS DISTINCT FROM OLD.is_developer
       OR NEW.is_verified IS DISTINCT FROM OLD.is_verified
       OR NEW.verified_at IS DISTINCT FROM OLD.verified_at
       OR NEW.verified_style IS DISTINCT FROM OLD.verified_style
       OR NEW.verified_color_key IS DISTINCT FROM OLD.verified_color_key
       OR NEW.is_suspended IS DISTINCT FROM OLD.is_suspended
       OR NEW.suspend_reason IS DISTINCT FROM OLD.suspend_reason
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Only backend administrators can modify privileged profile fields.'
            USING ERRCODE = '42501';
    END IF;

    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_profile_privileged ON public.profiles;
CREATE TRIGGER trg_protect_profile_privileged
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.sg_protect_profile_privileged_cols();

-- 5.4 Protect conversations participants from being swapped on UPDATE
CREATE OR REPLACE FUNCTION public.sg_protect_conversation_participants()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.id IS DISTINCT FROM OLD.id
       OR NEW.user_a IS DISTINCT FROM OLD.user_a
       OR NEW.user_b IS DISTINCT FROM OLD.user_b THEN
        RAISE EXCEPTION 'Conversation participants cannot be changed.'
            USING ERRCODE = '42501';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_conversation_participants ON public.conversations;
CREATE TRIGGER trg_protect_conversation_participants
    BEFORE UPDATE ON public.conversations
    FOR EACH ROW EXECUTE FUNCTION public.sg_protect_conversation_participants();

-- 5.5 Protect stories.views_count from direct client tampering
CREATE OR REPLACE FUNCTION public.sg_protect_story_views_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF current_setting('sg.allow_view_count_update', true) = 'true'
       OR current_setting('role', true) = 'service_role' THEN
        RETURN NEW;
    END IF;
    NEW.views_count := OLD.views_count;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_story_views_count ON public.stories;
CREATE TRIGGER trg_protect_story_views_count
    BEFORE UPDATE ON public.stories
    FOR EACH ROW EXECUTE FUNCTION public.sg_protect_story_views_count();

-- 5.6 Atomic post likes_count & comments_count sync triggers
CREATE OR REPLACE FUNCTION public.sg_sync_post_likes_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.posts SET likes_count = COALESCE(likes_count, 0) + 1 WHERE id = NEW.post_id;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.posts SET likes_count = GREATEST(0, COALESCE(likes_count, 0) - 1) WHERE id = OLD.post_id;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_post_likes_count ON public.post_likes;
CREATE TRIGGER trg_sync_post_likes_count
    AFTER INSERT OR DELETE ON public.post_likes
    FOR EACH ROW EXECUTE FUNCTION public.sg_sync_post_likes_count();

CREATE OR REPLACE FUNCTION public.sg_sync_post_comments_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.posts SET comments_count = COALESCE(comments_count, 0) + 1 WHERE id = NEW.post_id;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.posts SET comments_count = GREATEST(0, COALESCE(comments_count, 0) - 1) WHERE id = OLD.post_id;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_post_comments_count ON public.comments;
CREATE TRIGGER trg_sync_post_comments_count
    AFTER INSERT OR DELETE ON public.comments
    FOR EACH ROW EXECUTE FUNCTION public.sg_sync_post_comments_count();

-- 5.7 Atomic channels.members_count sync trigger
CREATE OR REPLACE FUNCTION public.sg_sync_channel_members_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.channels SET members_count = COALESCE(members_count, 0) + 1 WHERE id = NEW.channel_id;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.channels SET members_count = GREATEST(0, COALESCE(members_count, 0) - 1) WHERE id = OLD.channel_id;
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_channel_members_count ON public.channel_members;
CREATE TRIGGER trg_sync_channel_members_count
    AFTER INSERT OR DELETE ON public.channel_members
    FOR EACH ROW EXECUTE FUNCTION public.sg_sync_channel_members_count();

-- =============================================================================
-- SECTION 6: CLIENT-FACING RPC FUNCTIONS (Exact Kotlin Parameter Names!)
-- =============================================================================

-- 6.1 Username -> email lookup for @username + password sign-in
-- Called by AuthProfileRepository.resolveEmailByUsername(p_username) with allowAnon = true
CREATE OR REPLACE FUNCTION public.resolve_email_by_username(p_username text)
RETURNS text
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_clean  text;
    v_uid    uuid;
    v_email  text;
BEGIN
    v_clean := lower(trim(regexp_replace(COALESCE(p_username, ''), '^@', '')));
    IF length(v_clean) < 3 OR length(v_clean) > 32 THEN
        RETURN NULL;
    END IF;

    SELECT p.id INTO v_uid
    FROM public.profiles p
    WHERE lower(p.username) = v_clean
      AND p.is_suspended = false
    LIMIT 1;

    IF v_uid IS NULL THEN
        RETURN NULL;
    END IF;

    SELECT u.email INTO v_email FROM auth.users u WHERE u.id = v_uid LIMIT 1;
    RETURN v_email;
END;
$$;

REVOKE ALL ON FUNCTION public.resolve_email_by_username(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.resolve_email_by_username(text) TO anon, authenticated;

-- 6.2 Authorized, deduplicated story view recording
-- Called by SocialRepository.markStoryViewed(p_story_id)
CREATE OR REPLACE FUNCTION public.record_story_view(p_story_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid       uuid := auth.uid();
    v_author    uuid;
    v_inserted  integer := 0;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required.' USING ERRCODE = '42501';
    END IF;

    SELECT s.user_id INTO v_author FROM public.stories s WHERE s.id = p_story_id;
    IF v_author IS NULL OR v_author = v_uid THEN
        RETURN false;
    END IF;

    IF NOT public.sg_can_view_story(p_story_id, v_uid) THEN
        RAISE EXCEPTION 'Not authorized to view this story.' USING ERRCODE = '42501';
    END IF;

    INSERT INTO public.story_views (story_id, viewer_id, viewed_at, created_at)
    VALUES (p_story_id, v_uid, now(), now())
    ON CONFLICT (story_id, viewer_id) DO NOTHING;

    GET DIAGNOSTICS v_inserted = ROW_COUNT;

    IF v_inserted > 0 THEN
        PERFORM set_config('sg.allow_view_count_update', 'true', true);
        UPDATE public.stories
        SET views_count = COALESCE(views_count, 0) + 1
        WHERE id = p_story_id;
        PERFORM set_config('sg.allow_view_count_update', 'false', true);
    END IF;

    RETURN v_inserted > 0;
END;
$$;

REVOKE ALL ON FUNCTION public.record_story_view(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.record_story_view(uuid) TO authenticated;

-- 6.3 Strictly owner-only story viewer & reaction list
-- Called by SocialRepository.fetchStoryViewers(p_story_id)
-- Matches all 7 Kotlin fields including `reaction`.
CREATE OR REPLACE FUNCTION public.get_story_viewers(p_story_id uuid)
RETURNS TABLE (
    viewer_id     uuid,
    username      text,
    display_name  text,
    avatar_url    text,
    is_verified   boolean,
    viewed_at     timestamptz,
    reaction      text
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid     uuid := auth.uid();
    v_author  uuid;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required.' USING ERRCODE = '42501';
    END IF;

    SELECT s.user_id INTO v_author FROM public.stories s WHERE s.id = p_story_id;
    IF v_author IS NULL OR v_author <> v_uid THEN
        RAISE EXCEPTION 'Only the story author can inspect story viewers.' USING ERRCODE = '42501';
    END IF;

    RETURN QUERY
    SELECT
        p.id,
        p.username,
        COALESCE(NULLIF(trim(concat_ws(' ', p.first_name, p.last_name)), ''), p.username) AS display_name,
        p.avatar_url,
        p.is_verified,
        sv.viewed_at,
        sr.emoji AS reaction
    FROM public.story_views sv
    JOIN public.profiles p
      ON p.id = sv.viewer_id
    LEFT JOIN public.story_reactions sr
      ON sr.story_id = sv.story_id
     AND sr.user_id = sv.viewer_id
    WHERE sv.story_id = p_story_id
    ORDER BY sv.viewed_at DESC;
END;
$$;

REVOKE ALL ON FUNCTION public.get_story_viewers(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_story_viewers(uuid) TO authenticated;

-- 6.4 Admin RPC: live platform statistics (developer-only)
-- Called by AdminRepository.fetchStats() — returns exact keys Kotlin parses.
CREATE OR REPLACE FUNCTION public.admin_get_stats()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.sg_is_developer(auth.uid()) THEN
        RAISE EXCEPTION 'Developer privileges required.' USING ERRCODE = '42501';
    END IF;

    RETURN jsonb_build_object(
        'total_users',           (SELECT count(*) FROM public.profiles),
        'total_posts',           (SELECT count(*) FROM public.posts),
        'total_stories',         (SELECT count(*) FROM public.stories WHERE expires_at > now()),
        'total_messages',        (SELECT count(*) FROM public.chat_messages),
        'verified_users',        (SELECT count(*) FROM public.profiles WHERE is_verified = true),
        'suspended_users',       (SELECT count(*) FROM public.profiles WHERE is_suspended = true),
        'pending_reports',       (SELECT count(*) FROM public.reports WHERE status IN ('pending', 'open')),
        'pending_verifications', (SELECT count(*) FROM public.verification_requests WHERE status = 'pending'),
        'active_users_24h',      (SELECT count(*) FROM public.profiles WHERE last_seen_at > now() - interval '24 hours'),
        'new_users_7d',          (SELECT count(*) FROM public.profiles WHERE created_at > now() - interval '7 days')
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_get_stats() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_get_stats() TO authenticated;

-- 6.5 Admin RPC: approve / reject / revoke verification atomically (developer-only)
-- Called by AdminRepository.reviewVerification(p_request_id, p_decision, p_note)
CREATE OR REPLACE FUNCTION public.admin_review_verification(
    p_request_id  uuid,
    p_decision    text,
    p_note        text DEFAULT ''
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid          uuid := auth.uid();
    v_target_user  uuid;
BEGIN
    IF NOT public.sg_is_developer(v_uid) THEN
        RAISE EXCEPTION 'Developer privileges required.' USING ERRCODE = '42501';
    END IF;

    IF p_decision NOT IN ('approved', 'rejected', 'revoked') THEN
        RAISE EXCEPTION 'Invalid decision.';
    END IF;

    SELECT user_id INTO v_target_user
    FROM public.verification_requests
    WHERE id = p_request_id;

    IF v_target_user IS NULL THEN
        RAISE EXCEPTION 'Verification request not found.';
    END IF;

    UPDATE public.verification_requests
    SET status = p_decision,
        admin_note = NULLIF(trim(COALESCE(p_note, '')), ''),
        reviewed_by = v_uid,
        reviewed_at = now()
    WHERE id = p_request_id;

    UPDATE public.profiles
    SET is_verified = (p_decision = 'approved'),
        verified_at = CASE WHEN p_decision = 'approved' THEN now() ELSE NULL END
    WHERE id = v_target_user;

    INSERT INTO public.admin_audit_logs (admin_id, action, target_type, target_id, details)
    VALUES (
        v_uid,
        'verification_' || p_decision,
        'profile',
        v_target_user::text,
        COALESCE(NULLIF(trim(p_note), ''), 'Request ' || p_request_id::text)
    );

    INSERT INTO public.notifications (recipient_id, actor_id, type, title, content, reference_id)
    VALUES (
        v_target_user,
        v_uid,
        'verification',
        CASE p_decision
            WHEN 'approved' THEN 'Verification Approved'
            WHEN 'rejected' THEN 'Verification Update'
            ELSE 'Verification Revoked'
        END,
        CASE p_decision
            WHEN 'approved' THEN 'Your SumerGram account is now officially verified.'
            ELSE COALESCE(NULLIF(trim(p_note), ''), 'Your verification status has been updated.')
        END,
        p_request_id::text
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_review_verification(uuid, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_review_verification(uuid, text, text) TO authenticated;

-- 6.6 Admin RPC: suspend / unsuspend account atomically (developer-only)
-- Called by AdminRepository.setUserSuspension(p_target_user_id, p_suspended, p_reason)
CREATE OR REPLACE FUNCTION public.admin_set_user_suspension(
    p_target_user_id  uuid,
    p_suspended       boolean,
    p_reason          text DEFAULT ''
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid  uuid := auth.uid();
BEGIN
    IF NOT public.sg_is_developer(v_uid) THEN
        RAISE EXCEPTION 'Developer privileges required.' USING ERRCODE = '42501';
    END IF;

    IF p_target_user_id = v_uid THEN
        RAISE EXCEPTION 'Cannot suspend the primary developer account.';
    END IF;

    IF EXISTS (SELECT 1 FROM public.profiles WHERE id = p_target_user_id AND role = 'developer') THEN
        RAISE EXCEPTION 'Cannot suspend a developer account.';
    END IF;

    UPDATE public.profiles
    SET is_suspended = p_suspended,
        suspend_reason = CASE WHEN p_suspended THEN NULLIF(trim(COALESCE(p_reason, '')), '') ELSE NULL END
    WHERE id = p_target_user_id;

    INSERT INTO public.admin_audit_logs (admin_id, action, target_type, target_id, details)
    VALUES (
        v_uid,
        CASE WHEN p_suspended THEN 'suspend_user' ELSE 'unsuspend_user' END,
        'profile',
        p_target_user_id::text,
        COALESCE(trim(p_reason), '')
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_set_user_suspension(uuid, boolean, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_user_suspension(uuid, boolean, text) TO authenticated;

-- =============================================================================
-- SECTION 7: ENABLE RLS & ZERO-TRUST POLICIES (ALL 25 TABLES)
-- =============================================================================

ALTER TABLE public.system_bootstrap       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_settings          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follows                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocks                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.posts                  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_likes             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.comments               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saved_posts            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_views            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_reactions        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_reactions      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channels               ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channel_members        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channel_messages       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_logs              ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_tokens          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.verification_requests  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_config             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs       ENABLE ROW LEVEL SECURITY;

-- 7.1 system_bootstrap (deny all client access)
DROP POLICY IF EXISTS sg_bootstrap_deny_all ON public.system_bootstrap;
CREATE POLICY sg_bootstrap_deny_all ON public.system_bootstrap
    FOR ALL TO authenticated, anon USING (false) WITH CHECK (false);

-- 7.2 profiles (authenticated read; self insert/update; developer update; no client delete)
DROP POLICY IF EXISTS sg_profiles_select_auth ON public.profiles;
CREATE POLICY sg_profiles_select_auth ON public.profiles
    FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS sg_profiles_insert_own ON public.profiles;
CREATE POLICY sg_profiles_insert_own ON public.profiles
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = id);

DROP POLICY IF EXISTS sg_profiles_update_own_or_dev ON public.profiles;
CREATE POLICY sg_profiles_update_own_or_dev ON public.profiles
    FOR UPDATE TO authenticated
    USING (auth.uid() = id OR public.sg_is_developer(auth.uid()))
    WITH CHECK (auth.uid() = id OR public.sg_is_developer(auth.uid()));

-- 7.3 user_settings (strictly owner only)
DROP POLICY IF EXISTS sg_user_settings_own ON public.user_settings;
CREATE POLICY sg_user_settings_own ON public.user_settings
    FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 7.4 follows
DROP POLICY IF EXISTS sg_follows_select_auth ON public.follows;
CREATE POLICY sg_follows_select_auth ON public.follows
    FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS sg_follows_insert_own ON public.follows;
CREATE POLICY sg_follows_insert_own ON public.follows
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = follower_id AND follower_id <> following_id);

DROP POLICY IF EXISTS sg_follows_delete_own ON public.follows;
CREATE POLICY sg_follows_delete_own ON public.follows
    FOR DELETE TO authenticated
    USING (auth.uid() = follower_id);

-- 7.5 blocks (strictly blocker manages own blocks)
DROP POLICY IF EXISTS sg_blocks_select_own ON public.blocks;
CREATE POLICY sg_blocks_select_own ON public.blocks
    FOR SELECT TO authenticated USING (auth.uid() = blocker_id);

DROP POLICY IF EXISTS sg_blocks_insert_own ON public.blocks;
CREATE POLICY sg_blocks_insert_own ON public.blocks
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = blocker_id AND blocker_id <> blocked_id);

DROP POLICY IF EXISTS sg_blocks_delete_own ON public.blocks;
CREATE POLICY sg_blocks_delete_own ON public.blocks
    FOR DELETE TO authenticated USING (auth.uid() = blocker_id);

-- 7.6 posts (visibility-aware read; owner write; owner or developer delete)
DROP POLICY IF EXISTS sg_posts_select_auth ON public.posts;
CREATE POLICY sg_posts_select_auth ON public.posts
    FOR SELECT TO authenticated
    USING (
        auth.uid() = user_id
        OR public.sg_is_developer(auth.uid())
        OR (
            NOT public.sg_is_blocked_between(user_id, auth.uid())
            AND (
                visibility = 'public'
                OR (visibility = 'followers' AND public.sg_is_following(auth.uid(), user_id))
            )
        )
    );

DROP POLICY IF EXISTS sg_posts_insert_own ON public.posts;
CREATE POLICY sg_posts_insert_own ON public.posts
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_posts_update_own ON public.posts;
CREATE POLICY sg_posts_update_own ON public.posts
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_posts_delete_own_or_dev ON public.posts;
CREATE POLICY sg_posts_delete_own_or_dev ON public.posts
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- 7.7 post_likes
DROP POLICY IF EXISTS sg_post_likes_select_auth ON public.post_likes;
CREATE POLICY sg_post_likes_select_auth ON public.post_likes
    FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS sg_post_likes_insert_own ON public.post_likes;
CREATE POLICY sg_post_likes_insert_own ON public.post_likes
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_post_likes_delete_own ON public.post_likes;
CREATE POLICY sg_post_likes_delete_own ON public.post_likes
    FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- 7.8 comments
DROP POLICY IF EXISTS sg_comments_select_auth ON public.comments;
CREATE POLICY sg_comments_select_auth ON public.comments
    FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS sg_comments_insert_own ON public.comments;
CREATE POLICY sg_comments_insert_own ON public.comments
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_comments_delete_own_or_dev ON public.comments;
CREATE POLICY sg_comments_delete_own_or_dev ON public.comments
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- 7.9 saved_posts (strictly private to owner)
DROP POLICY IF EXISTS sg_saved_posts_select_own ON public.saved_posts;
CREATE POLICY sg_saved_posts_select_own ON public.saved_posts
    FOR SELECT TO authenticated USING (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_saved_posts_insert_own ON public.saved_posts;
CREATE POLICY sg_saved_posts_insert_own ON public.saved_posts
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_saved_posts_delete_own ON public.saved_posts;
CREATE POLICY sg_saved_posts_delete_own ON public.saved_posts
    FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- 7.10 stories (strict privacy + block enforcement)
DROP POLICY IF EXISTS sg_stories_select_strict ON public.stories;
CREATE POLICY sg_stories_select_strict ON public.stories
    FOR SELECT TO authenticated
    USING (public.sg_can_view_story(id, auth.uid()));

DROP POLICY IF EXISTS sg_stories_insert_own ON public.stories;
CREATE POLICY sg_stories_insert_own ON public.stories
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_stories_delete_own_or_dev ON public.stories;
CREATE POLICY sg_stories_delete_own_or_dev ON public.stories
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- 7.11 story_views (STRICT owner-only SELECT; viewer sees own "viewed" marker via RPC or self?
-- Wait: fetchMyViewedStories queries `viewer_id=eq.<me>`! Allow viewer to read ONLY own rows
-- AND story owner to read rows for their own stories — viewers can NEVER see OTHER viewers!)
DROP POLICY IF EXISTS sg_story_views_select_strict ON public.story_views;
CREATE POLICY sg_story_views_select_strict ON public.story_views
    FOR SELECT TO authenticated
    USING (
        auth.uid() = viewer_id
        OR EXISTS (
            SELECT 1 FROM public.stories s
            WHERE s.id = story_id AND s.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS sg_story_views_insert_authorized ON public.story_views;
CREATE POLICY sg_story_views_insert_authorized ON public.story_views
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = viewer_id
        AND public.sg_can_view_story(story_id, auth.uid())
        AND NOT EXISTS (
            SELECT 1 FROM public.stories s
            WHERE s.id = story_id AND s.user_id = auth.uid()
        )
    );

-- 7.12 story_reactions (supports merge-duplicates UPSERT via INSERT + UPDATE)
DROP POLICY IF EXISTS sg_story_reactions_select ON public.story_reactions;
CREATE POLICY sg_story_reactions_select ON public.story_reactions
    FOR SELECT TO authenticated
    USING (
        auth.uid() = user_id
        OR EXISTS (
            SELECT 1 FROM public.stories s
            WHERE s.id = story_id AND s.user_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS sg_story_reactions_insert ON public.story_reactions;
CREATE POLICY sg_story_reactions_insert ON public.story_reactions
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = user_id
        AND public.sg_can_view_story(story_id, auth.uid())
    );

DROP POLICY IF EXISTS sg_story_reactions_update ON public.story_reactions;
CREATE POLICY sg_story_reactions_update ON public.story_reactions
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id AND public.sg_can_view_story(story_id, auth.uid()));

DROP POLICY IF EXISTS sg_story_reactions_delete ON public.story_reactions;
CREATE POLICY sg_story_reactions_delete ON public.story_reactions
    FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- 7.13 conversations (strictly participants; includes DELETE for deleteConversation)
DROP POLICY IF EXISTS sg_conversations_select_part ON public.conversations;
CREATE POLICY sg_conversations_select_part ON public.conversations
    FOR SELECT TO authenticated
    USING (auth.uid() = user_a OR auth.uid() = user_b);

DROP POLICY IF EXISTS sg_conversations_insert_part ON public.conversations;
CREATE POLICY sg_conversations_insert_part ON public.conversations
    FOR INSERT TO authenticated
    WITH CHECK ((auth.uid() = user_a OR auth.uid() = user_b) AND user_a <> user_b);

DROP POLICY IF EXISTS sg_conversations_update_part ON public.conversations;
CREATE POLICY sg_conversations_update_part ON public.conversations
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_a OR auth.uid() = user_b)
    WITH CHECK (auth.uid() = user_a OR auth.uid() = user_b);

DROP POLICY IF EXISTS sg_conversations_delete_part ON public.conversations;
CREATE POLICY sg_conversations_delete_part ON public.conversations
    FOR DELETE TO authenticated
    USING (auth.uid() = user_a OR auth.uid() = user_b);

-- 7.14 chat_messages (strictly conversation participants)
DROP POLICY IF EXISTS sg_chat_messages_select_part ON public.chat_messages;
CREATE POLICY sg_chat_messages_select_part ON public.chat_messages
    FOR SELECT TO authenticated
    USING (public.sg_is_conversation_participant(conversation_id, auth.uid()));

DROP POLICY IF EXISTS sg_chat_messages_insert_part ON public.chat_messages;
CREATE POLICY sg_chat_messages_insert_part ON public.chat_messages
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = sender_id
        AND public.sg_is_conversation_participant(conversation_id, auth.uid())
    );

DROP POLICY IF EXISTS sg_chat_messages_update_part ON public.chat_messages;
CREATE POLICY sg_chat_messages_update_part ON public.chat_messages
    FOR UPDATE TO authenticated
    USING (public.sg_is_conversation_participant(conversation_id, auth.uid()))
    WITH CHECK (public.sg_is_conversation_participant(conversation_id, auth.uid()));

DROP POLICY IF EXISTS sg_chat_messages_delete_sender ON public.chat_messages;
CREATE POLICY sg_chat_messages_delete_sender ON public.chat_messages
    FOR DELETE TO authenticated
    USING (
        auth.uid() = sender_id
        AND public.sg_is_conversation_participant(conversation_id, auth.uid())
    );

-- 7.15 message_reactions (strictly conversation participants)
DROP POLICY IF EXISTS sg_message_reactions_select ON public.message_reactions;
CREATE POLICY sg_message_reactions_select ON public.message_reactions
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.chat_messages m
            WHERE m.id = message_id
              AND public.sg_is_conversation_participant(m.conversation_id, auth.uid())
        )
    );

DROP POLICY IF EXISTS sg_message_reactions_insert ON public.message_reactions;
CREATE POLICY sg_message_reactions_insert ON public.message_reactions
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = user_id
        AND EXISTS (
            SELECT 1 FROM public.chat_messages m
            WHERE m.id = message_id
              AND public.sg_is_conversation_participant(m.conversation_id, auth.uid())
        )
    );

DROP POLICY IF EXISTS sg_message_reactions_delete ON public.message_reactions;
CREATE POLICY sg_message_reactions_delete ON public.message_reactions
    FOR DELETE TO authenticated USING (auth.uid() = user_id);

-- 7.16 channels
DROP POLICY IF EXISTS sg_channels_select_auth ON public.channels;
CREATE POLICY sg_channels_select_auth ON public.channels
    FOR SELECT TO authenticated
    USING (
        NOT is_private
        OR owner_id = auth.uid()
        OR public.sg_is_channel_member(id, auth.uid())
    );

DROP POLICY IF EXISTS sg_channels_insert_owner ON public.channels;
CREATE POLICY sg_channels_insert_owner ON public.channels
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = owner_id);

DROP POLICY IF EXISTS sg_channels_update_admin ON public.channels;
CREATE POLICY sg_channels_update_admin ON public.channels
    FOR UPDATE TO authenticated
    USING (public.sg_is_channel_admin(id, auth.uid()))
    WITH CHECK (public.sg_is_channel_admin(id, auth.uid()));

DROP POLICY IF EXISTS sg_channels_delete_owner_or_dev ON public.channels;
CREATE POLICY sg_channels_delete_owner_or_dev ON public.channels
    FOR DELETE TO authenticated
    USING (auth.uid() = owner_id OR public.sg_is_developer(auth.uid()));

-- 7.17 channel_members (recursion-safe)
DROP POLICY IF EXISTS sg_channel_members_select_auth ON public.channel_members;
CREATE POLICY sg_channel_members_select_auth ON public.channel_members
    FOR SELECT TO authenticated
    USING (
        user_id = auth.uid()
        OR public.sg_is_channel_member(channel_id, auth.uid())
        OR EXISTS (
            SELECT 1 FROM public.channels c
            WHERE c.id = channel_id AND NOT c.is_private
        )
    );

DROP POLICY IF EXISTS sg_channel_members_insert_auth ON public.channel_members;
CREATE POLICY sg_channel_members_insert_auth ON public.channel_members
    FOR INSERT TO authenticated
    WITH CHECK (
        (
            user_id = auth.uid()
            AND lower(role) = 'member'
            AND EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND NOT c.is_private)
        )
        OR (
            user_id = auth.uid()
            AND lower(role) = 'owner'
            AND EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND c.owner_id = auth.uid())
        )
        OR (
            lower(role) <> 'owner'
            AND public.sg_is_channel_admin(channel_id, auth.uid())
        )
    );

DROP POLICY IF EXISTS sg_channel_members_update_admin ON public.channel_members;
CREATE POLICY sg_channel_members_update_admin ON public.channel_members
    FOR UPDATE TO authenticated
    USING (public.sg_is_channel_admin(channel_id, auth.uid()))
    WITH CHECK (
        lower(role) <> 'owner'
        AND public.sg_is_channel_admin(channel_id, auth.uid())
    );

DROP POLICY IF EXISTS sg_channel_members_delete_self_or_admin ON public.channel_members;
CREATE POLICY sg_channel_members_delete_self_or_admin ON public.channel_members
    FOR DELETE TO authenticated
    USING (user_id = auth.uid() OR public.sg_is_channel_admin(channel_id, auth.uid()));

-- 7.18 channel_messages
DROP POLICY IF EXISTS sg_channel_messages_select_auth ON public.channel_messages;
CREATE POLICY sg_channel_messages_select_auth ON public.channel_messages
    FOR SELECT TO authenticated
    USING (
        public.sg_is_channel_member(channel_id, auth.uid())
        OR EXISTS (
            SELECT 1 FROM public.channels c
            WHERE c.id = channel_id AND NOT c.is_private
        )
    );

DROP POLICY IF EXISTS sg_channel_messages_insert_member ON public.channel_messages;
CREATE POLICY sg_channel_messages_insert_member ON public.channel_messages
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = sender_id
        AND public.sg_is_channel_member(channel_id, auth.uid())
    );

DROP POLICY IF EXISTS sg_channel_messages_update_admin_or_sender ON public.channel_messages;
CREATE POLICY sg_channel_messages_update_admin_or_sender ON public.channel_messages
    FOR UPDATE TO authenticated
    USING (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid()))
    WITH CHECK (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid()));

DROP POLICY IF EXISTS sg_channel_messages_delete_admin_or_sender ON public.channel_messages;
CREATE POLICY sg_channel_messages_delete_admin_or_sender ON public.channel_messages
    FOR DELETE TO authenticated
    USING (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid()));

-- 7.19 call_logs (caller OR callee may insert/view/update; fixes incoming declined logs!)
DROP POLICY IF EXISTS sg_call_logs_select ON public.call_logs;
CREATE POLICY sg_call_logs_select ON public.call_logs
    FOR SELECT TO authenticated
    USING (auth.uid() = caller_id OR auth.uid() = callee_id);

DROP POLICY IF EXISTS sg_call_logs_insert ON public.call_logs;
CREATE POLICY sg_call_logs_insert ON public.call_logs
    FOR INSERT TO authenticated
    WITH CHECK (
        (auth.uid() = caller_id OR auth.uid() = callee_id)
        AND caller_id <> callee_id
    );

DROP POLICY IF EXISTS sg_call_logs_update ON public.call_logs;
CREATE POLICY sg_call_logs_update ON public.call_logs
    FOR UPDATE TO authenticated
    USING (auth.uid() = caller_id OR auth.uid() = callee_id)
    WITH CHECK (auth.uid() = caller_id OR auth.uid() = callee_id);

-- 7.20 device_tokens (strictly owner)
DROP POLICY IF EXISTS sg_device_tokens_own ON public.device_tokens;
CREATE POLICY sg_device_tokens_own ON public.device_tokens
    FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- 7.21 notifications (recipient reads/updates/deletes; actor/self/dev can insert)
DROP POLICY IF EXISTS sg_notifications_select_own ON public.notifications;
CREATE POLICY sg_notifications_select_own ON public.notifications
    FOR SELECT TO authenticated USING (auth.uid() = recipient_id);

DROP POLICY IF EXISTS sg_notifications_insert_own_or_actor ON public.notifications;
CREATE POLICY sg_notifications_insert_own_or_actor ON public.notifications
    FOR INSERT TO authenticated
    WITH CHECK (
        auth.uid() = recipient_id
        OR auth.uid() = actor_id
        OR public.sg_is_developer(auth.uid())
    );

DROP POLICY IF EXISTS sg_notifications_update_own ON public.notifications;
CREATE POLICY sg_notifications_update_own ON public.notifications
    FOR UPDATE TO authenticated
    USING (auth.uid() = recipient_id)
    WITH CHECK (auth.uid() = recipient_id);

DROP POLICY IF EXISTS sg_notifications_delete_own ON public.notifications;
CREATE POLICY sg_notifications_delete_own ON public.notifications
    FOR DELETE TO authenticated USING (auth.uid() = recipient_id);

-- 7.22 reports
DROP POLICY IF EXISTS sg_reports_insert_own ON public.reports;
CREATE POLICY sg_reports_insert_own ON public.reports
    FOR INSERT TO authenticated WITH CHECK (auth.uid() = reporter_id);

DROP POLICY IF EXISTS sg_reports_select_own_or_dev ON public.reports;
CREATE POLICY sg_reports_select_own_or_dev ON public.reports
    FOR SELECT TO authenticated
    USING (auth.uid() = reporter_id OR public.sg_is_developer(auth.uid()));

DROP POLICY IF EXISTS sg_reports_update_dev ON public.reports;
CREATE POLICY sg_reports_update_dev ON public.reports
    FOR UPDATE TO authenticated
    USING (public.sg_is_developer(auth.uid()))
    WITH CHECK (public.sg_is_developer(auth.uid()));

-- 7.23 verification_requests
DROP POLICY IF EXISTS sg_verif_insert_own ON public.verification_requests;
CREATE POLICY sg_verif_insert_own ON public.verification_requests
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = user_id AND status = 'pending');

DROP POLICY IF EXISTS sg_verif_select_own_or_dev ON public.verification_requests;
CREATE POLICY sg_verif_select_own_or_dev ON public.verification_requests
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- 7.24 app_config (authenticated read; developer-only update)
DROP POLICY IF EXISTS sg_app_config_read_auth ON public.app_config;
CREATE POLICY sg_app_config_read_auth ON public.app_config
    FOR SELECT TO authenticated USING (true);

DROP POLICY IF EXISTS sg_app_config_write_dev ON public.app_config;
CREATE POLICY sg_app_config_write_dev ON public.app_config
    FOR UPDATE TO authenticated
    USING (public.sg_is_developer(auth.uid()))
    WITH CHECK (public.sg_is_developer(auth.uid()));

-- 7.25 admin_audit_logs (append-only, developer-only)
DROP POLICY IF EXISTS sg_audit_select_dev ON public.admin_audit_logs;
CREATE POLICY sg_audit_select_dev ON public.admin_audit_logs
    FOR SELECT TO authenticated
    USING (public.sg_is_developer(auth.uid()));

DROP POLICY IF EXISTS sg_audit_insert_dev ON public.admin_audit_logs;
CREATE POLICY sg_audit_insert_dev ON public.admin_audit_logs
    FOR INSERT TO authenticated
    WITH CHECK (public.sg_is_developer(auth.uid()) AND auth.uid() = admin_id);

-- =============================================================================
-- SECTION 8: REVOKE ANON ACCESS ON ALL APPLICATION TABLES
-- =============================================================================
-- Note: `anon` can ONLY call `public.resolve_email_by_username(text)` for login.
REVOKE ALL ON TABLE
    public.system_bootstrap,
    public.profiles,
    public.user_settings,
    public.follows,
    public.blocks,
    public.posts,
    public.post_likes,
    public.comments,
    public.saved_posts,
    public.stories,
    public.story_views,
    public.story_reactions,
    public.conversations,
    public.chat_messages,
    public.message_reactions,
    public.channels,
    public.channel_members,
    public.channel_messages,
    public.call_logs,
    public.device_tokens,
    public.notifications,
    public.reports,
    public.verification_requests,
    public.app_config,
    public.admin_audit_logs
FROM anon;

-- =============================================================================
-- SECTION 9: STORAGE BUCKETS & LEAST-PRIVILEGE POLICIES
-- =============================================================================
-- Exact upload paths verified in Kotlin:
--   • avatars     : <uid>/avatar_<uuid>.jpg , <uid>/cover_<uuid>.jpg
--   • post-media  : <uid>/<uuid>.(jpg|mp4)
--   • story-media : <uid>/story_<uuid>.(jpg|mp4)
--   • chat-media  : <conversation_id>/<uuid>.(jpg|mp4|m4a|pdf)
--                   <conversation_id>/voice_<uuid>.m4a
--                   channels/<channel_id>/<uuid>.(jpg|mp4)
--
-- IMPORTANT: SupabaseHttpClient.kt currently returns `/storage/v1/object/public/...`.
-- Therefore `public = true` is required for the current Android client to load media
-- via Coil/Media3 without code changes. Switching `chat-media` to `public = false`
-- requires updating the Android app to request Signed URLs.

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('avatars',     'avatars',     true, 15728640, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('post-media',  'post-media',  true, 52428800, ARRAY['image/jpeg', 'image/png', 'image/webp', 'video/mp4', 'video/quicktime', 'video/webm']),
    ('story-media', 'story-media', true, 52428800, ARRAY['image/jpeg', 'image/png', 'image/webp', 'video/mp4', 'video/quicktime', 'video/webm']),
    ('chat-media',  'chat-media',  true, 52428800, ARRAY['image/jpeg', 'image/png', 'image/webp', 'video/mp4', 'video/quicktime', 'video/webm', 'audio/mp4', 'audio/aac', 'audio/mpeg', 'application/pdf'])
ON CONFLICT (id) DO NOTHING;

-- avatars
DROP POLICY IF EXISTS sg_avatars_read_auth   ON storage.objects;
DROP POLICY IF EXISTS sg_avatars_insert_own  ON storage.objects;
DROP POLICY IF EXISTS sg_avatars_update_own  ON storage.objects;
DROP POLICY IF EXISTS sg_avatars_delete_own  ON storage.objects;

CREATE POLICY sg_avatars_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'avatars');
CREATE POLICY sg_avatars_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_avatars_update_own ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
    WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_avatars_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

-- post-media
DROP POLICY IF EXISTS sg_post_media_read_auth   ON storage.objects;
DROP POLICY IF EXISTS sg_post_media_insert_own  ON storage.objects;
DROP POLICY IF EXISTS sg_post_media_update_own  ON storage.objects;
DROP POLICY IF EXISTS sg_post_media_delete_own  ON storage.objects;

CREATE POLICY sg_post_media_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'post-media');
CREATE POLICY sg_post_media_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_post_media_update_own ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text)
    WITH CHECK (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_post_media_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text);

-- story-media
DROP POLICY IF EXISTS sg_story_media_read_auth   ON storage.objects;
DROP POLICY IF EXISTS sg_story_media_insert_own  ON storage.objects;
DROP POLICY IF EXISTS sg_story_media_update_own  ON storage.objects;
DROP POLICY IF EXISTS sg_story_media_delete_own  ON storage.objects;

CREATE POLICY sg_story_media_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'story-media');
CREATE POLICY sg_story_media_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_story_media_update_own ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text)
    WITH CHECK (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY sg_story_media_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text);

-- chat-media (DM participants & channel members; includes UPDATE for x-upsert: true)
DROP POLICY IF EXISTS sg_chat_media_read_member   ON storage.objects;
DROP POLICY IF EXISTS sg_chat_media_insert_member ON storage.objects;
DROP POLICY IF EXISTS sg_chat_media_update_member ON storage.objects;

CREATE POLICY sg_chat_media_read_member ON storage.objects
    FOR SELECT TO authenticated
    USING (
        bucket_id = 'chat-media'
        AND (
            (
                (storage.foldername(name))[1] = 'channels'
                AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND (
                    public.sg_is_channel_member(((storage.foldername(name))[2])::uuid, auth.uid())
                    OR EXISTS (
                        SELECT 1 FROM public.channels c
                        WHERE c.id = ((storage.foldername(name))[2])::uuid AND NOT c.is_private
                    )
                )
            )
            OR (
                (storage.foldername(name))[1] <> 'channels'
                AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_conversation_participant(((storage.foldername(name))[1])::uuid, auth.uid())
            )
        )
    );

CREATE POLICY sg_chat_media_insert_member ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (
        bucket_id = 'chat-media'
        AND (
            (
                (storage.foldername(name))[1] = 'channels'
                AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_channel_member(((storage.foldername(name))[2])::uuid, auth.uid())
            )
            OR (
                (storage.foldername(name))[1] <> 'channels'
                AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_conversation_participant(((storage.foldername(name))[1])::uuid, auth.uid())
            )
        )
    );

CREATE POLICY sg_chat_media_update_member ON storage.objects
    FOR UPDATE TO authenticated
    USING (
        bucket_id = 'chat-media'
        AND (
            (
                (storage.foldername(name))[1] = 'channels'
                AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_channel_member(((storage.foldername(name))[2])::uuid, auth.uid())
            )
            OR (
                (storage.foldername(name))[1] <> 'channels'
                AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_conversation_participant(((storage.foldername(name))[1])::uuid, auth.uid())
            )
        )
    )
    WITH CHECK (
        bucket_id = 'chat-media'
        AND (
            (
                (storage.foldername(name))[1] = 'channels'
                AND (storage.foldername(name))[2] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_channel_member(((storage.foldername(name))[2])::uuid, auth.uid())
            )
            OR (
                (storage.foldername(name))[1] <> 'channels'
                AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_conversation_participant(((storage.foldername(name))[1])::uuid, auth.uid())
            )
        )
    );

-- =============================================================================
-- SECTION 10: REALTIME PUBLICATION
-- =============================================================================
-- SupabaseRealtimeClient.kt subscribes to `postgres_changes` on:
--   chat_messages, channel_messages, notifications, app_config
-- Plus broadcasts (no SQL table needed):
--   realtime:calls:<user_id>          (event: voice_call)
--   realtime:typing:<conversation_id> (event: typing)
DO $$
DECLARE
    t text;
BEGIN
    IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
        FOREACH t IN ARRAY ARRAY[
            'chat_messages',
            'channel_messages',
            'notifications',
            'app_config',
            'conversations',
            'message_reactions',
            'story_reactions',
            'call_logs'
        ] LOOP
            IF NOT EXISTS (
                SELECT 1 FROM pg_publication_tables
                WHERE pubname = 'supabase_realtime'
                  AND schemaname = 'public'
                  AND tablename = t
            ) THEN
                EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', t);
            END IF;
        END LOOP;
    ELSE
        RAISE NOTICE 'Publication supabase_realtime not found — enable Realtime in Supabase Dashboard.';
    END IF;
END $$;

-- =============================================================================
-- SECTION 11: READ-ONLY VERIFICATION QUERIES
-- =============================================================================
-- Expect: 25 tables, all with rls_enabled = true.
SELECT tablename, rowsecurity AS rls_enabled
FROM pg_tables
WHERE schemaname = 'public'
  AND tablename IN (
      'system_bootstrap', 'profiles', 'user_settings', 'follows', 'blocks',
      'posts', 'post_likes', 'comments', 'saved_posts',
      'stories', 'story_views', 'story_reactions',
      'conversations', 'chat_messages', 'message_reactions',
      'channels', 'channel_members', 'channel_messages',
      'call_logs', 'device_tokens', 'notifications',
      'reports', 'verification_requests', 'app_config', 'admin_audit_logs'
  )
ORDER BY tablename;

-- Expect: 4 buckets (avatars, post-media, story-media, chat-media).
SELECT id, name, public, file_size_limit
FROM storage.buckets
WHERE id IN ('avatars', 'post-media', 'story-media', 'chat-media')
ORDER BY id;

-- Expect: 8 tables in supabase_realtime publication.
SELECT tablename
FROM pg_publication_tables
WHERE pubname = 'supabase_realtime'
  AND schemaname = 'public'
ORDER BY tablename;

-- Expect: 6 client-facing RPC functions.
SELECT routine_name
FROM information_schema.routines
WHERE routine_schema = 'public'
  AND routine_name IN (
      'resolve_email_by_username',
      'record_story_view',
      'get_story_viewers',
      'admin_get_stats',
      'admin_review_verification',
      'admin_set_user_suspension'
  )
ORDER BY routine_name;

-- Expect: trigger on auth.users present (`on_auth_user_created_sumergram`).
SELECT trigger_name, event_object_schema, event_object_table
FROM information_schema.triggers
WHERE trigger_name = 'on_auth_user_created_sumergram';

-- Check bootstrap lock status (locked = false until first user signs up).
SELECT id, locked, developer_user_id, locked_at
FROM public.system_bootstrap;

-- Optional Edge Function required by Admin Dashboard -> Database Migration Center:
--   Deploy `db-migration-runner` as a Supabase Edge Function that validates the caller JWT,
--   verifies `profiles.role = 'developer' OR profiles.is_developer = true`, enforces dry-run /
--   size / destructive-statement guards server-side, and executes migrations using server-side
--   service credentials (NEVER embedded in the Android APK).
