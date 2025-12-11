//frontend\vite.config.js

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import path from 'node:path' // 注意：Vite 7 推荐使用 node:path

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src'),
    }
  },
  server: {
    host: '0.0.0.0', // 允许局域网访问
    port: 5173,      // 可选：显式指定端口（默认就是 5173）
  },
})