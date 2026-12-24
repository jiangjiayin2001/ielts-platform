<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

import 'swagger-ui-dist/swagger-ui.css'

/** 只声明本页真正用到的 Swagger UI 配置项，避免把第三方类型扩散出去。 */
interface SwaggerUiConfig {
  url: string
  domNode: HTMLElement
  deepLinking: boolean
  docExpansion: 'list' | 'full' | 'none'
  defaultModelsExpandDepth: number
  displayRequestDuration: boolean
  persistAuthorization: boolean
  validatorUrl: string | null
}

/**
 * 接口文档页：直接渲染仓库里的契约文件 contracts/openapi/platform.yaml。
 * 契约是唯一事实来源，页面不再单独维护一份文档，避免"文档与实现两张皮"。
 */
const SPEC_URL = '/openapi/platform.yaml'

const mountPoint = ref<HTMLElement | null>(null)

let unmounted = false

onMounted(async () => {
  // swagger-ui-dist 是 UMD 包：default 导出的是模块对象，真正的入口在它的
  // SwaggerUIBundle 上（具名导出在打包后并不存在，只能从 default 上取）。
  const mod = (await import('swagger-ui-dist')) as unknown as {
    default?: { SwaggerUIBundle?: (config: SwaggerUiConfig) => unknown }
  }
  const SwaggerUIBundle = mod.default?.SwaggerUIBundle
  if (unmounted || !mountPoint.value || !SwaggerUIBundle) return
  SwaggerUIBundle({
    url: SPEC_URL,
    domNode: mountPoint.value,
    deepLinking: true,
    docExpansion: 'list',
    defaultModelsExpandDepth: 1,
    displayRequestDuration: true,
    persistAuthorization: true,
    // 不作文档回源校验：契约在 CI 已单独校验，这里再校验只会拖慢首屏。
    validatorUrl: null,
  })
})

onBeforeUnmount(() => {
  unmounted = true
  // Swagger UI 没有 destroy，重建组件前清空容器，避免重复挂载。
  if (mountPoint.value) mountPoint.value.innerHTML = ''
})
</script>

<template>
  <main class="api-docs">
    <header class="api-docs__header">
      <div class="api-docs__intro">
        <h1 class="api-docs__title">接口文档</h1>
        <p class="api-docs__subtitle">
          这里是平台对外接口的完整说明。点开任意接口可以查看参数与返回示例；需要登录的接口先在「登录」接口拿到令牌，再点右上角
          Authorize 填入。
        </p>
      </div>
      <div class="api-docs__actions">
        <a class="api-docs__link" :href="SPEC_URL" target="_blank" rel="noopener">下载契约文件</a>
        <a class="api-docs__link" href="/">回到首页</a>
      </div>
    </header>
    <div ref="mountPoint" class="api-docs__mount" data-testid="api-docs-mount"></div>
  </main>
</template>

<style scoped>
.api-docs {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-6) var(--space-5);
}

.api-docs__header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
}

.api-docs__intro {
  max-width: 60ch;
}

.api-docs__title {
  margin: 0;
  font-size: 1.5rem;
  color: var(--color-text);
}

.api-docs__subtitle {
  margin: var(--space-2) 0 0;
  color: var(--color-text-muted);
  line-height: 1.7;
}

.api-docs__actions {
  display: flex;
  gap: var(--space-3);
  font-size: 0.9rem;
}

.api-docs__link {
  color: var(--color-primary);
  text-decoration: none;
}

.api-docs__link:hover {
  text-decoration: underline;
}

.api-docs__mount {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  overflow: hidden;
}
</style>
