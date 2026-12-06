import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';

// Tauri expects frontendDist = "../frontend/dist" relative to src-tauri,
// i.e. /home/gh0st/Desktop/Tübitak/frontend/dist. From frontend/ dir that's just "dist".
export default defineConfig({
  plugins: [react()],
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    // Masaüstü uygulaması: paket yerelden yüklenir, tek parça olması sorun değil.
    chunkSizeWarningLimit: 1200,
  },
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  server: {
    host: true,
    port: 5173,
    strictPort: true,
  },
});
