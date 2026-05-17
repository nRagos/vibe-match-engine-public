import { useState } from 'react';
import './App.css'
import axios from 'axios';
import Login from './pages/LoginForm';
import HomePage from './pages/HomePage';
import NewCampaignPage from './pages/NewCampaignPage';
import ViewCampaignsPage from './pages/ViewCampaignsPage';
import CustomCreatorListPage from './pages/CustomCreatorListPage';
import CreatorShortlistPage from './pages/CreatorShortlistPage';
import CreatorProfilePage from './pages/CreatorProfilePage';
import ContentUploadPage from './pages/ContentUploadPage';

import { FileUpload } from './components/screen elements/FileUpload';

import { Link, Routes, Route } from 'react-router-dom';

function App() 
{
  return (

    <div> 
      <nav style= {{display: "flex", gap: "1rem", marginBottom: "1rem" }}>
        <Link to= "/">Home</Link>
        {/* <Link to= "/login">Login</Link> */}
        <Link to= "/newcampaign"> New Campaign</Link>
        <Link to= "/viewcampaigns"> View Campaigns</Link>
        <Link to= "/customlist"> Custom Creator List</Link>
        <Link to= "/creatorshortlist"> Creator Shortlist</Link>
        <Link to= "/creatorprofile"> Creator Profile</Link>
        <Link to= "/contentupload"> Content Upload</Link>

      </nav>
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/login" element={<Login />} />
        <Route path="/newcampaign" element ={<NewCampaignPage/>} />
        <Route path="/viewcampaigns" element={<ViewCampaignsPage />} />
        <Route path="/customlist" element={<CustomCreatorListPage />} />
        <Route path="/creatorshortlist" element={<CreatorShortlistPage />} />
        <Route path="/creatorprofile" element={<CreatorProfilePage />} />
        <Route path="/contentupload" element={<ContentUploadPage />} />
        
        <Route path="*" element={<h1> 404 Not Found </h1>} /> // make sure this is the last one, it will catch all routes that aren't defined above and show a 404 page
      </Routes>
    </div>

  )
  
}
//COMPONENT = fucntion that returns jsx


export default App;
