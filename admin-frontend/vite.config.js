import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 管理后台前端：dev 端口 5174，/api 代理到后端 8080（前后端分离）
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5174,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
