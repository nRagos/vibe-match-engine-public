import { useEffect, useState } from 'react';

import Roadmap from '../components/screen elements/Roadmap';
import RainbowWord from '../components/screen elements/RainbowWord';
import { fetchDashboardStats } from '../controllers/statsController';

const DASH = '—';

export default function HomePage() {
    const [stats, setStats] = useState(null);
    const [statsError, setStatsError] = useState(false);
    const [reloadToken, setReloadToken] = useState(0);

    useEffect(() => {
        let cancelled = false;
        fetchDashboardStats()
            .then(value => { if (!cancelled) { setStats(value); setStatsError(false); } })
            .catch(() => { if (!cancelled) { setStats(null); setStatsError(true); } });
        return () => { cancelled = true; };
    }, [reloadToken]);

    return (
        <div className="home-page">
            {/* headline left, the numbers riding along on the right */}
            <header className="home-hero">
                <div className="home-hero-copy">
                    <p className="form-label">VIBEMATCH</p>
                    <h1>
                        Match creators on <RainbowWord word="vibes" rainbow />, not just metrics.
                    </h1>
                    <p>Describe the <RainbowWord word="vibe" /> your campaign needs. We score every creator against it.</p>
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

            {statsError && <div className="request-error" role="alert">
                <span>Dashboard statistics could not be loaded.</span>
                <button className="pill" type="button" onClick={() => { setStatsError(false); setReloadToken(value => value + 1); }}>Try again</button>
            </div>}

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
                        muted so it doesn't fight the vivid pills elsewhere on the page.
                        themed via CSS vars (see --home-point-1..3 in index.css) so the
                        colourblind themes get their own safe set instead of these exact hues */}
                    <div className="home-about-point" style={{ "--point": "var(--home-point-1)" }}>
                        <h3>Describe the <RainbowWord word="vibe" rainbow /></h3>
                        <p>Set the 8 emotion dials yourself, or describe the brief and let AI place them.</p>
                    </div>
                    <div className="home-about-point" style={{ "--point": "var(--home-point-2)" }}>
                        <h3>We read the creators</h3>
                        <p>Video context, vocal expression and text are analysed on those same emotion axes.</p>
                    </div>
                    <div className="home-about-point" style={{ "--point": "var(--home-point-3)" }}>
                        <h3>Get a ranked shortlist</h3>
                        <p>Every match comes with the reason behind its score, not just a number.</p>
                    </div>
                </div>
            </section>
        </div>
    );
}
