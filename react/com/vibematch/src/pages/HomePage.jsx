import { useEffect, useState } from 'react';
import { Megaphone, Plus, ScanSearch } from 'lucide-react';
import { Link } from 'react-router-dom';

import { GeneralCard } from '../components/screen elements/Card';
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
            <header className="page-header">
                <p className="form-label">OVERVIEW</p>
                <h1>Welcome to VibeMatch</h1>
                <p>Build campaigns, discover aligned creators, and turn content into emotional insight.</p>
            </header>

            <section className="signal-grid" aria-label="Dashboard statistics">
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
                    <p className="form-label">Average match score</p>
                </div>
            </section>

            <section className="home-actions" aria-labelledby="quick-actions-title">
                <div className="section-heading">
                    <div>
                        <p className="form-label">WORKSPACE</p>
                        <h2 id="quick-actions-title">Quick actions</h2>
                    </div>
                </div>
                <div className="campaign-grid">
                    <Link to="/newcampaign">
                        <GeneralCard title="New Campaign" content="Define a brief and match it with the right creators." icon={Plus} />
                    </Link>
                    <Link to="/viewcampaigns">
                        <GeneralCard title="View Campaigns" content="Review active campaigns and creator shortlists." icon={Megaphone} />
                    </Link>
                    <Link to="/analysecreator">
                        <GeneralCard title="Analyse Creator" content="Scan a YouTube creator and refresh their emotional profile." icon={ScanSearch} />
                    </Link>
                </div>
            </section>
        </div>
    );
}
