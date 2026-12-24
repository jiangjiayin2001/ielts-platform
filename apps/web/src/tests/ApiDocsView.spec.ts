import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'

const { swaggerSpy } = vi.hoisted(() => ({ swaggerSpy: vi.fn() }))

vi.mock('swagger-ui-dist', () => ({
  default: { SwaggerUIBundle: (config: unknown) => swaggerSpy(config) },
}))

vi.mock('swagger-ui-dist/swagger-ui.css', () => ({}))

import ApiDocsView from '../views/ApiDocsView.vue'

describe('ApiDocsView', () => {
  it('渲染文档标题与契约下载链接', () => {
    const wrapper = mount(ApiDocsView)
    const html = wrapper.html()

    expect(wrapper.text()).toContain('接口文档')
    expect(html).toContain('href="/openapi/platform.yaml"')
    expect(html).toContain('href="/"')
  })

  it('挂载 Swagger UI 并把契约地址与容器传进去', async () => {
    swaggerSpy.mockClear()
    const wrapper = mount(ApiDocsView)
    await flushPromises()

    expect(swaggerSpy).toHaveBeenCalledTimes(1)
    const config = swaggerSpy.mock.calls[0][0] as {
      url: string
      domNode: HTMLElement | null
      deepLinking: boolean
    }
    expect(config.url).toBe('/openapi/platform.yaml')
    expect(config.deepLinking).toBe(true)
    expect(config.domNode).toBe(wrapper.get('[data-testid="api-docs-mount"]').element)
  })
})
