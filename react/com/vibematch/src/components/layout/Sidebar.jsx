// benched 2026-07-30 - nav moved up top, see TopNav.jsx. keeping this around in case
// we want the left rail back for a wider layout later. its CSS is benched too, so
// un-benching means bringing back the .sidebar* block in index.css as well
import { NavLink, Link } from 'react-router-dom';
import { Home, Megaphone, Plus, ScanSearch } from 'lucide-react';
// LogIn and Users icons are on the bench too, only used by the commented-out links below

// NavLink is like Link but it knows when you're already on that page,
// so we can swap the class and make the current one look bold n important
const linkClass = ({ isActive }) =>
    isActive ? "sidebar-link sidebar-link-active" : "sidebar-link";

// the big left rail - logo up top, black CTA button, then the page links
function Sidebar() {
    return (
        <nav className="sidebar">

            {/* the brand corner - little black tile + name + fancy tagline */}
            <div className="sidebar-brand">
                <img src="/logo.svg" alt="" className="sidebar-logo" />
                <div>
                    <div className="sidebar-name">VibeMatch</div>
                    <div className="sidebar-tagline">Insight Engine</div>
                </div>
            </div>

            {/* main event button, always one click from a new campaign */}
            <Link to="/newcampaign" className="sidebar-cta" aria-label="New Campaign">
                <Plus size={18} /> <span className="sidebar-cta-label">New Campaign</span>
            </Link>

            {/* the actual nav - "end" on home stops it lighting up for every route */}
            <div className="sidebar-nav">
                <NavLink to="/" end className={linkClass} aria-label="Home">
                    <Home size={18} /> <span className="sidebar-link-label">Home</span>
                </NavLink>
                <NavLink to="/viewcampaigns" className={linkClass} aria-label="Campaigns">
                    <Megaphone size={18} /> <span className="sidebar-link-label">Campaigns</span>
                </NavLink>
                <NavLink to="/analysecreator" className={linkClass} aria-label="Creator Analysis">
                    <ScanSearch size={18} /> <span className="sidebar-link-label">Creator Analysis</span>
                </NavLink>
                {/* creator lists is benched for now, nothing built behind it yet */}
                {/* <NavLink to="/customlist" className={linkClass}>
                    <Users size={18} /> Creator Lists
                </NavLink> */}
            </div>


            {/* login lives down here in the basement for now, benching it till auth's ready */}
            {/* <div className="sidebar-footer">
                <NavLink to="/login" className={linkClass}>
                    <LogIn size={18} /> Login
                </NavLink>
            </div> */}

        </nav>
    );
}

export default Sidebar;
