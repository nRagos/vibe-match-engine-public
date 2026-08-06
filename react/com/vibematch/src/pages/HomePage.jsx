import { useEffect, useState } from 'react';

import Roadmap from '../components/screen elements/Roadmap';
import { fetchDashboardStats } from '../controllers/statsController';

const DASH = '—';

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
                    <h1>Match creators on feelings, not metrics.</h1>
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

            {/* what you can do, each with a way in. deliberately NOT a numbered process -
                these are separate use cases, not steps */}
            <section className="home-actions" aria-labelledby="capabilities-title">
                <h2 id="capabilities-title" className="visually-hidden">What you can do</h2>
                <Roadmap />
            </section>
        </div>
    );
}
