import Sidebar from './Sidebar';
// TopBar is benched for now - just the bell up there anyway, wasn't earning its keep
// import TopBar from './TopBar';

// the frame around every page - sidebar left, and whatever page we're on
// gets dropped into the main area
function AppShell({ children }) {
    return (
        <div className="app-shell">
            <Sidebar />
            {/* <TopBar /> */}
            <main className="app-main">{children}</main>
        </div>
    );
}

export default AppShell;
