<script setup lang="ts">
import { computed, nextTick, watch } from 'vue'

import type { PaperPart, PaperSessionData, PaperSessionQuestion } from '../../api/types'
import QuestionBlock from './QuestionBlock.vue'

interface GroupedQuestions {
  key: string
  groupTitle: string
  groupInstructions: string
  sharedText: string
  pool: string[]
  imageUrl: string
  questions: PaperSessionQuestion[]
}

interface GroupedPart {
  part: PaperPart
  groups: GroupedQuestions[]
}

const props = withDefaults(
  defineProps<{
    session: PaperSessionData
    answers: Record<number, string | string[]>
    currentNumber: number
    markedNumbers: number[]
    disabled?: boolean
    onlyPartId?: string
  }>(),
  { disabled: false, onlyPartId: '' },
)

const emit = defineEmits<{
  'answer-change': [questionNumber: number, value: string | string[]]
  'select-question': [questionNumber: number]
  'toggle-mark': [questionNumber: number]
}>()

const sortedParts = computed<PaperPart[]>(() =>
  [...(props.session.parts ?? [])].sort((a, b) => a.partOrder - b.partOrder),
)

const groupedParts = computed<GroupedPart[]>(() => {
  const parts = props.onlyPartId
    ? sortedParts.value.filter((part) => part.id === props.onlyPartId)
    : sortedParts.value
  return parts.map((part) => {
    const groups: GroupedQuestions[] = []
    const byKey = new Map<string, GroupedQuestions>()
    const sortedQuestions = [...(part.questions ?? [])].sort((a, b) => a.number - b.number)
    for (const question of sortedQuestions) {
      const content = question.content
      const groupKey = content.groupKey?.trim()
      const key = groupKey ? `g:${groupKey}` : `q:${question.id}`
      let group = byKey.get(key)
      if (!group) {
        group = {
          key,
          groupTitle: '',
          groupInstructions: '',
          sharedText: '',
          pool: [],
          imageUrl: '',
          questions: [],
        }
        byKey.set(key, group)
        groups.push(group)
      }
      if (!group.groupTitle && content.groupTitle) group.groupTitle = content.groupTitle
      if (!group.groupInstructions && content.groupInstructions) {
        group.groupInstructions = content.groupInstructions
      }
      if (!group.sharedText && content.sharedText) group.sharedText = content.sharedText
      if (group.pool.length === 0 && (content.pool?.length ?? 0) > 0) {
        group.pool = content.pool ?? []
      }
      if (!group.imageUrl && content.imageUrl) group.imageUrl = content.imageUrl
      group.questions.push(question)
    }
    return { part, groups }
  })
})

watch(
  () => props.currentNumber,
  async (number) => {
    await nextTick()
    const element = document.getElementById(`exam-q-${number}`)
    element?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
  },
)

function answerFor(questionNumber: number): string | string[] | undefined {
  return props.answers[questionNumber]
}

function onAnswerChange(questionNumber: number, value: string | string[]): void {
  emit('answer-change', questionNumber, value)
}

function toggleMark(questionNumber: number): void {
  emit('toggle-mark', questionNumber)
}

function partHeading(part: PaperPart): string {
  const label = part.partLabel?.trim()
  return label ? label : `Part ${part.partOrder}`
}

function visibleGroupInstructions(part: PaperPart, group: GroupedQuestions): string {
  const instructions = group.groupInstructions.trim()
  if (!instructions) return ''
  return instructions === (part.instructions ?? '').trim() ? '' : instructions
}
</script>

<template>
  <div
    class="exam-runner"
    :class="{ 'exam-runner--disabled': disabled }"
    data-testid="exam-questions"
  >
    <section
      v-for="groupedPart in groupedParts"
      :key="groupedPart.part.id"
      class="exam-part"
      :data-part-id="groupedPart.part.id"
    >
      <header class="exam-part__header">
        <p class="exam-part__label">{{ partHeading(groupedPart.part) }}</p>
        <h2 class="exam-part__title">{{ groupedPart.part.title }}</h2>
      </header>

      <section
        v-for="group in groupedPart.groups"
        :key="group.key"
        class="exam-group"
        data-testid="exam-group"
        :data-group-key="group.key"
      >
        <header
          v-if="
            group.groupTitle ||
            visibleGroupInstructions(groupedPart.part, group) ||
            group.sharedText ||
            group.pool.length > 0 ||
            group.imageUrl
          "
          class="exam-group__header"
          data-testid="exam-group-header"
          data-highlight-scope
        >
          <img
            v-if="group.imageUrl"
            class="exam-group__image"
            :src="group.imageUrl"
            :alt="group.groupTitle || '题目配图'"
          />
          <h3 v-if="group.groupTitle" class="exam-group__title">{{ group.groupTitle }}</h3>
          <p
            v-if="visibleGroupInstructions(groupedPart.part, group)"
            class="exam-group__instructions"
          >
            {{ visibleGroupInstructions(groupedPart.part, group) }}
          </p>
          <p v-if="group.sharedText" class="exam-group__shared">{{ group.sharedText }}</p>
          <ol v-if="group.pool.length > 0" class="exam-group__pool" data-testid="exam-group-pool">
            <li v-for="(entry, index) in group.pool" :key="index">{{ entry }}</li>
          </ol>
        </header>

        <div class="exam-group__questions">
          <QuestionBlock
            v-for="question in group.questions"
            :key="question.id"
            :question="question"
            :answer="answerFor(question.number)"
            :marked="markedNumbers.includes(question.number)"
            :disabled="disabled"
            :is-current="question.number === currentNumber"
            @change="onAnswerChange"
            @toggle-mark="toggleMark"
          />
        </div>
      </section>
    </section>
  </div>
</template>

<style scoped>
.exam-runner {
  display: grid;
  gap: 1.25rem;
  min-width: 0;
  padding: 1rem clamp(0.85rem, 2vw, 1.5rem) 2rem;
}

.exam-runner--disabled {
  pointer-events: none;
}

.exam-part {
  display: grid;
  gap: 1rem;
}

.exam-part__header {
  display: grid;
  gap: 0.25rem;
  padding-bottom: 0.65rem;
  border-bottom: 1px solid var(--color-border);
}

.exam-part__label {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.8rem;
  font-weight: 700;
}

.exam-part__title {
  margin: 0;
  font-size: 1.08rem;
}

.exam-group {
  display: grid;
  gap: 0.75rem;
}

.exam-group__header {
  display: grid;
  gap: 0.5rem;
  padding: 0.9rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.exam-group__image {
  max-width: 100%;
  height: auto;
  border-radius: var(--radius-sm);
}

.exam-group__title {
  margin: 0;
  font-size: 0.98rem;
}

.exam-group__instructions {
  margin: 0;
  color: var(--color-text-muted);
  font-size: calc(0.88rem * var(--exam-text-scale, 1));
  line-height: 1.65;
  white-space: pre-line;
}

.exam-group__shared {
  margin: 0;
  color: var(--color-text);
  font-size: calc(0.9rem * var(--exam-text-scale, 1));
  line-height: 1.75;
  white-space: pre-line;
}

.exam-group__pool {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.35rem 1rem;
  margin: 0;
  padding-left: 1.3rem;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.55;
}

.exam-group__questions {
  display: grid;
  gap: 0.9rem;
}

@media (max-width: 599px) {
  .exam-group__pool {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
