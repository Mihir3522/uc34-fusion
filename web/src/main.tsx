import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import './theme';
import App from './App';
import { ensureSignedIn } from './auth';
import { config } from './config';
import './styles.css';

const root = createRoot(document.getElementById('root')!);
ensureSignedIn()
  .then((user) => {
    if (user || config.mock) {
      root.render(<StrictMode><BrowserRouter><App /></BrowserRouter></StrictMode>);
    }
  })
  .catch((e: Error) => root.render(<div className="empty error">Sign-in failed: {e.message}</div>));
