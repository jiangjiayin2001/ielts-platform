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

  it('密码超过 72 字节时阻止提交并展示字节校验提示', async () => {
    const fetchMock = stubFetch(async () => mockResponse({ status: 201 }))
    const { wrapper } = await createWrapper()
    await fillBasicForm(wrapper)

    const tooLong = 'a'.repeat(73) // 73 bytes
    await wrapper.get('input[name="password"]').setValue(tooLong)
    await wrapper.get('input[name="confirmPassword"]').setValue(tooLong)
    await wrapper.get('form').trigger('submit')

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('密码需 8–72 个字符')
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
    expect(wrapper.text()).toContain('密码只能使用英文字母、数字和符号')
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
