-- V9: the youtube shorts tables were made outside flyway (someone ran ddl-auto=update
-- against the shared db). they're on neon already but nothing in V1-V8 creates them,
-- so a fresh database can't boot. IF NOT EXISTS everywhere = no-op on neon, real
-- create anywhere else.

CREATE TABLE IF NOT EXISTS public.youtube_short_candidates (
    id                    uuid NOT NULL,
    version               bigint NOT NULL,
    youtube_video_id      character varying(32) NOT NULL,
    youtube_account_id    uuid NOT NULL,
    title                 character varying(500) NOT NULL,
    description           character varying(5000),
    thumbnail_url         character varying(1000),
    published_at          timestamp(6) with time zone NOT NULL,
    duration_seconds      bigint NOT NULL,
    view_count            bigint,
    like_count            bigint,
    comment_count         bigint,
    watch_url             character varying(500) NOT NULL,
    confidence            character varying(16) NOT NULL,
    classification_reason character varying(500) NOT NULL,
    fetched_at            timestamp(6) with time zone NOT NULL,
    analysis_state        character varying(16) NOT NULL,
    analysis_started_at   timestamp(6) with time zone,
    analysed_at           timestamp(6) with time zone,
    analysis_model        character varying(100),
    prompt_version        character varying(100),
    analysis_confidence   double precision,
    joy                   double precision,
    trust                 double precision,
    fear                  double precision,
    surprise              double precision,
    sadness               double precision,
    disgust               double precision,
    anger                 double precision,
    anticipation          double precision,
    failure_details       character varying(2000),
    CONSTRAINT youtube_short_candidates_pkey PRIMARY KEY (id)
);

-- one row per video, no matter how many times a channel gets re-synced
CREATE UNIQUE INDEX IF NOT EXISTS uk_youtube_short_candidate_video
    ON public.youtube_short_candidates (youtube_video_id);

-- the "newest shorts for this account" query
CREATE INDEX IF NOT EXISTS idx_youtube_short_account_published
    ON public.youtube_short_candidates (youtube_account_id, published_at);

CREATE INDEX IF NOT EXISTS idx_youtube_short_confidence
    ON public.youtube_short_candidates (confidence);

CREATE INDEX IF NOT EXISTS idx_youtube_short_state
    ON public.youtube_short_candidates (analysis_state);

-- separate statement so re-running on a db that already has the table doesn't
-- trip over a duplicate constraint
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_youtube_short_candidate_account'
    ) THEN
        ALTER TABLE public.youtube_short_candidates
            ADD CONSTRAINT fk_youtube_short_candidate_account
            FOREIGN KEY (youtube_account_id) REFERENCES public.social_media_accounts (id);
    END IF;
END $$;

-- the three @ElementCollection side tables

CREATE TABLE IF NOT EXISTS public.youtube_short_candidate_tags (
    candidate_id uuid NOT NULL,
    tag          character varying(255)
);

CREATE TABLE IF NOT EXISTS public.youtube_short_analysis_evidence (
    candidate_id uuid NOT NULL,
    evidence     character varying(1000)
);

CREATE TABLE IF NOT EXISTS public.youtube_short_analysis_warnings (
    candidate_id uuid NOT NULL,
    warning      character varying(1000)
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_youtube_short_tags_candidate') THEN
        ALTER TABLE public.youtube_short_candidate_tags
            ADD CONSTRAINT fk_youtube_short_tags_candidate
            FOREIGN KEY (candidate_id) REFERENCES public.youtube_short_candidates (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_youtube_short_evidence_candidate') THEN
        ALTER TABLE public.youtube_short_analysis_evidence
            ADD CONSTRAINT fk_youtube_short_evidence_candidate
            FOREIGN KEY (candidate_id) REFERENCES public.youtube_short_candidates (id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_youtube_short_warnings_candidate') THEN
        ALTER TABLE public.youtube_short_analysis_warnings
            ADD CONSTRAINT fk_youtube_short_warnings_candidate
            FOREIGN KEY (candidate_id) REFERENCES public.youtube_short_candidates (id);
    END IF;
END $$;
