-- Gabriel: job identifiers survive interrupted requests; paid submissions are never replayed blindly.
ALTER TABLE youtube_short_candidates ADD COLUMN imentiv_video_job_id varchar(128);
ALTER TABLE youtube_short_candidates ADD COLUMN imentiv_video_job_metadata jsonb;
-- A retained complete reading keeps its own time when a later refresh is partial.
ALTER TABLE youtube_short_candidates ADD COLUMN previous_analysed_at timestamptz;
