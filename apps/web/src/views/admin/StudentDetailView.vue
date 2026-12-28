<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'

import { adminApi } from '../../api/admin'
import { ApiClientError } from '../../api/http'
import type { PracticeHistoryItem } from '../../api/practice'
import type { StudentDetail, StudentStatus } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import StudentStatusDialog, {
  type StudentStatusTarget,
} from '../../components/StudentStatusDialog.vue'
import {
  STUDENT_STATUS_ACTIVE,
  STUDENT_STATUS_LABELS,
  STUDENT_STATUS_SUSPENDED,
} from '../../constants/admin'
import { ERROR_CODES, formatErrorMessage } from '../../constants/errorCodes'
import { isPaperHistoryRecord } from '../../constants/papers'
import { skillLabel } from '../../constants/practice'
import { roleLabel } from '../../constants/roles'
import {
  EMPTY_PLACEHOLDER,
  formatDateTime,
  formatElapsedSeconds,
  formatLocale,
  formatTimezone,
} from '../../utils/format'

const route = useRoute()

const student = ref<StudentDetail | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const notFound = ref(false)
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const historyItems = ref<PracticeHistoryItem[]>([])
const historyLoading = ref(false)
const historyError = ref('')

const statusTarget = ref<StudentStatusTarget | null>(null)
const statusSubmitting = ref(false)
const statusError = ref('')

const studentId = computed(() => {
  const raw = route.params.id
  return typeof raw === 'string' ? raw : ''
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function isStudentNotFound(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.STUDENT_NOT_FOUND || error.status === 404)
  )
}

function historyKindLabel(item: PracticeHistoryItem): string | null {
  if (
    item.recordKind === 'PAPER' ||
    (item.recordKind === undefined && isPaperHistoryRecord(item))
  ) {
    return '整卷模拟'
  }
  if (item.recordKind === 'QUESTION_SET' || item.paperId === null) return '单组练习'
  return null
}

function historyTitle(item: PracticeHistoryItem): string {
  if (item.paperId && item.paperTitle) return item.paperTitle
  return item.questionSetTitle
}

async function loadPracticeHistory(id: string): Promise<void> {
  historyLoading.value = true
  historyError.value = ''
  try {
    const data = await adminApi.getStudentPracticeHistory(id)
    historyItems.value = data.items
  } catch (error) {
    historyItems.value = []
    historyError.value = toErrorMessage(error)
  } finally {
    historyLoading.value = false
  }
}

function retryPracticeHistory(): void {
  if (studentId.value) void loadPracticeHistory(studentId.value)
}

async function loadStudent(): Promise<void> {
  const id = studentId.value
  if (!id) {
    notFound.value = true
    isLoading.value = false
    return
  }
  isLoading.value = true
  loadError.value = ''
  notFound.value = false
  historyItems.value = []
  historyError.value = ''
  try {
    student.value = await adminApi.getStudent(id)
    await loadPracticeHistory(id)
  } catch (error) {
    student.value = null
    if (isStudentNotFound(error)) {
      notFound.value = true
    } else {
      loadError.value = toErrorMessage(error)
    }
  } finally {
    isLoading.value = false
  }
}

watch(
  studentId,
  (id) => {
    if (id) void loadStudent()
  },
  { immediate: true },
)

function openStatusDialog(): void {
  if (!student.value) return
  statusError.value = ''
  statusTarget.value = {
    id: student.value.id,
    displayName: student.value.displayName,
    status: student.value.status,
  }
}

function closeStatusDialog(): void {
  if (statusSubmitting.value) return
  statusTarget.value = null
  statusError.value = ''
}

function isStatusConflict(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.STUDENT_STATUS_CONFLICT || error.status === 409)
  )
}

async function submitStatus(payload: {
  status: StudentStatus
  reason?: string
  expectedStatus: StudentStatus
}): Promise<void> {
  const target = statusTarget.value
  if (!target || statusSubmitting.value) return
  statusSubmitting.value = true
  statusError.value = ''
  try {
    const updated = await adminApi.updateStudentStatus(target.id, {
      status: payload.status,
      ...(payload.reason ? { reason: payload.reason } : {}),
      expectedStatus: payload.expectedStatus,
    })
    student.value = updated
    statusTarget.value = null
    noticeKind.value = 'success'
    notice.value =
      payload.status === STUDENT_STATUS_SUSPENDED ? '已停用该学员账号' : '已启用该学员账号'
  } catch (error) {
    if (isStatusConflict(error)) {
      // 别人已改了状态：关闭弹窗、展示错误码映射文案，并重新拉取该学员详情。
      statusTarget.value = null
      statusError.value = ''
      noticeKind.value = 'error'
      notice.value = formatErrorMessage(ERROR_CODES.STUDENT_STATUS_CONFLICT)
      await loadStudent()
      return
    }
    if (isStudentNotFound(error)) {
      statusTarget.value = null
      student.value = null
      notFound.value = true
      return
    }
    statusError.value = toErrorMessage(error)
  } finally {
    statusSubmitting.value = false
  }
}
</script>

<template>
  <main class="detail-page">
    <section
      v-if="isLoading"
      class="detail-card state-block"
      role="status"
      data-testid="detail-loading"
    >
      正在加载学员信息…
    </section>

    <section
      v-else-if="notFound"
      class="detail-card state-block"
      role="alert"
      data-testid="student-not-found"
    >
      <p class="auth-eyebrow">没有找到</p>
      <h1 class="auth-title">未找到学员</h1>
      <p class="auth-subtitle" data-testid="not-found-message">该学员不存在或已被移除</p>
    </section>

    <section
      v-else-if="loadError"
      class="detail-card state-block"
      role="alert"
      data-testid="detail-error"
    >
      <span>{{ loadError }}</span>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="detail-retry"
        @click="loadStudent"
      >
        重试
      </AppButton>
    </section>

    <template v-else-if="student">
      <section class="detail-card" aria-labelledby="student-detail-title">
        <header class="detail-header">
          <div>
            <p class="auth-eyebrow">学员详情</p>
            <h1 id="student-detail-title" class="auth-title" data-testid="detail-displayName">
              {{ student.displayName }}
            </h1>
          </div>
          <div class="detail-header__actions">
            <span
              class="status-badge"
              :class="`status-badge--${student.status.toLowerCase()}`"
              data-testid="detail-status"
            >
              {{ STUDENT_STATUS_LABELS[student.status] }}
            </span>
            <AppButton
              type="button"
              variant="secondary"
              class="inline-button"
              data-testid="detail-toggle-status"
              @click="openStatusDialog"
            >
              {{ student.status === STUDENT_STATUS_ACTIVE ? '停用' : '启用' }}
            </AppButton>
          </div>
        </header>

        <p
          v-if="notice"
          class="page-notice"
          :class="`page-notice--${noticeKind}`"
          :role="noticeKind === 'error' ? 'alert' : 'status'"
          data-testid="detail-notice"
        >
          {{ notice }}
        </p>

        <dl class="detail-grid">
          <div class="detail-row">
            <dt>邮箱（部分隐藏）</dt>
            <dd data-testid="detail-emailMasked">{{ student.emailMasked }}</dd>
          </div>
          <div class="detail-row">
            <dt>角色</dt>
            <dd data-testid="detail-role">{{ roleLabel(student.role) }}</dd>
          </div>
          <div class="detail-row">
            <dt>时区</dt>
            <dd data-testid="detail-timezone">{{ formatTimezone(student.timezone) }}</dd>
          </div>
          <div class="detail-row">
            <dt>语言</dt>
            <dd data-testid="detail-locale">{{ formatLocale(student.locale) }}</dd>
          </div>
          <div class="detail-row">
            <dt>注册时间</dt>
            <dd data-testid="detail-createdAt">{{ formatDateTime(student.createdAt) }}</dd>
          </div>
          <div class="detail-row">
            <dt>最近登录</dt>
            <dd data-testid="detail-lastLoginAt">
              {{ student.lastLoginAt ? formatDateTime(student.lastLoginAt) : EMPTY_PLACEHOLDER }}
            </dd>
          </div>
          <div class="detail-row">
            <dt>当前有效登录数</dt>
            <dd data-testid="detail-activeSessionCount">{{ student.activeSessionCount }}</dd>
          </div>
        </dl>
      </section>

      <section class="detail-card" aria-labelledby="practice-history-title">
        <h2 id="practice-history-title" class="section-title">练习记录</h2>

        <p
          v-if="historyLoading"
          class="history-meta"
          role="status"
          data-testid="student-history-loading"
        >
          正在加载练习记录…
        </p>
        <div
          v-else-if="historyError"
          class="history-error"
          role="alert"
          data-testid="student-history-error"
        >
          <span>{{ historyError }}</span>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="student-history-retry"
            @click="retryPracticeHistory"
          >
            重试
          </AppButton>
        </div>
        <p
          v-else-if="historyItems.length === 0"
          class="history-empty"
          data-testid="student-history-empty"
        >
          这个学员还没有提交过练习
        </p>
        <ul v-else class="history-list" data-testid="student-history-list">
          <li
            v-for="item in historyItems"
            :key="item.sessionId"
            class="history-item"
            data-testid="student-history-item"
          >
            <div class="history-item__main">
              <strong>{{ historyTitle(item) }}</strong>
              <span
                v-if="historyKindLabel(item)"
                class="history-kind"
                data-testid="student-history-kind"
              >
                {{ historyKindLabel(item) }}
              </span>
              <p class="history-meta">
                <template v-if="item.skill">{{ skillLabel(item.skill) }} · </template>
                提交时间：{{ formatDateTime(item.submittedAt) }}
              </p>
            </div>
            <div class="history-item__stats">
              <span
                v-if="item.scorePercent === null"
                class="history-score"
                data-testid="student-history-pending"
              >
                待评分
              </span>
              <template v-else>
                <span class="history-score" data-testid="student-history-score">
                  得分 {{ item.correctCount }} / {{ item.totalQuestions }}
                </span>
                <span class="history-meta">正确率 {{ item.scorePercent }}%</span>
              </template>
              <span class="history-meta">
                用时 {{ formatElapsedSeconds(item.elapsedSeconds) }}
              </span>
            </div>
          </li>
        </ul>
      </section>
    </template>

    <StudentStatusDialog
      :student="statusTarget"
      :loading="statusSubmitting"
      :error="statusError"
      @close="closeStatusDialog"
      @submit="submitStatus"
    />
  </main>
</template>

<style scoped>
.detail-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 56rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.detail-card {
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.detail-header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
}

.detail-header__actions {
  display: flex;
  gap: 0.75rem;
  align-items: center;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.state-block {
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.detail-grid {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 1.1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.detail-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  justify-content: space-between;
  font-size: 0.94rem;
}

.detail-row dt {
  color: var(--color-text-subtle);
}

.detail-row dd {
  margin: 0;
  font-weight: 600;
}

.section-title {
  margin: 0;
  font-size: 1.1rem;
}

.history-list {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.history-item {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  padding: 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.history-item__main {
  display: grid;
  gap: 0.25rem;
}

.history-item__stats {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem 1rem;
  align-items: baseline;
}

.history-score {
  font-weight: 600;
}

.history-meta {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.88rem;
}

.history-kind {
  display: inline-block;
  justify-self: start;
  padding: 0.12rem 0.5rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.76rem;
  font-weight: 700;
}

.history-empty {
  margin: 0;
  padding: 1.25rem 1rem;
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  text-align: center;
}

.history-error {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  margin: 0;
  padding: 0.75rem 1rem;
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
}

.status-badge {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
}

.status-badge--active {
  background: #ecfdf3;
  color: var(--color-success);
}

.status-badge--suspended {
  background: #e2e8f0;
  color: #475569;
}

.page-notice {
  margin: 0;
  padding: 0.75rem 0.9rem;
  background: #ecfdf3;
  border: 1px solid rgba(22, 101, 52, 0.2);
  border-radius: var(--radius-sm);
  color: var(--color-success);
  font-size: 0.92rem;
}

.page-notice--error {
  background: var(--color-danger-soft);
  border: 1px solid rgba(185, 28, 28, 0.2);
  color: var(--color-danger);
}
</style>
