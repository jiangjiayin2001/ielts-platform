import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AdminVocabularyFormDialog from '../components/AdminVocabularyFormDialog.vue'
import AdminVocabularyTagDialog from '../components/AdminVocabularyTagDialog.vue'
import { mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

interface TagScenario {
  created: string[]
  renamed: { tagId: string; name: string }[]
  deleted: string[]
}

const TAGS = [
  { tagId: 'tag-1', name: '环境', wordCount: 12, builtIn: true },
  { tagId: 'tag-2', name: '写作', wordCount: 5, builtIn: false },
]

function setupFetch(): TagScenario {
  const scenario: TagScenario = { created: [], renamed: [], deleted: [] }
  stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : {}
    if (url.includes('/api/v1/admin/vocabulary/tags/') && method === 'PATCH') {
      const tagId = url.split('/').pop() ?? ''
      scenario.renamed.push({ tagId, name: String(body.name ?? '') })
      return mockResponse({
        body: successEnvelope({
          tagId,
          name: String(body.name ?? ''),
          wordCount: 5,
          builtIn: false,
        }),
      })
    }
    if (url.includes('/api/v1/admin/vocabulary/tags/') && method === 'DELETE') {
      scenario.deleted.push(url.split('/').pop() ?? '')
      return mockResponse({ body: successEnvelope({ tagId: url.split('/').pop() ?? '' }) })
    }
    if (url.endsWith('/api/v1/admin/vocabulary/tags') && method === 'POST') {
      scenario.created.push(String(body.name ?? ''))
      return mockResponse({
        body: successEnvelope({
          tagId: 'tag-new',
          name: String(body.name ?? ''),
          wordCount: 0,
          builtIn: false,
        }),
      })
    }
    if (url.includes('/api/v1/admin/vocabulary/tags')) {
      return mockResponse({ body: successEnvelope({ items: TAGS }) })
    }
    return mockResponse({ status: 404, body: { error: { code: 'NOT_FOUND' } } })
  })
  return scenario
}

enableAutoUnmount(afterEach)

describe('管理端标签管理 AdminVocabularyTagDialog', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('打开后列出标签并标出词数', async () => {
    setupFetch()
    const wrapper = mount(AdminVocabularyTagDialog, { props: { open: true } })
    await flushPromises()

    expect(wrapper.findAll('[data-testid="tag-row-tag-1"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="tag-row-tag-1"]').text()).toContain('环境')
    expect(wrapper.get('[data-testid="tag-row-tag-1"]').text()).toContain('12 个单词')
  })

  it('可以新建标签', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyTagDialog, { props: { open: true } })
    await flushPromises()

    await wrapper.get('[data-testid="tag-create-input"]').setValue('学术写作')
    await wrapper.get('[data-testid="tag-create-submit"]').trigger('click')
    await flushPromises()

    expect(scenario.created).toEqual(['学术写作'])
    expect(wrapper.emitted('changed')).toHaveLength(1)
  })

  it('可以改名与删除标签', async () => {
    const scenario = setupFetch()
    const wrapper = mount(AdminVocabularyTagDialog, { props: { open: true } })
    await flushPromises()

    await wrapper.get('[data-testid="tag-rename-button"]').trigger('click')
    await wrapper.get('[data-testid="tag-rename-input"]').setValue('环保')
    await wrapper.get('[data-testid="tag-rename-save"]').trigger('click')
    await flushPromises()
    expect(scenario.renamed).toEqual([{ tagId: 'tag-1', name: '环保' }])

    await wrapper.get('[data-testid="tag-delete-button"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="confirm-dialog-confirm"]').trigger('click')
    await flushPromises()
    expect(scenario.deleted).toEqual(['tag-1'])
  })
})

describe('单词表单的标签块 AdminVocabularyFormDialog', () => {
  it('点已有标签或用新标签，提交时带 tagNames', async () => {
    const wrapper = mount(AdminVocabularyFormDialog, {
      props: {
        open: true,
        mode: 'create',
        availableTags: ['环境', '写作'],
      },
    })
    await flushPromises()

    await wrapper.get('[data-testid="vocab-word-input"]').setValue('benefit')
    await wrapper.get('[data-testid="vocab-meaning-cn-input"]').setValue('益处')
    await wrapper.get('[data-testid="vocab-available-tag-环境"]').trigger('click')

    await wrapper.get('[data-testid="vocab-new-tag-input"]').setValue('高频')
    await wrapper.get('[data-testid="vocab-new-tag-add"]').trigger('click')

    await wrapper.get('[data-testid="vocab-form-submit"]').trigger('click')
    await flushPromises()

    const submitted = wrapper.emitted('submit')?.[0]?.[0] as { tagNames: string[] } | undefined
    expect(submitted?.tagNames).toEqual(['环境', '高频'])
  })

  it('已有标签可以点掉', async () => {
    const wrapper = mount(AdminVocabularyFormDialog, {
      props: {
        open: true,
        mode: 'edit',
        initial: { word: 'climate', meaningCn: '气候', tagNames: ['环境'] } as never,
        availableTags: ['环境', '写作'],
      },
    })
    await flushPromises()

    await wrapper.get('[data-testid="vocab-selected-tag-环境"]').trigger('click')
    await wrapper.get('[data-testid="vocab-form-submit"]').trigger('click')
    await flushPromises()

    const submitted = wrapper.emitted('submit')?.[0]?.[0] as { tagNames: string[] } | undefined
    expect(submitted?.tagNames).toEqual([])
  })
})
