-- =============================================================================
-- SumerGram — 004: Unified Complete Schema Migration (Idempotent & Safe)
-- Project ID: ukpmzhnmahlwvixblqfr
--
-- SAFETY NOTICE:
--   • 100% NON-DESTRUCTIVE: NO DROP TABLE, NO TRUNCATE, NO DELETE of user data.
--   • Take a database backup / snapshot before running in Supabase SQL Editor.
--   • Safe to run repeatedly (IF NOT EXISTS / ADD COLUMN IF NOT EXISTS).
--   • Extends the existing 14 tables and adds only minimal essential tables.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Core Profiles & Role / Verification Protection
-- -----------------------------------------------------------------------------
ALTER TABLE public.profiles
    ADD COLUMN IF NOT EXISTS role text NOT NULL DEFAULT 'user',
    ADD COLUMN IF NOT EXISTS is_verified boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS verified_at timestamptz,
    ADD COLUMN IF NOT EXISTS is_suspended boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS suspend_reason text,
    ADD COLUMN IF NOT EXISTS last_seen_at timestamptz DEFAULT now(),
    ADD COLUMN IF NOT EXISTS updated_at timestamptz DEFAULT now();

-- Single-row atomic lock guaranteeing ONLY the very first user ever becomes developer.
CREATE TABLE IF NOT EXISTS public.system_bootstrap (
    id smallint PRIMARY KEY CHECK (id = 1),
    developer_user_id uuid UNIQUE REFERENCES auth.users(id) ON DELETE SET NULL,
    locked boolean NOT NULL DEFAULT false,
    locked_at timestamptz
);

INSERT INTO public.system_bootstrap (id, locked)
VALUES (1, false)
ON CONFLICT (id) DO NOTHING;

-- Helper: returns true strictly if caller has role = 'developer' in profiles.
CREATE OR REPLACE FUNCTION public.sg_is_developer(p_user_id uuid DEFAULT auth.uid())
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles p
        WHERE p.id = COALESCE(p_user_id, auth.uid())
          AND p.role = 'developer'
          AND p.is_suspended = false
    );
$$;

-- Helper: returns true if caller is developer or moderator.
CREATE OR REPLACE FUNCTION public.sg_is_staff(p_user_id uuid DEFAULT auth.uid())
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles p
        WHERE p.id = COALESCE(p_user_id, auth.uid())
          AND p.role IN ('developer', 'admin', 'moderator')
          AND p.is_suspended = false
    );
$$;

-- Atomic first-account bootstrap trigger (protected by transaction advisory lock).
CREATE OR REPLACE FUNCTION public.sg_handle_new_auth_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_username text;
    v_display  text;
    v_is_first boolean := false;
    v_locked   boolean := true;
    v_existing_count bigint := 0;
BEGIN
    PERFORM pg_advisory_xact_lock(90421001);

    SELECT locked INTO v_locked FROM public.system_bootstrap WHERE id = 1 FOR UPDATE;
    SELECT count(*) INTO v_existing_count FROM public.profiles;

    IF COALESCE(v_locked, false) = false AND v_existing_count = 0 THEN
        v_is_first := true;
    END IF;

    v_username := lower(regexp_replace(
        COALESCE(NEW.raw_user_meta_data->>'username', split_part(NEW.email, '@', 1), 'user'),
        '[^a-z0-9_]', '', 'g'
    ));
    IF length(v_username) < 3 THEN
        v_username := 'user_' || substr(replace(NEW.id::text, '-', ''), 1, 6);
    END IF;

    v_display := COALESCE(
        NULLIF(trim(NEW.raw_user_meta_data->>'display_name'), ''),
        NULLIF(trim(NEW.raw_user_meta_data->>'full_name'), ''),
        v_username
    );

    INSERT INTO public.profiles (id, username, display_name, role, is_verified, verified_at)
    VALUES (
        NEW.id,
        v_username,
        v_display,
        CASE WHEN v_is_first THEN 'developer' ELSE 'user' END,
        v_is_first,
        CASE WHEN v_is_first THEN now() ELSE NULL END
    )
    ON CONFLICT (id) DO NOTHING;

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

-- Prevent regular users from modifying privileged columns (role, is_verified, is_suspended).
CREATE OR REPLACE FUNCTION public.sg_protect_profile_privileged_cols()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF current_setting('role', true) = 'service_role' OR public.sg_is_developer(auth.uid()) THEN
        NEW.updated_at := now();
        RETURN NEW;
    END IF;

    IF NEW.role IS DISTINCT FROM OLD.role
       OR NEW.is_verified IS DISTINCT FROM OLD.is_verified
       OR NEW.verified_at IS DISTINCT FROM OLD.verified_at
       OR NEW.is_suspended IS DISTINCT FROM OLD.is_suspended
       OR NEW.suspend_reason IS DISTINCT FROM OLD.suspend_reason THEN
        RAISE EXCEPTION 'Only backend administrators can modify role, verification, or suspension fields.'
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

-- Safe username -> email lookup for username/password sign-in.
CREATE OR REPLACE FUNCTION public.resolve_email_by_username(p_username text)
RETURNS text
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_clean text;
    v_uid   uuid;
    v_email text;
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

-- -----------------------------------------------------------------------------
-- 2. User Settings & Privacy + Blocks
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.user_settings (
    user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    message_privacy text NOT NULL DEFAULT 'everyone' CHECK (message_privacy IN ('everyone', 'followers', 'nobody')),
    story_privacy_default text NOT NULL DEFAULT 'public' CHECK (story_privacy_default IN ('public', 'followers', 'selected', 'hidden')),
    comment_privacy text NOT NULL DEFAULT 'everyone' CHECK (comment_privacy IN ('everyone', 'followers', 'nobody')),
    mention_privacy text NOT NULL DEFAULT 'everyone' CHECK (mention_privacy IN ('everyone', 'followers', 'nobody')),
    show_last_seen boolean NOT NULL DEFAULT true,
    show_online_status boolean NOT NULL DEFAULT true,
    read_receipts boolean NOT NULL DEFAULT true,
    hidden_words text[] NOT NULL DEFAULT ARRAY[]::text[],
    notify_messages boolean NOT NULL DEFAULT true,
    notify_calls boolean NOT NULL DEFAULT true,
    notify_likes boolean NOT NULL DEFAULT true,
    notify_comments boolean NOT NULL DEFAULT true,
    notify_follows boolean NOT NULL DEFAULT true,
    notify_mentions boolean NOT NULL DEFAULT true,
    notify_story_replies boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.blocks (
    blocker_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    blocked_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CHECK (blocker_id <> blocked_id)
);

CREATE OR REPLACE FUNCTION public.sg_is_blocked_between(p_a uuid, p_b uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.blocks b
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
        SELECT 1 FROM public.follows f
        WHERE f.follower_id = p_follower AND f.following_id = p_following
    );
$$;

-- -----------------------------------------------------------------------------
-- 3. Posts Enhancements (Multi-image carousel, pinning, aspect ratio, visibility)
-- -----------------------------------------------------------------------------
ALTER TABLE public.posts
    ADD COLUMN IF NOT EXISTS media_urls text[] NOT NULL DEFAULT ARRAY[]::text[],
    ADD COLUMN IF NOT EXISTS aspect_ratio real DEFAULT 0.8,
    ADD COLUMN IF NOT EXISTS is_pinned boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS visibility text NOT NULL DEFAULT 'public',
    ADD COLUMN IF NOT EXISTS hashtags text[] NOT NULL DEFAULT ARRAY[]::text[],
    ADD COLUMN IF NOT EXISTS updated_at timestamptz DEFAULT now();

CREATE INDEX IF NOT EXISTS idx_posts_hashtags_gin ON public.posts USING gin (hashtags);

-- Keep post likes_count & comments_count accurate atomically.
CREATE OR REPLACE FUNCTION public.sg_sync_post_likes_count()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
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
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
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

-- -----------------------------------------------------------------------------
-- 4. Stories Privacy, Strict Owner-Only Viewers & Reactions
-- -----------------------------------------------------------------------------
ALTER TABLE public.stories
    ADD COLUMN IF NOT EXISTS privacy text NOT NULL DEFAULT 'public',
    ADD COLUMN IF NOT EXISTS allowed_user_ids uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS hidden_user_ids uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS overlay_json text,
    ADD COLUMN IF NOT EXISTS duration_sec integer NOT NULL DEFAULT 5;

ALTER TABLE public.story_views
    ADD COLUMN IF NOT EXISTS viewed_at timestamptz NOT NULL DEFAULT now();

-- Ensure uniqueness so duplicate views cannot inflate views_count.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_story_views_story_viewer'
    ) THEN
        ALTER TABLE public.story_views
            ADD CONSTRAINT uq_story_views_story_viewer UNIQUE (story_id, viewer_id);
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.story_reactions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    story_id uuid NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    emoji text NOT NULL CHECK (char_length(emoji) BETWEEN 1 AND 16),
    reply_text text,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_story_reactions_story ON public.story_reactions (story_id, created_at DESC);

-- Central story visibility gate (used by RLS AND RPCs).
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
                      OR (s.privacy = 'followers' AND public.sg_is_following(p_viewer_id, s.user_id))
                      OR (s.privacy = 'selected' AND p_viewer_id = ANY(COALESCE(s.allowed_user_ids, ARRAY[]::uuid[])))
                      OR (s.privacy = 'hidden')
                  )
              )
          )
    );
$$;

-- Protect stories.views_count from direct client tampering.
CREATE OR REPLACE FUNCTION public.sg_protect_story_views_count()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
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

-- Atomic, authorized, deduplicated story view recording.
CREATE OR REPLACE FUNCTION public.record_story_view(p_story_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid    uuid := auth.uid();
    v_author uuid;
    v_inserted integer := 0;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT user_id INTO v_author FROM public.stories WHERE id = p_story_id;
    IF v_author IS NULL THEN
        RETURN false;
    END IF;

    -- Do not count owner viewing their own story.
    IF v_author = v_uid THEN
        RETURN false;
    END IF;

    -- Enforce story privacy & block checks server-side.
    IF NOT public.sg_can_view_story(p_story_id, v_uid) THEN
        RAISE EXCEPTION 'Not authorized to view this story' USING ERRCODE = '42501';
    END IF;

    INSERT INTO public.story_views (story_id, viewer_id, viewed_at)
    VALUES (p_story_id, v_uid, now())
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

GRANT EXECUTE ON FUNCTION public.record_story_view(uuid) TO authenticated;

-- Strict OWNER-ONLY story viewer list RPC.
CREATE OR REPLACE FUNCTION public.get_story_viewers(p_story_id uuid)
RETURNS TABLE (
    viewer_id uuid,
    username text,
    display_name text,
    avatar_url text,
    is_verified boolean,
    viewed_at timestamptz
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid    uuid := auth.uid();
    v_author uuid;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = '42501';
    END IF;

    SELECT s.user_id INTO v_author FROM public.stories s WHERE s.id = p_story_id;
    IF v_author IS NULL OR v_author <> v_uid THEN
        RAISE EXCEPTION 'Only the story author can inspect story viewers.' USING ERRCODE = '42501';
    END IF;

    RETURN QUERY
    SELECT p.id, p.username, p.display_name, p.avatar_url, p.is_verified, sv.viewed_at
    FROM public.story_views sv
    JOIN public.profiles p ON p.id = sv.viewer_id
    WHERE sv.story_id = p_story_id
    ORDER BY sv.viewed_at DESC;
END;
$$;

REVOKE ALL ON FUNCTION public.get_story_viewers(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_story_viewers(uuid) TO authenticated;

-- -----------------------------------------------------------------------------
-- 5. Messenger Enhancements (pin/archive/mute/reactions/delete-for-me/forward)
-- -----------------------------------------------------------------------------
ALTER TABLE public.conversations
    ADD COLUMN IF NOT EXISTS is_group boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS title text,
    ADD COLUMN IF NOT EXISTS avatar_url text,
    ADD COLUMN IF NOT EXISTS pinned_by uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS archived_by uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS muted_by uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS deleted_for uuid[] NOT NULL DEFAULT ARRAY[]::uuid[];

ALTER TABLE public.chat_messages
    ADD COLUMN IF NOT EXISTS is_pinned boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS forwarded_from_id uuid,
    ADD COLUMN IF NOT EXISTS deleted_for uuid[] NOT NULL DEFAULT ARRAY[]::uuid[],
    ADD COLUMN IF NOT EXISTS edited_at timestamptz;

CREATE TABLE IF NOT EXISTS public.message_reactions (
    message_id uuid NOT NULL REFERENCES public.chat_messages(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    emoji text NOT NULL CHECK (char_length(emoji) BETWEEN 1 AND 16),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (message_id, user_id, emoji)
);

-- -----------------------------------------------------------------------------
-- 6. Voice & Video Calls History + Push Device Tokens
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.call_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    room_name text NOT NULL,
    caller_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    callee_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    call_type text NOT NULL DEFAULT 'voice' CHECK (call_type IN ('voice', 'video')),
    status text NOT NULL DEFAULT 'ringing' CHECK (status IN ('ringing', 'connected', 'missed', 'declined', 'ended', 'failed')),
    duration_sec integer NOT NULL DEFAULT 0,
    started_at timestamptz NOT NULL DEFAULT now(),
    ended_at timestamptz
);

CREATE INDEX IF NOT EXISTS idx_call_logs_caller ON public.call_logs (caller_id, started_at DESC);
CREATE INDEX IF NOT EXISTS idx_call_logs_callee ON public.call_logs (callee_id, started_at DESC);

CREATE TABLE IF NOT EXISTS public.device_tokens (
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    token text NOT NULL,
    platform text NOT NULL DEFAULT 'android',
    device_label text,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, token)
);

-- -----------------------------------------------------------------------------
-- 7. Reports, Verification, App Config & Admin Audit Logs
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.reports (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    target_type text NOT NULL CHECK (target_type IN ('post', 'story', 'profile', 'comment', 'message', 'channel')),
    target_id text NOT NULL,
    reason text NOT NULL CHECK (char_length(reason) BETWEEN 1 AND 1000),
    status text NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'reviewing', 'resolved', 'dismissed')),
    resolved_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    resolution_note text,
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz
);

CREATE TABLE IF NOT EXISTS public.verification_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name text NOT NULL,
    category text NOT NULL DEFAULT 'creator',
    reason text NOT NULL,
    reference_url text,
    status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'approved', 'rejected', 'revoked')),
    review_reason text,
    reviewed_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    reviewed_at timestamptz
);

CREATE INDEX IF NOT EXISTS idx_verification_user ON public.verification_requests (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.app_config (
    id smallint PRIMARY KEY CHECK (id = 1),
    maintenance_mode boolean NOT NULL DEFAULT false,
    maintenance_message text NOT NULL DEFAULT '',
    min_version_code integer NOT NULL DEFAULT 1,
    latest_version_name text NOT NULL DEFAULT '1.0',
    announcement_active boolean NOT NULL DEFAULT false,
    announcement_text text NOT NULL DEFAULT '',
    updated_at timestamptz NOT NULL DEFAULT now(),
    updated_by uuid REFERENCES auth.users(id) ON DELETE SET NULL
);

INSERT INTO public.app_config (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    action text NOT NULL,
    target_type text,
    target_id text,
    details jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at timestamptz NOT NULL DEFAULT now()
);

-- Admin RPC: Approve/Reject/Revoke verification atomically with audit log.
CREATE OR REPLACE FUNCTION public.admin_review_verification(
    p_request_id uuid,
    p_decision text,
    p_reason text DEFAULT ''
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid uuid := auth.uid();
    v_target_user uuid;
BEGIN
    IF NOT public.sg_is_developer(v_uid) THEN
        RAISE EXCEPTION 'Developer privileges required.' USING ERRCODE = '42501';
    END IF;
    IF p_decision NOT IN ('approved', 'rejected', 'revoked') THEN
        RAISE EXCEPTION 'Invalid decision.';
    END IF;

    SELECT user_id INTO v_target_user FROM public.verification_requests WHERE id = p_request_id;
    IF v_target_user IS NULL THEN
        RAISE EXCEPTION 'Verification request not found.';
    END IF;

    UPDATE public.verification_requests
    SET status = p_decision,
        review_reason = NULLIF(trim(p_reason), ''),
        reviewed_by = v_uid,
        reviewed_at = now()
    WHERE id = p_request_id;

    UPDATE public.profiles
    SET is_verified = (p_decision = 'approved'),
        verified_at = CASE WHEN p_decision = 'approved' THEN now() ELSE NULL END
    WHERE id = v_target_user;

    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_uid, 'verification_' || p_decision, 'profile', v_target_user::text,
            jsonb_build_object('request_id', p_request_id, 'reason', COALESCE(p_reason, '')));

    INSERT INTO public.notifications (user_id, actor_id, type, title, body, reference_id)
    VALUES (
        v_target_user, v_uid, 'verification',
        CASE p_decision
            WHEN 'approved' THEN 'Verification Approved'
            WHEN 'rejected' THEN 'Verification Update'
            ELSE 'Verification Revoked'
        END,
        CASE p_decision
            WHEN 'approved' THEN 'Your SumerGram account is now officially verified.'
            ELSE COALESCE(NULLIF(trim(p_reason), ''), 'Your verification status has been updated.')
        END,
        p_request_id::text
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_review_verification(uuid, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_review_verification(uuid, text, text) TO authenticated;

-- Admin RPC: Suspend / Unsuspend account with audit log.
CREATE OR REPLACE FUNCTION public.admin_set_user_suspension(
    p_target_user_id uuid,
    p_suspended boolean,
    p_reason text DEFAULT ''
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid uuid := auth.uid();
BEGIN
    IF NOT public.sg_is_developer(v_uid) THEN
        RAISE EXCEPTION 'Developer privileges required.' USING ERRCODE = '42501';
    END IF;
    IF p_target_user_id = v_uid THEN
        RAISE EXCEPTION 'Cannot suspend the primary developer account.';
    END IF;

    UPDATE public.profiles
    SET is_suspended = p_suspended,
        suspend_reason = CASE WHEN p_suspended THEN NULLIF(trim(p_reason), '') ELSE NULL END
    WHERE id = p_target_user_id;

    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_uid, CASE WHEN p_suspended THEN 'suspend_user' ELSE 'unsuspend_user' END,
            'profile', p_target_user_id::text, jsonb_build_object('reason', COALESCE(p_reason, '')));
END;
$$;

REVOKE ALL ON FUNCTION public.admin_set_user_suspension(uuid, boolean, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_set_user_suspension(uuid, boolean, text) TO authenticated;

-- Admin RPC: Live platform stats (server-checked developer only).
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
        'total_users', (SELECT count(*) FROM public.profiles),
        'verified_users', (SELECT count(*) FROM public.profiles WHERE is_verified = true),
        'suspended_users', (SELECT count(*) FROM public.profiles WHERE is_suspended = true),
        'active_users_24h', (SELECT count(*) FROM public.profiles WHERE last_seen_at > now() - interval '24 hours'),
        'new_users_7d', (SELECT count(*) FROM public.profiles WHERE created_at > now() - interval '7 days'),
        'total_posts', (SELECT count(*) FROM public.posts),
        'active_stories', (SELECT count(*) FROM public.stories WHERE expires_at > now()),
        'total_messages', (SELECT count(*) FROM public.chat_messages),
        'open_reports', (SELECT count(*) FROM public.reports WHERE status = 'open'),
        'pending_verifications', (SELECT count(*) FROM public.verification_requests WHERE status = 'pending')
    );
END;
$$;

REVOKE ALL ON FUNCTION public.admin_get_stats() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_get_stats() TO authenticated;

-- -----------------------------------------------------------------------------
-- 8. Realtime Publication (idempotent additions)
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY[
        'chat_messages', 'channel_messages', 'notifications',
        'conversations', 'message_reactions', 'story_reactions',
        'call_logs', 'app_config'
    ] LOOP
        IF NOT EXISTS (
            SELECT 1 FROM pg_publication_tables
            WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = t
        ) THEN
            EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', t);
        END IF;
    END LOOP;
END $$;
