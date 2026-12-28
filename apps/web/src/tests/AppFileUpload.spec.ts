import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AppFileUpload from '../components/AppFileUpload.vue'
import { ROLE_ADMIN } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import { errorEnvelope, makeSession, successEnvelope } from './helpers/mockFetch'

class FakeXMLHttpRequest {
  static instances: FakeXMLHttpRequest[] = []

  upload = { addEventListener: vi.fn() }
  status = 0
  responseText = ''
  timeout = 0
  body: unknown = null
  headers: Record<string, string> = {}
  private listeners: Record<string, Array<(event?: unknown) => void>> = {}

  open = vi.fn()
  setRequestHeader = vi.fn((name: string, value: string) => {
    this.headers[name] = value
  })
  send = vi.fn((body: unknown) => {
    this.body = body
  })
  addEventListener = (type: string, listener: (event?: unknown) => void) => {
    this.listeners[type] = [...(this.listeners[type] ?? []), listener]
  }

  respond(status: number, payload?: unknown): void {
    this.status = status
    this.responseText = payload === undefined ? '' : JSON.stringify(payload)
    for (const listener of this.listeners.load ?? []) listener({})
  }

  constructor() {
    FakeXMLHttpRequest.instances.push(this)
  }
}

function makeFile(name: string, type: string, size: number): File {
  const file = new File(['x'], name, { type })
  Object.defineProperty(file, 'size', { value: size, configurable: true })
  return file
}

async function selectFile(wrapper: ReturnType<typeof mount>, file: File): Promise<void> {
  const input = wrapper.get('[data-testid="file-upload-input"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

describe('AppFileUpload 文件上传控件', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    useAuthStore().setSession(makeSession(ROLE_ADMIN))
    FakeXMLHttpRequest.instances = []
    vi.stubGlobal('XMLHttpRequest', FakeXMLHttpRequest)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    window.localStorage.clear()
  })

  it('选择超过 50MB 的音频时不发请求并提示文件超过大小限制', async () => {
    const wrapper = mount(AppFileUpload, {
      props: { kind: 'AUDIO', modelValue: '' },
    })

    await selectFile(wrapper, makeFile('huge.mp3', 'audio/mpeg', 60 * 1024 * 1024))

    expect(FakeXMLHttpRequest.instances).toHaveLength(0)
    expect(wrapper.get('[data-testid="file-upload-error"]').text()).toBe('文件超过大小限制')
  })

  it('上传成功后显示文件名并发出 /media/... 的 update:modelValue', async () => {
    const wrapper = mount(AppFileUpload, {
      props: { kind: 'AUDIO', modelValue: '' },
    })

    await selectFile(wrapper, makeFile('listening.mp3', 'audio/mpeg', 2048))

    expect(FakeXMLHttpRequest.instances).toHaveLength(1)
    const xhr = FakeXMLHttpRequest.instances[0]
    expect(xhr.headers.Authorization).toBe('Bearer access-token-1')
    const form = xhr.body as FormData
    expect(form.get('kind')).toBe('AUDIO')
    expect((form.get('file') as File).name).toBe('listening.mp3')

    xhr.respond(
      201,
      successEnvelope({
        assetId: '7f2c9e18-3b5a-4d6f-9c21-0a8e5b1d4f33',
        kind: 'AUDIO',
        url: '/media/2026/12/uuid.mp3',
        originalName: 'listening.mp3',
        sizeBytes: 2048,
        mimeType: 'audio/mpeg',
        checksumSha256: 'a'.repeat(64),
        createdAt: '2026-12-25T05:10:00Z',
      }),
    )
    await flushPromises()

    expect(wrapper.get('[data-testid="file-upload-filename"]').text()).toBe('listening.mp3')
    expect(wrapper.emitted('update:modelValue')).toEqual([['/media/2026/12/uuid.mp3']])
    expect(wrapper.get('[data-testid="file-upload-audio"]').attributes('src')).toBe(
      '/media/2026/12/uuid.mp3',
    )
  })

  it('服务端返回 ASSET_TYPE_NOT_ALLOWED 时显示不支持这种文件格式', async () => {
    const wrapper = mount(AppFileUpload, {
      props: { kind: 'IMAGE', modelValue: '' },
    })

    await selectFile(wrapper, makeFile('forged.png', 'image/png', 1024))

    const xhr = FakeXMLHttpRequest.instances[0]
    xhr.respond(400, errorEnvelope('ASSET_TYPE_NOT_ALLOWED'))
    await flushPromises()

    expect(wrapper.get('[data-testid="file-upload-error"]').text()).toBe('不支持这种文件格式')
  })
})
