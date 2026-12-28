/**
 * 题干、选项与答案里的 `{{n}}` 是第 n 个填空位，展示时换成中文下划线与括号，
 * 避免把模板标记直接露给学员。
 */
export function formatPromptBlanks(text: string): string {
  return text.replace(/\{\{\s*(\d+)\s*\}\}/g, (_match, index: string) => `______（${index}）`)
}
