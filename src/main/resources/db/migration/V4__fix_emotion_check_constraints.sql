-- V4: Expand emotion check constraints to include all 8 Plutchik emotions.
--
-- The ProfileEmotions enum defines 8 emotions (JOY, TRUST, FEAR, SURPRISE,
-- SADNESS, DISGUST, ANGER, ANTICIPATION), but FEAR, SURPRISE, and DISGUST
-- are missing from the database constraints, which causes inserts to fail
-- whenever the EmotionTheoryMapper or Gemini pipeline produces weights for
-- those three axes.

-- 1. Fix emotion_vector_weights: drop the old 5-emotion constraint, add all 8.
ALTER TABLE public.emotion_vector_weights
    DROP CONSTRAINT emotion_vector_weights_emotion_check;

ALTER TABLE public.emotion_vector_weights
    ADD CONSTRAINT emotion_vector_weights_emotion_check
    CHECK (((emotion)::text = ANY ((ARRAY[
        'JOY'::character varying,
        'TRUST'::character varying,
        'FEAR'::character varying,
        'SURPRISE'::character varying,
        'SADNESS'::character varying,
        'DISGUST'::character varying,
        'ANGER'::character varying,
        'ANTICIPATION'::character varying
    ])::text[])));

-- 2. Fix emotional_arcs.peak_emotion: drop the old 5-emotion constraint, add all 8.
ALTER TABLE public.emotional_arcs
    DROP CONSTRAINT emotional_arcs_peak_emotion_check;

ALTER TABLE public.emotional_arcs
    ADD CONSTRAINT emotional_arcs_peak_emotion_check
    CHECK (((peak_emotion)::text = ANY ((ARRAY[
        'JOY'::character varying,
        'TRUST'::character varying,
        'FEAR'::character varying,
        'SURPRISE'::character varying,
        'SADNESS'::character varying,
        'DISGUST'::character varying,
        'ANGER'::character varying,
        'ANTICIPATION'::character varying
    ])::text[])));
