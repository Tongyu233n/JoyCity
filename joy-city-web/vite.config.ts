import vue from '@vitejs/plugin-vue'
import { defineConfig, loadEnv } from 'vite'
import { resolve } from 'node:path'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'JOYCITY_')
  const proxy = {
    '/api/v1': { target: env.JOYCITY_API_TARGET || 'http://127.0.0.1:8080', changeOrigin: true },
  }
  return {
    plugins: [vue()],
    server: { host: '127.0.0.1', port: 5186, strictPort: true, proxy },
    preview: { host: '127.0.0.1', port: 4186, strictPort: true, proxy },
    build: {
      rollupOptions: {
        input: {
          home: resolve('index.html'),
          admin: resolve('admin.html'),
          merchant: resolve('merchant.html'),
        },
      },
    },
  }
})
