<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, type LocationQuery } from 'vue-router'

import { adminApi } from '../../api/admin'
import { ApiClientError } from '../../api/http'
import type { PageMeta, StudentStatus, StudentSummary } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import StudentStatusDialog, {
  type StudentStatusTarget,
} from '../../components/StudentStatusDialog.vue'
import {
  DEFAULT_PAGE_SIZE,
  DEFAULT_SORT,
  PAGE_SIZE_OPTIONS,
  SEARCH_DEBOUNCE_MS,
  STUDENT_STATUSES,
  STUDENT_STATUS_ACTIVE,
  STUDENT_STATUS_SUSPENDED,
  STUDENT_STATUS_LABELS,
  isPageSize,
  isSortKey,
  isStudentStatus,
  type SortableColumn,
} from '../../constants/admin'
import { ERROR_CODES, formatErrorMessage } from '../../constants/errorCodes'
import { ROUTES, adminStudentDetailPath } from '../../constants/routes'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../../utils/format'

interface Filters {
  page: number
  size: number
  query: string
  status: StudentStatus | ''
  sort: string
}

const route = useRoute()
const router = useRouter()

function queryText(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

/** 从 URL query 还原并收敛到契约允许的取值，非法值回落到默认值。 */
function readFilters(source: LocationQuery): Filters {
  const rawPage = Number(queryText(source.page))
  const page = Number.isInteger(rawPage) && rawPage >= 0 ? rawPage : 0
  const rawSize = Number(queryText(source.size))
  const size = isPageSize(rawSize) ? rawSize : DEFAULT_PAGE_SIZE
  const rawStatus = queryText(source.status)
  const status: StudentStatus | '' = isStudentStatus(rawStatus) ? rawStatus : ''
  const rawSort = queryText(source.sort)
  const sort = isSortKey(rawSort) ? rawSort : DEFAULT_SORT
  return { page, size, query: queryText(source.query), status, sort }
}

function isSameFilters(a: Filters, b: Filters): boolean {
  return (
    a.page === b.page &&
    a.size === b.size &&
    a.query === b.query &&
    a.status === b.status &&
    a.sort === b.sort
  )
}

function serializeFilters(filters: Filters): Record<string, string> {
  const result: Record<string, string> = {
    page: String(filters.page),
    size: String(filters.size),
    sort: filters.sort,
  }
  if (filters.query) result.query = filters.query
  if (filters.status) result.status = filters.status
  return result
}

function isSameQuery(current: LocationQuery, target: Record<string, string>): boolean {
  const keys = new Set([...Object.keys(current), ...Object.keys(target)])
  for (const key of keys) {
    if (queryText(current[key]) !== (target[key] ?? '')) return false
  }
  return true
}

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

const filters = reactive<Filters>(readFilters(route.query))
const searchInput = ref(filters.query)
const items = ref<StudentSummary[]>([])
const pageMeta = ref<PageMeta>({
  page: filters.page,
  size: filters.size,
  totalElements: 0,
  totalPages: 0,
})
const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

let latestRequestId = 0
let searchTimer: ReturnType<typeof setTimeout> | null = null

const currentPageNumber = computed(() => filters.page + 1)
const canPrevPage = computed(() => filters.page > 0 && !isLoading.value)
const canNextPage = computed(() => filters.page + 1 < pageMeta.value.totalPages && !isLoading.value)

function setNotice(message: string, kind: 'success' | 'error'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadStudents(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await adminApi.listStudents({
      page: filters.page,
      size: filters.size,
      query: filters.query || undefined,
      status: filters.status || undefined,
      sort: filters.sort,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items
    pageMeta.value = data.page
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

watch(
  () => ({
    page: filters.page,
    size: filters.size,
    query: filters.query,
    status: filters.status,
    sort: filters.sort,
  }),
  (next) => {
    const target = serializeFilters(next)
    if (!isSameQuery(route.query, target)) {
      void router.replace({ path: ROUTES.ADMIN_STUDENTS, query: target })
    }
    void loadStudents()
  },
  { immediate: true },
)

// 浏览器前进/后退等外部 URL 变化时回填筛选条件；自身同步到 URL 时因内容一致不会触发回填。
watch(
  () => route.query,
  (next) => {
    if (route.path !== ROUTES.ADMIN_STUDENTS) return
    const parsed = readFilters(next)
    if (isSameFilters(filters, parsed)) return
    Object.assign(filters, parsed)
    searchInput.value = parsed.query
  },
)

function clearSearchTimer(): void {
  if (searchTimer !== null) {
    clearTimeout(searchTimer)
    searchTimer = null
  }
}

function applySearch(): void {
  clearSearchTimer()
  const nextQuery = searchInput.value.trim()
  if (filters.query !== nextQuery) {
    filters.query = nextQuery
    filters.page = 0
    return
  }
  if (filters.page !== 0) filters.page = 0
}

function onSearchInput(): void {
  clearSearchTimer()
  searchTimer = setTimeout(applySearch, SEARCH_DEBOUNCE_MS)
}

function onSearchEnter(): void {
  applySearch()
}

function onStatusChange(): void {
  filters.page = 0
}

function onSizeChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!isPageSize(value)) return
  filters.size = value
  filters.page = 0
}

function goToPage(delta: number): void {
  const lastPage = Math.max(pageMeta.value.totalPages - 1, 0)
  const nextPage = Math.min(Math.max(filters.page + delta, 0), lastPage)
  if (nextPage !== filters.page) filters.page = nextPage
}

function sortDirection(field: SortableColumn): 'asc' | 'desc' | 'none' {
  if (filters.sort === field) return 'asc'
  if (filters.sort === `-${field}`) return 'desc'
  return 'none'
}

function sortIndicator(field: SortableColumn): string {
  const direction = sortDirection(field)
  if (direction === 'asc') return '▲'
  if (direction === 'desc') return '▼'
  return '↕'
}

function ariaSort(field: SortableColumn): 'ascending' | 'descending' | 'none' {
  const direction = sortDirection(field)
  if (direction === 'asc') return 'ascending'
  if (direction === 'desc') return 'descending'
  return 'none'
}

function toggleSort(field: SortableColumn): void {
  if (filters.sort === `-${field}`) {
    filters.sort = field
  } else if (filters.sort === field) {
    filters.sort = DEFAULT_SORT
  } else {
    filters.sort = `-${field}`
  }
  filters.page = 0
}

const statusTarget = ref<StudentStatusTarget | null>(null)
const statusSubmitting = ref(false)
const statusError = ref('')

function openStatusDialog(item: StudentSummary): void {
  statusError.value = ''
  statusTarget.value = { id: item.id, displayName: item.displayName, status: item.status }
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
    await adminApi.updateStudentStatus(target.id, {
      status: payload.status,
      ...(payload.reason ? { reason: payload.reason } : {}),
      expectedStatus: payload.expectedStatus,
    })
    statusTarget.value = null
    setNotice(
      payload.status === STUDENT_STATUS_SUSPENDED
        ? `已停用「${target.displayName}」`
        : `已启用「${target.displayName}」`,
      'success',
    )
    await loadStudents()
  } catch (error) {
    if (isStatusConflict(error)) {
      // 别人已改了状态：关闭弹窗、展示错误码映射文案，并按当前筛选/分页/排序重拉列表。
      statusTarget.value = null
      statusError.value = ''
      setNotice(formatErrorMessage(ERROR_CODES.STUDENT_STATUS_CONFLICT), 'error')
      await loadStudents()
      return
    }
    statusError.value = toErrorMessage(error)
  } finally {
    statusSubmitting.value = false
  }
}

const exportDialogOpen = ref(false)
const exportSubmitting = ref(false)

function openExportDialog(): void {
  exportDialogOpen.value = true
}

function closeExportDialog(): void {
  if (exportSubmitting.value) return
  exportDialogOpen.value = false
}

async function confirmExport(): Promise<void> {
  if (exportSubmitting.value) return
  exportSubmitting.value = true
  notice.value = ''
  try {
    await adminApi.exportStudents({
      query: filters.query || undefined,
      status: filters.status || undefined,
    })
    setNotice('已开始下载', 'success')
  } catch (error) {
    // EXPORT_TOO_LARGE 等错误码由 ERROR_MESSAGES 统一映射为中文文案。
    setNotice(toErrorMessage(error), 'error')
  } finally {
    exportSubmitting.value = false
    exportDialogOpen.value = false
  }
}

onBeforeUnmount(clearSearchTimer)
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">学员管理</h1>
      </div>
    </header>

    <p
      v-if="notice"
      class="page-notice"
      :class="`page-notice--${noticeKind}`"
      :role="noticeKind === 'error' ? 'alert' : 'status'"
      data-testid="page-notice"
    >
      {{ notice }}
    </p>

    <section class="admin-card" aria-label="学员筛选与导出">
      <div class="admin-toolbar">
        <label class="toolbar-field">
          <span class="app-field__label">搜索学员</span>
          <input
            v-model="searchInput"
            class="app-field__input"
            type="search"
            name="query"
            maxlength="100"
            placeholder="输入昵称或邮箱"
            data-testid="search-input"
            @input="onSearchInput"
            @keyup.enter="onSearchEnter"
          />
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">账号状态</span>
          <select
            v-model="filters.status"
            class="app-field__input"
            name="status"
            data-testid="status-filter"
            @change="onStatusChange"
          >
            <option value="">全部</option>
            <option v-for="status in STUDENT_STATUSES" :key="status" :value="status">
              {{ STUDENT_STATUS_LABELS[status] }}
            </option>
          </select>
        </label>

        <div class="toolbar-actions">
          <AppButton
            type="button"
            variant="secondary"
            class="toolbar-button"
            data-testid="export-button"
            :disabled="isLoading"
            @click="openExportDialog"
          >
            导出学员名单
          </AppButton>
        </div>
      </div>
    </section>

    <section class="admin-card" aria-label="学员列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="list-loading">
        正在加载学员列表…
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
          @click="loadStudents"
        >
          重试
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="empty-state">
        没有符合条件的学员
      </div>

      <div v-else class="table-wrapper">
        <table class="data-table" data-testid="student-table">
          <thead>
            <tr>
              <th scope="col" :aria-sort="ariaSort('displayName')">
                <button
                  type="button"
                  class="sort-button"
                  data-testid="sort-displayName"
                  :data-sort-direction="sortDirection('displayName')"
                  @click="toggleSort('displayName')"
                >
                  昵称
                  <span class="sort-icon" aria-hidden="true">{{
                    sortIndicator('displayName')
                  }}</span>
                </button>
              </th>
              <th scope="col">邮箱</th>
              <th scope="col">状态</th>
              <th scope="col" :aria-sort="ariaSort('createdAt')">
                <button
                  type="button"
                  class="sort-button"
                  data-testid="sort-createdAt"
                  :data-sort-direction="sortDirection('createdAt')"
                  @click="toggleSort('createdAt')"
                >
                  注册时间
                  <span class="sort-icon" aria-hidden="true">{{ sortIndicator('createdAt') }}</span>
                </button>
              </th>
              <th scope="col" :aria-sort="ariaSort('lastLoginAt')">
                <button
                  type="button"
                  class="sort-button"
                  data-testid="sort-lastLoginAt"
                  :data-sort-direction="sortDirection('lastLoginAt')"
                  @click="toggleSort('lastLoginAt')"
                >
                  最近登录
                  <span class="sort-icon" aria-hidden="true">{{
                    sortIndicator('lastLoginAt')
                  }}</span>
                </button>
              </th>
              <th scope="col" class="col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in items"
              :key="item.id"
              data-testid="student-row"
              :data-student-id="item.id"
            >
              <td data-testid="cell-displayName">{{ item.displayName }}</td>
              <td data-testid="cell-emailMasked">{{ item.emailMasked }}</td>
              <td>
                <span
                  class="status-badge"
                  :class="`status-badge--${item.status.toLowerCase()}`"
                  data-testid="cell-status"
                >
                  {{ STUDENT_STATUS_LABELS[item.status] }}
                </span>
              </td>
              <td data-testid="cell-createdAt">{{ formatDateTime(item.createdAt) }}</td>
              <td data-testid="cell-lastLoginAt">
                {{ item.lastLoginAt ? formatDateTime(item.lastLoginAt) : EMPTY_PLACEHOLDER }}
              </td>
              <td class="col-actions">
                <div class="row-actions">
                  <RouterLink
                    class="table-link"
                    :to="adminStudentDetailPath(item.id)"
                    data-testid="detail-link"
                  >
                    详情
                  </RouterLink>
                  <AppButton
                    type="button"
                    variant="secondary"
                    class="table-action"
                    data-testid="toggle-status-button"
                    @click="openStatusDialog(item)"
                  >
                    {{ item.status === STUDENT_STATUS_ACTIVE ? '停用' : '启用' }}
                  </AppButton>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <footer class="admin-pagination" data-testid="pagination">
        <span data-testid="page-summary"
          >第 {{ currentPageNumber }} / 共 {{ pageMeta.totalPages }} 页</span
        >
        <span class="pagination-total" data-testid="total-count">
          共 {{ pageMeta.totalElements }} 条
        </span>
        <div class="pagination-controls">
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="prev-page"
            :disabled="!canPrevPage"
            @click="goToPage(-1)"
          >
            上一页
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="next-page"
            :disabled="!canNextPage"
            @click="goToPage(1)"
          >
            下一页
          </AppButton>
        </div>
        <label class="pagination-size">
          <span>每页条数</span>
          <select
            class="app-field__input pagination-select"
            name="size"
            data-testid="page-size"
            :value="filters.size"
            @change="onSizeChange"
          >
            <option v-for="size in PAGE_SIZE_OPTIONS" :key="size" :value="size">
              {{ size }} 条
            </option>
          </select>
        </label>
      </footer>
    </section>

    <StudentStatusDialog
      :student="statusTarget"
      :loading="statusSubmitting"
      :error="statusError"
      @close="closeStatusDialog"
      @submit="submitStatus"
    />

    <AppConfirmDialog
      :open="exportDialogOpen"
      title="导出学员名单"
      description="将按当前搜索内容和账号状态导出学员名单，邮箱会隐藏部分字符，是否继续？"
      confirm-text="确认导出"
      :loading="exportSubmitting"
      @confirm="confirmExport"
      @cancel="closeExportDialog"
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

.toolbar-button {
  width: auto;
  padding-inline: 1.25rem;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.page-notice {
  margin: 0;
  padding: 0.75rem 0.9rem;
  border-radius: var(--radius-sm);
  font-size: 0.92rem;
}

.page-notice--success {
  background: #ecfdf3;
  border: 1px solid rgba(22, 101, 52, 0.2);
  color: var(--color-success);
}

.page-notice--error {
  background: var(--color-danger-soft);
  border: 1px solid rgba(185, 28, 28, 0.2);
  color: var(--color-danger);
}

.state-block {
  display: grid;
  gap: 0.85rem;
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.table-wrapper {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 900px;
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

.sort-button {
  display: inline-flex;
  gap: 0.3rem;
  align-items: center;
  padding: 0;
  background: none;
  border: none;
  color: inherit;
  cursor: pointer;
  font: inherit;
}

.sort-icon {
  color: var(--color-primary);
  font-size: 0.75rem;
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

.row-actions {
  display: flex;
  gap: 0.6rem;
  align-items: center;
}

.table-link {
  font-weight: 600;
}

.table-action {
  width: auto;
  padding: 0.35rem 0.8rem;
  font-size: 0.82rem;
}

.admin-pagination {
  display: flex;
  flex-wrap: wrap;
  gap: 0.9rem;
  align-items: center;
  justify-content: space-between;
  margin-top: 1rem;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.pagination-total {
  color: var(--color-text-subtle);
}

.pagination-controls {
  display: flex;
  gap: 0.6rem;
}

.pagination-size {
  display: inline-flex;
  gap: 0.5rem;
  align-items: center;
}

.pagination-select {
  width: auto;
  padding: 0.4rem 0.6rem;
}
</style>
