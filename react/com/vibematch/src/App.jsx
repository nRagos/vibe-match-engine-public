import { Route, Routes } from 'react-router-dom';

import AppShell from './components/layout/AppShell';
import CreatorProfilePage from './pages/CreatorProfilePage';
import CreatorShortlistPage from './pages/CreatorShortlistPage';
import HomePage from './pages/HomePage';
import Login from './pages/LoginForm';
import NewCampaignPage from './pages/NewCampaignPage';
import AnalyseCreatorPage from './pages/AnalyseCreatorPage';
import ViewCampaignsPage from './pages/ViewCampaignsPage';
import ViewCreatorsPage from './pages/ViewCreatorsPage';

function App() {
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
                <Route path="*" element={<h1>404 Not Found</h1>} />
            </Routes>
        </AppShell>
    );
}

export default App;
