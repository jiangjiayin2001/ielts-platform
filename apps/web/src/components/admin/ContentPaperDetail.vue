<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import type { AdminPaperDetail, AdminPaperPart, AdminPaperQuestion } from '../../api/types'
import { CONTENT_SKILLS, CONTENT_TEXT, contentModuleLabel } from '../../constants/contentAdmin'
import {
  ADMIN_PAPER_TITLE_MAX_LENGTH,
  adminPaperLicenseStatusLabel,
} from '../../constants/papersAdmin'
import { formatDateTime } from '../../utils/format'
import AppButton from '../AppButton.vue'
import ContentPartCard from './ContentPartCard.vue'

const props = withDefaults(
  defineProps<{
    paper: AdminPaperDetail
    extractingQuestionId?: string
    titleSaving?: boolean
  }>(),
  {
    extractingQuestionId: '',
    titleSaving: false,
  },
)

const emit = defineEmits<{
  saveTitle: [title: string]
  exportPaper: []
  importPaper: []
  deletePaper: []
  addPart: []
  editPart: [part: AdminPaperPart]
  deletePart: [part: AdminPaperPart]
  editQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  extractQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  deleteQuestion: [part: AdminPaperPart, question: AdminPaperQuestion]
  addQuestionManual: [part: AdminPaperPart]
  pickFromBank: [part: AdminPaperPart]
}>()

const editingTitle = ref(false)
const titleDraft = ref('')
const titleError = ref('')

watch(
  () => props.paper.id,
  () => {
    editingTitle.value = false
    titleDraft.value = ''
    titleError.value = ''
  },
)

function startTitleEdit(): void {
  editingTitle.value = true
  titleDraft.value = props.paper.title
  titleError.value = ''
}

function cancelTitleEdit(): void {
  editingTitle.value = false
  titleDraft.value = ''
  titleError.value = ''
}

function submitTitle(): void {
  titleError.value = ''
  const trimmed = titleDraft.value.trim()
  if (!trimmed) {
    titleError.value = CONTENT_TEXT.titleRequired
    return
  }
  if (trimmed.length > ADMIN_PAPER_TITLE_MAX_LENGTH) {
    titleError.value = CONTENT_TEXT.titleTooLong
    return
  }
  editingTitle.value = false
  emit('saveTitle', trimmed)
}

const sourceText = computed(() => {
  const label = props.paper.sourceLabel?.trim()
  return label ? label : CONTENT_TEXT.sourceUnlabeled
})

const licenseStatusText = computed(() => adminPaperLicenseStatusLabel(props.paper.licenseStatus))

const createdText = computed(() => formatDateTime(props.paper.createdAt))

function onChildEditQuestion(part: AdminPaperPart, question: AdminPaperQuestion): void {
  emit('editQuestion', part, question)
}

function onChildExtractQuestion(part: AdminPaperPart, question: AdminPaperQuestion): void {
  emit('extractQuestion', part, question)
}

function onChildDeleteQuestion(part: AdminPaperPart, question: AdminPaperQuestion): void {
  emit('deleteQuestion', part, question)
}

const sortedParts = computed<AdminPaperPart[]>(() => {
  const skillOrder = (skill: AdminPaperPart['skill']): number => {
    const index = CONTENT_SKILLS.indexOf(skill)
    return index === -1 ? CONTENT_SKILLS.length : index
  }
  return [...props.paper.parts].sort(
    (a, b) => skillOrder(a.skill) - skillOrder(b.skill) || a.partOrder - b.partOrder,
  )
})
</script>

<template>
  <div class="paper-detail" data-testid="paper-detail">
    <header class="paper-detail__head">
      <div class="paper-detail__title-row">
        <button
          v-if="!editingTitle"
          type="button"
          class="paper-detail__title-button"
          data-testid="paper-title-button"
          :title="CONTENT_TEXT.editTitle"
          @click="startTitleEdit"
        >
          <h2 class="paper-detail__title">{{ paper.title }}</h2>
          <span class="paper-detail__title-hint">{{ CONTENT_TEXT.editTitle }}</span>
        </button>
        <form v-else class="paper-detail__title-form" @submit.prevent="submitTitle">
          <input
            v-model="titleDraft"
            class="app-field__input paper-detail__title-input"
            type="text"
            name="paperTitle"
            :maxlength="ADMIN_PAPER_TITLE_MAX_LENGTH"
            :placeholder="CONTENT_TEXT.titlePlaceholder"
            :aria-label="CONTENT_TEXT.editTitle"
            data-testid="paper-title-input"
          />
          <AppButton
            type="submit"
            class="paper-detail__button"
            :loading="titleSaving"
            data-testid="paper-title-save"
          >
            {{ CONTENT_TEXT.titleSave }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="paper-detail__button"
            :disabled="titleSaving"
            data-testid="paper-title-cancel"
            @click="cancelTitleEdit"
          >
            {{ CONTENT_TEXT.titleCancel }}
          </AppButton>
        </form>
      </div>
      <p v-if="titleError" class="app-field__error" role="alert" data-testid="paper-title-error">
        {{ titleError }}
      </p>

      <div class="paper-detail__meta-row">
        <p class="paper-detail__meta" data-testid="paper-meta">
          <span>{{ CONTENT_TEXT.paperMetaModule }}：{{ contentModuleLabel(paper.module) }}</span>
          <span>{{ CONTENT_TEXT.paperMetaSource }}：{{ sourceText }}</span>
          <span>{{ CONTENT_TEXT.paperMetaStatus }}：{{ licenseStatusText }}</span>
          <span>{{ CONTENT_TEXT.createdLabel }}：{{ createdText }}</span>
        </p>
        <div class="paper-detail__actions">
          <AppButton
            type="button"
            variant="secondary"
            class="paper-detail__button"
            data-testid="paper-export-button"
            @click="emit('exportPaper')"
          >
            {{ CONTENT_TEXT.exportButton }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="paper-detail__button"
            data-testid="paper-import-button"
            @click="emit('importPaper')"
          >
            {{ CONTENT_TEXT.importButton }}
          </AppButton>
          <AppButton
            type="button"
            variant="secondary"
            class="paper-detail__button"
            data-testid="paper-delete-button"
            @click="emit('deletePaper')"
          >
            {{ CONTENT_TEXT.deletePaper }}
          </AppButton>
        </div>
      </div>
    </header>

    <section class="paper-detail__parts">
      <div class="paper-detail__parts-head">
        <h3 class="paper-detail__section-title">{{ CONTENT_TEXT.partsTitle }}</h3>
        <AppButton
          type="button"
          class="paper-detail__button"
          data-testid="paper-add-part-button"
          @click="emit('addPart')"
        >
          + {{ CONTENT_TEXT.addPart }}
        </AppButton>
      </div>
      <p
        v-if="sortedParts.length === 0"
        class="paper-detail__empty"
        data-testid="paper-parts-empty"
      >
        {{ CONTENT_TEXT.partsEmpty }}
      </p>
      <div v-else class="paper-detail__part-list">
        <ContentPartCard
          v-for="part in sortedParts"
          :key="part.id"
          :part="part"
          :extracting-question-id="extractingQuestionId"
          @edit-part="emit('editPart', $event)"
          @delete-part="emit('deletePart', $event)"
          @edit-question="onChildEditQuestion"
          @extract-question="onChildExtractQuestion"
          @delete-question="onChildDeleteQuestion"
          @add-question-manual="emit('addQuestionManual', $event)"
          @pick-from-bank="emit('pickFromBank', $event)"
        />
      </div>
    </section>
  </div>
</template>

<style scoped>
.paper-detail {
  display: grid;
  gap: var(--space-5);
}

.paper-detail__head {
  display: grid;
  gap: var(--space-3);
  padding: 16px;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}

.paper-detail__title-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.paper-detail__title-button {
  display: inline-flex;
  gap: var(--space-3);
  align-items: baseline;
  padding: 0;
  color: inherit;
  background: none;
  border: none;
  cursor: pointer;
  text-align: left;
}

.paper-detail__title {
  margin: 0;
  font-size: 1.25rem;
  line-height: 1.4;
}

.paper-detail__title-hint {
  color: var(--color-primary);
  font-size: 13px;
  white-space: nowrap;
}

.paper-detail__title-button:hover .paper-detail__title {
  color: var(--color-primary);
}

.paper-detail__title-form {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  min-width: 0;
}

.paper-detail__title-input {
  flex: 1;
  min-width: 12rem;
}

.paper-detail__meta-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
}

.paper-detail__meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-4);
  margin: 0;
  color: var(--color-text-muted);
  font-size: 13px;
}

.paper-detail__actions {
  display: inline-flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.paper-detail__button {
  width: auto;
  min-height: 32px;
  padding: 0.25rem 0.7rem;
  font-size: 13px;
}

.paper-detail__parts {
  display: grid;
  gap: var(--space-3);
}

.paper-detail__parts-head {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
}

.paper-detail__section-title {
  margin: 0;
  font-size: 1rem;
}

.paper-detail__part-list {
  display: grid;
  gap: var(--space-3);
}

.paper-detail__empty {
  margin: 0;
  padding: var(--space-5);
  color: var(--color-text-muted);
  font-size: 14px;
  text-align: center;
  background: var(--color-surface);
  border: 1px solid var(--color-border);
  border-radius: 12px;
}
</style>
