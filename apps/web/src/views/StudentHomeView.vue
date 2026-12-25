<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { getDashboard } from '../api/dashboard'
import type {
  DashboardData,
  DashboardRecentSession,
  DashboardSkillStat,
  PaperSkill,
} from '../api/types'
import AppButton from '../components/AppButton.vue'
import {
  DASHBOARD_SKILL_ORDER,
  DASHBOARD_TEXT,
  SKILL_GOAL_FIELDS,
  estimateBand,
  formatBand,
  formatGoalScore,
} from '../constants/dashboard'
import { paperSkillLabel } from '../constants/papers'
import { roleLabel } from '../constants/roles'
import { ROUTES, drillResultLocation, paperResultPath } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { EMPTY_PLACEHOLDER, formatDateTime, formatTimezone } from '../utils/format'

interface SkillGoalRowView {
  skill: PaperSkill
  label: string
  targetText: string
  recentText: string
  diffText: string
}

interface TodayTaskView {
  key: 'vocab' | 'practice' | 'writing' | 'speaking'
  label: string
  detail: string
  done: boolean
  actionLabel: string
  to: string
}

interface SkillStatView {
  skill: PaperSkill
  label: string
  answeredText: string
  accuracyText: string
}

const auth = useAuthStore()

const accountEmail = computed(() => auth.user?.email ?? EMPTY_PLACEHOLDER)
const accountTimezone = computed(() => {
  const user = auth.user
  return user && 'timezone' in user ? formatTimezone(user.timezone) : EMPTY_PLACEHOLDER
})
const accountRole = computed(() => roleLabel(auth.role))

const dashboard = ref<DashboardData | null>(null)
const isLoading = ref(true)
const loadError = ref(false)

const goals = computed(() => dashboard.value?.goals ?? null)

const countdownText = computed(() => {
  const current = goals.value
  if (!current || !current.examDate) return DASHBOARD_TEXT.countdownEmpty
  return DASHBOARD_TEXT.countdownDays(current.daysUntilExam ?? 0)
})

const hasExamDate = computed(() => Boolean(goals.value?.examDate))

/**
 * 只有「整卷」且做满一个完整 Section（40 题）的记录才换算 Band：
 * 题型精练（paperId 为空）或零散小题的题量与真题量表不可比，换出来的分只会误导。
 */
const BAND_MIN_QUESTIONS = 40

function usableForBand(item: DashboardRecentSession): boolean {
  if (!item.paperId) return false
  if (!item.gradable) return false
  return item.totalCount >= BAND_MIN_QUESTIONS
}

function latestBandForSkill(skill: PaperSkill): number | null {
  if (skill !== 'LISTENING' && skill !== 'READING') return null
  const sessions = dashboard.value?.recentSessions ?? []
  for (const item of sessions) {
    if (item.skill !== skill) continue
    if (!usableForBand(item)) continue
    return estimateBand(skill, item.correctCount, item.totalCount)
  }
  return null
}

const latestOverallBand = computed<number | null>(() => {
  const sessions = dashboard.value?.recentSessions ?? []
  for (const item of sessions) {
    if (item.skill !== 'LISTENING' && item.skill !== 'READING') continue
    if (!usableForBand(item)) continue
    const band = estimateBand(item.skill, item.correctCount, item.totalCount)
    if (band !== null) return band
  }
  return null
})

const overallTargetText = computed(() => formatGoalScore(goals.value?.targetOverall))
const overallBandText = computed(() =>
  latestOverallBand.value === null
    ? DASHBOARD_TEXT.noPaperBand
    : formatBand(latestOverallBand.value),
)
const overallGapText = computed(() => {
  const target = goals.value?.targetOverall ?? null
  const band = latestOverallBand.value
  if (target === null || band === null) return DASHBOARD_TEXT.noDiff
  const gap = Math.round((target - band) * 10) / 10
  return gap <= 0 ? DASHBOARD_TEXT.metTarget : DASHBOARD_TEXT.gapToTarget(gap)
})

const skillGoalRows = computed<SkillGoalRowView[]>(() => {
  const current = goals.value
  return DASHBOARD_SKILL_ORDER.map((skill) => {
    const target = current ? current[SKILL_GOAL_FIELDS[skill]] : null
    const band = latestBandForSkill(skill)
    const subjective = skill === 'WRITING' || skill === 'SPEAKING'
    let recentText: string = DASHBOARD_TEXT.noSkillScore
    if (band !== null) recentText = formatBand(band)
    else if (subjective) recentText = DASHBOARD_TEXT.subjectiveNoScore
    let diffText: string = DASHBOARD_TEXT.noDiff
    if (target !== null && band !== null) {
      const gap = Math.round((target - band) * 10) / 10
      diffText = gap <= 0 ? DASHBOARD_TEXT.metTarget : DASHBOARD_TEXT.gapToTarget(gap)
    }
    return {
      skill,
      label: paperSkillLabel(skill),
      targetText: formatGoalScore(target),
      recentText,
      diffText,
    }
  })
})

function isToday(value: string): boolean {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return false
  const now = new Date()
  return (
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  )
}

function hasSubmittedToday(skill: PaperSkill): boolean {
  return (dashboard.value?.recentSessions ?? []).some(
    (item) => item.skill === skill && isToday(item.submittedAt),
  )
}

const todayTasks = computed<TodayTaskView[]>(() => {
  const today = dashboard.value?.today
  if (!today) return []
  const vocabDone = today.vocabReviewed >= today.vocabTarget
  const practiceDone = today.questionsAnswered > 0
  const writingDone = hasSubmittedToday('WRITING')
  const speakingDone = hasSubmittedToday('SPEAKING')
  return [
    {
      key: 'vocab',
      label: DASHBOARD_TEXT.vocabTask,
      detail: DASHBOARD_TEXT.vocabDetail(today.vocabReviewed, today.vocabTarget),
      done: vocabDone,
      actionLabel: DASHBOARD_TEXT.vocabAction,
      to: ROUTES.STUDENT_VOCABULARY,
    },
    {
      key: 'practice',
      label: DASHBOARD_TEXT.practiceTask,
      detail: practiceDone
        ? DASHBOARD_TEXT.practiceDetail(today.questionsAnswered)
        : DASHBOARD_TEXT.practicePending,
      done: practiceDone,
      actionLabel: DASHBOARD_TEXT.practiceAction,
      to: ROUTES.STUDENT_PRACTICE,
    },
    {
      key: 'writing',
      label: DASHBOARD_TEXT.writingTask,
      detail: writingDone ? DASHBOARD_TEXT.writingDone : DASHBOARD_TEXT.writingPending,
      done: writingDone,
      actionLabel: DASHBOARD_TEXT.practiceLink,
      to: ROUTES.STUDENT_PRACTICE,
    },
    {
      key: 'speaking',
      label: DASHBOARD_TEXT.speakingTask,
      detail: speakingDone ? DASHBOARD_TEXT.speakingDone : DASHBOARD_TEXT.speakingPending,
      done: speakingDone,
      actionLabel: DASHBOARD_TEXT.practiceLink,
      to: ROUTES.STUDENT_PRACTICE,
    },
  ]
})

const skillStats = computed<SkillStatView[]>(() => {
  const items = dashboard.value?.bySkill ?? []
  return DASHBOARD_SKILL_ORDER.map((skill) => {
    const stat: DashboardSkillStat | undefined = items.find((entry) => entry.skill === skill)
    const answered = stat?.answered ?? 0
    const submittedSessions = stat?.submittedSessions ?? 0
    const subjective = skill === 'WRITING' || skill === 'SPEAKING'
    let accuracyText: string = DASHBOARD_TEXT.noAccuracy
    if (subjective) accuracyText = DASHBOARD_TEXT.subjectiveNoScore
    else if (stat && stat.accuracy !== null)
      accuracyText = DASHBOARD_TEXT.statAccuracy(stat.accuracy)
    return {
      skill,
      label: paperSkillLabel(skill),
      answeredText: subjective
        ? DASHBOARD_TEXT.statSubmitted(submittedSessions)
        : DASHBOARD_TEXT.statAnswered(answered),
      accuracyText,
    }
  })
})

const overall = computed(() => dashboard.value?.overall ?? null)
const overallSummaries = computed(() => {
  const current = overall.value
  if (!current) return []
  return [
    {
      key: 'papers',
      value: DASHBOARD_TEXT.papersCompleted(current.papersCompleted),
    },
    {
      key: 'answered',
      value: DASHBOARD_TEXT.totalAnswered(current.questionsAnswered),
    },
    {
      key: 'rate',
      value: DASHBOARD_TEXT.correctRate(current.correctRate),
    },
  ]
})

const recentSessions = computed<DashboardRecentSession[]>(
  () => dashboard.value?.recentSessions ?? [],
)

/** 整卷记录进整卷详解页，题型精练记录进精练详解页（两者路由与数据源都不同）。 */
function recentResultRoute(session: DashboardRecentSession) {
  if (session.paperId) {
    return {
      path: paperResultPath(session.paperId, session.skill),
      query: { sessionId: session.sessionId },
    }
  }
  if (session.questionSetId) {
    return drillResultLocation(session.questionSetId, session.sessionId)
  }
  return { path: ROUTES.STUDENT_PRACTICE }
}

/** 精练记录在标题旁标出来源，避免和整卷记录混为一谈。 */
function isDrillSession(session: DashboardRecentSession): boolean {
  return !session.paperId && Boolean(session.questionSetId)
}

function recentScoreText(session: DashboardRecentSession): string {
  if (!session.gradable || session.scorePercent === null) return DASHBOARD_TEXT.recentPending
  return DASHBOARD_TEXT.recentScore(session.correctCount, session.totalCount)
}

async function loadDashboard(): Promise<void> {
  isLoading.value = true
  loadError.value = false
  try {
    dashboard.value = await getDashboard()
  } catch {
    dashboard.value = null
    loadError.value = true
  } finally {
    isLoading.value = false
  }
}

// 登录与注册响应只带 UserSummary，按需向 /me 补全时区等资料，避免账号卡片显示「—」。
onMounted(() => {
  if (!('timezone' in (auth.user ?? {}))) {
    void auth.loadMe().catch(() => undefined)
  }
  void loadDashboard()
})
</script>

<template>
  <main class="student-home">
    <header class="student-home__header">
      <h1 class="auth-title">个人学习空间</h1>
    </header>

    <section
      v-if="isLoading"
      class="home-card home-card--state"
      role="status"
      data-testid="dashboard-loading"
    >
      {{ DASHBOARD_TEXT.loading }}
    </section>

    <section
      v-else-if="loadError"
      class="home-card home-card--state"
      role="alert"
      data-testid="dashboard-error"
    >
      <p class="home-error-text">{{ DASHBOARD_TEXT.unavailable }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="home-retry"
        data-testid="dashboard-retry"
        @click="loadDashboard"
      >
        {{ DASHBOARD_TEXT.retry }}
      </AppButton>
    </section>

    <template v-else-if="dashboard">
      <section class="home-card countdown-card" data-testid="countdown-card">
        <span class="countdown-card__label">{{ DASHBOARD_TEXT.countdownLabel }}</span>
        <template v-if="hasExamDate">
          <strong class="countdown-card__value" data-testid="countdown-text">
            {{ countdownText }}
          </strong>
          <span class="countdown-card__date" data-testid="countdown-date">
            考试日期：{{ goals?.examDate }}
          </span>
        </template>
        <template v-else>
          <p class="countdown-card__empty" data-testid="countdown-empty">
            {{ countdownText }}
          </p>
          <RouterLink
            class="home-link"
            :to="ROUTES.STUDENT_GOALS"
            data-testid="countdown-goal-link"
          >
            {{ DASHBOARD_TEXT.countdownLink }}
          </RouterLink>
        </template>
      </section>

      <section
        class="home-card"
        aria-labelledby="goal-progress-title"
        data-testid="goal-progress-card"
      >
        <h2 id="goal-progress-title" class="home-card__title">
          {{ DASHBOARD_TEXT.goalProgressTitle }}
        </h2>

        <div class="goal-overall">
          <div class="goal-overall__item" data-testid="overall-goal">
            <span class="goal-overall__label">{{ DASHBOARD_TEXT.overallGoalLabel }}</span>
            <strong class="goal-overall__value" data-testid="overall-goal-value">
              {{ overallTargetText }}
            </strong>
          </div>
          <div class="goal-overall__item" data-testid="latest-band">
            <span class="goal-overall__label">{{ DASHBOARD_TEXT.latestBandLabel }}</span>
            <strong class="goal-overall__value" data-testid="latest-band-value">
              {{ overallBandText }}
            </strong>
            <span
              v-if="latestOverallBand !== null"
              class="goal-overall__note"
              data-testid="latest-band-disclaimer"
            >
              {{ DASHBOARD_TEXT.bandDisclaimer }}
            </span>
          </div>
          <div class="goal-overall__item" data-testid="overall-gap">
            <span class="goal-overall__label">{{ DASHBOARD_TEXT.goalTableDiff }}</span>
            <strong class="goal-overall__value" data-testid="overall-gap-value">
              {{ overallGapText }}
            </strong>
          </div>
        </div>

        <table class="goal-table" data-testid="skill-goal-table">
          <thead>
            <tr>
              <th scope="col">{{ DASHBOARD_TEXT.goalTableSkill }}</th>
              <th scope="col">{{ DASHBOARD_TEXT.goalTableTarget }}</th>
              <th scope="col">{{ DASHBOARD_TEXT.goalTableRecent }}</th>
              <th scope="col">{{ DASHBOARD_TEXT.goalTableDiff }}</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in skillGoalRows"
              :key="row.skill"
              :data-testid="`goal-row-${row.skill}`"
            >
              <th scope="row">{{ row.label }}</th>
              <td data-testid="goal-row-target">{{ row.targetText }}</td>
              <td data-testid="goal-row-recent">{{ row.recentText }}</td>
              <td data-testid="goal-row-diff">{{ row.diffText }}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <section class="home-card" aria-labelledby="today-tasks-title" data-testid="today-tasks">
        <h2 id="today-tasks-title" class="home-card__title">{{ DASHBOARD_TEXT.tasksTitle }}</h2>
        <ul class="task-list">
          <li
            v-for="task in todayTasks"
            :key="task.key"
            class="task-item"
            :class="{ 'task-item--done': task.done }"
            :data-testid="`today-task-${task.key}`"
          >
            <div class="task-item__main">
              <strong class="task-item__label">{{ task.label }}</strong>
              <span class="task-item__detail">{{ task.detail }}</span>
            </div>
            <span v-if="task.done" class="task-item__done" data-testid="task-done"> ✓ 已完成 </span>
            <RouterLink v-else class="home-link" :to="task.to" data-testid="task-action">
              {{ task.actionLabel }}
            </RouterLink>
          </li>
        </ul>
      </section>

      <section class="home-card" aria-labelledby="skill-stats-title" data-testid="skill-stats">
        <h2 id="skill-stats-title" class="home-card__title">
          {{ DASHBOARD_TEXT.skillStatsTitle }}
        </h2>
        <ul class="stat-list">
          <li
            v-for="stat in skillStats"
            :key="stat.skill"
            class="stat-row"
            :data-testid="`skill-stat-${stat.skill}`"
          >
            <strong class="stat-row__skill">{{ stat.label }}</strong>
            <span class="stat-row__answered" data-testid="skill-stat-answered">
              {{ stat.answeredText }}
            </span>
            <span class="stat-row__separator" aria-hidden="true">·</span>
            <span class="stat-row__accuracy" data-testid="skill-stat-accuracy">
              {{ stat.accuracyText }}
            </span>
          </li>
        </ul>
      </section>

      <section class="home-card" aria-labelledby="overall-title" data-testid="overall-card">
        <h2 id="overall-title" class="home-card__title">{{ DASHBOARD_TEXT.overallTitle }}</h2>
        <div class="overall-grid">
          <div
            v-for="item in overallSummaries"
            :key="item.key"
            class="overall-metric"
            :data-testid="`overall-${item.key}`"
          >
            {{ item.value }}
          </div>
        </div>
      </section>

      <section class="home-card" aria-labelledby="recent-title" data-testid="recent-sessions">
        <h2 id="recent-title" class="home-card__title">{{ DASHBOARD_TEXT.recentTitle }}</h2>
        <p v-if="recentSessions.length === 0" class="home-empty" data-testid="recent-empty">
          {{ DASHBOARD_TEXT.recentEmpty }}
        </p>
        <ul v-else class="recent-list">
          <li
            v-for="session in recentSessions"
            :key="session.sessionId"
            class="recent-item"
            data-testid="recent-item"
          >
            <RouterLink
              class="recent-link"
              :to="recentResultRoute(session)"
              data-testid="recent-link"
            >
              <span class="recent-link__title">
                {{ session.title }}
                <span v-if="isDrillSession(session)" class="recent-link__tag">
                  {{ DASHBOARD_TEXT.recentDrillTag }}
                </span>
              </span>
              <span class="recent-link__meta">
                {{ paperSkillLabel(session.skill) }} · {{ formatDateTime(session.submittedAt) }} ·
                {{ recentScoreText(session) }}
              </span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </template>

    <section
      id="account"
      class="home-card"
      aria-labelledby="account-title"
      data-testid="account-card"
    >
      <h2 id="account-title" class="home-card__title">{{ DASHBOARD_TEXT.accountTitle }}</h2>
      <div class="dashboard-meta">
        <div class="dashboard-meta-row">
          <span>昵称</span>
          <strong data-testid="display-name">{{ auth.displayName }}</strong>
        </div>
        <div class="dashboard-meta-row">
          <span>邮箱</span>
          <span data-testid="account-email">{{ accountEmail }}</span>
        </div>
        <div class="dashboard-meta-row">
          <span>角色</span>
          <span class="dashboard-badge" data-testid="role">{{ accountRole }}</span>
        </div>
        <div class="dashboard-meta-row">
          <span>时区</span>
          <span data-testid="account-timezone">{{ accountTimezone }}</span>
        </div>
      </div>
    </section>
  </main>
</template>

<style scoped>
.student-home {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 58rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.student-home__header {
  display: grid;
  gap: 0.2rem;
}

.home-card {
  display: grid;
  gap: var(--space-4);
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.home-card--state {
  justify-items: start;
  color: var(--color-text-muted);
}

.home-card__title {
  margin: 0;
  font-size: 1.1rem;
}

.home-card .dashboard-meta {
  margin: 0;
}

.home-error-text {
  margin: 0;
  color: var(--color-text-muted);
}

.home-retry {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.home-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  justify-self: start;
  padding: 0.4rem 0.85rem;
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}

.home-link:hover {
  text-decoration: none;
  background: var(--color-surface);
}

.countdown-card {
  grid-template-columns: minmax(0, 1fr);
  align-items: center;
  background: var(--color-primary-soft);
  border-color: var(--color-border-strong);
}

.countdown-card__label {
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
}

.countdown-card__value {
  color: var(--color-primary);
  font-size: 1.35rem;
}

.countdown-card__date {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.countdown-card__empty {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.95rem;
}

.goal-overall {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr));
  gap: var(--space-3);
}

.goal-overall__item {
  display: grid;
  gap: 0.25rem;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.goal-overall__label {
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.goal-overall__value {
  color: var(--color-text);
  font-size: 1.15rem;
}

.goal-overall__note {
  color: var(--color-text-subtle);
  font-size: 0.78rem;
}

.goal-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.92rem;
}

.goal-table th,
.goal-table td {
  padding: 0.6rem 0.5rem;
  text-align: left;
  border-bottom: 1px solid var(--color-border);
}

.goal-table thead th {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.goal-table tbody th {
  color: var(--color-text);
  font-weight: 600;
}

.goal-table td {
  color: var(--color-text-muted);
}

.task-list,
.stat-list,
.recent-list {
  display: grid;
  gap: var(--space-3);
  padding: 0;
  margin: 0;
  list-style: none;
}

.task-item,
.stat-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-3);
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.task-item--done {
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
}

.task-item__main {
  display: grid;
  gap: 0.2rem;
}

.task-item__label {
  font-size: 0.95rem;
}

.task-item__detail {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.task-item__done {
  color: var(--color-success);
  font-size: 0.88rem;
  font-weight: 700;
  white-space: nowrap;
}

.stat-row {
  justify-content: flex-start;
}

.stat-row__skill {
  min-width: 3.5rem;
  font-size: 0.95rem;
}

.stat-row__answered,
.stat-row__accuracy {
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.stat-row__separator {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.overall-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr));
  gap: var(--space-3);
}

.overall-metric {
  padding: var(--space-3);
  color: var(--color-text-muted);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  font-size: 0.95rem;
  line-height: 1.45;
}

.home-empty {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.92rem;
}

.recent-item {
  padding: 0;
}

.recent-link {
  display: grid;
  gap: 0.25rem;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  color: var(--color-text);
  text-decoration: none;
}

.recent-link:hover {
  text-decoration: none;
  background: var(--color-primary-soft);
}

.recent-link__title {
  font-size: 0.95rem;
  font-weight: 600;
}

.recent-link__tag {
  display: inline-block;
  margin-left: 0.4rem;
  padding: 0.05rem 0.4rem;
  border-radius: 999px;
  background: var(--color-primary-soft);
  color: var(--color-primary);
  font-size: 0.72rem;
  font-weight: 600;
  vertical-align: 0.1rem;
}

.recent-link__meta {
  color: var(--color-text-muted);
  font-size: 0.85rem;
}
</style>
