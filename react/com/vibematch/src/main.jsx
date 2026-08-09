import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.jsx'
import {BrowserRouter} from 'react-router-dom';
import { getTheme, applyTheme } from './utils/theme';

// stamp the theme on before anything renders, so a refresh doesn't flash the default
applyTheme(getTheme());

createRoot(document.getElementById('root')).render(
  <StrictMode>

    <BrowserRouter>
      <App />
    </BrowserRouter>

  </StrictMode>
);
