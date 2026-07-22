import './App.css'
import Login from './pages/LoginForm';
import HomePage from './pages/HomePage';
import NewCampaignPage from './pages/NewCampaignPage';
import ViewCampaignsPage from './pages/ViewCampaignsPage';
// CustomCreatorListPage is benched for now along with its nav links
// import CustomCreatorListPage from './pages/CustomCreatorListPage';
import CreatorShortlistPage from './pages/CreatorShortlistPage';
import CreatorProfilePage from './pages/CreatorProfilePage';
import AnalyseCreatorPage from './pages/AnalyseCreatorPage';
import ContentUploadPage from './pages/ContentUploadPage';

import AppShell from './components/layout/AppShell';

import { Routes, Route } from 'react-router-dom';

function App()
{
  return (

    <div> 
      <nav style= {{display: "flex", gap: "1rem", marginBottom: "1rem" }}>
        <Link to= "/">Home</Link>
        {/* <Link to= "/login">Login</Link> */}
        <Link to= "/newcampaign"> New Campaign</Link>
        <Link to= "/viewcampaigns"> View Campaigns</Link>
        <Link to= "/analysecreator"> Analyse Creator</Link>
        <Link to= "/customlist"> Custom Creator List</Link>
      </nav>
    // AppShell = the sidebar frame (topbar's benched), the routes swap out inside it
    <AppShell>
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/login" element={<Login />} />
        <Route path="/newcampaign" element ={<NewCampaignPage/>} />
        <Route path="/viewcampaigns" element={<ViewCampaignsPage />} />
        {/* <Route path="/customlist" element={<CustomCreatorListPage />} /> */}
        <Route path="/creatorshortlist" element={<CreatorShortlistPage />} />
        <Route path="/creatorprofile" element={<CreatorProfilePage />} />
        <Route path="/analysecreator" element={<AnalyseCreatorPage />} />
        <Route path="*" element={<h1>404 Not Found</h1>} />
        <Route path="/contentupload" element={<ContentUploadPage />} />

        {/* make sure this is the last one, it will catch all routes that aren't defined above and show a 404 page */}
        <Route path="*" element={<h1> 404 Not Found </h1>} />
      </Routes>
    </AppShell>

  )

}
export default App;
