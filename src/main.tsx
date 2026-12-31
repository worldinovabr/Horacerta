import { createRoot } from 'react-dom/client';
import App from './App.tsx';
import { FloatingWidgetApp } from './components/FloatingWidgetApp.tsx';
import './index.css';

const params = new URLSearchParams(window.location.search);
const isFloatingMode = params.get('mode') === 'floating';

createRoot(document.getElementById('root')!).render(
  isFloatingMode ? <FloatingWidgetApp /> : <App />
);
