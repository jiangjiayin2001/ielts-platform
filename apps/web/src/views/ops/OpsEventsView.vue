<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

import { ApiClientError } from '../../api/http'
import { opsApi } from '../../api/ops'
import type {
  OpsEventCounts,
  OpsEventDetail,
  OpsEventItem,
  OpsEventLevel,
  OpsEventType,
  OpsPageMeta,
} from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import {
  OPS_AUTO_REFRESH_MS,
  OPS_EMPTY_FILTER_TEXT,
  OPS_EMPTY_WINDOW_TEXT,
  OPS_EVENT_DEFAULT_TIME_RANGE,
  OPS_EVENT_PAGE_SIZE,
  OPS_EVENT_TIME_OPTIONS,
  OPS_EVENTS_TEXT,
  OPS_LEVELS,
  OPS_LEVEL_LABELS,
  OPS_PURGE_DAY_OPTIONS,
  OPS_PURGE_DEFAULT_DAYS,
  OPS_TYPES,
  OPS_TYPE_LABELS,
  type OpsEventTimeRangeValue,
} from '../../constants/ops'
import { roleLabel } from '../../constants/roles'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../../utils/format'

const selectedLevels = ref<OpsEventLevel[]>([])
const selectedType = ref<OpsEventType | ''>('')
const keywordInput = ref('')
const appliedKeyword = ref('')
const timeRange = ref<OpsEventTimeRangeValue>(OPS_EVENT_DEFAULT_TIME_RANGE)
const page = ref(1)

const items = ref<OpsEventItem[]>([])
const pageMeta = ref<OpsPageMeta>({
  page: 1,
  pageSize: OPS_EVENT_PAGE_SIZE,
  total: 0,
  totalPages: 0,
})
const counts = ref<OpsEventCounts>({ info: 0, warn: 0, error: 0, total: 0 })

const isLoading = ref(false)
const loadError = ref('')
const actionNotice = ref('')
const actionError = ref('')

const autoRefresh = ref(false)
let autoRefreshTimer: ReturnType<typeof setInterval> | null = null

const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detailEvent = ref<OpsEventDetail | null>(null)
let detailRequestId = 0

const purgePanelOpen = ref(false)
const purgeDays = ref<number>(OPS_PURGE_DEFAULT_DAYS)
const isPurging = ref(false)

let latestRequestId = 0

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return OPS_EVENTS_TEXT.errorPrefix
}

function computeFrom(): string | undefined {
  const option = OPS_EVENT_TIME_OPTIONS.find((item) => item.value === timeRange.value)
  if (!option || option.hours === null) return undefined
  return new Date(Date.now() - option.hours * 3_600_000).toISOString()
}

function canonicalLevels(): OpsEventLevel[] {
  return OPS_LEVELS.filter((level) => selectedLevels.value.includes(level))
}

async function loadEvents(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const levels = canonicalLevels()
    const data = await opsApi.listOpsEvents({
      levels: levels.length > 0 ? levels : undefined,
      eventType: selectedType.value || undefined,
      keyword: appliedKeyword.value || undefined,
      from: computeFrom(),
      page: page.value,
      pageSize: OPS_EVENT_PAGE_SIZE,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items
    pageMeta.value = data.page
    counts.value = data.counts
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function isLevelSelected(level: OpsEventLevel): boolean {
  return selectedLevels.value.includes(level)
}

function toggleLevel(level: OpsEventLevel): void {
  if (isLevelSelected(level)) {
    selectedLevels.value = selectedLevels.value.filter((item) => item !== level)
  } else {
    selectedLevels.value = [...selectedLevels.value, level]
  }
  page.value = 1
  void loadEvents()
}

function onFilterChange(): void {
  page.value = 1
  void loadEvents()
}

function applyKeyword(): void {
  appliedKeyword.value = keywordInput.value.trim()
  page.value = 1
  void loadEvents()
}

function resetFilters(): void {
  selectedLevels.value = []
  selectedType.value = ''
  keywordInput.value = ''
  appliedKeyword.value = ''
  timeRange.value = OPS_EVENT_DEFAULT_TIME_RANGE
  page.value = 1
  purgePanelOpen.value = false
  actionNotice.value = ''
  actionError.value = ''
  void loadEvents()
}

const hasActiveFilters = computed(
  () =>
    selectedLevels.value.length > 0 ||
    selectedType.value !== '' ||
    appliedKeyword.value !== '' ||
    timeRange.value !== 'all',
)

const emptyText = computed(() => {
  return hasActiveFilters.value ? OPS_EMPTY_FILTER_TEXT : OPS_EMPTY_WINDOW_TEXT
})

const canPrevPage = computed(() => page.value > 1 && !isLoading.value)
const canNextPage = computed(() => page.value < pageMeta.value.totalPages && !isLoading.value)

const pageSummary = computed(() => {
  const pages = Math.max(pageMeta.value.totalPages, 1)
  const prefix = OPS_EVENTS_TEXT.pageSummaryPrefix
  const middle = OPS_EVENTS_TEXT.pageSummaryMiddle
  const suffix = OPS_EVENTS_TEXT.pageSummarySuffix
  const tail = OPS_EVENTS_TEXT.pageSummaryTail
  return `${prefix}${page.value}${middle}${pages}${suffix}${pageMeta.value.total}${tail}`
})

const purgeWarning = computed(() => {
  const prefix = OPS_EVENTS_TEXT.purgeBeforePrefix
  const suffix = OPS_EVENTS_TEXT.purgeBeforeSuffix
  return `${prefix}${purgeDays.value}${suffix}`
})

const detailJson = computed(() => {
  const detail = detailEvent.value?.detail
  if (detail === null || detail === undefined) return null
  return JSON.stringify(detail, null, 2)
})

function goToPage(delta: number): void {
  const next = page.value + delta
  if (next < 1 || next > Math.max(pageMeta.value.totalPages, 1)) return
  page.value = next
  void loadEvents()
}

function stopAutoRefresh(): void {
  if (autoRefreshTimer !== null) {
    clearInterval(autoRefreshTimer)
    autoRefreshTimer = null
  }
}

function startAutoRefresh(): void {
  if (autoRefreshTimer !== null) return
  autoRefreshTimer = setInterval(() => {
    if (!isLoading.value) void loadEvents()
  }, OPS_AUTO_REFRESH_MS)
}

watch(autoRefresh, (enabled) => {
  if (enabled) startAutoRefresh()
  else stopAutoRefresh()
})

function togglePurgePanel(): void {
  purgePanelOpen.value = !purgePanelOpen.value
}

function onPurgeDaysChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if ((OPS_PURGE_DAY_OPTIONS as readonly number[]).includes(value)) {
    purgeDays.value = value
  }
}

async function confirmPurge(): Promise<void> {
  if (isPurging.value) return
  isPurging.value = true
  actionNotice.value = ''
  actionError.value = ''
  try {
    const result = await opsApi.purgeOpsEvents(purgeDays.value)
    const prefix = OPS_EVENTS_TEXT.purgeSuccessPrefix
    const suffix = OPS_EVENTS_TEXT.purgeSuccessSuffix
    actionNotice.value = `${prefix}${result.deleted}${suffix}`
    purgePanelOpen.value = false
    page.value = 1
    await loadEvents()
  } catch (error) {
    actionError.value = toErrorMessage(error)
  } finally {
    isPurging.value = false
  }
}

async function openDetail(item: OpsEventItem): Promise<void> {
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  detailEvent.value = null
  const requestId = ++detailRequestId
  try {
    const data = await opsApi.getOpsEvent(item.eventId)
    if (requestId !== detailRequestId) return
    detailEvent.value = data
  } catch (error) {
    if (requestId !== detailRequestId) return
    detailError.value = toErrorMessage(error)
  } finally {
    if (requestId === detailRequestId) detailLoading.value = false
  }
}

function closeDetail(): void {
  detailRequestId += 1
  detailOpen.value = false
  detailLoading.value = false
  detailError.value = ''
  detailEvent.value = null
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && detailOpen.value) {
    closeDetail()
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  void loadEvents()
})

onBeforeUnmount(() => {
  stopAutoRefresh()
  window.removeEventListener('keydown', onKeydown)
})

function formatTimeOfDay(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return EMPTY_PLACEHOLDER
  const hours = String(date.getHours()).padStart(2, '0')
  const minutes = String(date.getMinutes()).padStart(2, '0')
  const seconds = String(date.getSeconds()).padStart(2, '0')
  return `${hours}:${minutes}:${seconds}`
}

function levelText(level: OpsEventLevel | null | undefined): string {
  if (!level) return EMPTY_PLACEHOLDER
  return OPS_LEVEL_LABELS[level] ?? level
}

function typeText(type: OpsEventType | null | undefined): string {
  if (!type) return EMPTY_PLACEHOLDER
  return OPS_TYPE_LABELS[type] ?? type
}

function formatDuration(value: number | null | undefined): string {
  if (value === null || value === undefined) return EMPTY_PLACEHOLDER
  return `${value} ms`
}

function actorText(role: string | null): string {
  return role ? roleLabel(role) : EMPTY_PLACEHOLDER
}

function detailField(value: string | number | null | undefined): string {
  if (value === null || value === undefined || value === '') return EMPTY_PLACEHOLDER
  return String(value)
}

function endpointText(method: string | null | undefined, path: string | null | undefined): string {
  const parts: string[] = []
  if (method) parts.push(method)
  if (path) parts.push(path)
  return parts.length > 0 ? parts.join(' ') : EMPTY_PLACEHOLDER
}
</script>

<template>
  <main class="ops-page">
    <header class="ops-header">
      <div class="ops-header__intro">
        <p class="ops-eyebrow">{{ OPS_EVENTS_TEXT.eyebrow }}</p>
        <h1 class="ops-title">{{ OPS_EVENTS_TEXT.title }}</h1>
        <p class="ops-subtitle">{{ OPS_EVENTS_TEXT.subtitle }}</p>
      </div>
      <div class="ops-counts" data-testid="ops-counts">
        <span class="ops-count ops-count--info" data-testid="ops-count-info">
          {{ OPS_EVENTS_TEXT.countInfo }} {{ counts.info }}
        </span>
        <span class="ops-count ops-count--warn" data-testid="ops-count-warn">
          {{ OPS_EVENTS_TEXT.countWarn }} {{ counts.warn }}
        </span>
        <span class="ops-count ops-count--error" data-testid="ops-count-error">
          {{ OPS_EVENTS_TEXT.countError }} {{ counts.error }}
        </span>
      </div>
    </header>

    <section class="ops-card ops-filters" aria-label="消息筛选">
      <div class="ops-filter-row">
        <div class="ops-filter">
          <span class="ops-filter__label">{{ OPS_EVENTS_TEXT.filterLevel }}</span>
          <div class="ops-pills">
            <button
              v-for="level in OPS_LEVELS"
              :key="level"
              type="button"
              class="ops-pill"
              :class="[
                `ops-pill--${level.toLowerCase()}`,
                { 'ops-pill--active': isLevelSelected(level) },
              ]"
              :aria-pressed="isLevelSelected(level)"
              :data-testid="`ops-level-${level}`"
              @click="toggleLevel(level)"
            >
              {{ OPS_LEVEL_LABELS[level] }}
            </button>
          </div>
        </div>

        <label class="ops-filter">
          <span class="ops-filter__label">{{ OPS_EVENTS_TEXT.filterType }}</span>
          <select
            v-model="selectedType"
            class="ops-input"
            data-testid="ops-type-filter"
            @change="onFilterChange"
          >
            <option value="">{{ OPS_EVENTS_TEXT.typeAll }}</option>
            <option v-for="type in OPS_TYPES" :key="type" :value="type">
              {{ OPS_TYPE_LABELS[type] }}
            </option>
          </select>
        </label>

        <label class="ops-filter ops-filter--grow">
          <span class="ops-filter__label">{{ OPS_EVENTS_TEXT.filterKeyword }}</span>
          <input
            v-model="keywordInput"
            class="ops-input"
            type="search"
            name="keyword"
            maxlength="100"
            :placeholder="OPS_EVENTS_TEXT.keywordPlaceholder"
            data-testid="ops-keyword-input"
            @keyup.enter="applyKeyword"
          />
        </label>

        <label class="ops-filter">
          <span class="ops-filter__label">{{ OPS_EVENTS_TEXT.filterTime }}</span>
          <select
            v-model="timeRange"
            class="ops-input"
            data-testid="ops-time-filter"
            @change="onFilterChange"
          >
            <option
              v-for="option in OPS_EVENT_TIME_OPTIONS"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </option>
          </select>
        </label>
      </div>

      <div class="ops-filter-actions">
        <AppButton
          type="button"
          class="inline-button"
          data-testid="ops-query"
          :loading="isLoading"
          @click="applyKeyword"
        >
          {{ OPS_EVENTS_TEXT.query }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="ops-reset"
          @click="resetFilters"
        >
          {{ OPS_EVENTS_TEXT.reset }}
        </AppButton>
        <label class="ops-toggle">
          <input v-model="autoRefresh" type="checkbox" data-testid="ops-auto-refresh" />
          <span>{{ OPS_EVENTS_TEXT.autoRefresh }}</span>
        </label>
        <span class="ops-toggle-hint">{{ OPS_EVENTS_TEXT.autoRefreshHint }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button ops-purge-open"
          data-testid="ops-purge-open"
          @click="togglePurgePanel"
        >
          {{ OPS_EVENTS_TEXT.purge }}
        </AppButton>
      </div>

      <div v-if="purgePanelOpen" class="ops-purge" data-testid="ops-purge-panel">
        <label class="ops-purge__field">
          <span class="ops-filter__label">{{ OPS_EVENTS_TEXT.purgeDaysLabel }}</span>
          <select
            class="ops-input"
            data-testid="ops-purge-days"
            :value="purgeDays"
            @change="onPurgeDaysChange"
          >
            <option v-for="days in OPS_PURGE_DAY_OPTIONS" :key="days" :value="days">
              {{ days }} {{ OPS_EVENTS_TEXT.purgeDaysUnit }}
            </option>
          </select>
        </label>
        <p class="ops-purge__warning" data-testid="ops-purge-warning">{{ purgeWarning }}</p>
        <div class="ops-purge__actions">
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="ops-purge-cancel"
            :disabled="isPurging"
            @click="togglePurgePanel"
          >
            {{ OPS_EVENTS_TEXT.purgeCancel }}
          </AppButton>
          <AppButton
            type="button"
            class="inline-button"
            data-testid="ops-purge-confirm"
            :loading="isPurging"
            @click="confirmPurge"
          >
            {{ OPS_EVENTS_TEXT.purgeConfirm }}
          </AppButton>
        </div>
      </div>
    </section>

    <p
      v-if="actionNotice"
      class="ops-notice ops-notice--success"
      role="status"
      data-testid="ops-action-notice"
    >
      {{ actionNotice }}
    </p>
    <p
      v-if="actionError"
      class="ops-notice ops-notice--error"
      role="alert"
      data-testid="ops-action-error"
    >
      {{ actionError }}
    </p>

    <section class="ops-card" aria-label="消息列表">
      <div v-if="isLoading" class="ops-state" role="status" data-testid="ops-events-loading">
        {{ OPS_EVENTS_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="ops-state ops-state--error"
        role="alert"
        data-testid="ops-events-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="ops-events-retry"
          @click="loadEvents"
        >
          {{ OPS_EVENTS_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="ops-state" data-testid="ops-events-empty">
        {{ emptyText }}
      </div>

      <div v-else class="ops-table-wrap">
        <table class="ops-table" data-testid="ops-events-table">
          <thead>
            <tr>
              <th scope="col">{{ OPS_EVENTS_TEXT.colTime }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colLevel }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colType }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colEndpoint }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colStatus }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colDuration }}</th>
              <th scope="col">{{ OPS_EVENTS_TEXT.colActor }}</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in items"
              :key="item.eventId"
              class="ops-row"
              tabindex="0"
              data-testid="ops-event-row"
              :data-event-id="item.eventId"
              @click="openDetail(item)"
              @keydown.enter="openDetail(item)"
            >
              <td :title="formatDateTime(item.occurredAt)">
                {{ formatTimeOfDay(item.occurredAt) }}
              </td>
              <td>
                <span class="ops-level-cell">
                  <span
                    class="ops-dot"
                    :class="`ops-dot--${item.level.toLowerCase()}`"
                    aria-hidden="true"
                  />
                  <span>{{ levelText(item.level) }}</span>
                </span>
              </td>
              <td>{{ typeText(item.eventType) }}</td>
              <td class="ops-endpoint">
                <span class="ops-method">{{ item.httpMethod ?? EMPTY_PLACEHOLDER }}</span>
                <span class="ops-path" :title="item.httpPath ?? EMPTY_PLACEHOLDER">
                  {{ item.httpPath ?? EMPTY_PLACEHOLDER }}
                </span>
              </td>
              <td>{{ item.httpStatus ?? EMPTY_PLACEHOLDER }}</td>
              <td>{{ formatDuration(item.durationMs) }}</td>
              <td>{{ actorText(item.actorRole) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <footer class="ops-pagination">
      <span class="ops-pagination__summary" data-testid="ops-events-page-summary">
        {{ pageSummary }}
      </span>
      <div class="ops-pagination__controls">
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="ops-prev-page"
          :disabled="!canPrevPage"
          @click="goToPage(-1)"
        >
          {{ OPS_EVENTS_TEXT.prevPage }}
        </AppButton>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="ops-next-page"
          :disabled="!canNextPage"
          @click="goToPage(1)"
        >
          {{ OPS_EVENTS_TEXT.nextPage }}
        </AppButton>
      </div>
    </footer>

    <div v-if="detailOpen" class="ops-drawer-layer">
      <div class="ops-drawer-backdrop" aria-hidden="true" @click="closeDetail" />
      <aside class="ops-drawer" aria-label="消息详情" data-testid="ops-detail-drawer">
        <header class="ops-drawer__header">
          <h2 class="ops-drawer__title">{{ OPS_EVENTS_TEXT.drawerTitle }}</h2>
          <AppButton
            type="button"
            variant="secondary"
            class="inline-button"
            data-testid="ops-detail-close"
            @click="closeDetail"
          >
            {{ OPS_EVENTS_TEXT.drawerClose }}
          </AppButton>
        </header>

        <div class="ops-drawer__body">
          <p v-if="detailLoading" class="ops-state" role="status" data-testid="ops-detail-loading">
            {{ OPS_EVENTS_TEXT.drawerLoading }}
          </p>
          <p
            v-else-if="detailError"
            class="ops-notice ops-notice--error"
            role="alert"
            data-testid="ops-detail-error"
          >
            {{ detailError }}
          </p>
          <template v-else-if="detailEvent">
            <dl class="ops-detail">
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldEventId }}</dt>
                <dd>{{ detailField(detailEvent.eventId) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldTime }}</dt>
                <dd>{{ detailField(detailEvent.occurredAt) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldLevel }}</dt>
                <dd>{{ levelText(detailEvent.level) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldType }}</dt>
                <dd>{{ typeText(detailEvent.eventType) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldEndpoint }}</dt>
                <dd>{{ endpointText(detailEvent.httpMethod, detailEvent.httpPath) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldStatus }}</dt>
                <dd data-testid="ops-detail-status">{{ detailField(detailEvent.httpStatus) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldDuration }}</dt>
                <dd>{{ formatDuration(detailEvent.durationMs) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldTraceId }}</dt>
                <dd data-testid="ops-detail-trace-id">{{ detailField(detailEvent.traceId) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldClientIp }}</dt>
                <dd>{{ detailField(detailEvent.clientIp) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldActor }}</dt>
                <dd>{{ actorText(detailEvent.actorRole) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldActorId }}</dt>
                <dd>{{ detailField(detailEvent.actorUserId) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldSource }}</dt>
                <dd>{{ detailField(detailEvent.source) }}</dd>
              </div>
              <div class="ops-detail__row">
                <dt>{{ OPS_EVENTS_TEXT.fieldMessage }}</dt>
                <dd>{{ detailField(detailEvent.message) }}</dd>
              </div>
            </dl>

            <section class="ops-detail__detail">
              <h3 class="ops-detail__subtitle">{{ OPS_EVENTS_TEXT.fieldDetail }}</h3>
              <pre v-if="detailJson !== null" class="ops-json" v-text="detailJson"></pre>
              <p v-else class="ops-empty" data-testid="ops-detail-empty">
                {{ OPS_EVENTS_TEXT.detailEmpty }}
              </p>
            </section>
          </template>
        </div>
      </aside>
    </div>
  </main>
</template>

<style scoped>
.ops-page {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 78rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.ops-header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
  align-items: flex-end;
  justify-content: space-between;
}

.ops-header__intro {
  display: grid;
  gap: var(--space-1);
}

.ops-eyebrow {
  margin: 0;
  color: var(--color-primary);
  font-size: 0.82rem;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.ops-title {
  margin: 0;
  color: var(--color-text);
  font-size: clamp(1.5rem, 3vw, 2rem);
  line-height: 1.25;
}

.ops-subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.94rem;
  line-height: 1.6;
}

.ops-counts {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.ops-count {
  padding: var(--space-1) var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.82rem;
  font-weight: 600;
  white-space: nowrap;
}

.ops-count--info {
  color: var(--color-success);
  background: var(--color-success-soft);
}

.ops-count--warn {
  color: var(--color-text);
  background: var(--color-highlight);
}

.ops-count--error {
  color: var(--color-danger);
  background: var(--color-danger-soft);
}

.ops-card {
  min-width: 0;
  max-width: 100%;
  padding: clamp(1rem, 2.5vw, 1.5rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.ops-filters {
  display: grid;
  gap: var(--space-4);
}

.ops-filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
  align-items: flex-end;
}

.ops-filter {
  display: grid;
  gap: var(--space-2);
}

.ops-filter--grow {
  flex: 1 1 16rem;
}

.ops-filter__label {
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
}

.ops-input {
  width: 100%;
  min-width: 8rem;
  padding: 0.5rem 0.7rem;
  color: var(--color-text);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
}

.ops-pills {
  display: flex;
  gap: var(--space-2);
}

.ops-pill {
  padding: 0.42rem 0.85rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.ops-pill--active.ops-pill--info {
  color: var(--color-success);
  background: var(--color-success-soft);
  border-color: var(--color-success);
}

.ops-pill--active.ops-pill--warn {
  color: var(--color-text);
  background: var(--color-highlight);
  border-color: var(--color-text-muted);
}

.ops-pill--active.ops-pill--error {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger);
}

.ops-filter-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.inline-button {
  width: auto;
  padding: 0.5rem 1.1rem;
}

.ops-toggle {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
}

.ops-toggle-hint {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.ops-purge-open {
  margin-left: auto;
}

.ops-purge {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: flex-end;
  padding: var(--space-4);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-sm);
}

.ops-purge__field {
  display: grid;
  gap: var(--space-2);
}

.ops-purge__warning {
  flex: 1 1 16rem;
  margin: 0;
  color: var(--color-danger);
  font-size: 0.88rem;
  line-height: 1.5;
}

.ops-purge__actions {
  display: flex;
  gap: var(--space-2);
}

.ops-notice {
  margin: 0;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-sm);
  font-size: 0.9rem;
}

.ops-notice--success {
  color: var(--color-success);
  background: var(--color-success-soft);
  border: 1px solid var(--color-success-border);
}

.ops-notice--error {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
}

.ops-state {
  display: grid;
  gap: var(--space-3);
  justify-items: center;
  margin: 0;
  padding: var(--space-6) var(--space-4);
  color: var(--color-text-muted);
  text-align: center;
}

.ops-state--error {
  color: var(--color-danger);
}

.ops-empty {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.ops-table-wrap {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.ops-table {
  width: 100%;
  min-width: 900px;
  border-collapse: collapse;
  font-size: 0.88rem;
}

.ops-table th,
.ops-table td {
  padding: var(--space-3);
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  white-space: nowrap;
}

.ops-table th {
  color: var(--color-text-subtle);
  background: var(--color-surface-muted);
  font-size: 0.8rem;
  font-weight: 600;
}

.ops-row {
  cursor: pointer;
}

.ops-row:hover td {
  background: var(--color-surface-muted);
}

.ops-row:focus-visible {
  outline: 2px solid var(--color-primary);
  outline-offset: -2px;
}

.ops-level-cell {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
}

.ops-dot {
  width: 0.55rem;
  height: 0.55rem;
  border-radius: 999px;
}

.ops-dot--info {
  background: var(--color-success);
}

.ops-dot--warn {
  background: var(--color-highlight);
  border: 1px solid var(--color-text-muted);
}

.ops-dot--error {
  background: var(--color-danger);
}

.ops-endpoint {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  max-width: 24rem;
}

.ops-method {
  color: var(--color-text-subtle);
  font-weight: 700;
}

.ops-path {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ops-pagination {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  color: var(--color-text-muted);
  font-size: 0.88rem;
}

.ops-pagination__controls {
  display: flex;
  gap: var(--space-2);
}

.ops-drawer-layer {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: flex;
  justify-content: flex-end;
}

.ops-drawer-backdrop {
  position: absolute;
  inset: 0;
  background: var(--color-backdrop);
}

.ops-drawer {
  position: relative;
  display: flex;
  flex-direction: column;
  width: min(420px, 100%);
  height: 100%;
  background: var(--color-surface);
  border-left: 1px solid var(--color-border);
  box-shadow: var(--shadow-card);
  overflow: hidden;
}

.ops-drawer__header {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4) var(--space-5);
  border-bottom: 1px solid var(--color-border);
}

.ops-drawer__title {
  margin: 0;
  color: var(--color-text);
  font-size: 1.05rem;
}

.ops-drawer__body {
  display: grid;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5) var(--space-6);
  overflow-y: auto;
}

.ops-detail {
  display: grid;
  gap: var(--space-2);
  margin: 0;
}

.ops-detail__row {
  display: grid;
  grid-template-columns: 6rem minmax(0, 1fr);
  gap: var(--space-3);
  align-items: start;
  font-size: 0.88rem;
}

.ops-detail__row dt {
  color: var(--color-text-subtle);
  font-weight: 600;
}

.ops-detail__row dd {
  margin: 0;
  color: var(--color-text);
  overflow-wrap: anywhere;
}

.ops-detail__detail {
  display: grid;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--color-border);
}

.ops-detail__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.ops-json {
  margin: 0;
  padding: var(--space-3);
  color: var(--color-text);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  font-size: 0.8rem;
  line-height: 1.5;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

@media (max-width: 719px) {
  .ops-purge-open {
    margin-left: 0;
  }
}
</style>
