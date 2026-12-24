<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { createQuestionSet, listQuestionSets } from '../../api/adminPractice'
import { ApiClientError } from '../../api/http'
import type {
  AdminPracticeQuestionSetSummary,
  CreateAdminQuestionSetRequest,
} from '../../api/types'
import AdminPracticeCreateDialog from '../../components/AdminPracticeCreateDialog.vue'
import AppButton from '../../components/AppButton.vue'
import {
  ADMIN_PRACTICE_KEYWORD_MAX_LENGTH,
  ADMIN_PRACTICE_LIMIT_OPTIONS,
  ADMIN_PRACTICE_SEARCH_DEBOUNCE_MS,
  ADMIN_PRACTICE_TEXT,
  DEFAULT_ADMIN_PRACTICE_LIMIT,
  adminLicenseStatusLabel,
  adminSkillLabel,
} from '../../constants/practiceAdmin'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import { adminPracticeDetailPath } from '../../constants/routes'
import { formatDateTime } from '../../utils/format'

const items = ref<AdminPracticeQuestionSetSummary[]>([])
const searchInput = ref('')
const keyword = ref('')
const limit = ref<number>(DEFAULT_ADMIN_PRACTICE_LIMIT)
const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')
const createdSetId = ref('')

const createDialogOpen = ref(false)
const creating = ref(false)
const createError = ref('')
const createFieldErrors = ref<Record<string, string>>({})

let latestRequestId = 0
let searchTimer: ReturnType<typeof setTimeout> | null = null

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadQuestionSets(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await listQuestionSets({
      limit: limit.value,
      keyword: keyword.value || undefined,
    })
    if (requestId !== latestRequestId) return
    items.value = data
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function clearSearchTimer(): void {
  if (searchTimer !== null) {
    clearTimeout(searchTimer)
    searchTimer = null
  }
}

function applySearch(): void {
  clearSearchTimer()
  const nextKeyword = searchInput.value.trim()
  if (keyword.value !== nextKeyword) {
    keyword.value = nextKeyword
    void loadQuestionSets()
  }
}

function onSearchInput(): void {
  clearSearchTimer()
  searchTimer = setTimeout(applySearch, ADMIN_PRACTICE_SEARCH_DEBOUNCE_MS)
}

function onSearchEnter(): void {
  applySearch()
}

function onLimitChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isInteger(value) || value < 1) return
  limit.value = value
  void loadQuestionSets()
}

function openCreateDialog(): void {
  createError.value = ''
  createFieldErrors.value = {}
  createDialogOpen.value = true
}

function closeCreateDialog(): void {
  if (creating.value) return
  createDialogOpen.value = false
  createError.value = ''
  createFieldErrors.value = {}
}

async function submitCreate(payload: CreateAdminQuestionSetRequest): Promise<void> {
  if (creating.value) return
  creating.value = true
  createError.value = ''
  createFieldErrors.value = {}
  try {
    const created = await createQuestionSet(payload)
    createdSetId.value = created.id
    createDialogOpen.value = false
    setNotice(ADMIN_PRACTICE_TEXT.createdNotice, 'success')
    await loadQuestionSets()
  } catch (error) {
    createError.value = toErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      createFieldErrors.value = mapFieldErrors(error.details)
    }
  } finally {
    creating.value = false
  }
}

onBeforeUnmount(clearSearchTimer)
void loadQuestionSets()
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">{{ ADMIN_PRACTICE_TEXT.pageTitle }}</h1>
        <p class="admin-page__subtitle">{{ ADMIN_PRACTICE_TEXT.pageSubtitle }}</p>
      </div>
    </header>

    <div
      v-if="notice"
      class="page-notice"
      :class="`page-notice--${noticeKind}`"
      :role="noticeKind === 'error' ? 'alert' : 'status'"
      data-testid="page-notice"
    >
      <span>{{ notice }}</span>
      <RouterLink
        v-if="createdSetId && noticeKind === 'success'"
        class="notice-link"
        :to="adminPracticeDetailPath(createdSetId)"
        data-testid="go-add-questions"
      >
        {{ ADMIN_PRACTICE_TEXT.goAddQuestions }}
      </RouterLink>
    </div>

    <section class="admin-card" aria-label="题库筛选与新建">
      <div class="admin-toolbar">
        <label class="toolbar-field">
          <span class="app-field__label">{{ ADMIN_PRACTICE_TEXT.searchLabel }}</span>
          <input
            v-model="searchInput"
            class="app-field__input"
            type="search"
            name="keyword"
            :maxlength="ADMIN_PRACTICE_KEYWORD_MAX_LENGTH"
            placeholder="输入题目集标题"
            data-testid="search-input"
            @input="onSearchInput"
            @keyup.enter="onSearchEnter"
          />
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_PRACTICE_TEXT.sizeLabel }}</span>
          <select
            class="app-field__input"
            name="limit"
            data-testid="page-size"
            :value="limit"
            @change="onLimitChange"
          >
            <option v-for="size in ADMIN_PRACTICE_LIMIT_OPTIONS" :key="size" :value="size">
              {{ size }} 条
            </option>
          </select>
        </label>

        <div class="toolbar-actions">
          <AppButton
            type="button"
            class="toolbar-button"
            data-testid="create-set-button"
            @click="openCreateDialog"
          >
            {{ ADMIN_PRACTICE_TEXT.createButton }}
          </AppButton>
        </div>
      </div>
    </section>

    <section class="admin-card" aria-label="题目集列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="list-loading">
        {{ ADMIN_PRACTICE_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="state-block state-block--error"
        role="alert"
        data-testid="list-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="retry-button"
          @click="loadQuestionSets"
        >
          {{ ADMIN_PRACTICE_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="empty-state">
        <p class="state-block__text">{{ ADMIN_PRACTICE_TEXT.empty }}</p>
        <AppButton
          type="button"
          class="inline-button"
          data-testid="empty-create-button"
          @click="openCreateDialog"
        >
          {{ ADMIN_PRACTICE_TEXT.createButton }}
        </AppButton>
      </div>

      <div v-else class="table-wrapper">
        <table class="data-table" data-testid="question-set-table">
          <thead>
            <tr>
              <th scope="col">标题</th>
              <th scope="col">技能</th>
              <th scope="col">等级</th>
              <th scope="col">题目数</th>
              <th scope="col">状态</th>
              <th scope="col">创建时间</th>
              <th scope="col" class="col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in items"
              :key="item.id"
              data-testid="question-set-row"
              :data-set-id="item.id"
            >
              <td data-testid="cell-title">{{ item.title }}</td>
              <td data-testid="cell-skill">{{ adminSkillLabel(item.skill) }}</td>
              <td data-testid="cell-level">{{ item.level }}</td>
              <td data-testid="cell-questionCount">{{ item.questionCount }} 题</td>
              <td>
                <span
                  class="status-badge"
                  :class="`status-badge--${item.licenseStatus.toLowerCase()}`"
                  data-testid="cell-licenseStatus"
                >
                  {{ adminLicenseStatusLabel(item.licenseStatus) }}
                </span>
              </td>
              <td data-testid="cell-createdAt">{{ formatDateTime(item.createdAt) }}</td>
              <td class="col-actions">
                <RouterLink
                  class="table-link"
                  :to="adminPracticeDetailPath(item.id)"
                  data-testid="detail-link"
                >
                  {{ ADMIN_PRACTICE_TEXT.view }}
                </RouterLink>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <AdminPracticeCreateDialog
      :open="createDialogOpen"
      :loading="creating"
      :error="createError"
      :field-errors="createFieldErrors"
      @close="closeCreateDialog"
      @submit="submitCreate"
    />
  </main>
</template>

<style scoped>
.admin-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 72rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.admin-page__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: flex-end;
  justify-content: space-between;
}

.admin-page__subtitle {
  margin: 0.5rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
}

.admin-card {
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
  align-items: flex-end;
}

.toolbar-field {
  display: grid;
  flex: 1 1 16rem;
  gap: 0.4rem;
}

.toolbar-field--narrow {
  flex: 0 0 11rem;
}

.toolbar-actions {
  display: flex;
  flex: 0 0 auto;
}

.toolbar-button,
.inline-button {
  width: auto;
  padding: 0.55rem 1.2rem;
}

.page-notice {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  margin: 0;
  padding: 0.75rem 0.9rem;
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
  background: var(--color-success-soft);
  color: var(--color-success);
  font-size: 0.92rem;
}

.page-notice--error {
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
  color: var(--color-danger);
}

.notice-link {
  font-weight: 700;
  text-decoration: underline;
}

.state-block {
  display: grid;
  gap: 0.9rem;
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.state-block__text {
  margin: 0;
}

.table-wrapper {
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 920px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.93rem;
}

.data-table th,
.data-table td {
  padding: 0.75rem 0.6rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  white-space: nowrap;
}

.data-table th {
  color: var(--color-text-subtle);
  font-size: 0.85rem;
  font-weight: 600;
}

.data-table th.col-actions,
.data-table td.col-actions {
  position: sticky;
  right: 0;
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
  box-shadow: -6px 0 10px -8px rgba(15, 23, 42, 0.35);
}

.data-table th.col-actions {
  z-index: 2;
}

.data-table td.col-actions {
  z-index: 1;
}

.status-badge {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 700;
}

.status-badge--licensed {
  background: var(--color-success-soft);
  color: var(--color-success);
}

.status-badge--internal {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.table-link {
  font-weight: 600;
}
</style>
