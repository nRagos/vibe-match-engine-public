-- Run only for a database that already applied dev's former V11 cutover.
-- This changes migration metadata, not campaign, creator, or score data.
BEGIN;
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.flyway_schema_history
               WHERE version = '11' AND script = 'V11__canonical_eight_emotion_analysis.sql' AND success) THEN
        IF EXISTS (SELECT 1 FROM public.flyway_schema_history WHERE version = '14') THEN
            RAISE EXCEPTION 'Version 14 is already recorded; inspect migration history before proceeding.';
        END IF;
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_schema = 'public' AND table_name = 'campaigns' AND column_name = 'emotion_review_required') THEN
            RAISE EXCEPTION 'The canonical cutover column is missing; migration history does not match the schema.';
        END IF;
        UPDATE public.flyway_schema_history
        SET version = '14', script = 'V14__canonical_eight_emotion_analysis.sql'
        WHERE version = '11' AND script = 'V11__canonical_eight_emotion_analysis.sql' AND success;
    ELSIF EXISTS (SELECT 1 FROM public.flyway_schema_history
                  WHERE version = '11' AND script <> 'V11__create_audience_emotion_profiles.sql') THEN
        RAISE EXCEPTION 'Unrecognised version 11; no migration history was changed.';
    END IF;
END $$;
COMMIT;
