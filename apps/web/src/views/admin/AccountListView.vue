<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { accountsApi } from '../../api/accounts'
import type {
  AccountRole,
  AccountStatus,
  AdminAccountCounts,
  AdminAccountItem,
  AdminAccountPage,
} from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import AppConfirmDialog from '../../components/AppConfirmDialog.vue'
import {
  ACCOUNT_ACTION_TEXT,
  ACCOUNT_PAGE_SIZES,
  ACCOUNT_PAGE_TEXT,
  ACCOUNT_ROLE_FILTERS,
  ACCOUNT_ROLE_LABELS,
  ACCOUNT_STATUSES,
  ACCOUNT_STATUS_LABELS,
  DEFAULT_ACCOUNT_PAGE_SIZE,
  accountErrorMessage,
} from '../../constants/accounts'
import { useAuthStore } from '../../stores/auth'
import { formatDateTime } from '../../utils/format'
import AccountStatusBadge from './components/AccountStatusBadge.vue'
import CreateAccountDialog from './components/CreateAccountDialog.vue'
import InitialPasswordPanel from './components/InitialPasswordPanel.vue'

type AccountAction =
  | { kind: 'disable'; account: AdminAccountItem }
  | { kind: 'role'; account: AdminAccountItem; role: AccountRole }
  | { kind: 'reset'; account: AdminAccountItem }
  | { kind: 'revoke'; account: AdminAccountItem }

interface ResetResult {
  displayName: string
  email: string
  initialPassword: string
}

interface CountCard {
  key: keyof AdminAccountCounts
  label: string
  value: number
}

interface ActionDialogText {
  title: string
  description: string
  confirmText: string
}

const auth = useAuthStore()

const items = ref<AdminAccountItem[]>([])
const counts = ref<AdminAccountCounts>({ pending: 0, active: 0, disabled: 0, locked: 0 })
const pageMeta = ref<AdminAccountPage>({
  page: 1,
  pageSize: DEFAULT_ACCOUNT_PAGE_SIZE,
  total: 0,
  totalPages: 0,
})

const roleFilter = ref<AccountRole | ''>('')
const statusFilters = ref<AccountStatus[]>([])
const keywordInput = ref('')
const keyword = ref('')
const page = ref(1)
const pageSize = ref<number>(DEFAULT_ACCOUNT_PAGE_SIZE)

const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

let latestRequestId = 0

const currentUserId = computed(() => auth.user?.id ?? '')
const canPrevPage = computed(() => page.value > 1 && !isLoading.value)
const canNextPage = computed(() => page.value < pageMeta.value.totalPages && !isLoading.value)

const countCards = computed<CountCard[]>(() => [
  { key: 'pending', label: ACCOUNT_PAGE_TEXT.counts.pending, value: counts.value.pending },
  { key: 'active', label: ACCOUNT_PAGE_TEXT.counts.active, value: counts.value.active },
  { key: 'disabled', label: ACCOUNT_PAGE_TEXT.counts.disabled, value: counts.value.disabled },
  { key: 'locked', label: ACCOUNT_PAGE_TEXT.counts.locked, value: counts.value.locked },
])

function isAccountPageSize(value: number): boolean {
  return (ACCOUNT_PAGE_SIZES as readonly number[]).includes(value)
}

function isSelf(item: AdminAccountItem): boolean {
  return currentUserId.value.length > 0 && item.userId === currentUserId.value
}

function selfDisabledTitle(item: AdminAccountItem): string | undefined {
  return isSelf(item) ? ACCOUNT_PAGE_TEXT.selfDisabledTitle : undefined
}

function roleFilterTestId(value: AccountRole | ''): string {
  return `role-filter-${value ? value.toLowerCase() : 'all'}`
}

function statusActionLabel(item: AdminAccountItem): string {
  return item.status === 'DISABLED' ? ACCOUNT_ACTION_TEXT.enable : ACCOUNT_ACTION_TEXT.disable
}

function roleActionLabel(item: AdminAccountItem): string {
  return item.role === 'ADMIN'
    ? ACCOUNT_ACTION_TEXT.demoteStudent
    : ACCOUNT_ACTION_TEXT.promoteAdmin
}

function nextRole(item: AdminAccountItem): AccountRole {
  return item.role === 'ADMIN' ? 'STUDENT' : 'ADMIN'
}

function lastActiveText(item: AdminAccountItem): string {
  return item.lastActiveAt ? formatDateTime(item.lastActiveAt) : ACCOUNT_PAGE_TEXT.noValue
}

function setNotice(message: string, kind: 'success' | 'error'): void {
  notice.value = message
  noticeKind.value = kind
}

async function loadAccounts(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await accountsApi.list({
      role: roleFilter.value || undefined,
      status: statusFilters.value.length > 0 ? [...statusFilters.value] : undefined,
      keyword: keyword.value || undefined,
      page: page.value,
      pageSize: pageSize.value,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items
    pageMeta.value = data.page
    counts.value = data.counts
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = accountErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function selectRole(role: AccountRole | ''): void {
  roleFilter.value = role
  page.value = 1
  void loadAccounts()
}

function toggleStatus(status: AccountStatus): void {
  const index = statusFilters.value.indexOf(status)
  if (index >= 0) {
    statusFilters.value.splice(index, 1)
  } else {
    statusFilters.value.push(status)
  }
  page.value = 1
  void loadAccounts()
}

function applyKeyword(): void {
  keyword.value = keywordInput.value.trim()
  page.value = 1
  void loadAccounts()
}

function resetFilters(): void {
  roleFilter.value = ''
  statusFilters.value.splice(0, statusFilters.value.length)
  keywordInput.value = ''
  keyword.value = ''
  page.value = 1
  void loadAccounts()
}

function goToPage(delta: number): void {
  const lastPage = Math.max(pageMeta.value.totalPages, 1)
  const nextPage = Math.min(Math.max(page.value + delta, 1), lastPage)
  if (nextPage === page.value) return
  page.value = nextPage
  void loadAccounts()
}

function onPageSizeChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!isAccountPageSize(value)) return
  pageSize.value = value
  page.value = 1
  void loadAccounts()
}

const createDialogOpen = ref(false)

function openCreateDialog(): void {
  createDialogOpen.value = true
}

function closeCreateDialog(): void {
  createDialogOpen.value = false
}

function onAccountCreated(): void {
  void loadAccounts()
}

const actionTarget = ref<AccountAction | null>(null)
const actionSubmitting = ref(false)
const actionError = ref('')
const resetResult = ref<ResetResult | null>(null)

const actionDialog = computed<ActionDialogText>(() => {
  const target = actionTarget.value
  if (!target) return { title: '', description: '', confirmText: '' }
  if (target.kind === 'disable') {
    return {
      title: ACCOUNT_ACTION_TEXT.disableTitle,
      description: ACCOUNT_ACTION_TEXT.disableDescription,
      confirmText: ACCOUNT_ACTION_TEXT.confirmDisable,
    }
  }
  if (target.kind === 'role') {
    return {
      title: ACCOUNT_ACTION_TEXT.roleTitle,
      description: ACCOUNT_ACTION_TEXT.roleDescription,
      confirmText: ACCOUNT_ACTION_TEXT.confirmRole,
    }
  }
  if (target.kind === 'reset') {
    return {
      title: ACCOUNT_ACTION_TEXT.resetTitle,
      description: ACCOUNT_ACTION_TEXT.resetDescription,
      confirmText: ACCOUNT_ACTION_TEXT.confirmReset,
    }
  }
  return {
    title: ACCOUNT_ACTION_TEXT.revokeTitle,
    description: ACCOUNT_ACTION_TEXT.revokeDescription,
    confirmText: ACCOUNT_ACTION_TEXT.confirmRevoke,
  }
})

function openAction(action: AccountAction): void {
  if (isSelf(action.account)) return
  actionError.value = ''
  actionTarget.value = action
}

function closeAction(): void {
  if (actionSubmitting.value) return
  actionTarget.value = null
  actionError.value = ''
}

function onToggleStatus(item: AdminAccountItem): void {
  if (isSelf(item)) return
  if (item.status === 'DISABLED') {
    void enableAccount(item)
    return
  }
  openAction({ kind: 'disable', account: item })
}

async function enableAccount(item: AdminAccountItem): Promise<void> {
  notice.value = ''
  try {
    await accountsApi.updateStatus(item.userId, 'ACTIVE')
    setNotice(ACCOUNT_ACTION_TEXT.enabledNotice(item.displayName), 'success')
    await loadAccounts()
  } catch (error) {
    setNotice(accountErrorMessage(error), 'error')
  }
}

function openRoleAction(item: AdminAccountItem): void {
  openAction({ kind: 'role', account: item, role: nextRole(item) })
}

function openResetAction(item: AdminAccountItem): void {
  openAction({ kind: 'reset', account: item })
}

function openRevokeAction(item: AdminAccountItem): void {
  openAction({ kind: 'revoke', account: item })
}

async function confirmAction(): Promise<void> {
  const target = actionTarget.value
  if (!target || actionSubmitting.value) return
  actionSubmitting.value = true
  actionError.value = ''
  try {
    if (target.kind === 'disable') {
      await accountsApi.updateStatus(target.account.userId, 'DISABLED')
      actionTarget.value = null
      setNotice(ACCOUNT_ACTION_TEXT.disabledNotice(target.account.displayName), 'success')
      await loadAccounts()
    } else if (target.kind === 'role') {
      await accountsApi.updateRole(target.account.userId, target.role)
      actionTarget.value = null
      setNotice(
        ACCOUNT_ACTION_TEXT.roleNotice(
          target.account.displayName,
          ACCOUNT_ROLE_LABELS[target.role],
        ),
        'success',
      )
      await loadAccounts()
    } else if (target.kind === 'reset') {
      const data = await accountsApi.resetPassword(target.account.userId)
      actionTarget.value = null
      resetResult.value = {
        displayName: data.account.displayName,
        email: data.account.email,
        initialPassword: data.initialPassword,
      }
      await loadAccounts()
    } else {
      await accountsApi.revokeSessions(target.account.userId)
      actionTarget.value = null
      setNotice(ACCOUNT_ACTION_TEXT.revokedNotice, 'success')
      await loadAccounts()
    }
  } catch (error) {
    actionError.value = accountErrorMessage(error)
  } finally {
    actionSubmitting.value = false
  }
}

function closeResetResult(): void {
  resetResult.value = null
}

onMounted(() => {
  void loadAccounts()
})
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">{{ ACCOUNT_PAGE_TEXT.eyebrow }}</p>
        <h1 class="auth-title">{{ ACCOUNT_PAGE_TEXT.title }}</h1>
        <p class="admin-page__subtitle">{{ ACCOUNT_PAGE_TEXT.subtitle }}</p>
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

    <section class="admin-card" aria-label="账号筛选">
      <div class="account-filters">
        <div class="filter-group" role="group" aria-label="角色">
          <span class="filter-group__label">角色</span>
          <div class="segmented">
            <button
              v-for="option in ACCOUNT_ROLE_FILTERS"
              :key="option.value || 'all'"
              type="button"
              class="segmented__button"
              :class="{ 'segmented__button--active': roleFilter === option.value }"
              :aria-pressed="roleFilter === option.value"
              :data-testid="roleFilterTestId(option.value)"
              @click="selectRole(option.value)"
            >
              {{ option.label }}
            </button>
          </div>
        </div>

        <div class="filter-group" role="group" aria-label="状态">
          <span class="filter-group__label">状态</span>
          <div class="status-tags">
            <button
              v-for="status in ACCOUNT_STATUSES"
              :key="status"
              type="button"
              class="status-tag"
              :class="{ 'status-tag--active': statusFilters.includes(status) }"
              :aria-pressed="statusFilters.includes(status)"
              :data-testid="`status-filter-${status.toLowerCase()}`"
              @click="toggleStatus(status)"
            >
              {{ ACCOUNT_STATUS_LABELS[status] }}
            </button>
          </div>
        </div>

        <label class="filter-group filter-group--keyword">
          <span class="filter-group__label">{{ ACCOUNT_PAGE_TEXT.searchLabel }}</span>
          <input
            v-model="keywordInput"
            class="app-field__input"
            type="search"
            name="keyword"
            maxlength="100"
            :placeholder="ACCOUNT_PAGE_TEXT.searchPlaceholder"
            data-testid="keyword-input"
            @keyup.enter="applyKeyword"
          />
        </label>

        <div class="filter-actions">
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="query-button"
            @click="applyKeyword"
          >
            {{ ACCOUNT_PAGE_TEXT.query }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="reset-button"
            @click="resetFilters"
          >
            {{ ACCOUNT_PAGE_TEXT.reset }}
          </AppButton>
        </div>

        <div class="filter-actions filter-actions--create">
          <AppButton type="button" data-testid="create-account-button" @click="openCreateDialog">
            {{ ACCOUNT_PAGE_TEXT.create }}
          </AppButton>
        </div>
      </div>
    </section>

    <section class="account-counts" aria-label="账号概览">
      <div
        v-for="card in countCards"
        :key="card.key"
        class="account-count-card"
        :data-testid="`account-count-${card.key}`"
      >
        <span class="account-count-card__label">{{ card.label }}</span>
        <strong class="account-count-card__value">{{ card.value }}</strong>
      </div>
    </section>

    <section class="admin-card" aria-label="账号列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="list-loading">
        {{ ACCOUNT_PAGE_TEXT.loading }}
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
          @click="loadAccounts"
        >
          {{ ACCOUNT_PAGE_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="empty-state">
        <span>{{ ACCOUNT_PAGE_TEXT.empty }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="clear-filters-button"
          @click="resetFilters"
        >
          {{ ACCOUNT_PAGE_TEXT.clearFilters }}
        </AppButton>
      </div>

      <div v-else class="table-wrapper">
        <table class="data-table" data-testid="account-table">
          <thead>
            <tr>
              <th scope="col">邮箱</th>
              <th scope="col">姓名</th>
              <th scope="col">角色</th>
              <th scope="col">状态</th>
              <th scope="col">待改密</th>
              <th scope="col">创建时间</th>
              <th scope="col">最近活跃</th>
              <th scope="col" class="col-actions">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in items"
              :key="item.userId"
              data-testid="account-row"
              :data-user-id="item.userId"
              :data-self="isSelf(item) ? 'true' : 'false'"
            >
              <td data-testid="cell-email">{{ item.email }}</td>
              <td data-testid="cell-displayName">{{ item.displayName }}</td>
              <td>
                <span
                  class="role-badge"
                  :class="`role-badge--${item.role.toLowerCase()}`"
                  data-testid="cell-role"
                >
                  {{ ACCOUNT_ROLE_LABELS[item.role] }}
                </span>
              </td>
              <td>
                <AccountStatusBadge
                  :status="item.status"
                  :locked-until="item.lockedUntil"
                  data-testid="cell-status"
                />
              </td>
              <td>
                <span
                  v-if="item.mustChangePassword"
                  class="pending-password"
                  data-testid="cell-must-change"
                >
                  {{ ACCOUNT_PAGE_TEXT.pendingPassword }}
                </span>
                <template v-else>{{ ACCOUNT_PAGE_TEXT.noValue }}</template>
              </td>
              <td data-testid="cell-createdAt">{{ formatDateTime(item.createdAt) }}</td>
              <td data-testid="cell-lastActiveAt">{{ lastActiveText(item) }}</td>
              <td class="col-actions">
                <details class="row-menu" :title="isSelf(item) ? selfDisabledTitle(item) : ''">
                  <summary class="row-menu__summary">操作</summary>
                  <div class="row-menu__list">
                    <button
                      type="button"
                      class="row-menu__item"
                      data-testid="action-status"
                      :disabled="isSelf(item)"
                      :title="selfDisabledTitle(item)"
                      @click="onToggleStatus(item)"
                    >
                      {{ statusActionLabel(item) }}
                    </button>
                    <button
                      type="button"
                      class="row-menu__item"
                      data-testid="action-role"
                      :disabled="isSelf(item)"
                      :title="selfDisabledTitle(item)"
                      @click="openRoleAction(item)"
                    >
                      {{ roleActionLabel(item) }}
                    </button>
                    <button
                      type="button"
                      class="row-menu__item"
                      data-testid="action-reset-password"
                      :disabled="isSelf(item)"
                      :title="selfDisabledTitle(item)"
                      @click="openResetAction(item)"
                    >
                      {{ ACCOUNT_ACTION_TEXT.resetPassword }}
                    </button>
                    <button
                      type="button"
                      class="row-menu__item"
                      data-testid="action-revoke"
                      :disabled="isSelf(item)"
                      :title="selfDisabledTitle(item)"
                      @click="openRevokeAction(item)"
                    >
                      {{ ACCOUNT_ACTION_TEXT.revokeSessions }}
                    </button>
                  </div>
                </details>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <footer class="admin-pagination" data-testid="pagination">
        <span data-testid="page-summary">第 {{ page }} / 共 {{ pageMeta.totalPages }} 页</span>
        <span class="pagination-total" data-testid="total-count">共 {{ pageMeta.total }} 条</span>
        <div class="pagination-controls">
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="prev-page"
            :disabled="!canPrevPage"
            @click="goToPage(-1)"
          >
            {{ ACCOUNT_PAGE_TEXT.prevPage }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="next-page"
            :disabled="!canNextPage"
            @click="goToPage(1)"
          >
            {{ ACCOUNT_PAGE_TEXT.nextPage }}
          </AppButton>
        </div>
        <label class="pagination-size">
          <span>每页条数</span>
          <select
            class="app-field__input pagination-select"
            name="pageSize"
            data-testid="page-size"
            :value="pageSize"
            @change="onPageSizeChange"
          >
            <option v-for="size in ACCOUNT_PAGE_SIZES" :key="size" :value="size">
              {{ size }} 条
            </option>
          </select>
        </label>
      </footer>
    </section>

    <CreateAccountDialog
      :open="createDialogOpen"
      @close="closeCreateDialog"
      @changed="onAccountCreated"
    />

    <AppConfirmDialog
      :open="actionTarget !== null"
      :title="actionDialog.title"
      :description="actionDialog.description"
      :confirm-text="actionDialog.confirmText"
      :loading="actionSubmitting"
      :error="actionError"
      @confirm="confirmAction"
      @cancel="closeAction"
    />

    <div v-if="resetResult" class="account-dialog-backdrop" data-testid="reset-password-dialog">
      <div
        class="account-dialog-panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby="reset-password-title"
      >
        <h2 id="reset-password-title" class="account-dialog-title">
          {{ ACCOUNT_ACTION_TEXT.resetDialogTitle }}
        </h2>
        <InitialPasswordPanel
          :initial-password="resetResult.initialPassword"
          :account-hint="`${resetResult.displayName}（${resetResult.email}）`"
          @close="closeResetResult"
        />
      </div>
    </div>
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
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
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

.account-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 1rem;
  align-items: flex-end;
}

.filter-group {
  display: grid;
  gap: 0.35rem;
}

.filter-group__label {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
  font-weight: 600;
}

.filter-group--keyword {
  flex: 1 1 14rem;
}

.segmented {
  display: inline-flex;
  gap: 0.15rem;
  padding: 0.2rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
}

.segmented__button {
  padding: 0.35rem 0.8rem;
  background: transparent;
  border: none;
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.segmented__button--active {
  background: var(--color-primary-soft);
  color: var(--color-primary);
}

.status-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}

.status-tag {
  padding: 0.35rem 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
  cursor: pointer;
}

.status-tag--active {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.filter-actions {
  display: flex;
  gap: 0.5rem;
}

.filter-actions--create {
  margin-left: auto;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.account-counts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(8rem, 1fr));
  gap: 1rem;
}

.account-count-card {
  display: grid;
  gap: 0.3rem;
  padding: 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.account-count-card__label {
  color: var(--color-text-muted);
  font-size: 0.82rem;
  font-weight: 600;
}

.account-count-card__value {
  color: var(--color-text);
  font-size: 1.5rem;
  font-weight: 700;
}

.page-notice {
  margin: 0;
  padding: 0.75rem 0.9rem;
  border-radius: var(--radius-sm);
  font-size: 0.92rem;
}

.page-notice--success {
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
  color: var(--color-success);
}

.page-notice--error {
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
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
  min-width: 1000px;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.9rem;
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
  font-size: 0.82rem;
  font-weight: 600;
}

.data-table th.col-actions,
.data-table td.col-actions {
  position: sticky;
  right: 0;
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
}

.role-badge {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
  white-space: nowrap;
}

.role-badge--admin {
  background: var(--color-text);
  color: var(--color-surface);
}

.role-badge--student {
  background: var(--color-surface-muted);
  border-color: var(--color-border);
  color: var(--color-text-muted);
}

.pending-password {
  display: inline-block;
  padding: 0.16rem 0.55rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
}

.row-menu {
  position: relative;
  display: inline-block;
}

.row-menu__summary {
  padding: 0.3rem 0.7rem;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  color: var(--color-text);
  font-size: 0.8rem;
  cursor: pointer;
  list-style: none;
  white-space: nowrap;
}

.row-menu__summary::-webkit-details-marker {
  display: none;
}

.row-menu__list {
  position: absolute;
  right: 0;
  z-index: 20;
  display: flex;
  flex-direction: column;
  min-width: 9rem;
  margin-top: 0.35rem;
  padding: 0.3rem;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
  box-shadow: 0 12px 28px rgb(15 23 42 / 12%);
}

.row-menu__item {
  padding: 0.45rem 0.6rem;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text);
  font-size: 0.82rem;
  text-align: left;
  cursor: pointer;
}

.row-menu__item:hover:not(:disabled) {
  background: var(--color-primary-soft, #eff4ff);
  color: var(--color-primary);
}

.row-menu__item:disabled {
  color: var(--color-text-muted);
  cursor: not-allowed;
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

.account-dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: grid;
  padding: 1rem;
  overflow-y: auto;
  background: var(--color-backdrop);
  place-items: center;
}

.account-dialog-panel {
  width: min(100%, 30rem);
  padding: clamp(1.25rem, 4vw, 1.75rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.account-dialog-title {
  margin: 0 0 1rem;
  font-size: 1.2rem;
}
</style>
