import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

// 中央厨房 MES 前端：Vue3 + Vite + TS，车间平板触控优先（大按钮/扫码/PWA），不引 UI 库以便离线安装与触控定制。
// 开发端口 5176（订货 5173 / ERP 5174 / 门户 5175 之后顺延）；后端默认 http://localhost:8084（VITE_API_BASE 可改，
// 登录页也可改并存 localStorage，见 src/api/client.ts）。/api 代理仅作同源部署兜底：把 VITE_API_BASE 设为空时走代理。
export default defineConfig({
  plugins: [vue()],
  base: process.env.VITE_BASE || '/',
  server: {
    port: 5176,
    proxy: {
      '/api': { target: 'http://localhost:8084', changeOrigin: true },
    },
  },
  test: {
    environment: 'jsdom',
  },
})
