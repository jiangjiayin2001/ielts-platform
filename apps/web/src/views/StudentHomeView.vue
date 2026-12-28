<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'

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
  formatGoalScore,
  formatTodayDate,
  greetingLabel,
} from '../constants/dashboard'
import { paperSkillLabel } from '../constants/papers'
import { PRACTICE_SKILL_ICONS } from '../constants/practice'
import { roleLabel } from '../constants/roles'
import { ROUTES, drillResultLocation, paperResultPath } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { EMPTY_PLACEHOLDER, formatDateTime, formatTimezone } from '../utils/format'

interface SkillStatView {
  skill: PaperSkill
  label: string
  icon: string
  answeredText: string
  accuracyText: string
}

interface TodayMetricView {
  key: 'practice' | 'done' | 'streak'
  label: string
  value: string
}

const auth = useAuthStore()
const router = useRouter()

const now = new Date()
const greetingWord = greetingLabel(now.getHours())
const todayDateText = formatTodayDate(now)

const accountEmail = computed(() => auth.user?.email ?? EMPTY_PLACEHOLDER)
const accountTimezone = computed(() => {
  const user = auth.user
  return user && 'timezone' in user ? formatTimezone(user.timezone) : EMPTY_PLACEHOLDER
})
const accountRole = computed(() => roleLabel(auth.role))
const accountCreatedAt = computed(() => formatDateTime(auth.user?.createdAt))

const dashboard = ref<DashboardData | null>(null)
const isLoading = ref(true)
const loadError = ref(false)

const goals = computed(() => dashboard.value?.goals ?? null)

const hasGoals = computed(() => {
  const current = goals.value
  if (!current) return false
  return (
    current.targetOverall !== null ||
    current.targetListening !== null ||
    current.targetReading !== null ||
    current.targetWriting !== null ||
    current.targetSpeaking !== null ||
    current.examDate !== null ||
    current.dailyMinutes !== null
  )
})

const goalHintText = computed(() => {
  if (!hasGoals.value) return DASHBOARD_TEXT.goalHintEmpty
  const current = goals.value
  const target = formatGoalScore(current?.targetOverall)
  const examDate = current?.examDate ?? DASHBOARD_TEXT.notSet
  return DASHBOARD_TEXT.goalHintSet(target, examDate)
})

const planActionText = computed(() =>
  hasGoals.value ? DASHBOARD_TEXT.planView : DASHBOARD_TEXT.planGo,
)

const todayMetrics = computed<TodayMetricView[]>(() => {
  const today = dashboard.value?.today
  const answered = today ? today.questionsAnswered : null
  const practiceValue = answered === null ? EMPTY_PLACEHOLDER : DASHBOARD_TEXT.todayCount(answered)
  const doneValue = answered === null ? EMPTY_PLACEHOLDER : DASHBOARD_TEXT.todayCount(answered)
  return [
    { key: 'practice', label: DASHBOARD_TEXT.todayPracticeLabel, value: practiceValue },
    { key: 'done', label: DASHBOARD_TEXT.todayDoneLabel, value: doneValue },
    { key: 'streak', label: DASHBOARD_TEXT.todayStreakLabel, value: EMPTY_PLACEHOLDER },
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
      icon: PRACTICE_SKILL_ICONS[skill] ?? '',
      answeredText: subjective
        ? DASHBOARD_TEXT.statSubmitted(submittedSessions)
        : DASHBOARD_TEXT.statAnswered(answered),
      accuracyText,
    }
  })
})

const recentSessions = computed<DashboardRecentSession[]>(() =>
  (dashboard.value?.recentSessions ?? []).slice(0, 3),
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

function skillPracticeRoute(skill: PaperSkill) {
  return { path: ROUTES.STUDENT_PRACTICE, query: { skill } }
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

async function onLogout(): Promise<void> {
  await auth.logout()
  await router.replace(ROUTES.LOGIN)
}

// 登录与注册响应只带 UserSummary，按需向 /me 补全时区等资料，避免账号区显示「—」。
onMounted(() => {
  if (!('timezone' in (auth.user ?? {}))) {
    void auth.loadMe().catch(() => undefined)
  }
  void loadDashboard()
})
</script>

<template>
  <main class="student-home">
    <header class="home-greeting">
      <h1 class="home-greeting__title">
        {{ greetingWord }}，
        <span data-testid="display-name">{{
          auth.displayName || DASHBOARD_TEXT.greetingFallbackName
        }}</span>
      </h1>
      <p class="home-greeting__date" data-testid="today-date">{{ todayDateText }}</p>
      <p class="home-greeting__goal" data-testid="goal-hint">{{ goalHintText }}</p>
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
      <section class="home-card" aria-labelledby="today-title" data-testid="today-card">
        <h2 id="today-title" class="home-card__title">{{ DASHBOARD_TEXT.todayTitle }}</h2>
        <ul class="today-grid">
          <li
            v-for="metric in todayMetrics"
            :key="metric.key"
            class="today-metric"
            :data-testid="`today-${metric.key}`"
          >
            <strong class="today-metric__value">{{ metric.value }}</strong>
            <span class="today-metric__label">{{ metric.label }}</span>
          </li>
        </ul>
      </section>

      <RouterLink class="home-plan" :to="ROUTES.STUDENT_GOALS" data-testid="goal-entry-card">
        <span class="home-plan__text">
          <strong class="home-plan__title">{{ DASHBOARD_TEXT.planTitle }}</strong>
          <span class="home-plan__desc">{{ DASHBOARD_TEXT.planDesc }}</span>
        </span>
        <span class="home-plan__action" data-testid="goal-entry-action">{{ planActionText }}</span>
      </RouterLink>

      <section class="home-card" aria-labelledby="skills-title" data-testid="skill-overview">
        <h2 id="skills-title" class="home-card__title">{{ DASHBOARD_TEXT.skillTitle }}</h2>
        <div class="skill-grid">
          <RouterLink
            v-for="stat in skillStats"
            :key="stat.skill"
            class="skill-card"
            :to="skillPracticeRoute(stat.skill)"
            :data-testid="`skill-card-${stat.skill}`"
          >
            <span class="skill-card__icon" aria-hidden="true">{{ stat.icon }}</span>
            <strong class="skill-card__label">{{ stat.label }}</strong>
            <span class="skill-card__meta">{{ stat.answeredText }}</span>
            <span class="skill-card__meta">{{ stat.accuracyText }}</span>
          </RouterLink>
        </div>
      </section>

      <section class="home-card" aria-labelledby="recent-title" data-testid="recent-sessions">
        <h2 id="recent-title" class="home-card__title">{{ DASHBOARD_TEXT.recentTitle }}</h2>
        <div v-if="recentSessions.length === 0" class="home-empty" data-testid="recent-empty">
          <p class="home-empty__text">{{ DASHBOARD_TEXT.recentEmpty }}</p>
          <RouterLink
            class="home-link"
            :to="ROUTES.STUDENT_PRACTICE"
            data-testid="recent-empty-action"
          >
            {{ DASHBOARD_TEXT.recentEmptyAction }}
          </RouterLink>
        </div>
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
                {{ paperSkillLabel(session.skill) }} · {{ recentScoreText(session) }} ·
                {{ formatDateTime(session.submittedAt) }}
              </span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </template>

    <section
      id="account"
      class="home-account"
      aria-labelledby="account-title"
      data-testid="account-card"
    >
      <div class="home-account__info">
        <h2 id="account-title" class="home-account__title">
          {{ DASHBOARD_TEXT.accountTitle }}
        </h2>
        <div class="account-rows">
          <div class="account-row">
            <span>{{ DASHBOARD_TEXT.accountEmail }}</span>
            <span data-testid="account-email">{{ accountEmail }}</span>
          </div>
          <div class="account-row">
            <span>{{ DASHBOARD_TEXT.accountRole }}</span>
            <span class="account-badge" data-testid="role">{{ accountRole }}</span>
          </div>
          <div class="account-row">
            <span>{{ DASHBOARD_TEXT.accountCreatedAt }}</span>
            <span data-testid="account-created-at">{{ accountCreatedAt }}</span>
          </div>
          <div class="account-row">
            <span>{{ DASHBOARD_TEXT.accountTimezone }}</span>
            <span data-testid="account-timezone">{{ accountTimezone }}</span>
          </div>
        </div>
      </div>
      <div class="home-account__actions">
        <RouterLink
          class="home-account__link"
          :to="ROUTES.CHANGE_PASSWORD"
          data-testid="home-change-password"
        >
          {{ DASHBOARD_TEXT.changePassword }}
        </RouterLink>
        <AppButton
          type="button"
          variant="secondary"
          class="home-account__logout"
          data-testid="home-logout"
          :loading="auth.isLoading"
          @click="onLogout"
        >
          {{ DASHBOARD_TEXT.logout }}
        </AppButton>
      </div>
    </section>
  </main>
</template>

<style scoped>
.student-home {
  display: grid;
  gap: var(--space-5);
  width: 100%;
}

.home-greeting {
  display: grid;
  gap: 0.2rem;
}

.home-greeting__title {
  margin: 0;
  font-size: clamp(1.35rem, 3vw, 1.8rem);
  letter-spacing: -0.02em;
}

.home-greeting__date {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.home-greeting__goal {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
}

.home-card {
  display: grid;
  gap: var(--space-4);
  padding: clamp(1.1rem, 2.5vw, 1.6rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.home-card--state {
  justify-items: start;
  color: var(--color-text-muted);
  box-shadow: none;
}

.home-card__title {
  margin: 0;
  font-size: 1.05rem;
}

.home-error-text {
  margin: 0;
  color: var(--color-text-muted);
}

.home-retry {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.today-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  padding: 0;
  margin: 0;
  list-style: none;
}

.today-metric {
  display: grid;
  gap: 0.25rem;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  text-align: center;
}

.today-metric__value {
  color: var(--color-text);
  font-size: 1.2rem;
}

.today-metric__label {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
}

.home-plan {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  padding: clamp(1rem, 2.5vw, 1.4rem);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text);
  text-decoration: none;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.home-plan:hover {
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-soft);
  text-decoration: none;
}

.home-plan__text {
  display: grid;
  gap: 0.2rem;
  min-width: 0;
}

.home-plan__title {
  color: var(--color-primary);
  font-size: 1rem;
}

.home-plan__desc {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.home-plan__action {
  flex: 0 0 auto;
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 700;
  white-space: nowrap;
}

.skill-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(9.5rem, 1fr));
  gap: var(--space-3);
}

.skill-card {
  display: grid;
  gap: 0.25rem;
  padding: var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  text-decoration: none;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease;
}

.skill-card:hover {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  text-decoration: none;
}

.skill-card__icon {
  font-size: 1.2rem;
}

.skill-card__label {
  font-size: 0.98rem;
}

.skill-card__meta {
  color: var(--color-text-muted);
  font-size: 0.82rem;
}

.home-empty {
  display: grid;
  gap: var(--space-3);
  justify-items: start;
}

.home-empty__text {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.92rem;
}

.home-link {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0.45rem 0.95rem;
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
  background: var(--color-surface);
  text-decoration: none;
}

.recent-list {
  display: grid;
  gap: var(--space-3);
  padding: 0;
  margin: 0;
  list-style: none;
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
  border-radius: var(--radius-sm);
  color: var(--color-text);
  text-decoration: none;
}

.recent-link:hover {
  background: var(--color-primary-soft);
  text-decoration: none;
}

.recent-link__title {
  font-size: 0.95rem;
  font-weight: 600;
}

.recent-link__tag {
  display: inline-block;
  margin-left: 0.4rem;
  padding: 0.05rem 0.4rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.72rem;
  font-weight: 600;
  vertical-align: 0.1rem;
}

.recent-link__meta {
  color: var(--color-text-muted);
  font-size: 0.85rem;
}

.home-account {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
  align-items: flex-end;
  justify-content: space-between;
  padding-top: var(--space-4);
  border-top: 1px solid var(--color-border);
}

.home-account__info {
  display: grid;
  gap: var(--space-3);
  min-width: 0;
}

.home-account__title {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.95rem;
}

.account-rows {
  display: grid;
  gap: 0.45rem;
}

.account-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  justify-content: space-between;
  max-width: 26rem;
  font-size: 0.9rem;
}

.account-row span:first-child {
  color: var(--color-text-subtle);
}

.account-badge {
  display: inline-block;
  padding: 0.1rem 0.5rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
}

.home-account__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.home-account__link {
  display: inline-flex;
  align-items: center;
  padding: 0.45rem 0.75rem;
  color: var(--color-text-muted);
  border-radius: var(--radius-sm);
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
}

.home-account__link:hover {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  text-decoration: none;
}

.home-account__logout {
  width: auto;
  padding: 0.45rem 0.9rem;
  font-size: 0.88rem;
}

@media (max-width: 639px) {
  .today-grid {
    grid-template-columns: 1fr;
  }
}
</style>
