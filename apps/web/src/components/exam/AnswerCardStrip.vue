<script setup lang="ts">
import { computed } from 'vue'

import type { PaperSessionQuestion } from '../../api/types'
import { PAPER_EXAM_TEXT } from '../../constants/papers'

const props = withDefaults(
  defineProps<{
    questions: PaperSessionQuestion[]
    answeredNumbers: number[]
    currentNumber: number
    markedNumbers: number[]
    disabled?: boolean
  }>(),
  { disabled: false },
)

const emit = defineEmits<{
  select: [questionNumber: number]
  'toggle-mark': [questionNumber: number]
}>()

const orderedQuestions = computed<PaperSessionQuestion[]>(() =>
  [...props.questions].sort((a, b) => a.number - b.number),
)

const answeredSet = computed(() => new Set(props.answeredNumbers))
const markedSet = computed(() => new Set(props.markedNumbers))

const currentIndex = computed(() =>
  orderedQuestions.value.findIndex((question) => question.number === props.currentNumber),
)

const currentMarked = computed(() => markedSet.value.has(props.currentNumber))

const prevTarget = computed<number | null>(() => {
  const index = currentIndex.value
  if (index <= 0) return null
  return orderedQuestions.value[index - 1]?.number ?? null
})

const nextTarget = computed<number | null>(() => {
  const index = currentIndex.value
  if (index < 0) return orderedQuestions.value[0]?.number ?? null
  if (index >= orderedQuestions.value.length - 1) return null
  return orderedQuestions.value[index + 1]?.number ?? null
})

function itemClass(questionNumber: number): Record<string, boolean> {
  return {
    'answer-strip__item--answered': answeredSet.value.has(questionNumber),
    'answer-strip__item--current': questionNumber === props.currentNumber,
    'answer-strip__item--marked': markedSet.value.has(questionNumber),
  }
}

function selectQuestion(questionNumber: number): void {
  if (props.disabled) return
  emit('select', questionNumber)
}

function goPrev(): void {
  if (props.disabled || prevTarget.value === null) return
  emit('select', prevTarget.value)
}

function goNext(): void {
  if (props.disabled || nextTarget.value === null) return
  emit('select', nextTarget.value)
}

function toggleReview(): void {
  if (props.disabled) return
  emit('toggle-mark', props.currentNumber)
}
</script>

<template>
  <nav class="answer-strip" aria-label="答题卡" data-testid="answer-card-strip">
    <label class="answer-strip__review">
      <input
        type="checkbox"
        class="answer-strip__review-box"
        :checked="currentMarked"
        :disabled="disabled"
        :aria-label="PAPER_EXAM_TEXT.reviewToggleLabel"
        data-testid="review-toggle"
        @change="toggleReview"
      />
      <span>{{ PAPER_EXAM_TEXT.reviewToggle }}</span>
    </label>

    <button
      type="button"
      class="answer-strip__arrow"
      :disabled="disabled || prevTarget === null"
      :aria-label="PAPER_EXAM_TEXT.prevQuestion"
      data-testid="answer-strip-prev"
      @click="goPrev"
    >
      ‹
    </button>

    <div class="answer-strip__scroll">
      <button
        v-for="question in orderedQuestions"
        :key="question.number"
        type="button"
        class="answer-strip__item"
        :class="itemClass(question.number)"
        :disabled="disabled"
        :aria-current="question.number === currentNumber ? 'true' : undefined"
        :aria-label="`第 ${question.number} 题`"
        :data-number="question.number"
        data-testid="answer-strip-item"
        @click="selectQuestion(question.number)"
      >
        {{ question.number }}
        <span v-if="markedSet.has(question.number)" class="answer-strip__mark" aria-hidden="true" />
      </button>
    </div>

    <button
      type="button"
      class="answer-strip__arrow"
      :disabled="disabled || nextTarget === null"
      :aria-label="PAPER_EXAM_TEXT.nextQuestion"
      data-testid="answer-strip-next"
      @click="goNext"
    >
      ›
    </button>
  </nav>
</template>

<style scoped>
.answer-strip {
  display: flex;
  gap: 0.45rem;
  align-items: center;
  min-width: 0;
  padding: 0.55rem 0.75rem;
  background: var(--color-surface);
  border-top: 1px solid var(--color-border);
}

.answer-strip__review {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 0.3rem;
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.78rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.answer-strip__review-box {
  width: 0.95rem;
  height: 0.95rem;
  accent-color: var(--color-primary);
  cursor: pointer;
}

.answer-strip__arrow {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 2rem;
  height: 2rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 1.1rem;
  cursor: pointer;
}

.answer-strip__arrow:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.answer-strip__scroll {
  display: flex;
  flex: 1 1 auto;
  gap: 0.35rem;
  align-items: center;
  min-width: 0;
  overflow-x: auto;
  padding: 0.15rem 0.1rem;
}

.answer-strip__item {
  position: relative;
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 2rem;
  height: 2rem;
  padding: 0;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.82rem;
  font-weight: 700;
  cursor: pointer;
}

.answer-strip__item--answered {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.answer-strip__item--current {
  border-color: var(--color-text);
  box-shadow: 0 0 0 2px var(--color-primary-soft);
}

.answer-strip__item--current.answer-strip__item--answered {
  border-color: var(--color-primary-hover);
}

.answer-strip__mark {
  position: absolute;
  top: -0.2rem;
  right: -0.2rem;
  width: 0.55rem;
  height: 0.55rem;
  background: var(--color-danger);
  border: 1px solid var(--color-surface);
  border-radius: 999px;
}

.answer-strip__item:disabled {
  cursor: not-allowed;
  opacity: 0.65;
}
</style>
