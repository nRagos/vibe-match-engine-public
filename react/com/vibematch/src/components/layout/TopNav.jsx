import { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Home, BarChart3, Microscope, Settings, Users } from 'lucide-react';
import SettingsPanel from './SettingsPanel';

// same NavLink trick the sidebar used to do - it knows when you're already on that page, so we can swap the class and make the current one look bold n important
const linkClass = ({ isActive }) =>
    isActive ? "topnav-link topnav-link-active" : "topnav-link";

//nav is up top now
function TopNav() {
    const [settingsOpen, setSettingsOpen] = useState(false);

    return (
        <>
            <header className="topnav">

                {/* the brand corner - little black tile + name + fancy tagline */}
                <Link to="/" className="topnav-brand" aria-label="VibeMatch home">
                    <img src="/logo.svg" alt="" className="topnav-logo" />
                    <div>
                        <div className="topnav-name">VibeMatch</div>
                        <div className="topnav-tagline">Insight Engine</div>
                    </div>
                </Link>

                {/* the actual nav - "end" on home stops it lighting up for every route */}
                <nav className="topnav-links" aria-label="Main">
                    <NavLink to="/" end className={linkClass} aria-label="Home">
                        <Home size={18} /> <span className="topnav-link-label">Home</span>
                    </NavLink>
                    <NavLink to="/viewcampaigns" className={linkClass} aria-label="Campaigns">
                        <BarChart3 size={18} /> <span className="topnav-link-label">Campaigns</span>
                    </NavLink>
                    <NavLink to="/viewcreators" className={linkClass} aria-label="Creators">
                        <Users size={18} /> <span className="topnav-link-label">Creators</span>
                    </NavLink>
                    <NavLink to="/analysecreator" className={linkClass} aria-label="Creator Analysis">
                        <Microscope size={18} /> <span className="topnav-link-label">Creator Analysis</span>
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
