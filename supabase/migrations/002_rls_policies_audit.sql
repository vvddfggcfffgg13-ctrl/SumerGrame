-- =============================================================================
-- SumerGram — 002: Zero-Trust RLS Audit & Missing Policy Helpers (14 Tables)
-- Project ID: ukpmzhnmahlwvixblqfr
--
-- SAFETY NOTICE:
--   • MANUAL REVIEW SCRIPT — NOT auto-applied by the Android app.
--   • NON-DESTRUCTIVE: does NOT drop any existing policy or disable RLS.
--   • Verify PART A output first! If an existing permissive policy (e.g.
--     USING (true) for anon or non-members) exists, replace it manually
--     after reviewing live column names.
--   • Assumes standard column names matched by the Android repositories:
--     user_id, follower_id/following_id, user1_id/user2_id, sender_id,
--     owner_id, viewer_id, channel_id, conversation_id, role.
--     Adjust column names if PART A of 001_audit_indexes_and_constraints.sql
--     shows different names on your live project.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- PART A: Read-Only RLS Audit (inspect live status & existing policies FIRST)
-- -----------------------------------------------------------------------------
SELECT
    tablename,
    rowsecurity AS rls_enabled
FROM pg_tables
WHERE schemaname = 'public'
  AND tablename IN (
      'profiles', 'posts', 'post_likes', 'comments', 'follows', 'saved_posts',
      'stories', 'story_views', 'conversations', 'chat_messages',
      'channels', 'channel_members', 'channel_messages', 'notifications'
  )
ORDER BY tablename;

SELECT
    tablename,
    policyname,
    cmd,
    roles,
    qual,
    with_check
FROM pg_policies
WHERE schemaname = 'public'
  AND tablename IN (
      'profiles', 'posts', 'post_likes', 'comments', 'follows', 'saved_posts',
      'stories', 'story_views', 'conversations', 'chat_messages',
      'channels', 'channel_members', 'channel_messages', 'notifications'
  )
ORDER BY tablename, cmd, policyname;

-- -----------------------------------------------------------------------------
-- PART B: Recursion-Safe SECURITY DEFINER Helper Functions
-- -----------------------------------------------------------------------------
-- Using SECURITY DEFINER helpers prevents Postgres 42P17 infinite recursion
-- when policies on channel_members / channels / channel_messages check membership.
CREATE OR REPLACE FUNCTION public.sg_is_channel_member(p_channel_id uuid, p_user_id uuid)
RETURNS boolean
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.channel_members cm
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
        SELECT 1 FROM public.channel_members cm
        WHERE cm.channel_id = p_channel_id
          AND cm.user_id = p_user_id
          AND lower(cm.role) IN ('owner', 'admin', 'moderator')
    )
    OR EXISTS (
        SELECT 1 FROM public.channels c
        WHERE c.id = p_channel_id
          AND c.owner_id = p_user_id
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
        SELECT 1 FROM public.conversations c
        WHERE c.id = p_conv_id
          AND (c.user1_id = p_user_id OR c.user2_id = p_user_id)
    );
$$;

CREATE OR REPLACE FUNCTION pg_temp.sg_ensure_policy(
    p_table text,
    p_policy text,
    p_ddl text
) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = p_table
          AND policyname = p_policy
    ) THEN
        EXECUTE p_ddl;
        RAISE NOTICE 'Created policy % on public.%', p_policy, p_table;
    ELSE
        RAISE NOTICE 'Policy % on public.% already exists (kept unchanged)', p_policy, p_table;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- PART C: Enable RLS on all 14 tables (idempotent, never disables RLS)
-- -----------------------------------------------------------------------------
ALTER TABLE public.profiles         ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.posts            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_likes       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.comments         ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follows          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saved_posts      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_views      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages    ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channels         ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channel_members  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.channel_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications    ENABLE ROW LEVEL SECURITY;

-- -----------------------------------------------------------------------------
-- PART D: Missing Baseline Policies (created ONLY if policy name does not exist)
-- -----------------------------------------------------------------------------

-- 1. profiles (authenticated read, self insert/update)
SELECT pg_temp.sg_ensure_policy('profiles', 'sg_profiles_select_auth',
    'CREATE POLICY sg_profiles_select_auth ON public.profiles FOR SELECT TO authenticated USING (true)');
SELECT pg_temp.sg_ensure_policy('profiles', 'sg_profiles_insert_own',
    'CREATE POLICY sg_profiles_insert_own ON public.profiles FOR INSERT TO authenticated WITH CHECK (auth.uid() = id)');
SELECT pg_temp.sg_ensure_policy('profiles', 'sg_profiles_update_own',
    'CREATE POLICY sg_profiles_update_own ON public.profiles FOR UPDATE TO authenticated USING (auth.uid() = id) WITH CHECK (auth.uid() = id)');

-- 2. posts (authenticated read, owner write/edit/delete)
SELECT pg_temp.sg_ensure_policy('posts', 'sg_posts_select_auth',
    'CREATE POLICY sg_posts_select_auth ON public.posts FOR SELECT TO authenticated USING (true)');
SELECT pg_temp.sg_ensure_policy('posts', 'sg_posts_insert_own',
    'CREATE POLICY sg_posts_insert_own ON public.posts FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('posts', 'sg_posts_update_own',
    'CREATE POLICY sg_posts_update_own ON public.posts FOR UPDATE TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('posts', 'sg_posts_delete_own',
    'CREATE POLICY sg_posts_delete_own ON public.posts FOR DELETE TO authenticated USING (auth.uid() = user_id)');

-- 3. post_likes
SELECT pg_temp.sg_ensure_policy('post_likes', 'sg_post_likes_select_auth',
    'CREATE POLICY sg_post_likes_select_auth ON public.post_likes FOR SELECT TO authenticated USING (true)');
SELECT pg_temp.sg_ensure_policy('post_likes', 'sg_post_likes_insert_own',
    'CREATE POLICY sg_post_likes_insert_own ON public.post_likes FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('post_likes', 'sg_post_likes_delete_own',
    'CREATE POLICY sg_post_likes_delete_own ON public.post_likes FOR DELETE TO authenticated USING (auth.uid() = user_id)');

-- 4. comments
SELECT pg_temp.sg_ensure_policy('comments', 'sg_comments_select_auth',
    'CREATE POLICY sg_comments_select_auth ON public.comments FOR SELECT TO authenticated USING (true)');
SELECT pg_temp.sg_ensure_policy('comments', 'sg_comments_insert_own',
    'CREATE POLICY sg_comments_insert_own ON public.comments FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('comments', 'sg_comments_delete_own',
    'CREATE POLICY sg_comments_delete_own ON public.comments FOR DELETE TO authenticated USING (auth.uid() = user_id)');

-- 5. follows
SELECT pg_temp.sg_ensure_policy('follows', 'sg_follows_select_auth',
    'CREATE POLICY sg_follows_select_auth ON public.follows FOR SELECT TO authenticated USING (true)');
SELECT pg_temp.sg_ensure_policy('follows', 'sg_follows_insert_own',
    'CREATE POLICY sg_follows_insert_own ON public.follows FOR INSERT TO authenticated WITH CHECK (auth.uid() = follower_id AND follower_id <> following_id)');
SELECT pg_temp.sg_ensure_policy('follows', 'sg_follows_delete_own',
    'CREATE POLICY sg_follows_delete_own ON public.follows FOR DELETE TO authenticated USING (auth.uid() = follower_id)');

-- 6. saved_posts (strictly private to owner)
SELECT pg_temp.sg_ensure_policy('saved_posts', 'sg_saved_posts_select_own',
    'CREATE POLICY sg_saved_posts_select_own ON public.saved_posts FOR SELECT TO authenticated USING (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('saved_posts', 'sg_saved_posts_insert_own',
    'CREATE POLICY sg_saved_posts_insert_own ON public.saved_posts FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('saved_posts', 'sg_saved_posts_delete_own',
    'CREATE POLICY sg_saved_posts_delete_own ON public.saved_posts FOR DELETE TO authenticated USING (auth.uid() = user_id)');

-- 7. stories
SELECT pg_temp.sg_ensure_policy('stories', 'sg_stories_select_auth',
    'CREATE POLICY sg_stories_select_auth ON public.stories FOR SELECT TO authenticated USING (expires_at > now() OR auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('stories', 'sg_stories_insert_own',
    'CREATE POLICY sg_stories_insert_own ON public.stories FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('stories', 'sg_stories_delete_own',
    'CREATE POLICY sg_stories_delete_own ON public.stories FOR DELETE TO authenticated USING (auth.uid() = user_id)');

-- 8. story_views (viewer can read/insert own; story owner can inspect views)
SELECT pg_temp.sg_ensure_policy('story_views', 'sg_story_views_select_auth',
    'CREATE POLICY sg_story_views_select_auth ON public.story_views FOR SELECT TO authenticated USING (auth.uid() = viewer_id OR EXISTS (SELECT 1 FROM public.stories s WHERE s.id = story_id AND s.user_id = auth.uid()))');
SELECT pg_temp.sg_ensure_policy('story_views', 'sg_story_views_insert_own',
    'CREATE POLICY sg_story_views_insert_own ON public.story_views FOR INSERT TO authenticated WITH CHECK (auth.uid() = viewer_id)');

-- 9. conversations (strictly participants only)
SELECT pg_temp.sg_ensure_policy('conversations', 'sg_conversations_select_part',
    'CREATE POLICY sg_conversations_select_part ON public.conversations FOR SELECT TO authenticated USING (auth.uid() = user1_id OR auth.uid() = user2_id)');
SELECT pg_temp.sg_ensure_policy('conversations', 'sg_conversations_insert_part',
    'CREATE POLICY sg_conversations_insert_part ON public.conversations FOR INSERT TO authenticated WITH CHECK ((auth.uid() = user1_id OR auth.uid() = user2_id) AND user1_id <> user2_id)');
SELECT pg_temp.sg_ensure_policy('conversations', 'sg_conversations_update_part',
    'CREATE POLICY sg_conversations_update_part ON public.conversations FOR UPDATE TO authenticated USING (auth.uid() = user1_id OR auth.uid() = user2_id) WITH CHECK (auth.uid() = user1_id OR auth.uid() = user2_id)');

-- 10. chat_messages (strictly conversation participants; edit/delete sender only; mark read by peer)
SELECT pg_temp.sg_ensure_policy('chat_messages', 'sg_chat_messages_select_part',
    'CREATE POLICY sg_chat_messages_select_part ON public.chat_messages FOR SELECT TO authenticated USING (public.sg_is_conversation_participant(conversation_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('chat_messages', 'sg_chat_messages_insert_part',
    'CREATE POLICY sg_chat_messages_insert_part ON public.chat_messages FOR INSERT TO authenticated WITH CHECK (auth.uid() = sender_id AND public.sg_is_conversation_participant(conversation_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('chat_messages', 'sg_chat_messages_update_part',
    'CREATE POLICY sg_chat_messages_update_part ON public.chat_messages FOR UPDATE TO authenticated USING (public.sg_is_conversation_participant(conversation_id, auth.uid())) WITH CHECK (public.sg_is_conversation_participant(conversation_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('chat_messages', 'sg_chat_messages_delete_sender',
    'CREATE POLICY sg_chat_messages_delete_sender ON public.chat_messages FOR DELETE TO authenticated USING (auth.uid() = sender_id AND public.sg_is_conversation_participant(conversation_id, auth.uid()))');

-- 11. channels (public visible to all authenticated; private visible only to owner/members)
SELECT pg_temp.sg_ensure_policy('channels', 'sg_channels_select_auth',
    'CREATE POLICY sg_channels_select_auth ON public.channels FOR SELECT TO authenticated USING (NOT is_private OR owner_id = auth.uid() OR public.sg_is_channel_member(id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channels', 'sg_channels_insert_owner',
    'CREATE POLICY sg_channels_insert_owner ON public.channels FOR INSERT TO authenticated WITH CHECK (auth.uid() = owner_id)');
SELECT pg_temp.sg_ensure_policy('channels', 'sg_channels_update_admin',
    'CREATE POLICY sg_channels_update_admin ON public.channels FOR UPDATE TO authenticated USING (public.sg_is_channel_admin(id, auth.uid())) WITH CHECK (public.sg_is_channel_admin(id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channels', 'sg_channels_delete_owner',
    'CREATE POLICY sg_channels_delete_owner ON public.channels FOR DELETE TO authenticated USING (auth.uid() = owner_id)');

-- 12. channel_members (recursion-safe)
SELECT pg_temp.sg_ensure_policy('channel_members', 'sg_channel_members_select_auth',
    'CREATE POLICY sg_channel_members_select_auth ON public.channel_members FOR SELECT TO authenticated USING (user_id = auth.uid() OR public.sg_is_channel_member(channel_id, auth.uid()) OR EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND NOT c.is_private))');
SELECT pg_temp.sg_ensure_policy('channel_members', 'sg_channel_members_insert_auth',
    'CREATE POLICY sg_channel_members_insert_auth ON public.channel_members FOR INSERT TO authenticated WITH CHECK ((user_id = auth.uid() AND lower(role) = ''member'' AND EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND NOT c.is_private)) OR (user_id = auth.uid() AND lower(role) = ''owner'' AND EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND c.owner_id = auth.uid())) OR public.sg_is_channel_admin(channel_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channel_members', 'sg_channel_members_update_admin',
    'CREATE POLICY sg_channel_members_update_admin ON public.channel_members FOR UPDATE TO authenticated USING (public.sg_is_channel_admin(channel_id, auth.uid())) WITH CHECK (public.sg_is_channel_admin(channel_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channel_members', 'sg_channel_members_delete_self_or_admin',
    'CREATE POLICY sg_channel_members_delete_self_or_admin ON public.channel_members FOR DELETE TO authenticated USING (user_id = auth.uid() OR public.sg_is_channel_admin(channel_id, auth.uid()))');

-- 13. channel_messages (public readable; private members only; pin/delete by admin or sender)
SELECT pg_temp.sg_ensure_policy('channel_messages', 'sg_channel_messages_select_auth',
    'CREATE POLICY sg_channel_messages_select_auth ON public.channel_messages FOR SELECT TO authenticated USING (public.sg_is_channel_member(channel_id, auth.uid()) OR EXISTS (SELECT 1 FROM public.channels c WHERE c.id = channel_id AND NOT c.is_private))');
SELECT pg_temp.sg_ensure_policy('channel_messages', 'sg_channel_messages_insert_member',
    'CREATE POLICY sg_channel_messages_insert_member ON public.channel_messages FOR INSERT TO authenticated WITH CHECK (auth.uid() = sender_id AND public.sg_is_channel_member(channel_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channel_messages', 'sg_channel_messages_update_admin_or_sender',
    'CREATE POLICY sg_channel_messages_update_admin_or_sender ON public.channel_messages FOR UPDATE TO authenticated USING (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid())) WITH CHECK (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid()))');
SELECT pg_temp.sg_ensure_policy('channel_messages', 'sg_channel_messages_delete_admin_or_sender',
    'CREATE POLICY sg_channel_messages_delete_admin_or_sender ON public.channel_messages FOR DELETE TO authenticated USING (auth.uid() = sender_id OR public.sg_is_channel_admin(channel_id, auth.uid()))');

-- 14. notifications (recipient-only read/update; authenticated users can insert own reports)
SELECT pg_temp.sg_ensure_policy('notifications', 'sg_notifications_select_own',
    'CREATE POLICY sg_notifications_select_own ON public.notifications FOR SELECT TO authenticated USING (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('notifications', 'sg_notifications_insert_own_or_actor',
    'CREATE POLICY sg_notifications_insert_own_or_actor ON public.notifications FOR INSERT TO authenticated WITH CHECK (auth.uid() = user_id OR auth.uid() = actor_id)');
SELECT pg_temp.sg_ensure_policy('notifications', 'sg_notifications_update_own',
    'CREATE POLICY sg_notifications_update_own ON public.notifications FOR UPDATE TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id)');
SELECT pg_temp.sg_ensure_policy('notifications', 'sg_notifications_delete_own',
    'CREATE POLICY sg_notifications_delete_own ON public.notifications FOR DELETE TO authenticated USING (auth.uid() = user_id)');
