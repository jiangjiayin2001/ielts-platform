import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { AdminPaperDetail, AdminPaperPart } from '../api/types'
import { ROUTES, adminPaperDetailPath, adminPracticeDetailPath } from '../constants/routes'
import AdminPaperDetailView from '../views/admin/AdminPaperDetailView.vue'
import { errorEnvelope, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

const PAPER_ID = 'paper-detail-1'

function makeListeningPart(): AdminPaperPart {
  return {
    id: 'part-1',
    skill: 'LISTENING',
    partOrder: 1,
    partLabel: 'Part 1',
    title: 'Listening Part 1',
    level: 'B1',
    instructions: '听录音后作答',
    passageText: null,
    audioUrl: '/audio/part1.mp3',
    durationSeconds: 1200,
    questionCount: 2,
    typeDistribution: [
      { type: 'SINGLE_CHOICE', count: 1 },
      { type: 'COMPLETION', count: 1 },
    ],
    questions: [
      {
        id: 'aq1',
        number: 1,
        seq: 1,
        type: 'SINGLE_CHOICE',
        content: JSON.stringify({ prompt: '听力单选题干', options: ['A1', 'B1'] }),
        answer: JSON.stringify({ value: 'A' }),
        explanation: null,
      },
      {
        id: 'aq2',
        number: 2,
        seq: 2,
        type: 'COMPLETION',
        content: JSON.stringify({ prompt: 'The {{1}} is here.', blankCount: 1 }),
        answer: JSON.stringify({ values: ['answer'] }),
        explanation: null,
      },
    ],
  }
}

function makeReadingPart(): AdminPaperPart {
  return {
    id: 'part-2',
    skill: 'READING',
    partOrder: 2,
    partLabel: null,
    title: 'Reading Passage 1',
    level: 'B2',
    instructions: null,
    passageText: '阅读原文内容',
    audioUrl: null,
    durationSeconds: null,
    questionCount: 1,
    typeDistribution: [{ type: 'SHORT_ANSWER', count: 1 }],
    questions: [
      {
        id: 'aq3',
        number: 3,
        seq: 1,
        type: 'SHORT_ANSWER',
        content: JSON.stringify({ prompt: '简答题干' }),
        answer: JSON.stringify({ value: 'sample' }),
        explanation: null,
      },
    ],
  }
}

function makeDetail(
  parts: AdminPaperPart[] = [makeListeningPart(), makeReadingPart()],
): AdminPaperDetail {
  return {
    id: PAPER_ID,
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    description: '模考说明',
    sourceLabel: '自编模拟卷 1',
    createdAt: '2026-12-24T08:00:00Z',
    questionCount: 3,
    skills: [
      { skill: 'LISTENING', questionCount: 2, partCount: 1, durationSeconds: 1200 },
      { skill: 'READING', questionCount: 1, partCount: 1, durationSeconds: 1800 },
    ],
    parts,
  }
}

async function mountDetail(initial: AdminPaperDetail = makeDetail()) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.ADMIN_PAPERS, component: { template: '<div />' } },
      { path: `${ROUTES.ADMIN_PAPERS}/:id`, component: AdminPaperDetailView },
    ],
  })
  await router.push(adminPaperDetailPath(PAPER_ID))
  await router.isReady()
  const wrapper = mount(AdminPaperDetailView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, initial }
}

function setupFetch(initial: AdminPaperDetail = makeDetail()) {
  return stubFetch(async (input, init) => {
    const url = String(input)
    if (url.endsWith(`/api/v1/admin/papers/${PAPER_ID}/parts`) && init?.method === 'POST') {
      return mockResponse({
        status: 201,
        body: successEnvelope({ partId: 'part-3', questionCount: 1 }),
      })
    }
    if (url.endsWith(`/api/v1/admin/papers/${PAPER_ID}`) && init?.method === 'GET') {
      return mockResponse({ body: successEnvelope({ paper: initial }) })
    }
    return mockResponse({ body: successEnvelope({ paper: initial }) })
  })
}

enableAutoUnmount(afterEach)

describe('管理员试卷详情页 AdminPaperDetailView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染基本信息、parts 列表与题型分布标签', async () => {
    stubFetch(async () => mockResponse({ body: successEnvelope({ paper: makeDetail() }) }))
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-title"]').text()).toBe('剑桥雅思 19 Test 1')
    expect(wrapper.get('[data-testid="detail-module"]').text()).toBe('A 类')
    expect(wrapper.get('[data-testid="detail-source"]').text()).toBe('自编模拟卷 1')
    expect(wrapper.get('[data-testid="detail-licenseStatus"]').text()).toBe('已授权')
    expect(wrapper.get('[data-testid="detail-questionCount"]').text()).toBe('3 题')
    expect(wrapper.get('[data-testid="detail-createdAt"]').text()).toContain('2026-12-24')

    const skillsText = wrapper.get('[data-testid="detail-skills"]').text()
    expect(skillsText).toContain('听力 · 2 题 · 时长 20:00')
    expect(skillsText).toContain('阅读 · 1 题 · 时长 30:00')

    const rows = wrapper.findAll('[data-testid="part-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].get('[data-testid="part-order-label"]').text()).toBe('Part 1')
    expect(rows[0].get('[data-testid="part-skill"]').text()).toBe('听力')
    expect(rows[0].get('[data-testid="part-title"]').text()).toBe('Listening Part 1')
    expect(rows[0].get('[data-testid="part-edit-attributes"]').text()).toBe('编辑属性')
    expect(rows[0].get('[data-testid="part-questions-link"]').text()).toBe('题目')
    expect(rows[0].get('[data-testid="part-questions-link"]').attributes('href')).toBe(
      adminPracticeDetailPath('part-1'),
    )
    expect(rows[0].findAll('[data-testid="part-type-tag"]').map((tag) => tag.text())).toEqual([
      '单选题 × 1',
      '填空题 × 1',
    ])
    expect(rows[0].text()).not.toContain('时长')
    expect(rows[0].text()).not.toContain('20:00')

    expect(rows[1].get('[data-testid="part-order-label"]').text()).toBe('Part 2')
    expect(rows[1].get('[data-testid="part-skill"]').text()).toBe('阅读')
    expect(rows[1].findAll('[data-testid="part-type-tag"]').map((tag) => tag.text())).toEqual([
      '简答题 × 1',
    ])
    expect(rows[1].text()).not.toContain('时长')
  })

  it('添加 Part 时批量粘贴 JSON 校验失败会显示错误清单且禁用提交', async () => {
    setupFetch()
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="add-part-button"]').trigger('click')
    expect(wrapper.find('[data-testid="add-part-dialog"]').exists()).toBe(true)
    await wrapper.get('[data-testid="part-mode-batch"]').trigger('click')

    const invalidBatch = [
      {
        number: 1,
        type: 'COMPLETION',
        content: JSON.stringify({ prompt: 'The {{1}} and {{3}}', blankCount: 2 }),
        answer: JSON.stringify({ values: ['a', 'b'] }),
      },
      {
        number: 3,
        type: 'NOT_A_TYPE',
        content: JSON.stringify({ prompt: 'bad type' }),
        answer: '{}',
      },
    ]
    await wrapper.get('[data-testid="batch-json-input"]').setValue(JSON.stringify(invalidBatch))
    await flushPromises()

    const panel = wrapper.get('[data-testid="batch-validation-panel"]')
    expect(panel.text()).toContain('校验未通过')
    const errors = wrapper.get('[data-testid="batch-validation-errors"]')
    expect(errors.text()).toContain('题号必须连续')
    const generalErrors = errors.findAll('[data-testid="batch-validation-general-error"]')
    expect(generalErrors).toHaveLength(1)
    expect(generalErrors[0].text()).toContain('整体问题：')

    const rowErrors = errors.findAll('[data-testid="batch-validation-row-error"]')
    expect(rowErrors).toHaveLength(2)
    expect(rowErrors[0].text()).toContain('第 1 行（题号 1）')
    expect(rowErrors[0].text()).toContain('COMPLETION 占位符必须与 blankCount=2 一致')
    expect(rowErrors[1].text()).toContain('第 2 行（题号 3）')
    expect(rowErrors[1].text()).toContain('type 不在白名单内：NOT_A_TYPE')

    expect(wrapper.get('[data-testid="submit-part-button"]').attributes('disabled')).toBeDefined()
  })

  it('批量 JSON 校验通过后提交 Part，成功后关闭弹窗、提示并刷新详情', async () => {
    const fetchMock = setupFetch()
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="add-part-button"]').trigger('click')
    await wrapper.get('[data-testid="part-skill-select"]').setValue('READING')
    await wrapper.get('[data-testid="part-title-input"]').setValue('Reading Passage 2')
    await wrapper.get('[data-testid="part-mode-batch"]').trigger('click')

    const validBatch = [
      {
        number: 1,
        type: 'SINGLE_CHOICE',
        content: { prompt: '题干一', options: ['Alpha', 'Beta'] },
        answer: { value: 'A' },
      },
    ]
    await wrapper.get('[data-testid="batch-json-input"]').setValue(JSON.stringify(validBatch))
    await flushPromises()

    expect(wrapper.get('[data-testid="batch-validation-ok"]').text()).toBe('校验通过：共 1 题')
    const submitButton = wrapper.get('[data-testid="submit-part-button"]')
    expect(submitButton.attributes('disabled')).toBeUndefined()

    await submitButton.trigger('click')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(postCall).toBeTruthy()
    expect(String(postCall?.[0])).toContain(`/api/v1/admin/papers/${PAPER_ID}/parts`)
    const body = JSON.parse(String(postCall?.[1]?.body)) as {
      skill: string
      partOrder: number
      title: string
      level: string
      questions: { number: number; type: string; content: string; answer: string }[]
    }
    expect(body.skill).toBe('READING')
    expect(body.partOrder).toBe(3)
    expect(body.title).toBe('Reading Passage 2')
    expect(body.level).toBe('B1')
    expect(body.questions).toHaveLength(1)
    expect(body.questions[0].number).toBe(1)
    expect(body.questions[0].type).toBe('SINGLE_CHOICE')
    expect(JSON.parse(body.questions[0].content)).toEqual({
      prompt: '题干一',
      options: ['Alpha', 'Beta'],
    })
    expect(JSON.parse(body.questions[0].answer)).toEqual({ value: 'A' })

    expect(wrapper.find('[data-testid="add-part-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="detail-notice"]').text()).toContain('已添加 Part')
    const getCalls = fetchMock.mock.calls.filter(([, init]) => init?.method === 'GET')
    expect(getCalls.length).toBeGreaterThanOrEqual(2)
  })

  it('切换技能后只显示该类 Part 需要填写的字段', async () => {
    setupFetch()
    const { wrapper } = await mountDetail()

    await wrapper.get('[data-testid="add-part-button"]').trigger('click')
    const dialogText = (): string => wrapper.get('[data-testid="add-part-dialog"]').text()

    expect(dialogText()).not.toContain('阅读原文')
    expect(dialogText()).not.toContain('听力音频')

    await wrapper.get('[data-testid="part-skill-select"]').setValue('LISTENING')
    expect(dialogText()).toContain('听力音频')
    expect(dialogText()).not.toContain('阅读原文')
    expect(wrapper.find('[data-testid="part-duration"]').exists()).toBe(true)

    await wrapper.get('[data-testid="part-skill-select"]').setValue('READING')
    expect(dialogText()).toContain('阅读原文')
    expect(dialogText()).not.toContain('听力音频')
    expect(wrapper.find('[data-testid="part-duration"]').exists()).toBe(false)
  })

  it('试卷不存在时展示未找到状态与返回列表入口', async () => {
    stubFetch(async () =>
      mockResponse({
        status: 404,
        body: errorEnvelope('ADMIN_PRACTICE_PAPER_NOT_FOUND'),
      }),
    )
    const { wrapper } = await mountDetail()

    expect(wrapper.get('[data-testid="detail-not-found"]').text()).toContain(
      '这套试卷不存在，可能已被删除',
    )
    expect(wrapper.find('[data-testid="back-to-list"]').exists()).toBe(true)
  })
})
