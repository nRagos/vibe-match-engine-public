import { useEffect } from 'react';
import { Route, Routes, useLocation } from 'react-router-dom';
import { Capacitor } from '@capacitor/core';
import { App as CapacitorApp } from '@capacitor/app';

import AppShell from './components/layout/AppShell';
import CreatorProfilePage from './pages/CreatorProfilePage';
import CreatorShortlistPage from './pages/CreatorShortlistPage';
import HomePage from './pages/HomePage';
import Login from './pages/LoginForm';
import NewCampaignPage from './pages/NewCampaignPage';
import AnalyseCreatorPage from './pages/AnalyseCreatorPage';
import NotFoundPage from './pages/NotFoundPage';
import ViewCampaignsPage from './pages/ViewCampaignsPage';
import ViewCreatorsPage from './pages/ViewCreatorsPage';

function App() {
    const { pathname } = useLocation();
    useEffect(() => { window.scrollTo(0, 0); }, [pathname]);

    // Android's back gesture closes the whole app by default. Walk back through
    // the router's history instead, and only exit when there's nowhere left to go.
    useEffect(() => {
        if (!Capacitor.isNativePlatform()) return;

        let handle;
        CapacitorApp.addListener('backButton', ({ canGoBack }) => {
            if (canGoBack) {
                window.history.back();
            } else {
                CapacitorApp.exitApp();
            }
        }).then(h => { handle = h; });

        return () => { handle?.remove(); };
    }, []);

    return (
        <AppShell>
            <Routes>
                <Route path="/" element={<HomePage />} />
                <Route path="/login" element={<Login />} />
                <Route path="/newcampaign" element={<NewCampaignPage />} />
                <Route path="/viewcampaigns" element={<ViewCampaignsPage />} />
                <Route path="/viewcreators" element={<ViewCreatorsPage />} />
                <Route path="/creatorshortlist" element={<CreatorShortlistPage />} />
                <Route path="/creatorprofile" element={<CreatorProfilePage />} />
                <Route path="/analysecreator" element={<AnalyseCreatorPage />} />
                <Route path="*" element={<NotFoundPage />} />
            </Routes>
        </AppShell>
    );
}

export default App;
