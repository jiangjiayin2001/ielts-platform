import { ref, type Ref } from 'vue'

import {
  EXAM_MARKS_PREFIX,
  MAX_NOTE_LENGTH,
  marksStorageKey,
  type TextHighlight,
  type TextNote,
} from '../utils/examMarks'

export type { TextHighlight, TextNote } from '../utils/examMarks'

interface MarksStorage {
  highlights: TextHighlight[]
  notes: TextNote[]
}

interface TextNodeEntry {
  node: Text
  start: number
  end: number
}

const HIGHLIGHT_COLOR = 'var(--color-highlight, #ffe58a)'

export interface UseTextHighlightsOptions {
  /** 标注存储键前缀，整卷模拟默认 ashore:exam:，精练答题传 ashore:drill:。 */
  storagePrefix?: string
}

export interface AddNoteOptions {
  /** 精练答题页记录当前题号，用于笔记面板跳题。 */
  questionNumber?: number
}

function createId(): string {
  return `m-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function parseHighlights(raw: unknown): TextHighlight[] {
  if (!Array.isArray(raw)) return []
  const items: TextHighlight[] = []
  for (const entry of raw) {
    if (!isRecord(entry)) continue
    const { id, anchorText, occurrence, color } = entry
    if (typeof id !== 'string' || typeof anchorText !== 'string' || anchorText.trim() === '') {
      continue
    }
    if (typeof occurrence !== 'number' || !Number.isInteger(occurrence) || occurrence < 0) {
      continue
    }
    items.push({
      id,
      anchorText,
      occurrence,
      color: typeof color === 'string' && color.trim() !== '' ? color : HIGHLIGHT_COLOR,
    })
  }
  return items
}

function parseNotes(raw: unknown): TextNote[] {
  if (!Array.isArray(raw)) return []
  const items: TextNote[] = []
  for (const entry of raw) {
    if (!isRecord(entry)) continue
    const { id, anchorText, text, createdAt, questionNumber } = entry
    if (
      typeof id !== 'string' ||
      typeof anchorText !== 'string' ||
      anchorText.trim() === '' ||
      typeof text !== 'string' ||
      text.trim() === ''
    ) {
      continue
    }
    const note: TextNote = {
      id,
      anchorText,
      text,
      createdAt: typeof createdAt === 'string' ? createdAt : new Date().toISOString(),
    }
    if (
      typeof questionNumber === 'number' &&
      Number.isInteger(questionNumber) &&
      questionNumber > 0
    ) {
      note.questionNumber = questionNumber
    }
    items.push(note)
  }
  return items
}

function readMarks(sessionId: string, storagePrefix: string): MarksStorage {
  try {
    const raw = window.localStorage.getItem(marksStorageKey(storagePrefix, sessionId))
    if (!raw) return { highlights: [], notes: [] }
    const parsed: unknown = JSON.parse(raw)
    if (!isRecord(parsed)) return { highlights: [], notes: [] }
    return {
      highlights: parseHighlights(parsed.highlights),
      notes: parseNotes(parsed.notes),
    }
  } catch {
    return { highlights: [], notes: [] }
  }
}

function writeMarks(sessionId: string, data: MarksStorage, storagePrefix: string): void {
  try {
    window.localStorage.setItem(marksStorageKey(storagePrefix, sessionId), JSON.stringify(data))
  } catch {
    // 本地存储不可用时只在当前页面保留标注，不打断答题。
  }
}

function collectTextNodes(container: HTMLElement): { text: string; nodes: TextNodeEntry[] } {
  const walker = document.createTreeWalker(container, NodeFilter.SHOW_TEXT)
  const nodes: TextNodeEntry[] = []
  let text = ''
  let current = walker.nextNode()
  while (current !== null) {
    const node = current as Text
    if (!node.parentElement?.closest('mark[data-highlight-id]')) {
      nodes.push({ node, start: text.length, end: text.length + node.data.length })
      text += node.data
    }
    current = walker.nextNode()
  }
  return { text, nodes }
}

function countOccurrences(haystack: string, needle: string): number {
  if (!needle) return 0
  let count = 0
  let from = 0
  for (;;) {
    const index = haystack.indexOf(needle, from)
    if (index < 0) return count
    count += 1
    from = index + needle.length
  }
}

function textBeforeRange(container: HTMLElement, range: Range): string {
  try {
    const pre = document.createRange()
    pre.selectNodeContents(container)
    pre.setEnd(range.startContainer, range.startOffset)
    return pre.toString()
  } catch {
    return ''
  }
}

function pointFromOffset(
  nodes: TextNodeEntry[],
  offset: number,
  preferEnd: boolean,
): { node: Text; offset: number } | null {
  if (nodes.length === 0) return null
  for (const entry of nodes) {
    const isLast = entry.node.data.length === 0 && entry.start === offset
    if (preferEnd) {
      if (offset > entry.start && offset <= entry.end) {
        return { node: entry.node, offset: offset - entry.start }
      }
    } else if (offset >= entry.start && offset < entry.end) {
      return { node: entry.node, offset: offset - entry.start }
    } else if (isLast) {
      return { node: entry.node, offset: 0 }
    }
  }
  const last = nodes[nodes.length - 1]
  return { node: last.node, offset: last.node.data.length }
}

function locateRange(container: HTMLElement, anchorText: string, occurrence: number): Range | null {
  if (!anchorText) return null
  const { text, nodes } = collectTextNodes(container)
  let index = -1
  let from = 0
  for (let i = 0; i <= occurrence; i += 1) {
    index = text.indexOf(anchorText, from)
    if (index < 0) return null
    from = index + Math.max(1, anchorText.length)
  }
  const start = pointFromOffset(nodes, index, false)
  const end = pointFromOffset(nodes, index + anchorText.length, true)
  if (!start || !end) return null
  try {
    const range = document.createRange()
    range.setStart(start.node, start.offset)
    range.setEnd(end.node, end.offset)
    return range
  } catch {
    return null
  }
}

function wrapRange(range: Range, id: string, color: string): boolean {
  try {
    const mark = document.createElement('mark')
    mark.className = 'exam-highlight'
    mark.dataset.highlightId = id
    mark.style.backgroundColor = color
    mark.style.color = 'inherit'
    mark.style.cursor = 'pointer'
    const clone = range.cloneRange()
    clone.surroundContents(mark)
    return true
  } catch {
    const ancestor =
      range.commonAncestorContainer.nodeType === 1
        ? (range.commonAncestorContainer as HTMLElement)
        : range.commonAncestorContainer.parentElement
    if (!ancestor) return false
    ancestor.dataset.highlightId = id
    ancestor.classList.add('exam-highlight-block')
    ancestor.style.backgroundColor = color
    return true
  }
}

function findHighlightElement(container: HTMLElement, id: string): HTMLElement | null {
  const elements = container.querySelectorAll<HTMLElement>('[data-highlight-id]')
  for (const element of elements) {
    if (element.dataset.highlightId === id) return element
  }
  return null
}

function unwrapHighlight(container: HTMLElement, id: string): void {
  const hit = findHighlightElement(container, id)
  if (!hit) return
  if (hit.tagName === 'MARK') {
    const parent = hit.parentNode
    if (parent) {
      while (hit.firstChild) parent.insertBefore(hit.firstChild, hit)
      parent.removeChild(hit)
    }
    return
  }
  hit.classList.remove('exam-highlight-block')
  hit.style.backgroundColor = ''
  delete hit.dataset.highlightId
}

export function useTextHighlights(
  sessionId: Ref<string>,
  container: Ref<HTMLElement | null>,
  options: UseTextHighlightsOptions = {},
) {
  const storagePrefix = options.storagePrefix ?? EXAM_MARKS_PREFIX
  const highlights = ref<TextHighlight[]>([])
  const notes = ref<TextNote[]>([])
  let loadedSessionId = ''

  function persist(): void {
    if (!sessionId.value) return
    const data: MarksStorage = { highlights: highlights.value, notes: notes.value }
    writeMarks(sessionId.value, data, storagePrefix)
  }

  function loadSessionMarks(id: string): void {
    if (!id) {
      highlights.value = []
      notes.value = []
      loadedSessionId = ''
      return
    }
    const stored = readMarks(id, storagePrefix)
    highlights.value = stored.highlights
    notes.value = stored.notes
    loadedSessionId = id
  }

  function removeHighlightElement(id: string): void {
    if (!container.value) return
    unwrapHighlight(container.value, id)
  }

  function restoreMarks(discardMissing: boolean): void {
    const root = container.value
    const id = sessionId.value
    if (!root || !id) return
    if (loadedSessionId !== id) loadSessionMarks(id)
    const missing: string[] = []
    for (const highlight of highlights.value) {
      if (findHighlightElement(root, highlight.id)) continue
      const range = locateRange(root, highlight.anchorText, highlight.occurrence)
      if (!range) {
        missing.push(highlight.id)
        continue
      }
      const applied = wrapRange(range, highlight.id, highlight.color)
      if (!applied) missing.push(highlight.id)
    }
    if (missing.length > 0 && discardMissing) {
      console.warn('[exam-highlights] 以下高亮无法还原，已丢弃：', missing)
      highlights.value = highlights.value.filter((entry) => !missing.includes(entry.id))
      persist()
    }
  }

  function addHighlightFromRange(range: Range, color = HIGHLIGHT_COLOR): boolean {
    const root = container.value
    const id = sessionId.value
    if (!root || !id) return false
    if (!root.contains(range.commonAncestorContainer)) return false
    const anchorText = range.toString().trim()
    if (anchorText.length < 2) return false
    const before = textBeforeRange(root, range)
    const occurrence = countOccurrences(before, anchorText)
    const highlight: TextHighlight = { id: createId(), anchorText, occurrence, color }
    if (!wrapRange(range, highlight.id, highlight.color)) return false
    highlights.value = [...highlights.value, highlight]
    persist()
    return true
  }

  function addNoteFromRange(range: Range, text: string, noteOptions: AddNoteOptions = {}): boolean {
    const root = container.value
    const id = sessionId.value
    if (!root || !id) return false
    if (!root.contains(range.commonAncestorContainer)) return false
    const anchorText = range.toString().trim()
    const noteText = text.trim().slice(0, MAX_NOTE_LENGTH)
    if (!anchorText || !noteText) return false
    const questionNumber = noteOptions.questionNumber
    const note: TextNote = {
      id: createId(),
      anchorText,
      text: noteText,
      createdAt: new Date().toISOString(),
    }
    if (
      typeof questionNumber === 'number' &&
      Number.isInteger(questionNumber) &&
      questionNumber > 0
    ) {
      note.questionNumber = questionNumber
    }
    notes.value = [...notes.value, note]
    persist()
    return true
  }

  function removeHighlight(id: string): void {
    removeHighlightElement(id)
    highlights.value = highlights.value.filter((entry) => entry.id !== id)
    persist()
  }

  function removeHighlightAtTarget(target: EventTarget | null): boolean {
    const element = target instanceof Element ? target : null
    if (!element) return false
    const hit = element.closest('[data-highlight-id]')
    if (!hit || !(hit instanceof HTMLElement)) return false
    const id = hit.dataset.highlightId
    if (!id) return false
    removeHighlight(id)
    return true
  }

  function removeNote(id: string): void {
    notes.value = notes.value.filter((entry) => entry.id !== id)
    persist()
  }

  function clearNotes(): void {
    notes.value = []
    persist()
  }

  function findAnchorRange(anchorText: string, occurrence = 0): Range | null {
    const root = container.value
    if (!root || !anchorText) return null
    return locateRange(root, anchorText, occurrence)
  }

  return {
    highlights,
    notes,
    loadSessionMarks,
    restoreMarks,
    addHighlightFromRange,
    addNoteFromRange,
    removeHighlight,
    removeHighlightAtTarget,
    removeNote,
    clearNotes,
    findAnchorRange,
  }
}
