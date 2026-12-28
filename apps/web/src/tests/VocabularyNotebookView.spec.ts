import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { VocabularyFolder, VocabularyNotebookItem } from '../api/types'
import { ERROR_CODES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import VocabularyNotebookView from '../views/VocabularyNotebookView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function makeItem(overrides: Partial<VocabularyNotebookItem> = {}): VocabularyNotebookItem {
  return {
    wordId: 'word-1',
    word: 'benefit',
    phonetic: '/ˈbenɪfɪt/',
    meaningZh: '益处；好处',
    meaningEn: 'an advantage or profit gained from something',
    collocation: 'benefit from',
    exampleSentence: 'Regular exercise has many benefits.',
    exampleTranslation: '规律运动有很多益处。',
    partOfSpeech: 'n.',
    phoneticUk: '/ˈbenɪfɪt/',
    phoneticUs: '/ˈbenɪfɪt/',
    audioUkUrl: '/audio/uk/benefit.mp3',
    audioUsUrl: '/audio/us/benefit.mp3',
    illustrationUrl: null,
    cefr: 'B1',
    topic: 'HEALTH',
    topicLabel: '健康',
    tags: ['health', 'writing'],
    source: 'FAVORITE',
    lastReviewedAt: '2026-12-24T08:00:00Z',
    folderId: null,
    folderName: null,
    ...overrides,
  }
}

function makeNotebookItems(): VocabularyNotebookItem[] {
  return [
    makeItem(),
    makeItem({
      wordId: 'word-2',
      word: 'climate',
      phonetic: '/ˈklaɪmət/',
      meaningZh: '气候',
      lastReviewedAt: '2026-12-23T08:00:00Z',
    }),
  ]
}

const TECH_FOLDER: VocabularyFolder = { id: 'folder-tech', name: '科技', wordCount: 1 }

interface ApiStub {
  notebookItems: VocabularyNotebookItem[]
  folders: VocabularyFolder[]
  notebookStatus?: number
  notebookErrorCode?: string
  createdFolder?: VocabularyFolder
  renamedFolder?: VocabularyFolder
}

/** 按接口路径分别应答，避免文件夹接口和生词本接口互相串台。 */
function stubVocabularyApi(config: ApiStub) {
  let notebookCalls = 0
  // 拷贝一份，让删除分类后的再次拉取能反映最新状态（模拟真实服务端）。
  const folderState = [...config.folders]
  const fetchMock = stubFetch(async (input, init) => {
    const url = String(input)
    const method = init?.method ?? 'GET'
    if (url.includes('/vocabulary/folders')) {
      if (method === 'POST') {
        const created = config.createdFolder ?? TECH_FOLDER
        folderState.push(created)
        return mockResponse({ body: successEnvelope({ folder: created }) })
      }
      if (method === 'PATCH') {
        return mockResponse({
          body: successEnvelope({ folder: config.renamedFolder ?? TECH_FOLDER }),
        })
      }
      if (method === 'DELETE') {
        const folderId = url.split('/vocabulary/folders/')[1] ?? ''
        const index = folderState.findIndex((folder) => folder.id === folderId)
        if (index >= 0) folderState.splice(index, 1)
        return mockResponse({ status: 204 })
      }
      return mockResponse({
        body: successEnvelope({ items: folderState, total: folderState.length }),
      })
    }
    if (url.includes('/vocabulary/notebook')) {
      notebookCalls += 1
      if (config.notebookStatus && notebookCalls === 1) {
        return mockResponse({
          status: config.notebookStatus,
          body: errorEnvelope(config.notebookErrorCode ?? ERROR_CODES.INTERNAL_ERROR),
        })
      }
      return mockResponse({
        body: successEnvelope({
          items: config.notebookItems,
          total: config.notebookItems.length,
        }),
      })
    }
    if (url.includes('/vocabulary/favorites/')) {
      if (method === 'DELETE') return mockResponse({ status: 204 })
      if (method === 'PUT') {
        return mockResponse({
          body: successEnvelope({ wordId: 'word-1', folderId: 'folder-tech', folderName: '科技' }),
        })
      }
    }
    return mockResponse({ status: 404, body: errorEnvelope('NOT_FOUND') })
  })
  return { fetchMock, notebookCalls: () => notebookCalls }
}

function mountNotebook() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_VOCABULARY, component: { template: '<div>vocabulary</div>' } },
      {
        path: ROUTES.STUDENT_VOCABULARY_REVIEW,
        component: { template: '<div>review</div>' },
      },
      {
        path: ROUTES.STUDENT_VOCABULARY_NOTEBOOK,
        component: { template: '<div>notebook</div>' },
      },
    ],
  })
  return mount(VocabularyNotebookView, { global: { plugins: [router] } })
}

enableAutoUnmount(afterEach)

describe('生词本页 VocabularyNotebookView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('生词本只列收藏的词，不再显示「忘了」来源标签', async () => {
    stubVocabularyApi({ notebookItems: makeNotebookItems(), folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.findAll('[data-testid^="notebook-item-"]')).toHaveLength(2)
    // 所有行都能取消收藏；来源标签与「忘了」筛选整体移除
    expect(wrapper.findAll('[data-testid="notebook-unfavorite-word-1"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-unfavorite-word-2"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-filter-FORGOT"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-filter-ALL"]')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('忘了')
    // 掌握状态标签（学习中/已掌握/未学）已下线，行内只留单词、分类和阶段信息
    expect(wrapper.findAll('[data-testid^="notebook-mastery-"]')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('学习中')
    expect(wrapper.get('[data-testid="notebook-count"]').text()).toContain('共 2 条')
    expect(wrapper.get('[data-testid="notebook-review-link"]').attributes('href')).toBe(
      ROUTES.STUDENT_VOCABULARY_REVIEW,
    )
  })

  it('每条生词都带英文释义、搭配和例句，方便直接复习用法', async () => {
    stubVocabularyApi({
      notebookItems: [
        makeItem(),
        makeItem({
          wordId: 'word-bare',
          word: 'bare',
          meaningEn: null,
          collocation: null,
          exampleSentence: null,
          exampleTranslation: null,
        }),
      ],
      folders: [],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    const usage = wrapper.get('[data-testid="notebook-usage-word-1"]')
    expect(usage.text()).toContain('an advantage or profit gained from something')
    expect(usage.text()).toContain('benefit from')
    expect(usage.text()).toContain('Regular exercise has many benefits.')
    expect(usage.text()).toContain('规律运动有很多益处。')
    // 没有例句的词条不再留一块空白，而是给一句「先按释义和搭配记」的说明
    expect(wrapper.findAll('[data-testid="notebook-no-example-word-bare"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-no-example-word-1"]')).toHaveLength(0)
  })

  it('词条没有英音美音时不硬塞占位，而是说明暂无音标', async () => {
    stubVocabularyApi({
      notebookItems: [
        makeItem({
          phonetic: null,
          phoneticUk: null,
          phoneticUs: null,
          audioUkUrl: null,
          audioUsUrl: null,
        }),
      ],
      folders: [],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.findAll('[data-testid="notebook-speak-uk-word-1"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-speak-us-word-1"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="notebook-ipa-none-word-1"]').text()).toBe('暂无音标')
  })

  it('展开一行能看到词性、双音标、CEFR、主题和标签，英音美音可分别播放', async () => {
    stubVocabularyApi({ notebookItems: [makeItem()], folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="notebook-pos-word-1"]').text()).toBe('n.')
    expect(wrapper.get('[data-testid="notebook-ipa-uk-word-1"]').text()).toBe('/ˈbenɪfɪt/')
    expect(wrapper.get('[data-testid="notebook-ipa-us-word-1"]').text()).toBe('/ˈbenɪfɪt/')
    expect(wrapper.get('[data-testid="notebook-cefr-word-1"]').text()).toBe('CEFR B1')
    expect(wrapper.get('[data-testid="notebook-topic-word-1"]').text()).toBe('健康')
    expect(wrapper.get('[data-testid="notebook-tag-word-1-health"]').text()).toBe('#health')
    expect(wrapper.get('[data-testid="notebook-tag-word-1-writing"]').text()).toBe('#writing')

    const played: string[] = []
    vi.stubGlobal(
      'Audio',
      class {
        src: string
        constructor(src: string) {
          this.src = src
          played.push(src)
        }
        play = vi.fn(() => Promise.resolve())
        pause = vi.fn()
        addEventListener = vi.fn()
      },
    )
    await wrapper.get('[data-testid="notebook-speak-uk-word-1"]').trigger('click')
    expect(played).toEqual(['/audio/uk/benefit.mp3'])
    await wrapper.get('[data-testid="notebook-speak-us-word-1"]').trigger('click')
    expect(played).toEqual(['/audio/uk/benefit.mp3', '/audio/us/benefit.mp3'])
    vi.unstubAllGlobals()
  })

  it('有配图的生词在展开区显示小图，抽象词不渲染图片节点', async () => {
    stubVocabularyApi({
      notebookItems: [
        makeItem({ illustrationUrl: '/illustrations/1f6eb.svg' }),
        makeItem({ wordId: 'word-2', word: 'climate', illustrationUrl: null }),
      ],
      folders: [],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    const img = wrapper.get('[data-testid="notebook-illustration-word-1"]')
    expect(img.attributes('src')).toBe('/illustrations/1f6eb.svg')
    expect(wrapper.findAll('[data-testid="notebook-illustration-word-2"]')).toHaveLength(0)
  })

  it('没有生词时显示空态文案和去背单词按钮', async () => {
    stubVocabularyApi({ notebookItems: [], folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="notebook-empty"]').text()).toContain(
      '还没有收藏的生词，去背单词时点「收藏」就会出现在这里',
    )
    const link = wrapper.get('[data-testid="notebook-go-vocabulary"]')
    expect(link.text()).toBe('去背单词')
    expect(link.attributes('href')).toBe(ROUTES.STUDENT_VOCABULARY)
  })

  it('加载失败显示错误与重试按钮，重试成功后展示列表', async () => {
    const api = stubVocabularyApi({
      notebookItems: makeNotebookItems(),
      folders: [],
      notebookStatus: 500,
    })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="notebook-error"]').text()).toContain('服务暂时不可用')
    await wrapper.get('[data-testid="notebook-retry"]').trigger('click')
    await flushPromises()

    expect(api.notebookCalls()).toBe(2)
    expect(wrapper.findAll('[data-testid="notebook-error"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(1)
  })

  it('取消收藏调用删除接口并把该单词移出生词本', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: makeNotebookItems(),
      folders: [],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="notebook-unfavorite-word-1"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE')
    expect(deleteCall).toBeTruthy()
    expect(String(deleteCall?.[0])).toContain('/api/v1/vocabulary/favorites/word-1')
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(1)
  })

  it('分类 chip 展示词数，点未分类按 folderId=none 过滤', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: [makeItem({ folderId: 'folder-tech', folderName: '科技' })],
      folders: [TECH_FOLDER],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.get('[data-testid="folder-scope-ALL"]').text()).toContain('全部')
    expect(wrapper.get('[data-testid="folder-scope-folder-tech"]').text()).toContain('科技')
    expect(wrapper.get('[data-testid="folder-scope-folder-tech"]').text()).toContain('1')

    await wrapper.get('[data-testid="folder-scope-NONE"]').trigger('click')
    await flushPromises()

    const scopedCall = fetchMock.mock.calls
      .map(([input]) => String(input))
      .find((url) => url.includes('folderId=none'))
    expect(scopedCall).toBeTruthy()
  })

  it('新建分类调用创建接口并把新分类显示出来', async () => {
    const { fetchMock } = stubVocabularyApi({ notebookItems: [], folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="folder-create"]').trigger('click')
    await wrapper.get('[data-testid="folder-dialog-input"]').setValue('  科技  ')
    await wrapper.get('[data-testid="folder-dialog"] form').trigger('submit')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(
      ([input, init]) => String(input).includes('/vocabulary/folders') && init?.method === 'POST',
    )
    expect(postCall).toBeTruthy()
    expect(String(postCall?.[1]?.body)).toContain('科技')
    expect(wrapper.findAll('[data-testid="folder-dialog"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="folder-scope-folder-tech"]').text()).toContain('科技')
  })

  it('把词放进分类调用归类接口并在列表上打分类标签', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: [makeItem()],
      folders: [TECH_FOLDER],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="notebook-folder-select-word-1"]').setValue('folder-tech')
    await flushPromises()

    const putCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(putCall).toBeTruthy()
    expect(String(putCall?.[0])).toContain('/api/v1/vocabulary/favorites/word-1/folder')
    expect(wrapper.get('[data-testid="notebook-folder-tag-word-1"]').text()).toBe('科技')
  })

  it('删除分类会先确认再调用删除接口', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: [makeItem({ folderId: 'folder-tech', folderName: '科技' })],
      folders: [TECH_FOLDER],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="folder-manage-toggle"]').trigger('click')
    await wrapper.get('[data-testid="folder-delete-folder-tech"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        String(input).includes('/vocabulary/folders/folder-tech') && init?.method === 'DELETE',
    )
    expect(deleteCall).toBeTruthy()
    expect(wrapper.findAll('[data-testid="folder-scope-folder-tech"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-folder-tag-word-1"]')).toHaveLength(0)
  })

  it('搜索框按英文或中文过滤，搜不到时给重置入口', async () => {
    stubVocabularyApi({ notebookItems: makeNotebookItems(), folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    const search = wrapper.get('[data-testid="notebook-search-input"]')
    await search.setValue('气候')
    await flushPromises()
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(0)
    expect(wrapper.get('[data-testid="notebook-count"]').text()).toContain('共 1 条')

    await search.setValue('zzz')
    await flushPromises()
    expect(wrapper.findAll('[data-testid="notebook-no-match"]')).toHaveLength(1)

    await wrapper.get('[data-testid="notebook-reset"]').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(1)
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(1)
  })

  it('排序可切到字母序，且不再有阶段筛选（T79 已退役 stage）', async () => {
    stubVocabularyApi({ notebookItems: makeNotebookItems(), folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    expect(wrapper.find('[data-testid="notebook-stage-filter"]').exists()).toBe(false)

    await wrapper.get('[data-testid="notebook-sort"]').setValue('alpha')
    await flushPromises()
    const words = wrapper
      .findAll('[data-testid^="notebook-item-"]')
      .map((row) => row.get('.notebook-row__word').text())
    expect(words).toEqual(['benefit', 'climate'])
  })

  it('批量模式全选后能一次移出生词本', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: makeNotebookItems(),
      folders: [],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="notebook-batch-toggle"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="notebook-select-word-1"]').setValue(true)
    await flushPromises()
    expect(wrapper.get('[data-testid="notebook-batch"]').text()).toContain('已选 1 个')

    await wrapper.get('[data-testid="notebook-batch-remove"]').trigger('click')
    await flushPromises()

    const deleteCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        init?.method === 'DELETE' && String(input).includes('/vocabulary/favorites/word-1'),
    )
    expect(deleteCall).toBeTruthy()
    expect(wrapper.findAll('[data-testid="notebook-item-word-1"]')).toHaveLength(0)
    expect(wrapper.findAll('[data-testid="notebook-item-word-2"]')).toHaveLength(1)
  })

  it('批量移动把选中的词一起放进同一分类', async () => {
    const { fetchMock } = stubVocabularyApi({
      notebookItems: makeNotebookItems(),
      folders: [TECH_FOLDER],
    })
    const wrapper = mountNotebook()
    await flushPromises()

    await wrapper.get('[data-testid="notebook-batch-toggle"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="notebook-select-word-1"]').setValue(true)
    await wrapper.get('[data-testid="notebook-batch-folder"]').setValue('folder-tech')
    await flushPromises()
    await wrapper.get('[data-testid="notebook-batch-move"]').trigger('click')
    await flushPromises()

    const putCall = fetchMock.mock.calls.find(
      ([input, init]) =>
        init?.method === 'PUT' && String(input).includes('/vocabulary/favorites/word-1/folder'),
    )
    expect(putCall).toBeTruthy()
    expect(wrapper.get('[data-testid="notebook-folder-tag-word-1"]').text()).toBe('科技')
  })

  it('生词本每个词都带朗读按钮，点一下走在线词典发音', async () => {
    // 浏览器没有朗读能力也能发音：在线词典音频兜底，所以按钮不隐藏。
    const played: string[] = []
    vi.stubGlobal(
      'Audio',
      class {
        src: string
        constructor(src: string) {
          this.src = src
          played.push(src)
        }
        play = vi.fn(() => Promise.resolve())
        pause = vi.fn()
        addEventListener = vi.fn()
      },
    )
    stubVocabularyApi({ notebookItems: makeNotebookItems(), folders: [] })
    const wrapper = mountNotebook()
    await flushPromises()

    const button = wrapper.get('[data-testid="notebook-speak-word-1"]')
    await button.trigger('click')
    expect(played).toEqual(['https://dict.youdao.com/dictvoice?audio=benefit&type=1'])
  })
})
