-- V5: Move follower_max column from campaigns to platform_requirements.
-- This migration is necessary to better align the data model with the correct requirements.
-- The follower_max column in the campaigns table is being moved to the platform_requirements table.

ALTER TABLE platform_requirements 
       ADD COLUMN max_followers_or_subscribers DOUBLE PRECISION;
   
   UPDATE platform_requirements pr
   SET max_followers_or_subscribers = (
       SELECT c.follower_max FROM campaigns c WHERE c.id = pr.campaign_id
   );
   
ALTER TABLE campaigns DROP COLUMN follower_max;