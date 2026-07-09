--
-- PostgreSQL database dump
--

\restrict folefigw7MXV0exoDMaeRn6X6eF8LbhOSA9Y0GwoS5J23GSxopDlMlvhghSnj2Y

-- Dumped from database version 16.13 (Debian 16.13-1.pgdg13+1)
-- Dumped by pg_dump version 16.13 (Debian 16.13-1.pgdg13+1)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: brands; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.brands (
    id uuid NOT NULL,
    description character varying(255),
    industry character varying(255) NOT NULL,
    name character varying(255) NOT NULL
);


--
-- Name: campaign_content_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.campaign_content_categories (
    campaign_id uuid NOT NULL,
    category character varying(255)
);


--
-- Name: campaign_keywords; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.campaign_keywords (
    campaign_id uuid NOT NULL,
    keyword character varying(255)
);


--
-- Name: campaigns; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.campaigns (
    id uuid NOT NULL,
    approved_at timestamp(6) with time zone,
    approved_by character varying(255),
    created_at timestamp(6) with time zone,
    created_by character varying(255),
    description character varying(2000),
    end_date date,
    name character varying(255) NOT NULL,
    objective character varying(255) NOT NULL,
    proposition character varying(255) NOT NULL,
    start_date date,
    status character varying(255) NOT NULL,
    updated_at timestamp(6) with time zone,
    verification_badge_required boolean NOT NULL,
    vibe_match_threshold numeric(38,2) NOT NULL,
    brand_id uuid NOT NULL,
    emotional_profile_id uuid NOT NULL,
    follower_max bigint,
    region character varying(255),
    target_anger double precision,
    target_edginess double precision,
    target_empowerment double precision,
    target_excitement double precision,
    target_inspiration double precision,
    target_intensity double precision,
    target_joy double precision,
    target_playfulness double precision,
    target_sadness double precision,
    target_serenity double precision,
    target_seriousness double precision,
    target_warmth double precision,
    CONSTRAINT campaigns_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING_APPROVAL'::character varying, 'APPROVED'::character varying, 'MATCHING'::character varying, 'REVIEWING'::character varying, 'FINALISED'::character varying, 'ARCHIVED'::character varying])::text[])))
);


--
-- Name: creator_audience_interests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.creator_audience_interests (
    creator_id uuid NOT NULL,
    interest character varying(255)
);


--
-- Name: creator_audience_locations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.creator_audience_locations (
    creator_id uuid NOT NULL,
    location character varying(255)
);


--
-- Name: creator_content_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.creator_content_categories (
    creator_id uuid NOT NULL,
    category character varying(255)
);


--
-- Name: creator_languages; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.creator_languages (
    creator_id uuid NOT NULL,
    language character varying(255)
);


--
-- Name: creators; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.creators (
    id uuid NOT NULL,
    bio character varying(1000),
    created_at timestamp(6) with time zone,
    name character varying(255) NOT NULL,
    profile_image_url character varying(255),
    updated_at timestamp(6) with time zone,
    emotional_profile_id uuid,
    audience_max_age integer,
    audience_min_age integer,
    uploaded_content_count integer NOT NULL
);


--
-- Name: emotion_vector_weights; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.emotion_vector_weights (
    emotion_vector_id uuid NOT NULL,
    weight double precision NOT NULL,
    emotion character varying(255) NOT NULL,
    CONSTRAINT emotion_vector_weights_emotion_check CHECK (((emotion)::text = ANY ((ARRAY['JOY'::character varying, 'TRUST'::character varying, 'ANTICIPATION'::character varying, 'SADNESS'::character varying, 'ANGER'::character varying])::text[])))
);


--
-- Name: emotion_vectors; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.emotion_vectors (
    id uuid NOT NULL
);


--
-- Name: emotional_arc_segments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.emotional_arc_segments (
    id uuid NOT NULL,
    confidence_score double precision NOT NULL,
    end_position double precision NOT NULL,
    end_second integer,
    start_position double precision NOT NULL,
    start_second integer,
    emotional_arc_id uuid NOT NULL,
    emotion_vector_id uuid NOT NULL,
    segment_order integer
);


--
-- Name: emotional_arcs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.emotional_arcs (
    id uuid NOT NULL,
    arc_shape character varying(255) NOT NULL,
    average_intensity double precision NOT NULL,
    confidence_score double precision NOT NULL,
    peak_emotion character varying(255),
    peak_intensity double precision NOT NULL,
    volatility_score double precision NOT NULL,
    CONSTRAINT emotional_arcs_arc_shape_check CHECK (((arc_shape)::text = ANY ((ARRAY['STABLE'::character varying, 'RISING'::character varying, 'FALLING'::character varying, 'SPIKING'::character varying, 'MIXED'::character varying])::text[]))),
    CONSTRAINT emotional_arcs_peak_emotion_check CHECK (((peak_emotion)::text = ANY ((ARRAY['JOY'::character varying, 'TRUST'::character varying, 'ANTICIPATION'::character varying, 'SADNESS'::character varying, 'ANGER'::character varying])::text[])))
);


--
-- Name: emotional_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.emotional_profiles (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone,
    emotional_model character varying(255) NOT NULL,
    updated_at timestamp(6) with time zone,
    emotion_vector_id uuid NOT NULL,
    emotional_arc_id uuid
);


--
-- Name: platform_requirements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.platform_requirements (
    id bigint NOT NULL,
    min_engagement_rate numeric(5,4) NOT NULL,
    min_followers_or_subscribers double precision NOT NULL,
    platform character varying(255) NOT NULL,
    required boolean NOT NULL,
    campaign_id uuid NOT NULL,
    CONSTRAINT platform_requirements_platform_check CHECK (((platform)::text = ANY ((ARRAY['TIKTOK'::character varying, 'INSTAGRAM'::character varying, 'YOUTUBE'::character varying])::text[])))
);


--
-- Name: platform_requirements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.platform_requirements ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.platform_requirements_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: social_media_accounts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.social_media_accounts (
    platform_type character varying(31) NOT NULL,
    id uuid NOT NULL,
    account_url character varying(255),
    engagement_rate numeric(5,4) NOT NULL,
    follower_count bigint NOT NULL,
    last_synced_at timestamp(6) with time zone,
    platform character varying(255) NOT NULL,
    username character varying(255) NOT NULL,
    verified boolean NOT NULL,
    creator_id uuid NOT NULL,
    CONSTRAINT social_media_accounts_platform_check CHECK (((platform)::text = ANY ((ARRAY['TIKTOK'::character varying, 'INSTAGRAM'::character varying, 'YOUTUBE'::character varying])::text[])))
);


--
-- Name: vibe_match_scores; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vibe_match_scores (
    id uuid NOT NULL,
    calculated_at timestamp(6) with time zone NOT NULL,
    category_overlap_score numeric(5,4) NOT NULL,
    emotional_alignment_score numeric(5,4) NOT NULL,
    meets_threshold boolean NOT NULL,
    overall_score numeric(5,4) NOT NULL,
    platform_compatibility_score numeric(5,4) NOT NULL,
    campaign_id uuid NOT NULL,
    creator_id uuid NOT NULL
);


--
-- Name: brands brands_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.brands
    ADD CONSTRAINT brands_pkey PRIMARY KEY (id);


--
-- Name: campaigns campaigns_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaigns
    ADD CONSTRAINT campaigns_pkey PRIMARY KEY (id);


--
-- Name: creators creators_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creators
    ADD CONSTRAINT creators_pkey PRIMARY KEY (id);


--
-- Name: emotion_vectors emotion_vectors_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotion_vectors
    ADD CONSTRAINT emotion_vectors_pkey PRIMARY KEY (id);


--
-- Name: emotional_arc_segments emotional_arc_segments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_arc_segments
    ADD CONSTRAINT emotional_arc_segments_pkey PRIMARY KEY (id);


--
-- Name: emotional_arcs emotional_arcs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_arcs
    ADD CONSTRAINT emotional_arcs_pkey PRIMARY KEY (id);


--
-- Name: emotional_profiles emotional_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_profiles
    ADD CONSTRAINT emotional_profiles_pkey PRIMARY KEY (id);


--
-- Name: platform_requirements platform_requirements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_requirements
    ADD CONSTRAINT platform_requirements_pkey PRIMARY KEY (id);


--
-- Name: social_media_accounts social_media_accounts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.social_media_accounts
    ADD CONSTRAINT social_media_accounts_pkey PRIMARY KEY (id);


--
-- Name: creators uk1l4in5dtqiq6sxeefoh360a6p; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creators
    ADD CONSTRAINT uk1l4in5dtqiq6sxeefoh360a6p UNIQUE (emotional_profile_id);


--
-- Name: campaigns uk5oc2rke96jahjsuc5ubr0b4r3; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaigns
    ADD CONSTRAINT uk5oc2rke96jahjsuc5ubr0b4r3 UNIQUE (emotional_profile_id);


--
-- Name: emotional_profiles ukj2wcmfm3n69jh6rfcij3v5h7h; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_profiles
    ADD CONSTRAINT ukj2wcmfm3n69jh6rfcij3v5h7h UNIQUE (emotional_arc_id);


--
-- Name: emotional_profiles ukpyek8yl35brj68eid3opwrntw; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_profiles
    ADD CONSTRAINT ukpyek8yl35brj68eid3opwrntw UNIQUE (emotion_vector_id);


--
-- Name: emotional_arc_segments uksc2r7rkkoq3vba11umndwx8cb; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_arc_segments
    ADD CONSTRAINT uksc2r7rkkoq3vba11umndwx8cb UNIQUE (emotion_vector_id);


--
-- Name: emotion_vector_weights uq_emotion_vector_emotion; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotion_vector_weights
    ADD CONSTRAINT uq_emotion_vector_emotion PRIMARY KEY (emotion_vector_id, emotion);


--
-- Name: platform_requirements uq_platform_requirements_campaign_platform; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_requirements
    ADD CONSTRAINT uq_platform_requirements_campaign_platform UNIQUE (campaign_id, platform);


--
-- Name: vibe_match_scores uq_score_creator_campaign; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vibe_match_scores
    ADD CONSTRAINT uq_score_creator_campaign UNIQUE (creator_id, campaign_id);


--
-- Name: vibe_match_scores vibe_match_scores_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vibe_match_scores
    ADD CONSTRAINT vibe_match_scores_pkey PRIMARY KEY (id);


--
-- Name: vibe_match_scores fk4bihuvap325tywb3joyyhj737; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vibe_match_scores
    ADD CONSTRAINT fk4bihuvap325tywb3joyyhj737 FOREIGN KEY (campaign_id) REFERENCES public.campaigns(id);


--
-- Name: emotional_arc_segments fk9v0bdxm5dlfaioc0gh6jkntuv; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_arc_segments
    ADD CONSTRAINT fk9v0bdxm5dlfaioc0gh6jkntuv FOREIGN KEY (emotion_vector_id) REFERENCES public.emotion_vectors(id);


--
-- Name: emotional_arc_segments fkak3avgb3ycbjjjk16t39ncoyr; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_arc_segments
    ADD CONSTRAINT fkak3avgb3ycbjjjk16t39ncoyr FOREIGN KEY (emotional_arc_id) REFERENCES public.emotional_arcs(id);


--
-- Name: campaigns fkhgwkpomgqrq3w60g4t1va9c43; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaigns
    ADD CONSTRAINT fkhgwkpomgqrq3w60g4t1va9c43 FOREIGN KEY (brand_id) REFERENCES public.brands(id);


--
-- Name: campaigns fkhygq57kkwasu13cna8nbra1re; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaigns
    ADD CONSTRAINT fkhygq57kkwasu13cna8nbra1re FOREIGN KEY (emotional_profile_id) REFERENCES public.emotional_profiles(id);


--
-- Name: social_media_accounts fkiuk6jbfjui3lut0fpwqpvfjao; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.social_media_accounts
    ADD CONSTRAINT fkiuk6jbfjui3lut0fpwqpvfjao FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- Name: campaign_keywords fkiysjg2bfvghcojtutgmi8cyhu; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaign_keywords
    ADD CONSTRAINT fkiysjg2bfvghcojtutgmi8cyhu FOREIGN KEY (campaign_id) REFERENCES public.campaigns(id);


--
-- Name: creator_audience_interests fkj3bh9k8yfv5f1qg8mqutn9ojb; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creator_audience_interests
    ADD CONSTRAINT fkj3bh9k8yfv5f1qg8mqutn9ojb FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- Name: creator_audience_locations fkjnryjxrunq1hf06offakuvhrm; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creator_audience_locations
    ADD CONSTRAINT fkjnryjxrunq1hf06offakuvhrm FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- Name: emotional_profiles fkmkxmd94dsjbx7fl77a39higu; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_profiles
    ADD CONSTRAINT fkmkxmd94dsjbx7fl77a39higu FOREIGN KEY (emotion_vector_id) REFERENCES public.emotion_vectors(id);


--
-- Name: emotional_profiles fkmwodnu5h8fue3txnwwrm25m5l; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotional_profiles
    ADD CONSTRAINT fkmwodnu5h8fue3txnwwrm25m5l FOREIGN KEY (emotional_arc_id) REFERENCES public.emotional_arcs(id);


--
-- Name: vibe_match_scores fkn1kn1iwoorrjwajameq6a7pra; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vibe_match_scores
    ADD CONSTRAINT fkn1kn1iwoorrjwajameq6a7pra FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- Name: platform_requirements fkorsltdvvwkl8dsa76dgamw608; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_requirements
    ADD CONSTRAINT fkorsltdvvwkl8dsa76dgamw608 FOREIGN KEY (campaign_id) REFERENCES public.campaigns(id);


--
-- Name: creator_languages fkq0n1mbah86r5dq0pr99bo8n7w; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creator_languages
    ADD CONSTRAINT fkq0n1mbah86r5dq0pr99bo8n7w FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- Name: emotion_vector_weights fkruaiix80onv2cu90up19tq1wu; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.emotion_vector_weights
    ADD CONSTRAINT fkruaiix80onv2cu90up19tq1wu FOREIGN KEY (emotion_vector_id) REFERENCES public.emotion_vectors(id);


--
-- Name: creators fksgcwyicmt3c40c4abi8ohnrkc; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creators
    ADD CONSTRAINT fksgcwyicmt3c40c4abi8ohnrkc FOREIGN KEY (emotional_profile_id) REFERENCES public.emotional_profiles(id);


--
-- Name: campaign_content_categories fktjfmgvaccs8ktnp7wslqqqvgv; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campaign_content_categories
    ADD CONSTRAINT fktjfmgvaccs8ktnp7wslqqqvgv FOREIGN KEY (campaign_id) REFERENCES public.campaigns(id);


--
-- Name: creator_content_categories fktl4xbwmysxnsw0rkkm6mtf71q; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.creator_content_categories
    ADD CONSTRAINT fktl4xbwmysxnsw0rkkm6mtf71q FOREIGN KEY (creator_id) REFERENCES public.creators(id);


--
-- PostgreSQL database dump complete
--

\unrestrict folefigw7MXV0exoDMaeRn6X6eF8LbhOSA9Y0GwoS5J23GSxopDlMlvhghSnj2Y

