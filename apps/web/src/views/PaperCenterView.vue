<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import { listPapers } from '../api/papers'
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
} from '../constants/papers'
import { PRACTICE_SKILL_ICONS } from '../constants/practice'
import { paperExamPath, paperResultPath } from '../constants/routes'

type SkillFilter = 'ALL' | PaperSkill

interface SkillFilterOption {
  value: SkillFilter
  label: string
  icon: string
}

const router = useRouter()

const activeSkill = ref<SkillFilter>('ALL')
const papers = ref<PaperSummary[]>([])
const isLoading = ref(false)
const loadError = ref('')

const skillFilters = computed<SkillFilterOption[]>(() => [
  { value: 'ALL', label: PAPER_EXAM_TEXT.allSkills, icon: '' },
  ...PAPER_SKILLS.map((skill) => ({
    value: skill,
    label: paperSkillLabel(skill),
    icon: PRACTICE_SKILL_ICONS[skill] ?? '',
  })),
])

const visibleGroupPapers = computed<PaperSummary[]>(() =>
  papers.value.filter((paper) => visibleSkills(paper).length > 0),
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
  const label = paperSkillLabel(summary.skill)
  if (status === 'IN_PROGRESS') return `继续${label}`
  if (status === 'COMPLETED') return PAPER_EXAM_TEXT.viewResultPrefix
  return `开始${label}`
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

function onPrimaryAction(paper: PaperSummary, summary: PaperSkillSummary): void {
  const status = paperSkillProgressStatus(summary)
  if (status === 'COMPLETED') {
    const sessionId = storedResultSessionId(paper.id, summary.skill)
    void router.push({
      path: paperResultPath(paper.id, summary.skill),
      ...(sessionId ? { query: { sessionId } } : {}),
    })
    return
  }
  const path = paperExamPath(paper.id, summary.skill)
  if (status === 'IN_PROGRESS' && summary.inProgressSessionId) {
    void router.push({ path, query: { sessionId: summary.inProgressSessionId } })
    return
  }
  void router.push(path)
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

          <div class="paper-table-wrap">
            <table class="paper-table">
              <thead>
                <tr>
                  <th scope="col">{{ PAPER_EXAM_TEXT.columnExam }}</th>
                  <th scope="col">{{ PAPER_EXAM_TEXT.columnQuestionCount }}</th>
                  <th scope="col">{{ PAPER_EXAM_TEXT.columnLastResult }}</th>
                  <th scope="col">{{ PAPER_EXAM_TEXT.columnStatus }}</th>
                  <th scope="col">{{ PAPER_EXAM_TEXT.columnAction }}</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="summary in visibleSkills(paper)"
                  :key="`${paper.id}-${summary.skill}`"
                  class="paper-row"
                  data-testid="paper-skill-row"
                  :data-skill="summary.skill"
                >
                  <td data-label="试卷">
                    <span class="paper-row__test" data-testid="row-test-label">
                      {{ rowTestLabel(paper) }}
                    </span>
                    <span class="paper-row__skill" data-testid="row-skill">
                      {{ paperSkillLabel(summary.skill) }}
                    </span>
                  </td>
                  <td data-label="题量">
                    <span data-testid="row-question-count">{{ questionCountText(summary) }}</span>
                  </td>
                  <td data-label="上次成绩">
                    <span data-testid="row-last-result">
                      {{ formatPaperSkillLastResult(summary) }}
                    </span>
                  </td>
                  <td data-label="状态">
                    <span class="paper-row__status" data-testid="row-status">
                      {{ statusText(summary) }}
                    </span>
                  </td>
                  <td data-label="操作">
                    <button
                      type="button"
                      class="paper-row__action"
                      data-testid="row-action"
                      @click="onPrimaryAction(paper, summary)"
                    >
                      {{ actionLabel(summary) }}
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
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

.paper-table-wrap {
  width: 100%;
  overflow-x: auto;
}

.paper-table {
  width: 100%;
  min-width: 640px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.92rem;
}

.paper-table th,
.paper-table td {
  padding: 0.7rem 0.6rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

.paper-table th {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.paper-row__test {
  color: var(--color-text-muted);
  font-weight: 600;
}

.paper-row__skill {
  margin-left: 0.35rem;
  color: var(--color-text);
  font-weight: 700;
}

.paper-row__status {
  color: var(--color-text-muted);
}

.paper-row__action {
  min-height: 44px;
  padding: 0.5rem 0.95rem;
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.paper-row__action {
  background: var(--color-primary);
  border: 1px solid transparent;
  color: #ffffff;
}

.paper-row__action:hover {
  background: var(--color-primary-hover);
}

@media (max-width: 899px) {
  .paper-table {
    min-width: 0;
  }

  .paper-table,
  .paper-table tbody,
  .paper-table tr,
  .paper-table td {
    display: block;
    width: 100%;
  }

  .paper-table thead {
    display: none;
  }

  .paper-table tr.paper-row {
    margin-bottom: 0.75rem;
    padding: 0.75rem 0.85rem;
    background: var(--color-surface-muted);
    border: 1px solid var(--color-border);
    border-radius: var(--radius-sm);
  }

  .paper-table td {
    display: flex;
    flex-wrap: wrap;
    gap: 0.35rem 0.75rem;
    align-items: center;
    justify-content: space-between;
    padding: 0.3rem 0;
    border-bottom: 0;
  }

  .paper-table td::before {
    content: attr(data-label);
    flex: 0 0 auto;
    color: var(--color-text-subtle);
    font-size: 0.82rem;
    font-weight: 600;
  }
}
</style>
