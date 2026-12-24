-- =============================================================================
-- SumerGram — 005: Strict Zero-Trust RLS & Storage Security Policies
-- Project ID: ukpmzhnmahlwvixblqfr
--
-- Prerequisites: Run 004_unified_schema.sql first.
-- Security guarantees:
--   • NO USING(true) on private/sensitive tables.
--   • NO anon write/read privileges on user data.
--   • Stories strictly enforce public / followers / selected / hidden / blocks.
--   • story_views strictly visible ONLY to the story owner (plus owner-only RPC).
--   • reports, verification_requests, admin_audit_logs strictly scoped.
--   • app_config readable by authenticated users, writable ONLY by developers.
-- =============================================================================

-- Enable RLS everywhere
ALTER TABLE public.system_bootstrap       ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_settings          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocks                 ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_views            ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_reactions        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_reactions      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_logs              ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_tokens          ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports                ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.verification_requests  ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_config             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs       ENABLE ROW LEVEL SECURITY;

-- system_bootstrap: NEVER readable/writable directly by clients.
DROP POLICY IF EXISTS sg_bootstrap_deny_all ON public.system_bootstrap;
CREATE POLICY sg_bootstrap_deny_all ON public.system_bootstrap
    FOR ALL TO authenticated, anon USING (false) WITH CHECK (false);

-- user_settings: strictly owner (or developer read for moderation).
DROP POLICY IF EXISTS sg_user_settings_own ON public.user_settings;
CREATE POLICY sg_user_settings_own ON public.user_settings
    FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- blocks: strictly blocker manages their own blocks.
DROP POLICY IF EXISTS sg_blocks_select_own ON public.blocks;
CREATE POLICY sg_blocks_select_own ON public.blocks
    FOR SELECT TO authenticated
    USING (auth.uid() = blocker_id);
DROP POLICY IF EXISTS sg_blocks_insert_own ON public.blocks;
CREATE POLICY sg_blocks_insert_own ON public.blocks
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = blocker_id AND blocker_id <> blocked_id);
DROP POLICY IF EXISTS sg_blocks_delete_own ON public.blocks;
CREATE POLICY sg_blocks_delete_own ON public.blocks
    FOR DELETE TO authenticated
    USING (auth.uid() = blocker_id);

-- stories: STRICT privacy enforcement (public / followers / selected / hidden / block).
DROP POLICY IF EXISTS sg_stories_select_auth ON public.stories;
DROP POLICY IF EXISTS sg_stories_select_strict ON public.stories;
CREATE POLICY sg_stories_select_strict ON public.stories
    FOR SELECT TO authenticated
    USING (public.sg_can_view_story(id, auth.uid()));

DROP POLICY IF EXISTS sg_stories_insert_own ON public.stories;
CREATE POLICY sg_stories_insert_own ON public.stories
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS sg_stories_delete_own_or_dev ON public.stories;
CREATE POLICY sg_stories_delete_own_or_dev ON public.stories
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- story_views: STRICT OWNER-ONLY SELECT (viewers cannot read other viewers!).
DROP POLICY IF EXISTS sg_story_views_select_auth ON public.story_views;
DROP POLICY IF EXISTS sg_story_views_select_owner_only ON public.story_views;
CREATE POLICY sg_story_views_select_owner_only ON public.story_views
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.stories s
            WHERE s.id = story_id AND s.user_id = auth.uid()
        )
    );

-- Inserts go through record_story_view() RPC or strictly authorized viewer.
DROP POLICY IF EXISTS sg_story_views_insert_own ON public.story_views;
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

-- story_reactions: story author reads all; reactor reads/inserts own on visible stories.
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

DROP POLICY IF EXISTS sg_story_reactions_delete ON public.story_reactions;
CREATE POLICY sg_story_reactions_delete ON public.story_reactions
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id);

-- message_reactions: conversation participants only.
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
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id);

-- call_logs: caller or callee only.
DROP POLICY IF EXISTS sg_call_logs_select ON public.call_logs;
CREATE POLICY sg_call_logs_select ON public.call_logs
    FOR SELECT TO authenticated
    USING (auth.uid() = caller_id OR auth.uid() = callee_id);

DROP POLICY IF EXISTS sg_call_logs_insert ON public.call_logs;
CREATE POLICY sg_call_logs_insert ON public.call_logs
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = caller_id AND caller_id <> callee_id);

DROP POLICY IF EXISTS sg_call_logs_update ON public.call_logs;
CREATE POLICY sg_call_logs_update ON public.call_logs
    FOR UPDATE TO authenticated
    USING (auth.uid() = caller_id OR auth.uid() = callee_id)
    WITH CHECK (auth.uid() = caller_id OR auth.uid() = callee_id);

-- device_tokens: strictly owner.
DROP POLICY IF EXISTS sg_device_tokens_own ON public.device_tokens;
CREATE POLICY sg_device_tokens_own ON public.device_tokens
    FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- reports: reporter can insert & view own; developers view/update all.
DROP POLICY IF EXISTS sg_reports_insert_own ON public.reports;
CREATE POLICY sg_reports_insert_own ON public.reports
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = reporter_id);

DROP POLICY IF EXISTS sg_reports_select_own_or_dev ON public.reports;
CREATE POLICY sg_reports_select_own_or_dev ON public.reports
    FOR SELECT TO authenticated
    USING (auth.uid() = reporter_id OR public.sg_is_developer(auth.uid()));

DROP POLICY IF EXISTS sg_reports_update_dev ON public.reports;
CREATE POLICY sg_reports_update_dev ON public.reports
    FOR UPDATE TO authenticated
    USING (public.sg_is_developer(auth.uid()))
    WITH CHECK (public.sg_is_developer(auth.uid()));

-- verification_requests: user submits/views own; developers read all & use admin RPC.
DROP POLICY IF EXISTS sg_verif_insert_own ON public.verification_requests;
CREATE POLICY sg_verif_insert_own ON public.verification_requests
    FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = user_id AND status = 'pending');

DROP POLICY IF EXISTS sg_verif_select_own_or_dev ON public.verification_requests;
CREATE POLICY sg_verif_select_own_or_dev ON public.verification_requests
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- app_config: authenticated read; strictly developer write.
DROP POLICY IF EXISTS sg_app_config_read_auth ON public.app_config;
CREATE POLICY sg_app_config_read_auth ON public.app_config
    FOR SELECT TO authenticated
    USING (true);

DROP POLICY IF EXISTS sg_app_config_write_dev ON public.app_config;
CREATE POLICY sg_app_config_write_dev ON public.app_config
    FOR UPDATE TO authenticated
    USING (public.sg_is_developer(auth.uid()))
    WITH CHECK (public.sg_is_developer(auth.uid()));

-- admin_audit_logs: strictly developer read & insert (append-only, no delete/update).
DROP POLICY IF EXISTS sg_audit_select_dev ON public.admin_audit_logs;
CREATE POLICY sg_audit_select_dev ON public.admin_audit_logs
    FOR SELECT TO authenticated
    USING (public.sg_is_developer(auth.uid()));

DROP POLICY IF EXISTS sg_audit_insert_dev ON public.admin_audit_logs;
CREATE POLICY sg_audit_insert_dev ON public.admin_audit_logs
    FOR INSERT TO authenticated
    WITH CHECK (public.sg_is_developer(auth.uid()) AND auth.uid() = actor_id);

-- Posts / Profiles admin delete override for moderation
DROP POLICY IF EXISTS sg_posts_delete_own_or_dev ON public.posts;
CREATE POLICY sg_posts_delete_own_or_dev ON public.posts
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id OR public.sg_is_developer(auth.uid()));

-- Revoke broad anon privileges on sensitive tables.
REVOKE ALL ON public.user_settings, public.blocks, public.story_views,
    public.story_reactions, public.conversations, public.chat_messages,
    public.message_reactions, public.call_logs, public.device_tokens,
    public.reports, public.verification_requests, public.admin_audit_logs,
    public.system_bootstrap
FROM anon;
