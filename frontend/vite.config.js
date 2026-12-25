import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// During development, run Spring Boot on :8080 and `npm run dev` on :5173.
// /api and /participant requests are proxied to Spring Boot.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
  },
});
