import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { PlugentoProvider } from '@plugento/ui';
import App from './App';
import './styles.css';

// 清理旧版 localStorage 中遗留的 JWT（已迁移到 HttpOnly Cookie 会话）
try {
  window.localStorage.removeItem('plugento.accessToken');
} catch {
  // ignore storage errors
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <PlugentoProvider>
      <App />
    </PlugentoProvider>
  </StrictMode>,
);
