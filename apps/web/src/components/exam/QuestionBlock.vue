<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiClientError } from '../../api/http'
import type { PaperSessionQuestion, WritingTaskType } from '../../api/types'
import { submitReview } from '../../api/writing'
import { ERROR_CODES, formatErrorMessage } from '../../constants/errorCodes'
import {
  PAPER_EXAM_TEXT,
  PAPER_JUDGEMENT_LABELS,
  PAPER_OPTION_LABELS,
  matchingPoolKey,
  paperQuestionTypeLabel,
} from '../../constants/papers'
import { countEnglishWords, PRACTICE_SPEAKING_PART_LABELS } from '../../constants/practice'
import { writingReviewDetailPath } from '../../constants/routes'
import { WRITING_REVIEW_TEXT } from '../../constants/writing'

interface PromptToken {
  kind: 'text' | 'blank'
  text?: string
  index?: number
}

const props = withDefaults(
  defineProps<{
    question: PaperSessionQuestion
    answer: string | string[] | undefined
    marked?: boolean
    disabled?: boolean
    isCurrent?: boolean
  }>(),
  {
    marked: false,
    disabled: false,
    isCurrent: false,
  },
)

const emit = defineEmits<{
  change: [questionNumber: number, value: string | string[]]
  toggleMark: [questionNumber: number]
}>()

const content = computed(() => props.question.content)
const options = computed<string[]>(() => content.value.options ?? [])
const pool = computed<string[]>(() => content.value.pool ?? [])
const bulletPoints = computed<string[]>(() => content.value.bulletPoints ?? [])
const singleValue = computed(() => (typeof props.answer === 'string' ? props.answer : ''))
const multipleValue = computed<string[]>(() => (Array.isArray(props.answer) ? props.answer : []))

const maxChoices = computed<number>(() => {
  const configured = content.value.maxChoices
  return typeof configured === 'number' && Number.isInteger(configured) && configured > 0
    ? configured
    : 2
})

const maxWords = computed<number | null>(() => {
  const configured = content.value.maxWords
  return typeof configured === 'number' && Number.isInteger(configured) && configured > 0
    ? configured
    : null
})

const minWords = computed<number | null>(() => {
  const configured = content.value.minWords
  return typeof configured === 'number' && Number.isInteger(configured) && configured > 0
    ? configured
    : null
})

const essayWordCount = computed(() => countEnglishWords(singleValue.value))

const MIN_REVIEW_WORDS = WRITING_REVIEW_TEXT.minimumEssayWords
const isSubmittingReview = ref(false)
const submittedReviewId = ref('')
const reviewError = ref('')

const essayTaskType = computed<WritingTaskType>(() => {
  const min = minWords.value
  if (min === null) return 'TASK2'
  return min >= 250 ? 'TASK2' : 'TASK1'
})

const canSubmitReview = computed(
  () => !props.disabled && essayWordCount.value >= MIN_REVIEW_WORDS && !isSubmittingReview.value,
)

async function submitEssayReview(): Promise<void> {
  if (!canSubmitReview.value) return
  isSubmittingReview.value = true
  reviewError.value = ''
  submittedReviewId.value = ''
  try {
    const result = await submitReview({
      taskType: essayTaskType.value,
      promptText: content.value.prompt ?? '',
      essayText: singleValue.value.trim(),
    })
    submittedReviewId.value = result.reviewId
  } catch (error) {
    reviewError.value =
      error instanceof ApiClientError
        ? error.message
        : formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
  } finally {
    isSubmittingReview.value = false
  }
}

const blankCount = computed<number>(() => {
  const configured = content.value.blankCount
  const raw =
    typeof configured === 'number' && Number.isInteger(configured) && configured > 0
      ? configured
      : 1
  return Math.min(20, raw)
})

const blankValues = computed<string[]>(() =>
  Array.from({ length: blankCount.value }, (_, index) => multipleValue.value[index] ?? ''),
)

const promptTokens = computed<PromptToken[]>(() => {
  const prompt = content.value.prompt ?? ''
  const pattern = /\{\{(\d+)\}\}/g
  const tokens: PromptToken[] = []
  let cursor = 0
  let hasPlaceholder = false
  let match = pattern.exec(prompt)
  while (match !== null) {
    hasPlaceholder = true
    if (match.index > cursor) {
      tokens.push({ kind: 'text', text: prompt.slice(cursor, match.index) })
    }
    const rawIndex = Number(match[1]) - 1
    if (Number.isInteger(rawIndex) && rawIndex >= 0 && rawIndex < blankCount.value) {
      tokens.push({ kind: 'blank', index: rawIndex })
    } else {
      tokens.push({ kind: 'text', text: match[0] })
    }
    cursor = match.index + match[0].length
    match = pattern.exec(prompt)
  }
  if (!hasPlaceholder) return []
  if (cursor < prompt.length) tokens.push({ kind: 'text', text: prompt.slice(cursor) })
  return tokens
})

const usedPlaceholderIndexes = computed<Set<number>>(() => {
  const set = new Set<number>()
  for (const token of promptTokens.value) {
    if (token.kind === 'blank' && typeof token.index === 'number') set.add(token.index)
  }
  return set
})

const missingBlankIndexes = computed<number[]>(() => {
  const result: number[] = []
  for (let index = 0; index < blankCount.value; index += 1) {
    if (!usedPlaceholderIndexes.value.has(index)) result.push(index)
  }
  return result
})

const PREFIXED_OPTION_LABEL_PATTERN = /^[A-Za-zⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩivx]{1,4}\s*\./

function optionLabel(index: number): string {
  return PAPER_OPTION_LABELS[index] ?? String.fromCharCode(65 + index)
}

function hasPrefixedOptionLabel(text: string): boolean {
  return PREFIXED_OPTION_LABEL_PATTERN.test(text.trim())
}

function isSingleSelected(index: number): boolean {
  const label = optionLabel(index)
  const text = options.value[index] ?? ''
  return singleValue.value === label || (text !== '' && singleValue.value === text)
}

/**
 * 题干与选项都可以划词高亮/记笔记，所以点在“刚划出来的文字”或已有高亮上时不要顺带改答案。
 */
function selectionBlocksClick(event: MouseEvent): boolean {
  const target = event.target
  if (target instanceof Element && target.closest('[data-highlight-id]')) return true
  const selection = window.getSelection()
  if (!selection || selection.isCollapsed || selection.rangeCount === 0) return false
  if (selection.toString().trim().length < 2) return false
  const host = event.currentTarget
  if (!(host instanceof Element)) return false
  const node = selection.getRangeAt(0).commonAncestorContainer
  const anchor = node.nodeType === Node.ELEMENT_NODE ? (node as Element) : node.parentElement
  return anchor !== null && host.contains(anchor)
}

function selectSingle(event: MouseEvent, questionNumber: number, index: number): void {
  if (props.disabled || selectionBlocksClick(event)) return
  emit('change', questionNumber, optionLabel(index))
}

function isMultiSelected(index: number): boolean {
  const label = optionLabel(index)
  const text = options.value[index] ?? ''
  const values = multipleValue.value
  return values.includes(label) || (text !== '' && values.includes(text))
}

function isMultiDisabled(index: number): boolean {
  if (props.disabled) return true
  if (isMultiSelected(index)) return false
  return multipleValue.value.length >= maxChoices.value
}

function toggleMulti(event: MouseEvent, questionNumber: number, index: number): void {
  if (isMultiDisabled(index) || selectionBlocksClick(event)) return
  const label = optionLabel(index)
  const current = multipleValue.value
  const next = current.includes(label)
    ? current.filter((entry) => entry !== label)
    : [...current, label]
  emit('change', questionNumber, next)
}

function selectJudgement(event: MouseEvent, questionNumber: number, value: string): void {
  if (props.disabled || selectionBlocksClick(event)) return
  emit('change', questionNumber, value)
}

function isMatchingSelected(entry: string): boolean {
  const key = matchingPoolKey(entry)
  return key !== '' && singleValue.value.trim().toLowerCase() === key
}

function selectMatching(event: MouseEvent, questionNumber: number, entry: string): void {
  if (props.disabled || selectionBlocksClick(event)) return
  const key = matchingPoolKey(entry)
  if (!key) return
  emit('change', questionNumber, key)
}

function updateBlank(questionNumber: number, index: number, value: string): void {
  if (props.disabled) return
  const next = [...blankValues.value]
  next[index] = value
  emit('change', questionNumber, next)
}

function updateFreeText(questionNumber: number, value: string): void {
  if (props.disabled) return
  emit('change', questionNumber, value)
}

function onBlankInput(questionNumber: number, index: number, event: Event): void {
  updateBlank(questionNumber, index, (event.target as HTMLInputElement).value)
}

/** 填空宽度按已写答案长度估算，限制在 8–18ch，避免空格子太窄或撑破整行。 */
function blankInputWidth(value: string | undefined): number {
  const length = (value ?? '').trim().length
  return Math.min(18, Math.max(8, length + 2))
}

function onFreeTextInput(questionNumber: number, event: Event): void {
  const target = event.target as HTMLInputElement | HTMLTextAreaElement
  updateFreeText(questionNumber, target.value)
}

function toggleMark(questionNumber: number): void {
  emit('toggleMark', questionNumber)
}

function judgementLabel(value: string): string {
  return PAPER_JUDGEMENT_LABELS[value] ?? value
}

function speakingPartLabel(part: string | null | undefined): string {
  if (!part) return ''
  return PRACTICE_SPEAKING_PART_LABELS[part] ?? part
}
</script>

<template>
  <article
    :id="`exam-q-${question.number}`"
    class="exam-question"
    :class="{ 'exam-question--current': isCurrent }"
    data-testid="exam-question"
    :data-question-number="question.number"
  >
    <header class="exam-question__meta">
      <span class="exam-question__number">{{ question.number }}</span>
      <span class="exam-question__type">{{ paperQuestionTypeLabel(question.type) }}</span>
      <button
        type="button"
        class="exam-question__mark"
        :class="{ 'exam-question__mark--active': marked }"
        :disabled="disabled"
        data-testid="mark-review-button"
        @click="toggleMark(question.number)"
      >
        {{ marked ? PAPER_EXAM_TEXT.markedReview : PAPER_EXAM_TEXT.markReview }}
      </button>
    </header>

    <template v-if="question.type === 'COMPLETION' && promptTokens.length > 0">
      <p class="exam-question__prompt exam-question__prompt--inline" data-highlight-scope>
        <template v-for="(token, tokenIndex) in promptTokens" :key="tokenIndex">
          <template v-if="token.kind === 'text'">{{ token.text }}</template>
          <span v-else class="exam-inline-blank">
            <span v-if="blankCount > 1" class="exam-inline-blank__no">
              {{ (token.index ?? 0) + 1 }}
            </span>
            <input
              class="exam-blank-input"
              type="text"
              :value="blankValues[token.index ?? 0]"
              :style="{ width: `${blankInputWidth(blankValues[token.index ?? 0])}ch` }"
              :disabled="disabled"
              :aria-label="`第 ${question.number} 题第 ${(token.index ?? 0) + 1} 空`"
              :data-testid="`exam-blank-${token.index ?? 0}`"
              @input="onBlankInput(question.number, token.index ?? 0, $event)"
            />
          </span>
        </template>
      </p>
    </template>
    <p v-else class="exam-question__prompt" data-highlight-scope>{{ content.prompt }}</p>

    <div v-if="question.type === 'SINGLE_CHOICE'" class="exam-options">
      <button
        v-for="(option, index) in options"
        :key="index"
        type="button"
        class="exam-option"
        :class="{ 'exam-option--selected': isSingleSelected(index) }"
        :disabled="disabled"
        :aria-pressed="isSingleSelected(index)"
        data-testid="exam-option"
        @click="selectSingle($event, question.number, index)"
      >
        <span class="exam-option__badge">{{ optionLabel(index) }}</span>
        <span class="exam-option__text" data-highlight-scope>{{ option }}</span>
      </button>
    </div>

    <div v-else-if="question.type === 'MULTIPLE_ANSWER'" class="exam-options">
      <p class="exam-question__hint">最多选择 {{ maxChoices }} 项</p>
      <button
        v-for="(option, index) in options"
        :key="index"
        type="button"
        class="exam-option exam-option--multi"
        :class="{ 'exam-option--selected': isMultiSelected(index) }"
        :disabled="isMultiDisabled(index)"
        role="checkbox"
        :aria-checked="isMultiSelected(index)"
        data-testid="exam-option"
        @click="toggleMulti($event, question.number, index)"
      >
        <span class="exam-option__badge">
          {{ isMultiSelected(index) ? '✓' : optionLabel(index) }}
        </span>
        <span class="exam-option__text" data-highlight-scope>{{ option }}</span>
      </button>
    </div>

    <div
      v-else-if="question.type === 'TRUE_FALSE_NOT_GIVEN'"
      class="exam-judgements"
      data-testid="exam-judgement-group"
    >
      <button
        v-for="value in ['TRUE', 'FALSE', 'NOT GIVEN']"
        :key="value"
        type="button"
        class="exam-judgement"
        :class="{ 'exam-judgement--selected': singleValue === value }"
        :disabled="disabled"
        :aria-pressed="singleValue === value"
        data-testid="exam-judgement-option"
        @click="selectJudgement($event, question.number, value)"
      >
        <strong>{{ value }}</strong>
        <span>{{ judgementLabel(value) }}</span>
      </button>
    </div>

    <div
      v-else-if="question.type === 'YES_NO_NOT_GIVEN'"
      class="exam-judgements"
      data-testid="exam-judgement-group"
    >
      <button
        v-for="value in ['YES', 'NO', 'NOT GIVEN']"
        :key="value"
        type="button"
        class="exam-judgement"
        :class="{ 'exam-judgement--selected': singleValue === value }"
        :disabled="disabled"
        :aria-pressed="singleValue === value"
        data-testid="exam-judgement-option"
        @click="selectJudgement($event, question.number, value)"
      >
        <strong>{{ value }}</strong>
        <span>{{ judgementLabel(value) }}</span>
      </button>
    </div>

    <div v-else-if="question.type === 'MATCHING'" class="exam-options" data-testid="exam-matching">
      <button
        v-for="(entry, index) in pool"
        :key="index"
        type="button"
        class="exam-option exam-option--matching"
        :class="{ 'exam-option--selected': isMatchingSelected(entry) }"
        :disabled="disabled"
        :aria-pressed="isMatchingSelected(entry)"
        data-testid="exam-option"
        @click="selectMatching($event, question.number, entry)"
      >
        <span v-if="!hasPrefixedOptionLabel(entry)" class="exam-option__badge">
          {{ matchingPoolKey(entry).toUpperCase() }}
        </span>
        <span class="exam-option__text" data-highlight-scope>{{ entry }}</span>
      </button>
      <p v-if="pool.length === 0" class="exam-question__hint">此题暂无匹配选项</p>
    </div>

    <div v-else-if="question.type === 'COMPLETION'" class="exam-completion">
      <p v-if="blankCount > 1 && promptTokens.length > 0" class="exam-question__hint">
        共 {{ blankCount }} 空，请按顺序作答
      </p>
      <div class="exam-blank-list">
        <label
          v-for="index in missingBlankIndexes"
          :key="index"
          class="exam-blank-row"
          :data-testid="`exam-blank-row-${index}`"
        >
          <span class="exam-blank-row__label">{{ index + 1 }}</span>
          <input
            class="exam-blank-input"
            type="text"
            :value="blankValues[index]"
            :disabled="disabled"
            :aria-label="`第 ${question.number} 题第 ${index + 1} 空`"
            :data-testid="`exam-blank-${index}`"
            @input="onBlankInput(question.number, index, $event)"
          />
        </label>
      </div>
    </div>

    <div v-else-if="question.type === 'SHORT_ANSWER'" class="exam-short-answer">
      <input
        class="exam-blank-input exam-blank-input--wide"
        type="text"
        :value="singleValue"
        :disabled="disabled"
        :aria-label="`第 ${question.number} 题答案`"
        placeholder="请输入答案"
        data-testid="exam-short-answer-input"
        @input="onFreeTextInput(question.number, $event)"
      />
      <p v-if="maxWords" class="exam-question__hint">
        {{ PAPER_EXAM_TEXT.maxWordsHint(maxWords) }}
      </p>
    </div>

    <div v-else-if="question.type === 'ESSAY'" class="exam-essay" data-testid="exam-essay">
      <textarea
        class="exam-essay__input"
        :value="singleValue"
        :disabled="disabled"
        :aria-label="`第 ${question.number} 题作文`"
        placeholder="在这里写你的作文，建议用英文分段书写"
        data-testid="exam-essay-input"
        @input="onFreeTextInput(question.number, $event)"
      />
      <div class="exam-essay__footer">
        <span data-testid="exam-essay-word-count">
          {{ PAPER_EXAM_TEXT.essayWordCount(essayWordCount) }}
        </span>
        <span v-if="minWords" data-testid="exam-essay-min-words">
          {{ PAPER_EXAM_TEXT.essayMinWords(minWords) }}
        </span>
      </div>
      <div class="exam-essay__review">
        <button
          type="button"
          class="exam-essay__review-button"
          :disabled="!canSubmitReview"
          data-testid="exam-essay-submit-review"
          @click="submitEssayReview"
        >
          {{ isSubmittingReview ? '正在提交…' : '提交批改' }}
        </button>
        <span
          v-if="essayWordCount < MIN_REVIEW_WORDS"
          class="exam-essay__review-hint"
          data-testid="exam-essay-review-hint"
        >
          写满 {{ MIN_REVIEW_WORDS }} 词后可提交批改
        </span>
        <div
          v-if="submittedReviewId"
          class="exam-essay__review-notice"
          role="status"
          data-testid="exam-essay-review-notice"
        >
          <span>已提交批改，可在写作批改里查看</span>
          <RouterLink
            class="exam-essay__review-link"
            :to="writingReviewDetailPath(submittedReviewId)"
            data-testid="exam-essay-review-link"
          >
            查看批改
          </RouterLink>
        </div>
        <p
          v-if="reviewError"
          class="exam-essay__review-error"
          role="alert"
          data-testid="exam-essay-review-error"
        >
          {{ reviewError }}
        </p>
      </div>
    </div>

    <div
      v-else-if="question.type === 'SPEAKING_PROMPT'"
      class="exam-speaking"
      data-testid="exam-speaking"
    >
      <div class="exam-speaking__card">
        <span v-if="content.part" class="exam-speaking__part">
          {{ speakingPartLabel(content.part) }}
        </span>
        <ul v-if="bulletPoints.length > 0" class="exam-speaking__points">
          <li v-for="(point, index) in bulletPoints" :key="index">{{ point }}</li>
        </ul>
      </div>
      <textarea
        class="exam-essay__input exam-speaking__notes"
        :value="singleValue"
        :disabled="disabled"
        :aria-label="`第 ${question.number} 题回答要点`"
        placeholder="写下你打算说的要点，方便自己复习"
        data-testid="exam-speaking-input"
        @input="onFreeTextInput(question.number, $event)"
      />
    </div>
  </article>
</template>

<style scoped>
.exam-question {
  display: grid;
  gap: 0.7rem;
  padding: 1rem 1.1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  scroll-margin-top: 7rem;
}

.exam-question--current {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 2px var(--color-primary-soft);
}

.exam-question__meta {
  display: flex;
  gap: 0.55rem;
  align-items: center;
}

.exam-question__number {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 1.65rem;
  height: 1.65rem;
  padding: 0 0.35rem;
  background: var(--color-primary);
  border-radius: 999px;
  color: #ffffff;
  font-size: 0.82rem;
  font-weight: 700;
}

.exam-question__type {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 600;
}

.exam-question__mark {
  margin-left: auto;
  padding: 0.22rem 0.55rem;
  background: transparent;
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-question__mark--active {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.exam-question__prompt {
  margin: 0;
  color: var(--color-text);
  font-size: calc(0.96rem * var(--exam-text-scale, 1));
  line-height: 1.75;
  white-space: pre-line;
  -webkit-user-select: text;
  user-select: text;
}

.exam-question__prompt--inline {
  white-space: pre-line;
}

.exam-question__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.exam-options {
  display: grid;
  gap: 0.5rem;
}

.exam-option {
  display: flex;
  gap: 0.65rem;
  align-items: center;
  width: 100%;
  padding: 0.7rem 0.8rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: calc(0.92rem * var(--exam-text-scale, 1));
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.exam-option:hover:not(:disabled) {
  background: var(--color-exam-hover);
  border-color: var(--color-primary);
}

.exam-option--selected {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.exam-option:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.exam-option__badge {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 1.6rem;
  height: 1.6rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.78rem;
  font-weight: 700;
}

.exam-option--selected .exam-option__badge {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.exam-option--matching .exam-option__badge {
  border-radius: var(--radius-sm);
}

.exam-option__text {
  line-height: 1.5;
  -webkit-user-select: text;
  user-select: text;
}

.exam-judgements {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.5rem;
}

.exam-judgement {
  display: grid;
  gap: 0.15rem;
  justify-items: center;
  padding: 0.65rem 0.4rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  cursor: pointer;
}

.exam-judgement strong {
  font-size: 0.88rem;
}

.exam-judgement span {
  color: var(--color-text-subtle);
  font-size: 0.74rem;
}

.exam-judgement--selected {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.exam-judgement--selected span {
  color: var(--color-primary-soft);
}

.exam-judgement:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.exam-inline-blank {
  display: inline-flex;
  gap: 0.2rem;
  align-items: center;
  margin: 0 0.15rem;
}

.exam-inline-blank__no {
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 700;
}

.exam-blank-input {
  min-width: 0;
  width: 8ch;
  padding: 0.35rem 0.45rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.9rem;
  text-align: center;
}

.exam-blank-input:focus {
  border-color: var(--color-primary);
  outline: none;
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.exam-blank-input--wide {
  width: 100%;
  padding: 0.6rem 0.75rem;
  text-align: left;
}

.exam-blank-list {
  display: grid;
  gap: 0.5rem;
}

.exam-blank-row {
  display: flex;
  gap: 0.5rem;
  align-items: center;
}

.exam-blank-row .exam-blank-input {
  flex: 1 1 auto;
  width: auto;
  text-align: left;
}

.exam-blank-row__label {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 1.4rem;
  height: 1.4rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-subtle);
  font-size: 0.76rem;
  font-weight: 700;
}

.exam-short-answer {
  display: grid;
  gap: 0.4rem;
}

.exam-essay {
  display: grid;
  gap: 0.45rem;
}

.exam-essay__input {
  width: 100%;
  min-height: 340px;
  padding: 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.95rem;
  line-height: 1.75;
  resize: vertical;
}

.exam-essay__input:focus {
  border-color: var(--color-primary);
  outline: none;
  box-shadow: 0 0 0 3px var(--color-primary-soft);
}

.exam-essay__footer {
  display: flex;
  gap: 0.75rem;
  justify-content: space-between;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.exam-essay__review {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem 0.85rem;
  align-items: center;
}

.exam-essay__review-button {
  padding: 0.45rem 0.95rem;
  color: #ffffff;
  background: var(--color-primary);
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.exam-essay__review-button:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}

.exam-essay__review-button:not(:disabled):hover {
  background: var(--color-primary-hover);
}

.exam-essay__review-hint {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.exam-essay__review-notice {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
  width: 100%;
  padding: 0.55rem 0.8rem;
  color: var(--color-success);
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  font-size: 0.84rem;
  font-weight: 600;
}

.exam-essay__review-link {
  color: var(--color-primary);
  font-weight: 700;
  text-decoration: underline;
}

.exam-essay__review-error {
  width: 100%;
  margin: 0;
  color: var(--color-danger);
  font-size: 0.84rem;
}

.exam-speaking {
  display: grid;
  gap: 0.65rem;
}

.exam-speaking__card {
  display: grid;
  gap: 0.4rem;
  padding: 0.8rem 0.9rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.exam-speaking__part {
  color: var(--color-primary);
  font-size: 0.82rem;
  font-weight: 700;
}

.exam-speaking__points {
  display: grid;
  gap: 0.25rem;
  margin: 0;
  padding-left: 1.1rem;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.55;
}

.exam-speaking__notes {
  min-height: 180px;
}
</style>
