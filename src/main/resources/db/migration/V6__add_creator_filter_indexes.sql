-- V6: Add indexes supporting the CreatorFilterSpecifications EXISTS subqueries.
-- Without these, the platform/follower-range, category-overlap, and verification
-- filters each fall back to sequential scans of social_media_accounts and
-- creator_content_categories.

-- Composite: covers the platform + follower_count filter simultaneously
CREATE INDEX IF NOT EXISTS idx_sma_platform_follower_count
    ON social_media_accounts (platform, follower_count);

-- Covers FK joins from creator side
CREATE INDEX IF NOT EXISTS idx_sma_creator_id
    ON social_media_accounts (creator_id);

-- Partial index: only the verified rows, which are the minority we ever filter on
CREATE INDEX IF NOT EXISTS idx_sma_verified_true
    ON social_media_accounts (creator_id) WHERE verified = true;

-- Covers the categories lookup
CREATE INDEX IF NOT EXISTS idx_ccc_creator_id
    ON creator_content_categories (creator_id);
CREATE INDEX IF NOT EXISTS idx_ccc_category
    ON creator_content_categories (category);
