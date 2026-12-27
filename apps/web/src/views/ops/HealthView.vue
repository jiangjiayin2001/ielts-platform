<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'

import { ApiClientError } from '../../api/http'
import { opsApi } from '../../api/ops'
import type { OpsHealth, OpsHealthStatus } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import { OPS_COMPONENT_LABELS, OPS_HEALTH_TEXT, OPS_STATUS_LABELS } from '../../constants/ops'
import { EMPTY_PLACEHOLDER, formatDateTime } from '../../utils/format'

const health = ref<OpsHealth | null>(null)
const isLoading = ref(false)
const loadError = ref('')
let latestRequestId = 0

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return OPS_HEALTH_TEXT.errorPrefix
}

async function loadHealth(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await opsApi.getOpsHealth()
    if (requestId !== latestRequestId) return
    health.value = data
  } catch (error) {
    if (requestId !== latestRequestId) return
    health.value = null
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

onMounted(() => {
  void loadHealth()
})

const oldestEventText = computed(() => {
  const value = health.value?.counters.oldestEventAt
  if (!value) return OPS_HEALTH_TEXT.noEventsYet
  return formatDateTime(value)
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

function componentLabel(name: string): string {
  return OPS_COMPONENT_LABELS[name] ?? name
}
</script>

<template>
  <main class="ops-page">
    <header class="ops-header">
      <div class="ops-header__intro">
        <p class="ops-eyebrow">{{ OPS_HEALTH_TEXT.eyebrow }}</p>
        <h1 class="ops-title">{{ OPS_HEALTH_TEXT.title }}</h1>
        <p class="ops-subtitle">{{ OPS_HEALTH_TEXT.subtitle }}</p>
      </div>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        :loading="isLoading"
        data-testid="ops-health-refresh"
        @click="loadHealth"
      >
        {{ OPS_HEALTH_TEXT.refresh }}
      </AppButton>
    </header>

    <section
      v-if="isLoading"
      class="ops-card ops-state"
      role="status"
      data-testid="ops-health-loading"
    >
      {{ OPS_HEALTH_TEXT.loading }}
    </section>

    <section
      v-else-if="loadError"
      class="ops-card ops-state ops-state--error"
      role="alert"
      data-testid="ops-health-error"
    >
      <p class="ops-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="ops-health-retry"
        @click="loadHealth"
      >
        {{ OPS_HEALTH_TEXT.retry }}
      </AppButton>
    </section>

    <template v-else-if="health">
      <section
        class="ops-card ops-summary"
        :class="statusClass(health.status)"
        data-testid="ops-health-summary"
      >
        <div class="ops-summary__main">
          <span class="ops-summary__label">{{ OPS_HEALTH_TEXT.summaryLabel }}</span>
          <strong class="ops-summary__value" data-testid="ops-health-status">
            {{ statusText(health.status) }}
          </strong>
        </div>
        <p class="ops-summary__time" data-testid="ops-health-generated-at">
          {{ OPS_HEALTH_TEXT.updatedPrefix }}{{ health.generatedAt }}
        </p>
      </section>

      <section aria-labelledby="ops-components-title">
        <h2 id="ops-components-title" class="ops-section-title">
          {{ OPS_HEALTH_TEXT.componentsTitle }}
        </h2>
        <div class="ops-components">
          <article
            v-for="component in health.components"
            :key="component.name"
            class="ops-card ops-component"
            :data-testid="`ops-component-${component.name}`"
          >
            <header class="ops-component__header">
              <h3 class="ops-component__name">{{ componentLabel(component.name) }}</h3>
              <span
                class="ops-badge"
                :class="statusClass(component.status)"
                data-testid="ops-component-status"
              >
                {{ statusText(component.status) }}
              </span>
            </header>
            <p class="ops-component__detail">
              {{ component.detail || OPS_HEALTH_TEXT.componentDetailMissing }}
            </p>
          </article>
        </div>
      </section>

      <section class="ops-card" aria-labelledby="ops-counters-title">
        <h2 id="ops-counters-title" class="ops-section-title">
          {{ OPS_HEALTH_TEXT.countersTitle }}
        </h2>
        <dl class="ops-counters">
          <div class="ops-counter">
            <dt>{{ OPS_HEALTH_TEXT.counterEventsTotal }}</dt>
            <dd data-testid="ops-counter-events-total">{{ health.counters.eventsTotal }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ OPS_HEALTH_TEXT.counterEventsToday }}</dt>
            <dd data-testid="ops-counter-events-today">{{ health.counters.eventsToday }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ OPS_HEALTH_TEXT.counterOldestEvent }}</dt>
            <dd data-testid="ops-counter-oldest-event">{{ oldestEventText }}</dd>
          </div>
          <div class="ops-counter">
            <dt>{{ OPS_HEALTH_TEXT.counterRetentionDays }}</dt>
            <dd data-testid="ops-counter-retention">
              {{ health.counters.retentionDays }}{{ OPS_HEALTH_TEXT.retentionUnit }}
            </dd>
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

.ops-summary {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3) var(--space-6);
  align-items: center;
  justify-content: space-between;
  border-left: 6px solid var(--color-border-strong);
}

.ops-summary.ops-status--up {
  border-left-color: var(--color-success);
  background: var(--color-success-soft);
}

.ops-summary.ops-status--degraded {
  border-left-color: var(--color-highlight);
  background: var(--color-surface-muted);
}

.ops-summary.ops-status--down {
  border-left-color: var(--color-danger);
  background: var(--color-danger-soft);
}

.ops-summary__main {
  display: grid;
  gap: var(--space-1);
}

.ops-summary__label {
  color: var(--color-text-muted);
  font-size: 0.86rem;
  font-weight: 600;
}

.ops-summary__value {
  color: var(--color-text);
  font-size: 1.6rem;
}

.ops-summary__time {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
}

.ops-section-title {
  margin: 0 0 var(--space-4);
  color: var(--color-text);
  font-size: 1.05rem;
}

.ops-components {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(15rem, 1fr));
  gap: var(--space-4);
}

.ops-component {
  display: grid;
  gap: var(--space-3);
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
</style>
