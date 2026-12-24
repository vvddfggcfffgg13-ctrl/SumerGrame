-- =============================================================================
-- SumerGram — 001: Read-Only Schema Audit & Non-Destructive Performance Indexes
-- Project ID: ukpmzhnmahlwvixblqfr
--
-- SAFETY NOTICE:
--   • MANUAL REVIEW SCRIPT — NOT auto-applied by the Android app.
--   • 100% NON-DESTRUCTIVE: contains NO DROP, DELETE, TRUNCATE, or ALTER DROP.
--   • Idempotent: safe to run more than once in Supabase SQL Editor.
--   • Checks table/column existence before creating indexes so slight live
--     schema differences will never abort execution.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- PART A: Schema Audit (run this SELECT first to inspect live columns & types)
-- -----------------------------------------------------------------------------
SELECT
    c.table_name,
    c.column_name,
    c.data_type,
    c.is_nullable,
    c.column_default
FROM information_schema.columns c
WHERE c.table_schema = 'public'
  AND c.table_name IN (
      'profiles', 'posts', 'post_likes', 'comments', 'follows', 'saved_posts',
      'stories', 'story_views', 'conversations', 'chat_messages',
      'channels', 'channel_members', 'channel_messages', 'notifications'
  )
ORDER BY c.table_name, c.ordinal_position;

-- Check existing unique constraints & foreign keys
SELECT
    tc.table_name,
    tc.constraint_type,
    tc.constraint_name,
    kcu.column_name
FROM information_schema.table_constraints tc
JOIN information_schema.key_column_usage kcu
  ON tc.constraint_name = kcu.constraint_name
 AND tc.table_schema = kcu.table_schema
WHERE tc.table_schema = 'public'
  AND tc.constraint_type IN ('PRIMARY KEY', 'UNIQUE', 'FOREIGN KEY')
  AND tc.table_name IN (
      'profiles', 'posts', 'post_likes', 'comments', 'follows', 'saved_posts',
      'stories', 'story_views', 'conversations', 'chat_messages',
      'channels', 'channel_members', 'channel_messages', 'notifications'
  )
ORDER BY tc.table_name, tc.constraint_type, tc.constraint_name;

-- -----------------------------------------------------------------------------
-- PART B: Non-Destructive Performance Indexes (only created if columns exist)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION pg_temp.sg_create_index_if_cols_exist(
    p_index_name text,
    p_table_name text,
    p_index_def  text,
    p_required_cols text[]
) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    col_name text;
    col_exists boolean;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = p_table_name
    ) THEN
        RAISE NOTICE 'Skipped index % (table public.% missing)', p_index_name, p_table_name;
        RETURN;
    END IF;

    FOREACH col_name IN ARRAY p_required_cols LOOP
        SELECT EXISTS (
            SELECT 1 FROM information_schema.columns
            WHERE table_schema = 'public'
              AND table_name = p_table_name
              AND column_name = col_name
        ) INTO col_exists;
        IF NOT col_exists THEN
            RAISE NOTICE 'Skipped index % (column %.% missing)', p_index_name, p_table_name, col_name;
            RETURN;
        END IF;
    END LOOP;

    EXECUTE p_index_def;
    RAISE NOTICE 'Ensured index %', p_index_name;
END $$;

-- profiles
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_profiles_username_lower', 'profiles',
    'CREATE INDEX IF NOT EXISTS idx_profiles_username_lower ON public.profiles (lower(username))',
    ARRAY['username']
);

-- posts
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_posts_user_created', 'posts',
    'CREATE INDEX IF NOT EXISTS idx_posts_user_created ON public.posts (user_id, created_at DESC)',
    ARRAY['user_id', 'created_at']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_posts_created_desc', 'posts',
    'CREATE INDEX IF NOT EXISTS idx_posts_created_desc ON public.posts (created_at DESC)',
    ARRAY['created_at']
);

-- post_likes
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_post_likes_user_post', 'post_likes',
    'CREATE INDEX IF NOT EXISTS idx_post_likes_user_post ON public.post_likes (user_id, post_id)',
    ARRAY['user_id', 'post_id']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_post_likes_post_id', 'post_likes',
    'CREATE INDEX IF NOT EXISTS idx_post_likes_post_id ON public.post_likes (post_id)',
    ARRAY['post_id']
);

-- saved_posts
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_saved_posts_user_post', 'saved_posts',
    'CREATE INDEX IF NOT EXISTS idx_saved_posts_user_post ON public.saved_posts (user_id, post_id)',
    ARRAY['user_id', 'post_id']
);

-- comments
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_comments_post_created', 'comments',
    'CREATE INDEX IF NOT EXISTS idx_comments_post_created ON public.comments (post_id, created_at ASC)',
    ARRAY['post_id', 'created_at']
);

-- follows
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_follows_following_id', 'follows',
    'CREATE INDEX IF NOT EXISTS idx_follows_following_id ON public.follows (following_id)',
    ARRAY['following_id']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_follows_follower_id', 'follows',
    'CREATE INDEX IF NOT EXISTS idx_follows_follower_id ON public.follows (follower_id)',
    ARRAY['follower_id']
);

-- stories & story_views
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_stories_expires_created', 'stories',
    'CREATE INDEX IF NOT EXISTS idx_stories_expires_created ON public.stories (expires_at, created_at DESC)',
    ARRAY['expires_at', 'created_at']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_story_views_viewer_story', 'story_views',
    'CREATE INDEX IF NOT EXISTS idx_story_views_viewer_story ON public.story_views (viewer_id, story_id)',
    ARRAY['viewer_id', 'story_id']
);

-- conversations & chat_messages
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_conversations_user1_updated', 'conversations',
    'CREATE INDEX IF NOT EXISTS idx_conversations_user1_updated ON public.conversations (user1_id, updated_at DESC)',
    ARRAY['user1_id', 'updated_at']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_conversations_user2_updated', 'conversations',
    'CREATE INDEX IF NOT EXISTS idx_conversations_user2_updated ON public.conversations (user2_id, updated_at DESC)',
    ARRAY['user2_id', 'updated_at']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_chat_messages_conv_created', 'chat_messages',
    'CREATE INDEX IF NOT EXISTS idx_chat_messages_conv_created ON public.chat_messages (conversation_id, created_at ASC)',
    ARRAY['conversation_id', 'created_at']
);

-- channels, channel_members & channel_messages
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_channels_created_desc', 'channels',
    'CREATE INDEX IF NOT EXISTS idx_channels_created_desc ON public.channels (created_at DESC)',
    ARRAY['created_at']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_channel_members_user_channel', 'channel_members',
    'CREATE INDEX IF NOT EXISTS idx_channel_members_user_channel ON public.channel_members (user_id, channel_id)',
    ARRAY['user_id', 'channel_id']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_channel_members_channel_id', 'channel_members',
    'CREATE INDEX IF NOT EXISTS idx_channel_members_channel_id ON public.channel_members (channel_id)',
    ARRAY['channel_id']
);
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_channel_messages_channel_created', 'channel_messages',
    'CREATE INDEX IF NOT EXISTS idx_channel_messages_channel_created ON public.channel_messages (channel_id, created_at ASC)',
    ARRAY['channel_id', 'created_at']
);

-- notifications
SELECT pg_temp.sg_create_index_if_cols_exist(
    'idx_notifications_user_created', 'notifications',
    'CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON public.notifications (user_id, created_at DESC)',
    ARRAY['user_id', 'created_at']
);

-- -----------------------------------------------------------------------------
-- PART C: Optional Realtime Publication Check (read-only)
-- -----------------------------------------------------------------------------
SELECT schemaname, tablename
FROM pg_publication_tables
WHERE pubname = 'supabase_realtime'
ORDER BY tablename;

-- Note on auth.users -> public.profiles auto-creation:
-- Because mailer_autoconfirm is currently false on this project, the Android
-- app recovers missing profiles on first sign-in via ensureProfileRowForCurrentUser().
-- If you want automatic profile creation immediately on signup, inspect whether
-- a trigger already exists before creating one:
SELECT trigger_name, event_object_schema, event_object_table, action_statement
FROM information_schema.triggers
WHERE event_object_schema = 'auth' AND event_object_table = 'users';

-- -----------------------------------------------------------------------------
-- PART D: Optional Future Tables (COMMENTED OUT — DO NOT run unless desired)
-- -----------------------------------------------------------------------------
-- Currently the app writes reports into `notifications` (type = 'report', user_id = me)
-- and tracks blocked users in-memory per session. If you later want persistent
-- moderation reports and server-backed blocks, review & enable dedicated tables:
--
-- CREATE TABLE IF NOT EXISTS public.reports (
--     id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
--     reporter_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
--     target_type text NOT NULL,
--     target_id text NOT NULL,
--     reason text NOT NULL,
--     status text NOT NULL DEFAULT 'open',
--     created_at timestamptz NOT NULL DEFAULT now()
-- );
--
-- CREATE TABLE IF NOT EXISTS public.blocked_users (
--     blocker_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
--     blocked_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
--     created_at timestamptz NOT NULL DEFAULT now(),
--     PRIMARY KEY (blocker_id, blocked_id)
-- );
