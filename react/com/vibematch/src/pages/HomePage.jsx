import { useEffect, useState } from 'react';

import Roadmap from '../components/screen elements/Roadmap';
import { fetchDashboardStats } from '../controllers/statsController';

const DASH = '—';

// "vibes" one letter, one emotion colour - the same palette every score is drawn in,
// so the rainbow is the product's own, not clip art
const VIBES_COLOURS = ["#f97316", "#4ade80", "#a855f7", "#38bdf8", "#ec4899"];

export default function HomePage() {
    const [stats, setStats] = useState(null);

    useEffect(() => {
        fetchDashboardStats()
            .then(setStats)
            .catch(() => setStats(null));
    }, []);

    return (
        <div className="home-page">
            {/* headline left, the numbers riding along on the right */}
            <header className="home-hero">
                <div className="home-hero-copy">
                    <p className="form-label">VIBEMATCH</p>
                    <h1>
                        Match creators on{" "}
                        {/* aria-label on the wrapper - without it a screen reader spells out v-i-b-e-s */}
                        <span aria-label="vibes">
                            {"vibes".split("").map((letter, i) => (
                                <span key={i} aria-hidden="true" style={{ color: VIBES_COLOURS[i] }}>{letter}</span>
                            ))}
                        </span>
                        , not just metrics.
                    </h1>
                    <p>Describe the vibe your campaign needs. We score every creator against it.</p>
                </div>

                <section className="signal-grid signal-grid--compact" aria-label="Dashboard statistics">
                    <div className="signal-card">
                        <span className="signal-weight">{stats?.activeCampaigns ?? DASH}</span>
                        <p className="form-label">Active campaigns</p>
                    </div>
                    <div className="signal-card">
                        <span className="signal-weight">{stats?.creatorsTracked ?? DASH}</span>
                        <p className="form-label">Creators tracked</p>
                    </div>
                    <div className="signal-card">
                        <span className="signal-weight">
                            {stats?.averageMatchScore != null ? Math.round(stats.averageMatchScore) : DASH}
                            {stats?.averageMatchScore != null && <span className="stat-percent">%</span>}
                        </span>
                        <p className="form-label">Avg match score</p>
                    </div>
                </section>
            </header>

            {/* separate use cases, NOT a numbered process - they aren't steps */}
            <section className="home-actions" aria-labelledby="capabilities-title">
                <h2 id="capabilities-title" className="visually-hidden">What you can do</h2>
                <Roadmap />
            </section>

            {/* the "what even is this" section. three beats, not an essay - if someone
                reads one line it should still land */}
            <section className="home-about" aria-labelledby="about-title">
                <h2 id="about-title">What VibeMatch is for</h2>
                <p className="home-about-lede">
                    Follower counts tell you how many. They don't tell you how it feels.
                </p>
                <div className="home-about-grid">
                    {/* each point wears a dialled-down version of an emotion colour - still
                        ties the section to the palette the rest of the app scores on, but
                        muted so it doesn't fight the vivid pills elsewhere on the page */}
                    <div className="home-about-point" style={{ "--point": "#c17d54" }}>
                        <h3>Describe the vibe</h3>
                        <p>Set the 12 emotion dials yourself, or describe the brief and let AI place them.</p>
                    </div>
                    <div className="home-about-point" style={{ "--point": "#7fa88a" }}>
                        <h3>We read the creators</h3>
                        <p>AI profiles their real content — video, audio, images — on those same axes.</p>
                    </div>
                    <div className="home-about-point" style={{ "--point": "#7191a8" }}>
                        <h3>Get a ranked shortlist</h3>
                        <p>Every match comes with the reason behind its score, not just a number.</p>
                    </div>
                </div>
            </section>
        </div>
    );
}
