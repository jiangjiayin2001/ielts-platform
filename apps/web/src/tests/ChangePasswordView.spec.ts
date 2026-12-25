import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'

import { CHANGE_PASSWORD_TEXT } from '../constants/accounts'
import { ROUTES } from '../constants/routes'
import { ROLE_STUDENT } from '../constants/roles'
import { useAuthStore } from '../stores/auth'
import ChangePasswordView from '../views/ChangePasswordView.vue'
import { makeSession, mockResponse, stubFetch, successEnvelope } from './helpers/mockFetch'

async function mountChangePassword(mustChangePassword = false) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.setSession(makeSession(ROLE_STUDENT, mustChangePassword))
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: ROUTES.CHANGE_PASSWORD, component: { template: '<div />' } },
      { path: ROUTES.LOGIN, component: { template: '<div />' } },
      { path: ROUTES.STUDENT_HOME, component: { template: '<div />' } },
    ],
  })
  await router.push(ROUTES.CHANGE_PASSWORD)
  await router.isReady()
  const wrapper = mount(ChangePasswordView, { global: { plugins: [pinia, router] } })
  return { wrapper, router, auth }
}

describe('强制改密页', () => {
  afterEach(() => {
    window.localStorage.clear()
    vi.unstubAllGlobals()
  })

  it('两次输入的密码不一致时不发请求并显示中文错误', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ changed: true }) }),
    )
    const { wrapper } = await mountChangePassword(true)

    await wrapper.get('input[name="currentPassword"]').setValue('OldPass123')
    await wrapper.get('input[name="newPassword"]').setValue('NewPass1234!')
    await wrapper.get('input[name="confirmPassword"]').setValue('NewPass12345!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('两次输入的密码不一致')
  })

  it('新密码缺少某类字符时直接说明缺什么，不发请求', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ changed: true }) }),
    )
    const { wrapper } = await mountChangePassword(true)

    await wrapper.get('input[name="currentPassword"]').setValue('OldPass123')
    await wrapper.get('input[name="newPassword"]').setValue('newpass123')
    await wrapper.get('input[name="confirmPassword"]').setValue('newpass123')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('密码还缺少：大写字母、英文符号')
  })

  it('新密码超过 20 位时提示当前位数，不发请求', async () => {
    const fetchMock = stubFetch(async () =>
      mockResponse({ body: successEnvelope({ changed: true }) }),
    )
    const { wrapper } = await mountChangePassword(true)
    const tooLong = 'Aa1!' + 'x'.repeat(17)

    await wrapper.get('input[name="currentPassword"]').setValue('OldPass123')
    await wrapper.get('input[name="newPassword"]').setValue(tooLong)
    await wrapper.get('input[name="confirmPassword"]').setValue(tooLong)
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('密码需为 8–20 位，你当前输入了 21 位')
  })

  it('提交成功后调用 changeMyPassword 并主动登出', async () => {
    const fetchMock = stubFetch(async (input) => {
      const url = String(input)
      if (url.includes('/v1/me/password')) {
        return mockResponse({ body: successEnvelope({ changed: true }) })
      }
      if (url.includes('/v1/auth/logout')) {
        return mockResponse({ status: 204 })
      }
      return mockResponse({ status: 404 })
    })
    const { wrapper, router, auth } = await mountChangePassword(true)
    expect(wrapper.find('[data-testid="force-change-banner"]').exists()).toBe(true)

    await wrapper.get('input[name="currentPassword"]').setValue('OldPass123')
    await wrapper.get('input[name="newPassword"]').setValue('NewPass4567!')
    await wrapper.get('input[name="confirmPassword"]').setValue('NewPass4567!')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const passwordCall = fetchMock.mock.calls.find(([input]) =>
      String(input).includes('/v1/me/password'),
    )
    expect(passwordCall).toBeTruthy()
    expect(passwordCall?.[1]?.method).toBe('POST')
    expect(JSON.parse(String(passwordCall?.[1]?.body))).toEqual({
      currentPassword: 'OldPass123',
      newPassword: 'NewPass4567!',
    })

    const logoutCall = fetchMock.mock.calls.find(([input]) =>
      String(input).includes('/v1/auth/logout'),
    )
    expect(logoutCall).toBeTruthy()

    expect(auth.mustChangePassword).toBe(false)
    expect(auth.isAuthenticated).toBe(false)
    expect(router.currentRoute.value.path).toBe(ROUTES.LOGIN)
    expect(router.currentRoute.value.query.notice).toBe(CHANGE_PASSWORD_TEXT.successNotice)
  })
})
