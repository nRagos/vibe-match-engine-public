import { useState } from 'react';
import { NavLink } from 'react-router-dom';
import { Home, Megaphone, ScanSearch, Settings } from 'lucide-react';
import SettingsPanel from './SettingsPanel';

// same NavLink trick the sidebar used - it knows when you're already on that page,
// so the current one can look bold n important
const linkClass = ({ isActive }) =>
    isActive ? "topnav-link topnav-link-active" : "topnav-link";

// the nav moved upstairs. logo on the left, page links next to it, settings gear
// parked on the right. the big black "new campaign" button retired - the roadmap
// and the quick action cards both point at it now, it was doing the job three times
function TopNav() {
    const [settingsOpen, setSettingsOpen] = useState(false);

    return (
        <>
            <header className="topnav">

                {/* the brand corner - little black tile + name + fancy tagline */}
                <div className="topnav-brand">
                    <img src="/logo.svg" alt="" className="topnav-logo" />
                    <div>
                        <div className="topnav-name">VibeMatch</div>
                        <div className="topnav-tagline">Insight Engine</div>
                    </div>
                </div>

                {/* the actual nav - "end" on home stops it lighting up for every route */}
                <nav className="topnav-links" aria-label="Main">
                    <NavLink to="/" end className={linkClass} aria-label="Home">
                        <Home size={18} /> <span className="topnav-link-label">Home</span>
                    </NavLink>
                    <NavLink to="/viewcampaigns" className={linkClass} aria-label="Campaigns">
                        <Megaphone size={18} /> <span className="topnav-link-label">Campaigns</span>
                    </NavLink>
                    <NavLink to="/analysecreator" className={linkClass} aria-label="Creator Analysis">
                        <ScanSearch size={18} /> <span className="topnav-link-label">Creator Analysis</span>
                    </NavLink>
                </nav>

                {/* shoves the gear all the way over to the right */}
                <div className="topnav-spacer" />

                <button
                    className="icon-btn"
                    type="button"
                    aria-label="Settings"
                    aria-expanded={settingsOpen}
                    onClick={() => setSettingsOpen(true)}
                >
                    <Settings size={18} />
                </button>
            </header>

            <SettingsPanel open={settingsOpen} onClose={() => setSettingsOpen(false)} />
        </>
    );
}

export default TopNav;
