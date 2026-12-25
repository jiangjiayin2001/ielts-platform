<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { listPapers, startPaperSession } from '../api/papers'
import type { PaperSkill, PaperSkillSummary, PaperSummary } from '../api/types'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import {
  PAPER_EXAM_TEXT,
  PAPER_SKILLS,
  formatDurationMinutes,
  formatPaperSkillLastResult,
  paperSkillLabel,
  paperSkillProgressLabel,
  paperSkillProgressStatus,
  paperTestLabel,
  type PaperSkillProgressStatus,
} from '../constants/papers'
import { PRACTICE_SKILL_ICONS } from '../constants/practice'
import { paperExamPath, paperResultPath } from '../constants/routes'

type SkillFilter = 'ALL' | PaperSkill

interface SkillFilterOption {
  value: SkillFilter
  label: string
  icon: string
}

const route = useRoute()
const router = useRouter()

function initialSkillFilter(): SkillFilter {
  const raw = route.query.skill
  if (typeof raw === 'string' && (PAPER_SKILLS as readonly string[]).includes(raw)) {
    return raw as PaperSkill
  }
  return 'ALL'
}

const activeSkill = ref<SkillFilter>(initialSkillFilter())
const keyword = ref('')
const papers = ref<PaperSummary[]>([])
const isLoading = ref(false)
const loadError = ref('')
const actionError = ref('')
const busyKey = ref('')

const skillFilters = computed<SkillFilterOption[]>(() => [
  { value: 'ALL', label: PAPER_EXAM_TEXT.allSkills, icon: '' },
  ...PAPER_SKILLS.map((skill) => ({
    value: skill,
    label: paperSkillLabel(skill),
    icon: PRACTICE_SKILL_ICONS[skill] ?? '',
  })),
])

const visibleGroupPapers = computed<PaperSummary[]>(() =>
  papers.value.filter((paper) => {
    if (visibleSkills(paper).length === 0) return false
    const query = keyword.value.trim().toLowerCase()
    if (!query) return true
    const haystack = [paper.title, paper.sourceLabel ?? '', paper.description ?? '']
      .join(' ')
      .toLowerCase()
    return haystack.includes(query)
  }),
)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function skillRank(skill: PaperSkill): number {
  const index = PAPER_SKILLS.indexOf(skill)
  return index === -1 ? PAPER_SKILLS.length : index
}

function visibleSkills(paper: PaperSummary): PaperSkillSummary[] {
  const skills = [...(paper.skills ?? [])]
    .filter((summary) => summary.questionCount > 0 || summary.partCount > 0)
    .sort((a, b) => skillRank(a.skill) - skillRank(b.skill))
  const filter = activeSkill.value
  if (filter === 'ALL') return skills
  return skills.filter((summary) => summary.skill === filter)
}

function groupTitle(paper: PaperSummary): string {
  return paper.title
}

function groupSource(paper: PaperSummary): string {
  const source = paper.sourceLabel?.trim() || ''
  if (!source || source === paper.title) return ''
  return source
}

function groupQuestionTotal(paper: PaperSummary): number {
  return (paper.skills ?? []).reduce((total, summary) => total + summary.questionCount, 0)
}

function rowTestLabel(paper: PaperSummary): string {
  return paperTestLabel(paper)
}

function questionCountText(summary: PaperSkillSummary): string {
  const minutes = formatDurationMinutes(summary.durationSeconds)
  return `${summary.questionCount} 题 · ${minutes} 分钟`
}

function statusText(summary: PaperSkillSummary): string {
  return paperSkillProgressLabel(paperSkillProgressStatus(summary))
}

function actionLabel(summary: PaperSkillSummary): string {
  const status = paperSkillProgressStatus(summary)
  if (status === 'IN_PROGRESS') return PAPER_EXAM_TEXT.continueAction
  if (status === 'COMPLETED') return PAPER_EXAM_TEXT.retryAction
  return PAPER_EXAM_TEXT.startAction
}

function statusClass(summary: PaperSkillSummary): string {
  const status: PaperSkillProgressStatus = paperSkillProgressStatus(summary)
  if (status === 'IN_PROGRESS') return 'paper-card__badge--primary'
  if (status === 'COMPLETED') return 'paper-card__badge--success'
  return 'paper-card__badge--neutral'
}

function isCompleted(summary: PaperSkillSummary): boolean {
  return paperSkillProgressStatus(summary) === 'COMPLETED'
}

/** 卡片右上角灰字：最近 6.5 · 已练 2 次；拿不到的内容不硬造。 */
function recentSummaryText(summary: PaperSkillSummary): string {
  const parts: string[] = []
  const lastResult = summary.lastResult ?? null
  if (lastResult) {
    if (lastResult.band !== null && lastResult.band !== undefined) {
      parts.push(PAPER_EXAM_TEXT.recentBandSummary(lastResult.band.toFixed(1)))
    } else if (lastResult.percent !== null && lastResult.percent !== undefined) {
      parts.push(PAPER_EXAM_TEXT.recentPercentSummary(lastResult.percent))
    }
  }
  const attempts = summary.attempts ?? 0
  if (attempts > 0) parts.push(PAPER_EXAM_TEXT.countSummary(attempts))
  return parts.join(' · ')
}

function rowKey(paperId: string, skill: PaperSkill): string {
  return `${paperId}:${skill}`
}

function storedResultSessionId(paperId: string, skill: PaperSkill): string {
  try {
    return window.localStorage.getItem(`paper-result:${paperId}:${skill}`) ?? ''
  } catch {
    return ''
  }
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

async function onPrimaryAction(paper: PaperSummary, summary: PaperSkillSummary): Promise<void> {
  const status = paperSkillProgressStatus(summary)
  const path = paperExamPath(paper.id, summary.skill)
  if (status === 'IN_PROGRESS' && summary.inProgressSessionId) {
    void router.push({ path, query: { sessionId: summary.inProgressSessionId } })
    return
  }
  if (status === 'COMPLETED') {
    const key = rowKey(paper.id, summary.skill)
    if (busyKey.value === key) return
    busyKey.value = key
    actionError.value = ''
    try {
      const session = await startPaperSession(paper.id, summary.skill)
      const query = session.sessionId ? { sessionId: session.sessionId } : undefined
      await router.push(query ? { path, query } : { path })
    } catch (error) {
      actionError.value = toErrorMessage(error)
    } finally {
      busyKey.value = ''
    }
    return
  }
  void router.push(path)
}

function onReviewAction(paper: PaperSummary, summary: PaperSkillSummary): void {
  // 优先用接口返回的作答记录编号，本地缓存只作兜底：换设备或清过缓存也能直接打开解析。
  const sessionId =
    summary.lastResult?.sessionId ?? storedResultSessionId(paper.id, summary.skill) ?? ''
  void router.push({
    path: paperResultPath(paper.id, summary.skill),
    ...(sessionId ? { query: { sessionId } } : {}),
  })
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

    <p class="paper-center__hint-bar" role="note" data-testid="paper-hint-bar">
      {{ PAPER_EXAM_TEXT.hintBar }}
    </p>

    <p
      v-if="actionError"
      class="paper-center__action-error"
      role="alert"
      data-testid="paper-action-error"
    >
      {{ actionError }}
    </p>

    <div class="paper-center__filters">
      <div class="skill-tabs" role="tablist" aria-label="按技能筛选整卷" data-testid="skill-pills">
        <button
          v-for="item in skillFilters"
          :key="item.value"
          type="button"
          role="tab"
          class="skill-tab"
          :class="{ 'skill-tab--active': activeSkill === item.value }"
          :aria-selected="activeSkill === item.value"
          :data-testid="`skill-pill-${item.value}`"
          @click="activeSkill = item.value"
        >
          <span v-if="item.icon" class="skill-tab__icon" aria-hidden="true">{{ item.icon }}</span>
          <span>{{ item.label }}</span>
        </button>
      </div>
      <input
        v-model="keyword"
        type="search"
        class="paper-center__search"
        aria-label="搜索试卷"
        placeholder="搜索试卷名称"
        data-testid="paper-search"
      />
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
          {{ PAPER_EXAM_TEXT.reload }}
        </AppButton>
      </div>

      <div
        v-else-if="visibleGroupPapers.length === 0"
        class="paper-center__empty"
        data-testid="paper-empty"
      >
        <p class="paper-center__empty-title">{{ PAPER_EXAM_TEXT.emptyNoPapers }}</p>
      </div>

      <div v-else class="paper-groups" data-testid="paper-groups">
        <section
          v-for="paper in visibleGroupPapers"
          :key="paper.id"
          class="paper-group"
          data-testid="paper-group"
          :data-paper-id="paper.id"
        >
          <header class="paper-group__header">
            <div class="paper-group__heading">
              <h2 class="paper-group__title" data-testid="paper-group-title">
                {{ groupTitle(paper) }}
              </h2>
              <p
                v-if="groupSource(paper)"
                class="paper-group__source"
                data-testid="paper-group-source"
              >
                {{ groupSource(paper) }}
              </p>
            </div>
            <span class="paper-group__total" data-testid="paper-group-total">
              {{ PAPER_EXAM_TEXT.groupQuestionPrefix }}{{ groupQuestionTotal(paper)
              }}{{ PAPER_EXAM_TEXT.groupQuestionSuffix }}
            </span>
          </header>

          <div class="paper-skill-cards">
            <article
              v-for="summary in visibleSkills(paper)"
              :key="`${paper.id}-${summary.skill}`"
              class="paper-card-row"
              data-testid="paper-skill-row"
              :data-skill="summary.skill"
            >
              <header class="paper-card-row__header">
                <div class="paper-card-row__heading">
                  <span class="paper-card-row__test" data-testid="row-test-label">
                    {{ rowTestLabel(paper) }}
                  </span>
                  <span class="paper-card-row__skill" data-testid="row-skill">
                    {{ paperSkillLabel(summary.skill) }}
                  </span>
                </div>
                <span
                  v-if="recentSummaryText(summary)"
                  class="paper-card-row__recent"
                  data-testid="row-recent-summary"
                >
                  {{ recentSummaryText(summary) }}
                </span>
              </header>

              <div class="paper-card-row__meta">
                <span
                  class="paper-card__badge"
                  :class="statusClass(summary)"
                  data-testid="row-status"
                >
                  {{ statusText(summary) }}
                </span>
                <span class="paper-card-row__count" data-testid="row-question-count">
                  {{ questionCountText(summary) }}
                </span>
                <span class="paper-card-row__last" data-testid="row-last-result">
                  {{ formatPaperSkillLastResult(summary) }}
                </span>
              </div>

              <div class="paper-card-row__actions">
                <button
                  type="button"
                  class="paper-card-row__action"
                  data-testid="row-action"
                  :disabled="busyKey === rowKey(paper.id, summary.skill)"
                  @click="onPrimaryAction(paper, summary)"
                >
                  {{ actionLabel(summary) }}
                </button>
                <button
                  v-if="isCompleted(summary)"
                  type="button"
                  class="paper-card-row__review"
                  data-testid="row-review-action"
                  @click="onReviewAction(paper, summary)"
                >
                  {{ PAPER_EXAM_TEXT.reviewAction }}
                </button>
              </div>
            </article>
          </div>
        </section>
      </div>
    </section>
  </main>
</template>

<style scoped>
.paper-center {
  display: grid;
  gap: 1.1rem;
  width: min(100%, 72rem);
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

.paper-center__hint-bar {
  margin: 0;
  padding: 0.65rem 0.95rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.88rem;
  font-weight: 600;
}

.paper-center__filters {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
  align-items: center;
  justify-content: space-between;
}

.paper-center__search {
  min-height: 44px;
  padding: 0.5rem 0.85rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.92rem;
  outline: none;
}

.paper-center__search:focus {
  border-color: var(--color-primary);
}

.skill-tabs {
  display: flex;
  gap: 0.6rem;
  overflow-x: auto;
  padding-bottom: 0.2rem;
}

.skill-tab {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 0.4rem;
  align-items: center;
  justify-content: center;
  min-height: 56px;
  padding: 0.6rem 1.35rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  font-size: 1rem;
  font-weight: 700;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    border-color 0.15s ease;
}

.skill-tab:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.skill-tab--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.skill-tab--active:hover {
  color: #ffffff;
}

.skill-tab__icon {
  font-size: 1.1rem;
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

.paper-center__action-error {
  margin: 0;
  padding: 0.7rem 0.95rem;
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
  color: var(--color-danger);
  font-size: 0.88rem;
}

.paper-center__retry {
  width: auto;
  min-height: 44px;
  padding: 0.55rem 1.15rem;
  font-size: 0.88rem;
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

.paper-groups {
  display: grid;
  gap: 1.1rem;
}

.paper-group {
  display: grid;
  gap: 0.75rem;
  padding: 1.1rem 1.2rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.paper-group__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.75rem;
  align-items: baseline;
  justify-content: space-between;
}

.paper-group__heading {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
  min-width: 0;
}

.paper-group__source {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.paper-group__title {
  margin: 0;
  font-size: 1.05rem;
}

.paper-group__total {
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.paper-skill-cards {
  display: grid;
  gap: 0.75rem;
}

.paper-card-row {
  display: grid;
  gap: 0.55rem;
  padding: 0.9rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.paper-card-row__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem 0.75rem;
  align-items: baseline;
  justify-content: space-between;
}

.paper-card-row__heading {
  display: flex;
  gap: 0.35rem;
  align-items: baseline;
  min-width: 0;
}

.paper-card-row__test {
  color: var(--color-text-muted);
  font-weight: 600;
}

.paper-card-row__skill {
  color: var(--color-text);
  font-weight: 700;
}

.paper-card-row__recent {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  white-space: nowrap;
}

.paper-card-row__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem 0.75rem;
  align-items: center;
}

.paper-card__badge {
  display: inline-flex;
  align-items: center;
  padding: 0.12rem 0.55rem;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
}

.paper-card__badge--neutral {
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  color: var(--color-text-muted);
}

.paper-card__badge--primary {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.paper-card__badge--success {
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  color: var(--color-success);
}

.paper-card-row__count {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.paper-card-row__last {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.paper-card-row__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  justify-content: flex-end;
}

.paper-card-row__action {
  min-height: 44px;
  padding: 0.5rem 1rem;
  background: var(--color-primary);
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  color: #ffffff;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.paper-card-row__action:hover:not(:disabled) {
  background: var(--color-primary-hover);
}

.paper-card-row__action:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.paper-card-row__review {
  min-height: 44px;
  padding: 0.5rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.paper-card-row__review:hover {
  background: var(--color-surface-muted);
}
</style>
