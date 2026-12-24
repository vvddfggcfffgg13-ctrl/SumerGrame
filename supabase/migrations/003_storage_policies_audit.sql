-- =============================================================================
-- SumerGram — 003: Storage Buckets Audit & Least-Privilege Upload Policies
-- Project ID: ukpmzhnmahlwvixblqfr
--
-- Exact Android upload paths used by SumerGram:
--   • avatars     : <uid>/avatar_<uuid>.jpg , <uid>/cover_<uuid>.jpg
--   • post-media  : <uid>/<uuid>.(jpg|mp4)
--   • story-media : <uid>/story_<uuid>.(jpg|mp4)
--   • chat-media  :
--       DM        : <conversation_id>/<uuid>.(jpg|mp4|m4a|pdf)
--                   <conversation_id>/voice_<uuid>.m4a
--       Channel   : channels/<channel_id>/<uuid>.(jpg|mp4)
--
-- SAFETY NOTICE:
--   • MANUAL REVIEW SCRIPT — NOT auto-applied by the Android app.
--   • Requires helper functions from 002_rls_policies_audit.sql
--     (public.sg_is_conversation_participant, public.sg_is_channel_member).
--   • Does NOT delete buckets, files, or existing policies.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- PART A: Read-Only Storage Audit
-- -----------------------------------------------------------------------------
SELECT id, name, public, file_size_limit, allowed_mime_types
FROM storage.buckets
WHERE id IN ('avatars', 'post-media', 'story-media', 'chat-media')
ORDER BY id;

SELECT policyname, cmd, roles, qual, with_check
FROM pg_policies
WHERE schemaname = 'storage' AND tablename = 'objects'
ORDER BY policyname;

-- -----------------------------------------------------------------------------
-- PART B: Idempotent Storage Policies (created ONLY if name does not exist)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION pg_temp.sg_ensure_storage_policy(
    p_policy text,
    p_ddl text
) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'storage'
          AND tablename = 'objects'
          AND policyname = p_policy
    ) THEN
        EXECUTE p_ddl;
        RAISE NOTICE 'Created storage policy %', p_policy;
    ELSE
        RAISE NOTICE 'Storage policy % already exists (kept unchanged)', p_policy;
    END IF;
END $$;

-- avatars: authenticated read, owner-folder write/update/delete
SELECT pg_temp.sg_ensure_storage_policy('sg_avatars_read_auth', $p$
    CREATE POLICY sg_avatars_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'avatars')
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_avatars_insert_own', $p$
    CREATE POLICY sg_avatars_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_avatars_update_own', $p$
    CREATE POLICY sg_avatars_update_own ON storage.objects
    FOR UPDATE TO authenticated
    USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
    WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_avatars_delete_own', $p$
    CREATE POLICY sg_avatars_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);

-- post-media: authenticated read, owner-folder write/delete
SELECT pg_temp.sg_ensure_storage_policy('sg_post_media_read_auth', $p$
    CREATE POLICY sg_post_media_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'post-media')
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_post_media_insert_own', $p$
    CREATE POLICY sg_post_media_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_post_media_delete_own', $p$
    CREATE POLICY sg_post_media_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'post-media' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);

-- story-media: authenticated read, owner-folder write/delete
SELECT pg_temp.sg_ensure_storage_policy('sg_story_media_read_auth', $p$
    CREATE POLICY sg_story_media_read_auth ON storage.objects
    FOR SELECT TO authenticated
    USING (bucket_id = 'story-media')
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_story_media_insert_own', $p$
    CREATE POLICY sg_story_media_insert_own ON storage.objects
    FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_story_media_delete_own', $p$
    CREATE POLICY sg_story_media_delete_own ON storage.objects
    FOR DELETE TO authenticated
    USING (bucket_id = 'story-media' AND (storage.foldername(name))[1] = auth.uid()::text)
$p$);

-- chat-media: DM participants (<conv_id>/...) & channel members (channels/<channel_id>/...)
SELECT pg_temp.sg_ensure_storage_policy('sg_chat_media_read_member', $p$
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
                        WHERE c.id = ((storage.foldername(name))[2])::uuid
                          AND NOT c.is_private
                    )
                )
            )
            OR (
                (storage.foldername(name))[1] <> 'channels'
                AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                AND public.sg_is_conversation_participant(((storage.foldername(name))[1])::uuid, auth.uid())
            )
        )
    )
$p$);
SELECT pg_temp.sg_ensure_storage_policy('sg_chat_media_insert_member', $p$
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
    )
$p$);

-- IMPORTANT NOTE ON PUBLIC vs PRIVATE BUCKETS:
-- The Android client currently accesses uploaded files using
--   /storage/v1/object/public/<bucket>/<path>
-- If `chat-media` is configured as PRIVATE (recommended for sensitive DMs),
-- Coil/Media3 requests to /object/public/chat-media/... will return 400/403
-- unless signed URLs are used instead. Verify the `public` column returned
-- by PART A before switching bucket visibility!
