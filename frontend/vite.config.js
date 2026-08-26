import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Requests to /api are proxied to the Spring Boot backend during development.
// The browser therefore only ever talks to the Vite origin, which keeps the setup
// simple and means no AI credentials are ever involved on the client side.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
