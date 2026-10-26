import { useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Home, BarChart3, Microscope, Plus, Settings, Users } from 'lucide-react';
import SettingsPanel from './SettingsPanel';
import GuidedTour from '../screen elements/GuidedTour';

// same NavLink trick the sidebar used to do - it knows when you're already on that page, so we can swap the class and make the current one look bold n important.
// takes an optional shade modifier so the active pill can wear that page's own
// home-card colour (see .topnav-link--campaigns etc. in index.css) - Home gets
// none, since there's no "Home" card for it to match
const linkClass = (shadeClass = "") => ({ isActive }) =>
    isActive ? `topnav-link topnav-link-active ${shadeClass}`.trim() : "topnav-link";

//nav is up top now
function TopNav() {
    const [settingsOpen, setSettingsOpen] = useState(false);
    const [tourOpen, setTourOpen] = useState(false);

    // the settings row hands off to this: drop the drawer, bring up the tour
    function startTour() {
        setSettingsOpen(false);
        setTourOpen(true);
    }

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

                {/* the actual nav - "end" on home stops it lighting up for every route.
                    order matches the home cards left to right: build, analyse, review,
                    browse - Home just sits out front of all of it */}
                <nav className="topnav-links" aria-label="Main">
                    <NavLink to="/" end className={linkClass()} aria-label="Home" data-tour="nav-home">
                        <Home size={18} /> <span className="topnav-link-label">Home</span>
                    </NavLink>
                    <NavLink to="/newcampaign" className={linkClass("topnav-link--build")} aria-label="Build Campaign" data-tour="nav-build">
                        <Plus size={18} /> <span className="topnav-link-label">Build Campaign</span>
                    </NavLink>
                    <NavLink to="/analysecreator" className={linkClass("topnav-link--analysis")} aria-label="Creator Analysis" data-tour="nav-analysis">
                        <Microscope size={18} /> <span className="topnav-link-label">Creator Analysis</span>
                    </NavLink>
                    <NavLink to="/viewcampaigns" className={linkClass("topnav-link--campaigns")} aria-label="Campaigns" data-tour="nav-campaigns">
                        <BarChart3 size={18} /> <span className="topnav-link-label">Campaigns</span>
                    </NavLink>
                    <NavLink to="/viewcreators" className={linkClass("topnav-link--creators")} aria-label="Creators" data-tour="nav-creators">
                        <Users size={18} /> <span className="topnav-link-label">Creators</span>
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
                    data-tour="nav-settings"
                >
                    <Settings size={18} />
                </button>
            </header>

            <SettingsPanel open={settingsOpen} onClose={() => setSettingsOpen(false)} onStartTour={startTour} />
            {tourOpen && <GuidedTour onClose={() => setTourOpen(false)} />}
        </>
    );
}

export default TopNav;
