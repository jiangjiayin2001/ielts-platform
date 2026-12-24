<script setup lang="ts">
import { computed, nextTick, watch } from 'vue'

import type { PaperPart, PaperSessionData, PaperSessionQuestion } from '../../api/types'
import { PAPER_EXAM_TEXT, paperSkillLabel, paperQuestionTypeLabel } from '../../constants/papers'
import { PRACTICE_SPEAKING_PART_LABELS } from '../../constants/practice'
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
  }>(),
  { disabled: false },
)

const emit = defineEmits<{
  'answer-change': [questionNumber: number, value: string | string[]]
  'select-question': [questionNumber: number]
  'toggle-mark': [questionNumber: number]
}>()

const sortedParts = computed<PaperPart[]>(() =>
  [...(props.session.parts ?? [])].sort((a, b) => a.partOrder - b.partOrder),
)

const allQuestions = computed<PaperSessionQuestion[]>(() =>
  sortedParts.value.flatMap((part) =>
    [...(part.questions ?? [])].sort((a, b) => a.number - b.number),
  ),
)

const currentQuestion = computed<PaperSessionQuestion | null>(() => {
  return (
    allQuestions.value.find((question) => question.number === props.currentNumber) ??
    allQuestions.value[0] ??
    null
  )
})

const currentPart = computed<PaperPart | null>(() => {
  const number = currentQuestion.value?.number
  if (number === undefined) return sortedParts.value[0] ?? null
  return (
    sortedParts.value.find((part) =>
      (part.questions ?? []).some((question) => question.number === number),
    ) ??
    sortedParts.value[0] ??
    null
  )
})

const groupedParts = computed<GroupedPart[]>(() =>
  sortedParts.value.map((part) => {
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
  }),
)

const listeningAudioUrl = computed(() => currentPart.value?.audioUrl ?? '')
const readingParts = computed(() =>
  sortedParts.value.filter((part) => (part.passageText ?? '').trim() !== ''),
)

const writingQuestion = computed<PaperSessionQuestion | null>(() => {
  if (props.session.skill !== 'WRITING') return null
  return currentQuestion.value
})

const speakingQuestion = computed<PaperSessionQuestion | null>(() => {
  if (props.session.skill !== 'SPEAKING') return null
  return currentQuestion.value
})

const speakingPartLabel = computed(() => {
  const part = speakingQuestion.value?.content.part
  if (!part) return ''
  return PRACTICE_SPEAKING_PART_LABELS[part] ?? part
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

/** 题组说明与当前 Part 说明完全相同时不重复显示（材料区已展示 Part 说明）。 */
function visibleGroupInstructions(part: PaperPart, group: GroupedQuestions): string {
  const instructions = group.groupInstructions.trim()
  if (!instructions) return ''
  return instructions === (part.instructions ?? '').trim() ? '' : instructions
}

function partTitleFallback(question: PaperSessionQuestion | null): string {
  return question ? paperQuestionTypeLabel(question.type) : ''
}
</script>

<template>
  <div class="exam-runner" :class="{ 'exam-runner--disabled': disabled }">
    <aside class="exam-runner__material" aria-label="材料区" data-testid="exam-material">
      <template v-if="session.skill === 'READING'">
        <section v-if="readingParts.length === 0" class="exam-material__block">
          <h2 class="exam-material__title">{{ PAPER_EXAM_TEXT.passageTitle }}</h2>
          <p class="exam-material__hint">本部分暂无阅读原文</p>
        </section>
        <section
          v-for="part in readingParts"
          :key="part.id"
          class="exam-material__block"
          data-testid="exam-passage"
        >
          <h2 class="exam-material__title">{{ partHeading(part) }} · {{ part.title }}</h2>
          <p v-if="part.instructions" class="exam-material__instructions">
            {{ part.instructions }}
          </p>
          <p class="exam-material__passage">{{ part.passageText }}</p>
        </section>
      </template>

      <template v-else-if="session.skill === 'LISTENING'">
        <section v-if="currentPart" class="exam-material__block" data-testid="exam-listening">
          <p class="exam-material__eyebrow">{{ paperSkillLabel(session.skill) }}</p>
          <h2 class="exam-material__title">
            {{ partHeading(currentPart) }} · {{ currentPart.title }}
          </h2>
          <p v-if="currentPart.instructions" class="exam-material__instructions">
            {{ currentPart.instructions }}
          </p>
          <p v-if="listeningAudioUrl" class="exam-material__hint">
            {{ PAPER_EXAM_TEXT.timeSuffixHint }}：{{ PAPER_EXAM_TEXT.audioHint }}
          </p>
          <audio
            v-if="listeningAudioUrl"
            class="exam-material__audio"
            :src="listeningAudioUrl"
            controls
            data-testid="exam-audio"
          />
          <p v-else class="exam-material__hint">本部分暂无音频</p>
        </section>
      </template>

      <template v-else-if="session.skill === 'WRITING'">
        <section v-if="writingQuestion" class="exam-material__block" data-testid="exam-writing">
          <p class="exam-material__eyebrow">{{ PAPER_EXAM_TEXT.writingPromptTitle }}</p>
          <h2 class="exam-material__title">
            {{ currentPart ? partHeading(currentPart) : partTitleFallback(writingQuestion) }}
          </h2>
          <p class="exam-material__passage">{{ writingQuestion.content.prompt }}</p>
          <p
            v-if="writingQuestion.content.minWords"
            class="exam-material__hint"
            data-testid="exam-writing-min-words"
          >
            至少 {{ writingQuestion.content.minWords }} 词
          </p>
        </section>
      </template>

      <template v-else-if="session.skill === 'SPEAKING'">
        <section
          v-if="speakingQuestion"
          class="exam-material__block"
          data-testid="exam-speaking-material"
        >
          <p class="exam-material__eyebrow">{{ PAPER_EXAM_TEXT.speakingPromptTitle }}</p>
          <span v-if="speakingPartLabel" class="exam-speaking-part">
            {{ speakingPartLabel }}
          </span>
          <h2 class="exam-material__title">{{ paperQuestionTypeLabel(speakingQuestion.type) }}</h2>
          <p class="exam-material__passage">{{ speakingQuestion.content.prompt }}</p>
          <ul
            v-if="(speakingQuestion.content.bulletPoints ?? []).length > 0"
            class="exam-material__points"
          >
            <li v-for="(point, index) in speakingQuestion.content.bulletPoints" :key="index">
              {{ point }}
            </li>
          </ul>
        </section>
      </template>
    </aside>

    <section class="exam-runner__questions" aria-label="题目区" data-testid="exam-questions">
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
    </section>
  </div>
</template>

<style scoped>
.exam-runner {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.15fr);
  align-items: start;
  width: min(100%, 84rem);
  margin: 0 auto;
}

.exam-runner--disabled {
  pointer-events: none;
}

.exam-runner__material {
  position: sticky;
  top: calc(var(--app-shell-height) + 3.8rem);
  display: grid;
  gap: 1rem;
  max-height: calc(100vh - var(--app-shell-height) - 8rem);
  padding: 1.25rem clamp(1rem, 2.5vw, 1.75rem);
  overflow-y: auto;
  border-right: 1px solid var(--color-border);
}

.exam-runner__questions {
  display: grid;
  gap: 1.5rem;
  padding: 1.25rem clamp(1rem, 2.5vw, 1.75rem) 7rem;
}

.exam-material__block {
  display: grid;
  gap: 0.65rem;
  padding: 1rem 1.1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.exam-material__eyebrow {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.exam-material__title {
  margin: 0;
  font-size: 1rem;
}

.exam-material__instructions {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  line-height: 1.7;
  white-space: pre-line;
}

.exam-material__passage {
  margin: 0;
  color: var(--color-text);
  font-size: 0.96rem;
  line-height: 1.9;
  white-space: pre-line;
}

.exam-material__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.exam-material__audio {
  width: 100%;
}

.exam-material__points {
  display: grid;
  gap: 0.35rem;
  margin: 0;
  padding-left: 1.2rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.65;
}

.exam-speaking-part {
  justify-self: start;
  padding: 0.18rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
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
  font-size: 0.88rem;
  line-height: 1.65;
  white-space: pre-line;
}

.exam-group__shared {
  margin: 0;
  color: var(--color-text);
  font-size: 0.9rem;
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

@media (max-width: 1099px) {
  .exam-runner {
    grid-template-columns: minmax(0, 1fr);
  }

  .exam-runner__material {
    position: static;
    max-height: none;
    border-right: 0;
    border-bottom: 1px solid var(--color-border);
  }

  .exam-runner__questions {
    padding-top: 1rem;
  }
}
</style>
