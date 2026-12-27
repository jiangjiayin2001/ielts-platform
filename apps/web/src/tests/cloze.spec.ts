import { describe, expect, it } from 'vitest'

import { buildCloze, isClozeCorrect } from '../utils/cloze'

describe('语境填词挖空工具 cloze', () => {
  it('把例句里出现的单词原形挖成空格，前后原文保留', () => {
    const blank = buildCloze('Regular exercise has many benefits.', 'benefit')
    expect(blank).toEqual({
      before: 'Regular exercise has many ',
      answer: 'benefits',
      after: '.',
    })
  })

  it('目标词不在例句里时返回 null，不出这道题', () => {
    expect(buildCloze('The climate is changing fast.', 'benefit')).toBeNull()
  })

  it('例句或单词为空时返回 null', () => {
    expect(buildCloze('', 'benefit')).toBeNull()
    expect(buildCloze(null, 'benefit')).toBeNull()
    expect(buildCloze('Regular exercise has many benefits.', '')).toBeNull()
  })

  it('能识别过去式、进行时等常见变形', () => {
    expect(buildCloze('She benefited a lot from the course.', 'benefit')?.answer).toBe('benefited')
    expect(buildCloze('Students are benefiting from the new policy.', 'benefit')?.answer).toBe(
      'benefiting',
    )
    expect(buildCloze('The city relies on tourism.', 'rely')?.answer).toBe('relies')
  })

  it('不会把单词片段误当成目标词（win 不应命中 window）', () => {
    expect(buildCloze('Please open the window.', 'win')).toBeNull()
  })

  it('答案比较不区分大小写和首尾空格', () => {
    expect(isClozeCorrect(' Benefits ', 'benefits')).toBe(true)
    expect(isClozeCorrect('benifit', 'benefits')).toBe(false)
  })
})
