/** 语境填词（CLOZE）的挖空工具：从例句里找到目标词（或它的常见变形）并挖成空格。 */

export interface ClozeBlank {
  /** 空格前的原文 */
  before: string
  /** 句子里实际出现的那个词（可能是复数 / 过去式，如 benefits / benefited） */
  answer: string
  /** 空格后的原文 */
  after: string
}

/** 目标词在例句里可能出现的形态：原形 + 常见屈折变化（只做保守推导，不猜词性）。 */
function candidateForms(word: string): string[] {
  const base = word.trim().toLowerCase()
  if (!base) return []
  const forms = new Set<string>([base])
  const add = (form: string) => {
    if (form) forms.add(form)
  }
  add(`${base}s`)
  add(`${base}es`)
  add(`${base}ed`)
  add(`${base}d`)
  add(`${base}ing`)
  add(`${base}er`)
  add(`${base}est`)
  if (base.endsWith('e') && base.length > 1) {
    const stem = base.slice(0, -1)
    add(`${stem}ing`)
    add(`${stem}ed`)
    add(`${stem}er`)
    add(`${stem}est`)
  }
  if (base.endsWith('y') && base.length > 1) {
    const stem = base.slice(0, -1)
    add(`${stem}ies`)
    add(`${stem}ied`)
    add(`${stem}ier`)
    add(`${stem}iest`)
  }
  if (/[^aeiou][aeiou][bdgmnprt]$/.test(base)) {
    const last = base.slice(-1)
    add(`${base}${last}ed`)
    add(`${base}${last}ing`)
  }
  // 长词优先，避免短变形先命中（如 benefit 不抢先命中更长的 benefits）
  return [...forms].sort((a, b) => b.length - a.length)
}

function escapeRegExp(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

/**
 * 把例句里的目标词挖掉；例句为空或没出现目标词（及其常见变形）时返回 null，此时这张卡不出语境填词。
 */
export function buildCloze(
  sentence: string | null | undefined,
  word: string | null | undefined,
): ClozeBlank | null {
  const text = (sentence ?? '').trim()
  const rawWord = (word ?? '').trim()
  if (!text || !rawWord) return null
  const forms = candidateForms(rawWord)
  if (forms.length === 0) return null
  // 前后必须是「非英文字母或边界」，避免 win 命中 window 里的片段
  const pattern = new RegExp(
    `(^|[^A-Za-z])(${forms.map(escapeRegExp).join('|')})(?=[^A-Za-z]|$)`,
    'i',
  )
  const match = pattern.exec(text)
  if (!match) return null
  const start = match.index + match[1].length
  const answer = match[2]
  return {
    before: text.slice(0, start),
    answer,
    after: text.slice(start + answer.length),
  }
}

/** 答案比较：不区分大小写与首尾空格。 */
export function isClozeCorrect(input: string, answer: string): boolean {
  return input.trim().toLowerCase() === answer.trim().toLowerCase()
}
