-- V7: Vibe matching is now emotional-only (see VibeMatchService). Category overlap and
-- platform compatibility were never epistemologically vibe signals; that eligibility
-- concern now lives entirely in the creator filtering step that runs before matching.
-- overall_score now always equals emotional_alignment_score.

ALTER TABLE vibe_match_scores
    DROP COLUMN category_overlap_score,
    DROP COLUMN platform_compatibility_score;
