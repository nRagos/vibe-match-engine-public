-- One replaceable, compact dataset per Short; no comment or export history.
CREATE TABLE public.youtube_comment_preparations (
    candidate_id uuid PRIMARY KEY REFERENCES public.youtube_short_candidates(id) ON DELETE CASCADE,
    attempt_id uuid NOT NULL,
    attempt_status varchar(16) NOT NULL,
    requested_at timestamptz NOT NULL,
    finished_at timestamptz,
    lease_owner uuid,
    lease_until timestamptz,
    failure_details varchar(300),
    dataset_id uuid UNIQUE,
    collected_at timestamptz,
    expires_at timestamptz,
    comment_count integer NOT NULL DEFAULT 0 CHECK (comment_count >= 0),
    text_bytes bigint NOT NULL DEFAULT 0 CHECK (text_bytes >= 0),
    sampled boolean NOT NULL DEFAULT false,
    limit_reason varchar(24),
    payload jsonb,
    CONSTRAINT ck_comment_preparation_status CHECK
        (attempt_status IN ('QUEUED', 'FETCHING', 'READY', 'FAILED', 'EXPIRED')),
    CONSTRAINT ck_comment_payload CHECK (payload IS NULL OR jsonb_typeof(payload) = 'array')
);
CREATE INDEX idx_youtube_comment_expiry ON public.youtube_comment_preparations(expires_at)
    WHERE payload IS NOT NULL;
