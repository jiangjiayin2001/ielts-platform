import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'

import App from '../App.vue'

describe('App', () => {
  it('renders the IELTS Platform welcome heading', () => {
    const wrapper = mount(App)

    expect(wrapper.get('h1').text()).toBe('IELTS Platform')
    expect(wrapper.text()).toContain('AI-powered English Learning Platform')
  })

  it('shows the current foundation stage and running status', () => {
    const wrapper = mount(App)

    expect(wrapper.get('[data-testid="stage"]').text()).toBe('M0-2 Web Foundation')
    expect(wrapper.get('[data-testid="status"]').text()).toBe('前端工程已经成功运行')
  })
})
