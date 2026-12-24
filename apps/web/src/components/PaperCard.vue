<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'

import type { PaperSkill, PaperSkillSummary, PaperSummary } from '../api/types'
import {
  PAPER_EXAM_TEXT,
  PAPER_SKILLS,
  examModuleLabel,
  formatDurationMinutes,
  paperSkillLabel,
} from '../constants/papers'
import { paperResultPath } from '../constants/routes'

const props = defineProps<{
  paper: PaperSummary
  activeSkill: PaperSkill | null
}>()

const emit = defineEmits<{
  open: [skill: PaperSkill]
}>()

const router = useRouter()
const orderedSkills = computed<PaperSkillSummary[]>(() => {
  const skills = props.paper.skills ?? []
  return [...skills].sort((a, b) => skillRank(a.skill) - skillRank(b.skill))
})

const visibleSkills = computed<PaperSkillSummary[]>(() => {
  const skills = orderedSkills.value
  if (!props.activeSkill) return skills
  return skills.filter((item) => item.skill === props.activeSkill)
})

const primarySkill = computed<PaperSkill | null>(
  () => visibleSkills.value[0]?.skill ?? props.paper.skills?.[0]?.skill ?? null,
)

const actionLabel = computed<string>(() => {
  const skill = primarySkill.value
  if (!skill) return PAPER_EXAM_TEXT.start
  try {
    if (window.localStorage.getItem(draftResultKey(props.paper.id, skill))) {
      return PAPER_EXAM_TEXT.review
    }
    if (window.localStorage.getItem(activeSessionKey(props.paper.id, skill))) {
      return PAPER_EXAM_TEXT.continue
    }
  } catch {
    // localStorage 不可用时按首次开始展示，不影响进入答题页。
  }
  return PAPER_EXAM_TEXT.start
})

const sourceText = computed(() => {
  const source = props.paper.sourceLabel?.trim()
  return source ? source : PAPER_EXAM_TEXT.unlabeledSource
})

function draftResultKey(paperId: string, skill: PaperSkill): string {
  return `paper-result:${paperId}:${skill}`
}

function activeSessionKey(paperId: string, skill: PaperSkill): string {
  return `paper-session:${paperId}:${skill}`
}

function skillRank(skill: PaperSkill): number {
  const index = PAPER_SKILLS.indexOf(skill)
  return index === -1 ? PAPER_SKILLS.length : index
}

type SkillActionKind = 'start' | 'continue' | 'result'

interface SkillAction {
  kind: SkillActionKind
  sessionId: string
}

function readSkillAction(skill: PaperSkill): SkillAction {
  try {
    const sessionId = window.localStorage.getItem(activeSessionKey(props.paper.id, skill))
    if (sessionId) return { kind: 'continue', sessionId }
    const resultSessionId = window.localStorage.getItem(draftResultKey(props.paper.id, skill))
    if (resultSessionId) return { kind: 'result', sessionId: resultSessionId }
  } catch {
    // localStorage 不可用时按首次开始展示，不影响进入答题页。
  }
  return { kind: 'start', sessionId: '' }
}

function skillActionLabel(skill: PaperSkill): string {
  const { kind } = readSkillAction(skill)
  const label = paperSkillLabel(skill)
  if (kind === 'continue') return `继续${label}`
  if (kind === 'result') return `查看${label}成绩`
  return `开始${label}`
}

function onSkillAction(skill: PaperSkill): void {
  const { kind, sessionId } = readSkillAction(skill)
  if (kind === 'result' && sessionId && sessionId !== '1') {
    void router.push({
      path: paperResultPath(props.paper.id, skill),
      query: { sessionId },
    })
    return
  }
  emit('open', skill)
}

function openPaper(): void {
  if (primarySkill.value) emit('open', primarySkill.value)
}
</script>

<template>
  <article class="paper-card" data-testid="paper-card" :data-paper-id="paper.id" @click="openPaper">
    <header class="paper-card__header">
      <h2 class="paper-card__title">{{ paper.title }}</h2>
      <span class="paper-card__module" data-testid="paper-module">
        {{ examModuleLabel(paper.module) }}
      </span>
    </header>

    <p class="paper-card__source" data-testid="paper-source">{{ sourceText }}</p>
    <p v-if="paper.description" class="paper-card__desc">{{ paper.description }}</p>

    <template v-if="activeSkill">
      <ul class="paper-card__skills">
        <li
          v-for="item in visibleSkills"
          :key="item.skill"
          class="paper-card__skill"
          data-testid="paper-skill-meta"
        >
          {{ paperSkillLabel(item.skill) }} · {{ item.questionCount }} 题 ·
          {{ formatDurationMinutes(item.durationSeconds) }} 分钟
        </li>
      </ul>

      <div class="paper-card__footer">
        <button
          type="button"
          class="paper-card__action"
          data-testid="paper-card-action"
          :disabled="!primarySkill"
          @click.stop="openPaper"
        >
          {{ actionLabel }}
        </button>
      </div>
    </template>

    <ul v-else class="paper-card__skill-rows" data-testid="paper-skill-rows">
      <li
        v-for="item in orderedSkills"
        :key="item.skill"
        class="paper-card__skill-row"
        data-testid="paper-skill-row"
        :data-skill="item.skill"
      >
        <span class="paper-card__skill-name">{{ paperSkillLabel(item.skill) }}</span>
        <span class="paper-card__skill-meta" data-testid="paper-skill-meta">
          {{ item.questionCount }} 题 · {{ formatDurationMinutes(item.durationSeconds) }} 分钟
        </span>
        <button
          type="button"
          class="paper-card__skill-action"
          :data-testid="`paper-skill-action-${item.skill}`"
          @click.stop="onSkillAction(item.skill)"
        >
          {{ skillActionLabel(item.skill) }}
        </button>
      </li>
    </ul>
  </article>
</template>

<style scoped>
.paper-card {
  display: grid;
  gap: 0.6rem;
  padding: 1.2rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease,
    transform 0.15s ease;
}

.paper-card:hover {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
  transform: translateY(-1px);
}

.paper-card__header {
  display: flex;
  gap: 0.75rem;
  align-items: flex-start;
  justify-content: space-between;
}

.paper-card__title {
  margin: 0;
  font-size: 1.05rem;
  line-height: 1.4;
}

.paper-card__module {
  flex: 0 0 auto;
  padding: 0.15rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
}

.paper-card__source {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.paper-card__desc {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  line-height: 1.55;
}

.paper-card__skills {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.paper-card__skill {
  padding: 0.2rem 0.55rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.84rem;
}

.paper-card__skill-rows {
  display: grid;
  gap: 0.5rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.paper-card__skill-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem 0.65rem;
  align-items: center;
  min-width: 0;
  padding: 0.6rem 0.7rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.paper-card__skill-name {
  color: var(--color-text);
  font-size: 0.92rem;
  font-weight: 700;
}

.paper-card__skill-meta {
  color: var(--color-text-muted);
  font-size: 0.84rem;
}

.paper-card__skill-action {
  margin-left: auto;
  min-height: 44px;
  padding: 0.5rem 1rem;
  background: var(--color-primary);
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: #ffffff;
  font-size: 0.88rem;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}

.paper-card__skill-action:hover {
  background: var(--color-primary-hover);
}

.paper-card__footer {
  display: flex;
  justify-content: flex-end;
}

.paper-card__action {
  min-height: 44px;
  padding: 0.55rem 1.15rem;
  background: var(--color-primary);
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: #ffffff;
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.paper-card__action:hover:not(:disabled) {
  background: var(--color-primary-hover);
}

.paper-card__action:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
