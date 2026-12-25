import { describe, expect, it } from 'vitest'

import {
  utf8ByteLength,
  validateDisplayName,
  validateEmail,
  validatePasswordBytes,
  validatePasswordMatch,
} from '../utils/validation'

describe('前端表单校验', () => {
  it('密码只接受英文、数字与符号，并按 UTF-8 字节计算长度', () => {
    expect(utf8ByteLength('Ielts2026!')).toBe(10)
    expect(utf8ByteLength('一二三四五六七八')).toBe(24)

    expect(validatePasswordBytes('abc1234')).toBe('密码需 8–72 个字符') // 7 字节，拒绝
    expect(validatePasswordBytes('abc12345')).toBeNull() // 8 字节，通过
    expect(validatePasswordBytes('a'.repeat(72))).toBeNull() // 72 字节，通过
    expect(validatePasswordBytes('a'.repeat(73))).toBe('密码需 8–72 个字符')
  })

  it('中文、空格与全角标点一律拒绝', () => {
    const charsetMessage = '密码只能使用英文字母、数字和符号，不要用中文、空格或全角标点'
    expect(validatePasswordBytes('一二三四五六七八')).toBe(charsetMessage)
    expect(validatePasswordBytes('Ielts2026!密码')).toBe(charsetMessage)
    expect(validatePasswordBytes('Ielts 2026!')).toBe(charsetMessage)
    expect(validatePasswordBytes('Ielts2026！')).toBe(charsetMessage)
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
