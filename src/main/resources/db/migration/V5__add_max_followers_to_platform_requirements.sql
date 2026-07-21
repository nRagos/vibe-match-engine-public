-- V5: Add an optional follower ceiling to platform_requirements.
--
-- The campaign builder's per-platform slider now captures a max as well as a
-- min. Nullable on purpose: existing rows predate this column and "no
-- ceiling" is a legitimate state - matching doesn't enforce it yet either.

ALTER TABLE public.platform_requirements
    ADD COLUMN max_followers_or_subscribers double precision;
