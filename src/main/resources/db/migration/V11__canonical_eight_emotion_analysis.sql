-- Forward-only cutover. Back up the database before applying this migration.
-- Canonical vectors already use eight emotions: preserve their values exactly.
ALTER TABLE campaigns ADD COLUMN emotion_review_required boolean NOT NULL DEFAULT true;
ALTER TABLE campaigns ALTER COLUMN emotion_review_required SET DEFAULT false;
ALTER TABLE campaigns
    DROP COLUMN IF EXISTS target_excitement,
    DROP COLUMN IF EXISTS target_serenity,
    DROP COLUMN IF EXISTS target_empowerment,
    DROP COLUMN IF EXISTS target_playfulness,
    DROP COLUMN IF EXISTS target_warmth,
    DROP COLUMN IF EXISTS target_joy,
    DROP COLUMN IF EXISTS target_anger,
    DROP COLUMN IF EXISTS target_sadness,
    DROP COLUMN IF EXISTS target_intensity,
    DROP COLUMN IF EXISTS target_edginess,
    DROP COLUMN IF EXISTS target_inspiration,
    DROP COLUMN IF EXISTS target_seriousness;
-- Computed results can be recreated only after campaign review and creator refresh.
DELETE FROM vibe_match_scores;
ALTER TABLE youtube_short_candidates ADD COLUMN source_snapshot jsonb;
ALTER TABLE youtube_short_candidates ADD COLUMN timeline_snapshot jsonb;
ALTER TABLE youtube_short_candidates ADD COLUMN mapping_version varchar(80);
ALTER TABLE youtube_short_candidates ADD COLUMN attempt_id uuid;
ALTER TABLE youtube_short_candidates ADD COLUMN previous_analysis jsonb;
ALTER TABLE youtube_short_candidates ADD CONSTRAINT ck_timeline_snapshot_size
    CHECK (timeline_snapshot IS NULL OR octet_length(timeline_snapshot::text) <= 65536);
ALTER TABLE youtube_short_candidates ADD CONSTRAINT ck_source_snapshot_size
    CHECK (source_snapshot IS NULL OR octet_length(source_snapshot::text) <= 32768);
CREATE TABLE youtube_analysis_refresh_budget (
    budget_date date PRIMARY KEY,
    attempts integer NOT NULL CHECK (attempts >= 0)
);
