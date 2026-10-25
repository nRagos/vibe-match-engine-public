-- Keep additions out of the already applied V11 cutover migration.
ALTER TABLE youtube_short_candidates ADD COLUMN imentiv_audio_job_id varchar(128);

-- Keep the old creator result for reference before the first refreshed video replaces it.
ALTER TABLE creators ADD COLUMN previous_emotion_profile jsonb;
ALTER TABLE creators ADD COLUMN previous_analysed_content_count integer NOT NULL DEFAULT 0;
UPDATE creators c SET previous_emotion_profile = (
    SELECT jsonb_object_agg(lower(w.emotion), w.weight)
    FROM emotional_profiles p JOIN emotion_vector_weights w ON w.emotion_vector_id = p.emotion_vector_id
    WHERE p.id = c.emotional_profile_id
), previous_analysed_content_count = c.uploaded_content_count;
