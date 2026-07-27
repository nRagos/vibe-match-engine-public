-- YouTube account metadata was added after the baseline migration. Existing
-- accounts therefore have NULL values, which cannot be hydrated into the
-- primitive boolean fields on YoutubeAccount.
--
-- ADD COLUMN IF NOT EXISTS also keeps a new database (created only from the
-- Flyway baseline) aligned with the entity model.
ALTER TABLE public.social_media_accounts
    ADD COLUMN IF NOT EXISTS youtube_channel_id VARCHAR(32),
    ADD COLUMN IF NOT EXISTS subscriber_count_hidden BOOLEAN,
    ADD COLUMN IF NOT EXISTS api_managed BOOLEAN;

UPDATE public.social_media_accounts
SET subscriber_count_hidden = FALSE
WHERE subscriber_count_hidden IS NULL;

UPDATE public.social_media_accounts
SET api_managed = FALSE
WHERE api_managed IS NULL;

ALTER TABLE public.social_media_accounts
    ALTER COLUMN subscriber_count_hidden SET DEFAULT FALSE,
    ALTER COLUMN subscriber_count_hidden SET NOT NULL,
    ALTER COLUMN api_managed SET DEFAULT FALSE,
    ALTER COLUMN api_managed SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_social_media_accounts_youtube_channel_id
    ON public.social_media_accounts (youtube_channel_id)
    WHERE youtube_channel_id IS NOT NULL;
