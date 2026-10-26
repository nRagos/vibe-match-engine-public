-- The integration profile disables PostgreSQL Flyway migrations for its H2 database.
-- Audience profiles are JDBC-owned rather than JPA entities, so supply their read schema.
CREATE TABLE IF NOT EXISTS creator_audience_profiles (
    creator_id uuid PRIMARY KEY,
    shorts_analysed integer NOT NULL,
    comment_count integer NOT NULL,
    plutchik_scores varchar NOT NULL,
    raw_emotions varchar NOT NULL,
    updated_at timestamp with time zone NOT NULL
);
