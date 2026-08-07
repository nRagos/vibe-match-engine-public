// benched - TopNav.jsx does this properly now. left here in case the bell ever gets a purpose
import { Bell } from 'lucide-react';

// the skinny frosted bar across the top. the bell just looks professional, does nothing
function TopBar() {
    return (
        <header className="topbar">
            <button className="icon-btn" type="button" aria-label="notifications">
                <Bell size={18} />
            </button>
        </header>
    );
}

export default TopBar;
