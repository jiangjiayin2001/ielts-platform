import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig, loadEnv, type Plugin } from 'vite'

// 契约文件放在仓库根部的 contracts/ 下，是接口的唯一事实来源。
// 开发时由这个中间件直接吐文件；生产镜像由 nginx 提供同一份文件，不另存副本。
const SPEC_FILE = fileURLToPath(new URL('../../contracts/openapi/platform.yaml', import.meta.url))
const SPEC_PATH = '/openapi/platform.yaml'

function openapiSpecPlugin(): Plugin {
  return {
    name: 'ielts-openapi-spec',
    configureServer(server) {
      server.middlewares.use(SPEC_PATH, (_request, response) => {
        response.setHeader('Content-Type', 'application/yaml; charset=utf-8')
        response.setHeader('Cache-Control', 'no-store')
        response.end(readFileSync(SPEC_FILE))
      })
    },
  }
}

export default defineConfig(({ mode }) => {
  // loadEnv 读取与 import.meta.env 同源的 VITE_* 变量，避免把代理目标写死在代码中。
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const proxyTarget = env.VITE_API_PROXY_TARGET ?? 'http://localhost:8080'

  return {
    plugins: [vue(), openapiSpecPlugin()],
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (!id.includes('node_modules')) return
            // Swagger UI 只在 /docs 路由懒加载，单列出去避免拖大首屏 vendor 包。
            if (id.includes('swagger-ui-dist')) return
            return 'vendor'
          },
        },
      },
    },
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        '/api': {
          target: proxyTarget,
          changeOrigin: true,
        },
      },
    },
  }
})
