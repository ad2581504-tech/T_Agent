import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import FloatingBox from './FloatingBox';
import './index.css';
import './kutu.css';

// "kutu" penceresi (görev başlayınca açılan yüzen yazı kutusu) aynı paketi
// `index.html#kutu` adresiyle açar.
const isBox = window.location.hash === '#kutu';

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>{isBox ? <FloatingBox /> : <App />}</React.StrictMode>,
);
