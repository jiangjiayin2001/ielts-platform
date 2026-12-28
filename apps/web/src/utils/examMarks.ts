/** 整卷模拟与精练答题共用的划词高亮 / 笔记常量与工具函数。 */

export const EXAM_MARKS_PREFIX = 'ashore:exam:'
export const DRILL_MARKS_PREFIX = 'ashore:drill:'
export const MAX_NOTE_LENGTH = 200

export interface TextHighlight {
  id: string
  anchorText: string
  occurrence: number
  color: string
}

export interface TextNote {
  id: string
  anchorText: string
  text: string
  createdAt: string
  /** 精练答题页用于跳题的题号；整卷模拟不记录该字段。 */
  questionNumber?: number
}

export interface MarkToolbarPosition {
  x: number
  y: number
}

/** 标注存储键：整卷为 ashore:exam:{sessionId}:marks，精练为 ashore:drill:{sessionId}:marks。 */
export function marksStorageKey(prefix: string, sessionId: string): string {
  return `${prefix}${sessionId}:marks`
}

/** 笔记内容统一裁剪空白并限制在 200 字内。 */
export function clampNoteText(text: string): string {
  return text.trim().slice(0, MAX_NOTE_LENGTH)
}

/** 判断选区是否位于带 data-highlight-scope 的可标注区域，并返回该区域。 */
export function rangeInHighlightScope(range: Range, root: HTMLElement | null): Element | null {
  const node = range.commonAncestorContainer
  const element = node.nodeType === Node.ELEMENT_NODE ? (node as Element) : node.parentElement
  if (!element) return null
  if (!root?.contains(element)) return null
  return element.closest('[data-highlight-scope]')
}

/** 根据选区位置计算悬浮工具条坐标，避免超出视口左右边界。 */
export function rangeToolbarPosition(range: Range, viewportWidth = 1024): MarkToolbarPosition {
  const rect =
    typeof range.getBoundingClientRect === 'function'
      ? range.getBoundingClientRect()
      : { left: 0, top: 0, width: 0 }
  const width = viewportWidth || 1024
  return {
    x: Math.min(Math.max(80, rect.left + rect.width / 2), width - 80),
    y: Math.max(48, rect.top - 8),
  }
}

function noteAnchorPosition(root: HTMLElement | null, anchorText: string): number {
  if (!root) return Number.MAX_SAFE_INTEGER
  const index = root.textContent?.indexOf(anchorText) ?? -1
  return index >= 0 ? index : Number.MAX_SAFE_INTEGER
}

/** 按原文出现顺序排列笔记，找不到锚点时保持原有顺序。 */
export function sortNotesByAnchor(
  notes: readonly TextNote[],
  root: HTMLElement | null,
): TextNote[] {
  const order = new Map(notes.map((note, index) => [note.id, index]))
  return [...notes].sort(
    (a, b) =>
      noteAnchorPosition(root, a.anchorText) - noteAnchorPosition(root, b.anchorText) ||
      (order.get(a.id) ?? 0) - (order.get(b.id) ?? 0),
  )
}

/** 将锚点选区滚动到视口中间；找不到选区时不做事。 */
export function scrollRangeIntoView(range: Range | null): void {
  const node = range?.startContainer
  if (!node) return
  const element = node.nodeType === Node.ELEMENT_NODE ? (node as Element) : node.parentElement
  element?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
}
