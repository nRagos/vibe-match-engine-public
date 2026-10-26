-- Optional provenance: older results remain readable without manufacturing historical evidence.
ALTER TABLE emotional_profiles ADD COLUMN evidence_coverage jsonb;
ALTER TABLE vibe_match_scores ADD COLUMN explanation_snapshot jsonb;
ALTER TABLE campaigns ADD COLUMN campaign_suggestion jsonb;
