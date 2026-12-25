<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import {
  createAdminQuestionSet,
  deleteAdminQuestionSet,
  getAdminQuestionSet,
  listAdminQuestionSets,
  patchAdminQuestionSet,
} from '../../api/adminQuestionSets'
import { ApiClientError } from '../../api/http'
import type {
  AdminPracticeLevel,
  AdminPracticeSkill,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  CreateAdminQuestionSetRequest,
  PatchAdminQuestionSetRequest,
} from '../../api/types'
import AdminQuestionSetFormDialog from '../../components/AdminQuestionSetFormDialog.vue'
import AppButton from '../../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import {
  ADMIN_QUESTION_SET_DEFAULT_LIMIT,
  ADMIN_QUESTION_SET_LIMIT_OPTIONS,
  ADMIN_QUESTION_SET_SEARCH_DEBOUNCE_MS,
  ADMIN_QUESTION_SET_SKILLS,
  ADMIN_QUESTION_SET_SKILL_LABELS,
  ADMIN_QUESTION_SET_TEXT,
  adminQuestionSetPartNumber,
  adminQuestionSetSkillOrder,
  adminQuestionSetSkillLabel,
  type AdminQuestionSetFormValue,
} from '../../constants/questionSetsAdmin'
import { adminPracticeDetailPath } from '../../constants/routes'
import { formatDateTime } from '../../utils/format'

type PublishedFilter = '' | 'true' | 'false'
type DialogMode = 'create' | 'edit'
type DialogInitial = Partial<AdminQuestionSetItem> & Partial<AdminQuestionSetLibraryDetail>

const items = ref<AdminQuestionSetItem[]>([])
const page = ref(1)
const pageSize = ref(ADMIN_QUESTION_SET_DEFAULT_LIMIT)
const total = ref(0)

const skillFilter = ref<AdminPracticeSkill | ''>('')
const publishedFilter = ref<PublishedFilter>('')
const keywordInput = ref('')
const keyword = ref('')

const isLoading = ref(false)
const loadError = ref('')
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const dialogMode = ref<DialogMode>('edit')
const formOpen = ref(false)
const editingTarget = ref<AdminQuestionSetItem | null>(null)
const dialogInitial = ref<DialogInitial | null>(null)
const formLoading = ref(false)
const formError = ref('')
const formFieldErrors = ref<Record<string, string>>({})

const deleteTarget = ref<AdminQuestionSetItem | null>(null)
const deleting = ref(false)
const deleteError = ref('')

const togglingId = ref('')

let latestRequestId = 0
let filterTimer: ReturnType<typeof setTimeout> | null = null

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const hasNextPage = computed(() => page.value < totalPages.value)

function errorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return formatErrorMessage(error.code)
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

function publishedQueryValue(): boolean | undefined {
  if (publishedFilter.value === 'true') return true
  if (publishedFilter.value === 'false') return false
  return undefined
}

function blankToNull(value: string): string | null {
  const trimmed = value.trim()
  return trimmed ? trimmed : null
}

async function loadQuestionSets(): Promise<void> {
  const requestId = ++latestRequestId
  isLoading.value = true
  loadError.value = ''
  try {
    const data = await listAdminQuestionSets({
      skill: skillFilter.value || undefined,
      published: publishedQueryValue(),
      keyword: keyword.value || undefined,
      page: page.value,
      limit: pageSize.value,
    })
    if (requestId !== latestRequestId) return
    items.value = data.items
    pageSize.value = data.pageSize
    total.value = data.total
  } catch (error) {
    if (requestId !== latestRequestId) return
    items.value = []
    total.value = 0
    loadError.value = errorMessage(error)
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

function applyKeyword(): void {
  clearFilterTimer()
  const nextKeyword = keywordInput.value.trim()
  if (keyword.value === nextKeyword) return
  keyword.value = nextKeyword
  page.value = 1
  void loadQuestionSets()
}

function scheduleKeyword(): void {
  clearFilterTimer()
  filterTimer = setTimeout(applyKeyword, ADMIN_QUESTION_SET_SEARCH_DEBOUNCE_MS)
}

function onSkillChange(): void {
  page.value = 1
  void loadQuestionSets()
}

function onPublishedChange(): void {
  page.value = 1
  void loadQuestionSets()
}

function onLimitChange(): void {
  page.value = 1
  void loadQuestionSets()
}

function goPrevPage(): void {
  if (page.value <= 1 || isLoading.value) return
  page.value -= 1
  void loadQuestionSets()
}

function goNextPage(): void {
  if (!hasNextPage.value || isLoading.value) return
  page.value += 1
  void loadQuestionSets()
}

interface PaperGroup {
  key: string
  title: string
  items: AdminQuestionSetItem[]
  partCount: number
  questionCount: number
}

/**
 * 题库按「试卷 + Part」存放，所以列表也按试卷分组展示：
 * 同一份试卷的 Part 1…Part 4 排在一起，没有归属试卷的题组统一放到最后的「独立题组」。
 */
const paperGroups = computed<PaperGroup[]>(() => {
  const map = new Map<string, PaperGroup>()
  for (const item of items.value) {
    const title = item.paperTitle?.trim() || ADMIN_QUESTION_SET_TEXT.unassignedPaper
    let group = map.get(title)
    if (!group) {
      group = { key: title, title, items: [], partCount: 0, questionCount: 0 }
      map.set(title, group)
    }
    group.items.push(item)
    group.partCount += 1
    group.questionCount += item.questionCount
  }
  const groups = [...map.values()]
  for (const group of groups) group.items.sort(compareGroupItems)
  return groups.sort((a, b) => {
    const aIndependent = a.title === ADMIN_QUESTION_SET_TEXT.unassignedPaper
    const bIndependent = b.title === ADMIN_QUESTION_SET_TEXT.unassignedPaper
    if (aIndependent !== bIndependent) return aIndependent ? 1 : -1
    return a.title.localeCompare(b.title, 'zh-Hans-CN')
  })
})

function compareGroupItems(a: AdminQuestionSetItem, b: AdminQuestionSetItem): number {
  const bySkill = adminQuestionSetSkillOrder(a.skill) - adminQuestionSetSkillOrder(b.skill)
  if (bySkill !== 0) return bySkill
  const byPart = adminQuestionSetPartNumber(a.partLabel) - adminQuestionSetPartNumber(b.partLabel)
  if (byPart !== 0) return byPart
  if (a.sortOrder !== b.sortOrder) return a.sortOrder - b.sortOrder
  return a.title.localeCompare(b.title, 'zh-Hans-CN')
}

function partText(item: AdminQuestionSetItem): string {
  const label = item.partLabel?.trim()
  return label ? label : ADMIN_QUESTION_SET_TEXT.unlabeled
}

function openCreateDialog(): void {
  editingTarget.value = null
  dialogMode.value = 'create'
  dialogInitial.value = null
  formError.value = ''
  formFieldErrors.value = {}
  formOpen.value = true
}

async function openEditDialog(item: AdminQuestionSetItem): Promise<void> {
  formError.value = ''
  formFieldErrors.value = {}
  try {
    const detail = await getAdminQuestionSet(item.id)
    editingTarget.value = item
    dialogMode.value = 'edit'
    dialogInitial.value = detail
    formOpen.value = true
  } catch (error) {
    setNotice(errorMessage(error), 'error')
  }
}

function closeFormDialog(): void {
  if (formLoading.value) return
  formOpen.value = false
  formError.value = ''
  formFieldErrors.value = {}
}

function buildCreateRequest(value: AdminQuestionSetFormValue): CreateAdminQuestionSetRequest {
  return {
    title: value.title,
    skill: value.skill as AdminPracticeSkill,
    level: value.level as AdminPracticeLevel,
    partLabel: blankToNull(value.partLabel),
    instructions: blankToNull(value.instructions),
    passageText: blankToNull(value.passageText),
    scene: blankToNull(value.scene),
    difficulty: value.difficulty ? value.difficulty : null,
    sortOrder: value.sortOrder,
    published: value.published,
    sourceLabel: blankToNull(value.sourceLabel),
    audioUrl: blankToNull(value.audioUrl),
  }
}

function buildPatchRequest(value: AdminQuestionSetFormValue): PatchAdminQuestionSetRequest {
  const request: PatchAdminQuestionSetRequest = {
    title: value.title,
    scene: blankToNull(value.scene),
    difficulty: value.difficulty ? value.difficulty : null,
    published: value.published,
    sortOrder: value.sortOrder,
    partLabel: blankToNull(value.partLabel),
    instructions: blankToNull(value.instructions),
    passageText: blankToNull(value.passageText),
    sourceLabel: blankToNull(value.sourceLabel),
    audioUrl: blankToNull(value.audioUrl),
  }
  if (value.level) request.level = value.level
  return request
}

async function submitForm(value: AdminQuestionSetFormValue): Promise<void> {
  if (formLoading.value) return
  formLoading.value = true
  formError.value = ''
  formFieldErrors.value = {}
  try {
    if (dialogMode.value === 'create') {
      await createAdminQuestionSet(buildCreateRequest(value))
      formOpen.value = false
      setNotice(ADMIN_QUESTION_SET_TEXT.createdNotice, 'success')
      page.value = 1
      await loadQuestionSets()
    } else {
      const target = editingTarget.value
      if (!target) return
      await patchAdminQuestionSet(target.id, buildPatchRequest(value))
      formOpen.value = false
      setNotice(ADMIN_QUESTION_SET_TEXT.savedNotice, 'success')
      await loadQuestionSets()
    }
  } catch (error) {
    formError.value = errorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      formFieldErrors.value = mapFieldErrors(error.details)
    }
  } finally {
    formLoading.value = false
  }
}

async function togglePublished(item: AdminQuestionSetItem): Promise<void> {
  if (togglingId.value) return
  const previous = item.published
  const next = !previous
  item.published = next
  togglingId.value = item.id
  try {
    const updated = await patchAdminQuestionSet(item.id, { published: next })
    if (typeof updated?.published === 'boolean') item.published = updated.published
  } catch (error) {
    item.published = previous
    setNotice(errorMessage(error), 'error')
  } finally {
    if (togglingId.value === item.id) togglingId.value = ''
  }
}

function openDeleteDialog(item: AdminQuestionSetItem): void {
  deleteTarget.value = item
  deleteError.value = ''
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
    await deleteAdminQuestionSet(target.id)
    deleteTarget.value = null
    setNotice(ADMIN_QUESTION_SET_TEXT.deletedNotice, 'success')
    if (items.value.length === 1 && page.value > 1) page.value -= 1
    await loadQuestionSets()
  } catch (error) {
    const message = errorMessage(error)
    deleteError.value = message
    setNotice(message, 'error')
  } finally {
    deleting.value = false
  }
}

onBeforeUnmount(clearFilterTimer)
onMounted(() => {
  void loadQuestionSets()
})
</script>

<template>
  <main class="admin-page">
    <header class="admin-page__header">
      <div>
        <p class="auth-eyebrow">管理后台</p>
        <h1 class="auth-title">{{ ADMIN_QUESTION_SET_TEXT.pageTitle }}</h1>
        <p class="admin-page__subtitle">{{ ADMIN_QUESTION_SET_TEXT.pageSubtitle }}</p>
      </div>
    </header>

    <div
      v-if="notice"
      class="page-notice"
      :class="`page-notice--${noticeKind}`"
      :role="noticeKind === 'error' ? 'alert' : 'status'"
      data-testid="page-notice"
    >
      {{ notice }}
    </div>

    <section class="admin-card" aria-label="题组筛选">
      <div class="admin-toolbar">
        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_QUESTION_SET_TEXT.skillLabel }}</span>
          <select
            v-model="skillFilter"
            class="app-field__input"
            name="skill"
            data-testid="qs-skill-filter"
            @change="onSkillChange"
          >
            <option value="">{{ ADMIN_QUESTION_SET_TEXT.filterAll }}</option>
            <option v-for="item in ADMIN_QUESTION_SET_SKILLS" :key="item" :value="item">
              {{ ADMIN_QUESTION_SET_SKILL_LABELS[item] }}
            </option>
          </select>
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_QUESTION_SET_TEXT.publishedLabel }}</span>
          <select
            v-model="publishedFilter"
            class="app-field__input"
            name="published"
            data-testid="qs-published-filter"
            @change="onPublishedChange"
          >
            <option value="">{{ ADMIN_QUESTION_SET_TEXT.filterAll }}</option>
            <option value="true">{{ ADMIN_QUESTION_SET_TEXT.publishedOnly }}</option>
            <option value="false">{{ ADMIN_QUESTION_SET_TEXT.unpublishedOnly }}</option>
          </select>
        </label>

        <label class="toolbar-field">
          <span class="app-field__label">{{ ADMIN_QUESTION_SET_TEXT.keywordLabel }}</span>
          <input
            v-model="keywordInput"
            class="app-field__input"
            type="search"
            name="keyword"
            maxlength="100"
            :placeholder="ADMIN_QUESTION_SET_TEXT.keywordPlaceholder"
            data-testid="qs-keyword-input"
            @input="scheduleKeyword"
            @keyup.enter="applyKeyword"
          />
        </label>

        <label class="toolbar-field toolbar-field--narrow">
          <span class="app-field__label">{{ ADMIN_QUESTION_SET_TEXT.sizeLabel }}</span>
          <select
            v-model.number="pageSize"
            class="app-field__input"
            name="limit"
            data-testid="qs-limit-select"
            @change="onLimitChange"
          >
            <option v-for="size in ADMIN_QUESTION_SET_LIMIT_OPTIONS" :key="size" :value="size">
              {{ size }}
            </option>
          </select>
        </label>

        <AppButton
          type="button"
          class="inline-button toolbar-create"
          data-testid="qs-create-button"
          @click="openCreateDialog"
        >
          {{ ADMIN_QUESTION_SET_TEXT.createButton }}
        </AppButton>
      </div>
    </section>

    <section class="admin-card" aria-label="题组列表">
      <div v-if="isLoading" class="state-block" role="status" data-testid="qs-loading">
        {{ ADMIN_QUESTION_SET_TEXT.loading }}
      </div>

      <div
        v-else-if="loadError"
        class="state-block state-block--error"
        role="alert"
        data-testid="qs-error"
      >
        <span>{{ loadError }}</span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          data-testid="qs-retry"
          @click="loadQuestionSets"
        >
          {{ ADMIN_QUESTION_SET_TEXT.retry }}
        </AppButton>
      </div>

      <div v-else-if="items.length === 0" class="state-block" data-testid="qs-empty">
        {{ ADMIN_QUESTION_SET_TEXT.empty }}
      </div>

      <div v-else class="paper-groups" data-testid="qs-groups">
        <section
          v-for="group in paperGroups"
          :key="group.key"
          class="paper-group"
          data-testid="qs-paper-group"
          :data-paper="group.title"
        >
          <header class="paper-group__header">
            <h2 class="paper-group__title" data-testid="qs-paper-title">{{ group.title }}</h2>
            <span class="paper-group__meta" data-testid="qs-paper-meta">
              {{ ADMIN_QUESTION_SET_TEXT.groupMeta(group.partCount, group.questionCount) }}
            </span>
          </header>

          <div class="table-wrapper">
            <table class="data-table" data-testid="qs-table">
              <colgroup>
                <col class="col-part" />
                <col />
                <col class="col-count" />
                <col class="col-status" />
                <col class="col-updated" />
                <col class="col-actions" />
              </colgroup>
              <thead>
                <tr>
                  <th scope="col">{{ ADMIN_QUESTION_SET_TEXT.columnPart }}</th>
                  <th scope="col">{{ ADMIN_QUESTION_SET_TEXT.columnTitle }}</th>
                  <th scope="col">{{ ADMIN_QUESTION_SET_TEXT.columnQuestionCount }}</th>
                  <th scope="col">{{ ADMIN_QUESTION_SET_TEXT.columnPublished }}</th>
                  <th scope="col">{{ ADMIN_QUESTION_SET_TEXT.columnUpdatedAt }}</th>
                  <th scope="col" class="col-actions">
                    {{ ADMIN_QUESTION_SET_TEXT.columnActions }}
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="item in group.items"
                  :key="item.id"
                  data-testid="qs-row"
                  :data-question-set-id="item.id"
                >
                  <td data-testid="qs-cell-part">
                    <span class="part-chip">{{ partText(item) }}</span>
                    <span class="skill-tag" data-testid="qs-cell-skill">
                      {{ adminQuestionSetSkillLabel(item.skill) }}
                    </span>
                  </td>
                  <td data-testid="qs-cell-title" :title="item.instructions || undefined">
                    <span class="cell-title">{{ item.title }}</span>
                  </td>
                  <td data-testid="qs-cell-questionCount">
                    {{ item.questionCount }} {{ ADMIN_QUESTION_SET_TEXT.questionCountSuffix }}
                  </td>
                  <td data-testid="qs-cell-published">
                    <label class="status-toggle">
                      <input
                        type="checkbox"
                        role="switch"
                        class="status-toggle__input"
                        :checked="item.published"
                        :disabled="togglingId === item.id"
                        :aria-label="ADMIN_QUESTION_SET_TEXT.togglePublishedLabel(item.title)"
                        data-testid="qs-published-toggle"
                        @change="togglePublished(item)"
                      />
                      <span class="status-toggle__text">
                        {{
                          item.published
                            ? ADMIN_QUESTION_SET_TEXT.publishedYes
                            : ADMIN_QUESTION_SET_TEXT.publishedNo
                        }}
                      </span>
                    </label>
                  </td>
                  <td data-testid="qs-cell-updatedAt">{{ formatDateTime(item.updatedAt) }}</td>
                  <td class="col-actions">
                    <RouterLink
                      class="table-link"
                      :to="adminPracticeDetailPath(item.id)"
                      data-testid="qs-questions-link"
                    >
                      {{ ADMIN_QUESTION_SET_TEXT.questionsLink }}
                    </RouterLink>
                    <button
                      type="button"
                      class="table-action"
                      data-testid="qs-edit-button"
                      @click="openEditDialog(item)"
                    >
                      {{ ADMIN_QUESTION_SET_TEXT.editButton }}
                    </button>
                    <button
                      type="button"
                      class="table-action table-action--danger"
                      data-testid="qs-delete-button"
                      @click="openDeleteDialog(item)"
                    >
                      {{ ADMIN_QUESTION_SET_TEXT.deleteButton }}
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
      </div>

      <div class="pager" data-testid="qs-pager">
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          :disabled="page <= 1 || isLoading"
          data-testid="qs-prev-page"
          @click="goPrevPage"
        >
          {{ ADMIN_QUESTION_SET_TEXT.pagePrev }}
        </AppButton>
        <span class="pager__label" data-testid="qs-page-label">
          {{ ADMIN_QUESTION_SET_TEXT.pageLabel(page, totalPages) }}
        </span>
        <AppButton
          type="button"
          variant="secondary"
          class="inline-button"
          :disabled="!hasNextPage || isLoading"
          data-testid="qs-next-page"
          @click="goNextPage"
        >
          {{ ADMIN_QUESTION_SET_TEXT.pageNext }}
        </AppButton>
      </div>
    </section>

    <AdminQuestionSetFormDialog
      :open="formOpen"
      :mode="dialogMode"
      :initial="dialogInitial"
      :loading="formLoading"
      :error="formError"
      :field-errors="formFieldErrors"
      @close="closeFormDialog"
      @submit="submitForm"
    />

    <div
      v-if="deleteTarget"
      class="dialog-backdrop"
      data-testid="qs-delete-dialog"
      @click.self="closeDeleteDialog"
    >
      <div
        class="dialog-panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby="question-set-delete-title"
      >
        <div>
          <p class="auth-eyebrow">{{ ADMIN_QUESTION_SET_TEXT.deleteDialogEyebrow }}</p>
          <h2 id="question-set-delete-title" class="dialog-title">
            {{ ADMIN_QUESTION_SET_TEXT.deleteConfirmTitle }}
          </h2>
          <p class="dialog-description" data-testid="qs-delete-message">
            {{ ADMIN_QUESTION_SET_TEXT.deleteConfirmMessage(deleteTarget.questionCount) }}
          </p>
        </div>
        <p v-if="deleteError" class="form-alert" role="alert" data-testid="qs-delete-error">
          {{ deleteError }}
        </p>
        <div class="dialog-actions">
          <AppButton
            type="button"
            variant="secondary"
            data-testid="qs-delete-cancel"
            :disabled="deleting"
            @click="closeDeleteDialog"
          >
            {{ ADMIN_QUESTION_SET_TEXT.deleteCancelButton }}
          </AppButton>
          <AppButton
            type="button"
            data-testid="qs-delete-confirm"
            :loading="deleting"
            @click="confirmDelete"
          >
            {{ ADMIN_QUESTION_SET_TEXT.deleteConfirmButton }}
          </AppButton>
        </div>
      </div>
    </div>
  </main>
</template>

<style scoped>
.admin-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 80rem);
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
  flex: 1 1 14rem;
  gap: 0.4rem;
}

.toolbar-field--narrow {
  flex: 0 0 10rem;
}

.toolbar-create {
  flex: 0 0 auto;
}

.inline-button {
  width: auto;
  min-height: 44px;
  padding: 0.55rem 1.15rem;
}

.page-notice {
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

.paper-groups {
  display: grid;
  gap: 1.25rem;
}

.paper-group {
  display: grid;
  gap: 0.7rem;
}

.paper-group__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.9rem;
  align-items: baseline;
  padding-bottom: 0.55rem;
  border-bottom: 2px solid var(--color-border);
}

.paper-group__title {
  margin: 0;
  font-size: 1rem;
  font-weight: 700;
}

.paper-group__meta {
  margin-left: auto;
  color: var(--color-text-subtle);
  font-size: 0.84rem;
}

.table-wrapper {
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
}

.data-table {
  width: 100%;
  min-width: 820px;
  table-layout: fixed;
  border-collapse: separate;
  border-spacing: 0;
  font-size: 0.92rem;
}

.col-part {
  width: 150px;
}

.col-count {
  width: 90px;
}

.col-status {
  width: 108px;
}

.col-updated {
  width: 138px;
}

.col-actions {
  width: 236px;
}

.data-table th,
.data-table td {
  padding: 0.75rem 0.6rem;
  border-bottom: 1px solid var(--color-border);
  text-align: left;
  vertical-align: middle;
}

.data-table th {
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  font-weight: 600;
  white-space: nowrap;
}

.data-table tbody tr:last-child td {
  border-bottom: 0;
}

.data-table tbody tr:hover td {
  background: var(--color-surface-muted);
}

.data-table td.col-actions {
  white-space: nowrap;
}

.part-chip {
  display: inline-block;
  padding: 0.15rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.82rem;
  font-weight: 700;
  white-space: nowrap;
}

.skill-tag {
  margin-left: 0.35rem;
  color: var(--color-text-subtle);
  font-size: 0.82rem;
  white-space: nowrap;
}

.cell-title {
  display: block;
  font-weight: 600;
  line-height: 1.45;
}

.status-toggle {
  display: inline-flex;
  gap: 0.45rem;
  align-items: center;
  min-height: 44px;
  cursor: pointer;
}

.status-toggle__input {
  width: 1.05rem;
  height: 1.05rem;
  accent-color: var(--color-primary);
}

.status-toggle__text {
  font-size: 0.88rem;
}

.table-link,
.table-action {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0 0.45rem;
  background: transparent;
  border: 0;
  color: var(--color-primary);
  font-size: 0.9rem;
  font-weight: 600;
  text-decoration: none;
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

.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 45;
  display: grid;
  padding: 1rem;
  background: var(--color-backdrop);
  place-items: center;
}

.dialog-panel {
  display: grid;
  gap: 0.9rem;
  width: min(100%, 26rem);
  padding: 1.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-card);
}

.dialog-title {
  margin: 0.25rem 0 0;
  font-size: 1.1rem;
}

.dialog-description {
  margin: 0.35rem 0 0;
  color: var(--color-text-muted);
  font-size: 0.92rem;
  line-height: 1.6;
}

.dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.75rem;
}
</style>
