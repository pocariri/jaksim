import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      // 개발 중 /api 요청을 백엔드(Spring Boot)로 넘긴다
      '/api': 'http://localhost:8080',
    },
  },
})
