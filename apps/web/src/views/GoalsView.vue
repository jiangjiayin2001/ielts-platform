<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'

import { getGoals, updateGoals } from '../api/goals'
import { ApiClientError } from '../api/http'
import type { LearningGoals, UpdateGoalsRequest } from '../api/types'
import AppButton from '../components/AppButton.vue'
import {
  DAILY_MINUTES_MAX,
  DAILY_MINUTES_MIN,
  DAILY_MINUTE_PRESETS,
  GOAL_FIELD_META,
  GOAL_SCORE_VALUES,
} from '../constants/dashboard'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../constants/errorCodes'
import { formatDateTime } from '../utils/format'

type ScoreField =
  'targetOverall' | 'targetListening' | 'targetReading' | 'targetWriting' | 'targetSpeaking'

const CUSTOM_DAILY = 'custom'
const DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/
const DAILY_RANGE_ERROR = '每日可学时长需为 15 到 720 分钟之间的整数'
const DAILY_REQUIRED_ERROR = '请填写每日可学时长（15–720 分钟）'
const EXAM_DATE_ERROR = '请选择有效的考试日期'
const PAST_EXAM_DATE_ERROR = '考试日期不能早于今天，请选择今天或之后的日期'

const scoreOptions = GOAL_SCORE_VALUES.map((value) => ({
  value: value.toFixed(1),
  label: value.toFixed(1),
}))

const dailyPresetOptions = DAILY_MINUTE_PRESETS.map((minutes) => ({
  value: String(minutes),
  label: `${minutes} 分钟`,
}))

const form = reactive<Record<ScoreField, string>>({
  targetOverall: '',
  targetListening: '',
  targetReading: '',
  targetWriting: '',
  targetSpeaking: '',
})
const examDate = ref('')
const dailyPreset = ref('')
const customDaily = ref('')

const isLoading = ref(true)
const loadError = ref('')
const isSaving = ref(false)
const formError = ref('')
const fieldErrors = ref<Record<string, string>>({})
const savedNotice = ref('')
const lastUpdatedAt = ref<string | null>(null)

function parseExamDate(value: string): Date | null {
  const match = DATE_PATTERN.exec(value)
  if (!match) return null
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  const date = new Date(year, month - 1, day)
  if (
    Number.isNaN(date.getTime()) ||
    date.getFullYear() !== year ||
    date.getMonth() !== month - 1 ||
    date.getDate() !== day
  ) {
    return null
  }
  return date
}

const daysUntilExam = computed<number | null>(() => {
  const exam = parseExamDate(examDate.value)
  if (!exam) return null
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  return Math.round((exam.getTime() - today.getTime()) / 86_400_000)
})

/** 考试日期最早只能选今天（本地时区的 YYYY-MM-DD），避免设成过去的时间。 */
const minExamDate = computed(() => {
  const now = new Date()
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
})

const countdownText = computed(() => {
  const days = daysUntilExam.value
  if (days === null) return '还没填考试日期'
  if (days >= 0) return `距离考试还有 ${days} 天`
  return '考试日期已过期，请重新设置'
})

const updatedText = computed(() => {
  if (!lastUpdatedAt.value) return ''
  return `上次保存：${formatDateTime(lastUpdatedAt.value)}`
})

function applyGoals(goals: LearningGoals): void {
  for (const meta of GOAL_FIELD_META) {
    const value = goals[meta.key]
    form[meta.key] = value === null || value === undefined ? '' : value.toFixed(1)
  }
  examDate.value = goals.examDate ?? ''
  const minutes = goals.dailyMinutes
  if (minutes === null || minutes === undefined) {
    dailyPreset.value = ''
    customDaily.value = ''
  } else if (DAILY_MINUTE_PRESETS.includes(minutes)) {
    dailyPreset.value = String(minutes)
    customDaily.value = ''
  } else {
    dailyPreset.value = CUSTOM_DAILY
    customDaily.value = String(minutes)
  }
  lastUpdatedAt.value = goals.updatedAt
}

function clearAll(): void {
  for (const meta of GOAL_FIELD_META) {
    form[meta.key] = ''
  }
  examDate.value = ''
  dailyPreset.value = ''
  customDaily.value = ''
  fieldErrors.value = {}
  formError.value = ''
  savedNotice.value = ''
}

function parseScoreField(field: ScoreField): { value: number | null; valid: boolean } {
  const raw = form[field].trim()
  if (raw === '') return { value: null, valid: true }
  const value = Number(raw)
  const inRange = Number.isFinite(value) && value >= 0 && value <= 9
  const onStep = Number.isInteger(value * 2)
  if (!inRange || !onStep) return { value: null, valid: false }
  return { value, valid: true }
}

function parseDailyMinutes(): { value: number | null; error: string | null } {
  if (dailyPreset.value === '') return { value: null, error: null }
  if (dailyPreset.value !== CUSTOM_DAILY) {
    return { value: Number(dailyPreset.value), error: null }
  }
  const raw = String(customDaily.value ?? '').trim()
  if (raw === '') return { value: null, error: DAILY_REQUIRED_ERROR }
  if (!/^\d+$/.test(raw)) return { value: null, error: DAILY_RANGE_ERROR }
  const minutes = Number(raw)
  if (minutes < DAILY_MINUTES_MIN || minutes > DAILY_MINUTES_MAX) {
    return { value: null, error: DAILY_RANGE_ERROR }
  }
  return { value: minutes, error: null }
}

async function loadGoals(): Promise<void> {
  isLoading.value = true
  loadError.value = ''
  try {
    applyGoals(await getGoals())
  } catch (error) {
    loadError.value =
      error instanceof ApiClientError
        ? error.message
        : formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
  } finally {
    isLoading.value = false
  }
}

async function saveGoals(): Promise<void> {
  if (isSaving.value) return
  fieldErrors.value = {}
  formError.value = ''
  savedNotice.value = ''

  const errors: Record<string, string> = {}
  const payload: UpdateGoalsRequest = {
    targetOverall: null,
    targetListening: null,
    targetReading: null,
    targetWriting: null,
    targetSpeaking: null,
    examDate: null,
    dailyMinutes: null,
  }
  for (const meta of GOAL_FIELD_META) {
    const parsed = parseScoreField(meta.key)
    if (!parsed.valid) {
      errors[meta.key] = '分数需在 0 到 9 之间，且以 0.5 为步进'
    } else {
      payload[meta.key] = parsed.value
    }
  }

  const trimmedDate = examDate.value.trim()
  if (trimmedDate === '') {
    payload.examDate = null
  } else if (parseExamDate(trimmedDate) === null) {
    errors.examDate = EXAM_DATE_ERROR
  } else if (trimmedDate < minExamDate.value) {
    errors.examDate = PAST_EXAM_DATE_ERROR
  } else {
    payload.examDate = trimmedDate
  }

  const daily = parseDailyMinutes()
  if (daily.error) {
    errors.dailyMinutes = daily.error
  } else {
    payload.dailyMinutes = daily.value
  }

  if (Object.keys(errors).length > 0) {
    fieldErrors.value = errors
    formError.value = '有些内容需要再检查一下'
    return
  }

  isSaving.value = true
  try {
    const saved = await updateGoals(payload)
    applyGoals(saved)
    savedNotice.value = '已保存'
  } catch (error) {
    if (error instanceof ApiClientError) {
      const mapped = mapFieldErrors(error.details)
      fieldErrors.value = mapped
      formError.value = Object.keys(mapped).length > 0 ? '有些内容需要再检查一下' : error.message
    } else {
      formError.value = formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
    }
  } finally {
    isSaving.value = false
  }
}

onMounted(() => {
  void loadGoals()
})
</script>

<template>
  <main class="goals-page">
    <header class="goals-page__header">
      <p class="auth-eyebrow">学员空间</p>
      <h1 class="auth-title">学习目标</h1>
      <p class="goals-page__subtitle">定下目标分数和考试日期，仪表盘会帮你盯住每天的进度。</p>
    </header>

    <section class="goals-countdown" aria-live="polite" data-testid="goals-countdown">
      <span class="goals-countdown__label">考试倒计时</span>
      <strong class="goals-countdown__value" data-testid="goals-countdown-text">
        {{ countdownText }}
      </strong>
      <span v-if="examDate" class="goals-countdown__date" data-testid="goals-exam-date-text">
        考试日期：{{ examDate }}
      </span>
    </section>

    <section
      v-if="isLoading"
      class="goals-card goals-card--state"
      role="status"
      data-testid="goals-loading"
    >
      正在读取你的学习目标…
    </section>

    <section
      v-else-if="loadError"
      class="goals-card goals-card--state"
      role="alert"
      data-testid="goals-load-error"
    >
      <p>{{ loadError }}</p>
      <AppButton type="button" variant="secondary" data-testid="goals-retry" @click="loadGoals">
        重新读取
      </AppButton>
    </section>

    <form v-else class="goals-card" data-testid="goals-form" @submit.prevent="saveGoals">
      <div class="goals-grid">
        <label v-for="meta in GOAL_FIELD_META" :key="meta.key" class="app-field">
          <span class="app-field__label">{{ meta.label }}</span>
          <select
            v-model="form[meta.key]"
            class="app-field__input"
            :data-testid="`goal-${meta.key}`"
          >
            <option value="">未设置</option>
            <option v-for="option in scoreOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
          </select>
          <span v-if="fieldErrors[meta.key]" class="app-field__error">
            {{ fieldErrors[meta.key] }}
          </span>
        </label>

        <label class="app-field">
          <span class="app-field__label">考试日期</span>
          <input
            v-model="examDate"
            class="app-field__input"
            type="date"
            :min="minExamDate"
            data-testid="goal-exam-date"
          />
          <span v-if="fieldErrors.examDate" class="app-field__error">
            {{ fieldErrors.examDate }}
          </span>
        </label>

        <label class="app-field">
          <span class="app-field__label">每日可学时长</span>
          <select v-model="dailyPreset" class="app-field__input" data-testid="goal-daily-preset">
            <option value="">未设置</option>
            <option v-for="option in dailyPresetOptions" :key="option.value" :value="option.value">
              {{ option.label }}
            </option>
            <option :value="CUSTOM_DAILY">其他时长…</option>
          </select>
          <input
            v-if="dailyPreset === CUSTOM_DAILY"
            v-model="customDaily"
            class="app-field__input"
            type="number"
            min="15"
            max="720"
            step="1"
            placeholder="填写 15 到 720 之间的分钟数"
            data-testid="goal-daily-custom"
          />
          <span class="app-field__hint">可以选常用时长，也可以选「其他时长」自己填分钟数。</span>
          <span v-if="fieldErrors.dailyMinutes" class="app-field__error">
            {{ fieldErrors.dailyMinutes }}
          </span>
        </label>
      </div>

      <p class="goals-tip">所有项目都可以留空，全部留空保存就会清空学习目标。</p>

      <p v-if="formError" class="form-alert" role="alert" data-testid="goals-form-error">
        {{ formError }}
      </p>
      <p v-if="savedNotice" class="goals-saved" role="status" data-testid="goals-saved">
        {{ savedNotice }}
      </p>
      <p v-if="updatedText" class="goals-updated" data-testid="goals-updated">
        {{ updatedText }}
      </p>

      <div class="goals-actions">
        <AppButton type="submit" :loading="isSaving" data-testid="goals-save"> 保存目标 </AppButton>
        <AppButton type="button" variant="secondary" data-testid="goals-clear" @click="clearAll">
          清空所有字段
        </AppButton>
      </div>
    </form>
  </main>
</template>

<style scoped>
.goals-page {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 54rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.goals-page__header {
  display: grid;
  gap: var(--space-1);
}

.goals-page__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
  line-height: 1.6;
}

.goals-countdown {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-4);
  align-items: baseline;
  padding: var(--space-4) var(--space-5);
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.goals-countdown__label {
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
}

.goals-countdown__value {
  color: var(--color-primary);
  font-size: 1.15rem;
}

.goals-countdown__date {
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.goals-card {
  display: grid;
  gap: var(--space-4);
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.goals-card--state {
  justify-items: start;
  color: var(--color-text-muted);
}

.goals-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr));
  gap: var(--space-4);
}

.goals-tip {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
  line-height: 1.5;
}

.goals-saved {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  color: var(--color-success);
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
  font-weight: 600;
}

.goals-updated {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.goals-actions {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr));
  gap: var(--space-3);
}
</style>
