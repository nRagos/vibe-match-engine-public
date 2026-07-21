import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { GeneralCard } from "../components/screen elements/Card";
import { Plus, Megaphone, Upload } from 'lucide-react';
import { fetchDashboardStats } from "../controllers/statsController";

// shown while stats are loading, and forever if the backend's asleep -
// a home page shouldn't yell about that, it should just shrug politely
const DASH = "—";

export default function HomePage() {
    const [stats, setStats] = useState(null);

    useEffect(() => {
        fetchDashboardStats()
            .then(setStats)
            .catch(() => setStats(null)); // stay quiet, tiles just keep showing dashes
    }, []);

    return (
        <div>
            <h1>Home Page</h1>

            {/* three headline numbers - reusing the score-explainer tile classes
                from the shortlist page so this matches the app's look for free */}
            <div className="signal-grid" style={{ marginTop: "1.5rem" }}>
                <div className="signal-card">
                    <span className="signal-weight">{stats?.activeCampaigns ?? DASH}</span>
                    <p className="form-label" style={{ marginTop: "0.4rem", marginBottom: 0 }}>ACTIVE CAMPAIGNS</p>
                </div>
                <div className="signal-card">
                    <span className="signal-weight">{stats?.creatorsTracked ?? DASH}</span>
                    <p className="form-label" style={{ marginTop: "0.4rem", marginBottom: 0 }}>CREATORS TRACKED</p>
                </div>
                <div className="signal-card">
                    <span className="signal-weight">
                        {stats?.averageMatchScore != null ? Math.round(stats.averageMatchScore) : DASH}
                        {stats?.averageMatchScore != null && <span className="stat-percent">%</span>}
                    </span>
                    <p className="form-label" style={{ marginTop: "0.4rem", marginBottom: 0 }}>AVG MATCH SCORE</p>
                </div>
            </div>

            {/* the cards pick their own column count now thanks to campaign-grid */}
            <div className="campaign-grid" style={{ marginTop: "2rem" }}>
                <Link to="/newcampaign">
                    <GeneralCard title="New Campaign" content="lets create a new campaign" icon={Plus} />
                </Link>
                <Link to="/viewcampaigns">
                    <GeneralCard title="View Campaigns" content="lets view some campaigns" icon={Megaphone} />
                </Link>
                {/* custom creator list tile benched along with the sidebar link */}
                {/* <Link to="/customlist">
                    <GeneralCard title="Custom Creator List " content="**COMING SOON** lets view some custom creator lists" icon={Users} />
                </Link> */}
                <Link to="/contentupload">
                    <GeneralCard title="Content Upload" content="lets upload some content" icon={Upload} />
                </Link>
            </div>
        </div>
    );
}
