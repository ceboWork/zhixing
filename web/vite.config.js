import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { VitePWA } from 'vite-plugin-pwa'

const apiProxy = { '/api': { target: 'http://localhost:8080', changeOrigin: true } }

export default defineConfig({
  plugins: [
    vue(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['apple-touch-icon.png'],
      manifest: {
        name: '知行 · 自律与学习打卡',
        short_name: '知行',
        description: '生活习惯与 Java / AI 产品学习，一天一次打卡',
        lang: 'zh-CN',
        theme_color: '#17826B',
        background_color: '#F7F8FA',
        display: 'standalone',
        orientation: 'portrait',
        start_url: '/',
        scope: '/',
        icons: [
          { src: 'pwa-192x192.png', sizes: '192x192', type: 'image/png' },
          { src: 'pwa-512x512.png', sizes: '512x512', type: 'image/png' },
          { src: 'pwa-512x512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' }
        ]
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,png,svg,woff2}'],
        navigateFallbackDenylist: [/^\/api/]
      }
    })
  ],
  server: {
    host: true,
    port: 5173,
    proxy: apiProxy
  },
  preview: {
    host: true,
    port: 4173,
    proxy: apiProxy
  }
})
