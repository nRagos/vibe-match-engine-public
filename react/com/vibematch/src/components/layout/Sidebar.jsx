import { NavLink, Link } from 'react-router-dom';
import { Home, Megaphone, Upload, Plus } from 'lucide-react';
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
                <div className="sidebar-logo">V</div>
                <div>
                    <div className="sidebar-name">VibeMatch</div>
                    <div className="sidebar-tagline">Insight Engine</div>
                </div>
            </div>

            {/* main event button, always one click from a new campaign */}
            <Link to="/newcampaign" className="sidebar-cta">
                <Plus size={18} /> New Campaign
            </Link>

            {/* the actual nav - "end" on home stops it lighting up for every route */}
            <div className="sidebar-nav">
                <NavLink to="/" end className={linkClass}>
                    <Home size={18} /> Home
                </NavLink>
                <NavLink to="/viewcampaigns" className={linkClass}>
                    <Megaphone size={18} /> Campaigns
                </NavLink>
                {/* creator lists is benched for now, nothing built behind it yet */}
                {/* <NavLink to="/customlist" className={linkClass}>
                    <Users size={18} /> Creator Lists
                </NavLink> */}
                <NavLink to="/contentupload" className={linkClass}>
                    <Upload size={18} /> Content Upload
                </NavLink>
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
