<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { addAdminPaperPart, getAdminPaper } from '../../api/adminPapers'
import { getAdminQuestionSet, patchAdminQuestionSet } from '../../api/adminQuestionSets'
import { ApiClientError } from '../../api/http'
import type {
  AdminPaperDetail,
  AdminPaperPart,
  AdminPaperQuestion,
  AdminPaperTypeCount,
  AdminQuestionSetItem,
  AdminQuestionSetLibraryDetail,
  CreateAdminPaperPartRequest,
  PaperQuestionType,
  PaperSkillSummary,
  PatchAdminQuestionSetRequest,
} from '../../api/types'
import AdminPaperPartCreateDialog from '../../components/AdminPaperPartCreateDialog.vue'
import AdminQuestionSetFormDialog from '../../components/AdminQuestionSetFormDialog.vue'
import AppButton from '../../components/AppButton.vue'
import { ERROR_CODES, formatErrorMessage, mapFieldErrors } from '../../constants/errorCodes'
import { paperQuestionTypeLabel } from '../../constants/papers'
import {
  ADMIN_QUESTION_SET_TEXT,
  type AdminQuestionSetFormValue,
} from '../../constants/questionSetsAdmin'
import {
  ADMIN_PAPER_SKILLS,
  ADMIN_PAPER_TEXT,
  adminPaperLicenseStatusLabel,
  adminPaperModuleLabel,
  adminPaperSkillLabel,
} from '../../constants/papersAdmin'
import { ROUTES, adminPracticeDetailPath } from '../../constants/routes'
import { formatDateTime, formatElapsedSeconds } from '../../utils/format'

const route = useRoute()
const paperId = computed(() => (typeof route.params.id === 'string' ? route.params.id : ''))

const paper = ref<AdminPaperDetail | null>(null)
const isLoading = ref(true)
const loadError = ref('')
const notFound = ref(false)
const invalidLink = ref(false)
const notice = ref('')
const noticeKind = ref<'success' | 'error'>('success')

const partDialogOpen = ref(false)
const partSubmitting = ref(false)
const partError = ref('')
const partFieldErrors = reactive<Record<string, string>>({})

const attrDialogOpen = ref(false)
const attrTargetId = ref('')
const attrInitial = ref<
  | (Partial<AdminQuestionSetItem> &
      Partial<
        Pick<
          AdminQuestionSetLibraryDetail,
          'level' | 'instructions' | 'passageText' | 'audioUrl' | 'sourceLabel'
        >
      >)
  | null
>(null)
const attrSubmitting = ref(false)
const attrError = ref('')
const attrFieldErrors = reactive<Record<string, string>>({})
let attrLookupId = 0

const sortedParts = computed<AdminPaperPart[]>(() => {
  const skillOrder = (skill: AdminPaperPart['skill']): number => {
    const index = ADMIN_PAPER_SKILLS.indexOf(skill)
    return index === -1 ? ADMIN_PAPER_SKILLS.length : index
  }
  return [...(paper.value?.parts ?? [])].sort(
    (a, b) => skillOrder(a.skill) - skillOrder(b.skill) || a.partOrder - b.partOrder,
  )
})

const nextPartOrder = computed<number>(() => {
  const orders = sortedParts.value.map((part) => part.partOrder).filter((order) => order > 0)
  return orders.length === 0 ? 1 : Math.max(...orders) + 1
})

const sourceText = computed(() => {
  const label = paper.value?.sourceLabel?.trim()
  return label ? label : ADMIN_PAPER_TEXT.sourceUnlabeled
})

function toErrorMessage(error: unknown): string {
  if (error instanceof ApiClientError) return error.message
  return formatErrorMessage(ERROR_CODES.UNKNOWN_ERROR)
}

function setNotice(message: string, kind: 'success' | 'error' = 'success'): void {
  notice.value = message
  noticeKind.value = kind
}

function isPaperNotFound(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.ADMIN_PRACTICE_PAPER_NOT_FOUND || error.status === 404)
  )
}

function isPartConflict(error: unknown): boolean {
  return (
    error instanceof ApiClientError &&
    (error.code === ERROR_CODES.ADMIN_PRACTICE_PAPER_PART_CONFLICT || error.status === 409)
  )
}

async function loadPaper(): Promise<void> {
  const id = paperId.value
  if (!id) {
    paper.value = null
    loadError.value = ''
    notFound.value = false
    invalidLink.value = true
    isLoading.value = false
    return
  }
  isLoading.value = true
  loadError.value = ''
  notFound.value = false
  invalidLink.value = false
  try {
    paper.value = await getAdminPaper(id)
  } catch (error) {
    paper.value = null
    if (isPaperNotFound(error)) {
      notFound.value = true
    } else if (error instanceof ApiClientError && error.status === 400) {
      invalidLink.value = true
    } else {
      loadError.value = toErrorMessage(error)
    }
  } finally {
    isLoading.value = false
  }
}

watch(
  paperId,
  () => {
    void loadPaper()
  },
  { immediate: true },
)

function partHeading(part: AdminPaperPart): string {
  const label = part.partLabel?.trim()
  return label ? label : `Part ${part.partOrder}`
}

function typeCountLabel(entry: AdminPaperTypeCount): string {
  return `${paperQuestionTypeLabel(entry.type)} × ${entry.count}`
}

function skillSummaryText(summary: PaperSkillSummary): string {
  const base = `${adminPaperSkillLabel(summary.skill)} · ${summary.questionCount} 题`
  if (summary.durationSeconds > 0) {
    return `${base} · 时长 ${formatElapsedSeconds(summary.durationSeconds)}`
  }
  return base
}

function sortedQuestions(part: AdminPaperPart): AdminPaperQuestion[] {
  return [...part.questions].sort((a, b) => a.number - b.number)
}

function clearPartErrors(): void {
  for (const key of Object.keys(partFieldErrors)) delete partFieldErrors[key]
  partError.value = ''
}

function openPartDialog(): void {
  clearPartErrors()
  partDialogOpen.value = true
}

function closePartDialog(): void {
  if (partSubmitting.value) return
  partDialogOpen.value = false
  clearPartErrors()
}

async function submitPart(payload: CreateAdminPaperPartRequest): Promise<void> {
  const current = paper.value
  if (!current || partSubmitting.value) return
  clearPartErrors()
  partSubmitting.value = true
  try {
    await addAdminPaperPart(current.id, payload)
    partDialogOpen.value = false
    setNotice(ADMIN_PAPER_TEXT.addPartSuccess, 'success')
    await loadPaper()
  } catch (error) {
    if (isPartConflict(error)) {
      partDialogOpen.value = false
      setNotice(ADMIN_PAPER_TEXT.addPartConflict, 'error')
      await loadPaper()
    } else if (isPaperNotFound(error)) {
      partDialogOpen.value = false
      paper.value = null
      notFound.value = true
    } else if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      partError.value = error.message
      const details = mapFieldErrors(error.details)
      for (const [field, message] of Object.entries(details)) {
        partFieldErrors[field] = message
      }
      if (Object.keys(partFieldErrors).length === 0) {
        partFieldErrors.questions = error.message
      }
    } else {
      partError.value = toErrorMessage(error)
    }
  } finally {
    partSubmitting.value = false
  }
}

function typeOf(count: AdminPaperTypeCount): PaperQuestionType {
  return count.type
}

function clearAttrErrors(): void {
  for (const key of Object.keys(attrFieldErrors)) delete attrFieldErrors[key]
  attrError.value = ''
}

async function openPartAttrDialog(part: AdminPaperPart): Promise<void> {
  const requestId = ++attrLookupId
  clearAttrErrors()
  attrTargetId.value = part.id
  attrInitial.value = {
    id: part.id,
    title: part.title,
    skill: part.skill,
    level: part.level,
    partLabel: part.partLabel,
    instructions: part.instructions,
    passageText: part.passageText,
    audioUrl: part.audioUrl,
    scene: null,
    difficulty: null,
    published: true,
    sortOrder: part.partOrder,
    sourceLabel: null,
  }
  try {
    const detail = await getAdminQuestionSet(part.id)
    if (requestId === attrLookupId && detail.id === part.id) attrInitial.value = detail
  } catch {
    // 查不到最新属性时沿用 Part 上已知的内容。
  }
  if (requestId !== attrLookupId) return
  attrDialogOpen.value = true
}

function closeAttrDialog(): void {
  if (attrSubmitting.value) return
  attrDialogOpen.value = false
  clearAttrErrors()
}

async function submitPartAttr(value: AdminQuestionSetFormValue): Promise<void> {
  if (!attrTargetId.value || attrSubmitting.value) return
  clearAttrErrors()
  attrSubmitting.value = true
  try {
    const request: PatchAdminQuestionSetRequest = {
      title: value.title,
      scene: value.scene || null,
      difficulty: value.difficulty || null,
      published: value.published,
      sortOrder: value.sortOrder,
      partLabel: value.partLabel || null,
      instructions: value.instructions || null,
      passageText: value.passageText || null,
      sourceLabel: value.sourceLabel || null,
      audioUrl: value.audioUrl || null,
    }
    if (value.level) request.level = value.level
    await patchAdminQuestionSet(attrTargetId.value, request)
    attrDialogOpen.value = false
    setNotice(ADMIN_QUESTION_SET_TEXT.savedNotice, 'success')
    await loadPaper()
  } catch (error) {
    attrError.value = toErrorMessage(error)
    if (error instanceof ApiClientError && error.code === ERROR_CODES.VALIDATION_ERROR) {
      const details = mapFieldErrors(error.details)
      for (const [field, message] of Object.entries(details)) {
        attrFieldErrors[field] = message
      }
    }
  } finally {
    attrSubmitting.value = false
  }
}
</script>

<template>
  <main class="detail-page">
    <RouterLink class="detail-link back-link" :to="ROUTES.ADMIN_PAPERS" data-testid="back-to-list">
      {{ ADMIN_PAPER_TEXT.backToList }}
    </RouterLink>

    <section
      v-if="isLoading"
      class="detail-card state-block"
      role="status"
      data-testid="detail-loading"
    >
      {{ ADMIN_PAPER_TEXT.loading }}
    </section>

    <section
      v-else-if="notFound || invalidLink"
      class="detail-card state-block"
      role="alert"
      :data-testid="invalidLink ? 'detail-invalid-link' : 'detail-not-found'"
    >
      <p class="auth-eyebrow">{{ invalidLink ? '链接有问题' : '没有找到' }}</p>
      <h1 class="auth-title">
        {{ invalidLink ? '链接不完整' : ADMIN_PAPER_TEXT.detailNotFound }}
      </h1>
      <p class="auth-subtitle">
        {{ invalidLink ? ADMIN_PAPER_TEXT.detailInvalidId : ADMIN_PAPER_TEXT.detailNotFound }}
      </p>
      <RouterLink class="detail-link detail-link--strong" :to="ROUTES.ADMIN_PAPERS">
        {{ ADMIN_PAPER_TEXT.backToList }}
      </RouterLink>
    </section>

    <section
      v-else-if="loadError"
      class="detail-card state-block state-block--error"
      role="alert"
      data-testid="detail-error"
    >
      <span>{{ loadError }}</span>
      <AppButton
        type="button"
        variant="secondary"
        class="inline-button"
        data-testid="detail-retry"
        @click="loadPaper"
      >
        {{ ADMIN_PAPER_TEXT.retry }}
      </AppButton>
    </section>

    <template v-else-if="paper">
      <section class="detail-card" aria-labelledby="paper-detail-title">
        <header class="detail-header">
          <div>
            <p class="auth-eyebrow">{{ ADMIN_PAPER_TEXT.detailEyebrow }}</p>
            <h1 id="paper-detail-title" class="auth-title" data-testid="detail-title">
              {{ paper.title }}
            </h1>
          </div>
          <span
            class="status-badge"
            :class="`status-badge--${paper.licenseStatus.toLowerCase()}`"
            data-testid="detail-licenseStatus"
          >
            {{ adminPaperLicenseStatusLabel(paper.licenseStatus) }}
          </span>
        </header>

        <div
          v-if="notice"
          class="page-notice"
          :class="`page-notice--${noticeKind}`"
          :role="noticeKind === 'error' ? 'alert' : 'status'"
          data-testid="detail-notice"
        >
          {{ notice }}
        </div>

        <dl class="detail-grid">
          <div class="detail-row">
            <dt>{{ ADMIN_PAPER_TEXT.moduleLabel }}</dt>
            <dd data-testid="detail-module">{{ adminPaperModuleLabel(paper.module) }}</dd>
          </div>
          <div class="detail-row">
            <dt>{{ ADMIN_PAPER_TEXT.sourceLabel }}</dt>
            <dd data-testid="detail-source">{{ sourceText }}</dd>
          </div>
          <div class="detail-row">
            <dt>{{ ADMIN_PAPER_TEXT.skillLabel }}</dt>
            <dd data-testid="detail-skills">
              <span
                v-for="summary in paper.skills"
                :key="summary.skill"
                class="skill-chip"
                data-testid="detail-skill"
              >
                {{ skillSummaryText(summary) }}
              </span>
              <span v-if="paper.skills.length === 0">—</span>
            </dd>
          </div>
          <div class="detail-row">
            <dt>题目数</dt>
            <dd data-testid="detail-questionCount">
              {{ paper.questionCount }} {{ ADMIN_PAPER_TEXT.questionCountSuffix }}
            </dd>
          </div>
          <div v-if="paper.description" class="detail-row">
            <dt>说明</dt>
            <dd class="detail-description" data-testid="detail-description">
              {{ paper.description }}
            </dd>
          </div>
          <div class="detail-row">
            <dt>创建时间</dt>
            <dd data-testid="detail-createdAt">{{ formatDateTime(paper.createdAt) }}</dd>
          </div>
        </dl>
      </section>

      <section class="detail-card" aria-labelledby="paper-parts-title">
        <header class="detail-header">
          <h2 id="paper-parts-title" class="section-title">
            {{ ADMIN_PAPER_TEXT.partsTitle }}
          </h2>
          <AppButton
            type="button"
            class="inline-button"
            data-testid="add-part-button"
            @click="openPartDialog"
          >
            {{ ADMIN_PAPER_TEXT.addPartButton }}
          </AppButton>
        </header>

        <p v-if="sortedParts.length === 0" class="placeholder-card" data-testid="parts-empty">
          {{ ADMIN_PAPER_TEXT.partsEmpty }}
        </p>
        <ol v-else class="part-list" data-testid="part-list">
          <li
            v-for="part in sortedParts"
            :key="part.id"
            class="part-row"
            data-testid="part-row"
            :data-part-order="part.partOrder"
          >
            <div class="part-row__header">
              <span class="part-row__order" data-testid="part-order-label">
                {{ partHeading(part) }}
              </span>
              <span class="part-row__skill" data-testid="part-skill">
                {{ adminPaperSkillLabel(part.skill) }}
              </span>
              <span class="part-row__title" data-testid="part-title">{{ part.title }}</span>
              <button
                type="button"
                class="part-edit-button"
                data-testid="part-edit-attributes"
                @click="openPartAttrDialog(part)"
              >
                {{ ADMIN_QUESTION_SET_TEXT.detailEditButton }}
              </button>
              <RouterLink
                class="part-questions-link"
                :to="adminPracticeDetailPath(part.id)"
                data-testid="part-questions-link"
              >
                {{ ADMIN_QUESTION_SET_TEXT.questionsLink }}
              </RouterLink>
              <span class="part-row__meta">
                {{ part.questionCount }} {{ ADMIN_PAPER_TEXT.questionCountSuffix }}
              </span>
            </div>

            <div class="part-row__meta-line">
              <span>等级 {{ part.level }}</span>
              <span v-if="part.instructions" class="part-row__instructions">
                说明：{{ part.instructions }}
              </span>
              <span v-if="part.audioUrl" class="part-row__audio"> 音频：{{ part.audioUrl }} </span>
            </div>

            <div class="type-tags" data-testid="part-type-distribution">
              <span
                v-for="entry in part.typeDistribution"
                :key="typeOf(entry)"
                class="type-tag"
                data-testid="part-type-tag"
                :data-type="entry.type"
              >
                {{ typeCountLabel(entry) }}
              </span>
              <span v-if="part.typeDistribution.length === 0" class="type-tag type-tag--empty">
                暂无题型分布
              </span>
            </div>

            <div v-if="part.questions.length > 0" class="part-row__questions">
              <span
                v-for="question in sortedQuestions(part)"
                :key="question.id"
                class="question-chip"
                data-testid="part-question-chip"
              >
                {{ question.number }}. {{ paperQuestionTypeLabel(question.type) }}
              </span>
            </div>
          </li>
        </ol>
      </section>

      <AdminPaperPartCreateDialog
        :open="partDialogOpen"
        :next-part-order="nextPartOrder"
        :loading="partSubmitting"
        :error="partError"
        :field-errors="partFieldErrors"
        @close="closePartDialog"
        @submit="submitPart"
      />

      <AdminQuestionSetFormDialog
        :open="attrDialogOpen"
        :initial="attrInitial"
        :loading="attrSubmitting"
        :error="attrError"
        :field-errors="attrFieldErrors"
        @close="closeAttrDialog"
        @submit="submitPartAttr"
      />
    </template>
  </main>
</template>

<style scoped>
.detail-page {
  display: grid;
  gap: 1.25rem;
  width: min(100%, 60rem);
  margin: 0 auto;
  padding: clamp(1rem, 4vw, 2.5rem);
}

.back-link {
  justify-self: start;
}

.detail-link {
  font-size: 0.92rem;
  font-weight: 600;
}

.detail-link--strong {
  margin-top: 0.5rem;
}

.detail-card {
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 3vw, 2rem);
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-card);
}

.detail-header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
}

.inline-button {
  width: auto;
  padding: 0.55rem 1.1rem;
}

.state-block {
  justify-items: center;
  padding: 2.5rem 1rem;
  color: var(--color-text-muted);
  text-align: center;
}

.state-block--error {
  color: var(--color-danger);
}

.detail-grid {
  display: grid;
  gap: 0.75rem;
  margin: 0;
  padding: 1.1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.detail-row {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
  justify-content: space-between;
  font-size: 0.94rem;
}

.detail-row dt {
  color: var(--color-text-subtle);
}

.detail-row dd {
  margin: 0;
  font-weight: 600;
}

.detail-description {
  flex: 1 1 18rem;
  color: var(--color-text);
  font-weight: 400;
  line-height: 1.6;
  white-space: pre-line;
}

.skill-chip {
  display: inline-block;
  margin-left: 0.35rem;
  padding: 0.15rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.82rem;
  font-weight: 700;
}

.section-title {
  margin: 0;
  font-size: 1.1rem;
}

.placeholder-card {
  margin: 0;
  padding: 1.5rem 1rem;
  background: var(--color-surface-muted);
  border: 1px dashed var(--color-border-strong);
  border-radius: var(--radius-md);
  color: var(--color-text-muted);
  text-align: center;
}

.status-badge {
  display: inline-block;
  padding: 0.18rem 0.6rem;
  background: var(--color-surface-muted);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 700;
}

.status-badge--licensed {
  background: var(--color-success-soft);
  color: var(--color-success);
}

.status-badge--internal {
  background: var(--color-primary-soft);
  color: var(--color-primary);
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

.part-list {
  display: grid;
  gap: 0.85rem;
  margin: 0;
  padding: 0;
  list-style: none;
}

.part-row {
  display: grid;
  gap: 0.55rem;
  padding: 0.95rem 1rem;
  background: var(--color-surface-muted);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
}

.part-row__header {
  display: flex;
  flex-wrap: wrap;
  gap: 0.6rem;
  align-items: center;
}

.part-row__order {
  padding: 0.15rem 0.55rem;
  background: var(--color-primary-soft);
  border-radius: 999px;
  color: var(--color-primary);
  font-size: 0.82rem;
  font-weight: 700;
}

.part-row__skill {
  padding: 0.15rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 999px;
  color: var(--color-text-muted);
  font-size: 0.8rem;
  font-weight: 600;
}

.part-row__title {
  font-size: 0.98rem;
  font-weight: 700;
}

.part-edit-button,
.part-questions-link {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0.4rem 0.9rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  color: var(--color-primary);
  font-size: 0.84rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.part-row__meta {
  margin-left: auto;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.part-row__meta-line {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem 0.9rem;
  color: var(--color-text-muted);
  font-size: 0.86rem;
}

.part-row__instructions {
  flex: 1 1 16rem;
}

.part-row__audio {
  word-break: break-all;
}

.type-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}

.type-tag {
  display: inline-block;
  padding: 0.14rem 0.55rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border-strong);
  border-radius: 999px;
  color: var(--color-text);
  font-size: 0.78rem;
  font-weight: 600;
}

.type-tag--empty {
  color: var(--color-text-subtle);
}

.part-row__questions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
}

.question-chip {
  padding: 0.12rem 0.5rem;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  color: var(--color-text-muted);
  font-size: 0.78rem;
}
</style>
