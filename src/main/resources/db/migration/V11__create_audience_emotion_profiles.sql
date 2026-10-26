-- Audience emotion read from a Short's public comments. A complementary insight only:
-- nothing here feeds creator scoring, the creator emotional profile, or matching.
-- Only aggregate scores are kept; comment text lives (and expires) in youtube_comment_preparations.
CREATE TABLE public.youtube_audience_analyses (
    candidate_id uuid PRIMARY KEY REFERENCES public.youtube_short_candidates(id) ON DELETE CASCADE,
    comment_count integer NOT NULL CHECK (comment_count > 0),
    truncated boolean NOT NULL DEFAULT false,
    plutchik_scores jsonb NOT NULL,
    raw_emotions jsonb NOT NULL,
    analysed_at timestamptz NOT NULL,
    CONSTRAINT ck_audience_plutchik CHECK (jsonb_typeof(plutchik_scores) = 'object'),
    CONSTRAINT ck_audience_raw CHECK (jsonb_typeof(raw_emotions) = 'object')
);

-- Comment-count-weighted rollup of a creator's per-Short audience analyses.
CREATE TABLE public.creator_audience_profiles (
    creator_id uuid PRIMARY KEY REFERENCES public.creators(id) ON DELETE CASCADE,
    shorts_analysed integer NOT NULL CHECK (shorts_analysed > 0),
    comment_count integer NOT NULL CHECK (comment_count > 0),
    plutchik_scores jsonb NOT NULL,
    raw_emotions jsonb NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT ck_creator_audience_plutchik CHECK (jsonb_typeof(plutchik_scores) = 'object'),
    CONSTRAINT ck_creator_audience_raw CHECK (jsonb_typeof(raw_emotions) = 'object')
);
