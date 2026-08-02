// benched - TopNav.jsx does this job properly now (and its gear actually does something).
// left here in case the bell ever gets a purpose
import { Bell } from 'lucide-react';

// the skinny frosted bar across the top. the bell doesn't do anything yet,
// it's just here to look professional until we give it a job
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
