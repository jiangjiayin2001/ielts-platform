<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { RouterLink } from 'vue-router'

import {
  createAdminPaper,
  deleteAdminPaper,
  listAdminPapers,
  updateAdminPaper,
} from '../../api/adminPapers'
import { ApiClientError } from '../../api/http'
import type {
  AdminPaperSummary,
  CreateAdminPaperRequest,
  ExamModule,
  PageMeta,
  PaperSkill,
  PatchAdminPaperRequest,
} from '../../api/types'
import AdminPaperFormDialog from '../../components/AdminPaperFormDialog.vue'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import { PAPER_SKILLS, paperSkillLabel } from '../../constants/papers'
import {
  ADMIN_PAPER_LIMIT_OPTIONS,
  ADMIN_PAPER_MODULES,
  ADMIN_PAPER_MODULE_LABELS,
  ADMIN_PAPER_SEARCH_DEBOUNCE_MS,
  ADMIN_PAPER_SKILL_LABELS,
  ADMIN_PAPER_TEXT,
  DEFAULT_ADMIN_PAPER_LIMIT,
  adminPaperModuleLabel,
  type AdminPaperFormValue,
} from '../../constants/papersAdmin'
import { adminPaperDetailPath } from '../../constants/routes'
import { formatDateTime } from '../../utils/format'

const items = ref<AdminPaperSummary[]>([])
const pageMeta = ref<PageMeta>({
  page: 0,
  size: DEFAULT_ADMIN_PAPER_LIMIT,
  totalElements: 0,
  totalPages: 0,
})
const page = ref(0)
const limit = ref<number>(DEFAULT_ADMIN_PAPER_LIMIT)

const moduleFilter = ref<ExamModule | ''>('')
const skillFilter = ref<PaperSkill | ''>('')
const sourceInput = ref('')
const source = ref('')
const keywordInput = ref('')
const keyword = ref('')

const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')
const createdId = ref('')

const formOpen = ref(false)
const formMode = ref<'create' | 'edit'>('create')
const editingPaper = ref<AdminPaperSummary | null>(null)
const formLoading = ref(false)
const formError = ref('')
const formFieldErrors = ref<Record<string, string>>({})

const deleteTarget = ref<AdminPaperSummary | null>(null)
const deleting = ref(false)
const deleteError = ref('')

let latestRequestId = 0
let filterTimer: ReturnType<typeof setTimeout> | null = null

const hasNextPage = computed(() => page.value + 1 < pageMeta.value.totalPages)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadPapers(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await listAdminPapers({
      module: moduleFilter.value || undefined,
      skill: skillFilter.value || undefined,
      source: source.value || undefined,
      q: keyword.value || undefined,
      page: page.value,
      size: limit.value,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items ?? []
    pageMeta.value = data.page ?? { page: 0, size: limit.value, totalElements: 0, totalPages: 0 }
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function clearFilterTimer(): void {
  if (filterTimer !== null) {
    clearTimeout(filterTimer)
    filterTimer = null
  }
}

function applyTextFilters(): void {
  clearFilterTimer()
  const nextSource = sourceInput.value.trim()
  const nextKeyword = keywordInput.value.trim()
  if (source.value === nextSource && keyword.value === nextKeyword) return
  source.value = nextSource
  keyword.value = nextKeyword
  page.value = 0
  void loadPapers()
}

function scheduleTextFilters(): void {
  clearFilterTimer()
  filterTimer = setTimeout(applyTextFilters, ADMIN_PAPER_SEARCH_DEBOUNCE_MS)
}

function onModuleChange(event: Event): void {
  moduleFilter.value = (event.target as HTMLSelectElement).value as ExamModule | ''
  page.value = 0
  void loadPapers()
}

function onSkillChange(event: Event): void {
  skillFilter.value = (event.target as HTMLSelectElement).value as PaperSkill | ''
  page.value = 0
  void loadPapers()
}

function onLimitChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isInteger(value) || value < 1) return
  limit.value = value
  page.value = 0
  void loadPapers()
}

function goPrevPage(): void {
  if (page.value <= 0 || isLoading.value) return
  page.value -= 1
  void loadPapers()
}

function goNextPage(): void {
  if (!hasNextPage.value || isLoading.value) return
  page.value += 1
  void loadPapers()
}

function skillSummary(paper: AdminPaperSummary): string {
  const skills = paper.skills ?? []
  if (skills.length === 0) return ADMIN_PAPER_TEXT.filterAll
  return skills.map((item) => `${paperSkillLabel(item.skill)} ${item.questionCount} 题`).join(' / ')
}

function sourceText(paper: AdminPaperSummary): string {
  return paper.sourceLabel?.trim() ? paper.sourceLabel : ADMIN_PAPER_TEXT.sourceUnlabeled
}

function openCreateDialog(): void {
  formMode.value = 'create'
  editingPaper.value = null
  formError.value = ''
  formFieldErrors.value = {}
  formOpen.value = true
}

function openEditDialog(paper: AdminPaperSummary): void {
  formMode.value = 'edit'
  editingPaper.value = paper
  formError.value = ''
  formFieldErrors.value = {}
  formOpen.value = true
}

function closeFormDialog(): void {
  if (formLoading.value) return
  formOpen.value = false
  formError.value = ''
  formFieldErrors.value = {}
}

function buildCreateRequest(value: AdminPaperFormValue): CreateAdminPaperRequest {
  return {
    title: value.title,
    module: value.module,
    licenseStatus: value.licenseStatus,
    ...(value.sourceLabel ? { sourceLabel: value.sourceLabel } : {}),
    ...(value.description ? { description: value.description } : {}),
  }
}

function buildPatchRequest(value: AdminPaperFormValue): PatchAdminPaperRequest {
  return {
    title: value.title,
    module: value.module,
    licenseStatus: value.licenseStatus,
    sourceLabel: value.sourceLabel,
    description: value.description,
  }
}

async function submitForm(value: AdminPaperFormValue): Promise<void> {
  if (formLoading.value) return
  formLoading.value = true
  formError.value = ''
  formFieldErrors.value = {}
  try {
    if (formMode.value === 'edit' && editingPaper.value) {
      await updateAdminPaper(editingPaper.value.id, buildPatchRequest(value))
      formOpen.value = false
      setNotice(ADMIN_PAPER_TEXT.updatedNotice, 'success')
    } else {
      const created = await createAdminPaper(buildCreateRequest(value))
      createdId.value = created.id
      formOpen.value = false
      setNotice(ADMIN_PAPER_TEXT.createdNotice, 'success')
    }
    await loadPapers()
  } catch (error) {
    formError.value = toErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      formFieldErrors.value = mapFieldErrors(error.details)
    }
  } finally {
    formLoading.value = false
  }
}

function openDeleteDialog(paper: AdminPaperSummary): void {
  deleteError.value = ''
  deleteTarget.value = paper
}

function closeDeleteDialog(): void {
  if (deleting.value) return
  deleteTarget.value = null
  deleteError.value = ''
}

async function confirmDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    await deleteAdminPaper(target.id)
    deleteTarget.value = null
    setNotice(ADMIN_PAPER_TEXT.deletedNotice, 'success')
    await loadPapers()
  } catch (error) {
    if (
      error instanceof ApiClientError &&
      (error.code === ERROR_CODES.ADMIN_PRACTICE_PAPER_HAS_SESSIONS || error.status === 409)
    ) {
      deleteTarget.value = null
      setNotice(formatErrorMessage(ERROR_CODES.ADMIN_PRACTICE_PAPER_HAS_SESSIONS), 'error')
    } else {
      deleteError.value = toErrorMessage(error)
    }
  } finally {
    deleting.value = false
  }
}

onBeforeUnmount(clearFilterTimer)
void loadPapers()
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">{{ ADMIN_PAPER_TEXT.pageTitle }}</h1>
        <p class="admin-page__subtitle">{{ ADMIN_PAPER_TEXT.pageSubtitle }}</p>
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
        v-if="createdId && noticeKind === 'success'"
        class="notice-link"
        :to="adminPaperDetailPath(createdId)"
        data-testid="go-paper-detail"
      >
        {{ ADMIN_PAPER_TEXT.goAddParts }}
      </RouterLink>
    </div>

    <section class="admin-card" aria-label="试卷筛选与新建">
      <div class="admin-toolbar">
        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_PAPER_TEXT.moduleLabel }}</span>
          <select
            v-model="moduleFilter"
            class="app-field__input"
            name="module"
            data-testid="module-filter"
            @change="onModuleChange"
          >
            <option value="">{{ ADMIN_PAPER_TEXT.filterAll }}</option>
            <option v-for="item in ADMIN_PAPER_MODULES" :key="item" :value="item">
              {{ ADMIN_PAPER_MODULE_LABELS[item] }}
            </option>
          </select>
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_PAPER_TEXT.skillLabel }}</span>
          <select
            v-model="skillFilter"
            class="app-field__input"
            name="skill"
            data-testid="skill-filter"
            @change="onSkillChange"
          >
            <option value="">{{ ADMIN_PAPER_TEXT.filterAll }}</option>
            <option v-for="item in PAPER_SKILLS" :key="item" :value="item">
              {{ ADMIN_PAPER_SKILL_LABELS[item] }}
            </option>
          </select>
        </label>

        <label class="toolbar-field">
          <span class="app-field__label">{{ ADMIN_PAPER_TEXT.sourceLabel }}</span>
          <input
            v-model="sourceInput"
            class="app-field__input"
            type="search"
            name="source"
            maxlength="120"
            :placeholder="ADMIN_PAPER_TEXT.sourcePlaceholder"
            data-testid="source-filter"
            @input="scheduleTextFilters"
            @keyup.enter="applyTextFilters"
          />
        </label>

        <label class="toolbar-field">
          <span class="app-field__label">{{ ADMIN_PAPER_TEXT.keywordLabel }}</span>
          <input
            v-model="keywordInput"
            class="app-field__input"
            type="search"
            name="q"
            maxlength="100"
            :placeholder="ADMIN_PAPER_TEXT.keywordPlaceholder"
            data-testid="keyword-input"
            @input="scheduleTextFilters"
            @keyup.enter="applyTextFilters"
          />
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">每页条数</span>
          <select
            class="app-field__input"
            name="size"
            data-testid="paper-page-size"
            :value="limit"
            @change="onLimitChange"
          >
            <option v-for="size in ADMIN_PAPER_LIMIT_OPTIONS" :key="size" :value="size">
              {{ size }} 条
            </option>
          </select>
        </label>

        <div class="toolbar-actions">
          <AppButton
            type="button"
            class="toolbar-button"
            data-testid="create-paper-button"
            @click="openCreateDialog"
          >
            {{ ADMIN_PAPER_TEXT.createButton }}
          </AppButton>
        </div>
      </div>
    </section>

    <section class="admin-card" aria-label="试卷列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="papers-loading">
        {{ ADMIN_PAPER_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="state-block state-block--error"
        role="alert"
        data-testid="papers-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="papers-retry"
          @click="loadPapers"
        >
          {{ ADMIN_PAPER_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="papers-empty">
        <p class="state-block__text">{{ ADMIN_PAPER_TEXT.empty }}</p>
        <AppButton
          type="button"
          class="inline-button"
          data-testid="empty-create-paper-button"
          @click="openCreateDialog"
        >
          {{ ADMIN_PAPER_TEXT.createButton }}
        </AppButton>
      </div>

      <div v-else class="table-wrapper">
        <table class="data-table" data-testid="paper-table">
          <thead>
            <tr>
              <th scope="col">标题</th>
              <th scope="col">题源</th>
              <th scope="col">模块</th>
              <th scope="col">技能</th>
              <th scope="col">题数</th>
              <th scope="col">创建时间</th>
              <th scope="col" class="col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in items"
              :key="item.id"
              data-testid="paper-row"
              :data-paper-id="item.id"
            >
              <td data-testid="cell-title">{{ item.title }}</td>
              <td data-testid="cell-source">{{ sourceText(item) }}</td>
              <td data-testid="cell-module">{{ adminPaperModuleLabel(item.module) }}</td>
              <td data-testid="cell-skills">{{ skillSummary(item) }}</td>
              <td data-testid="cell-questionCount">{{ item.questionCount }} 题</td>
              <td data-testid="cell-createdAt">{{ formatDateTime(item.createdAt) }}</td>
              <td class="col-actions">
                <div class="row-actions">
                  <RouterLink
                    class="table-link"
                    :to="adminPaperDetailPath(item.id)"
                    data-testid="detail-link"
                  >
                    {{ ADMIN_PAPER_TEXT.detailButton }}
                  </RouterLink>
                  <button
                    type="button"
                    class="table-action"
                    data-testid="edit-paper-button"
                    @click="openEditDialog(item)"
                  >
                    {{ ADMIN_PAPER_TEXT.editButton }}
                  </button>
                  <button
                    type="button"
                    class="table-action table-action--danger"
                    data-testid="delete-paper-button"
                    @click="openDeleteDialog(item)"
                  >
                    {{ ADMIN_PAPER_TEXT.deleteButton }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-if="pageMeta.totalPages > 1" class="pager" data-testid="paper-pager">
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          :disabled="page <= 0 || isLoading"
          @click="goPrevPage"
        >
          上一页
        </AppButton>
        <span class="pager__label">第 {{ page + 1 }} / {{ pageMeta.totalPages }} 页</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          :disabled="!hasNextPage || isLoading"
          @click="goNextPage"
        >
          下一页
        </AppButton>
      </div>
    </section>

    <AdminPaperFormDialog
      :open="formOpen"
      :mode="formMode"
      :initial="editingPaper"
      :loading="formLoading"
      :error="formError"
      :field-errors="formFieldErrors"
      @close="closeFormDialog"
      @submit="submitForm"
    />

    <AppConfirmDialog
      :open="deleteTarget !== null"
      :title="ADMIN_PAPER_TEXT.confirmDeleteTitle"
      :description="ADMIN_PAPER_TEXT.confirmDeleteDescription"
      :confirm-text="ADMIN_PAPER_TEXT.confirmDeleteOk"
      :cancel-text="ADMIN_PAPER_TEXT.confirmDeleteCancel"
      :loading="deleting"
      @confirm="confirmDelete"
      @cancel="closeDeleteDialog"
    />

    <p v-if="deleteError" class="form-alert" role="alert" data-testid="delete-error">
      {{ deleteError }}
    </p>
  </main>
</template>

<style scoped>
.admin-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 76rem);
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
  min-width: 0;
  max-width: 100%;
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.admin-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.85rem;
  align-items: flex-end;
}

.toolbar-field {
  display: grid;
  flex: 1 1 12rem;
  gap: 0.4rem;
}

.toolbar-field--narrow {
  flex: 0 0 9.5rem;
}

.toolbar-actions {
  display: flex;
  flex: 0 0 auto;
}

.toolbar-button,
.inline-button {
  width: auto;
  padding: 0.55rem 1.15rem;
}

.page-notice {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  margin: 0;
  padding: 0.75rem 0.9rem;
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  border-radius: var(--radius-sm);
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
  min-width: 0;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 960px;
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

.row-actions {
  display: flex;
  gap: 0.65rem;
  align-items: center;
}

.table-link,
.table-action {
  padding: 0;
  background: transparent;
  border: 0;
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.table-action--danger {
  color: var(--color-danger);
}

.pager {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: flex-end;
  margin-top: 0.9rem;
}

.pager__label {
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}
</style>
