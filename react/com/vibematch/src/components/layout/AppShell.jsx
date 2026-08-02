import TopNav from './TopNav';
// sidebar's benched - the nav lives up top now, see TopNav.jsx
// import Sidebar from './Sidebar';
// TopBar was benched ages ago (just a bell), TopNav properly replaces it
// import TopBar from './TopBar';

// the frame around every page - nav bar across the top, and whatever page we're on
// gets dropped into the main area underneath
function AppShell({ children }) {
    return (
        <div className="app-shell">
            <TopNav />
            <main className="app-main">{children}</main>
        </div>
    );
}

export default AppShell;
