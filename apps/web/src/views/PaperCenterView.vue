<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { listPapers } from '../api/papers'
import { practiceApi, type QuestionSetSummary } from '../api/practice'
import type { PaperSkill, PaperSummary } from '../api/types'
import AppButton from '../components/AppButton.vue'
import PaperCard from '../components/PaperCard.vue'
import { PAPER_EXAM_TEXT, PAPER_SKILLS, paperSkillLabel } from '../constants/papers'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import { ROUTES, paperExamPath } from '../constants/routes'
import { useAuthStore } from '../stores/auth'

type SkillFilter = 'ALL' | PaperSkill

const auth = useAuthStore()
const router = useRouter()

const activeSkill = ref<SkillFilter>('ALL')
const papers = ref<PaperSummary[]>([])
const isLoading = ref(false)
const loadError = ref('')

const setsOpen = ref(false)
const setsLoaded = ref(false)
const setsLoading = ref(false)
const setsError = ref('')
const questionSets = ref<QuestionSetSummary[]>([])

const skillFilters = computed(() => [
  { value: 'ALL' as const, label: PAPER_EXAM_TEXT.allSkills },
  ...PAPER_SKILLS.map((skill) => ({ value: skill, label: paperSkillLabel(skill) })),
])

const filteredPapers = computed<PaperSummary[]>(() => {
  const skill = activeSkill.value
  if (skill === 'ALL') return papers.value
  return papers.value.filter((paper) =>
    (paper.skills ?? []).some((summary) => summary.skill === skill),
  )
})

const cardSkill = computed<PaperSkill | null>(() =>
  activeSkill.value === 'ALL' ? null : activeSkill.value,
)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

async function loadPapers(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    papers.value = await listPapers()
  } catch (error) {
    papers.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    isLoading.value = false
  }
}

async function loadQuestionSets(): Promise<void> {
  if (setsLoading.value) return
  setsLoading.value = true
  setsError.value = ''
  try {
    questionSets.value = await practiceApi.listQuestionSets()
    setsLoaded.value = true
  } catch (error) {
    setsError.value = toErrorMessage(error)
  } finally {
    setsLoading.value = false
  }
}

function toggleSingleSets(): void {
  setsOpen.value = !setsOpen.value
  if (setsOpen.value && !setsLoaded.value) void loadQuestionSets()
}

function selectSkill(value: SkillFilter): void {
  activeSkill.value = value
}

function openPaper(paper: PaperSummary, skill: PaperSkill): void {
  void router.push(paperExamPath(paper.id, skill))
}

function setMeta(set: QuestionSetSummary): string {
  return `${paperSkillLabel(set.skill)} · ${set.questionCount} 题 · 难度 ${set.level}`
}

function setLink(set: QuestionSetSummary) {
  return { path: ROUTES.STUDENT_PRACTICE_SETS, query: { set: set.id } }
}

onMounted(() => {
  void loadPapers()
})
</script>

<template>
  <main class="paper-center">
    <header class="paper-center__header">
      <p class="auth-eyebrow">岸上雅思 · 全真模考</p>
      <h1 class="auth-title" data-testid="paper-center-title">{{ PAPER_EXAM_TEXT.centerTitle }}</h1>
      <p class="paper-center__subtitle">{{ PAPER_EXAM_TEXT.centerSubtitle }}</p>
    </header>

    <div class="skill-pills" role="tablist" aria-label="按技能筛选整卷" data-testid="skill-pills">
      <button
        v-for="item in skillFilters"
        :key="item.value"
        type="button"
        role="tab"
        class="skill-pill"
        :class="{ 'skill-pill--active': activeSkill === item.value }"
        :aria-selected="activeSkill === item.value"
        :data-testid="`skill-pill-${item.value}`"
        @click="selectSkill(item.value)"
      >
        {{ item.label }}
      </button>
    </div>

    <section aria-label="整卷列表" class="paper-center__body">
      <p v-if="isLoading" class="paper-center__hint" role="status" data-testid="paper-loading">
        {{ PAPER_EXAM_TEXT.listLoading }}
      </p>

      <div v-else-if="loadError" class="paper-center__error" role="alert" data-testid="paper-error">
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="paper-center__retry"
          data-testid="paper-retry"
          @click="loadPapers"
        >
          {{ PAPER_EXAM_TEXT.retry }}
        </AppButton>
      </div>

      <div
        v-else-if="filteredPapers.length === 0"
        class="paper-center__empty"
        data-testid="paper-empty"
      >
        <p class="paper-center__empty-title">{{ PAPER_EXAM_TEXT.emptyPrefix }}</p>
        <RouterLink v-if="auth.isAdmin" class="paper-center__empty-link" :to="ROUTES.ADMIN_PAPERS">
          {{ PAPER_EXAM_TEXT.adminEmptyHint }}
        </RouterLink>
        <p v-else class="paper-center__hint">{{ PAPER_EXAM_TEXT.studentEmptyHint }}</p>
      </div>

      <div v-else class="paper-grid" data-testid="paper-grid">
        <PaperCard
          v-for="paper in filteredPapers"
          :key="paper.id"
          :paper="paper"
          :active-skill="cardSkill"
          @open="(skill) => openPaper(paper, skill)"
        />
      </div>
    </section>

    <section class="single-sets" aria-label="单组练习">
      <button
        type="button"
        class="single-sets__toggle"
        :aria-expanded="setsOpen"
        data-testid="single-sets-toggle"
        @click="toggleSingleSets"
      >
        <span>{{ PAPER_EXAM_TEXT.singleSetsTitle }}</span>
        <span class="single-sets__caret" aria-hidden="true">{{ setsOpen ? '▾' : '▸' }}</span>
      </button>
      <p class="single-sets__hint">{{ PAPER_EXAM_TEXT.singleSetsHint }}</p>

      <div v-if="setsOpen" class="single-sets__panel" data-testid="single-sets-panel">
        <p v-if="setsLoading" class="paper-center__hint" role="status">加载中…</p>
        <div v-else-if="setsError" class="paper-center__error" role="alert">
          <span>{{ setsError }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="paper-center__retry"
            @click="loadQuestionSets"
          >
            {{ PAPER_EXAM_TEXT.retry }}
          </AppButton>
        </div>
        <p v-else-if="questionSets.length === 0" class="paper-center__hint">
          暂无单组练习，请稍后再来
        </p>
        <ul v-else class="single-sets__list" data-testid="single-sets-list">
          <li
            v-for="set in questionSets"
            :key="set.id"
            class="single-sets__item"
            data-testid="single-set-item"
          >
            <div>
              <strong>{{ set.title }}</strong>
              <p class="single-sets__meta">{{ setMeta(set) }}</p>
            </div>
            <RouterLink
              v-if="set.questionCount > 0"
              class="single-sets__link"
              :to="setLink(set)"
              :aria-label="`开始单组练习：${set.title}`"
            >
              开始
            </RouterLink>
            <span v-else class="single-sets__disabled">暂无题目</span>
          </li>
        </ul>
      </div>
    </section>
  </main>
</template>

<style scoped>
.paper-center {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 68rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.paper-center__header {
  display: grid;
  gap: 0.35rem;
}

.paper-center__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.95rem;
}

.skill-pills {
  display: flex;
  gap: 0.5rem;
  overflow-x: auto;
  padding-bottom: 0.25rem;
  scrollbar-width: thin;
}

.skill-pill {
  flex: 0 0 auto;
  padding: 0.5rem 1.1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    border-color 0.15s ease;
}

.skill-pill:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.skill-pill--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.skill-pill--active:hover {
  color: #ffffff;
}

.paper-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(17rem, 1fr));
  gap: 1rem;
}

.paper-center__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.paper-center__error {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  padding: 0.85rem 1rem;
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
  color: var(--color-danger);
  font-size: 0.92rem;
}

.paper-center__retry {
  width: auto;
  padding: 0.45rem 0.95rem;
  font-size: 0.86rem;
}

.paper-center__empty {
  display: grid;
  gap: 0.6rem;
  justify-items: center;
  padding: 2.5rem 1.25rem;
  background: var(--color-surface);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  text-align: center;
}

.paper-center__empty-title {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
  font-weight: 600;
}

.paper-center__empty-link {
  font-weight: 600;
}

.single-sets {
  display: grid;
  gap: 0.4rem;
  padding: 1rem 1.15rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.single-sets__toggle {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 0;
  background: transparent;
  border: 0;
  color: var(--color-text);
  font-size: 0.98rem;
  font-weight: 700;
  cursor: pointer;
}

.single-sets__caret {
  color: var(--color-text-subtle);
}

.single-sets__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.single-sets__panel {
  display: grid;
  gap: 0.75rem;
  margin-top: 0.5rem;
}

.single-sets__list {
  display: grid;
  gap: 0.65rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.single-sets__item {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 0.8rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.single-sets__meta {
  margin: 0.25rem 0 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.single-sets__link {
  padding: 0.45rem 0.95rem;
  background: var(--color-primary);
  border-radius: var(--radius-sm);
  color: #ffffff;
  font-size: 0.86rem;
  font-weight: 600;
  text-decoration: none;
}

.single-sets__link:hover {
  background: var(--color-primary-hover);
  text-decoration: none;
}

.single-sets__disabled {
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}
</style>
