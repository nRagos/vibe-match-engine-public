import TopNav from './TopNav';

// import Sidebar from './Sidebar';

// import TopBar from './TopBar';

// the frame around every page 
function AppShell({ children }) {
    return (
        <div className="app-shell">
            <TopNav />
            <main className="app-main">{children}</main>
        </div>
    );
}

export default AppShell;
