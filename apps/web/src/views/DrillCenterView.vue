<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import { getDrillFacets, listDrills } from '../api/drills'
import { ApiClientError } from '../api/http'
import type {
  PracticeDrillFacet,
  PracticeQuestionSetFacetsData,
  PracticeSkill,
  QuestionSetListParams,
  QuestionSetSummary,
} from '../api/practice'
import AppButton from '../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage } from '../constants/errorCodes'
import {
  DRILL_MODES,
  DRILL_SKILLS,
  DRILL_SKILL_ICONS,
  DRILL_STATUS_OPTIONS,
  DRILL_TEXT,
  drillAttemptsCountText,
  drillAttemptsTimeText,
  drillGroupKey,
  drillGroupTitle,
  compareDrillSets,
  drillLastResultPercentText,
  drillLastResultScoreText,
  drillModeLabel,
  drillRowTitle,
  drillSkillLabel,
  drillStatusSummaryLabel,
  type DrillMode,
  type DrillStatusFilter,
} from '../constants/drills'
import { ROUTES } from '../constants/routes'
import { EMPTY_PLACEHOLDER } from '../utils/format'

interface DrillGroup {
  key: string
  title: string
  items: QuestionSetSummary[]
}

const router = useRouter()

const activeSkill = ref<PracticeSkill>('LISTENING')
const mode = ref<DrillMode>('sequential')
const sourceFilter = ref('')
const sceneFilter = ref('')
const typeFilter = ref('')
const statusFilter = ref<DrillStatusFilter>('ALL')

const facets = ref<PracticeQuestionSetFacetsData>({
  sources: [],
  scenes: [],
  types: [],
  total: 0,
})
const sets = ref<QuestionSetSummary[]>([])
const isLoading = ref(false)
const loadError = ref('')

let latestRequestId = 0

const summaryText = computed<string>(() => {
  const parts = [drillModeLabel(mode.value)]
  if (mode.value === 'scene' && sceneFilter.value) {
    parts.push(sceneFilter.value)
  } else if (mode.value === 'type' && typeFilter.value) {
    parts.push(facetLabel(facets.value.types, typeFilter.value))
  } else if (sourceFilter.value) {
    parts.push(sourceFilter.value)
  }
  parts.push(drillStatusSummaryLabel(statusFilter.value))
  return `${DRILL_TEXT.summaryPrefix}${parts.join(' · ')}`
})

const drillGroups = computed<DrillGroup[]>(() => {
  const map = new Map<string, DrillGroup>()
  for (const set of sets.value) {
    const key = drillGroupKey(set)
    const existing = map.get(key)
    if (existing) {
      existing.items.push(set)
    } else {
      map.set(key, { key, title: drillGroupTitle(set), items: [set] })
    }
  }
  const groups = [...map.values()]
  for (const group of groups) group.items.sort(compareDrillSets)
  // 有题源的分组在前（按题源名稳定排序），「独立题组」始终排最后。
  return groups.sort((a, b) => {
    const aIndependent = a.title === DRILL_TEXT.independentGroup
    const bIndependent = b.title === DRILL_TEXT.independentGroup
    if (aIndependent !== bIndependent) return aIndependent ? 1 : -1
    return a.title.localeCompare(b.title, 'zh-Hans-CN')
  })
})

const totalCount = computed(() => sets.value.length)

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function facetLabel(list: PracticeDrillFacet[], value: string): string {
  return list.find((item) => item.value === value)?.label ?? value
}

function buildParams(): QuestionSetListParams {
  return {
    skill: activeSkill.value,
    ...(sourceFilter.value ? { sourceLabel: sourceFilter.value } : {}),
    ...(mode.value === 'scene' && sceneFilter.value ? { scene: sceneFilter.value } : {}),
    ...(mode.value === 'type' && typeFilter.value ? { questionType: typeFilter.value } : {}),
    ...(statusFilter.value !== 'ALL' ? { status: statusFilter.value } : {}),
  }
}

function emptyFacets(): PracticeQuestionSetFacetsData {
  return { sources: [], scenes: [], types: [], total: 0 }
}

async function loadFacets(): Promise<void> {
  try {
    facets.value = await getDrillFacets(activeSkill.value)
  } catch {
    facets.value = emptyFacets()
  }
}

async function loadDrills(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const items = await listDrills(buildParams())
    if (requestId !== latestRequestId) return
    sets.value = items
  } catch (error) {
    if (requestId !== latestRequestId) return
    sets.value = []
    loadError.value = toErrorMessage(error)
  } finally {
    if (requestId === latestRequestId) isLoading.value = false
  }
}

async function reloadAll(): Promise<void> {
  await Promise.all([loadFacets(), loadDrills()])
}

function selectSkill(skill: PracticeSkill): void {
  if (activeSkill.value === skill) return
  activeSkill.value = skill
  sourceFilter.value = ''
  sceneFilter.value = ''
  typeFilter.value = ''
  void reloadAll()
}

function selectMode(next: DrillMode): void {
  if (mode.value === next) return
  mode.value = next
  sceneFilter.value = ''
  typeFilter.value = ''
  void loadDrills()
}

function selectSource(value: string): void {
  if (sourceFilter.value === value) return
  sourceFilter.value = value
  void loadDrills()
}

function selectScene(value: string): void {
  if (sceneFilter.value === value) return
  sceneFilter.value = value
  void loadDrills()
}

function selectType(value: string): void {
  if (typeFilter.value === value) return
  typeFilter.value = value
  void loadDrills()
}

function selectStatus(value: DrillStatusFilter): void {
  if (statusFilter.value === value) return
  statusFilter.value = value
  void loadDrills()
}

function rowSceneText(set: QuestionSetSummary): string {
  return set.scene?.trim() || EMPTY_PLACEHOLDER
}

function startSet(set: QuestionSetSummary): void {
  void router.push({ path: ROUTES.STUDENT_PRACTICE_SETS, query: { set: set.id } })
}

function continueSet(set: QuestionSetSummary): void {
  if (!set.inProgressSessionId) return
  void router.push({
    path: ROUTES.STUDENT_PRACTICE_SETS,
    query: { set: set.id, sessionId: set.inProgressSessionId },
  })
}

function hasHistory(set: QuestionSetSummary): boolean {
  return Boolean(set.lastResult) || (typeof set.attempts === 'number' && set.attempts > 0)
}

function openDetail(set: QuestionSetSummary): void {
  if (!hasHistory(set)) return
  const result = set.lastResult?.sessionId?.trim() || 'latest'
  void router.push({
    path: ROUTES.STUDENT_PRACTICE_SETS,
    query: { set: set.id, result },
  })
}

onMounted(() => {
  void reloadAll()
})
</script>

<template>
  <main class="drill-center">
    <header class="drill-center__header">
      <p class="auth-eyebrow">{{ DRILL_TEXT.eyebrow }}</p>
      <h1 class="auth-title" data-testid="drill-title">{{ DRILL_TEXT.pageTitle }}</h1>
      <p class="drill-center__subtitle">{{ DRILL_TEXT.pageSubtitle }}</p>
    </header>

    <div class="skill-tabs" role="tablist" aria-label="按技能选择练习" data-testid="drill-skills">
      <button
        v-for="skill in DRILL_SKILLS"
        :key="skill"
        type="button"
        role="tab"
        class="skill-tab"
        :class="{ 'skill-tab--active': activeSkill === skill }"
        :aria-selected="activeSkill === skill"
        :data-testid="`drill-skill-${skill}`"
        @click="selectSkill(skill)"
      >
        <span class="skill-tab__icon" aria-hidden="true">{{ DRILL_SKILL_ICONS[skill] }}</span>
        <span>{{ drillSkillLabel(skill) }}</span>
      </button>
    </div>

    <div class="mode-tabs" role="tablist" aria-label="练习模式" data-testid="drill-modes">
      <button
        v-for="item in DRILL_MODES"
        :key="item.value"
        type="button"
        role="tab"
        class="mode-tab"
        :class="{ 'mode-tab--active': mode === item.value }"
        :aria-selected="mode === item.value"
        :data-testid="`drill-mode-${item.value}`"
        @click="selectMode(item.value)"
      >
        {{ item.label }}
      </button>
    </div>

    <section class="filter-panel" aria-label="筛选条件">
      <div v-if="facets.sources.length > 0" class="chip-row" data-testid="drill-source-row">
        <span class="chip-row__label">{{ DRILL_TEXT.sourceFilterLabel }}</span>
        <div class="chip-row__list">
          <button
            type="button"
            class="chip"
            :class="{ 'chip--active': sourceFilter === '' }"
            :aria-pressed="sourceFilter === ''"
            data-testid="drill-source-ALL"
            @click="selectSource('')"
          >
            {{ DRILL_TEXT.allSources }}
          </button>
          <button
            v-for="facet in facets.sources"
            :key="facet.value"
            type="button"
            class="chip"
            :class="{ 'chip--active': sourceFilter === facet.value }"
            :aria-pressed="sourceFilter === facet.value"
            :data-testid="`drill-source-${facet.value}`"
            @click="selectSource(facet.value)"
          >
            {{ facet.label }}
          </button>
        </div>
      </div>

      <div
        v-if="mode === 'type' && facets.types.length > 0"
        class="chip-row"
        data-testid="drill-type-row"
      >
        <span class="chip-row__label">{{ DRILL_TEXT.typeFilterLabel }}</span>
        <div class="chip-row__list">
          <button
            type="button"
            class="chip"
            :class="{ 'chip--active': typeFilter === '' }"
            :aria-pressed="typeFilter === ''"
            data-testid="drill-type-ALL"
            @click="selectType('')"
          >
            {{ DRILL_TEXT.allSources }}
          </button>
          <button
            v-for="facet in facets.types"
            :key="facet.value"
            type="button"
            class="chip"
            :class="{ 'chip--active': typeFilter === facet.value }"
            :aria-pressed="typeFilter === facet.value"
            :data-testid="`drill-type-${facet.value}`"
            @click="selectType(facet.value)"
          >
            {{ facet.label }}
          </button>
        </div>
      </div>

      <div
        v-if="mode === 'scene' && facets.scenes.length > 0"
        class="chip-row"
        data-testid="drill-scene-row"
      >
        <span class="chip-row__label">{{ DRILL_TEXT.sceneFilterLabel }}</span>
        <div class="chip-row__list">
          <button
            type="button"
            class="chip"
            :class="{ 'chip--active': sceneFilter === '' }"
            :aria-pressed="sceneFilter === ''"
            data-testid="drill-scene-ALL"
            @click="selectScene('')"
          >
            {{ DRILL_TEXT.allSources }}
          </button>
          <button
            v-for="facet in facets.scenes"
            :key="facet.value"
            type="button"
            class="chip"
            :class="{ 'chip--active': sceneFilter === facet.value }"
            :aria-pressed="sceneFilter === facet.value"
            :data-testid="`drill-scene-${facet.value}`"
            @click="selectScene(facet.value)"
          >
            {{ facet.label }}
          </button>
        </div>
      </div>

      <div class="status-row" role="radiogroup" :aria-label="DRILL_TEXT.statusFilterLabel">
        <span class="chip-row__label">{{ DRILL_TEXT.statusFilterLabel }}</span>
        <div class="status-row__list">
          <button
            v-for="option in DRILL_STATUS_OPTIONS"
            :key="option.value"
            type="button"
            role="radio"
            class="status-option"
            :class="{ 'status-option--active': statusFilter === option.value }"
            :aria-checked="statusFilter === option.value"
            :data-testid="`drill-status-${option.value}`"
            @click="selectStatus(option.value)"
          >
            {{ option.label }}
          </button>
        </div>
      </div>
    </section>

    <div class="summary-bar" data-testid="drill-summary-bar">
      <span data-testid="drill-summary">{{ summaryText }}</span>
      <span class="summary-bar__total" data-testid="drill-total">
        {{ totalCount }} {{ DRILL_TEXT.totalSuffix }}
      </span>
    </div>

    <section aria-label="题组列表" class="drill-center__body">
      <p v-if="isLoading" class="drill-center__hint" role="status" data-testid="drill-loading">
        {{ DRILL_TEXT.loading }}
      </p>

      <div v-else-if="loadError" class="drill-center__error" role="alert" data-testid="drill-error">
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="drill-center__retry"
          data-testid="drill-retry"
          @click="reloadAll"
        >
          {{ DRILL_TEXT.retry }}
        </AppButton>
      </div>

      <div
        v-else-if="drillGroups.length === 0"
        class="drill-center__empty"
        data-testid="drill-empty"
      >
        <p>{{ DRILL_TEXT.empty }}</p>
      </div>

      <div v-else class="drill-groups">
        <section
          v-for="group in drillGroups"
          :key="group.key"
          class="drill-group"
          data-testid="drill-group"
        >
          <header class="drill-group__header">
            <h2 class="drill-group__title" data-testid="drill-group-title">{{ group.title }}</h2>
          </header>

          <div class="drill-table-wrap">
            <table class="drill-table">
              <colgroup>
                <col class="drill-col--set" />
                <col class="drill-col--scene" />
                <col class="drill-col--attempts" />
                <col class="drill-col--result" />
                <col class="drill-col--actions" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col">{{ DRILL_TEXT.columnSet }}</th>
                  <th scope="col">{{ DRILL_TEXT.columnScene }}</th>
                  <th scope="col">{{ DRILL_TEXT.columnAttempts }}</th>
                  <th scope="col">{{ DRILL_TEXT.columnLastResult }}</th>
                  <th scope="col" class="drill-col--actions">
                    {{ DRILL_TEXT.columnActions }}
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="set in group.items"
                  :key="set.id"
                  class="drill-row"
                  data-testid="drill-row"
                  :data-question-set-id="set.id"
                >
                  <td data-label="题组">
                    <span class="drill-row__title" data-testid="drill-row-title">
                      {{ drillRowTitle(set) }}
                    </span>
                  </td>
                  <td data-label="场景">
                    <span class="drill-row__scene" data-testid="drill-row-scene">
                      {{ rowSceneText(set) }}
                    </span>
                  </td>
                  <td data-label="练习记录">
                    <span class="drill-row__meta" data-testid="drill-row-attempts">
                      <span class="drill-row__meta-main">
                        {{ drillAttemptsCountText(set) }}
                      </span>
                      <span
                        v-if="drillAttemptsTimeText(set)"
                        class="drill-row__meta-sub"
                        data-testid="drill-row-attempts-time"
                      >
                        {{ drillAttemptsTimeText(set) }}
                      </span>
                    </span>
                  </td>
                  <td data-label="上次成绩">
                    <span class="drill-row__meta" data-testid="drill-row-last-result">
                      <span class="drill-row__meta-main">
                        {{ drillLastResultScoreText(set) }}
                      </span>
                      <span
                        v-if="drillLastResultPercentText(set)"
                        class="drill-row__meta-sub"
                        data-testid="drill-row-last-result-percent"
                      >
                        {{ drillLastResultPercentText(set) }}
                      </span>
                    </span>
                  </td>
                  <td data-label="操作" class="drill-col--actions">
                    <div class="drill-row__actions">
                      <button
                        type="button"
                        class="drill-action drill-action--primary"
                        data-testid="drill-start"
                        @click="startSet(set)"
                      >
                        {{ DRILL_TEXT.startAction }}
                      </button>
                      <button
                        v-if="set.inProgressSessionId"
                        type="button"
                        class="drill-action"
                        data-testid="drill-continue"
                        @click="continueSet(set)"
                      >
                        {{ DRILL_TEXT.continueAction }}
                      </button>
                      <button
                        type="button"
                        class="drill-action"
                        :disabled="!hasHistory(set)"
                        data-testid="drill-detail"
                        @click="openDetail(set)"
                      >
                        {{ DRILL_TEXT.detailAction }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </section>
  </main>
</template>

<style scoped>
.drill-center {
  display: grid;
  gap: 1rem;
  width: min(100%, 72rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.drill-center__header {
  display: grid;
  gap: 0.35rem;
}

.drill-center__subtitle {
  margin: 0;
  color: var(--color-text-muted);
  font-size: 0.95rem;
}

.skill-tabs {
  display: flex;
  gap: 0.6rem;
  overflow-x: auto;
  padding-bottom: 0.2rem;
}

.skill-tab {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 0.4rem;
  align-items: center;
  justify-content: center;
  min-height: 56px;
  padding: 0.6rem 1.35rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  font-size: 1rem;
  font-weight: 700;
  cursor: pointer;
}

.skill-tab:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.skill-tab--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.skill-tab--active:hover {
  color: #ffffff;
}

.skill-tab__icon {
  font-size: 1.1rem;
}

.mode-tabs {
  display: flex;
  gap: 0.4rem;
  flex-wrap: wrap;
}

.mode-tab {
  min-height: 44px;
  padding: 0.5rem 1.1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.92rem;
  font-weight: 600;
  cursor: pointer;
}

.mode-tab--active {
  background: var(--color-primary-soft);
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.filter-panel {
  display: grid;
  gap: 0.7rem;
  padding: 0.9rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.chip-row,
.status-row {
  display: flex;
  gap: 0.6rem;
  align-items: center;
}

.chip-row__label {
  flex: 0 0 auto;
  color: var(--color-text-subtle);
  font-size: 0.86rem;
  font-weight: 600;
}

.chip-row__list,
.status-row__list {
  display: flex;
  flex: 1 1 auto;
  gap: 0.45rem;
  overflow-x: auto;
  padding-bottom: 0.15rem;
}

.chip,
.status-option {
  flex: 0 0 auto;
  min-height: 44px;
  padding: 0.45rem 1rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.chip:hover,
.status-option:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}

.chip--active,
.status-option--active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.summary-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  align-items: center;
  justify-content: space-between;
  padding: 0.6rem 0.95rem;
  background: var(--color-primary-soft);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
}

.summary-bar__total {
  color: var(--color-text-muted);
  font-weight: 600;
}

.drill-center__hint {
  margin: 0;
  color: var(--color-text-subtle);
  font-size: 0.9rem;
}

.drill-center__error {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  padding: 0.85rem 1rem;
  background: var(--color-danger-soft);
  border: 1px solid var(--color-danger-border);
  border-radius: var(--radius-md);
  color: var(--color-danger);
  font-size: 0.92rem;
}

.drill-center__retry {
  width: auto;
  min-height: 44px;
  padding: 0.55rem 1.15rem;
  font-size: 0.88rem;
}

.drill-center__empty {
  padding: 2.5rem 1.25rem;
  background: var(--color-surface);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  text-align: center;
}

.drill-center__empty p {
  margin: 0;
}

.drill-groups {
  display: grid;
  gap: 1rem;
}

.drill-group {
  display: grid;
  gap: 0.6rem;
  padding: 1.1rem 1.2rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.drill-group__title {
  margin: 0;
  font-size: 1.02rem;
}

.drill-table-wrap {
  width: 100%;
  overflow-x: auto;
}

.drill-table {
  width: 100%;
  min-width: 720px;
  table-layout: fixed;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.92rem;
}

.drill-col--scene {
  width: 84px;
}

.drill-col--attempts {
  width: 112px;
}

.drill-col--result {
  width: 96px;
}

.drill-col--actions {
  width: 236px;
}

.drill-table th,
.drill-table td {
  padding: 0.8rem 0.5rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

.drill-table th {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
  white-space: nowrap;
}

.drill-table tbody tr:last-child td {
  border-bottom: 0;
}

.drill-row:hover td {
  background: var(--color-surface-muted);
}

.drill-row__title {
  display: block;
  color: var(--color-text);
  font-weight: 600;
  line-height: 1.45;
}

.drill-row__scene {
  color: var(--color-text-muted);
  white-space: nowrap;
}

.drill-row__meta {
  display: grid;
  gap: 0.1rem;
  white-space: nowrap;
}

.drill-row__meta-main {
  color: var(--color-text);
}

.drill-row__meta-sub {
  color: var(--color-text-subtle);
  font-size: 0.8rem;
}

.drill-row__actions {
  display: flex;
  flex-wrap: nowrap;
  gap: 0.4rem;
}

.drill-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 58px;
  min-height: 36px;
  padding: 0 0.75rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.85rem;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}

.drill-action:hover:not(:disabled) {
  border-color: var(--color-primary);
}

.drill-action:disabled {
  background: var(--color-surface-muted);
  border-color: var(--color-border);
  color: var(--color-text-subtle);
  cursor: not-allowed;
}

.drill-action--primary {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #ffffff;
}

.drill-action--primary:hover:not(:disabled) {
  background: var(--color-primary-hover);
  border-color: var(--color-primary-hover);
}

@media (max-width: 899px) {
  .drill-table {
    min-width: 0;
  }

  .drill-table,
  .drill-table tbody,
  .drill-table tr,
  .drill-table td {
    display: block;
    width: 100%;
  }

  .drill-table thead {
    display: none;
  }

  .drill-table tr.drill-row {
    margin-bottom: 0.75rem;
    padding: 0.75rem 0.85rem;
    background: var(--color-surface-muted);
    border: 1px solid var(--color-border);
    border-radius: var(--radius-sm);
  }

  .drill-table td {
    display: flex;
    flex-wrap: wrap;
    gap: 0.35rem 0.75rem;
    align-items: center;
    justify-content: space-between;
    padding: 0.3rem 0;
    border-bottom: 0;
  }

  .drill-table td::before {
    content: attr(data-label);
    flex: 0 0 auto;
    color: var(--color-text-subtle);
    font-size: 0.82rem;
    font-weight: 600;
  }

  /* 窄屏下题组名单独占一行，不再和其它字段挤在同一行。 */
  .drill-table td:first-child {
    padding-bottom: 0.45rem;
    border-bottom: 1px dashed var(--color-border);
  }

  .drill-table td:first-child::before {
    content: none;
  }

  .drill-row__scene,
  .drill-row__meta {
    text-align: right;
  }

  .drill-row__meta {
    justify-items: end;
  }

  .drill-row__actions {
    flex-wrap: wrap;
    justify-content: flex-start;
  }
}
</style>
