import { describe, expect, it } from 'vitest'

import {
  PASSWORD_CHARSET_MESSAGE,
  passwordRequirements,
  validateDisplayName,
  validateEmail,
  validatePassword,
  validatePasswordMatch,
} from '../utils/validation'

describe('前端表单校验', () => {
  it('新密码规则：8–20 位，大小写字母、数字、英文符号各至少 1 个', () => {
    expect(validatePassword('Ielts2026!')).toBeNull() // 10 位，四类字符齐全
    expect(validatePassword('Aa1!' + 'x'.repeat(16))).toBeNull() // 20 位，上限通过
    expect(validatePassword('Ab1!xyz')).toBe('密码需为 8–20 位，你当前输入了 7 位')
    expect(validatePassword('Aa1!' + 'x'.repeat(17))).toBe('密码需为 8–20 位，你当前输入了 21 位')
    expect(validatePassword('')).toBe('请输入密码')
  })

  it('缺哪类字符就明确说缺哪类，并给出完整规则与示例', () => {
    expect(validatePassword('ielts2026!')).toContain('密码还缺少：大写字母')
    expect(validatePassword('IELTS2026!')).toContain('密码还缺少：小写字母')
    expect(validatePassword('IeltsAbc!')).toContain('密码还缺少：数字')
    expect(validatePassword('Ielts2026')).toContain('密码还缺少：英文符号')
    expect(validatePassword('ieltsabc')).toContain('密码还缺少：大写字母、数字、英文符号')
    expect(validatePassword('ielts')).toBe('密码需为 8–20 位，你当前输入了 5 位')
    expect(validatePassword('ielts2026')).toContain('例如 Ashore@2026')
  })

  it('中文、空格与全角标点一律拒绝并说明原因', () => {
    expect(validatePassword('一二三四五六七八')).toBe(PASSWORD_CHARSET_MESSAGE)
    expect(validatePassword('Ielts2026!密码')).toBe(PASSWORD_CHARSET_MESSAGE)
    expect(validatePassword('Ielts 2026!')).toBe(PASSWORD_CHARSET_MESSAGE)
    expect(validatePassword('Ielts2026！')).toBe(PASSWORD_CHARSET_MESSAGE)
  })

  it('实时规则清单逐条反馈当前是否满足', () => {
    const empty = passwordRequirements('')
    expect(empty.find((rule) => rule.key === 'length')?.ok).toBe(false)
    expect(empty.find((rule) => rule.key === 'charset')?.ok).toBe(false)

    const partial = passwordRequirements('abc123')
    expect(partial.find((rule) => rule.key === 'length')?.label).toBe('长度 8–20 位（当前 6 位）')
    expect(partial.find((rule) => rule.key === 'length')?.ok).toBe(false)
    expect(partial.find((rule) => rule.key === 'lower')?.ok).toBe(true)
    expect(partial.find((rule) => rule.key === 'digit')?.ok).toBe(true)
    expect(partial.find((rule) => rule.key === 'upper')?.ok).toBe(false)
    expect(partial.find((rule) => rule.key === 'symbol')?.ok).toBe(false)

    const full = passwordRequirements('Ashore@2026')
    expect(full.every((rule) => rule.ok)).toBe(true)
  })

  it('校验邮箱、昵称与两次密码一致性', () => {
    expect(validateEmail('learner@example.com')).toBeNull()
    expect(validateEmail('not-an-email')).toBe('请输入有效的邮箱地址')
    expect(validateEmail('')).toBe('请输入邮箱')
    expect(validateDisplayName('小明')).toBeNull()
    expect(validateDisplayName('')).toBe('请输入昵称')
    expect(validateDisplayName('字'.repeat(51))).toBe('昵称需为 1–50 个字符')
    expect(validatePasswordMatch('Ielts2026!', 'Ielts2026!')).toBeNull()
    expect(validatePasswordMatch('Ielts2026!', 'Ielts2026?')).toBe('两次输入的密码不一致')
  })
})
