import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import type { PaperSkill, PaperSkillSummary, PaperSummary } from '../api/types'
import { ROUTES } from '../constants/routes'
import { ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import PaperCenterView from '../views/PaperCenterView.vue'
import { makeSession, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

function skillSummary(
  skill: PaperSkill,
  overrides: Partial<PaperSkillSummary> = {},
): PaperSkillSummary {
  return {
    skill,
    questionCount: 20,
    partCount: 1,
    durationSeconds: 1800,
    ...overrides,
  }
}

function makePaper(overrides: Partial<PaperSummary> = {}): PaperSummary {
  return {
    id: 'paper-1',
    title: '剑桥雅思 19 Test 1',
    module: 'ACADEMIC',
    licenseStatus: 'LICENSED',
    sourceLabel: '自编模拟卷 1',
    skills: [skillSummary('READING')],
    ...overrides,
  }
}

const PAPERS: PaperSummary[] = [
  makePaper({
    id: 'paper-listening',
    title: '听力整卷一',
    sourceLabel: '自编模拟卷 1',
    skills: [skillSummary('LISTENING'), skillSummary('READING')],
  }),
  makePaper({
    id: 'paper-reading-2',
    title: '阅读整卷二',
    sourceLabel: null,
    module: 'GENERAL_TRAINING',
    skills: [skillSummary('READING')],
  }),
  makePaper({
    id: 'paper-writing',
    title: '写作整卷',
    sourceLabel: '自编模拟卷 2',
    skills: [skillSummary('WRITING')],
  }),
]

function papersResponse(items: PaperSummary[] = PAPERS): Response {
  return mockResponse({ body: successEnvelope({ items }) })
}

async function mountCenter() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.STUDENT_PRACTICE, component: PaperCenterView },
      { path: ROUTES.STUDENT_PRACTICE_SETS, component: { template: '<div>sets</div>' } },
      { path: ROUTES.STUDENT_PAPER_EXAM, component: { template: '<div>exam</div>' } },
      { path: ROUTES.ADMIN_PAPERS, component: { template: '<div>admin papers</div>' } },
    ],
  })
  await router.push(ROUTES.STUDENT_PRACTICE)
  await router.isReady()
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_STUDENT))
  const wrapper = mount(PaperCenterView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router }
}

enableAutoUnmount(afterEach)

describe('真题模拟中心 PaperCenterView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('渲染标题、技能分段与每套卷一张卡，并显示题源', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper } = await mountCenter()

    expect(wrapper.get('[data-testid="paper-center-title"]').text()).toBe('真题模拟')
    expect(wrapper.text()).toContain('按整套卷做，和机考一致的节奏')
    expect(wrapper.get('[data-testid="skill-pills"]').text()).toContain('全部')

    const cards = wrapper.findAll('[data-testid="paper-card"]')
    expect(cards).toHaveLength(3)
    expect(cards[0].get('[data-testid="paper-source"]').text()).toBe('自编模拟卷 1')
    expect(cards[0].get('[data-testid="paper-module"]').text()).toBe('A 类')
    expect(cards[0].text()).toContain('20 题')
    expect(cards[0].text()).toContain('30 分钟')
    expect(cards[1].get('[data-testid="paper-source"]').text()).toBe('未标注题源')
    expect(cards[1].get('[data-testid="paper-module"]').text()).toBe('G 类')
  })

  it('按四个技能筛选后卡片数量变化，只有该技能的卷才显示', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper } = await mountCenter()

    await wrapper.get('[data-testid="skill-pill-LISTENING"]').trigger('click')
    expect(wrapper.findAll('[data-testid="paper-card"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="paper-card"]').text()).toContain('听力整卷一')

    await wrapper.get('[data-testid="skill-pill-READING"]').trigger('click')
    expect(wrapper.findAll('[data-testid="paper-card"]')).toHaveLength(2)

    await wrapper.get('[data-testid="skill-pill-WRITING"]').trigger('click')
    expect(wrapper.findAll('[data-testid="paper-card"]')).toHaveLength(1)

    await wrapper.get('[data-testid="skill-pill-ALL"]').trigger('click')
    expect(wrapper.findAll('[data-testid="paper-card"]')).toHaveLength(3)
  })

  it('该技能没有任何整卷时显示空态文案与学员提示', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper } = await mountCenter()

    await wrapper.get('[data-testid="skill-pill-SPEAKING"]').trigger('click')

    expect(wrapper.find('[data-testid="paper-card"]').exists()).toBe(false)
    const empty = wrapper.get('[data-testid="paper-empty"]')
    expect(empty.text()).toContain('这一科还没有整卷，先去管理端建一套')
    expect(empty.text()).toContain('稍后再来')
    expect(empty.find('a').exists()).toBe(false)
  })

  it('点击卡片进入对应整卷答题路由', async () => {
    stubFetch(async () => papersResponse())
    const { wrapper, router } = await mountCenter()

    await wrapper.get('[data-testid="paper-card"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/app/papers/paper-listening/LISTENING')
  })

  it('单组练习默认收起，展开后才请求旧的套题列表', async () => {
    const fetchMock = stubFetch(async (input) => {
      if (String(input).includes('/api/v1/practice/question-sets')) {
        return mockResponse({
          body: successEnvelope({
            items: [
              {
                id: 'set-1',
                title: '阅读单组',
                skill: 'READING',
                level: 'B1',
                questionCount: 2,
              },
            ],
          }),
        })
      }
      return papersResponse()
    })
    const { wrapper } = await mountCenter()

    expect(wrapper.find('[data-testid="single-sets-panel"]').exists()).toBe(false)
    expect(
      fetchMock.mock.calls.some(([input]) =>
        String(input).includes('/api/v1/practice/question-sets'),
      ),
    ).toBe(false)

    await wrapper.get('[data-testid="single-sets-toggle"]').trigger('click')
    await flushPromises()

    const list = wrapper.get('[data-testid="single-sets-list"]')
    expect(list.findAll('[data-testid="single-set-item"]')).toHaveLength(1)
    expect(list.text()).toContain('阅读单组')
  })
})
