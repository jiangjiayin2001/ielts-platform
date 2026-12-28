<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'

import { opsApi } from '../../api/ops'
import { ApiClientError } from '../../api/http'
import type { OpsEventLevel, OpsMetrics, OpsSeriesPoint } from '../../api/types'
import AppButton from '../../components/AppButton.vue'
import {
  OPS_DEFAULT_WINDOW_HOURS,
  OPS_LEVELS,
  OPS_LEVEL_LABELS,
  OPS_OVERVIEW_TEXT,
  OPS_WINDOW_OPTIONS,
} from '../../constants/ops'
import { EMPTY_PLACEHOLDER } from '../../utils/format'

const CHART_WIDTH = 800
const CHART_HEIGHT = 210
const CHART_PADDING_LEFT = 44
const CHART_PADDING_RIGHT = 16
const CHART_PADDING_Y = 26
const CHART_GRID_LINES = 3
const MESSAGE_MAX_LENGTH = 60
const TREND_LINE_COLOR = 'var(--color-primary)'
const TREND_ERROR_COLOR = 'var(--color-danger)'

const windowHours = ref<number>(OPS_DEFAULT_WINDOW_HOURS)
const metrics = ref<OpsMetrics | null>(null)
const isLoading = ref(false)
const loadError = ref('')

let latestRequestId = 0

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return OPS_OVERVIEW_TEXT.unknownError
}

async function loadMetrics(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await opsApi.getOpsMetrics(windowHours.value)
    if (requestId !== latestRequestId) return
    metrics.value = data
  } catch (error) {
    if (requestId !== latestRequestId) return
    metrics.value = null
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

function selectWindow(hours: number): void {
  if (windowHours.value === hours) return
  windowHours.value = hours
}

watch(windowHours, () => {
  void loadMetrics()
})

onMounted(() => {
  void loadMetrics()
})

const updatedText = computed(() => {
  if (!metrics.value) return ''
  return `${OPS_OVERVIEW_TEXT.updatedPrefix}${metrics.value.generatedAt}`
})

const levelRows = computed(() => {
  const counts = new Map<OpsEventLevel, number>()
  for (const item of metrics.value?.levels ?? []) {
    counts.set(item.level, item.count)
  }
  const rows = OPS_LEVELS.map((level) => ({
    level,
    label: OPS_LEVEL_LABELS[level],
    count: counts.get(level) ?? 0,
  }))
  const total = rows.reduce((sum, row) => sum + row.count, 0)
  return rows.map((row) => ({
    ...row,
    percent: total > 0 ? Math.round((row.count / total) * 100) : 0,
  }))
})

interface ChartPoint {
  x: number
  y: number
}

const chart = computed(() => {
  const series = metrics.value?.series ?? []
  const peak = Math.max(1, ...series.map((point) => Math.max(point.requests, point.errors)))
  const maxValue = niceCeiling(peak)
  const usableWidth = CHART_WIDTH - CHART_PADDING_LEFT - CHART_PADDING_RIGHT
  const usableHeight = CHART_HEIGHT - CHART_PADDING_Y * 2
  const baselineY = CHART_HEIGHT - CHART_PADDING_Y

  function xAt(index: number): number {
    if (series.length <= 1) return CHART_PADDING_LEFT + usableWidth / 2
    return CHART_PADDING_LEFT + (index * usableWidth) / (series.length - 1)
  }

  function yAt(value: number): number {
    return baselineY - (value / maxValue) * usableHeight
  }

  function toPoints(pick: (point: OpsSeriesPoint) => number): ChartPoint[] {
    return series.map((point, index) => ({ x: xAt(index), y: yAt(pick(point)) }))
  }

  function toPolyline(points: ChartPoint[]): string {
    return points.map((point) => `${point.x},${point.y}`).join(' ')
  }

  const gridLines = Array.from({ length: CHART_GRID_LINES + 1 }, (_, index) => {
    const value = (maxValue / CHART_GRID_LINES) * index
    return {
      y: yAt(value),
      label: formatAxisValue(value),
    }
  })

  const labelIndexes =
    series.length <= 1 ? [0] : [0, Math.floor((series.length - 1) / 2), series.length - 1]
  const xLabels = labelIndexes.map((index) => ({
    x: xAt(index),
    text: formatHour(series[index].bucketStart),
    anchor: index === 0 ? 'start' : index === series.length - 1 ? 'end' : 'middle',
  }))

  const requestsPoints = toPoints((point) => point.requests)
  const errorPoints = toPoints((point) => point.errors)
  return {
    single: series.length === 1,
    empty: series.length === 0,
    maxValue,
    gridLines,
    xLabels,
    baselineY,
    left: CHART_PADDING_LEFT,
    right: CHART_WIDTH - CHART_PADDING_RIGHT,
    requestsPoints,
    errorPoints,
    requestsPolyline: toPolyline(requestsPoints),
    errorPolyline: toPolyline(errorPoints),
  }
})

function niceCeiling(value: number): number {
  if (value <= 5) return 5
  const magnitude = 10 ** Math.floor(Math.log10(value))
  const normalized = value / magnitude
  const step = normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10
  return step * magnitude
}

function formatAxisValue(value: number): string {
  if (!Number.isFinite(value)) return '0'
  return value >= 10 ? String(Math.round(value)) : String(Math.round(value * 10) / 10)
}

function formatHour(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return EMPTY_PLACEHOLDER
  return `${String(date.getHours()).padStart(2, '0')}:00`
}

const peakSummary = computed(() => {
  const series = metrics.value?.series ?? []
  if (series.length === 0) return ''
  let peak = series[0]
  for (const point of series) {
    if (point.requests > peak.requests) peak = point
  }
  const summary = `${OPS_OVERVIEW_TEXT.seriesPeakPrefix}${peak.requests}`
  const hour = formatHour(peak.bucketStart)
  return `${summary}${OPS_OVERVIEW_TEXT.seriesPeakUnit}${hour}`
})

function formatErrorRate(rate: number): string {
  if (!Number.isFinite(rate)) return '0.00%'
  return `${(rate * 100).toFixed(2)}%`
}

function formatMs(value: number | null | undefined): string {
  if (value === null || value === undefined) return EMPTY_PLACEHOLDER
  return `${value} ms`
}

function truncateMessage(message: string | null | undefined): string {
  const text = message ?? ''
  if (text === '') return EMPTY_PLACEHOLDER
  return text.length > MESSAGE_MAX_LENGTH ? `${text.slice(0, MESSAGE_MAX_LENGTH)}…` : text
}
</script>

<template>
  <main class="ops-page">
    <header class="ops-header">
      <div class="ops-header__intro">
        <p class="ops-eyebrow">{{ OPS_OVERVIEW_TEXT.eyebrow }}</p>
        <h1 class="ops-title">{{ OPS_OVERVIEW_TEXT.title }}</h1>
        <p class="ops-subtitle">{{ OPS_OVERVIEW_TEXT.subtitle }}</p>
      </div>
      <div class="ops-header__actions">
        <div class="ops-windows" role="group" aria-label="时间窗口">
          <button
            v-for="option in OPS_WINDOW_OPTIONS"
            :key="option.hours"
            type="button"
            class="ops-window"
            :class="{ 'ops-window--active': windowHours === option.hours }"
            :aria-pressed="windowHours === option.hours"
            :data-testid="`ops-window-${option.hours}`"
            @click="selectWindow(option.hours)"
          >
            {{ option.label }}
          </button>
        </div>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          :loading="isLoading"
          data-testid="ops-refresh"
          @click="loadMetrics"
        >
          {{ OPS_OVERVIEW_TEXT.refresh }}
        </AppButton>
      </div>
    </header>

    <p v-if="updatedText" class="ops-updated" data-testid="ops-updated-at">{{ updatedText }}</p>

    <section v-if="isLoading" class="ops-card ops-state" role="status" data-testid="ops-loading">
      {{ OPS_OVERVIEW_TEXT.loading }}
    </section>

    <section
      v-else-if="loadError"
      class="ops-card ops-state ops-state--error"
      role="alert"
      data-testid="ops-error"
    >
      <p class="ops-state__text">{{ loadError }}</p>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="ops-retry"
        @click="loadMetrics"
      >
        {{ OPS_OVERVIEW_TEXT.retry }}
      </AppButton>
    </section>

    <template v-else-if="metrics">
      <section class="ops-metrics" aria-label="关键指标">
        <article class="ops-card ops-metric">
          <p class="ops-metric__label">{{ OPS_OVERVIEW_TEXT.metricRequests }}</p>
          <p class="ops-metric__value" data-testid="ops-metric-requests">
            {{ metrics.totals.requests }}
          </p>
        </article>
        <article class="ops-card ops-metric">
          <p class="ops-metric__label">{{ OPS_OVERVIEW_TEXT.metricErrorRate }}</p>
          <p class="ops-metric__value" data-testid="ops-metric-error-rate">
            {{ formatErrorRate(metrics.totals.errorRate) }}
          </p>
        </article>
        <article class="ops-card ops-metric">
          <p class="ops-metric__label">{{ OPS_OVERVIEW_TEXT.metricP95 }}</p>
          <p class="ops-metric__value" data-testid="ops-metric-p95">
            {{ formatMs(metrics.totals.p95DurationMs) }}
          </p>
        </article>
        <article class="ops-card ops-metric">
          <p class="ops-metric__label">{{ OPS_OVERVIEW_TEXT.metricSlow }}</p>
          <p class="ops-metric__value" data-testid="ops-metric-slow">
            {{ metrics.totals.slowRequests }}
          </p>
        </article>
      </section>

      <section class="ops-card" aria-labelledby="ops-level-title">
        <h2 id="ops-level-title" class="ops-section-title">{{ OPS_OVERVIEW_TEXT.levelTitle }}</h2>
        <ul class="ops-levels">
          <li
            v-for="row in levelRows"
            :key="row.level"
            class="ops-level"
            :data-testid="`ops-level-${row.level}`"
          >
            <span class="ops-level__label">{{ row.label }}</span>
            <span class="ops-level__track">
              <span
                class="ops-level__bar"
                :class="`ops-level__bar--${row.level.toLowerCase()}`"
                :style="{ width: `${row.percent}%` }"
              />
            </span>
            <span class="ops-level__count">{{ row.count }}（{{ row.percent }}%）</span>
          </li>
        </ul>
      </section>

      <section class="ops-card" aria-labelledby="ops-series-title">
        <h2 id="ops-series-title" class="ops-section-title">{{ OPS_OVERVIEW_TEXT.seriesTitle }}</h2>
        <p v-if="chart.empty" class="ops-empty" data-testid="ops-series-empty">
          {{ OPS_OVERVIEW_TEXT.seriesEmpty }}
        </p>
        <template v-else>
          <div class="ops-chart">
            <svg
              class="ops-chart__svg"
              :viewBox="`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`"
              role="img"
              :aria-label="OPS_OVERVIEW_TEXT.seriesTitle"
            >
              <g class="ops-chart__grid">
                <g v-for="grid in chart.gridLines" :key="grid.label">
                  <line
                    :x1="chart.left"
                    :y1="grid.y"
                    :x2="chart.right"
                    :y2="grid.y"
                    class="ops-chart__grid-line"
                  />
                  <text
                    :x="chart.left - 8"
                    :y="grid.y + 3"
                    class="ops-chart__axis-label"
                    text-anchor="end"
                  >
                    {{ grid.label }}
                  </text>
                </g>
              </g>
              <line
                :x1="chart.left"
                :y1="chart.baselineY"
                :x2="chart.right"
                :y2="chart.baselineY"
                class="ops-chart__axis"
              />
              <text
                v-for="label in chart.xLabels"
                :key="`x-${label.text}`"
                :x="label.x"
                :y="CHART_HEIGHT - 6"
                class="ops-chart__axis-label"
                :text-anchor="label.anchor"
              >
                {{ label.text }}
              </text>
              <template v-if="chart.single">
                <circle
                  :cx="chart.requestsPoints[0].x"
                  :cy="chart.requestsPoints[0].y"
                  r="4"
                  :fill="TREND_LINE_COLOR"
                />
                <circle
                  :cx="chart.errorPoints[0].x"
                  :cy="chart.errorPoints[0].y"
                  r="4"
                  :fill="TREND_ERROR_COLOR"
                />
              </template>
              <template v-else>
                <polyline
                  :points="chart.requestsPolyline"
                  fill="none"
                  :stroke="TREND_LINE_COLOR"
                  stroke-width="2"
                />
                <polyline
                  :points="chart.errorPolyline"
                  fill="none"
                  :stroke="TREND_ERROR_COLOR"
                  stroke-width="2"
                />
              </template>
            </svg>
            <div class="ops-chart__legend">
              <span class="ops-chart__legend-item">
                <span class="ops-chart__swatch ops-chart__swatch--requests" />
                {{ OPS_OVERVIEW_TEXT.seriesRequests }}
              </span>
              <span class="ops-chart__legend-item">
                <span class="ops-chart__swatch ops-chart__swatch--errors" />
                {{ OPS_OVERVIEW_TEXT.seriesErrors }}
              </span>
            </div>
          </div>
          <p v-if="peakSummary" class="ops-chart__summary" data-testid="ops-series-peak">
            {{ peakSummary }}
          </p>
        </template>
      </section>

      <section class="ops-card" aria-labelledby="ops-slowest-title">
        <h2 id="ops-slowest-title" class="ops-section-title">
          {{ OPS_OVERVIEW_TEXT.slowestTitle }}
        </h2>
        <p
          v-if="metrics.slowestPaths.length === 0"
          class="ops-empty"
          data-testid="ops-slowest-empty"
        >
          {{ OPS_OVERVIEW_TEXT.slowestEmpty }}
        </p>
        <div v-else class="ops-table-wrap">
          <table class="ops-table" data-testid="ops-slowest-table">
            <thead>
              <tr>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colMethod }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colPath }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colCount }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colAvgDuration }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colMaxDuration }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colErrorCount }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in metrics.slowestPaths" :key="`${item.method} ${item.path}`">
                <td>{{ item.method }}</td>
                <td class="ops-table__path" :title="item.path">{{ item.path }}</td>
                <td>{{ item.count }}</td>
                <td>{{ formatMs(item.avgDurationMs) }}</td>
                <td>{{ formatMs(item.maxDurationMs) }}</td>
                <td>{{ item.errorCount }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="ops-card" aria-labelledby="ops-error-paths-title">
        <h2 id="ops-error-paths-title" class="ops-section-title">
          {{ OPS_OVERVIEW_TEXT.errorPathsTitle }}
        </h2>
        <p
          v-if="metrics.errorPaths.length === 0"
          class="ops-empty"
          data-testid="ops-error-paths-empty"
        >
          {{ OPS_OVERVIEW_TEXT.errorPathsEmpty }}
        </p>
        <div v-else class="ops-table-wrap">
          <table class="ops-table" data-testid="ops-error-paths-table">
            <thead>
              <tr>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colMethod }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colPath }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colCount }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colLastStatus }}</th>
                <th scope="col">{{ OPS_OVERVIEW_TEXT.colLastMessage }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in metrics.errorPaths" :key="`${item.method} ${item.path}`">
                <td>{{ item.method }}</td>
                <td class="ops-table__path" :title="item.path">{{ item.path }}</td>
                <td>{{ item.count }}</td>
                <td>{{ item.lastStatus ?? EMPTY_PLACEHOLDER }}</td>
                <td class="ops-table__message" :title="item.lastMessage">
                  {{ truncateMessage(item.lastMessage) }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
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

.ops-header__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.ops-windows {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.ops-window {
  padding: 0.42rem 0.85rem;
  color: var(--color-text-muted);
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  font-size: 0.86rem;
  font-weight: 600;
  cursor: pointer;
}

.ops-window:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.ops-window--active {
  color: var(--color-primary);
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
}

.inline-button {
  width: auto;
  padding: 0.5rem 1.1rem;
}

.ops-updated {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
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

.ops-metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr));
  gap: var(--space-4);
}

.ops-metric {
  display: grid;
  gap: var(--space-2);
}

.ops-metric__label {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
}

.ops-metric__value {
  margin: 0;
  color: var(--color-text);
  font-size: 1.6rem;
  font-weight: 700;
}

.ops-section-title {
  margin: 0 0 var(--space-4);
  color: var(--color-text);
  font-size: 1.05rem;
}

.ops-empty {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.92rem;
}

.ops-levels {
  display: grid;
  gap: var(--space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}

.ops-level {
  display: grid;
  grid-template-columns: 3.5rem minmax(0, 1fr) auto;
  gap: var(--space-3);
  align-items: center;
  font-size: 0.9rem;
}

.ops-level__label {
  color: var(--color-text-muted);
  font-weight: 600;
}

.ops-level__track {
  display: block;
  height: 0.7rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  overflow: hidden;
}

.ops-level__bar {
  display: block;
  height: 100%;
  border-radius: 999px;
}

.ops-level__bar--info {
  background: var(--color-success);
}

.ops-level__bar--warn {
  background: var(--color-highlight);
}

.ops-level__bar--error {
  background: var(--color-danger);
}

.ops-level__count {
  color: var(--color-text-subtle);
  font-variant-numeric: tabular-nums;
}

.ops-chart__svg {
  display: block;
  width: 100%;
  height: auto;
  max-height: 15rem;
}

.ops-chart__axis {
  stroke: var(--color-border-strong, var(--color-border));
  stroke-width: 1;
}

.ops-chart__grid-line {
  stroke: var(--color-border);
  stroke-width: 1;
  stroke-dasharray: 3 5;
  opacity: 0.55;
}

.ops-chart__axis-label {
  fill: var(--color-text-muted);
  font-size: 11px;
}

.ops-chart__legend {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
  margin-top: var(--space-2);
  color: var(--color-text-muted);
  font-size: 0.84rem;
}

.ops-chart__legend-item {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
}

.ops-chart__swatch {
  display: inline-block;
  width: 0.8rem;
  height: 0.2rem;
  border-radius: 999px;
}

.ops-chart__swatch--requests {
  background: var(--color-primary);
}

.ops-chart__swatch--errors {
  background: var(--color-danger);
}

.ops-chart__summary {
  margin: var(--space-2) 0 0;
  color: var(--color-text-muted);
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
  min-width: 640px;
  border-collapse: collapse;
  font-size: 0.9rem;
}

.ops-table th,
.ops-table td {
  padding: var(--space-3) var(--space-3);
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  white-space: nowrap;
}

.ops-table th {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
}

.ops-table__path {
  max-width: 22rem;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ops-table__message {
  max-width: 24rem;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
