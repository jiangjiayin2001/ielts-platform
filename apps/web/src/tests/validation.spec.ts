import { describe, expect, it } from 'vitest'

import {
  utf8ByteLength,
  validateDisplayName,
  validateEmail,
  validatePasswordBytes,
  validatePasswordMatch,
} from '../utils/validation'

describe('前端表单校验', () => {
  it('密码按 UTF-8 字节而非字符数计算长度', () => {
    expect(utf8ByteLength('Ielts2026!')).toBe(10)
    expect(utf8ByteLength('一二三四五六七八')).toBe(24)

    expect(validatePasswordBytes('abc1234')).toBe('密码需 8–72 个字符（中文算 3 个）') // 7 字节，拒绝
    expect(validatePasswordBytes('abc12345')).toBeNull() // 8 字节，通过
    expect(validatePasswordBytes('一二三')).toBeNull() // 3 字符 = 9 字节，通过
    expect(validatePasswordBytes('一二三四五六七八')).toBeNull() // 8 汉字 = 24 字节
    expect(validatePasswordBytes('一'.repeat(24))).toBeNull() // 72 字节，通过
    expect(validatePasswordBytes('一'.repeat(25))).toBe('密码需 8–72 个字符（中文算 3 个）') // 75 字节，拒绝
    expect(validatePasswordBytes('a'.repeat(73))).toBe('密码需 8–72 个字符（中文算 3 个）')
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
