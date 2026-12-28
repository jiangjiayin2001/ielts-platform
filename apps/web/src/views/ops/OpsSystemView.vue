<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { ApiClientError } from '../../api/http'
import { opsApi } from '../../api/ops'
import type { OpsHealthStatus, OpsSystem } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import { OPS_DEPENDENCY_LABELS, OPS_STATUS_LABELS, OPS_SYSTEM_TEXT } from '../../constants/ops'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../../utils/format'

const T = OPS_SYSTEM_TEXT

const KIND_LABELS: Record<string, string> = {
  AUDIO: T.labelKindAUDIO,
  IMAGE: T.labelKindIMAGE,
  PDF: T.labelKindPDF,
}

const system = ref<OpsSystem | null>(null)
const isLoading = ref(false)
const loadError = ref('')
let latestRequestId = 0

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return T.errorPrefix
}

async function loadSystem(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await opsApi.getOpsSystem()
    if (requestId !== latestRequestId) return
    system.value = data
  } catch (error) {
    if (requestId !== latestRequestId) return
    system.value = null
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

onMounted(() => {
  void loadSystem()
})

/** 容量统一展示：B / KB / MB / GB；0 也照实显示，不隐藏。 */
function formatCapacity(bytes?: number | null): string {
  if (bytes === null || bytes === undefined || !Number.isFinite(bytes) || bytes < 0) {
    return EMPTY_PLACEHOLDER
  }
  if (bytes < 1024) return `${Math.round(bytes)} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let value = bytes / 1024
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index += 1
  }
  return `${value.toFixed(value >= 100 ? 0 : 1)} ${units[index]}`
}

function formatUptime(seconds?: number | null): string {
  if (seconds === null || seconds === undefined || !Number.isFinite(seconds)) {
    return EMPTY_PLACEHOLDER
  }
  const total = Math.max(0, Math.floor(seconds))
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分钟`
  return `${minutes} 分钟`
}

const heapText = computed(() => {
  const runtime = system.value?.runtime
  if (!runtime) return EMPTY_PLACEHOLDER
  return `${formatCapacity(runtime.heapUsedBytes)} / ${formatCapacity(runtime.heapMaxBytes)}`
})

const diskText = computed(() => {
  const storage = system.value?.storage
  if (!storage) return EMPTY_PLACEHOLDER
  return `${formatCapacity(storage.diskFreeBytes)} 可用 / ${formatCapacity(storage.diskTotalBytes)}`
})

const poolText = computed(() => {
  const pool = system.value?.database.pool
  if (!pool) return T.poolMissing
  return T.poolFormat
    .replace('{active}', String(pool.active))
    .replace('{idle}', String(pool.idle))
    .replace('{total}', String(pool.total))
    .replace('{max}', String(pool.max))
    .replace('{waiting}', String(pool.waiting))
})

const hitRateText = computed(() => {
  const rate = system.value?.redis.hitRate
  if (rate === null || rate === undefined) return EMPTY_PLACEHOLDER
  return `${(rate * 100).toFixed(1)}%`
})

const redisMemoryText = computed(() => {
  const redis = system.value?.redis
  if (!redis) return EMPTY_PLACEHOLDER
  const used = formatCapacity(redis.usedMemoryBytes)
  if (redis.maxMemoryBytes === null || redis.maxMemoryBytes === undefined) {
    return `${used}（${T.redisNoLimit}）`
  }
  return `${used} / ${formatCapacity(redis.maxMemoryBytes)}`
})

function statusText(status: OpsHealthStatus | null | undefined): string {
  if (!status) return EMPTY_PLACEHOLDER
  return OPS_STATUS_LABELS[status] ?? status
}

function statusClass(status: OpsHealthStatus | null | undefined): string {
  if (status === 'UP') return 'ops-status--up'
  if (status === 'DEGRADED') return 'ops-status--degraded'
  if (status === 'DOWN') return 'ops-status--down'
  return 'ops-status--unknown'
}

function kindLabel(kind: string): string {
  return KIND_LABELS[kind] ?? kind
}

function dependencyLabel(name: string): string {
  return OPS_DEPENDENCY_LABELS[name] ?? name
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
        data-testid="ops-system-refresh"
        @click="loadSystem"
      >
        {{ T.refresh }}
      </AppButton>
    </header>

    <section
      v-if="isLoading"
      class="ops-card ops-state"
      role="status"
      data-testid="ops-system-loading"
    >
      {{ T.loading }}
    </section>

    <section
      v-else-if="loadError"
      class="ops-card ops-state ops-state--error"
      role="alert"
      data-testid="ops-system-error"
    >
      <p class="ops-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="ops-system-retry"
        @click="loadSystem"
      >
        {{ T.retry }}
      </AppButton>
    </section>

    <template v-else-if="system">
      <p class="ops-timestamp" data-testid="ops-system-generated-at">
        {{ T.updatedPrefix }}{{ formatDateTime(system.generatedAt) }}
      </p>

      <section class="ops-card" aria-labelledby="ops-system-runtime-title">
        <h2 id="ops-system-runtime-title" class="ops-section-title">{{ T.runtimeTitle }}</h2>
        <dl class="ops-facts">
          <div class="ops-fact">
            <dt>{{ T.labelAppVersion }}</dt>
            <dd data-testid="ops-system-app-version">
              {{ system.runtime.appVersion || T.unknown }}
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelJava }}</dt>
            <dd>{{ system.runtime.javaVersion || EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelSpringBoot }}</dt>
            <dd>{{ system.runtime.springBootVersion || EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelStartedAt }}</dt>
            <dd>{{ formatDateTime(system.runtime.startedAt) }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelUptime }}</dt>
            <dd data-testid="ops-system-uptime">
              {{ formatUptime(system.runtime.uptimeSeconds) }}
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelOs }}</dt>
            <dd>
              {{ system.runtime.osName || EMPTY_PLACEHOLDER }}
              {{ system.runtime.osArch ? `· ${system.runtime.osArch}` : '' }}
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelProcessors }}</dt>
            <dd>{{ system.runtime.processors }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelHeap }}</dt>
            <dd>{{ heapText }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelNonHeap }}</dt>
            <dd>{{ formatCapacity(system.runtime.nonHeapUsedBytes) }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelThreads }}</dt>
            <dd>{{ system.runtime.liveThreads }} / 峰值 {{ system.runtime.peakThreads }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelLoad }}</dt>
            <dd>
              {{
                system.runtime.systemLoadAverage === null
                  ? EMPTY_PLACEHOLDER
                  : system.runtime.systemLoadAverage.toFixed(2)
              }}
            </dd>
          </div>
        </dl>
      </section>

      <section class="ops-card" aria-labelledby="ops-system-storage-title">
        <h2 id="ops-system-storage-title" class="ops-section-title">{{ T.storageTitle }}</h2>
        <dl class="ops-facts">
          <div class="ops-fact ops-fact--wide">
            <dt>{{ T.labelStorageRoot }}</dt>
            <dd class="ops-mono" data-testid="ops-system-storage-root">
              {{ system.storage.root }}
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelStorageFiles }}</dt>
            <dd>{{ system.storage.files }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelStorageBytes }}</dt>
            <dd>{{ formatCapacity(system.storage.bytes) }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelDisk }}</dt>
            <dd data-testid="ops-system-disk">{{ diskText }}</dd>
          </div>
        </dl>
        <p v-if="system.storage.truncated" class="ops-hint">{{ T.storageTruncated }}</p>
        <ul v-if="system.storage.kinds.length > 0" class="ops-chips">
          <li v-for="kind in system.storage.kinds" :key="kind.kind" class="ops-chip">
            {{ kindLabel(kind.kind) }} · {{ kind.files }} 个 · {{ formatCapacity(kind.bytes) }}
          </li>
        </ul>
        <p v-else class="ops-hint">{{ T.storageEmpty }}</p>
      </section>

      <section class="ops-card" aria-labelledby="ops-system-db-title">
        <h2 id="ops-system-db-title" class="ops-section-title">{{ T.databaseTitle }}</h2>
        <dl class="ops-facts">
          <div class="ops-fact">
            <dt>{{ T.labelDbVersion }}</dt>
            <dd data-testid="ops-system-db-version">
              {{ system.database.version || EMPTY_PLACEHOLDER }}
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelSchemaVersion }}</dt>
            <dd>{{ system.database.schemaVersion || EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelDbBytes }}</dt>
            <dd>{{ formatCapacity(system.database.totalBytes) }}</dd>
          </div>
          <div class="ops-fact ops-fact--wide">
            <dt>{{ T.labelPool }}</dt>
            <dd data-testid="ops-system-pool">{{ poolText }}</dd>
          </div>
        </dl>
        <h3 class="ops-subtitle-title">{{ T.tableTitle }}</h3>
        <div v-if="system.database.tables.length > 0" class="ops-table-wrap">
          <table class="ops-table">
            <thead>
              <tr>
                <th scope="col">{{ T.colTable }}</th>
                <th scope="col">{{ T.colRows }}</th>
                <th scope="col">{{ T.colData }}</th>
                <th scope="col">{{ T.colIndex }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="table in system.database.tables" :key="table.table">
                <td class="ops-mono">{{ table.table }}</td>
                <td>{{ table.rows.toLocaleString('zh-CN') }}</td>
                <td>{{ formatCapacity(table.dataBytes) }}</td>
                <td>{{ formatCapacity(table.indexBytes) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="ops-hint">{{ T.tablesEmpty }}</p>
      </section>

      <section class="ops-card" aria-labelledby="ops-system-redis-title">
        <h2 id="ops-system-redis-title" class="ops-section-title">{{ T.redisTitle }}</h2>
        <dl class="ops-facts">
          <div class="ops-fact">
            <dt>{{ T.labelRedisStatus }}</dt>
            <dd>
              <span
                class="ops-badge"
                :class="statusClass(system.redis.status)"
                data-testid="ops-system-redis-status"
              >
                {{ statusText(system.redis.status) }}
              </span>
              <span class="ops-inline-hint">{{ system.redis.detail || '' }}</span>
            </dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelRedisVersion }}</dt>
            <dd>{{ system.redis.version || EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelRedisMemory }}</dt>
            <dd>{{ redisMemoryText }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelRedisKeys }}</dt>
            <dd>{{ system.redis.keys ?? EMPTY_PLACEHOLDER }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelRedisHitRate }}</dt>
            <dd>{{ hitRateText }}</dd>
          </div>
          <div class="ops-fact">
            <dt>{{ T.labelRedisClients }}</dt>
            <dd>{{ system.redis.connectedClients ?? EMPTY_PLACEHOLDER }}</dd>
          </div>
        </dl>
      </section>

      <section aria-labelledby="ops-system-deps-title">
        <h2 id="ops-system-deps-title" class="ops-section-title">{{ T.dependencyTitle }}</h2>
        <div v-if="system.dependencies.length > 0" class="ops-components">
          <article
            v-for="dependency in system.dependencies"
            :key="dependency.name"
            class="ops-card ops-component"
            :data-testid="`ops-dependency-${dependency.name}`"
          >
            <header class="ops-component__header">
              <h3 class="ops-component__name">{{ dependencyLabel(dependency.name) }}</h3>
              <span class="ops-badge" :class="statusClass(dependency.status)">
                {{ statusText(dependency.status) }}
              </span>
            </header>
            <p class="ops-component__detail">
              {{ dependency.detail || EMPTY_PLACEHOLDER }}
            </p>
            <p class="ops-component__meta">
              {{ T.dependencyLatency }} {{ dependency.latencyMs }}ms
            </p>
          </article>
        </div>
        <p v-else class="ops-card ops-hint">{{ T.dependencyEmpty }}</p>
      </section>

      <section class="ops-card" aria-labelledby="ops-system-counts-title">
        <h2 id="ops-system-counts-title" class="ops-section-title">{{ T.countsTitle }}</h2>
        <dl class="ops-counters">
          <div class="ops-counter">
            <dt>{{ T.countStudents }}</dt>
            <dd data-testid="ops-count-students">{{ system.counts.students }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countAdmins }}</dt>
            <dd>{{ system.counts.admins }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countOps }}</dt>
            <dd>{{ system.counts.ops }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countUsers }}</dt>
            <dd>{{ system.counts.users }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countQuestionSets }}</dt>
            <dd>{{ system.counts.questionSets }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countQuestions }}</dt>
            <dd>{{ system.counts.questions }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countPapers }}</dt>
            <dd>{{ system.counts.papers }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countVocabWords }}</dt>
            <dd data-testid="ops-count-vocab">{{ system.counts.vocabWords }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countAssets }}</dt>
            <dd>{{ system.counts.assets }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countAuditLogs }}</dt>
            <dd>{{ system.counts.auditLogs }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ T.countOpsEvents }}</dt>
            <dd>{{ system.counts.opsEvents }}</dd>
          </div>
        </dl>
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

.ops-timestamp {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.ops-section-title {
  margin: 0 0 var(--space-4);
  color: var(--color-text);
  font-size: 1.05rem;
}

.ops-subtitle-title {
  margin: var(--space-5) 0 var(--space-3);
  color: var(--color-text);
  font-size: 0.95rem;
}

.ops-facts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
  gap: var(--space-4);
  margin: 0;
}

.ops-fact {
  display: grid;
  gap: var(--space-1);
  min-width: 0;
}

.ops-fact--wide {
  grid-column: 1 / -1;
}

.ops-fact dt {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.ops-fact dd {
  margin: 0;
  color: var(--color-text);
  font-size: 0.95rem;
  overflow-wrap: anywhere;
}

.ops-mono {
  font-family: var(--font-mono, ui-monospace, SFMono-Regular, Menlo, monospace);
  font-size: 0.9rem;
}

.ops-hint {
  margin: var(--space-3) 0 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
}

.ops-inline-hint {
  margin-left: var(--space-2);
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.ops-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin: var(--space-3) 0 0;
  padding: 0;
  list-style: none;
}

.ops-chip {
  padding: var(--space-1) var(--space-3);
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.84rem;
}

.ops-table-wrap {
  overflow-x: auto;
}

.ops-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.9rem;
}

.ops-table th,
.ops-table td {
  padding: var(--space-2) var(--space-3);
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  white-space: nowrap;
}

.ops-table th {
  color: var(--color-text-muted);
  font-weight: 600;
}

@media (max-width: 720px) {
  .ops-table {
    font-size: 0.82rem;
  }

  .ops-table th,
  .ops-table td {
    padding: 0.35rem 0.4rem;
  }
}

.ops-components {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(15rem, 1fr));
  gap: var(--space-4);
}

.ops-component {
  display: grid;
  gap: var(--space-2);
}

.ops-component__header {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  justify-content: space-between;
}

.ops-component__name {
  margin: 0;
  color: var(--color-text);
  font-size: 1rem;
}

.ops-component__detail {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.9rem;
  line-height: 1.6;
}

.ops-component__meta {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.ops-badge {
  padding: var(--space-1) var(--space-3);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
  white-space: nowrap;
}

.ops-badge.ops-status--up {
  color: var(--color-success);
  background: var(--color-success-soft);
  border-color: var(--color-success-border);
}

.ops-badge.ops-status--degraded {
  color: var(--color-text);
  background: var(--color-highlight);
  border-color: var(--color-border-strong);
}

.ops-badge.ops-status--down {
  color: var(--color-danger);
  background: var(--color-danger-soft);
  border-color: var(--color-danger-border);
}

.ops-counters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(8rem, 1fr));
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
</style>
