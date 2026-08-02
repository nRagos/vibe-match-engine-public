import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.jsx'
import {BrowserRouter} from 'react-router-dom';
import { getTheme, applyTheme } from './utils/theme';

// stamp the saved theme onto <html> before anything renders, so a refresh doesn't
// flash the default at you first
applyTheme(getTheme());

createRoot(document.getElementById('root')).render(
  <StrictMode>

    <BrowserRouter>
      <App />
    </BrowserRouter>

  </StrictMode>
);
