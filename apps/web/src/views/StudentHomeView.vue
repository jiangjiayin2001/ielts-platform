<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { fetchPracticeHistory, type PracticeHistoryItem } from '../api/practice'
import type { VocabularyProgressData } from '../api/types'
import { getVocabularyProgress } from '../api/vocabulary'
import { skillLabel } from '../constants/practice'
import { roleLabel } from '../constants/roles'
import { ROUTES } from '../constants/routes'
import { useAuthStore } from '../stores/auth'
import { EMPTY_PLACEHOLDER, formatTimezone } from '../utils/format'

const HISTORY_LIMIT = 20
const UNAVAILABLE_TEXT = '暂时取不到数据，可稍后刷新'
const NO_MOCK_RECORD_TEXT = '还没有模考记录'
const LOADING_TEXT = '加载中…'

const auth = useAuthStore()

const accountEmail = computed(() => auth.user?.email ?? EMPTY_PLACEHOLDER)
const accountTimezone = computed(() => {
  const user = auth.user
  return user && 'timezone' in user ? formatTimezone(user.timezone) : EMPTY_PLACEHOLDER
})
const accountRole = computed(() => roleLabel(auth.role))

const vocabularyProgress = ref<VocabularyProgressData | null>(null)
const vocabularyLoading = ref(true)
const vocabularyError = ref(false)
const historyItems = ref<PracticeHistoryItem[]>([])
const historyLoading = ref(true)
const historyError = ref(false)

/**
 * 整卷模考套数口径：优先按历史记录的 paperId 去重计数；
 * 接口没有 paperId 时，退回按标题含「整卷」的记录去重计数；
 * 两者都取不到时按历史记录数近似（旧接口没有区分整卷与套题的能力）。
 */
function countWholePaperMocks(items: PracticeHistoryItem[]): number {
  const paperIds = items
    .map((item) => item.paperId)
    .filter((paperId): paperId is string => Boolean(paperId))
  if (paperIds.length > 0) return new Set(paperIds).size

  const wholePaperTitles = items
    .filter((item) => item.questionSetTitle?.includes('整卷'))
    .map((item) => item.questionSetTitle)
  if (wholePaperTitles.length > 0) return new Set(wholePaperTitles).size

  return items.length
}

const vocabularyText = computed(() => {
  if (vocabularyLoading.value) return LOADING_TEXT
  if (vocabularyError.value) return UNAVAILABLE_TEXT
  const progress = vocabularyProgress.value
  if (!progress) return '暂无记录'
  return `今日已背 ${progress.todayReviewedCount} / 已掌握 ${progress.masteredCount}`
})

const mockExamText = computed(() => {
  if (historyLoading.value) return LOADING_TEXT
  if (historyError.value) return UNAVAILABLE_TEXT
  return `已完成整卷模考 ${countWholePaperMocks(historyItems.value)} 套`
})

const latestHistoryItem = computed<PracticeHistoryItem | null>(() => {
  const items = historyItems.value
  if (items.length === 0) return null
  return items.reduce((latest, item) => {
    const latestTime = new Date(latest.submittedAt).getTime()
    const itemTime = new Date(item.submittedAt).getTime()
    if (Number.isNaN(itemTime)) return latest
    if (Number.isNaN(latestTime) || itemTime > latestTime) return item
    return latest
  })
})

const latestScoreText = computed(() => {
  if (historyLoading.value) return LOADING_TEXT
  if (historyError.value) return UNAVAILABLE_TEXT
  const item = latestHistoryItem.value
  if (!item) return NO_MOCK_RECORD_TEXT

  const parts: string[] = []
  if (item.skill) parts.push(skillLabel(item.skill))
  if (item.scorePercent === null) {
    parts.push('待评分')
  } else {
    parts.push(`得分 ${item.correctCount} / ${item.totalQuestions}`)
    parts.push(`正确率 ${item.scorePercent}%`)
  }
  return parts.join(' · ')
})

const learningMetrics = computed(() => [
  { key: 'vocabulary', label: '词汇', value: vocabularyText.value },
  { key: 'mockExam', label: '模考', value: mockExamText.value },
  { key: 'latestScore', label: '最近成绩', value: latestScoreText.value },
])

async function loadOverview(): Promise<void> {
  vocabularyLoading.value = true
  historyLoading.value = true
  vocabularyError.value = false
  historyError.value = false

  const vocabularyTask = getVocabularyProgress()
    .then((data) => {
      vocabularyProgress.value = data
    })
    .catch(() => {
      vocabularyError.value = true
    })
    .finally(() => {
      vocabularyLoading.value = false
    })

  const historyTask = fetchPracticeHistory(HISTORY_LIMIT)
    .then((data) => {
      historyItems.value = data.items ?? []
    })
    .catch(() => {
      historyError.value = true
    })
    .finally(() => {
      historyLoading.value = false
    })

  await Promise.all([vocabularyTask, historyTask])
}

// 登录与注册响应只带 UserSummary，按需向 /me 补全时区等资料，避免账号卡片显示「—」。
onMounted(() => {
  if (!('timezone' in (auth.user ?? {}))) {
    void auth.loadMe().catch(() => undefined)
  }
  void loadOverview()
})
</script>

<template>
  <main class="student-home">
    <header class="student-home__header">
      <h1 class="auth-title">个人学习空间</h1>
    </header>

    <section class="home-card" aria-labelledby="account-title" data-testid="account-card">
      <h2 id="account-title" class="home-card__title">我的账号</h2>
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

    <section class="home-card" aria-labelledby="overview-title" data-testid="overview-card">
      <h2 id="overview-title" class="home-card__title">学习概览</h2>
      <div class="metric-grid">
        <div
          v-for="metric in learningMetrics"
          :key="metric.key"
          class="metric-card"
          :data-testid="`metric-${metric.key}`"
        >
          <span class="metric-label">{{ metric.label }}</span>
          <strong class="metric-value" data-testid="metric-value">{{ metric.value }}</strong>
        </div>
      </div>
      <RouterLink
        class="home-action"
        :to="ROUTES.STUDENT_PRACTICE"
        data-testid="overview-practice-link"
      >
        去真题模拟做一套
      </RouterLink>
    </section>
  </main>
</template>

<style scoped>
.student-home {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 52rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.student-home__header {
  display: grid;
  gap: 0.2rem;
}

.home-card {
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.home-card__title {
  margin: 0;
  font-size: 1.1rem;
}

.home-card .dashboard-meta {
  margin: 0;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr));
  gap: 0.85rem;
}

.metric-card {
  display: grid;
  gap: 0.4rem;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.metric-label {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.metric-value {
  color: var(--color-text-muted);
  font-size: 1.05rem;
  line-height: 1.4;
}

.home-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  justify-self: start;
  padding: 0.65rem 1rem;
  color: var(--color-on-accent, #fff);
  font-weight: 600;
  text-decoration: none;
  background: var(--color-accent, #4f46e5);
  border-radius: var(--radius-md);
}

.home-action:hover {
  background: var(--color-accent-strong, #4338ca);
}
</style>
