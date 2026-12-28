<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'

import { ApiClientError } from '../../api/http'
import { opsApi } from '../../api/ops'
import type { OpsAuditItem, OpsAuditListData, OpsAuditResult } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import {
  OPS_AUDIT_DEFAULT_TIME_RANGE,
  OPS_AUDIT_PAGE_SIZE,
  OPS_AUDIT_RESULT_OPTIONS,
  OPS_AUDIT_ROLE_OPTIONS,
  OPS_AUDIT_TEXT,
  OPS_AUDIT_TIME_OPTIONS,
  type OpsAuditTimeRangeValue,
} from '../../constants/ops'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../../utils/format'

const T = OPS_AUDIT_TEXT

const filters = reactive({
  actorRole: '',
  action: '',
  result: '' as '' | OpsAuditResult,
  keyword: '',
  timeRange: OPS_AUDIT_DEFAULT_TIME_RANGE as OpsAuditTimeRangeValue,
})

const data = ref<OpsAuditListData | null>(null)
const currentPage = ref(1)
const isLoading = ref(false)
const loadError = ref('')
let latestRequestId = 0

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return T.errorPrefix
}

function fromInstant(hours: number | null): string | undefined {
  if (hours === null) return undefined
  return new Date(Date.now() - hours * 3_600_000).toISOString()
}

function selectedHours(): number | null {
  const option = OPS_AUDIT_TIME_OPTIONS.find((item) => item.value === filters.timeRange)
  return option ? option.hours : null
}

async function loadAudit(page = currentPage.value): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const result = await opsApi.listOpsAudit({
      actorRole: filters.actorRole || undefined,
      action: filters.action.trim() || undefined,
      result: filters.result || undefined,
      keyword: filters.keyword.trim() || undefined,
      from: fromInstant(selectedHours()),
      page,
      pageSize: OPS_AUDIT_PAGE_SIZE,
    })
    if (requestId !== latestRequestId) return
    data.value = result
    currentPage.value = result.page.page
  } catch (error) {
    if (requestId !== latestRequestId) return
    data.value = null
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function submitFilters(): void {
  void loadAudit(1)
}

function resetFilters(): void {
  filters.actorRole = ''
  filters.action = ''
  filters.result = ''
  filters.keyword = ''
  filters.timeRange = OPS_AUDIT_DEFAULT_TIME_RANGE
  void loadAudit(1)
}

function goPrev(): void {
  if (currentPage.value > 1 && !isLoading.value) void loadAudit(currentPage.value - 1)
}

function goNext(): void {
  const page = data.value?.page
  if (page && currentPage.value < page.totalPages && !isLoading.value) {
    void loadAudit(currentPage.value + 1)
  }
}

onMounted(() => {
  void loadAudit(1)
})

const canPrev = computed(() => currentPage.value > 1 && !isLoading.value)
const canNext = computed(() => {
  const page = data.value?.page
  return !!page && currentPage.value < page.totalPages && !isLoading.value
})

function actorText(item: OpsAuditItem): string {
  if (item.actorEmail) return item.actorEmail
  if (item.actorUserId) return item.actorUserId
  return T.actorUnknown
}

function actorRoleText(role: string | null): string {
  if (!role) return EMPTY_PLACEHOLDER
  return T.roleLabels[role] ?? role
}

function resultText(result: OpsAuditResult): string {
  return result === 'SUCCESS' ? T.resultSuccess : T.resultFailure
}

function resultClass(result: OpsAuditResult): string {
  return result === 'SUCCESS' ? 'audit-badge--success' : 'audit-badge--failure'
}
</script>

<template>
  <main class="ops-page">
    <header class="ops-header">
      <div class="ops-header__intro">
        <p class="ops-eyebrow">{{ T.eyebrow }}</p>
        <h1 class="ops-title">{{ T.title }}</h1>
        <p class="ops-subtitle">{{ T.subtitle }}</p>
      </div>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        :loading="isLoading"
        data-testid="ops-audit-refresh"
        @click="loadAudit()"
      >
        {{ T.refresh }}
      </AppButton>
    </header>

    <section class="ops-card" aria-label="筛选">
      <form class="audit-filters" @submit.prevent="submitFilters">
        <label class="audit-field">
          <span>{{ T.filterRole }}</span>
          <select v-model="filters.actorRole" data-testid="ops-audit-role">
            <option
              v-for="option in OPS_AUDIT_ROLE_OPTIONS"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </option>
          </select>
        </label>
        <label class="audit-field">
          <span>{{ T.filterAction }}</span>
          <input
            v-model="filters.action"
            type="text"
            maxlength="64"
            :placeholder="T.actionPlaceholder"
            data-testid="ops-audit-action"
          />
        </label>
        <label class="audit-field">
          <span>{{ T.filterResult }}</span>
          <select v-model="filters.result" data-testid="ops-audit-result">
            <option
              v-for="option in OPS_AUDIT_RESULT_OPTIONS"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </option>
          </select>
        </label>
        <label class="audit-field audit-field--grow">
          <span>{{ T.filterKeyword }}</span>
          <input
            v-model="filters.keyword"
            type="text"
            maxlength="100"
            :placeholder="T.keywordPlaceholder"
            data-testid="ops-audit-keyword"
          />
        </label>
        <label class="audit-field">
          <span>{{ T.filterTime }}</span>
          <select v-model="filters.timeRange" data-testid="ops-audit-time">
            <option
              v-for="option in OPS_AUDIT_TIME_OPTIONS"
              :key="option.value"
              :value="option.value"
            >
              {{ option.label }}
            </option>
          </select>
        </label>
        <div class="audit-actions">
          <AppButton type="submit" :loading="isLoading" data-testid="ops-audit-submit">
            {{ T.query }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            data-testid="ops-audit-reset"
            @click="resetFilters"
          >
            {{ T.reset }}
          </AppButton>
        </div>
      </form>
    </section>

    <section
      v-if="isLoading && !data"
      class="ops-card ops-state"
      role="status"
      data-testid="ops-audit-loading"
    >
      {{ T.loading }}
    </section>

    <section
      v-else-if="loadError"
      class="ops-card ops-state ops-state--error"
      role="alert"
      data-testid="ops-audit-error"
    >
      <p class="ops-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="ops-audit-retry"
        @click="loadAudit()"
      >
        {{ T.retry }}
      </AppButton>
    </section>

    <template v-else-if="data">
      <section class="ops-card audit-summary" aria-label="统计">
        <dl class="ops-counters">
          <div class="ops-counter">
            <dt>{{ T.countSuccess }}</dt>
            <dd data-testid="ops-audit-count-success">{{ data.counts.success }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countFailure }}</dt>
            <dd data-testid="ops-audit-count-failure">{{ data.counts.failure }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countTotal }}</dt>
            <dd data-testid="ops-audit-count-total">{{ data.counts.total }}</dd>
          </div>
        </dl>
      </section>

      <section class="ops-card" aria-label="审计记录">
        <div v-if="data.items.length > 0" class="audit-table-wrap">
          <table class="audit-table">
            <thead>
              <tr>
                <th scope="col">{{ T.colTime }}</th>
                <th scope="col">{{ T.colActor }}</th>
                <th scope="col">{{ T.colAction }}</th>
                <th scope="col">{{ T.colResult }}</th>
                <th scope="col">{{ T.colTarget }}</th>
                <th scope="col">{{ T.colIp }}</th>
                <th scope="col">{{ T.colNote }}</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="item in data.items"
                :key="item.id"
                :data-testid="`ops-audit-row-${item.id}`"
              >
                <td class="audit-nowrap">{{ formatDateTime(item.occurredAt) }}</td>
                <td>
                  <span class="audit-actor">{{ actorText(item) }}</span>
                  <span class="audit-role">{{ actorRoleText(item.actorRole) }}</span>
                </td>
                <td class="audit-mono">{{ item.action }}</td>
                <td>
                  <span class="audit-badge" :class="resultClass(item.result)">
                    {{ resultText(item.result) }}
                  </span>
                </td>
                <td>{{ item.targetEmail || T.targetNone }}</td>
                <td class="audit-mono">{{ item.ipAddress || EMPTY_PLACEHOLDER }}</td>
                <td class="audit-note">
                  {{ item.note || EMPTY_PLACEHOLDER }}
                  <span v-if="item.traceId" class="audit-trace">链路 {{ item.traceId }}</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="ops-hint" data-testid="ops-audit-empty">{{ T.empty }}</p>

        <footer class="audit-pager">
          <span class="audit-page-summary" data-testid="ops-audit-page-summary">
            {{ T.pageSummaryPrefix }}{{ data.page.page }}{{ T.pageSummaryMiddle
            }}{{ data.page.totalPages }}{{ T.pageSummarySuffix }}{{ data.page.total
            }}{{ T.pageSummaryTail }}
          </span>
          <div class="audit-pager__buttons">
            <AppButton
              type="button"
              variant="secondary"
              class="inline-button"
              :disabled="!canPrev"
              data-testid="ops-audit-prev"
              @click="goPrev"
            >
              {{ T.prevPage }}
            </AppButton>
            <AppButton
              type="button"
              variant="secondary"
              class="inline-button"
              :disabled="!canNext"
              data-testid="ops-audit-next"
              @click="goNext"
            >
              {{ T.nextPage }}
            </AppButton>
          </div>
        </footer>
      </section>
    </template>
  </main>
</template>

<style scoped>
.ops-page {
  display: grid;
  gap: var(--space-5);
  width: min(100%, 72rem);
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

.inline-button {
  width: auto;
  padding: 0.5rem 1.1rem;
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

.ops-state {
  display: grid;
  gap: var(--space-3);
  justify-items: start;
  color: var(--color-text-muted);
}

.ops-state--error {
  color: var(--color-danger);
}

.ops-state__text {
  margin: 0;
}

.ops-hint {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.audit-filters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
  gap: var(--space-3) var(--space-4);
  align-items: end;
}

.audit-field {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.audit-field--grow {
  grid-column: span 2;
}

.audit-field span {
  color: var(--color-text-muted);
  font-size: 0.84rem;
  font-weight: 600;
}

.audit-field input,
.audit-field select {
  width: 100%;
  min-width: 0;
  padding: var(--space-2) var(--space-3);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text);
  font-size: 0.92rem;
}

.audit-actions {
  display: flex;
  gap: var(--space-2);
  justify-content: flex-end;
}

.audit-summary .ops-counters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr));
  gap: var(--space-4);
  margin: 0;
}

.ops-counter {
  display: grid;
  gap: var(--space-1);
}

.ops-counter dt {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.ops-counter dd {
  margin: 0;
  color: var(--color-text);
  font-size: 1.2rem;
  font-weight: 700;
}

.audit-table-wrap {
  overflow-x: auto;
}

.audit-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.88rem;
}

.audit-table th,
.audit-table td {
  padding: var(--space-2) var(--space-3);
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: top;
}

.audit-table th {
  color: var(--color-text-muted);
  font-weight: 600;
  white-space: nowrap;
}

.audit-nowrap {
  white-space: nowrap;
}

.audit-mono {
  font-family: var(--font-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
  font-size: 0.84rem;
  white-space: nowrap;
}

.audit-actor {
  display: block;
  color: var(--color-text);
  overflow-wrap: anywhere;
}

.audit-role {
  display: block;
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.audit-note {
  min-width: 14rem;
  color: var(--color-text-muted);
  line-height: 1.5;
}

.audit-trace {
  display: block;
  color: var(--color-text-subtle);
  font-size: 0.78rem;
}

.audit-badge {
  display: inline-block;
  padding: 2px var(--space-2);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
}

.audit-badge--success {
  color: var(--color-success);
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
}

.audit-badge--failure {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
}

.audit-pager {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  margin-top: var(--space-4);
}

.audit-page-summary {
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.audit-pager__buttons {
  display: flex;
  gap: var(--space-2);
}
</style>
