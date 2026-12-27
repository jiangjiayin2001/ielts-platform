import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import { ERROR_CODES, ERROR_MESSAGES } from '../constants/errorCodes'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import RegisterView from '../views/RegisterView.vue'
import {
  errorEnvelope,
  makeSession,
  mockResponse,
  stubFetch,
  successEnvelope,
} from './helpers/mockFetch'

async function createWrapper() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.REGISTER, component: RegisterView },
      { path: ROUTES.LOGIN, component: { template: '<div>login</div>' } },
      { path: ROUTES.STUDENT_HOME, component: { template: '<div>student home</div>' } },
    ],
  })
  await router.push(ROUTES.REGISTER)
  await router.isReady()
  const wrapper = mount(RegisterView, { global: { plugins: [pinia, router] } })
  return { wrapper, router, auth: useAuthStore(pinia) }
}

async function fillBasicForm(wrapper: ReturnType<typeof mount>) {
  await wrapper.get('input[name="email"]').setValue('learner@example.com')
  await wrapper.get('input[name="displayName"]').setValue('小明')
}

describe('RegisterView', () => {
  beforeEach(() => {
    window.localStorage.clear()
  })

  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('密码超过 20 位时阻止提交并说明当前位数', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 201 }))
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)

    const tooLong = 'Aa1!' + 'x'.repeat(17) // 21 位
    await wrapper.get('input[name="password"]').setValue(tooLong)
    await wrapper.get('input[name="confirmPassword"]').setValue(tooLong)
    await wrapper.get('form').trigger('submit')

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('密码需为 8–20 位，你当前输入了 21 位')
  })

  it('密码缺少某类字符时明确告知缺什么，并在输入框下方列出全部规则', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 201 }))
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)

    // 未输入时就能看到完整规则清单，用户不用猜
    const rulesText = wrapper.get('[data-testid="password-rules"]').text()
    expect(rulesText).toContain('长度 8–20 位')
    expect(rulesText).toContain('大写字母')
    expect(rulesText).toContain('小写字母')
    expect(rulesText).toContain('数字')
    expect(rulesText).toContain('英文符号')

    await wrapper.get('input[name="password"]').setValue('ielts2026')
    await wrapper.get('input[name="confirmPassword"]').setValue('ielts2026')
    await wrapper.get('form').trigger('submit')

    expect(fetchMock).not.toHaveBeenCalled()
    const passwordError = wrapper.get('.app-field__error').text()
    expect(passwordError).toContain('密码还缺少：大写字母、英文符号')
    expect(passwordError).toContain('例如 Ashore@2026')
    expect(wrapper.get('[data-testid="password-rule-length"]').classes()).toContain(
      'password-rules__item--ok',
    )
    expect(wrapper.get('[data-testid="password-rule-upper"]').classes()).toContain(
      'password-rules__item--missing',
    )
  })

  it('密码含中文或全角字符时阻止提交', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 201 }))
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)
    await wrapper.get('input[name="email"]').setValue('chinese.pwd@example.com')
    await wrapper.get('input[name="displayName"]').setValue('小明')
    await wrapper.get('input[name="password"]').setValue('Ielts2026！')
    await wrapper.get('input[name="confirmPassword"]').setValue('Ielts2026！')
    await wrapper.get('form').trigger('submit')

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('密码只能用英文字母、数字和英文符号')
  })

  it('两次密码不一致时阻止提交', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 201 }))
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)
    await wrapper.get('input[name="password"]').setValue('Ielts2026!')
    await wrapper.get('input[name="confirmPassword"]').setValue('Ielts2026?')
    await wrapper.get('form').trigger('submit')

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('两次输入的密码不一致')
  })

  it('注册成功后直接建立会话并进入学员首页', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ status: 201, body: successEnvelope(makeSession()) }),
    )
    const { wrapper, router, auth } = await createWrapper()
    await fillBasicForm(wrapper)
    await wrapper.get('input[name="password"]').setValue('Ielts2026!')
    await wrapper.get('input[name="confirmPassword"]').setValue('Ielts2026!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(auth.isAuthenticated).toBe(true)
    expect(router.currentRoute.value.path).toBe(ROUTES.STUDENT_HOME)
  })

  it('邮箱已存在时按错误码显示中文提示与登录入口', async () => {
    stubFetch(async () =>
      mockResponse({ status: 409, body: errorEnvelope(ERROR_CODES.EMAIL_ALREADY_EXISTS) }),
    )
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)
    await wrapper.get('input[name="password"]').setValue('Ielts2026!')
    await wrapper.get('input[name="confirmPassword"]').setValue('Ielts2026!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="form-error"]').text()).toContain(
      ERROR_MESSAGES.EMAIL_ALREADY_EXISTS,
    )
    expect(wrapper.text()).not.toContain('Sensitive English')
    expect(wrapper.get('[data-testid="form-error"] a').attributes('href')).toBe(ROUTES.LOGIN)
  })
})
